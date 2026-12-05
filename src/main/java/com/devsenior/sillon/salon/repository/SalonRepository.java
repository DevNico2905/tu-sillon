package com.devsenior.sillon.salon.repository;

import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalonRepository extends JpaRepository<Salon, Long> {

    Optional<Salon> findBySlug(String slug);

    boolean existsBySlug(String slug);

    /**
     * Resta un crédito en una sola sentencia y solo si quedan créditos.
     * Dos peticiones al mismo tiempo nunca dejan los créditos en negativo. Devuelve las filas afectadas (0 o 1).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Salon s set s.creditosIa = s.creditosIa - 1 where s.id = :salonId and s.creditosIa > 0")
    int consumirCredito(@Param("salonId") Long salonId);

    /** Renueva el cupo de IA de todos los salones de un plan (el 1 de cada mes, R46). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Salon s set s.creditosIa = :cupo where s.plan = :plan and s.enPrueba = false")
    int renovarCupo(@Param("plan") Plan plan, @Param("cupo") int cupo);

    /** Los salones en prueba gratis tienen su propio cupo, menor que el del plan (R50). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Salon s set s.creditosIa = :cupo where s.enPrueba = true")
    int renovarCupoPrueba(@Param("cupo") int cupo);

    /**
     * Planes vencidos que pasan a GRATIS (R51): pruebas y planes sin renovación vencidos antes de {@code hoy};
     * planes con renovación, cuando ya pasaron los días de gracia ({@code limiteGracia}).
     */
    @Query("""
            select s from Salon s
            where s.plan <> com.devsenior.sillon.salon.model.Plan.GRATIS
              and s.vigenteHasta < :hoy
              and (s.enPrueba = true or s.renovacionAutomatica = false or s.vigenteHasta < :limiteGracia)
            """)
    List<Salon> buscarVencidos(@Param("hoy") LocalDate hoy, @Param("limiteGracia") LocalDate limiteGracia);

    /**
     * Salones con renovación automática cuyo ciclo termina entre {@code desde} y {@code hasta} (R52).
     * El job decide después si hoy es día de intento.
     */
    @Query("""
            select s.id from Salon s
            where s.plan <> com.devsenior.sillon.salon.model.Plan.GRATIS
              and s.enPrueba = false
              and s.renovacionAutomatica = true
              and s.fuentePagoId is not null
              and s.vigenteHasta between :desde and :hasta
            order by s.id
            """)
    List<Long> buscarParaRenovar(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
}
