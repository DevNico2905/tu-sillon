package com.devsenior.sillon.salon.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class VigenciaTest {

    private static LocalDate dia(int ano, int mes, int dia) {
        return LocalDate.of(ano, mes, dia);
    }

    @Test
    void fin_mensualYAnual() {
        assertEquals(dia(2027, 1, 4), Vigencia.fin(dia(2026, 12, 5), Periodo.MENSUAL, 5));
        assertEquals(dia(2027, 12, 4), Vigencia.fin(dia(2026, 12, 5), Periodo.ANUAL, 5));
    }

    @Test
    void corteEl31_seAcomodaALosMesesCortosSinCorrerse() {
        LocalDate enero = Vigencia.fin(dia(2027, 1, 31), Periodo.MENSUAL, 31);
        LocalDate febrero = Vigencia.finDelSiguiente(enero, Periodo.MENSUAL, 31);
        LocalDate marzo = Vigencia.finDelSiguiente(febrero, Periodo.MENSUAL, 31);

        assertEquals(dia(2027, 2, 27), enero);
        assertEquals(dia(2027, 3, 30), febrero);
        assertEquals(dia(2027, 4, 29), marzo);
    }

    @Test
    void anualDesdeEl29DeFebrero_vuelveAlCorteEnElSiguienteBisiesto() {
        assertEquals(dia(2029, 2, 27), Vigencia.fin(dia(2028, 2, 29), Periodo.ANUAL, 29));
        assertEquals(dia(2032, 2, 28), Vigencia.finDelSiguiente(dia(2031, 2, 27), Periodo.ANUAL, 29));
    }

    @Test
    void finDelSiguiente_sinDiaDeCorte_usaElDiaSiguienteAlVencimiento() {
        assertEquals(dia(2027, 1, 10), Vigencia.finDelSiguiente(dia(2026, 12, 10), Periodo.MENSUAL, null));
    }

    @Test
    void enGracia_delDia1AlDia7DespuesDelVencimiento() {
        LocalDate vence = dia(2026, 12, 10);
        assertFalse(Vigencia.enGracia(vence, vence));
        assertTrue(Vigencia.enGracia(vence, dia(2026, 12, 11)));
        assertTrue(Vigencia.enGracia(vence, dia(2026, 12, 17)));
        assertFalse(Vigencia.enGracia(vence, dia(2026, 12, 18)));
        assertFalse(Vigencia.enGracia(null, vence));
    }

    @Test
    void intentoDeHoy_elUltimoDiaPagadoYLosDias1_3Y5DeGracia() {
        LocalDate vence = dia(2026, 12, 10);
        assertEquals(Optional.of(1), Vigencia.intentoDeHoy(vence, dia(2026, 12, 10)));
        assertEquals(Optional.of(2), Vigencia.intentoDeHoy(vence, dia(2026, 12, 11)));
        assertEquals(Optional.empty(), Vigencia.intentoDeHoy(vence, dia(2026, 12, 12)));
        assertEquals(Optional.of(3), Vigencia.intentoDeHoy(vence, dia(2026, 12, 13)));
        assertEquals(Optional.of(4), Vigencia.intentoDeHoy(vence, dia(2026, 12, 15)));
        assertEquals(Optional.empty(), Vigencia.intentoDeHoy(vence, dia(2026, 12, 9)));
        assertEquals(Optional.empty(), Vigencia.intentoDeHoy(vence, dia(2026, 12, 16)));
    }

    @Test
    void proximoIntento_hoyOElSiguienteDiaDeIntento() {
        LocalDate vence = dia(2026, 12, 10);
        assertEquals(Optional.of(vence), Vigencia.proximoIntento(vence, dia(2026, 11, 20)));
        assertEquals(Optional.of(dia(2026, 12, 13)), Vigencia.proximoIntento(vence, dia(2026, 12, 12)));
        assertEquals(Optional.empty(), Vigencia.proximoIntento(vence, dia(2026, 12, 16)));
    }

    @Test
    void credito_loNoUsadoDelCicloConHoyIncluido() {
        // Ciclo del 1 al 30 de noviembre: el 16 quedan 15 de 30 días
        assertEquals(19950, Vigencia.credito(39900, dia(2026, 11, 30), Periodo.MENSUAL, dia(2026, 11, 16)));
        // Primer día del ciclo: crédito completo; último día: un día
        assertEquals(39900, Vigencia.credito(39900, dia(2026, 11, 30), Periodo.MENSUAL, dia(2026, 11, 1)));
        assertEquals(1330, Vigencia.credito(39900, dia(2026, 11, 30), Periodo.MENSUAL, dia(2026, 11, 30)));
        // Ya vencido: nada
        assertEquals(0, Vigencia.credito(39900, dia(2026, 11, 30), Periodo.MENSUAL, dia(2026, 12, 2)));
    }
}
