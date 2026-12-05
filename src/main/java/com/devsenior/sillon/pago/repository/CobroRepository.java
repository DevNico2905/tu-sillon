package com.devsenior.sillon.pago.repository;

import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.model.EstadoCobro;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CobroRepository extends JpaRepository<Cobro, Long> {

    Optional<Cobro> findByIdAndSalonId(Long id, Long salonId);

    Optional<Cobro> findByReferencia(String referencia);

    List<Cobro> findBySalonIdOrderByFechaCreacionDesc(Long salonId);

    boolean existsBySalonIdAndEstado(Long salonId, EstadoCobro estado);
}
