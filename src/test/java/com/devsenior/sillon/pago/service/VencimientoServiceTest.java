package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.salon.service.PlanService;
import com.devsenior.sillon.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class VencimientoServiceTest {

    @Test
    void vencer_buscaConHoyYLaGraciaYPasaCadaSalonAGratis() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("America/Bogota"));
        SalonRepository salonRepository = mock(SalonRepository.class);
        PlanService planService = new PlanService(
                new NegocioProperties(39900, 399000, 79900, 799000, 1000, 3000, 1, 14, 200),
                salonRepository, mock(UsuarioRepository.class), new SalonMapper(), clock);

        Salon prueba = new Salon();
        prueba.setPlan(Plan.EQUIPO);
        prueba.setPeriodo(Periodo.MENSUAL);
        prueba.setVigenteHasta(LocalDate.of(2026, 12, 3));
        prueba.setEnPrueba(true);
        prueba.setCreditosIa(120);
        when(salonRepository.buscarVencidos(LocalDate.of(2026, 12, 4), LocalDate.of(2026, 11, 27)))
                .thenReturn(List.of(prueba));

        int vencidos = new VencimientoService(salonRepository, planService, clock).vencer();

        assertEquals(1, vencidos);
        assertEquals(Plan.GRATIS, prueba.getPlan());
        assertNull(prueba.getPeriodo());
        assertNull(prueba.getVigenteHasta());
        assertEquals(0, prueba.getCreditosIa());
        assertFalse(prueba.isEnPrueba());
    }
}
