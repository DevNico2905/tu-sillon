package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.salon.dto.SalonResponse;

/**
 * Resultado de cambiar el medio de pago (R53).
 *
 * @param cobro solo si el salón estaba en gracia: el cobro de la renovación con el medio nuevo. Null si no.
 */
public record CambioMedioResponse(
        SalonResponse salon,
        CobroResponse cobro
) {
}
