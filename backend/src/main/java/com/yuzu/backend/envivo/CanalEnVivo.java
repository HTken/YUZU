package com.yuzu.backend.envivo;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

/**
 * Las conexiones "en vivo" abiertas (una por pestaña o celular), separadas por restaurante: un aviso de un restaurante
 * nunca llega a otro. Usa Server-Sent Events: el navegador deja una conexión abierta y el servidor le escribe cuando hay
 * algo nuevo.
 *
 * <p>Vive en la memoria de este servidor: alcanza mientras YUZU corra en un solo servidor (como en el Droplet). Si algún
 * día hay varios servidores a la vez, los avisos tendrían que pasar por algo compartido (por ejemplo, Redis).
 */
@Component
public class CanalEnVivo {

    private static final Logger log = LoggerFactory.getLogger(CanalEnVivo.class);

    /** Cada conexión dura como máximo esto; luego el navegador se vuelve a conectar solo. */
    static final long DURACION_MS = 15 * 60 * 1000L;

    /** Si se pasa (muchas pestañas abiertas), se cierra la conexión más antigua del restaurante. */
    static final int MAXIMO_POR_RESTAURANTE = 200;

    /** Cuánto espera el navegador para reconectarse si se corta la conexión. */
    private static final long RECONECTAR_MS = 5000;

    /** Una pantalla abierta: de qué usuario y con qué rol (ADMIN, CAJERO, MOZO o COCINA). */
    private record Oyente(Long usuarioId, String rol, SseEmitter emisor) {
    }

    private final Map<Long, CopyOnWriteArrayList<Oyente>> porRestaurante = new ConcurrentHashMap<>();

    /**
     * Los avisos se escriben desde un solo hilo aparte: así quien hizo el cambio no espera a que les llegue a todos, y
     * dos avisos nunca se escriben a la vez en la misma conexión.
     */
    private final ExecutorService envios = Executors.newSingleThreadExecutor(tarea -> {
        Thread hilo = new Thread(tarea, "yuzu-en-vivo");
        hilo.setDaemon(true);
        return hilo;
    });

    /** Abre una conexión en vivo para un usuario de un restaurante. */
    public SseEmitter suscribir(Long restauranteId, Long usuarioId, String rol) {
        SseEmitter emisor = new SseEmitter(DURACION_MS);
        Oyente oyente = new Oyente(usuarioId, rol, emisor);
        CopyOnWriteArrayList<Oyente> oyentes = porRestaurante.computeIfAbsent(restauranteId,
                id -> new CopyOnWriteArrayList<>());
        oyentes.add(oyente);

        emisor.onCompletion(() -> quitar(restauranteId, oyente));
        emisor.onError(error -> quitar(restauranteId, oyente));
        emisor.onTimeout(() -> {
            quitar(restauranteId, oyente);
            // Se cierra normal (no como error): el navegador se vuelve a conectar solo.
            emisor.complete();
        });

        while (oyentes.size() > MAXIMO_POR_RESTAURANTE) {
            Oyente masAntiguo = oyentes.remove(0);
            masAntiguo.emisor().complete();
        }

        // El primer mensaje confirma la conexión y le dice al navegador cada cuánto reintentar si se corta.
        enviar(restauranteId, oyente, () -> SseEmitter.event().name("hola").reconnectTime(RECONECTAR_MS)
                .data(Map.of("conectado", true), MediaType.APPLICATION_JSON));
        return emisor;
    }

    /** Avisa a todas las pantallas del restaurante qué cambió (ver {@link ReglasEnVivo#temas}). */
    public void publicar(Long restauranteId, List<String> temas) {
        if (temas.isEmpty() || sinOyentes(restauranteId)) {
            return;
        }
        Map<String, Object> datos = Map.of("temas", temas);
        envios.execute(() -> {
            for (Oyente oyente : oyentes(restauranteId)) {
                enviar(restauranteId, oyente,
                        () -> SseEmitter.event().name("cambio").data(datos, MediaType.APPLICATION_JSON));
            }
        });
    }

    /** Un aviso solo para las pantallas de un usuario (todas sus pestañas y celulares) del restaurante. */
    public void avisarUsuario(Long restauranteId, Long usuarioId, String evento, Object datos) {
        if (usuarioId == null || sinOyentes(restauranteId)) {
            return;
        }
        envios.execute(() -> {
            for (Oyente oyente : oyentes(restauranteId)) {
                if (usuarioId.equals(oyente.usuarioId())) {
                    enviar(restauranteId, oyente,
                            () -> SseEmitter.event().name(evento).data(datos, MediaType.APPLICATION_JSON));
                }
            }
        });
    }

    /** Un aviso para las pantallas del restaurante abiertas por usuarios con alguno de esos roles. */
    public void avisarRoles(Long restauranteId, Set<String> roles, String evento, Object datos) {
        if (roles.isEmpty() || sinOyentes(restauranteId)) {
            return;
        }
        envios.execute(() -> {
            for (Oyente oyente : oyentes(restauranteId)) {
                if (roles.contains(oyente.rol())) {
                    enviar(restauranteId, oyente,
                            () -> SseEmitter.event().name(evento).data(datos, MediaType.APPLICATION_JSON));
                }
            }
        });
    }

    /** Cuántas conexiones en vivo tiene abiertas el restaurante. */
    public int conectados(Long restauranteId) {
        return oyentes(restauranteId).size();
    }

    /**
     * Un comentario vacío cada 20 segundos: así ni el navegador ni el proxy (Caddy) cortan una conexión que lleva rato
     * sin avisos, y se descubren las que ya se cerraron del otro lado.
     */
    @Scheduled(fixedDelay = 20000, initialDelay = 20000)
    public void mantenerConexiones() {
        envios.execute(() -> porRestaurante.forEach((restauranteId, oyentes) -> {
            for (Oyente oyente : oyentes) {
                enviar(restauranteId, oyente, () -> SseEmitter.event().comment("sigo aqui"));
            }
        }));
    }

    /** Al apagar el servidor se cierran las conexiones, para no hacerlo esperar; los navegadores se reconectan solos. */
    @EventListener(ContextClosedEvent.class)
    public void alApagar() {
        envios.shutdownNow();
        porRestaurante.values().forEach(oyentes -> oyentes.forEach(oyente -> {
            try {
                oyente.emisor().complete();
            } catch (RuntimeException e) {
                // Ya estaba cerrada.
            }
        }));
        porRestaurante.clear();
    }

    private List<Oyente> oyentes(Long restauranteId) {
        List<Oyente> oyentes = porRestaurante.get(restauranteId);
        return oyentes == null ? List.of() : oyentes;
    }

    private boolean sinOyentes(Long restauranteId) {
        return oyentes(restauranteId).isEmpty();
    }

    private void enviar(Long restauranteId, Oyente oyente, Supplier<SseEventBuilder> evento) {
        try {
            oyente.emisor().send(evento.get());
        } catch (IOException | IllegalStateException e) {
            // La pestaña se cerró o se cortó la conexión: el servidor web la termina de cerrar solo.
            log.debug("Conexión en vivo cerrada (restaurante {}): {}", restauranteId, e.getMessage());
            quitar(restauranteId, oyente);
        }
    }

    private void quitar(Long restauranteId, Oyente oyente) {
        porRestaurante.computeIfPresent(restauranteId, (id, oyentes) -> {
            oyentes.remove(oyente);
            return oyentes.isEmpty() ? null : oyentes;
        });
    }
}
