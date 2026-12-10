package com.yuzu.backend.cliente;

import org.springframework.data.jpa.repository.JpaRepository;

/** El id es el del restaurante: una fila por restaurante. */
public interface ProgramaPuntosRepository extends JpaRepository<ProgramaPuntos, Long> {
}
