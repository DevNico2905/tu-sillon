package com.devsenior.sillon.salon.dto;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * El equipo de Sillón asigna un plan a mano (R47): pruebas, piloto o soporte.
 * {@code periodo} y {@code vigenteHasta} son obligatorios en los planes pagos y se ignoran en GRATIS.
 */
public record AsignarPlanRequest(
        @NotNull(message = "es obligatorio") Plan plan,
        Periodo periodo,
        LocalDate vigenteHasta
) {
}
