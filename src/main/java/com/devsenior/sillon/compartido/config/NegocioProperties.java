package com.devsenior.sillon.compartido.config;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import java.util.OptionalInt;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Números del negocio leídos de application.properties (prefijo sillon.negocio).
 * El backend decide los precios (R22): el cliente solo pide un plan y un periodo.
 */
@ConfigurationProperties(prefix = "sillon.negocio")
public record NegocioProperties(
        int precioSoloMensual,
        int precioSoloAnual,
        int precioEquipoMensual,
        int precioEquipoAnual,
        int cupoIaSolo,
        int cupoIaEquipo,
        int maxEstilistasSolo,
        int diasPrueba,
        int cupoIaPrueba
) {

    /** Precio en pesos de un plan pago (R45). GRATIS no tiene precio. */
    public int precio(Plan plan, Periodo periodo) {
        boolean anual = periodo == Periodo.ANUAL;
        return switch (plan) {
            case SOLO -> anual ? precioSoloAnual : precioSoloMensual;
            case EQUIPO -> anual ? precioEquipoAnual : precioEquipoMensual;
            case GRATIS -> throw new IllegalArgumentException("El plan GRATIS no tiene precio");
        };
    }

    /** Respuestas de IA por mes (uso justo, R46). GRATIS no incluye IA. */
    public int cupoIa(Plan plan) {
        return switch (plan) {
            case GRATIS -> 0;
            case SOLO -> cupoIaSolo;
            case EQUIPO -> cupoIaEquipo;
        };
    }

    /** Estilistas activos que permite el plan (R9). Vacío = sin límite. */
    public OptionalInt maxEstilistas(Plan plan) {
        return plan == Plan.SOLO ? OptionalInt.of(maxEstilistasSolo) : OptionalInt.empty();
    }
}
