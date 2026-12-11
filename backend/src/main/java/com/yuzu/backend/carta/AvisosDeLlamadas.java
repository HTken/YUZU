package com.yuzu.backend.carta;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.yuzu.backend.envivo.CanalEnVivo;
import com.yuzu.backend.envivo.ReglasEnVivo;

/**
 * Avisa al instante a mozos, cajeros y administradores del restaurante (no a cocina) que una mesa llama. La carta no
 * tiene sesión, así que el aviso no sale solo como los demás cambios (AvisoDeCambiosInterceptor): se manda aquí, recién
 * cuando la llamada quedó guardada.
 */
@Component
public class AvisosDeLlamadas {

    static final Set<String> ROLES_QUE_ATIENDEN = Set.of("ADMIN", "CAJERO", "MOZO");

    private final CanalEnVivo canal;

    public AvisosDeLlamadas(CanalEnVivo canal) {
        this.canal = canal;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void nueva(LlamadaNueva aviso) {
        canal.avisarRoles(aviso.restauranteId(), ROLES_QUE_ATIENDEN, "llamada", aviso.llamada());
        canal.publicar(aviso.restauranteId(), List.of(ReglasEnVivo.LLAMADAS));
    }
}
