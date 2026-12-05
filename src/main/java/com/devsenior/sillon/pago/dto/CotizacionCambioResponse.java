package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import java.time.LocalDate;

/**
 * Lo que pasaría con un cambio de plan, sin cobrar (R54). Todos los montos en pesos y calculados por el backend (R22).
 *
 * @param resultado INMEDIATO (se cobra hoy) o PROGRAMADO (aplica al final del periodo, sin cobro hoy)
 * @param precio    precio del plan nuevo; en un cambio programado es lo que cobrará la renovación
 * @param credito   lo no usado del plan actual que se descuenta (0 si es programado)
 * @param monto     lo que se cobra hoy: precio menos crédito (0 si es programado)
 * @param aplicaDesde hoy si es inmediato; el día siguiente al vencimiento si es programado
 */
public record CotizacionCambioResponse(
        CambioPlanResponse.Resultado resultado,
        Plan plan,
        Periodo periodo,
        int precio,
        int credito,
        int monto,
        LocalDate aplicaDesde
) {
}
