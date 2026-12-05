package com.devsenior.sillon.pago.dto;

import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.MedioPago;
import com.devsenior.sillon.pago.model.OrigenCobro;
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
        LocalDateTime fechaResolucion,
        OrigenCobro origen,
        int intento
) {

    public static CobroResponse desde(Cobro c) {
        return new CobroResponse(c.getId(), c.getReferencia(), c.getPlan(), c.getPeriodo(), c.getMonto(),
                c.getMedio(), c.getMedioDescripcion(), c.getEstado(), c.getMotivo(), c.getFechaCreacion(),
                c.getFechaResolucion(), c.getOrigen(), c.getIntento());
    }
}
