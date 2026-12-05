package com.devsenior.sillon.pago.model;

/** Por qué se hizo un cobro (R48, R52, R54). */
public enum OrigenCobro {
    /** El dueño contrató un plan desde Gratis o desde la prueba. */
    SUSCRIPCION,
    /** El job cobró el siguiente periodo, o el dueño cambió el medio estando en gracia. */
    RENOVACION,
    /** El dueño subió de plan y pagó la diferencia prorrateada. */
    CAMBIO_PLAN
}
