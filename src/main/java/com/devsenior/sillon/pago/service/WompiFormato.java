package com.devsenior.sillon.pago.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Lo que Sillón envía y lee de la API de Wompi (v1). Solo los campos que usa. */
final class WompiFormato {

    private WompiFormato() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespuestaComercio(Comercio data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Comercio(
            @JsonProperty("presigned_acceptance") Aceptacion terminos,
            @JsonProperty("presigned_personal_data_auth") Aceptacion datosPersonales) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Aceptacion(
            @JsonProperty("acceptance_token") String token,
            @JsonProperty("permalink") String enlace) {
    }

    record PeticionFuente(
            @JsonProperty("type") String tipo,
            @JsonProperty("token") String token,
            @JsonProperty("customer_email") String correo,
            @JsonProperty("acceptance_token") String aceptacion,
            @JsonProperty("accept_personal_auth") String aceptacionDatos) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespuestaFuente(Fuente data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Fuente(
            @JsonProperty("id") Long id,
            @JsonProperty("status") String estado) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PeticionTransaccion(
            @JsonProperty("amount_in_cents") long centavos,
            @JsonProperty("currency") String moneda,
            @JsonProperty("customer_email") String correo,
            @JsonProperty("reference") String referencia,
            @JsonProperty("payment_source_id") Long fuenteId,
            @JsonProperty("recurrent") Boolean recurrente,
            @JsonProperty("payment_method") MetodoPago metodo,
            @JsonProperty("signature") String firma) {
    }

    record MetodoPago(@JsonProperty("installments") int cuotas) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespuestaTransaccion(Transaccion data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Transaccion(
            @JsonProperty("id") String id,
            @JsonProperty("status") String estado,
            @JsonProperty("status_message") String mensaje,
            @JsonProperty("reference") String referencia) {
    }
}
