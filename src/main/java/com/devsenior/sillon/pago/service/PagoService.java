package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.PasarelaPagoException;
import com.devsenior.sillon.compartido.excepcion.RecursoNoEncontradoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.AceptacionResponse;
import com.devsenior.sillon.pago.dto.CambioMedioResponse;
import com.devsenior.sillon.pago.dto.CobroResponse;
import com.devsenior.sillon.pago.dto.MedioPagoRequest;
import com.devsenior.sillon.pago.dto.SuscripcionRequest;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.model.Vigencia;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.salon.service.PlanService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Contratar un plan con Wompi, seguir el cobro, la prueba gratis (R48 a R50), cambiar el medio de pago y
 * cancelar o reanudar la renovación (R53).
 */
@Service
public class PagoService {

    private final ClienteWompi wompi;
    private final WompiProperties wompiProperties;
    private final ResolucionCobro resolucion;
    private final CobroRecurrente cobroRecurrente;
    private final CobroRepository cobroRepository;
    private final SalonRepository salonRepository;
    private final SalonMapper salonMapper;
    private final PlanService planService;
    private final NegocioProperties negocio;
    private final Clock clock;

    public PagoService(ClienteWompi wompi, WompiProperties wompiProperties, ResolucionCobro resolucion,
                       CobroRecurrente cobroRecurrente, CobroRepository cobroRepository,
                       SalonRepository salonRepository, SalonMapper salonMapper,
                       PlanService planService, NegocioProperties negocio, Clock clock) {
        this.wompi = wompi;
        this.wompiProperties = wompiProperties;
        this.resolucion = resolucion;
        this.cobroRecurrente = cobroRecurrente;
        this.cobroRepository = cobroRepository;
        this.salonRepository = salonRepository;
        this.salonMapper = salonMapper;
        this.planService = planService;
        this.negocio = negocio;
        this.clock = clock;
    }

    public AceptacionResponse aceptacion() {
        exigirConfiguracion();
        ClienteWompi.Aceptaciones a = wompi.aceptaciones();
        return new AceptacionResponse(wompiProperties.llavePublica(),
                a.terminos(), a.enlaceTerminos(), a.datosPersonales(), a.enlaceDatos());
    }

    /**
     * Contrata un plan pago (R48). Orden de validación:
     * 1. El plan es SOLO o EQUIPO (409).
     * 2. El salón no tiene ya un plan pagado vigente; la prueba gratis no cuenta (409).
     * 3. No hay otro cobro en proceso (409).
     * 4. El plan permite los estilistas activos del salón (409).
     * 5. Wompi está configurado (503).
     * Luego crea la fuente de pago, guarda el cobro y lo lanza. El precio lo decide el backend (R22).
     */
    @Transactional
    public CobroResponse suscribir(Long salonId, String correo, SuscripcionRequest request) {
        Salon salon = salon(salonId);
        if (request.plan() == Plan.GRATIS) {
            throw new ReglaNegocioException("Elige el plan Solo o el plan Equipo");
        }
        if (tienePlanPagadoVigente(salon)) {
            throw new ReglaNegocioException("Ya tienes el plan " + nombre(salon.getPlan()) + " vigente hasta el "
                    + salon.getVigenteHasta() + ". Para pasarte a otro usa Cambiar de plan");
        }
        if (cobroRepository.existsBySalonIdAndEstado(salonId, EstadoCobro.PENDIENTE)) {
            throw new ReglaNegocioException("Ya tienes un pago en proceso. Espera a que termine");
        }
        planService.validarEstilistas(salonId, request.plan());
        exigirConfiguracion();

        long fuenteId = wompi.crearFuente(request.medio(), request.token(), correo,
                request.aceptacion(), request.aceptacionDatos());

        Cobro cobro = new Cobro();
        cobro.setSalon(salon);
        cobro.setReferencia(CobroRecurrente.referencia(salonId));
        cobro.setPlan(request.plan());
        cobro.setPeriodo(request.periodo());
        cobro.setMonto(negocio.precio(request.plan(), request.periodo()));
        cobro.setMedio(request.medio());
        cobro.setFuentePagoId(fuenteId);
        cobro.setMedioDescripcion(request.descripcionMedio());
        cobro.setEstado(EstadoCobro.PENDIENTE);
        cobroRepository.save(cobro);

        ClienteWompi.Transaccion transaccion = wompi.cobrar(fuenteId, request.medio(), cobro.getMonto(), correo,
                cobro.getReferencia());
        cobro.setWompiTransaccionId(transaccion.id());
        resolucion.aplicar(cobro, transaccion);
        return aRespuesta(cobro);
    }

