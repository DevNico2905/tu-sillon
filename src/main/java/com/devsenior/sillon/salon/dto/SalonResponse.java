package com.devsenior.sillon.salon.dto;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Datos del salón para su dueño. Campos de facturación (R48 a R54):
 * - {@code enGracia}: el plan venció y se está reintentando el cobro; el front muestra el aviso de pago fallido.
 * - {@code proximoCobro}: día del próximo intento de renovación; null si no se renueva.
 * - {@code planSiguiente}, {@code periodoSiguiente}: cambio a un plan menor programado para el final del periodo.
 */
public record SalonResponse(
        Long id,
        String nombre,
        String slug,
        String ciudad,
        String direccion,
        String telefono,
        Plan plan,
        int creditosIa,
        ConfiguracionResponse configuracion,
        LocalDateTime fechaCreacion,
        Periodo periodo,
        LocalDate vigenteHasta,
        boolean enPrueba,
        boolean pruebaUsada,
        boolean renovacionAutomatica,
        String medioPago,
        boolean enGracia,
        LocalDate proximoCobro,
        Plan planSiguiente,
        Periodo periodoSiguiente
) {
}
