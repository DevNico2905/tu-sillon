package com.devsenior.sillon.salon.dto;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import java.time.LocalDate;
import java.time.LocalDateTime;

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
        String medioPago
) {
}
