package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.devsenior.sillon.pago.dto.CobroResponse;
import com.devsenior.sillon.pago.dto.SuscripcionRequest;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.ConfiguracionSalon;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PagoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);

    @Mock
    private ClienteWompi wompi;
    @Mock
    private CobroRepository cobroRepository;
    @Mock
    private SalonRepository salonRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private final NegocioProperties negocio = new NegocioProperties(39900, 399000, 79900, 799000, 1000, 3000, 1, 14, 200);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("America/Bogota"));
    private PagoService pagoService;
    private Salon salon;

    @BeforeEach
    void setUp() {
        pagoService = servicio(new WompiProperties("https://x", "pub_test_x", "prv_test_x", "ev", "int", 5));
        salon = new Salon();
        salon.setId(1L);
        salon.setPlan(Plan.GRATIS);
        salon.setConfiguracion(ConfiguracionSalon.porDefecto());
    }

    private PagoService servicio(WompiProperties propiedades) {
        PlanService planService = new PlanService(negocio, salonRepository, usuarioRepository, new SalonMapper(), clock);
        return new PagoService(wompi, propiedades, new ResolucionCobro(planService, clock), cobroRepository,
                salonRepository, new SalonMapper(), planService, negocio, clock);
    }

    private SuscripcionRequest pedido(Plan plan, Periodo periodo) {
        return new SuscripcionRequest(plan, periodo, MedioPago.CARD, "tok_test_1", "acep", "datos", "VISA •••• 4242");
    }

    @Test
    void suscribir_creaFuenteCobraElPrecioDelBackendYGuardaElCobroPendiente() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(false);
        when(wompi.crearFuente(MedioPago.CARD, "tok_test_1", "dueno@navaja.co", "acep", "datos")).thenReturn(3891L);
        when(wompi.cobrar(eq(3891L), eq(MedioPago.CARD), eq(799000), eq("dueno@navaja.co"), anyString()))
                .thenReturn(new ClienteWompi.Transaccion("15113-1", "PENDING", null));

        CobroResponse cobro = pagoService.suscribir(1L, "dueno@navaja.co", pedido(Plan.EQUIPO, Periodo.ANUAL));

        assertEquals(EstadoCobro.PENDIENTE, cobro.estado());
        assertEquals(799000, cobro.monto());
        assertTrue(cobro.referencia().startsWith("SILLON-1-"));
        ArgumentCaptor<Cobro> guardado = ArgumentCaptor.forClass(Cobro.class);
        verify(cobroRepository).save(guardado.capture());
        assertEquals("15113-1", guardado.getValue().getWompiTransaccionId());
        assertEquals(3891L, guardado.getValue().getFuentePagoId());
        assertEquals(Plan.GRATIS, salon.getPlan());
    }

    @Test
    void suscribir_conPlanPagadoVigente_lanza409SinLlamarAWompi() {
        salon.setPlan(Plan.SOLO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(HOY.plusDays(10));
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));

        assertThrows(ReglaNegocioException.class,
                () -> pagoService.suscribir(1L, "d@n.co", pedido(Plan.EQUIPO, Periodo.MENSUAL)));
        verify(wompi, never()).crearFuente(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void suscribir_durantePrueba_sePuedePagar() {
        salon.setPlan(Plan.EQUIPO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(HOY.plusDays(10));
        salon.setEnPrueba(true);
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(false);
        when(wompi.crearFuente(any(), anyString(), anyString(), anyString(), anyString())).thenReturn(1L);
        when(wompi.cobrar(anyLong(), any(), anyInt(), anyString(), anyString()))
                .thenReturn(new ClienteWompi.Transaccion("t", "APPROVED", null));

        CobroResponse cobro = pagoService.suscribir(1L, "d@n.co", pedido(Plan.EQUIPO, Periodo.MENSUAL));

        assertEquals(EstadoCobro.APROBADO, cobro.estado());
        assertEquals(false, salon.isEnPrueba());
    }

    @Test
    void suscribir_conOtroPagoEnProceso_oPlanGratis_lanza409() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(true);

        assertThrows(ReglaNegocioException.class,
                () -> pagoService.suscribir(1L, "d@n.co", pedido(Plan.SOLO, Periodo.MENSUAL)));
        assertThrows(ReglaNegocioException.class,
                () -> pagoService.suscribir(1L, "d@n.co", pedido(Plan.GRATIS, Periodo.MENSUAL)));
    }

    @Test
    void suscribir_sinLlavesDeWompi_lanza503() {
        PagoService sinLlaves = servicio(new WompiProperties("https://x", "pub_test_sin_configurar",
                "prv_test_sin_configurar", "ev", "int", 5));
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(false);

        assertThrows(PagosNoDisponiblesException.class,
                () -> sinLlaves.suscribir(1L, "d@n.co", pedido(Plan.EQUIPO, Periodo.MENSUAL)));
    }

    @Test
    void consultar_cobroPendiente_lePreguntaAWompiYLoResuelve() {
        Cobro cobro = new Cobro();
        cobro.setSalon(salon);
        cobro.setPlan(Plan.SOLO);
        cobro.setPeriodo(Periodo.MENSUAL);
        cobro.setFuentePagoId(7L);
        cobro.setEstado(EstadoCobro.PENDIENTE);
        cobro.setWompiTransaccionId("t-9");
        when(cobroRepository.findByIdAndSalonId(5L, 1L)).thenReturn(Optional.of(cobro));
        when(wompi.consultar("t-9")).thenReturn(new ClienteWompi.Transaccion("t-9", "APPROVED", null));

        CobroResponse respuesta = pagoService.consultar(1L, 5L);

        assertEquals(EstadoCobro.APROBADO, respuesta.estado());
        assertEquals(Plan.SOLO, salon.getPlan());
    }

    @Test
    void iniciarPrueba_daEquipoPor14DiasConCupoReducido() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));

        SalonResponse respuesta = pagoService.iniciarPrueba(1L);

        assertEquals(Plan.EQUIPO, respuesta.plan());
        assertEquals(HOY.plusDays(13), respuesta.vigenteHasta());
        assertEquals(200, respuesta.creditosIa());
        assertTrue(respuesta.enPrueba());
        assertTrue(respuesta.pruebaUsada());
    }

    @Test
    void iniciarPrueba_unaSolaVezYSoloDesdeGratis() {
        salon.setPruebaUsada(true);
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));

        ReglaNegocioException error = assertThrows(ReglaNegocioException.class, () -> pagoService.iniciarPrueba(1L));
        assertEquals("Ya usaste tu prueba gratis", error.getMessage());

        salon.setPruebaUsada(false);
        salon.setPlan(Plan.SOLO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(HOY.plusDays(5));
        assertThrows(ReglaNegocioException.class, () -> pagoService.iniciarPrueba(1L));
    }

    @Test
    void cancelarRenovacion_sinRenovacionActiva_lanza409() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));

        assertThrows(ReglaNegocioException.class, () -> pagoService.cancelarRenovacion(1L));
    }
}
