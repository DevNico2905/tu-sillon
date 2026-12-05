package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.devsenior.sillon.compartido.excepcion.PasarelaPagoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.pago.model.OrigenCobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import com.devsenior.sillon.salon.mapper.SalonMapper;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import com.devsenior.sillon.salon.service.PlanService;
import com.devsenior.sillon.usuario.model.Rol;
import com.devsenior.sillon.usuario.model.Usuario;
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
class CobroRecurrenteTest {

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
    private CobroRecurrente cobroRecurrente;
    private Salon salon;

    @BeforeEach
    void setUp() {
        PlanService planService = new PlanService(negocio, salonRepository, usuarioRepository, new SalonMapper(), clock);
        cobroRecurrente = new CobroRecurrente(wompi, new ResolucionCobro(planService, clock), cobroRepository,
                salonRepository, usuarioRepository, negocio, clock);
        salon = new Salon();
        salon.setId(1L);
        salon.setPlan(Plan.SOLO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(HOY);
        salon.setDiaCorte(5);
        salon.setCreditosIa(400);
        salon.setRenovacionAutomatica(true);
        salon.setFuentePagoId(3891L);
        salon.setTipoMedioPago(MedioPago.CARD);
        salon.setMedioPago("VISA •••• 4242");
    }

    /** Los chequeos que pasa un salón al que hoy le toca renovar. */
    private void tocaRenovar(long intentosPrevios) {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndOrigenAndCicloHastaAndEstadoIn(eq(1L), eq(OrigenCobro.RENOVACION),
                eq(salon.getVigenteHasta()), any())).thenReturn(false);
        when(cobroRepository.existsBySalonIdAndOrigenAndFechaCreacionGreaterThanEqual(1L, OrigenCobro.RENOVACION,
                HOY.atStartOfDay())).thenReturn(false);
        when(cobroRepository.existsBySalonIdAndEstado(1L, EstadoCobro.PENDIENTE)).thenReturn(false);
        when(cobroRepository.countBySalonIdAndOrigenAndCicloHasta(1L, OrigenCobro.RENOVACION, salon.getVigenteHasta()))
                .thenReturn(intentosPrevios);
        Usuario dueno = new Usuario();
        dueno.setEmail("dueno@navaja.co");
        when(usuarioRepository.findFirstBySalonIdAndRolOrderByIdAsc(1L, Rol.DUENO)).thenReturn(Optional.of(dueno));
    }

