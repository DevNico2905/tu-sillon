package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.ResumenCobrosResponse;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.repository.SalonRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RenovacionServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);

    @Mock
    private CobroRecurrente cobroRecurrente;
    @Mock
    private CobroRepository cobroRepository;
    @Mock
    private SalonRepository salonRepository;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("America/Bogota"));

    private RenovacionService servicio(String llavePrivada) {
        return new RenovacionService(cobroRecurrente, cobroRepository, salonRepository,
                new WompiProperties("https://x", "pub_test_x", llavePrivada, "ev", "int", 5), clock);
    }

    @Test
    void revisaPendientesYRenuevaCadaSalon_unErrorNoDetieneALosDemas() {
        Cobro pendiente = new Cobro();
        pendiente.setId(20L);
        when(cobroRepository.findByEstadoOrderByIdAsc(EstadoCobro.PENDIENTE)).thenReturn(List.of(pendiente));
        when(cobroRecurrente.revisarPendiente(20L)).thenReturn(true);
        when(salonRepository.buscarParaRenovar(HOY.minusDays(5), HOY)).thenReturn(List.of(1L, 2L, 3L, 4L));
        when(cobroRecurrente.renovarSiToca(1L, HOY)).thenReturn(Optional.of(EstadoCobro.APROBADO));
        when(cobroRecurrente.renovarSiToca(2L, HOY)).thenThrow(new IllegalStateException("sin dueño"));
        when(cobroRecurrente.renovarSiToca(3L, HOY)).thenReturn(Optional.empty());
        when(cobroRecurrente.renovarSiToca(4L, HOY)).thenReturn(Optional.of(EstadoCobro.RECHAZADO));

        ResumenCobrosResponse resumen = servicio("prv_test_x").ejecutar();

        assertEquals(new ResumenCobrosResponse(1, 2, 1, 1, 0, 0), resumen);
    }

    @Test
    void sinLlavesDeWompi_noHaceNada() {
        ResumenCobrosResponse resumen = servicio("prv_test_sin_configurar").ejecutar();

        assertEquals(new ResumenCobrosResponse(0, 0, 0, 0, 0, 0), resumen);
        verifyNoInteractions(cobroRepository, salonRepository);
        verify(cobroRecurrente, never()).renovarSiToca(any(), any());
    }
}
