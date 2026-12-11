package com.yuzu.backend.reserva;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.cliente.Cliente;
import com.yuzu.backend.cliente.ClienteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.pedido.MesaUnidaRepository;
import com.yuzu.backend.pedido.Pedido;
import com.yuzu.backend.pedido.PedidoDto;
import com.yuzu.backend.pedido.PedidoRepository;
import com.yuzu.backend.pedido.PedidosService;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Reservas de mesas. El restaurante sale siempre del token (SesionActual) y todas las búsquedas lo incluyen: una
 * reserva, mesa o cliente de otro restaurante responde "no encontrada".
 */
@Service
public class ReservasService {

    private final ReservaRepository reservas;
    private final ReservaMesaRepository reservaMesas;
    private final MesaRepository mesas;
    private final ClienteRepository clientes;
    private final Sucursales sucursales;
    private final PedidoRepository pedidos;
    private final MesaUnidaRepository mesasUnidas;
    private final PedidosService pedidosService;
    private final UsuarioRepository usuarios;

    public ReservasService(ReservaRepository reservas,
                           ReservaMesaRepository reservaMesas,
                           MesaRepository mesas,
                           ClienteRepository clientes, Sucursales sucursales,
                           PedidoRepository pedidos,
                           MesaUnidaRepository mesasUnidas,
                           PedidosService pedidosService,
                           UsuarioRepository usuarios) {
        this.reservas = reservas;
        this.reservaMesas = reservaMesas;
        this.mesas = mesas;
        this.clientes = clientes;
        this.sucursales = sucursales;
        this.pedidos = pedidos;
        this.mesasUnidas = mesasUnidas;
        this.pedidosService = pedidosService;
        this.usuarios = usuarios;
    }

    // ------------------------------------------------------------------- consultas

