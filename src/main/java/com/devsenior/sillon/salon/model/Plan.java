package com.devsenior.sillon.salon.model;

/**
 * Planes de Sillón (SPEC R45). GRATIS: agenda y link de reservas, sin IA.
 * SOLO: todo, con 1 estilista activo. EQUIPO: todo, sin límite de estilistas.
 */
/* El orden importa: va de menor a mayor y así se decide si un cambio de plan es subida o bajada (R54). */
public enum Plan {
    GRATIS,
    SOLO,
    EQUIPO
}