    /**
     * Estado de un cobro. Si sigue pendiente, le pregunta a Wompi (respaldo del webhook, R49):
     * así el pago se confirma aunque el webhook no llegue, por ejemplo en local.
     */
    @Transactional
    public CobroResponse consultar(Long salonId, Long cobroId) {
        Cobro cobro = cobroRepository.findByIdAndSalonId(cobroId, salonId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el cobro con id " + cobroId));
        if (!cobro.estaResuelto() && cobro.getWompiTransaccionId() != null && wompiProperties.configurada()) {
            try {
                resolucion.aplicar(cobro, wompi.consultar(cobro.getWompiTransaccionId()));
            } catch (PasarelaPagoException ex) {
                // Wompi no respondió: el cobro sigue pendiente y el front vuelve a preguntar
            }
        }
        return aRespuesta(cobro);
    }

    @Transactional(readOnly = true)
    public List<CobroResponse> listar(Long salonId) {
        return cobroRepository.findBySalonIdOrderByFechaCreacionDesc(salonId).stream().map(this::aRespuesta).toList();
    }

    /**
     * Apaga la renovación: el plan sigue hasta vigenteHasta y luego pasa a GRATIS (R51).
     * Si había un cambio de plan programado, se quita: ya no hay renovación que lo aplique.
     */
    @Transactional
    public SalonResponse cancelarRenovacion(Long salonId) {
        Salon salon = salon(salonId);
        if (!salon.isRenovacionAutomatica()) {
            throw new ReglaNegocioException("No tienes una renovación activa");
        }
        salon.setRenovacionAutomatica(false);
        salon.programarCambio(null, null);
        return salonMapper.toResponse(salon);
    }

    /** Vuelve a encender la renovación de un plan pagado y vigente, con la fuente que ya tiene guardada (R53). */
    @Transactional
    public SalonResponse reanudarRenovacion(Long salonId) {
        Salon salon = salon(salonId);
        if (salon.isRenovacionAutomatica()) {
            throw new ReglaNegocioException("Tu renovación ya está activa");
        }
        if (!salon.tienePlanPagado() || salon.getVigenteHasta().isBefore(LocalDate.now(clock))
                || salon.getFuentePagoId() == null || salon.getTipoMedioPago() == null) {
            throw new ReglaNegocioException("No tienes un plan pagado vigente para renovar. Contrata uno");
        }
        salon.setRenovacionAutomatica(true);
        return salonMapper.toResponse(salon);
    }

    /**
     * Reemplaza el medio de pago guardado (R53). Orden de validación:
     * 1. El salón tiene un plan pagado con renovación (409).
     * 2. No hay otro cobro en proceso (409).
     * 3. Wompi está configurado (503).
     * Si el salón está en gracia, cobra la renovación de inmediato con el medio nuevo: no espera al siguiente
     * reintento. Si Wompi no responde, no se cambia nada (502).
     */
    @Transactional
    public CambioMedioResponse cambiarMedio(Long salonId, String correo, MedioPagoRequest request) {
        Salon salon = salon(salonId);
        if (!salon.tienePlanPagado() || !salon.isRenovacionAutomatica()) {
            throw new ReglaNegocioException("El medio de pago se usa para renovar tu plan. No tienes una renovación activa");
        }
        if (cobroRepository.existsBySalonIdAndEstado(salonId, EstadoCobro.PENDIENTE)) {
            throw new ReglaNegocioException("Ya tienes un pago en proceso. Espera a que termine");
        }
        exigirConfiguracion();

        long fuenteId = wompi.crearFuente(request.medio(), request.token(), correo,
                request.aceptacion(), request.aceptacionDatos());
        salon.setFuentePagoId(fuenteId);
        salon.setTipoMedioPago(request.medio());
        salon.setMedioPago(request.descripcionMedio());

        Cobro cobro = Vigencia.enGracia(salon.getVigenteHasta(), LocalDate.now(clock))
                ? cobroRecurrente.renovar(salon, correo, true)
                : null;
        return new CambioMedioResponse(salonMapper.toResponse(salon), cobro == null ? null : CobroResponse.desde(cobro));
    }

    /** Prueba gratis del plan EQUIPO, una por salón y sin tarjeta (R50). */
    @Transactional
    public SalonResponse iniciarPrueba(Long salonId) {
        Salon salon = salon(salonId);
        if (salon.isPruebaUsada()) {
            throw new ReglaNegocioException("Ya usaste tu prueba gratis");
        }
        if (salon.getPlan() != Plan.GRATIS) {
            throw new ReglaNegocioException("La prueba gratis es para salones en el plan Gratis");
        }
        LocalDate hoy = LocalDate.now(clock);
        planService.activar(salon, Plan.EQUIPO, Periodo.MENSUAL, hoy.plusDays(negocio.diasPrueba() - 1L));
        salon.setCreditosIa(negocio.cupoIaPrueba());
        salon.setEnPrueba(true);
        salon.setPruebaUsada(true);
        salon.setRenovacionAutomatica(false);
        return salonMapper.toResponse(salon);
    }

    private boolean tienePlanPagadoVigente(Salon salon) {
        return salon.getPlan() != Plan.GRATIS && !salon.isEnPrueba()
                && salon.getVigenteHasta() != null && !salon.getVigenteHasta().isBefore(LocalDate.now(clock));
    }

    private void exigirConfiguracion() {
        if (!wompiProperties.configurada()) {
            throw new PagosNoDisponiblesException();
        }
    }

    private Salon salon(Long salonId) {
        return salonRepository.findById(salonId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el salón"));
    }

    private static String nombre(Plan plan) {
        return plan == Plan.SOLO ? "Solo" : "Equipo";
    }

    private CobroResponse aRespuesta(Cobro c) {
        return CobroResponse.desde(c);
    }
}
