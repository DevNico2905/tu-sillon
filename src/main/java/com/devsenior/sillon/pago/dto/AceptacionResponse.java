package com.devsenior.sillon.pago.dto;

/**
 * Lo que el front necesita para tokenizar y para mostrar las casillas de aceptación de Wompi (R48).
 * La llave pública no es secreta.
 */
public record AceptacionResponse(
        String llavePublica,
        String aceptacion,
        String enlaceTerminos,
        String aceptacionDatos,
        String enlaceDatos
) {
}
