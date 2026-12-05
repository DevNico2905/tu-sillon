package com.devsenior.sillon.pago.repository;

import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import com.devsenior.sillon.pago.model.OrigenCobro;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CobroRepository extends JpaRepository<Cobro, Long> {

    Optional<Cobro> findByIdAndSalonId(Long id, Long salonId);

    Optional<Cobro> findByReferencia(String referencia);

    List<Cobro> findBySalonIdOrderByFechaCreacionDesc(Long salonId);

    boolean existsBySalonIdAndEstado(Long salonId, EstadoCobro estado);

    /** Intentos de renovar un ciclo, para numerar el siguiente (R52). */
    long countBySalonIdAndOrigenAndCicloHasta(Long salonId, OrigenCobro origen, LocalDate cicloHasta);

    /** ¿Ese ciclo ya se renovó, o se está renovando? */
    boolean existsBySalonIdAndOrigenAndCicloHastaAndEstadoIn(Long salonId, OrigenCobro origen, LocalDate cicloHasta,
                                                            Collection<EstadoCobro> estados);

    /** ¿Ya hubo un intento de renovación hoy? Máximo uno por día. */
    boolean existsBySalonIdAndOrigenAndFechaCreacionGreaterThanEqual(Long salonId, OrigenCobro origen,
                                                                    LocalDateTime desde);

    /** Cobros que siguen en proceso, para preguntarle a Wompi (respaldo del webhook). */
    List<Cobro> findByEstadoOrderByIdAsc(EstadoCobro estado);
}
