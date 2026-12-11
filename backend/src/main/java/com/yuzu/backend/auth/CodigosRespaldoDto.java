package com.yuzu.backend.auth;

import java.util.List;

/** Los códigos de respaldo recién creados: se muestran una sola vez (en la base solo queda su huella). */
public record CodigosRespaldoDto(List<String> codigos) {
}
