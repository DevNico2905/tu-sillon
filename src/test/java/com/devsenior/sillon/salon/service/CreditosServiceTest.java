package com.devsenior.sillon.salon.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devsenior.sillon.compartido.config.NegocioProperties;
import com.devsenior.sillon.compartido.excepcion.PagoRequeridoException;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.repository.SalonRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreditosServiceTest {

    @Mock
    private SalonRepository salonRepository;

    private CreditosService creditosService;

    @BeforeEach
    void setUp() {
        creditosService = new CreditosService(salonRepository,
                new NegocioProperties(39900, 399000, 79900, 799000, 1000, 3000, 1, 14, 200));
    }

    @Test
    void verificar_planGratis_lanza402AunqueTengaCupo() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon(Plan.GRATIS, 10)));

        PagoRequeridoException error = assertThrows(PagoRequeridoException.class, () -> creditosService.verificar(1L));

        assertTrue(error.getMessage().contains("planes Solo y Equipo"));
    }

    @Test
    void verificar_planPagoSinCupo_lanza402DeUsoJusto() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon(Plan.SOLO, 0)));

        PagoRequeridoException error = assertThrows(PagoRequeridoException.class, () -> creditosService.verificar(1L));

        assertTrue(error.getMessage().contains("límite de uso de IA de este mes"));
    }

    @Test
    void verificar_planPagoConCupo_noLanza() {
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon(Plan.EQUIPO, 10)));

        assertDoesNotThrow(() -> creditosService.verificar(1L));
    }

    @Test
    void consumir_conCupo_devuelveLoQueQueda() {
        when(salonRepository.consumirCredito(1L)).thenReturn(1);
        when(salonRepository.findById(1L)).thenReturn(Optional.of(salon(Plan.SOLO, 9)));

        assertEquals(9, creditosService.consumir(1L));
    }

    @Test
    void consumir_otraPeticionGastoElUltimo_lanza402() {
        when(salonRepository.consumirCredito(1L)).thenReturn(0);

        assertThrows(PagoRequeridoException.class, () -> creditosService.consumir(1L));
    }

    @Test
    void renovarCupos_daACadaPlanSuCupoDelMesYALasPruebasElSuyo() {
        creditosService.renovarCupos();

        verify(salonRepository).renovarCupo(Plan.GRATIS, 0);
        verify(salonRepository).renovarCupo(Plan.SOLO, 1000);
        verify(salonRepository).renovarCupo(Plan.EQUIPO, 3000);
        verify(salonRepository).renovarCupoPrueba(200);
    }

    private Salon salon(Plan plan, int cupo) {
        Salon salon = new Salon();
        salon.setId(1L);
        salon.setPlan(plan);
        salon.setCreditosIa(cupo);
        return salon;
    }
}
