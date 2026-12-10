package com.yuzu.backend.cliente;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Todos los métodos reciben el restaurante: nunca se busca un cliente "a secas". */
public interface ClienteRepository extends JpaRepository<Cliente, Long> {

    Optional<Cliente> findByIdAndRestauranteId(Long id, Long restauranteId);

    Optional<Cliente> findByRestauranteIdAndDni(Long restauranteId, String dni);

    List<Cliente> findByRestauranteIdAndIdIn(Long restauranteId, Collection<Long> ids);

    List<Cliente> findByRestauranteIdAndDniStartingWithOrderByNombreAsc(Long restauranteId, String dni, Pageable pagina);

    List<Cliente> findByRestauranteIdAndNombreContainingOrderByNombreAsc(Long restauranteId, String nombre,
                                                                          Pageable pagina);

    List<Cliente> findByRestauranteIdOrderByActualizadoEnDesc(Long restauranteId, Pageable pagina);

    long countByRestauranteId(Long restauranteId);

    /** El cliente, bloqueado hasta que termine la operación: así dos cobros no cambian sus puntos a la vez. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cliente c where c.id = :id and c.restauranteId = :restauranteId")
    Optional<Cliente> bloquearPorId(@Param("id") Long id, @Param("restauranteId") Long restauranteId);
}
