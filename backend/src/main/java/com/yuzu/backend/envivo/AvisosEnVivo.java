package com.yuzu.backend.envivo;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Manda el aviso de platos listos al mozo de la cuenta, pero solo cuando el cambio ya quedó guardado en la base de
 * datos: si algo falla y se deshace, el mozo no recibe un aviso de algo que no pasó.
 */
@Component
public class AvisosEnVivo {

    private final CanalEnVivo canal;

    public AvisosEnVivo(CanalEnVivo canal) {
        this.canal = canal;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void platosListos(PlatosListos aviso) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("pedidoId", aviso.pedidoId());
        datos.put("tipo", aviso.tipo());
        datos.put("mesaId", aviso.mesaId());
        datos.put("etiqueta", aviso.etiqueta());
        datos.put("platos", aviso.platos());
        canal.avisarUsuario(aviso.restauranteId(), aviso.mozoId(), "listos", datos);
    }
}
