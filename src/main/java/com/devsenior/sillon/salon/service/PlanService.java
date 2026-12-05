package com.devsenior.sillon.salon.service;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.RecursoNoEncontradoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.salon.dto.AsignarPlanRequest;
import com.devsenior.sillon.salon.dto.PlanResponse;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.usuario.model.Rol;
import com.devsenior.sillon.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Catálogo de planes (R45) y cambio de plan de un salón (R47). */
@Service
public class PlanService {

    private final NegocioProperties negocio;
    private final SalonRepository salonRepository;
    private final UsuarioRepository usuarioRepository;
    private final SalonMapper salonMapper;
    private final Clock clock;

    public PlanService(NegocioProperties negocio, SalonRepository salonRepository,
                       UsuarioRepository usuarioRepository, SalonMapper salonMapper, Clock clock) {
        this.negocio = negocio;
        this.salonRepository = salonRepository;
        this.usuarioRepository = usuarioRepository;
        this.salonMapper = salonMapper;
        this.clock = clock;
    }

    public List<PlanResponse> listar() {
        return Arrays.stream(Plan.values()).map(this::describir).toList();
    }

    /**
     * Pone un plan a un salón y le da el cupo de IA completo de ese plan (R47). Orden de validación:
     * 1. El salón existe (404).
     * 2. Un plan pago trae periodo y una fecha de vigencia que no ya pasó (409).
     * 3. El plan permite los estilistas activos que tiene el salón (409).
     */
    @Transactional
    public SalonResponse asignar(Long salonId, AsignarPlanRequest request) {
        Salon salon = salonRepository.findById(salonId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el salón con id " + salonId));
        Plan plan = request.plan();
        boolean pago = plan != Plan.GRATIS;
        if (pago && (request.periodo() == null || request.vigenteHasta() == null)) {
            throw new ReglaNegocioException("Un plan pago necesita periodo y vigenteHasta");
        }
        if (pago && request.vigenteHasta().isBefore(LocalDate.now(clock))) {
            throw new ReglaNegocioException("La fecha de vigencia ya pasó");
        }
        validarEstilistas(salonId, plan);

        if (pago) {
            activar(salon, plan, request.periodo(), request.vigenteHasta());
        } else {
            pasarAGratis(salon);
        }
        return salonMapper.toResponse(salonRepository.save(salon));
    }

    /** 409 si el plan no permite los estilistas activos que tiene el salón (R9). */
    public void validarEstilistas(Long salonId, Plan plan) {
        OptionalInt maximo = negocio.maxEstilistas(plan);
        if (maximo.isPresent()) {
            long activos = usuarioRepository.countBySalonIdAndRolAndActivoTrue(salonId, Rol.ESTILISTA);
            if (activos > maximo.getAsInt()) {
                throw new ReglaNegocioException("El salón tiene " + activos + " estilistas activos y el plan "
                        + nombre(plan) + " permite " + maximo.getAsInt() + ". Desactiva a los demás primero");
            }
        }
    }

    /**
     * Pone un plan pago (asignado a mano o pagado) con su cupo de IA completo. Termina la prueba si había
     * y quita el cambio programado: el plan nuevo ya es el que quedó (R54).
     */
    public void activar(Salon salon, Plan plan, Periodo periodo, LocalDate vigenteHasta) {
        salon.setPlan(plan);
        salon.setPeriodo(periodo);
        salon.setVigenteHasta(vigenteHasta);
        salon.setCreditosIa(negocio.cupoIa(plan));
        salon.setEnPrueba(false);
        salon.programarCambio(null, null);
    }

    /** Vuelve a GRATIS sin borrar nada del salón: ni citas, ni clientes, ni equipo (R51). */
    public void pasarAGratis(Salon salon) {
        salon.setPlan(Plan.GRATIS);
        salon.setPeriodo(null);
        salon.setVigenteHasta(null);
        salon.setCreditosIa(0);
        salon.setEnPrueba(false);
        salon.setRenovacionAutomatica(false);
        salon.programarCambio(null, null);
    }

    private PlanResponse describir(Plan plan) {
        boolean gratis = plan == Plan.GRATIS;
        OptionalInt maximo = negocio.maxEstilistas(plan);
        return new PlanResponse(
                plan,
                nombre(plan),
                gratis ? null : negocio.precio(plan, Periodo.MENSUAL),
                gratis ? null : negocio.precio(plan, Periodo.ANUAL),
                maximo.isPresent() ? maximo.getAsInt() : null,
                negocio.cupoIa(plan) > 0);
    }

    public static String nombre(Plan plan) {
        return switch (plan) {
            case GRATIS -> "Gratis";
            case SOLO -> "Solo";
            case EQUIPO -> "Equipo";
        };
    }
}
