package com.yuzu.backend.restaurante;

import org.springframework.stereotype.Service;

import com.yuzu.backend.config.Tiempo;

/**
 * Anota en el historial las bajas (suspensiones) y las recuperaciones de los restaurantes, para las métricas de la
 * consola (las altas salen de la fecha en que se creó cada restaurante). Se llama dentro de la misma transacción que cambia el estado del restaurante.
 */
@Service
public class HistorialRestaurantes {

    private final EventoRestauranteRepository eventos;

    public HistorialRestaurantes(EventoRestauranteRepository eventos) {
        this.eventos = eventos;
    }

    public void suspendido(Long restauranteId, String detalle) {
        anotar(restauranteId, EventoRestaurante.SUSPENDIDO, detalle);
    }

    public void reactivado(Long restauranteId, String detalle) {
        anotar(restauranteId, EventoRestaurante.REACTIVADO, detalle);
    }

    private void anotar(Long restauranteId, String tipo, String detalle) {
        EventoRestaurante e = new EventoRestaurante();
        e.setRestauranteId(restauranteId);
        e.setTipo(tipo);
        e.setDetalle(detalle);
        e.setOcurridoEn(Tiempo.ahora());
        eventos.save(e);
    }
}
