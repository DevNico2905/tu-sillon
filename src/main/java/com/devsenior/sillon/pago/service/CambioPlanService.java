package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.RecursoNoEncontradoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.CambioPlanRequest;
import com.devsenior.sillon.pago.dto.CambioPlanResponse;
import com.devsenior.sillon.pago.dto.CobroResponse;
import com.devsenior.sillon.pago.dto.CotizacionCambioResponse;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cambio de plan con un plan pagado y vigente (R54):
 * - Subir (Solo a Equipo, o el mismo plan de mensual a anual): aplica de inmediato. Se cobra el plan nuevo menos
 *   lo no usado del actual y el ciclo nuevo empieza hoy.
 * - Bajar (Equipo a Solo, o de anual a mensual): se programa para el final del periodo, sin reembolso.
 * - Una subida cuyo cobro queda por debajo de {@link #MONTO_MINIMO} (por ejemplo, Solo anual a Equipo mensual)
 *   también se programa: no vale la pena cobrar centavos y el crédito no se pierde.
 */
@Service
public class CambioPlanService {

    /** Por debajo de esto, la subida se programa para el final del periodo en lugar de cobrarse. */
    public static final int MONTO_MINIMO = 5000;

    private final CobroRecurrente cobroRecurrente;
    private final CobroRepository cobroRepository;
    private final SalonRepository salonRepository;
    private final SalonMapper salonMapper;
    private final PlanService planService;
    private final WompiProperties wompiProperties;
    private final NegocioProperties negocio;
    private final Clock clock;

    public CambioPlanService(CobroRecurrente cobroRecurrente, CobroRepository cobroRepository,
                             SalonRepository salonRepository, SalonMapper salonMapper, PlanService planService,
                             WompiProperties wompiProperties, NegocioProperties negocio, Clock clock) {
        this.cobroRecurrente = cobroRecurrente;
        this.cobroRepository = cobroRepository;
        this.salonRepository = salonRepository;
        this.salonMapper = salonMapper;
        this.planService = planService;
        this.wompiProperties = wompiProperties;
        this.negocio = negocio;
        this.clock = clock;
    }

    /**
     * Orden de validación:
     * 1. El plan pedido es SOLO o EQUIPO (409; para bajar a Gratis se cancela la renovación).
     * 2. El salón tiene un plan pagado con Sillón, vigente y con renovación (409).
     * 3. El plan pedido es distinto del actual (409).
     * 4. No hay otro cobro en proceso (409).
     * 5. El plan pedido permite los estilistas activos del salón (409).
     * 6. Si toca cobrar, Wompi está configurado (503).
     */
    @Transactional
    public CambioPlanResponse cambiar(Long salonId, String correo, CambioPlanRequest request) {
        Salon salon = salon(salonId);
        CotizacionCambioResponse cotizacion = cotizar(salon, request);
        if (cotizacion.resultado() == CambioPlanResponse.Resultado.INMEDIATO) {
            if (!wompiProperties.configurada()) {
                throw new PagosNoDisponiblesException();
            }
            Cobro cobro = cobroRecurrente.cambiarPlan(salon, request.plan(), request.periodo(), cotizacion.monto(),
                    correo);
            return new CambioPlanResponse(CambioPlanResponse.Resultado.INMEDIATO, CobroResponse.desde(cobro),
                    salonMapper.toResponse(salon));
        }
        salon.programarCambio(request.plan(), request.periodo());
        return new CambioPlanResponse(CambioPlanResponse.Resultado.PROGRAMADO, null, salonMapper.toResponse(salon));
    }

    /**
     * Lo que pasaría con el cambio, sin cobrar ni cambiar nada (R54): el front lo muestra antes de confirmar.
     * Mismas validaciones que {@link #cambiar}, salvo la configuración de Wompi.
     */
    @Transactional(readOnly = true)
    public CotizacionCambioResponse cotizar(Long salonId, CambioPlanRequest request) {
        return cotizar(salon(salonId), request);
    }

    private CotizacionCambioResponse cotizar(Salon salon, CambioPlanRequest request) {
        Plan plan = request.plan();
        Periodo periodo = request.periodo();
        LocalDate hoy = LocalDate.now(clock);
        if (plan == Plan.GRATIS) {
            throw new ReglaNegocioException("Para volver a Gratis cancela la renovación: tu plan sigue hasta que venza");
        }
        exigirPlanPagadoVigente(salon, hoy);
        if (salon.getPlan() == plan && salon.getPeriodo() == periodo) {
            throw new ReglaNegocioException("Ya tienes ese plan");
        }
        if (cobroRepository.existsBySalonIdAndEstado(salon.getId(), EstadoCobro.PENDIENTE)) {
            throw new ReglaNegocioException("Ya tienes un pago en proceso. Espera a que termine");
        }
        planService.validarEstilistas(salon.getId(), plan);

        int precio = negocio.precio(plan, periodo);
        if (esSubida(salon.getPlan(), salon.getPeriodo(), plan, periodo)) {
            int credito = Vigencia.credito(negocio.precio(salon.getPlan(), salon.getPeriodo()),
                    salon.getVigenteHasta(), salon.getPeriodo(), hoy);
            int monto = precio - credito;
            if (monto >= MONTO_MINIMO) {
                return new CotizacionCambioResponse(CambioPlanResponse.Resultado.INMEDIATO, plan, periodo, precio,
                        credito, monto, hoy);
            }
        }
        return new CotizacionCambioResponse(CambioPlanResponse.Resultado.PROGRAMADO, plan, periodo, precio, 0, 0,
                salon.getVigenteHasta().plusDays(1));
    }

    /** Quita el cambio programado: la renovación vuelve a cobrar el plan actual. */
    @Transactional
    public SalonResponse cancelar(Long salonId) {
        Salon salon = salon(salonId);
        if (!salon.tieneCambioProgramado()) {
            throw new ReglaNegocioException("No tienes un cambio de plan programado");
        }
        salon.programarCambio(null, null);
        return salonMapper.toResponse(salon);
    }

    /** Subir es pasar a un plan mayor, o quedarse en el mismo plan y pasar de mensual a anual. */
    static boolean esSubida(Plan actual, Periodo periodoActual, Plan nuevo, Periodo periodoNuevo) {
        if (nuevo != actual) {
            return nuevo.ordinal() > actual.ordinal();
        }
        return periodoActual == Periodo.MENSUAL && periodoNuevo == Periodo.ANUAL;
    }

    private void exigirPlanPagadoVigente(Salon salon, LocalDate hoy) {
        if (!salon.tienePlanPagado() || salon.getVigenteHasta().isBefore(hoy)) {
            throw new ReglaNegocioException(Vigencia.enGracia(salon.getVigenteHasta(), hoy) && salon.tienePlanPagado()
                    ? "Tu último pago no pasó. Actualiza tu medio de pago antes de cambiar de plan"
                    : "Para cambiar de plan necesitas un plan pagado y vigente. Contrata uno primero");
        }
        if (salon.getFuentePagoId() == null || salon.getTipoMedioPago() == null) {
            throw new ReglaNegocioException("Tu plan lo asignó el equipo de Sillón. Escríbenos para cambiarlo");
        }
        if (!salon.isRenovacionAutomatica()) {
            throw new ReglaNegocioException("Tu plan termina el " + salon.getVigenteHasta()
                    + " y no se renueva. Reanuda la renovación para cambiar de plan");
        }
    }

    private Salon salon(Long salonId) {
        return salonRepository.findById(salonId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el salón"));
    }
}
