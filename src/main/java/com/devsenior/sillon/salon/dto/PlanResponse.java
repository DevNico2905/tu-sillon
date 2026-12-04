package com.devsenior.sillon.salon.dto;

import com.devsenior.sillon.salon.model.Plan;

/**
 * Un plan tal como se publica (R45). Los precios salen del backend (R22).
 * {@code maxEstilistas} es null cuando el plan no tiene límite; los precios son null en GRATIS.
 */
public record PlanResponse(
        Plan plan,
        String nombre,
        Integer precioMensual,
        Integer precioAnual,
        Integer maxEstilistas,
        boolean incluyeIa
) {
}
