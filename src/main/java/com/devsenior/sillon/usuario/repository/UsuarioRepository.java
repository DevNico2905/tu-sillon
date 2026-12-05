package com.devsenior.sillon.usuario.repository;

import com.devsenior.sillon.usuario.model.Rol;
import com.devsenior.sillon.usuario.model.Usuario;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Cuenta solo los activos: un estilista desactivado no ocupa cupo del plan (R43). */
    long countBySalonIdAndRolAndActivoTrue(Long salonId, Rol rol);

    List<Usuario> findBySalonIdAndRolOrderByNombreAsc(Long salonId, Rol rol);

    List<Usuario> findBySalonIdAndRolAndActivoTrueOrderByNombreAsc(Long salonId, Rol rol);

    Optional<Usuario> findByIdAndSalonIdAndRol(Long id, Long salonId, Rol rol);

    /** El dueño del salón: su correo va en los cobros que hace el job (R52). */
    Optional<Usuario> findFirstBySalonIdAndRolOrderByIdAsc(Long salonId, Rol rol);
}
