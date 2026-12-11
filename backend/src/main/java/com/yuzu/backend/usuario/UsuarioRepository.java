package com.yuzu.backend.usuario;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByRestauranteIdAndUsuario(Long restauranteId, String usuario);

    List<Usuario> findByRestauranteIdOrderByNombreAsc(Long restauranteId);

    Optional<Usuario> findByIdAndRestauranteId(Long id, Long restauranteId);

    boolean existsByRestauranteIdAndUsuario(Long restauranteId, String usuario);

    /** Para el dueño que entra a otra sucursal: los administradores con ese usuario en esos restaurantes. */
    List<Usuario> findByRestauranteIdInAndUsuarioAndRolAndActivoTrueAndTodasLasSucursalesTrue(
            Collection<Long> restaurantes, String usuario, String rol);

    List<Usuario> findByRestauranteIdAndRolAndActivoTrue(Long restauranteId, String rol);

    long countByRestauranteIdAndActivoTrue(Long restauranteId);

    /** Para avisar por correo del vencimiento: los administradores activos que sí dejaron un correo. */
    List<Usuario> findByRestauranteIdAndRolAndActivoTrueAndEmailIsNotNull(Long restauranteId, String rol);
}
