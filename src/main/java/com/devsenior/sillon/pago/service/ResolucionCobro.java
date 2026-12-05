package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Salon;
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
            Salon salon = cobro.getSalon();
            LocalDate inicio = LocalDate.now(clock);
            LocalDate vigenteHasta = cobro.getPeriodo() == Periodo.ANUAL
                    ? inicio.plusYears(1).minusDays(1)
                    : inicio.plusMonths(1).minusDays(1);
            planService.activar(salon, cobro.getPlan(), cobro.getPeriodo(), vigenteHasta);
            salon.setFuentePagoId(cobro.getFuentePagoId());
            salon.setMedioPago(cobro.getMedioDescripcion());
            salon.setRenovacionAutomatica(true);
            cobro.setEstado(EstadoCobro.APROBADO);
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
}
