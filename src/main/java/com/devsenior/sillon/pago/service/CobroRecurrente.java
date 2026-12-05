package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.PasarelaPagoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.OrigenCobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.model.Vigencia;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.usuario.model.Rol;
import com.devsenior.sillon.usuario.model.Usuario;
import com.devsenior.sillon.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobros a la fuente de pago guardada, sin el dueño enfrente (R52 a R54): la renovación del job,
 * la renovación al cambiar el medio estando en gracia y la diferencia al subir de plan.
 * Cada renovación del job corre en su propia transacción: si un salón falla, los demás siguen.
 */
@Service
public class CobroRecurrente {

    /** Un cobro sin respuesta de Wompi que lleva más de esto en proceso se da por rechazado. */
    static final Duration ESPERA_MAXIMA_SIN_RESPUESTA = Duration.ofHours(24);

    private static final Logger log = LoggerFactory.getLogger(CobroRecurrente.class);

    private final ClienteWompi wompi;
    private final ResolucionCobro resolucion;
    private final CobroRepository cobroRepository;
    private final SalonRepository salonRepository;
    private final UsuarioRepository usuarioRepository;
    private final NegocioProperties negocio;
    private final Clock clock;

    public CobroRecurrente(ClienteWompi wompi, ResolucionCobro resolucion, CobroRepository cobroRepository,
                           SalonRepository salonRepository, UsuarioRepository usuarioRepository,
                           NegocioProperties negocio, Clock clock) {
        this.wompi = wompi;
        this.resolucion = resolucion;
        this.cobroRepository = cobroRepository;
        this.salonRepository = salonRepository;
        this.usuarioRepository = usuarioRepository;
        this.negocio = negocio;
        this.clock = clock;
    }

    /**
     * El job: renueva el salón si hoy es día de intento (R52). No cobra si:
     * - el salón ya no tiene renovación, fuente o plan pagado (pudo cambiar desde que el job lo listó);
     * - hoy no es el último día pagado ni el día 1, 3 o 5 de gracia;
     * - el ciclo ya está renovado o tiene un cobro en proceso;
     * - ya hubo un intento hoy, o el salón tiene otro cobro en proceso.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<EstadoCobro> renovarSiToca(Long salonId, LocalDate hoy) {
        Salon salon = salonRepository.findById(salonId).orElse(null);
        if (salon == null || !salon.isRenovacionAutomatica() || salon.getFuentePagoId() == null
                || salon.getTipoMedioPago() == null || !salon.tienePlanPagado()) {
            return Optional.empty();
        }
        Optional<Integer> intento = Vigencia.intentoDeHoy(salon.getVigenteHasta(), hoy);
        if (intento.isEmpty()
                || cobroRepository.existsBySalonIdAndOrigenAndCicloHastaAndEstadoIn(salonId, OrigenCobro.RENOVACION,
                        salon.getVigenteHasta(), EnumSet.of(EstadoCobro.APROBADO, EstadoCobro.PENDIENTE))
                || cobroRepository.existsBySalonIdAndOrigenAndFechaCreacionGreaterThanEqual(salonId,
                        OrigenCobro.RENOVACION, hoy.atStartOfDay())
                || cobroRepository.existsBySalonIdAndEstado(salonId, EstadoCobro.PENDIENTE)) {
            return Optional.empty();
        }
        Cobro cobro = renovar(salon, correoDelDueno(salonId), false);
        return Optional.of(cobro.getEstado());
    }

    /**
     * Cobra el siguiente ciclo con la fuente que el salón tiene guardada. Usa el plan programado si hay uno (R54).
     * El número de intento cuenta los cobros anteriores de ese mismo ciclo.
     *
     * @param duenoPresente true cuando el dueño lo pidió (cambiar el medio): si Wompi no responde, se lanza el
     *                      error y todo se deshace. false en el job: el cobro queda en proceso hasta que Wompi
     *                      confirme por el webhook o venza la espera.
     */
    public Cobro renovar(Salon salon, String correo, boolean duenoPresente) {
        Plan plan = salon.tieneCambioProgramado() ? salon.getPlanSiguiente() : salon.getPlan();
        Periodo periodo = salon.tieneCambioProgramado() ? salon.getPeriodoSiguiente() : salon.getPeriodo();
        Cobro cobro = nuevoCobro(salon, OrigenCobro.RENOVACION, plan, periodo, negocio.precio(plan, periodo));
        cobro.setCicloHasta(salon.getVigenteHasta());
        cobro.setIntento((int) Math.min(10, cobroRepository.countBySalonIdAndOrigenAndCicloHasta(
                salon.getId(), OrigenCobro.RENOVACION, salon.getVigenteHasta()) + 1));
        return lanzar(cobro, correo, duenoPresente);
    }

