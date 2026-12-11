package com.yuzu.backend.auth;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CodigoRespaldoRepository extends JpaRepository<CodigoRespaldo, Long> {

    long countByUsuarioIdAndUsadoEnIsNull(Long usuarioId);

    long countByAdministradorIdAndUsadoEnIsNull(Long administradorId);

    @Modifying
    @Query("delete from CodigoRespaldo c where c.usuarioId = :usuarioId")
    int borrarDeUsuario(@Param("usuarioId") Long usuarioId);

    @Modifying
    @Query("delete from CodigoRespaldo c where c.administradorId = :administradorId")
    int borrarDeAdministrador(@Param("administradorId") Long administradorId);

    /** Lo marca usado solo si todavía no lo estaba: si dos lo intentan a la vez, solo a uno le devuelve 1. */
    @Modifying
    @Query("""
            update CodigoRespaldo c set c.usadoEn = :ahora
            where c.usuarioId = :usuarioId and c.codigoHash = :huella and c.usadoEn is null""")
    int usarDeUsuario(@Param("usuarioId") Long usuarioId, @Param("huella") String huella,
                      @Param("ahora") LocalDateTime ahora);

    @Modifying
    @Query("""
            update CodigoRespaldo c set c.usadoEn = :ahora
            where c.administradorId = :administradorId and c.codigoHash = :huella and c.usadoEn is null""")
    int usarDeAdministrador(@Param("administradorId") Long administradorId, @Param("huella") String huella,
                            @Param("ahora") LocalDateTime ahora);
}
