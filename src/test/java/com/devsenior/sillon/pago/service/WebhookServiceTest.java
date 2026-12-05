package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devsenior.sillon.compartido.excepcion.FirmaInvalidaException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.WebhookResponse;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class WebhookServiceTest {

    private static final String SECRETO = "test_events_x";
    private static final long TIMESTAMP = 1764862200L;

    @Mock
    private CobroRepository cobroRepository;
    @Mock
    private ResolucionCobro resolucion;

    private WebhookService webhookService;

    @BeforeEach
    void setUp() {
        WompiProperties propiedades = new WompiProperties("https://x", "pub", "prv", SECRETO, "int", 5);
        webhookService = new WebhookService(propiedades, new ObjectMapper(), cobroRepository, resolucion);
    }

    @Test
    void checksumValido_aplicaElResultadoAlCobro() {
        Cobro cobro = new Cobro();
        when(cobroRepository.findByReferencia("SILLON-1-abc")).thenReturn(Optional.of(cobro));
        when(resolucion.aplicar(any(), any())).thenReturn(true);

        WebhookResponse respuesta = webhookService.procesar(evento("SILLON-1-abc", "APPROVED", checksum("APPROVED")), null);

        assertTrue(respuesta.aplicado());
        ArgumentCaptor<ClienteWompi.Transaccion> transaccion = ArgumentCaptor.forClass(ClienteWompi.Transaccion.class);
        verify(resolucion).aplicar(any(), transaccion.capture());
        assertTrue(transaccion.getValue().aprobada());
    }

    @Test
    void checksumAlterado_es400YNoTocaNada() {
        String alterado = evento("SILLON-1-abc", "APPROVED", checksum("DECLINED"));

        assertThrows(FirmaInvalidaException.class, () -> webhookService.procesar(alterado, null));
        verify(resolucion, never()).aplicar(any(), any());
    }

    @Test
    void cabeceraDistintaAlCuerpo_es400() {
        String cuerpo = evento("SILLON-1-abc", "APPROVED", checksum("APPROVED"));

        assertThrows(FirmaInvalidaException.class, () -> webhookService.procesar(cuerpo, "0".repeat(64)));
    }

    @Test
    void sinFirma_es400() {
        assertThrows(FirmaInvalidaException.class,
                () -> webhookService.procesar("{\"event\":\"transaction.updated\",\"data\":{}}", null));
    }

    @Test
    void referenciaQueNoEsDeSillon_seRecibePeroNoSeAplica() {
        when(cobroRepository.findByReferencia("OTRA-1")).thenReturn(Optional.empty());

        WebhookResponse respuesta = webhookService.procesar(evento("OTRA-1", "APPROVED", checksum("APPROVED")), null);

        assertTrue(respuesta.recibido());
        assertFalse(respuesta.aplicado());
    }

    /** SHA-256 de transaction.id + transaction.status + transaction.amount_in_cents + timestamp + secreto. */
    private static String checksum(String estado) {
        return ClienteWompi.sha256("15113-1" + estado + "3990000" + TIMESTAMP + SECRETO);
    }

    private static String evento(String referencia, String estado, String checksum) {
        return """
                {"event":"transaction.updated",
                 "data":{"transaction":{"id":"15113-1","status":"%s","amount_in_cents":3990000,
                   "reference":"%s","status_message":null}},
                 "signature":{"properties":["transaction.id","transaction.status","transaction.amount_in_cents"],
                   "checksum":"%s"},
                 "timestamp":%d,"sent_at":"2026-12-04T15:30:00.000Z"}
                """.formatted(estado, referencia, checksum, TIMESTAMP);
    }
}
