package com.devsenior.sillon.salon.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.RecursoNoEncontradoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.salon.dto.AsignarPlanRequest;
import com.devsenior.sillon.salon.dto.PlanResponse;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.ConfiguracionSalon;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.usuario.model.Rol;
import com.devsenior.sillon.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlanServiceTest {

    /** 4 dic 2026 en Bogotá. */
    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);

    @Mock
    private SalonRepository salonRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private final NegocioProperties negocio = new NegocioProperties(39900, 399000, 79900, 799000, 1000, 3000, 1, 14, 200);
    private PlanService planService;
    private Salon salon;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("America/Bogota"));
        planService = new PlanService(negocio, salonRepository, usuarioRepository, new SalonMapper(), clock);
        salon = new Salon();
        salon.setId(1L);
        salon.setPlan(Plan.GRATIS);
        salon.setConfiguracion(ConfiguracionSalon.porDefecto());
    }

    @Test
    void listar_publicaLosTresPlanesConPreciosYLimitesDeLaConfiguracion() {
        List<PlanResponse> planes = planService.listar();

        assertEquals(List.of(Plan.GRATIS, Plan.SOLO, Plan.EQUIPO), planes.stream().map(PlanResponse::plan).toList());

        PlanResponse gratis = planes.get(0);
        assertNull(gratis.precioMensual());
        assertNull(gratis.maxEstilistas());
        assertFalse(gratis.incluyeIa());

        PlanResponse solo = planes.get(1);
        assertEquals(39900, solo.precioMensual());
        assertEquals(399000, solo.precioAnual());
        assertEquals(1, solo.maxEstilistas());
        assertTrue(solo.incluyeIa());

        PlanResponse equipo = planes.get(2);
        assertEquals(79900, equipo.precioMensual());
        assertNull(equipo.maxEstilistas());
    }

    @Test
    void precio_gratisNoTienePrecio() {
        assertEquals(799000, negocio.precio(Plan.EQUIPO, Periodo.ANUAL));
        assertThrows(IllegalArgumentException.class, () -> negocio.precio(Plan.GRATIS, Periodo.MENSUAL));
    }

    @Test
    void asignar_planPago_guardaPeriodoVigenciaYCupoCompleto() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(usuarioRepository.countBySalonIdAndRolAndActivoTrue(1L, Rol.ESTILISTA)).thenReturn(1L);
        when(salonRepository.save(any(Salon.class))).thenAnswer(inv -> inv.getArgument(0));

        SalonResponse respuesta = planService.asignar(1L,
                new AsignarPlanRequest(Plan.SOLO, Periodo.MENSUAL, HOY.plusDays(15)));

        assertEquals(Plan.SOLO, respuesta.plan());
        assertEquals(Periodo.MENSUAL, respuesta.periodo());
        assertEquals(HOY.plusDays(15), respuesta.vigenteHasta());
        assertEquals(1000, respuesta.creditosIa());
    }

    @Test
    void asignar_gratis_borraPeriodoYVigencia() {
        salon.setPlan(Plan.EQUIPO);
        salon.setPeriodo(Periodo.ANUAL);
        salon.setVigenteHasta(HOY.plusDays(100));
        salon.setCreditosIa(2500);
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(salonRepository.save(any(Salon.class))).thenAnswer(inv -> inv.getArgument(0));

        SalonResponse respuesta = planService.asignar(1L, new AsignarPlanRequest(Plan.GRATIS, Periodo.ANUAL, HOY));

        assertNull(respuesta.periodo());
        assertNull(respuesta.vigenteHasta());
        assertEquals(0, respuesta.creditosIa());
    }

    @Test
    void asignar_planPagoSinPeriodoOConFechaPasada_lanza409() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));

        assertThrows(ReglaNegocioException.class,
                () -> planService.asignar(1L, new AsignarPlanRequest(Plan.EQUIPO, null, HOY)));
        assertThrows(ReglaNegocioException.class,
                () -> planService.asignar(1L, new AsignarPlanRequest(Plan.EQUIPO, Periodo.MENSUAL, HOY.minusDays(1))));
        verify(salonRepository, never()).save(any());
    }

    @Test
    void asignar_soloConDosEstilistasActivos_lanza409() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(usuarioRepository.countBySalonIdAndRolAndActivoTrue(1L, Rol.ESTILISTA)).thenReturn(2L);

        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> planService.asignar(1L, new AsignarPlanRequest(Plan.SOLO, Periodo.MENSUAL, HOY.plusDays(30))));

        assertTrue(error.getMessage().contains("2 estilistas activos"));
        verify(salonRepository, never()).save(any());
    }

    @Test
    void asignar_salonInexistente_lanza404() {
        when(salonRepository.findById(9L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class,
                () -> planService.asignar(9L, new AsignarPlanRequest(Plan.GRATIS, null, null)));
    }
}
