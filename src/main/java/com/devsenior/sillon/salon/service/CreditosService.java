package com.devsenior.sillon.salon.service;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.PagoRequeridoException;
import com.devsenior.sillon.compartido.excepcion.RecursoNoEncontradoException;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cupo de IA del salón (uso justo, R46): una unidad por respuesta. La IA solo está en los planes pagos.
 * Orden de toda funcionalidad con IA: validar → verificar el cupo → llamar a la IA → consumir → leer JSON → responder.
 */
@Service
public class CreditosService {

    private static final Logger log = LoggerFactory.getLogger(CreditosService.class);

    private final SalonRepository salonRepository;
    private final NegocioProperties negocio;

    public CreditosService(SalonRepository salonRepository, NegocioProperties negocio) {
        this.salonRepository = salonRepository;
        this.negocio = negocio;
    }

    /** 402 si el plan no incluye IA o si ya se usó el cupo del mes: la IA no se llama. */
    @Transactional(readOnly = true)
    public void verificar(Long salonId) {
        Salon salon = salonRepository.findById(salonId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el salón"));
        if (salon.getPlan() == Plan.GRATIS) {
            throw new PagoRequeridoException("La IA está incluida en los planes Solo y Equipo. "
                    + "Pásate a un plan pago para usarla");
        }
        if (salon.getCreditosIa() <= 0) {
            throw new PagoRequeridoException("Llegaste al límite de uso de IA de este mes. "
                    + "Se renueva el 1 del próximo mes");
        }
    }

    /** Descuenta una unidad del cupo (la IA ya respondió: los tokens ya se gastaron) y devuelve lo que queda. */
    @Transactional
    public int consumir(Long salonId) {
        if (salonRepository.consumirCredito(salonId) == 0) {
            throw new PagoRequeridoException("Llegaste al límite de uso de IA de este mes");
        }
        return salonRepository.findById(salonId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el salón"))
                .getCreditosIa();
    }

    /** El 1 de cada mes, a las 00:05 de Bogotá, cada salón recibe el cupo completo de su plan (R46). */
    @Scheduled(cron = "0 5 0 1 * *", zone = "America/Bogota")
    @Transactional
    public void renovarCupos() {
        for (Plan plan : Plan.values()) {
            int salones = salonRepository.renovarCupo(plan, negocio.cupoIa(plan));
            log.info("Cupo de IA renovado: plan {} → {} salones", plan, salones);
        }
        int enPrueba = salonRepository.renovarCupoPrueba(negocio.cupoIaPrueba());
        log.info("Cupo de IA renovado: prueba gratis → {} salones", enPrueba);
    }
}