    @Transactional(readOnly = true)
    public List<ReservaDto> delDia(String fecha) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDate dia = ReglasReservas.dia(fecha, Tiempo.ahora());
        return armar(reservas.entre(restauranteId, ReglasReservas.inicioDelDia(dia), ReglasReservas.finDelDia(dia)),
                restauranteId);
    }

    /** Las que ahora mismo se ven en el mapa: pendientes, desde 1 hora antes hasta 15 minutos después de su hora. */
    @Transactional(readOnly = true)
    public List<ReservaDto> enElMapa() {
        Long restauranteId = SesionActual.restauranteId();
        LocalDateTime ahora = Tiempo.ahora();
        List<Reserva> cercanas = reservas.pendientesEntre(restauranteId,
                ahora.minus(ReglasReservas.TOLERANCIA).minusSeconds(1),
                ahora.plus(ReglasReservas.ANTES_EN_EL_MAPA).plusSeconds(1)).stream()
                .filter(r -> ReglasReservas.enElMapa(r.getEstado(), r.getFechaHora(), ahora))
                .toList();
        return armar(cercanas, restauranteId);
    }

    /**
     * La próxima reserva pendiente de una mesa ("12/12 a las 8:00 pm, Juan Pérez"), o null si no tiene. Sirve para no
     * desactivar una mesa que alguien reservó.
     */
    @Transactional(readOnly = true)
    public String proximaReservaDeLaMesa(Long restauranteId, Long mesaId) {
        LocalDateTime ahora = Tiempo.ahora();
        return reservas.pendientesDeLaMesa(restauranteId, mesaId, ahora.minus(ReglasReservas.TOLERANCIA)).stream()
                .findFirst()
                .map(r -> ReglasReservas.fechaLima(r.getFechaHora()) + " a las "
                        + ReglasReservas.horaLima(r.getFechaHora()) + ", " + r.getNombre())
                .orElse(null);
    }

    // --------------------------------------------------------------------- cambios

    @Transactional
    public ReservaDto crear(ReservaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDateTime ahora = Tiempo.ahora();
        ReglasReservas.Datos datos = ReglasReservas.datos(request.fechaHora(), request.personas(), request.nombre(),
                request.telefono(), request.nota(), request.mesaIds(), ahora, true);
        exigirCliente(request.clienteId(), restauranteId);
        exigirMesasLibresDeReservas(datos, null, restauranteId, ahora);

        Reserva reserva = new Reserva();
        reserva.setRestauranteId(restauranteId);
        aplicar(reserva, datos, request.clienteId());
        reserva.setCreadaPor(quienSoy(restauranteId));
        reserva.setCreadaEn(ahora);
        reservas.save(reserva);
        guardarMesas(reserva, datos.mesaIds());
        return armar(reserva, restauranteId);
    }

    @Transactional
    public ReservaDto editar(Long id, ReservaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDateTime ahora = Tiempo.ahora();
        Reserva reserva = bloqueada(id, restauranteId);
        ReglasReservas.exigirEditable(
                ReglasReservas.estadoEfectivo(reserva.getEstado(), reserva.getFechaHora(), ahora));

        // Si no cambia la hora, no se revisa que esté en el futuro (así se corrige el teléfono a último momento).
        LocalDateTime nuevaHora = ReglasReservas.fechaHora(request.fechaHora());
        boolean cambiaLaHora = !nuevaHora.equals(reserva.getFechaHora());
        ReglasReservas.Datos datos = ReglasReservas.datos(request.fechaHora(), request.personas(), request.nombre(),
                request.telefono(), request.nota(), request.mesaIds(), ahora, cambiaLaHora);
        exigirCliente(request.clienteId(), restauranteId);
        exigirMesasLibresDeReservas(datos, reserva.getId(), restauranteId, ahora);

        aplicar(reserva, datos, request.clienteId());
        reserva.setActualizadaPor(quienSoy(restauranteId));
        reserva.setActualizadaEn(ahora);
        reservas.save(reserva);
        guardarMesas(reserva, datos.mesaIds());
        return armar(reserva, restauranteId);
    }

    /** Cancelar, marcar "No llegó" o volver a dejarla pendiente (ver ReglasReservas.exigirCambio). */
    @Transactional
    public ReservaDto cambiarEstado(Long id, String estado) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDateTime ahora = Tiempo.ahora();
        Reserva reserva = bloqueada(id, restauranteId);
        ReglasReservas.exigirCambio(reserva.getEstado(), estado, reserva.getFechaHora(), ahora);

        if (ReglasReservas.PENDIENTE.equals(estado)) {
            // Al recuperarla, sus mesas no pueden haberse reservado para otro mientras tanto.
            List<Long> suyas = mesasDe(List.of(reserva), restauranteId).getOrDefault(reserva.getId(), List.of());
            ReglasReservas.Datos datos = new ReglasReservas.Datos(reserva.getFechaHora(), reserva.getPersonas(),
                    reserva.getNombre(), reserva.getTelefono(), reserva.getNota(), suyas);
            exigirMesasLibresDeReservas(datos, reserva.getId(), restauranteId, ahora);
        }
        reserva.setEstado(estado);
        reserva.setActualizadaPor(quienSoy(restauranteId));
        reserva.setActualizadaEn(ahora);
        reservas.save(reserva);
        return armar(reserva, restauranteId);
    }

    /**
     * Llegó el cliente: se abre su cuenta en la primera mesa y se le juntan las demás (todas tienen que estar libres),
     * con su cliente frecuente si lo tiene. La reserva queda "Llegó" con esas mesas.
     */
    @Transactional
    public LlegoDto llego(Long id, List<Long> mesaIdsPedidas) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDateTime ahora = Tiempo.ahora();
        Reserva reserva = bloqueada(id, restauranteId);
        ReglasReservas.exigirLlegada(reserva.getEstado(), reserva.getFechaHora(), ahora);

        List<Long> elegidas = ReglasReservas.mesas(mesaIdsPedidas);
        if (elegidas.isEmpty()) {
            elegidas = mesasDe(List.of(reserva), restauranteId).getOrDefault(reserva.getId(), List.of());
        }
        if (elegidas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige en qué mesa se sienta el cliente");
        }

        // Todas libres antes de tocar nada (si una está ocupada, no se abre ninguna cuenta).
        for (Mesa mesa : bloquearMesas(elegidas, restauranteId)) {
            if (pedidos.findByRestauranteIdAndMesaIdAndEstado(restauranteId, mesa.getId(), Pedido.ABIERTO)
                    .isPresent()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La " + mesa.getNombre()
                        + " está ocupada (tiene una cuenta abierta). Elige otra mesa o espera a que se libere.");
            }
            if (mesasUnidas.existsByRestauranteIdAndMesaId(restauranteId, mesa.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La " + mesa.getNombre()
                        + " está unida a la cuenta de otra mesa. Elige otra mesa o sepárala primero.");
            }
        }

        Long principal = elegidas.get(0);
        PedidoDto cuenta = pedidosService.abrir(principal);
        for (Long otra : elegidas.subList(1, elegidas.size())) {
            pedidosService.juntar(cuenta.id(), otra);
        }
        if (reserva.getClienteId() != null
                && clientes.findByIdAndRestauranteId(reserva.getClienteId(), sucursales.cuentaClientes(restauranteId)).isPresent()) {
            pedidosService.asignarCliente(cuenta.id(), reserva.getClienteId());
        }

        reserva.setEstado(ReglasReservas.LLEGO);
        reserva.setPedidoId(cuenta.id());
        reserva.setLlegoEn(ahora);
        reserva.setActualizadaPor(quienSoy(restauranteId));
        reserva.setActualizadaEn(ahora);
        reservas.save(reserva);
        guardarMesas(reserva, elegidas);
        return new LlegoDto(armar(reserva, restauranteId), principal, cuenta.id());
    }

    // ------------------------------------------------------------------- ayudantes

    private Reserva bloqueada(Long id, Long restauranteId) {
        return reservas.bloquearPorId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada"));
    }

    private void aplicar(Reserva reserva, ReglasReservas.Datos datos, Long clienteId) {
        reserva.setFechaHora(datos.fechaHora());
        reserva.setPersonas(datos.personas());
        reserva.setNombre(datos.nombre());
        reserva.setTelefono(datos.telefono());
        reserva.setNota(datos.nota());
        reserva.setClienteId(clienteId);
    }

    private void exigirCliente(Long clienteId, Long restauranteId) {
        if (clienteId != null && clientes.findByIdAndRestauranteId(clienteId, sucursales.cuentaClientes(restauranteId)).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado");
        }
    }

    /**
     * Las mesas tienen que ser del restaurante y estar activas, y no tener otra reserva pendiente a menos de 2 horas.
     * Se bloquean (siempre en el mismo orden) para que dos personas no reserven la misma mesa a la vez.
     */
    private void exigirMesasLibresDeReservas(ReglasReservas.Datos datos, Long reservaId, Long restauranteId,
                                             LocalDateTime ahora) {
        if (datos.mesaIds().isEmpty()) {
            return;
        }
        Map<Long, Mesa> porId = bloquearMesas(datos.mesaIds(), restauranteId).stream()
                .collect(Collectors.toMap(Mesa::getId, Function.identity()));

        List<Reserva> cercanas = reservas.pendientesEntre(restauranteId,
                        datos.fechaHora().minus(ReglasReservas.SEPARACION),
                        datos.fechaHora().plus(ReglasReservas.SEPARACION)).stream()
                .filter(r -> !r.getId().equals(reservaId))
                // Una que ya pasó su tolerancia se ve "No llegó": no ocupa la mesa.
                .filter(r -> ReglasReservas.PENDIENTE.equals(
                        ReglasReservas.estadoEfectivo(r.getEstado(), r.getFechaHora(), ahora)))
                .filter(r -> ReglasReservas.chocan(r.getFechaHora(), datos.fechaHora()))
                .toList();
        if (cercanas.isEmpty()) {
            return;
        }
        Map<Long, List<Long>> mesasDeCercanas = mesasDe(cercanas, restauranteId);
        for (Reserva otra : cercanas) {
            for (Long mesaId : mesasDeCercanas.getOrDefault(otra.getId(), List.of())) {
                if (porId.containsKey(mesaId)) {
                    throw ReglasReservas.choque(porId.get(mesaId).getNombre(), otra.getFechaHora(), otra.getNombre(),
                            otra.getPersonas());
                }
            }
        }
    }

    /** Las mesas, bloqueadas en orden de id. Tienen que existir en el restaurante y estar activas. */
    private List<Mesa> bloquearMesas(Collection<Long> ids, Long restauranteId) {
        List<Mesa> bloqueadas = new ArrayList<>();
        for (Long id : ids.stream().sorted().toList()) {
            Mesa mesa = mesas.bloquearPorId(id, restauranteId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mesa no encontrada"));
            if (!mesa.isActivo()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "La " + mesa.getNombre() + " está desactivada. Elige otra mesa.");
            }
            bloqueadas.add(mesa);
        }
        return bloqueadas;
    }

    private void guardarMesas(Reserva reserva, List<Long> mesaIds) {
        reservaMesas.borrarDeLaReserva(reserva.getRestauranteId(), reserva.getId());
        List<ReservaMesa> nuevas = new ArrayList<>();
        for (int i = 0; i < mesaIds.size(); i++) {
            ReservaMesa rm = new ReservaMesa();
            rm.setRestauranteId(reserva.getRestauranteId());
            rm.setReservaId(reserva.getId());
            rm.setMesaId(mesaIds.get(i));
            rm.setOrden(i);
            nuevas.add(rm);
        }
        reservaMesas.saveAll(nuevas);
    }

    /** Las mesas de cada reserva, en orden (la principal primero). */
    private Map<Long, List<Long>> mesasDe(List<Reserva> lista, Long restauranteId) {
        Map<Long, List<Long>> porReserva = new HashMap<>();
        if (lista.isEmpty()) {
            return porReserva;
        }
        for (ReservaMesa rm : reservaMesas.findByRestauranteIdAndReservaIdInOrderByOrdenAsc(restauranteId,
                lista.stream().map(Reserva::getId).toList())) {
            porReserva.computeIfAbsent(rm.getReservaId(), k -> new ArrayList<>()).add(rm.getMesaId());
        }
        return porReserva;
    }

    private String quienSoy(Long restauranteId) {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> u.getNombre())
                .orElseGet(SesionActual::usuario);
    }

    private ReservaDto armar(Reserva reserva, Long restauranteId) {
        return armar(List.of(reserva), restauranteId).get(0);
    }

    private List<ReservaDto> armar(List<Reserva> lista, Long restauranteId) {
        if (lista.isEmpty()) {
            return List.of();
        }
        LocalDateTime ahora = Tiempo.ahora();
        Map<Long, List<Long>> mesasPorReserva = mesasDe(lista, restauranteId);
        Map<Long, String> nombresDeMesas = mesas.findByRestauranteId(restauranteId).stream()
                .collect(Collectors.toMap(Mesa::getId, Mesa::getNombre));
        List<Long> idsClientes = lista.stream().map(Reserva::getClienteId).filter(c -> c != null).distinct().toList();
        Map<Long, Cliente> clientesPorId = idsClientes.isEmpty() ? Map.of()
                : clientes.findByRestauranteIdAndIdIn(sucursales.cuentaClientes(restauranteId), idsClientes).stream()
                        .collect(Collectors.toMap(Cliente::getId, Function.identity()));

        return lista.stream().map(r -> {
            Cliente cliente = r.getClienteId() == null ? null : clientesPorId.get(r.getClienteId());
            List<MesaDeReservaDto> suyas = mesasPorReserva.getOrDefault(r.getId(), List.of()).stream()
                    .map(id -> new MesaDeReservaDto(id, nombresDeMesas.getOrDefault(id, "Mesa")))
                    .toList();
            return new ReservaDto(
                    r.getId(),
                    Tiempo.iso(r.getFechaHora()),
                    r.getPersonas(),
                    r.getNombre(),
                    r.getTelefono(),
                    cliente == null ? null
                            : new ClienteDeReservaDto(cliente.getId(), cliente.getDni(), cliente.getNombre()),
                    r.getNota(),
                    ReglasReservas.estadoEfectivo(r.getEstado(), r.getFechaHora(), ahora),
                    ReglasReservas.enElMapa(r.getEstado(), r.getFechaHora(), ahora),
                    suyas,
                    r.getPedidoId(),
                    r.getLlegoEn() == null ? null : Tiempo.iso(r.getLlegoEn()),
                    r.getCreadaPor(),
                    Tiempo.iso(r.getCreadaEn()),
                    r.getActualizadaPor());
        }).toList();
    }
}
