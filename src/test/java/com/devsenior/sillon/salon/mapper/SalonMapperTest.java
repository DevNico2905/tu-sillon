package com.devsenior.sillon.salon.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.model.ConfiguracionSalon;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SalonMapperTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);

    private final SalonMapper mapper =
            new SalonMapper(Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("America/Bogota")));
    private Salon salon;

    @BeforeEach
    void setUp() {
        salon = new Salon();
        salon.setConfiguracion(ConfiguracionSalon.porDefecto());
        salon.setPlan(Plan.SOLO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setRenovacionAutomatica(true);
    }

    @Test
    void alDia_elProximoCobroEsElUltimoDiaPagado() {
        salon.setVigenteHasta(HOY.plusDays(10));

        SalonResponse r = mapper.toResponse(salon);

        assertFalse(r.enGracia());
        assertEquals(HOY.plusDays(10), r.proximoCobro());
    }

    @Test
    void enGracia_elProximoCobroEsElSiguienteReintento() {
        salon.setVigenteHasta(HOY.minusDays(1));

        SalonResponse r = mapper.toResponse(salon);

        assertTrue(r.enGracia());
        assertEquals(HOY.plusDays(2), r.proximoCobro());
    }

    @Test
    void despuesDelUltimoReintento_oSinRenovacion_noHayProximoCobro() {
        salon.setVigenteHasta(HOY.minusDays(5));
        assertNull(mapper.toResponse(salon).proximoCobro());

        salon.setVigenteHasta(HOY.plusDays(10));
        salon.setRenovacionAutomatica(false);
        assertNull(mapper.toResponse(salon).proximoCobro());
    }

    @Test
    void enPrueba_noEstaEnGraciaNiTieneProximoCobro() {
        salon.setPlan(Plan.EQUIPO);
        salon.setVigenteHasta(HOY.minusDays(1));
        salon.setEnPrueba(true);

        SalonResponse r = mapper.toResponse(salon);

        assertFalse(r.enGracia());
        assertNull(r.proximoCobro());
    }
}
