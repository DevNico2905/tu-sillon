package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.pago.model.MedioPago;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cambiar el medio de pago guardado (R53). Como al suscribirse: el token lo obtuvo el navegador de Wompi
 * y las aceptaciones son nuevas (Wompi no deja reusarlas).
 */
public record MedioPagoRequest(
        @NotNull(message = "es obligatorio") MedioPago medio,
        @NotBlank(message = "es obligatorio") @Size(max = 120, message = "máximo 120 caracteres") String token,
        @NotBlank(message = "es obligatorio") @Size(max = 2000, message = "máximo 2000 caracteres") String aceptacion,
        @NotBlank(message = "es obligatorio") @Size(max = 2000, message = "máximo 2000 caracteres") String aceptacionDatos,
        @Size(max = 40, message = "máximo 40 caracteres") String descripcionMedio
) {
}
