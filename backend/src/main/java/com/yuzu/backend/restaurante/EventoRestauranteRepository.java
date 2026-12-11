package com.yuzu.backend.restaurante;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoRestauranteRepository extends JpaRepository<EventoRestaurante, Long> {

    List<EventoRestaurante> findByOcurridoEnBeforeOrderByOcurridoEnAsc(LocalDateTime hasta);
}
