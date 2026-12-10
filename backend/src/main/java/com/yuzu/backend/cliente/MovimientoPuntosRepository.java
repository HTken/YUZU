package com.yuzu.backend.cliente;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovimientoPuntosRepository extends JpaRepository<MovimientoPuntos, Long> {

    List<MovimientoPuntos> findByRestauranteIdAndClienteIdOrderByIdDesc(Long restauranteId, Long clienteId,
                                                                       Pageable pagina);
}
