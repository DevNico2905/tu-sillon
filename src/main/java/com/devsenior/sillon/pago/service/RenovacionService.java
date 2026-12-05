package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.ResumenCobrosResponse;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.model.Vigencia;
import com.devsenior.sillon.salon.repository.SalonRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Todos los días a las 06:00 de Bogotá (R52):
 * 1. Le pregunta a Wompi por los cobros que siguen en proceso (respaldo del webhook).
 * 2. Renueva los salones cuyo ciclo termina hoy o que están en el día 1, 3 o 5 de gracia.
 * Cada salón se cobra en su propia transacción: un error en uno no detiene a los demás.
 */
@Service
public class RenovacionService {

    private static final Logger log = LoggerFactory.getLogger(RenovacionService.class);

    private final CobroRecurrente cobroRecurrente;
    private final CobroRepository cobroRepository;
    private final SalonRepository salonRepository;
    private final WompiProperties wompiProperties;
    private final Clock clock;

    public RenovacionService(CobroRecurrente cobroRecurrente, CobroRepository cobroRepository,
                             SalonRepository salonRepository, WompiProperties wompiProperties, Clock clock) {
        this.cobroRecurrente = cobroRecurrente;
        this.cobroRepository = cobroRepository;
        this.salonRepository = salonRepository;
        this.wompiProperties = wompiProperties;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 6 * * *", zone = "America/Bogota")
    public void programado() {
        ejecutar();
    }

    /** También lo llama el ADMIN a mano, por ejemplo después de una caída (R55). Devuelve vencidos = 0. */
    public ResumenCobrosResponse ejecutar() {
        if (!wompiProperties.configurada()) {
            log.warn("Renovaciones omitidas: Wompi no está configurado");
            return new ResumenCobrosResponse(0, 0, 0, 0, 0, 0);
        }
        int resueltos = revisarPendientes();

        LocalDate hoy = LocalDate.now(clock);
        int ultimoDiaDeIntento = Vigencia.DIAS_DE_INTENTO.get(Vigencia.DIAS_DE_INTENTO.size() - 1);
        List<Long> salones = salonRepository.buscarParaRenovar(hoy.minusDays(ultimoDiaDeIntento), hoy);
        Map<EstadoCobro, Integer> resultados = new EnumMap<>(EstadoCobro.class);
        int intentadas = 0;
        for (Long salonId : salones) {
            try {
                Optional<EstadoCobro> estado = cobroRecurrente.renovarSiToca(salonId, hoy);
                if (estado.isPresent()) {
                    intentadas++;
                    resultados.merge(estado.get(), 1, Integer::sum);
                }
            } catch (RuntimeException ex) {
                log.error("No se pudo renovar el salón {}", salonId, ex);
            }
        }
        ResumenCobrosResponse resumen = new ResumenCobrosResponse(resueltos, intentadas,
                resultados.getOrDefault(EstadoCobro.APROBADO, 0),
                resultados.getOrDefault(EstadoCobro.RECHAZADO, 0),
                resultados.getOrDefault(EstadoCobro.PENDIENTE, 0), 0);
        if (intentadas > 0 || resueltos > 0) {
            log.info("Renovaciones: {}", resumen);
        }
        return resumen;
    }

    private int revisarPendientes() {
        int resueltos = 0;
        for (Cobro cobro : cobroRepository.findByEstadoOrderByIdAsc(EstadoCobro.PENDIENTE)) {
            try {
                if (cobroRecurrente.revisarPendiente(cobro.getId())) {
                    resueltos++;
                }
            } catch (RuntimeException ex) {
                log.warn("No se pudo revisar el cobro {}: {}", cobro.getReferencia(), ex.getMessage());
            }
        }
        return resueltos;
    }
}
