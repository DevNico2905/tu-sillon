package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.salon.dto.SalonResponse;

/**
 * Resultado de un cambio de plan (R54).
 *
 * @param resultado INMEDIATO si se cobró la diferencia ({@code cobro} trae el cobro; el front lo consulta hasta
 *                  que se resuelva) o PROGRAMADO si aplica al final del periodo ({@code cobro} es null)
 */
public record CambioPlanResponse(
        Resultado resultado,
        CobroResponse cobro,
        SalonResponse salon
) {

    public enum Resultado {
        INMEDIATO,
        PROGRAMADO
    }
}
