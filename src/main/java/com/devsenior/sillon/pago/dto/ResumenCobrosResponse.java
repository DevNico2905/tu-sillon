package com.devsenior.sillon.pago.dto;

/**
 * Lo que hizo una corrida de los jobs de cobro (R52, R51).
 *
 * @param pendientesResueltos cobros en proceso que se resolvieron al preguntarle a Wompi
 * @param renovacionesIntentadas salones a los que se les intentó cobrar hoy
 * @param aprobadas renovaciones aprobadas al instante
 * @param rechazadas renovaciones rechazadas (el salón sigue en gracia hasta el siguiente intento)
 * @param enProceso renovaciones que Wompi dejó pendientes (llegan por el webhook)
 * @param vencidos salones que pasaron a GRATIS
 */
public record ResumenCobrosResponse(
        int pendientesResueltos,
        int renovacionesIntentadas,
        int aprobadas,
        int rechazadas,
        int enProceso,
        int vencidos
) {
}