    private Cobro cobroGuardado() {
        ArgumentCaptor<Cobro> captor = ArgumentCaptor.forClass(Cobro.class);
        verify(cobroRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void elUltimoDiaPagado_cobraElPlanConLaFuenteGuardadaYRenuevaSinCorrerElCorte() {
        tocaRenovar(0);
        when(wompi.cobrar(eq(3891L), eq(MedioPago.CARD), eq(39900), eq("dueno@navaja.co"), anyString()))
                .thenReturn(new ClienteWompi.Transaccion("t-1", "APPROVED", null));

        assertEquals(Optional.of(EstadoCobro.APROBADO), cobroRecurrente.renovarSiToca(1L, HOY));

        Cobro cobro = cobroGuardado();
        assertEquals(OrigenCobro.RENOVACION, cobro.getOrigen());
        assertEquals(HOY, cobro.getCicloHasta());
        assertEquals(1, cobro.getIntento());
        assertEquals(LocalDate.of(2027, 1, 4), salon.getVigenteHasta());
        assertEquals(400, salon.getCreditosIa());
    }

    @Test
    void conCambioProgramado_cobraElPlanNuevo() {
        salon.setPlan(Plan.EQUIPO);
        salon.programarCambio(Plan.SOLO, Periodo.ANUAL);
        tocaRenovar(0);
        when(wompi.cobrar(eq(3891L), eq(MedioPago.CARD), eq(399000), anyString(), anyString()))
                .thenReturn(new ClienteWompi.Transaccion("t-1", "APPROVED", null));

        cobroRecurrente.renovarSiToca(1L, HOY);

        assertEquals(Plan.SOLO, salon.getPlan());
        assertEquals(Periodo.ANUAL, salon.getPeriodo());
        assertNull(salon.getPlanSiguiente());
    }

    @Test
    void wompiRechazaLosDatos_elCobroQuedaRechazadoYCuentaComoIntento() {
        salon.setVigenteHasta(HOY.minusDays(3));
        tocaRenovar(2);
        when(wompi.cobrar(anyLong(), any(), anyInt(), anyString(), anyString()))
                .thenThrow(new ReglaNegocioException("Wompi no aceptó el medio de pago"));

        assertEquals(Optional.of(EstadoCobro.RECHAZADO), cobroRecurrente.renovarSiToca(1L, HOY));

        Cobro cobro = cobroGuardado();
        assertEquals(3, cobro.getIntento());
        assertEquals("Wompi no aceptó el medio de pago", cobro.getMotivo());
        assertEquals(HOY.minusDays(3), salon.getVigenteHasta());
    }

    @Test
    void wompiNoResponde_elCobroQuedaEnProcesoParaQueLoConfirmeElWebhook() {
        tocaRenovar(0);
        when(wompi.cobrar(anyLong(), any(), anyInt(), anyString(), anyString()))
                .thenThrow(new PasarelaPagoException("sin respuesta"));

        assertEquals(Optional.of(EstadoCobro.PENDIENTE), cobroRecurrente.renovarSiToca(1L, HOY));

        Cobro cobro = cobroGuardado();
        assertNull(cobro.getWompiTransaccionId());
        assertTrue(cobro.getReferencia().startsWith("SILLON-1-"));
    }

    @Test
    void hoyNoEsDiaDeIntento_noCobra() {
        salon.setVigenteHasta(HOY.minusDays(2));
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));

        assertEquals(Optional.empty(), cobroRecurrente.renovarSiToca(1L, HOY));
        verify(wompi, never()).cobrar(anyLong(), any(), anyInt(), anyString(), anyString());
    }

    @Test
    void cicloYaRenovadoOEnProceso_noCobraDosVeces() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        when(cobroRepository.existsBySalonIdAndOrigenAndCicloHastaAndEstadoIn(eq(1L), eq(OrigenCobro.RENOVACION),
                eq(HOY), any())).thenReturn(true);

        assertEquals(Optional.empty(), cobroRecurrente.renovarSiToca(1L, HOY));
        verify(cobroRepository, never()).save(any());
    }

    @Test
    void sinRenovacionOEnPrueba_noCobra() {
        salon.setRenovacionAutomatica(false);
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon));
        assertEquals(Optional.empty(), cobroRecurrente.renovarSiToca(1L, HOY));

        salon.setRenovacionAutomatica(true);
        salon.setEnPrueba(true);
        assertEquals(Optional.empty(), cobroRecurrente.renovarSiToca(1L, HOY));
    }

    @Test
    void revisarPendiente_conTransaccion_lePreguntaAWompi() {
        Cobro cobro = new Cobro();
        cobro.setSalon(salon);
        cobro.setOrigen(OrigenCobro.RENOVACION);
        cobro.setCicloHasta(HOY);
        cobro.setPlan(Plan.SOLO);
        cobro.setPeriodo(Periodo.MENSUAL);
        cobro.setMedio(MedioPago.CARD);
        cobro.setFuentePagoId(3891L);
        cobro.setEstado(EstadoCobro.PENDIENTE);
        cobro.setWompiTransaccionId("t-9");
        when(cobroRepository.findById(9L)).thenReturn(Optional.of(cobro));
        when(wompi.consultar("t-9")).thenReturn(new ClienteWompi.Transaccion("t-9", "APPROVED", null));

        assertTrue(cobroRecurrente.revisarPendiente(9L));
        assertEquals(EstadoCobro.APROBADO, cobro.getEstado());
        assertEquals(LocalDate.of(2027, 1, 4), salon.getVigenteHasta());
    }
}
