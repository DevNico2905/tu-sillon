package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.compartido.excepcion.PasarelaPagoException;
import com.devsenior.sillon.compartido.excepcion.ReglaNegocioException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.model.MedioPago;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Llamadas a la API de Wompi (R48). La llave pública solo lee los tokens de aceptación;
 * crear fuentes de pago y cobrar usa la llave privada y nunca sale del backend.
 */
@Component
public class ClienteWompi {

    public static final String MONEDA = "COP";

    private static final Logger log = LoggerFactory.getLogger(ClienteWompi.class);

    private final RestClient restClient;
    private final WompiProperties propiedades;

    public ClienteWompi(@Qualifier("wompiRestClient") RestClient restClient, WompiProperties propiedades) {
        this.restClient = restClient;
        this.propiedades = propiedades;
    }

    /** Tokens de aceptación de los términos y del tratamiento de datos, con sus enlaces (obligatorios). */
    public Aceptaciones aceptaciones() {
        WompiFormato.RespuestaComercio respuesta = ejecutar("leer los tokens de aceptación", () -> restClient.get()
                .uri("/merchants/{llave}", propiedades.llavePublica())
                .retrieve()
                .body(WompiFormato.RespuestaComercio.class));
        if (respuesta == null || respuesta.data() == null || respuesta.data().terminos() == null
                || respuesta.data().datosPersonales() == null) {
            throw new PasarelaPagoException("Wompi no devolvió los términos de aceptación");
        }
        return new Aceptaciones(
                respuesta.data().terminos().token(), respuesta.data().terminos().enlace(),
                respuesta.data().datosPersonales().token(), respuesta.data().datosPersonales().enlace());
    }

    /** Convierte el token del navegador en una fuente de pago que se puede cobrar varias veces. */
    public long crearFuente(MedioPago medio, String token, String correo, String aceptacion, String aceptacionDatos) {
        WompiFormato.RespuestaFuente respuesta = ejecutar("crear la fuente de pago", () -> restClient.post()
                .uri("/payment_sources")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + propiedades.llavePrivada())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new WompiFormato.PeticionFuente(medio.name(), token, correo, aceptacion, aceptacionDatos))
                .retrieve()
                .body(WompiFormato.RespuestaFuente.class));
        if (respuesta == null || respuesta.data() == null || respuesta.data().id() == null) {
            throw new PasarelaPagoException("Wompi no devolvió la fuente de pago");
        }
        return respuesta.data().id();
    }

    /** Cobra una fuente de pago. Wompi responde casi siempre PENDING: el resultado llega después. */
    public Transaccion cobrar(long fuenteId, MedioPago medio, int pesos, String correo, String referencia) {
        long centavos = pesos * 100L;
        boolean tarjeta = medio == MedioPago.CARD;
        WompiFormato.PeticionTransaccion peticion = new WompiFormato.PeticionTransaccion(
                centavos, MONEDA, correo, referencia, fuenteId,
                tarjeta ? Boolean.TRUE : null,
                tarjeta ? new WompiFormato.MetodoPago(1) : null,
                firmaIntegridad(referencia, centavos));
        WompiFormato.RespuestaTransaccion respuesta = ejecutar("crear la transacción", () -> restClient.post()
                .uri("/transactions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + propiedades.llavePrivada())
                .contentType(MediaType.APPLICATION_JSON)
                .body(peticion)
                .retrieve()
                .body(WompiFormato.RespuestaTransaccion.class));
        return leer(respuesta);
    }

    /** Estado actual de una transacción: respaldo del webhook (R49). */
    public Transaccion consultar(String transaccionId) {
        WompiFormato.RespuestaTransaccion respuesta = ejecutar("consultar la transacción", () -> restClient.get()
                .uri("/transactions/{id}", transaccionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + propiedades.llavePrivada())
                .retrieve()
                .body(WompiFormato.RespuestaTransaccion.class));
        return leer(respuesta);
    }

    /** SHA-256 de referencia + centavos + moneda + secreto de integridad, en hexadecimal. */
    String firmaIntegridad(String referencia, long centavos) {
        return sha256(referencia + centavos + MONEDA + propiedades.secretoIntegridad());
    }

    static String sha256(String texto) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no está disponible", ex);
        }
    }

    private Transaccion leer(WompiFormato.RespuestaTransaccion respuesta) {
        if (respuesta == null || respuesta.data() == null || respuesta.data().id() == null
                || respuesta.data().estado() == null) {
            throw new PasarelaPagoException("Wompi no devolvió la transacción");
        }
        WompiFormato.Transaccion t = respuesta.data();
        return new Transaccion(t.id(), t.estado(), t.mensaje());
    }

    /**
     * 401 o 403 = llaves mal configuradas (502); otro 4xx = Wompi no aceptó los datos del medio (409);
     * 5xx o sin respuesta = 502.
     */
    private <T> T ejecutar(String operacion, Llamada<T> llamada) {
        try {
            return llamada.hacer();
        } catch (RestClientResponseException ex) {
            int codigo = ex.getStatusCode().value();
            // El cuerpo de error de Wompi dice qué campo rechazó; nunca incluye las llaves.
            log.warn("Wompi rechazó {}: HTTP {} {}", operacion, codigo, ex.getResponseBodyAsString());
            if (codigo >= 400 && codigo < 500 && codigo != 401 && codigo != 403) {
                throw new ReglaNegocioException(
                        "Wompi no aceptó el medio de pago. Revisa los datos e intenta de nuevo");
            }
            throw new PasarelaPagoException("El cobro no está disponible en este momento. Intenta de nuevo en un rato");
        } catch (RestClientException ex) {
            log.warn("Wompi no respondió al {}: {}", operacion, ex.getMessage());
            throw new PasarelaPagoException("El cobro no está disponible en este momento. Intenta de nuevo en un rato");
        }
    }

    @FunctionalInterface
    private interface Llamada<T> {
        T hacer();
    }

    public record Aceptaciones(String terminos, String enlaceTerminos, String datosPersonales, String enlaceDatos) {
    }

    /** Estados de Wompi: PENDING, APPROVED, DECLINED, VOIDED o ERROR. */
    public record Transaccion(String id, String estado, String mensaje) {

        public boolean pendiente() {
            return "PENDING".equals(estado);
        }

        public boolean aprobada() {
            return "APPROVED".equals(estado);
        }
    }
}
