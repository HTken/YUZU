package com.yuzu.backend.carta;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LlamadaMesaRepository extends JpaRepository<LlamadaMesa, Long> {

    Optional<LlamadaMesa> findByIdAndRestauranteId(Long id, Long restauranteId);

    /** Las que siguen sin atender y son más nuevas que {@code desde}, de la más antigua a la más nueva. */
    @Query("""
            select l from LlamadaMesa l
            where l.restauranteId = :restauranteId and l.atendidaEn is null and l.creadaEn > :desde
            order by l.creadaEn asc""")
    List<LlamadaMesa> pendientes(@Param("restauranteId") Long restauranteId, @Param("desde") LocalDateTime desde);

    /** La llamada sin atender de ese tipo en esa mesa, si hay una vigente. */
    @Query("""
            select l from LlamadaMesa l
            where l.restauranteId = :restauranteId and l.mesaId = :mesaId and l.tipo = :tipo
              and l.atendidaEn is null and l.creadaEn > :desde
            order by l.creadaEn desc""")
    List<LlamadaMesa> pendientesDeLaMesa(@Param("restauranteId") Long restauranteId, @Param("mesaId") Long mesaId,
                                         @Param("tipo") String tipo, @Param("desde") LocalDateTime desde);

    long countByRestauranteIdAndMesaIdAndCreadaEnAfter(Long restauranteId, Long mesaId, LocalDateTime desde);
}
