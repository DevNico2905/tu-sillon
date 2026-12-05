package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.OrigenCobro;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.model.Vigencia;
import com.devsenior.sillon.salon.service.PlanService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aplica el resultado de Wompi a un cobro (R49). Lo usan el webhook y la consulta del front:
 * un cobro resuelto no se vuelve a aplicar, venga el resultado por donde venga.
 */
@Service
public class ResolucionCobro {

    private final PlanService planService;
    private final Clock clock;

    public ResolucionCobro(PlanService planService, Clock clock) {
        this.planService = planService;
        this.clock = clock;
    }

    /** Devuelve true si este llamado resolvió el cobro. */
    @Transactional
    public boolean aplicar(Cobro cobro, ClienteWompi.Transaccion transaccion) {
        if (cobro.estaResuelto() || transaccion.pendiente()) {
            return false;
        }
        if (transaccion.aprobada()) {
            aprobar(cobro);
        } else {
            cobro.setEstado(EstadoCobro.RECHAZADO);
            String motivo = transaccion.mensaje() == null || transaccion.mensaje().isBlank()
                    ? "Wompi respondió " + transaccion.estado()
                    : transaccion.mensaje();
            cobro.setMotivo(motivo.length() > 255 ? motivo.substring(0, 255) : motivo);
        }
        cobro.setFechaResolucion(LocalDateTime.now(clock));
        return true;
    }

    /**
     * Cobro aprobado:
     * - SUSCRIPCION y CAMBIO_PLAN: el ciclo empieza hoy y hoy queda como día de corte.
     * - RENOVACION: el ciclo nuevo empieza el día siguiente al ciclo renovado, aunque se haya cobrado en un
     *   reintento (R52). Si el plan no cambia, conserva el cupo de IA que le queda: el cupo se renueva el día 1.
     * En los tres casos el salón queda con la fuente de ese cobro y con la renovación encendida.
     */
    private void aprobar(Cobro cobro) {
        Salon salon = cobro.getSalon();
        LocalDate vigenteHasta;
        if (cobro.getOrigen() == OrigenCobro.RENOVACION) {
            vigenteHasta = Vigencia.finDelSiguiente(cobro.getCicloHasta(), cobro.getPeriodo(), salon.getDiaCorte());
        } else {
            LocalDate hoy = LocalDate.now(clock);
            salon.setDiaCorte(hoy.getDayOfMonth());
            vigenteHasta = Vigencia.fin(hoy, cobro.getPeriodo(), hoy.getDayOfMonth());
        }
        boolean mismoPlan = cobro.getOrigen() == OrigenCobro.RENOVACION && salon.getPlan() == cobro.getPlan();
        int creditosQueLeQuedan = salon.getCreditosIa();
        planService.activar(salon, cobro.getPlan(), cobro.getPeriodo(), vigenteHasta);
        if (mismoPlan) {
            salon.setCreditosIa(creditosQueLeQuedan);
        }
        salon.setFuentePagoId(cobro.getFuentePagoId());
        salon.setTipoMedioPago(cobro.getMedio());
        salon.setMedioPago(cobro.getMedioDescripcion());
        salon.setRenovacionAutomatica(true);
        cobro.setEstado(EstadoCobro.APROBADO);
    }
}
