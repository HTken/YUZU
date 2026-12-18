package com.yuzu.backend.auth;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CodigoCorreoRepository extends JpaRepository<CodigoCorreo, Long> {

    /** El último código que se le mandó a esa persona para eso (el único que vale). */
    Optional<CodigoCorreo> findFirstByUsuarioIdAndPropositoOrderByIdDesc(Long usuarioId,
                                                                        ReglasCodigosCorreo.Proposito proposito);

    long countByUsuarioIdAndPropositoAndCreadoEnAfter(Long usuarioId, ReglasCodigosCorreo.Proposito proposito,
                                                      LocalDateTime desde);

    /** Los anteriores dejan de servir cuando se manda uno nuevo o cuando uno se usa. */
    @Modifying
    @Query("update CodigoCorreo c set c.usadoEn = :ahora where c.usuarioId = :usuarioId and c.proposito = :proposito "
            + "and c.usadoEn is null")
    int anularPendientes(@Param("usuarioId") Long usuarioId,
                         @Param("proposito") ReglasCodigosCorreo.Proposito proposito,
                         @Param("ahora") LocalDateTime ahora);

    @Modifying
    @Query("delete from CodigoCorreo c where c.creadoEn < :antes")
    int borrarViejos(@Param("antes") LocalDateTime antes);
}
