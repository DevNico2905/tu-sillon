package com.devsenior.sillon.salon.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * Cuentas de fechas de los planes pagados (R52, R54). Sin estado y sin reloj: recibe "hoy" para poder probarse.
 *
 * <p>Un ciclo va del día de corte hasta el día anterior al siguiente corte. Con corte el 31, el ciclo de enero va
 * del 31 de enero al 27 de febrero, el siguiente del 28 de febrero al 30 de marzo y el de marzo vuelve al 31:
 * el corte se acomoda a los meses cortos sin correrse para siempre.
 */
public final class Vigencia {

    /** Días después de vigenteHasta en que el plan sigue activo mientras se reintenta el cobro (R51). */
    public static final int DIAS_GRACIA = 7;

    /** Días respecto a vigenteHasta en que se intenta renovar: el último día pagado y los días 1, 3 y 5 de gracia. */
    public static final List<Integer> DIAS_DE_INTENTO = List.of(0, 1, 3, 5);

    private Vigencia() {
    }

    /** Último día pagado de un ciclo que empieza en {@code inicio}. */
    public static LocalDate fin(LocalDate inicio, Periodo periodo, int diaCorte) {
        LocalDate siguiente = periodo == Periodo.ANUAL ? inicio.plusYears(1) : inicio.plusMonths(1);
        siguiente = siguiente.withDayOfMonth(Math.min(diaCorte, siguiente.lengthOfMonth()));
        return siguiente.minusDays(1);
    }

    /** Siguiente ciclo después de {@code vigenteHasta}: empieza al otro día, nunca el día en que se cobró. */
    public static LocalDate finDelSiguiente(LocalDate vigenteHasta, Periodo periodo, Integer diaCorte) {
        LocalDate inicio = vigenteHasta.plusDays(1);
        return fin(inicio, periodo, diaCorte != null ? diaCorte : inicio.getDayOfMonth());
    }

    /** El plan ya venció pero sigue activo mientras se reintenta el cobro. */
    public static boolean enGracia(LocalDate vigenteHasta, LocalDate hoy) {
        return vigenteHasta != null && vigenteHasta.isBefore(hoy)
                && !vigenteHasta.plusDays(DIAS_GRACIA).isBefore(hoy);
    }

    /** Número de intento (1 a 4) si hoy toca intentar renovar el ciclo que termina en vigenteHasta. */
    public static Optional<Integer> intentoDeHoy(LocalDate vigenteHasta, LocalDate hoy) {
        int indice = DIAS_DE_INTENTO.indexOf((int) ChronoUnit.DAYS.between(vigenteHasta, hoy));
        return indice < 0 ? Optional.empty() : Optional.of(indice + 1);
    }

    /** Próximo día de intento desde hoy (incluido). Vacío si ya pasó el último. */
    public static Optional<LocalDate> proximoIntento(LocalDate vigenteHasta, LocalDate hoy) {
        return DIAS_DE_INTENTO.stream()
                .map(vigenteHasta::plusDays)
                .filter(dia -> !dia.isBefore(hoy))
                .findFirst();
    }

    /**
     * Lo que vale la parte no usada del ciclo actual, hoy incluido (R54). Nunca supera el precio ni es negativo.
     * Ejemplo: Solo mensual de 39.900 con 15 de 30 días por usar → 19.950.
     */
    public static int credito(int precio, LocalDate vigenteHasta, Periodo periodo, LocalDate hoy) {
        LocalDate siguienteCorte = vigenteHasta.plusDays(1);
        LocalDate inicio = periodo == Periodo.ANUAL ? siguienteCorte.minusYears(1) : siguienteCorte.minusMonths(1);
        long diasCiclo = ChronoUnit.DAYS.between(inicio, siguienteCorte);
        long diasPorUsar = Math.max(0, Math.min(diasCiclo, ChronoUnit.DAYS.between(hoy, siguienteCorte)));
        return (int) Math.round((double) precio * diasPorUsar / diasCiclo);
    }
}
