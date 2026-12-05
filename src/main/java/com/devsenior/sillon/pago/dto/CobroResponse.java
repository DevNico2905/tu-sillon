package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import java.time.LocalDateTime;

public record CobroResponse(
        Long id,
        String referencia,
        Plan plan,
        Periodo periodo,
        int monto,
        MedioPago medio,
        String medioDescripcion,
        EstadoCobro estado,
        String motivo,
        LocalDateTime fechaCreacion,
        LocalDateTime fechaResolucion
) {
}
