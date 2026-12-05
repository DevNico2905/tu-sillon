package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.CambioPlanRequest;
import com.devsenior.sillon.pago.dto.CambioPlanResponse;
import com.devsenior.sillon.pago.dto.CotizacionCambioResponse;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.pago.model.OrigenCobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.ConfiguracionSalon;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.salon.service.PlanService;
import com.devsenior.sillon.usuario.model.Rol;
import com.devsenior.sillon.usuario.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CambioPlanServiceTest {

    /** Ciclo de Solo mensual del 1 al 30 de noviembre: el 16 quedan 15 de 30 días. */
    private static final LocalDate HOY = LocalDate.of(2026, 11, 16);

    @Mock
    private ClienteWompi wompi;
    @Mock
    private CobroRepository cobroRepository;
    @Mock
    private SalonRepository salonRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private final NegocioProperties negocio = new NegocioProperties(39900, 399000, 79900, 799000, 1000, 3000, 1, 14, 200);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-16T15:00:00Z"), ZoneId.of("America/Bogota"));
    private CambioPlanService servicio;
    private Salon salon;

    @BeforeEach
    void setUp() {
        PlanService planService = new PlanService(negocio, salonRepository, usuarioRepository, new SalonMapper(), clock);
        CobroRecurrente recurrente = new CobroRecurrente(wompi, new ResolucionCobro(planService, clock),
                cobroRepository, salonRepository, usuarioRepository, negocio, clock);
        servicio = new CambioPlanService(recurrente, cobroRepository, salonRepository, new SalonMapper(clock),
                planService, new WompiProperties("https://x", "pub_test_x", "prv_test_x", "ev", "int", 5), negocio, clock);
        salon = new Salon();
        salon.setId(1L);
        salon.setPlan(Plan.SOLO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(LocalDate.of(2026, 11, 30));
        salon.setDiaCorte(1);
        salon.setRenovacionAutomatica(true);
        salon.setFuentePagoId(3891L);
        salon.setTipoMedioPago(MedioPago.CARD);
        salon.setMedioPago("VISA •••• 4242");
        salon.setConfiguracion(ConfiguracionSalon.porDefecto());
    }

    private CambioPlanResponse cambiar(Plan plan, Periodo periodo) {
        return servicio.cambiar(1L, "d@n.co", new CambioPlanRequest(plan, periodo));
    }

    private void sinPagosEnProceso() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(false);
    }

    @Test
    void subir_deSoloAEquipo_cobraElPlanNuevoMenosLoNoUsadoYEmpiezaHoy() {
        sinPagosEnProceso();
        when(wompi.cobrar(eq(3891L), eq(MedioPago.CARD), eq(59950), eq("d@n.co"), anyString()))
                .thenReturn(new ClienteWompi.Transaccion("t-1", "APPROVED", null));

        CambioPlanResponse respuesta = cambiar(Plan.EQUIPO, Periodo.MENSUAL);

        assertEquals(CambioPlanResponse.Resultado.INMEDIATO, respuesta.resultado());
        assertEquals(59950, respuesta.cobro().monto());
        assertEquals(OrigenCobro.CAMBIO_PLAN, respuesta.cobro().origen());
        assertEquals(Plan.EQUIPO, respuesta.salon().plan());
        assertEquals(LocalDate.of(2026, 12, 15), respuesta.salon().vigenteHasta());
        assertEquals(16, salon.getDiaCorte());
    }

    @Test
    void subir_deMensualAAnual_enElMismoPlan_tambienEsInmediato() {
        sinPagosEnProceso();
        when(wompi.cobrar(anyLong(), any(), eq(399000 - 19950), anyString(), anyString()))
                .thenReturn(new ClienteWompi.Transaccion("t-1", "PENDING", null));

        CambioPlanResponse respuesta = cambiar(Plan.SOLO, Periodo.ANUAL);

        assertEquals(CambioPlanResponse.Resultado.INMEDIATO, respuesta.resultado());
        assertEquals(EstadoCobro.PENDIENTE, respuesta.cobro().estado());
        assertEquals(Periodo.MENSUAL, salon.getPeriodo());
    }

    @Test
    void bajar_deEquipoASolo_seProgramaParaElFinalDelPeriodoSinCobrar() {
        salon.setPlan(Plan.EQUIPO);
        sinPagosEnProceso();
        when(usuarioRepository.countBySalonIdAndRolAndActivoTrue(1L, Rol.ESTILISTA)).thenReturn(1L);

        CambioPlanResponse respuesta = cambiar(Plan.SOLO, Periodo.MENSUAL);

        assertEquals(CambioPlanResponse.Resultado.PROGRAMADO, respuesta.resultado());
        assertNull(respuesta.cobro());
        assertEquals(Plan.EQUIPO, respuesta.salon().plan());
        assertEquals(Plan.SOLO, respuesta.salon().planSiguiente());
        assertEquals(Periodo.MENSUAL, respuesta.salon().periodoSiguiente());
        verify(wompi, never()).cobrar(anyLong(), any(), anyInt(), anyString(), anyString());
    }

    @Test
    void bajar_aSoloConDosEstilistasActivos_lanza409() {
        salon.setPlan(Plan.EQUIPO);
        sinPagosEnProceso();
        when(usuarioRepository.countBySalonIdAndRolAndActivoTrue(1L, Rol.ESTILISTA)).thenReturn(2L);

        assertThrows(ReglaNegocioException.class, () -> cambiar(Plan.SOLO, Periodo.MENSUAL));
        assertFalse(salon.tieneCambioProgramado());
    }

    @Test
    void subidaQueCasiNoCuesta_seProgramaEnLugarDeCobrar() {
        // Solo anual recién pagado vale más que un mes de Equipo: no hay nada que cobrar hoy
        salon.setPeriodo(Periodo.ANUAL);
        salon.setVigenteHasta(LocalDate.of(2027, 10, 31));
        sinPagosEnProceso();

        CambioPlanResponse respuesta = cambiar(Plan.EQUIPO, Periodo.MENSUAL);

        assertEquals(CambioPlanResponse.Resultado.PROGRAMADO, respuesta.resultado());
        assertEquals(Plan.EQUIPO, salon.getPlanSiguiente());
        verify(wompi, never()).cobrar(anyLong(), any(), anyInt(), anyString(), anyString());
    }

    @Test
    void validaciones_lanzan409() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        assertThrows(ReglaNegocioException.class, () -> cambiar(Plan.GRATIS, Periodo.MENSUAL));
        assertThrows(ReglaNegocioException.class, () -> cambiar(Plan.SOLO, Periodo.MENSUAL));

        salon.setVigenteHasta(HOY.minusDays(2));
        ReglaNegocioException enGracia = assertThrows(ReglaNegocioException.class,
                () -> cambiar(Plan.EQUIPO, Periodo.MENSUAL));
        assertTrue(enGracia.getMessage().contains("Actualiza tu medio de pago"));

        salon.setVigenteHasta(HOY.plusDays(10));
        salon.setRenovacionAutomatica(false);
        assertThrows(ReglaNegocioException.class, () -> cambiar(Plan.EQUIPO, Periodo.MENSUAL));

        salon.setRenovacionAutomatica(true);
        salon.setFuentePagoId(null);
        ReglaNegocioException asignado = assertThrows(ReglaNegocioException.class,
                () -> cambiar(Plan.EQUIPO, Periodo.MENSUAL));
        assertTrue(asignado.getMessage().contains("equipo de Sillón"));
    }

    @Test
    void conOtroPagoEnProceso_lanza409() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(true);

        assertThrows(ReglaNegocioException.class, () -> cambiar(Plan.EQUIPO, Periodo.MENSUAL));
    }

    @Test
    void cancelar_quitaElCambioProgramado() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        assertThrows(ReglaNegocioException.class, () -> servicio.cancelar(1L));

        salon.programarCambio(Plan.SOLO, Periodo.ANUAL);
        assertNull(servicio.cancelar(1L).planSiguiente());
    }

    @Test
    void esSubida_planMayorOMensualAAnual() {
        assertTrue(CambioPlanService.esSubida(Plan.SOLO, Periodo.MENSUAL, Plan.EQUIPO, Periodo.MENSUAL));
        assertTrue(CambioPlanService.esSubida(Plan.SOLO, Periodo.ANUAL, Plan.EQUIPO, Periodo.MENSUAL));
        assertTrue(CambioPlanService.esSubida(Plan.SOLO, Periodo.MENSUAL, Plan.SOLO, Periodo.ANUAL));
        assertFalse(CambioPlanService.esSubida(Plan.EQUIPO, Periodo.MENSUAL, Plan.SOLO, Periodo.ANUAL));
        assertFalse(CambioPlanService.esSubida(Plan.EQUIPO, Periodo.ANUAL, Plan.EQUIPO, Periodo.MENSUAL));
    }

    @Test
    void cotizar_subida_diceCuantoSeCobraHoySinCobrarNiCambiarNada() {
        sinPagosEnProceso();

        CotizacionCambioResponse c = servicio.cotizar(1L, new CambioPlanRequest(Plan.EQUIPO, Periodo.MENSUAL));

        assertEquals(CambioPlanResponse.Resultado.INMEDIATO, c.resultado());
        assertEquals(79900, c.precio());
        assertEquals(19950, c.credito());
        assertEquals(59950, c.monto());
        assertEquals(HOY, c.aplicaDesde());
        assertEquals(Plan.SOLO, salon.getPlan());
        verify(wompi, never()).cobrar(anyLong(), any(), anyInt(), anyString(), anyString());
    }

    @Test
    void cotizar_bajada_diceDesdeCuandoAplicaYQueNoSeCobraHoy() {
        salon.setPlan(Plan.EQUIPO);
        sinPagosEnProceso();
        when(usuarioRepository.countBySalonIdAndRolAndActivoTrue(1L, Rol.ESTILISTA)).thenReturn(1L);

        CotizacionCambioResponse c = servicio.cotizar(1L, new CambioPlanRequest(Plan.SOLO, Periodo.MENSUAL));

        assertEquals(CambioPlanResponse.Resultado.PROGRAMADO, c.resultado());
        assertEquals(39900, c.precio());
        assertEquals(0, c.monto());
        assertEquals(LocalDate.of(2026, 12, 1), c.aplicaDesde());
        assertFalse(salon.tieneCambioProgramado());
    }
}
