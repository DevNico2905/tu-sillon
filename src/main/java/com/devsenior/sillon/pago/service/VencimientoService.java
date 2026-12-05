package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.model.Vigencia;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.salon.service.PlanService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Todos los días a las 00:10 de Bogotá pasa a GRATIS los planes vencidos (R51): pruebas y planes sin
 * renovación al día siguiente de vigenteHasta; planes con renovación, después de los días de gracia
 * (en ese tiempo RenovacionService reintenta el cobro, R52). No se borra nada del salón.
 */
@Service
public class VencimientoService {

    public static final int DIAS_GRACIA = Vigencia.DIAS_GRACIA;

    private static final Logger log = LoggerFactory.getLogger(VencimientoService.class);

    private final SalonRepository salonRepository;
    private final PlanService planService;
    private final Clock clock;

    public VencimientoService(SalonRepository salonRepository, PlanService planService, Clock clock) {
        this.salonRepository = salonRepository;
        this.planService = planService;
        this.clock = clock;
    }

    @Scheduled(cron = "0 10 0 * * *", zone = "America/Bogota")
    @Transactional
    public int vencer() {
        LocalDate hoy = LocalDate.now(clock);
        List<Salon> vencidos = salonRepository.buscarVencidos(hoy, hoy.minusDays(DIAS_GRACIA));
        vencidos.forEach(planService::pasarAGratis);
        if (!vencidos.isEmpty()) {
            log.info("{} salones pasaron a GRATIS por plan vencido", vencidos.size());
        }
        return vencidos.size();
    }
}
