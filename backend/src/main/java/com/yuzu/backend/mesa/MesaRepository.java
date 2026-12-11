package com.yuzu.backend.mesa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Todos los métodos reciben el restaurante: nunca se busca una mesa "a secas". */
public interface MesaRepository extends JpaRepository<Mesa, Long> {

    List<Mesa> findByRestauranteId(Long restauranteId);

    Optional<Mesa> findByIdAndRestauranteId(Long id, Long restauranteId);

    /** La mesa del QR que escaneó un comensal (el código es único en todo YUZU). */
    Optional<Mesa> findByCodigoQr(String codigoQr);

    List<Mesa> findByCodigoQrIsNull();

    boolean existsByRestauranteIdAndSalonIdAndNombreIgnoreCase(Long restauranteId, Long salonId, String nombre);

    boolean existsByRestauranteIdAndSalonIdAndNombreIgnoreCaseAndIdNot(
            Long restauranteId, Long salonId, String nombre, Long id);

    long countByRestauranteIdAndActivoTrue(Long restauranteId);

    long countByRestauranteIdAndSalonIdAndActivoTrue(Long restauranteId, Long salonId);

    /**
     * La mesa, bloqueada hasta que termine la operación. Se usa al abrir una cuenta, moverla o juntar mesas, para que
     * dos personas no ocupen la misma mesa a la vez.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Mesa m where m.id = :id and m.restauranteId = :restauranteId")
    Optional<Mesa> bloquearPorId(@Param("id") Long id, @Param("restauranteId") Long restauranteId);
}
