package com.devsenior.sillon.pago.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.devsenior.sillon.compartido.excepcion.PasarelaPagoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.model.MedioPago;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Ningún test sale a internet: Wompi es un servidor simulado (MockRestServiceServer). */
class ClienteWompiTest {

    private static final String URL = "https://wompi.prueba/v1";

    private final WompiProperties propiedades = new WompiProperties(
            URL, "pub_test_x", "prv_test_x", "test_events_x", "test_integrity_x", 5);
    private MockRestServiceServer servidor;
    private ClienteWompi cliente;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(URL);
        servidor = MockRestServiceServer.bindTo(builder).build();
        cliente = new ClienteWompi(builder.build(), propiedades);
    }

    @Test
    void aceptaciones_leeLosDosTokensYSusEnlaces() {
        servidor.expect(requestTo(URL + "/merchants/pub_test_x")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"data":{"presigned_acceptance":{"acceptance_token":"tok-terminos","permalink":"https://t"},
                         "presigned_personal_data_auth":{"acceptance_token":"tok-datos","permalink":"https://d"}}}
                        """, MediaType.APPLICATION_JSON));

        ClienteWompi.Aceptaciones a = cliente.aceptaciones();

        assertEquals("tok-terminos", a.terminos());
        assertEquals("https://d", a.enlaceDatos());
        servidor.verify();
    }

    @Test
    void crearFuente_usaLaLlavePrivadaYDevuelveElId() {
        servidor.expect(requestTo(URL + "/payment_sources")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer prv_test_x"))
                .andExpect(jsonPath("$.type").value("NEQUI"))
                .andExpect(jsonPath("$.accept_personal_auth").value("tok-datos"))
                .andRespond(withSuccess("{\"data\":{\"id\":3891,\"status\":\"AVAILABLE\"}}", MediaType.APPLICATION_JSON));

        long id = cliente.crearFuente(MedioPago.NEQUI, "nequi_test_1", "dueno@navaja.co", "tok-terminos", "tok-datos");

        assertEquals(3891L, id);
        servidor.verify();
    }

    @Test
    void cobrar_conTarjeta_mandaCentavosRecurrenteCuotasYFirmaDeIntegridad() {
        String firma = ClienteWompi.sha256("SILLON-1-abc" + "3990000" + "COP" + "test_integrity_x");
        servidor.expect(requestTo(URL + "/transactions")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.amount_in_cents").value(3990000))
                .andExpect(jsonPath("$.currency").value("COP"))
                .andExpect(jsonPath("$.payment_source_id").value(3891))
                .andExpect(jsonPath("$.recurrent").value(true))
                .andExpect(jsonPath("$.payment_method.installments").value(1))
                .andExpect(jsonPath("$.signature").value(firma))
                .andRespond(withSuccess("{\"data\":{\"id\":\"15113-1\",\"status\":\"PENDING\",\"reference\":\"SILLON-1-abc\"}}",
                        MediaType.APPLICATION_JSON));

        ClienteWompi.Transaccion t = cliente.cobrar(3891, MedioPago.CARD, 39900, "dueno@navaja.co", "SILLON-1-abc");

        assertEquals("15113-1", t.id());
        assertTrue(t.pendiente());
        servidor.verify();
    }

    @Test
    void cobrar_conNequi_noMandaRecurrenteNiCuotas() {
        servidor.expect(requestTo(URL + "/transactions"))
                .andExpect(jsonPath("$.recurrent").doesNotExist())
                .andExpect(jsonPath("$.payment_method").doesNotExist())
                .andRespond(withSuccess("{\"data\":{\"id\":\"9-1\",\"status\":\"APPROVED\"}}", MediaType.APPLICATION_JSON));

        assertTrue(cliente.cobrar(1, MedioPago.NEQUI, 79900, "d@n.co", "SILLON-1-x").aprobada());
    }

    @Test
    void wompiRechazaLosDatos_es409_yWompiCaido_es502() {
        servidor.expect(requestTo(URL + "/payment_sources"))
                .andRespond(withStatus(HttpStatusCode.valueOf(422)));
        assertThrows(ReglaNegocioException.class,
                () -> cliente.crearFuente(MedioPago.CARD, "tok", "d@n.co", "a", "b"));

        servidor.reset();
        servidor.expect(requestTo(URL + "/transactions/9-1")).andRespond(withServerError());
        assertThrows(PasarelaPagoException.class, () -> cliente.consultar("9-1"));
    }

    @Test
    void llavesInvalidas_noCulpanAlDueno_es502() {
        servidor.expect(requestTo(URL + "/payment_sources")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThrows(PasarelaPagoException.class,
                () -> cliente.crearFuente(MedioPago.CARD, "tok", "d@n.co", "a", "b"));
    }
}