    /** Sube de plan: cobra la diferencia ya prorrateada (R54). El dueño está presente. */
    public Cobro cambiarPlan(Salon salon, Plan plan, Periodo periodo, int monto, String correo) {
        return lanzar(nuevoCobro(salon, OrigenCobro.CAMBIO_PLAN, plan, periodo, monto), correo, true);
    }

    /**
     * Respaldo del webhook (R49) para los cobros en proceso:
     * - con transacción: le pregunta a Wompi y aplica el resultado;
     * - sin transacción (Wompi no respondió al crearla) y con más de 24 horas: lo da por rechazado,
     *   para que el salón pueda volver a intentar.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean revisarPendiente(Long cobroId) {
        Cobro cobro = cobroRepository.findById(cobroId).orElse(null);
        if (cobro == null || cobro.estaResuelto()) {
            return false;
        }
        if (cobro.getWompiTransaccionId() != null) {
            return resolucion.aplicar(cobro, wompi.consultar(cobro.getWompiTransaccionId()));
        }
        LocalDateTime ahora = LocalDateTime.now(clock);
        if (cobro.getFechaCreacion().plus(ESPERA_MAXIMA_SIN_RESPUESTA).isBefore(ahora)) {
            rechazar(cobro, "Wompi no confirmó el cobro");
            return true;
        }
        return false;
    }

    private Cobro nuevoCobro(Salon salon, OrigenCobro origen, Plan plan, Periodo periodo, int monto) {
        Cobro cobro = new Cobro();
        cobro.setSalon(salon);
        cobro.setReferencia(referencia(salon.getId()));
        cobro.setOrigen(origen);
        cobro.setPlan(plan);
        cobro.setPeriodo(periodo);
        cobro.setMonto(monto);
        cobro.setMedio(salon.getTipoMedioPago());
        cobro.setFuentePagoId(salon.getFuentePagoId());
        cobro.setMedioDescripcion(salon.getMedioPago());
        cobro.setEstado(EstadoCobro.PENDIENTE);
        return cobro;
    }

    /**
     * Guarda el cobro en proceso y se lo manda a Wompi.
     * - Wompi rechaza los datos (4xx): el cobro queda RECHAZADO con el motivo, y cuenta como intento.
     * - Wompi no responde: con el dueño presente se lanza el error (502) y todo se deshace; en el job el cobro
     *   queda en proceso con su referencia, así el webhook lo puede confirmar si Wompi sí alcanzó a cobrar.
     */
    private Cobro lanzar(Cobro cobro, String correo, boolean duenoPresente) {
        cobroRepository.save(cobro);
        try {
            ClienteWompi.Transaccion transaccion = wompi.cobrar(cobro.getFuentePagoId(), cobro.getMedio(),
                    cobro.getMonto(), correo, cobro.getReferencia());
            cobro.setWompiTransaccionId(transaccion.id());
            resolucion.aplicar(cobro, transaccion);
        } catch (ReglaNegocioException ex) {
            rechazar(cobro, ex.getMessage());
        } catch (PasarelaPagoException ex) {
            if (duenoPresente) {
                throw ex;
            }
            log.warn("Wompi no respondió al cobro {} del salón {}: queda en proceso",
                    cobro.getReferencia(), cobro.getSalon().getId());
        }
        return cobro;
    }

    private void rechazar(Cobro cobro, String motivo) {
        cobro.setEstado(EstadoCobro.RECHAZADO);
        cobro.setMotivo(motivo.length() > 255 ? motivo.substring(0, 255) : motivo);
        cobro.setFechaResolucion(LocalDateTime.now(clock));
    }

    private String correoDelDueno(Long salonId) {
        return usuarioRepository.findFirstBySalonIdAndRolOrderByIdAsc(salonId, Rol.DUENO)
                .map(Usuario::getEmail)
                .orElseThrow(() -> new IllegalStateException("El salón " + salonId + " no tiene dueño"));
    }

    static String referencia(Long salonId) {
        return "SILLON-" + salonId + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
