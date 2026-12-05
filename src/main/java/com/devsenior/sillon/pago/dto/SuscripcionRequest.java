package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Contratar un plan pago (R48). No trae precio (R22). {@code token} es el que el navegador obtuvo de Wompi
 * con la llave pública; los datos de la tarjeta nunca llegan aquí. {@code descripcionMedio} es solo para
 * mostrar, por ejemplo "VISA •••• 4242".
 */
public record SuscripcionRequest(
        @NotNull(message = "es obligatorio") Plan plan,
        @NotNull(message = "es obligatorio") Periodo periodo,
        @NotNull(message = "es obligatorio") MedioPago medio,
        @NotBlank(message = "es obligatorio") @Size(max = 120, message = "máximo 120 caracteres") String token,
        @NotBlank(message = "es obligatorio") @Size(max = 2000, message = "máximo 2000 caracteres") String aceptacion,
        @NotBlank(message = "es obligatorio") @Size(max = 2000, message = "máximo 2000 caracteres") String aceptacionDatos,
        @Size(max = 40, message = "máximo 40 caracteres") String descripcionMedio
) {
}
