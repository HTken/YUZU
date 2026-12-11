package com.yuzu.backend.carta;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.pedido.MesaUnida;
import com.yuzu.backend.pedido.MesaUnidaRepository;
import com.yuzu.backend.pedido.Pedido;
import com.yuzu.backend.pedido.PedidoRepository;
import com.yuzu.backend.usuario.UsuarioRepository;

/** "Llama al mozo" y "Pide la cuenta": registrar las llamadas de la carta y que el personal las atienda. */
@Service
public class LlamadasService {

    private final LlamadaMesaRepository llamadas;
    private final MesaRepository mesas;
    private final PedidoRepository pedidos;
    private final MesaUnidaRepository mesasUnidas;
    private final UsuarioRepository usuarios;
    private final ApplicationEventPublisher eventos;

    public LlamadasService(LlamadaMesaRepository llamadas, MesaRepository mesas, PedidoRepository pedidos,
                           MesaUnidaRepository mesasUnidas, UsuarioRepository usuarios,
                           ApplicationEventPublisher eventos) {
        this.llamadas = llamadas;
        this.mesas = mesas;
        this.pedidos = pedidos;
        this.mesasUnidas = mesasUnidas;
        this.usuarios = usuarios;
        this.eventos = eventos;
    }

    /**
     * Una llamada desde la carta de una mesa (público, sin sesión). La mesa se bloquea para que dos toques seguidos no
     * creen dos avisos. Ver las reglas en ReglasCarta.
     */
    @Transactional
    public LlamadaRespuestaDto registrar(Mesa mesa, String tipo) {
        Long restauranteId = mesa.getRestauranteId();
        mesas.bloquearPorId(mesa.getId(), restauranteId);
        LocalDateTime ahora = Tiempo.ahora();

        LlamadaMesa pendiente = llamadas.pendientesDeLaMesa(restauranteId, mesa.getId(), tipo,
                ahora.minus(ReglasCarta.VIGENCIA)).stream().findFirst().orElse(null);
        long ultimaHora = llamadas.countByRestauranteIdAndMesaIdAndCreadaEnAfter(restauranteId, mesa.getId(),
                ahora.minusHours(1));
        ReglasCarta.Decision decision = ReglasCarta.decidir(
                pendiente == null ? null : pendiente.getUltimoAvisoEn(), ultimaHora, ahora);
        String respuesta = ReglasCarta.respuesta(tipo, decision);

        if (decision == ReglasCarta.Decision.NUEVA) {
            pendiente = new LlamadaMesa();
            pendiente.setRestauranteId(restauranteId);
            pendiente.setMesaId(mesa.getId());
            pendiente.setTipo(tipo);
            pendiente.setCreadaEn(ahora);
        }
        if (decision == ReglasCarta.Decision.NUEVA || decision == ReglasCarta.Decision.RECORDAR) {
            pendiente.setUltimoAvisoEn(ahora);
            llamadas.save(pendiente);
            eventos.publishEvent(new LlamadaNueva(restauranteId, armar(List.of(pendiente), restauranteId).get(0)));
        }
        return new LlamadaRespuestaDto(respuesta);
    }

    /** Las llamadas sin atender (de los últimos 30 minutos), de la más antigua a la más nueva. */
    @Transactional(readOnly = true)
    public List<LlamadaDto> pendientes() {
        Long restauranteId = SesionActual.restauranteId();
        return armar(llamadas.pendientes(restauranteId, Tiempo.ahora().minus(ReglasCarta.VIGENCIA)), restauranteId);
    }

    /** Alguien del local tocó "Voy". Si otro ya la atendió, no pasa nada (dos mozos pueden tocar a la vez). */
    @Transactional
    public List<LlamadaDto> atender(Long id) {
        Long restauranteId = SesionActual.restauranteId();
        LlamadaMesa llamada = llamadas.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ese aviso ya no existe"));
        if (llamada.getAtendidaEn() == null) {
            llamada.setAtendidaEn(Tiempo.ahora());
            llamada.setAtendidaPor(usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                    .map(u -> u.getNombre())
                    .orElseGet(SesionActual::usuario));
            llamadas.save(llamada);
        }
        return pendientes();
    }

    private List<LlamadaDto> armar(List<LlamadaMesa> lista, Long restauranteId) {
        if (lista.isEmpty()) {
            return List.of();
        }
        Map<Long, String> nombres = mesas.findByRestauranteId(restauranteId).stream()
                .collect(Collectors.toMap(Mesa::getId, Mesa::getNombre));
        Map<Long, String> mozos = mozosPorMesa(restauranteId);
        return lista.stream().map(l -> {
            String mesa = nombres.getOrDefault(l.getMesaId(), "Mesa");
            return new LlamadaDto(l.getId(), l.getMesaId(), mesa, l.getTipo(), ReglasCarta.texto(l.getTipo(), mesa),
                    Tiempo.iso(l.getCreadaEn()), Tiempo.iso(l.getUltimoAvisoEn()), mozos.get(l.getMesaId()));
        }).toList();
    }

    /** Quién atiende cada mesa ocupada (la de la cuenta y las mesas unidas a ella). */
    private Map<Long, String> mozosPorMesa(Long restauranteId) {
        List<Pedido> abiertos = pedidos.findByRestauranteIdAndEstado(restauranteId, Pedido.ABIERTO);
        Map<Long, String> porMesa = new HashMap<>();
        Map<Long, String> porPedido = new HashMap<>();
        for (Pedido p : abiertos) {
            porPedido.put(p.getId(), p.getMozo());
            if (p.getMesaId() != null) {
                porMesa.put(p.getMesaId(), p.getMozo());
            }
        }
        if (!porPedido.isEmpty()) {
            for (MesaUnida u : mesasUnidas.findByRestauranteIdAndPedidoIdIn(restauranteId, porPedido.keySet())) {
                porMesa.put(u.getMesaId(), porPedido.get(u.getPedidoId()));
            }
        }
        return porMesa;
    }
}
