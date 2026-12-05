package com.devsenior.sillon.pago.model;

/** Resultado de un cobro con Wompi (R49). Un cobro resuelto ya no cambia. */
public enum EstadoCobro {
    PENDIENTE,
    APROBADO,
    RECHAZADO
}
