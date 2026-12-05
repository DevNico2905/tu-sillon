package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import jakarta.validation.constraints.NotNull;

/** Cambiar de plan con uno pagado y vigente (R54). No trae precio ni crédito: los calcula el backend (R22). */
public record CambioPlanRequest(
        @NotNull(message = "es obligatorio") Plan plan,
        @NotNull(message = "es obligatorio") Periodo periodo
) {
}
