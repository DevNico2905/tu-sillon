package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.pago.model.OrigenCobro;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResolucionCobroTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("America/Bogota"));
    private ResolucionCobro resolucion;
    private Salon salon;
    private Cobro cobro;

    @BeforeEach
    void setUp() {
        NegocioProperties negocio = new NegocioProperties(39900, 399000, 79900, 799000, 1000, 3000, 1, 14, 200);
        PlanService planService = new PlanService(negocio, mock(SalonRepository.class), mock(UsuarioRepository.class),
                new SalonMapper(), clock);
        resolucion = new ResolucionCobro(planService, clock);

        salon = new Salon();
        salon.setPlan(Plan.EQUIPO);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(LocalDate.of(2026, 12, 10));
        salon.setEnPrueba(true);
        salon.setCreditosIa(150);

        cobro = new Cobro();
        cobro.setSalon(salon);
        cobro.setPlan(Plan.SOLO);
        cobro.setPeriodo(Periodo.MENSUAL);
        cobro.setFuentePagoId(3891L);
        cobro.setMedioDescripcion("VISA •••• 4242");
        cobro.setEstado(EstadoCobro.PENDIENTE);
    }

    @Test
    void aprobado_activaElPlanDesdeHoyTerminaLaPruebaYGuardaElMedio() {
        assertTrue(resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "APPROVED", null)));

        assertEquals(EstadoCobro.APROBADO, cobro.getEstado());
        assertNotNull(cobro.getFechaResolucion());
        assertEquals(Plan.SOLO, salon.getPlan());
        assertEquals(LocalDate.of(2027, 1, 3), salon.getVigenteHasta());
        assertEquals(1000, salon.getCreditosIa());
        assertFalse(salon.isEnPrueba());
        assertTrue(salon.isRenovacionAutomatica());
        assertEquals(3891L, salon.getFuentePagoId());
        assertEquals("VISA •••• 4242", salon.getMedioPago());
    }

    @Test
    void anual_cubreUnAnoCompleto() {
        cobro.setPeriodo(Periodo.ANUAL);

        resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "APPROVED", null));

        assertEquals(LocalDate.of(2027, 12, 3), salon.getVigenteHasta());
    }

    @Test
    void rechazado_guardaElMotivoYNoTocaElSalon() {
        assertTrue(resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "DECLINED", "Fondos insuficientes")));

        assertEquals(EstadoCobro.RECHAZADO, cobro.getEstado());
        assertEquals("Fondos insuficientes", cobro.getMotivo());
        assertEquals(Plan.EQUIPO, salon.getPlan());
        assertTrue(salon.isEnPrueba());
    }

    @Test
    void pendiente_oYaResuelto_noCambianNada() {
        assertFalse(resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "PENDING", null)));
        assertEquals(EstadoCobro.PENDIENTE, cobro.getEstado());

        resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "DECLINED", "x"));
        assertFalse(resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "APPROVED", null)));
        assertEquals(EstadoCobro.RECHAZADO, cobro.getEstado());
    }

    @Test
    void renovacion_aprobadaEnUnReintento_cuentaDesdeElCicloRenovadoYConservaElCupo() {
        enPlanPagado(Plan.SOLO, LocalDate.of(2026, 12, 1), 2);
        salon.setCreditosIa(300);
        renovacion(Plan.SOLO, LocalDate.of(2026, 12, 1));

        resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "APPROVED", null));

        // Hoy es 4 de diciembre (día 3 de gracia), pero el ciclo nuevo empieza el 2: no se corre la fecha de corte
        assertEquals(LocalDate.of(2027, 1, 1), salon.getVigenteHasta());
        assertEquals(2, salon.getDiaCorte());
        assertEquals(300, salon.getCreditosIa());
        assertEquals(MedioPago.CARD, salon.getTipoMedioPago());
    }

    @Test
    void renovacion_conCambioProgramado_aplicaElPlanNuevoConSuCupoYQuitaElCambio() {
        enPlanPagado(Plan.EQUIPO, LocalDate.of(2026, 12, 4), 5);
        salon.programarCambio(Plan.SOLO, Periodo.MENSUAL);
        renovacion(Plan.SOLO, LocalDate.of(2026, 12, 4));

        resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "APPROVED", null));

        assertEquals(Plan.SOLO, salon.getPlan());
        assertEquals(1000, salon.getCreditosIa());
        assertEquals(LocalDate.of(2027, 1, 4), salon.getVigenteHasta());
        assertNull(salon.getPlanSiguiente());
    }

    @Test
    void cambioDePlan_aprobado_empiezaElCicloHoyYMueveElDiaDeCorte() {
        enPlanPagado(Plan.SOLO, LocalDate.of(2026, 12, 20), 21);
        cobro.setOrigen(OrigenCobro.CAMBIO_PLAN);
        cobro.setPlan(Plan.EQUIPO);

        resolucion.aplicar(cobro, new ClienteWompi.Transaccion("t1", "APPROVED", null));

        assertEquals(Plan.EQUIPO, salon.getPlan());
        assertEquals(LocalDate.of(2027, 1, 3), salon.getVigenteHasta());
        assertEquals(4, salon.getDiaCorte());
        assertEquals(3000, salon.getCreditosIa());
    }

    private void enPlanPagado(Plan plan, LocalDate vigenteHasta, int diaCorte) {
        salon.setPlan(plan);
        salon.setPeriodo(Periodo.MENSUAL);
        salon.setVigenteHasta(vigenteHasta);
        salon.setDiaCorte(diaCorte);
        salon.setEnPrueba(false);
        salon.setRenovacionAutomatica(true);
    }

    private void renovacion(Plan plan, LocalDate cicloHasta) {
        cobro.setOrigen(OrigenCobro.RENOVACION);
        cobro.setCicloHasta(cicloHasta);
        cobro.setPlan(plan);
        cobro.setMedio(MedioPago.CARD);
    }
}
