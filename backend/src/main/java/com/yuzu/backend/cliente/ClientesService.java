package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.pedido.ReglasEntrega;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Clientes frecuentes. El restaurante sale siempre del token: un cliente de otro restaurante responde "no encontrado".
 * Con varias sucursales (Mejora 12) los clientes y el programa de puntos son los mismos en todas: se guardan con el id
 * de la principal ({@link Sucursales#cuentaClientes}) y sus visitas se buscan en todas las sucursales del grupo.
 * Registrar, editar y ver: administrador, cajero y mozo. Ajustar puntos a mano y cambiar el programa de puntos: solo
 * el administrador (ver SecurityConfig).
 */
@Service
public class ClientesService {

    private static final int MAXIMO_LISTA = 50;
    private static final int MAXIMO_VISITAS = 20;
    private static final int MAXIMO_FAVORITOS = 5;
    private static final int MAXIMO_MOVIMIENTOS = 20;
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final ClienteRepository clientes;
    private final MovimientoPuntosRepository movimientos;
    private final ProgramaPuntosRepository programas;
    private final ClientesConsultas consultas;
    private final PuntosService puntos;
    private final UsuarioRepository usuarios;
    private final Sucursales sucursales;

    public ClientesService(ClienteRepository clientes,
                           MovimientoPuntosRepository movimientos,
                           ProgramaPuntosRepository programas,
                           ClientesConsultas consultas,
                           PuntosService puntos,
                           UsuarioRepository usuarios,
                           Sucursales sucursales) {
        this.clientes = clientes;
        this.movimientos = movimientos;
        this.programas = programas;
        this.consultas = consultas;
        this.puntos = puntos;
        this.usuarios = usuarios;
        this.sucursales = sucursales;
    }

    /** Con qué id están guardados los clientes de esta sucursal (el de la principal del grupo). */
    private Long cuenta() {
        return sucursales.cuentaClientes(SesionActual.restauranteId());
    }

    /**
     * Busca por DNI (si se escriben números: los que empiezan así) o por nombre. Sin texto, los últimos que se
     * registraron o cambiaron. Como mucho 50.
     */
    @Transactional(readOnly = true)
    public List<ClienteDto> buscar(String texto) {
        Long restauranteId = cuenta();
        String limpio = texto == null ? "" : texto.trim().replaceAll("\\s+", " ");
        PageRequest pagina = PageRequest.of(0, MAXIMO_LISTA);

        List<Cliente> encontrados;
        if (limpio.isEmpty()) {
            encontrados = clientes.findByRestauranteIdOrderByActualizadoEnDesc(restauranteId, pagina);
        } else if (limpio.matches("\\d+")) {
            encontrados = clientes.findByRestauranteIdAndDniStartingWithOrderByNombreAsc(restauranteId, limpio, pagina);
        } else {
            encontrados = clientes.findByRestauranteIdAndNombreContainingOrderByNombreAsc(restauranteId, limpio, pagina);
        }
        return conEstadisticas(restauranteId, encontrados);
    }

    @Transactional(readOnly = true)
    public ClienteDetalleDto obtener(Long id) {
        Long restauranteId = cuenta();
        return detalle(cliente(id, restauranteId));
    }

    @Transactional
    public ClienteDto crear(ClienteRequest request) {
        Long restauranteId = cuenta();
        Cliente cliente = new Cliente();
        cliente.setRestauranteId(restauranteId);
        cliente.setCreadoPor(operador(restauranteId));
        cliente.setCreadoEn(Tiempo.ahora());
        aplicar(cliente, request, restauranteId);
        return conEstadisticas(restauranteId, List.of(clientes.save(cliente))).get(0);
    }

    @Transactional
    public ClienteDto actualizar(Long id, ClienteRequest request) {
        Long restauranteId = cuenta();
        Cliente cliente = cliente(id, restauranteId);
        aplicar(cliente, request, restauranteId);
        return conEstadisticas(restauranteId, List.of(clientes.save(cliente))).get(0);
    }

    /** Suma o quita puntos a mano, con motivo (solo el administrador). */
    @Transactional
    public ClienteDetalleDto ajustar(Long id, AjustePuntosRequest request) {
        Long sucursal = SesionActual.restauranteId();
        Cliente cliente = puntos.bloquear(id, sucursal);
        String motivo = ReglasCliente.ajuste(request.puntos(), cliente.getPuntos(), request.motivo());
        puntos.mover(cliente, sucursal, MovimientoPuntos.AJUSTE, request.puntos(), null, null, motivo,
                operador(sucursal), Tiempo.ahora());
        return detalle(cliente);
    }

    @Transactional(readOnly = true)
    public ProgramaPuntosDto programa() {
        return puntos.programa(SesionActual.restauranteId());
    }

    @Transactional
    public ProgramaPuntosDto guardarPrograma(ProgramaPuntosRequest request) {
        Long restauranteId = cuenta();
        ProgramaPuntos programa = programas.findById(restauranteId).orElseGet(() -> {
            ProgramaPuntos nuevo = new ProgramaPuntos();
            nuevo.setRestauranteId(restauranteId);
            return nuevo;
        });
        programa.setActivo(request.activo());
        programa.setSolesPorPunto(ReglasCliente.solesPorPunto(request.solesPorPunto()));
        programa.setValorPunto(ReglasCliente.valorPunto(request.valorPunto()));
        programa.setActualizadoEn(Tiempo.ahora());
        programas.save(programa);
        return puntos.programa(restauranteId);
    }

    /** El cliente para mostrarlo en una cuenta, o null si no existe en este restaurante (o en su grupo). */
    @Transactional(readOnly = true)
    public ClienteEnCuentaDto enCuenta(Long clienteId, Long restauranteId) {
        if (clienteId == null) {
            return null;
        }
        return clientes.findByIdAndRestauranteId(clienteId, sucursales.cuentaClientes(restauranteId))
                .map(ClienteEnCuentaDto::desde).orElse(null);
    }

    // ------------------------------------------------------------------ ayudas

    private Cliente cliente(Long id, Long restauranteId) {
        return clientes.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado"));
    }

    /** Revisa los datos y los pone en el cliente. El DNI no se puede repetir dentro del restaurante. */
    private void aplicar(Cliente cliente, ClienteRequest request, Long restauranteId) {
        String dni = ReglasCliente.dni(request.dni());
        clientes.findByRestauranteIdAndDni(restauranteId, dni)
                .filter(otro -> !otro.getId().equals(cliente.getId()))
                .ifPresent(otro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ya hay un cliente con el DNI " + dni + ": " + otro.getNombre() + ". Búscalo por su DNI.");
                });
        cliente.setDni(dni);
        cliente.setNombre(ReglasCliente.nombre(request.nombre()));
        cliente.setCelular(ReglasCliente.celular(request.celular()));
        cliente.setCorreo(ReglasCliente.correo(request.correo()));
        cliente.setCumpleanos(ReglasCliente.cumpleanos(request.cumpleanos(), LocalDate.now(LIMA)));
        cliente.setNotas(ReglasCliente.notas(request.notas()));
        cliente.setActualizadoEn(Tiempo.ahora());
    }

    private List<ClienteDto> conEstadisticas(Long restauranteId, List<Cliente> lista) {
        Map<Long, EstadisticaClienteFila> porCliente = new HashMap<>();
        List<Long> grupo = sucursales.idsDelGrupo(restauranteId);
        for (EstadisticaClienteFila f : consultas.estadisticas(grupo, lista.stream().map(Cliente::getId).toList())) {
            porCliente.put(f.clienteId(), f);
        }
        return lista.stream().map(c -> dto(c, porCliente.get(c.getId()))).toList();
    }

    private static ClienteDto dto(Cliente c, EstadisticaClienteFila e) {
        long visitas = e == null || e.visitas() == null ? 0 : e.visitas();
        BigDecimal gastado = e == null || e.gastado() == null ? BigDecimal.ZERO : e.gastado();
        LocalDateTime ultima = e == null ? null : e.ultimaVisita();
        return new ClienteDto(c.getId(), c.getDni(), c.getNombre(), c.getCelular(), c.getCorreo(),
                c.getCumpleanos() == null ? null : c.getCumpleanos().toString(), c.getNotas(), c.getPuntos(), visitas,
                gastado.setScale(2, RoundingMode.HALF_UP), ultima == null ? null : Tiempo.iso(ultima));
    }

    private ClienteDetalleDto detalle(Cliente cliente) {
        Long restauranteId = cliente.getRestauranteId();
        List<Restaurante> grupo = sucursales.delGrupo(restauranteId);
        List<Long> ids = grupo.stream().map(Restaurante::getId).toList();
        // Con varias sucursales, cada visita y cada movimiento de puntos dice en cuál fue.
        Map<Long, String> nombres = new HashMap<>();
        if (grupo.size() > 1) {
            grupo.forEach(r -> nombres.put(r.getId(), r.getNombre()));
        }
        ClienteDto dto = conEstadisticas(restauranteId, List.of(cliente)).get(0);
        BigDecimal promedio = dto.visitas() == 0 ? BigDecimal.ZERO.setScale(2)
                : dto.gastado().divide(BigDecimal.valueOf(dto.visitas()), 2, RoundingMode.HALF_UP);

        List<ClienteDetalleDto.VisitaDto> visitas = consultas.visitas(ids, cliente.getId(), MAXIMO_VISITAS)
                .stream()
                .map(v -> new ClienteDetalleDto.VisitaDto(v.pedidoId(), v.ticket(), Tiempo.iso(v.fecha()),
                        ReglasEntrega.etiqueta(v.tipo(), v.numeroOrden(), v.mesa()), v.total(), v.puntosGanados(),
                        v.puntosCanjeados(), nombres.get(v.restauranteId())))
                .toList();
        List<ClienteDetalleDto.FavoritoDto> favoritos = consultas.favoritos(ids, cliente.getId(),
                        MAXIMO_FAVORITOS)
                .stream()
                .map(f -> new ClienteDetalleDto.FavoritoDto(f.nombre(), f.cantidad() == null ? 0 : f.cantidad()))
                .toList();
        List<ClienteDetalleDto.MovimientoPuntosDto> historial = movimientos
                .findByRestauranteIdAndClienteIdOrderByIdDesc(restauranteId, cliente.getId(),
                        PageRequest.of(0, MAXIMO_MOVIMIENTOS))
                .stream()
                .map(m -> new ClienteDetalleDto.MovimientoPuntosDto(m.getId(), m.getTipo(), m.getPuntos(), m.getSaldo(),
                        m.getNumeroTicket(), m.getMotivo(), m.getRegistradoPor(), Tiempo.iso(m.getCreadoEn()),
                        m.getSucursalId() == null ? null : nombres.get(m.getSucursalId())))
                .toList();
        return new ClienteDetalleDto(dto, promedio, visitas, favoritos, historial);
    }

    private String operador(Long restauranteId) {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> u.getNombre())
                .orElseGet(SesionActual::usuario);
    }
}
