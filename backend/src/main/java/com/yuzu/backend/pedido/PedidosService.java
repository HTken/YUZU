package com.yuzu.backend.pedido;

import com.yuzu.backend.catalogo.ReglasPrecio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.impresion.DocumentoImpresionDto;
import com.yuzu.backend.impresion.ImpresionesService;
import com.yuzu.backend.impresion.ReglasImpresion;
import com.yuzu.backend.catalogo.Categoria;
import com.yuzu.backend.cliente.ClienteEnCuentaDto;
import com.yuzu.backend.cliente.ClienteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.catalogo.CategoriaRepository;
import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.opciones.OpcionElegida;
import com.yuzu.backend.opciones.OpcionesService;
import com.yuzu.backend.opciones.ReglasOpciones;
import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.mesa.Salon;
import com.yuzu.backend.mesa.SalonRepository;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Pedidos de salón. El restaurante sale siempre del token (SesionActual) y todas las búsquedas lo
 * incluyen: lo que pertenece a otro restaurante responde "no encontrado".
 */
@Service
public class PedidosService {

    static final String ABIERTO = Pedido.ABIERTO;
    static final String ANULADO = Pedido.ANULADO;
    public static final String PENDIENTE = "PENDIENTE";
    static final String ENVIADO = PedidoItem.ENVIADO;
    static final String LISTO = PedidoItem.LISTO;
    static final String SERVIDO = PedidoItem.SERVIDO;

    private static final int MAX_POR_PRODUCTO = 99;

    private final PedidoRepository pedidos;
    private final PedidoItemRepository items;
    private final MesaRepository mesas;
    private final SalonRepository salones;
    private final ProductoRepository productos;
    private final CategoriaRepository categorias;
    private final UsuarioRepository usuarios;
    private final MesaUnidaRepository mesasUnidas;
    private final ClienteRepository clientes;
    private final Sucursales sucursales;
    private final ContadorOrdenes contador;
    private final ImpresionesService impresiones;
    private final OpcionesService opciones;

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    public PedidosService(PedidoRepository pedidos,
                          PedidoItemRepository items,
                          MesaRepository mesas,
                          SalonRepository salones,
                          ProductoRepository productos,
                          CategoriaRepository categorias,
                          UsuarioRepository usuarios,
                          MesaUnidaRepository mesasUnidas,
                          ClienteRepository clientes, Sucursales sucursales,
                          ContadorOrdenes contador, ImpresionesService impresiones, OpcionesService opciones) {
        this.pedidos = pedidos;
        this.items = items;
        this.mesas = mesas;
        this.salones = salones;
        this.productos = productos;
        this.categorias = categorias;
        this.usuarios = usuarios;
        this.mesasUnidas = mesasUnidas;
        this.clientes = clientes;
        this.sucursales = sucursales;
        this.contador = contador;
        this.impresiones = impresiones;
        this.opciones = opciones;
    }

    // ------------------------------------------------------------------ consultas

    /** Las cuentas abiertas del restaurante, para saber qué mesas están ocupadas. */
    @Transactional(readOnly = true)
    public List<PedidoResumenDto> abiertos() {
        Long restauranteId = SesionActual.restauranteId();

        // Solo las de mesa: los pedidos para llevar y delivery no ocupan mesas (tienen su propio tablero).
        List<Pedido> abiertos = pedidos.findByRestauranteIdAndEstado(restauranteId, ABIERTO).stream()
                .filter(p -> !p.esSinMesa())
                .toList();
        if (abiertos.isEmpty()) {
            return List.of();
        }

        List<Long> ids = abiertos.stream().map(Pedido::getId).toList();
        Map<Long, List<PedidoItem>> porPedido = items.findByRestauranteIdAndPedidoIdIn(restauranteId, ids).stream()
                .collect(Collectors.groupingBy(PedidoItem::getPedidoId));
        Map<Long, List<Long>> unidasPorPedido = mesasUnidas.findByRestauranteIdAndPedidoIdIn(restauranteId, ids).stream()
                .collect(Collectors.groupingBy(MesaUnida::getPedidoId,
                        Collectors.mapping(MesaUnida::getMesaId, Collectors.toList())));

        return abiertos.stream()
                .map(p -> {
                    List<PedidoItem> lista = porPedido.getOrDefault(p.getId(), List.of());
                    return new PedidoResumenDto(
                            p.getId(), p.getMesaId(), p.getMozo(), iso(p.getAbiertoEn()),
                            CalculosPedido.totales(p, lista).total(), unidades(lista), pendientes(lista),
                            cuantos(lista, ENVIADO), cuantos(lista, LISTO),
                            unidasPorPedido.getOrDefault(p.getId(), List.of()),
                            iso(p.getPrecuentaEn()),
                            lista.stream().anyMatch(i -> ENVIADO.equals(i.getEstado()) || LISTO.equals(i.getEstado())
                                    || SERVIDO.equals(i.getEstado())));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public PedidoDto obtener(Long id) {
        return armar(pedido(id, SesionActual.restauranteId()));
    }

    // ------------------------------------------------------------------ pedido

    /** Abre la cuenta de una mesa. Si ya había una abierta, devuelve esa misma. */
    @Transactional
    public PedidoDto abrir(Long mesaId) {
        Long restauranteId = SesionActual.restauranteId();

        // Si la mesa es de otro restaurante, se responde "no encontrada". Se bloquea la mesa para que nadie la junte
        // con otra cuenta mientras se abre la suya.
        Mesa mesa = mesas.bloquearPorId(mesaId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mesa no encontrada"));
        if (!mesa.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La mesa " + mesa.getNombre() + " está desactivada");
        }

        // Una mesa unida a otra cuenta ya está ocupada por esa cuenta: se trabaja sobre ella.
        MesaUnida unida = mesasUnidas.findByRestauranteIdAndMesaId(restauranteId, mesaId).orElse(null);
        if (unida != null) {
            return armar(pedidos.findByIdAndRestauranteId(unida.getPedidoId(), restauranteId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado")));
        }

        Pedido existente = pedidos.findByRestauranteIdAndMesaIdAndEstado(restauranteId, mesaId, ABIERTO).orElse(null);
        if (existente != null) {
            return armar(existente);
        }

        Pedido pedido = new Pedido();
        pedido.setRestauranteId(restauranteId);
        pedido.setMesaId(mesaId);
        pedido.setMozo(nombreDeQuienAtiende(restauranteId));
        pedido.setMozoId(SesionActual.usuarioId());
        pedido.setAbiertoEn(ahora());
        return armar(pedidos.save(pedido));
    }

    /** Anula toda la cuenta y libera la mesa. Solo el administrador (ver SecurityConfig). */
    @Transactional
    public PedidoDto anular(Long id) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(id);
        LocalDateTime ahora = ahora();

        pedido.setEstado(ANULADO);
        pedido.setCerradoEn(ahora);
        pedido.setAnuladoPor(nombreDeQuienAtiende(restauranteId));
        mesasUnidas.liberarDeLaCuenta(restauranteId, pedido.getId());

        // Lo que ya estaba en cocina se anula también, y cocina recibe el aviso para no prepararlo.
        List<PedidoItem> avisar = new ArrayList<>();
        for (PedidoItem item : items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId())) {
            if (ENVIADO.equals(item.getEstado()) || LISTO.equals(item.getEstado())) {
                anularPlato(item, ahora);
                items.save(item);
                if (item.isAvisoCocina()) {
                    avisar.add(item);
                }
            }
        }
        impresiones.anulaciones(pedido, avisar, ahora);
        return armar(pedidos.save(pedido));
    }

    // ------------------------------------------------------------------ productos del pedido

    @Transactional
    public PedidoDto agregarItem(Long pedidoId, ItemPedidoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);

        Producto producto = productos.findByIdAndRestauranteId(request.productoId(), restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado"));
        if (!producto.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El producto \"" + producto.getNombre() + "\" no está disponible");
        }

        String nota = limpiar(request.nota());
        List<OpcionElegida> elegidas = opciones.elegir(restauranteId, producto.getId(), request.opciones());
        BigDecimal precio = ReglasOpciones.precioCon(ReglasPrecio.hoy(producto), elegidas);

        // Si ya hay el mismo producto sin enviar, con la misma nota y las mismas opciones, se suma a esa línea.
        PedidoItem igual = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId()).stream()
                .filter(i -> PENDIENTE.equals(i.getEstado()))
                .filter(i -> i.getProductoId().equals(producto.getId()))
                .filter(i -> Objects.equals(i.getNota(), nota))
                .filter(i -> i.getOpciones().equals(elegidas) && i.getPrecioUnitario().compareTo(precio) == 0)
                // A una línea con descuento no se le suman unidades: el descuento se dio para esa cantidad.
                .filter(i -> i.getDescuentoTipo() == null)
                .findFirst()
                .orElse(null);

        if (igual != null) {
            int nueva = igual.getCantidad() + request.cantidad();
            if (nueva > MAX_POR_PRODUCTO) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No puedes pedir más de " + MAX_POR_PRODUCTO + " unidades del mismo producto en una línea");
            }
            igual.setCantidad(nueva);
            items.save(igual);
        } else {
            PedidoItem item = new PedidoItem();
            item.setRestauranteId(restauranteId);
            item.setPedidoId(pedido.getId());
            item.setProductoId(producto.getId());
            item.setNombre(producto.getNombre());
            item.setPrecioUnitario(precio);
            item.setOpciones(new ArrayList<>(elegidas));
            item.setCantidad(request.cantidad());
            item.setNota(nota);
            items.save(item);
        }
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    @Transactional
    public PedidoDto actualizarItem(Long pedidoId, Long itemId, ActualizarItemRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        PedidoItem item = item(itemId, pedido.getId(), restauranteId);
        exigirPendiente(item);

        item.setCantidad(request.cantidad());
        item.setNota(limpiar(request.nota()));
        if (request.opciones() != null) {
            // Se cambiaron los toppings de algo que aún no se envió: el precio se arma de nuevo con la carta de ahora.
            Producto producto = productos.findByIdAndRestauranteId(item.getProductoId(), restauranteId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado"));
            List<OpcionElegida> elegidas = opciones.elegir(restauranteId, producto.getId(), request.opciones());
            item.setOpciones(new ArrayList<>(elegidas));
            item.setPrecioUnitario(ReglasOpciones.precioCon(ReglasPrecio.hoy(producto), elegidas));
        }
        items.save(item);
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    @Transactional
    public PedidoDto quitarItem(Long pedidoId, Long itemId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        PedidoItem item = item(itemId, pedido.getId(), restauranteId);
        exigirPendiente(item);

        items.delete(item);
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    /**
     * Manda a cocina todo lo que está pendiente. Lo enviado ya no se puede cambiar.
     * Los productos de categorías que no pasan por cocina (por ejemplo, las bebidas) quedan listos para servir
     * de inmediato y no aparecen en la pantalla de cocina.
     */
    @Transactional
    public PedidoDto enviar(Long pedidoId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);

        List<PedidoItem> pendientes = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId())
                .stream()
                .filter(i -> PENDIENTE.equals(i.getEstado()))
                .toList();
        if (pendientes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No hay productos nuevos para enviar a cocina");
        }

        Map<Long, Preparacion> preparacion = preparacionPorProducto(restauranteId);

        LocalDateTime ahora = ahora();
        for (PedidoItem item : pendientes) {
            Preparacion donde = preparacion.getOrDefault(item.getProductoId(), new Preparacion(true, null));
            boolean cocina = donde.pasa();
            item.setEnviadoEn(ahora);
            item.setPasaPorCocina(cocina);
            item.setAreaId(cocina ? donde.areaId() : null);
            if (cocina) {
                item.setEstado(ENVIADO);
            } else {
                item.setEstado(LISTO);
                item.setListoEn(ahora);
            }
        }
        items.saveAll(pendientes);
        // Una comanda por área con lo que se prepara (las bebidas que se sirven directo no van).
        impresiones.comandas(pedido, pendientes.stream().filter(PedidoItem::isPasaPorCocina).toList(), ahora);
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    /**
     * Saca la precuenta: la mesa queda "Por cobrar" y el documento entra a la cola de la impresora de caja. Solo
     * después de enviar la comanda y sin nada pendiente.
     */
    @Transactional
    public PrecuentaDto precuenta(Long pedidoId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        List<PedidoItem> lista = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId());
        ReglasImpresion.exigirPrecuenta(
                lista.stream().anyMatch(i -> ENVIADO.equals(i.getEstado()) || LISTO.equals(i.getEstado())
                        || SERVIDO.equals(i.getEstado())),
                lista.stream().anyMatch(i -> PENDIENTE.equals(i.getEstado())));

        LocalDateTime ahora = ahora();
        pedido.setPrecuentaEn(ahora);
        pedido.setPrecuentaPor(nombreDeQuienAtiende(restauranteId));
        pedido.setPrecuentaVeces(pedido.getPrecuentaVeces() + 1);
        pedidos.save(pedido);
        DocumentoImpresionDto documento = impresiones.precuenta(pedido, lista, pedido.getPrecuentaVeces(), ahora);
        return new PrecuentaDto(armar(pedido), documento);
    }

    /** Anula un producto que ya estaba en cocina. Solo el administrador (ver SecurityConfig). */
    @Transactional
    public PedidoDto anularItem(Long pedidoId, Long itemId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        PedidoItem item = item(itemId, pedido.getId(), restauranteId);

        if (!ENVIADO.equals(item.getEstado()) && !LISTO.equals(item.getEstado()) && !SERVIDO.equals(item.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Solo se anulan los productos que ya se enviaron a cocina. Los demás se pueden quitar directamente.");
        }
        LocalDateTime ahora = ahora();
        anularPlato(item, ahora);
        items.save(item);
        if (item.isAvisoCocina()) {
            impresiones.anulaciones(pedido, List.of(item), ahora);
        }
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    // ------------------------------------------------- para llevar y delivery
    // Mozo, cajero y administrador (ver SecurityConfig). Son cuentas sin mesa, con un número de orden del día y una
    // etapa (en preparación, listo, en camino, entregado) aparte de su estado de cobro.

    /** Crea un pedido para llevar o delivery, vacío, con sus datos de entrega y su número de orden del día. */
    @Transactional
    public PedidoDto crearSinMesa(EntregaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        String tipo = ReglasEntrega.tipo(request.tipo());
        ReglasEntrega.Datos datos = ReglasEntrega.datos(tipo, request.contactoNombre(), request.contactoTelefono(),
                request.direccion(), request.referencia(), request.costoEnvio(), request.pagaCon(), request.nota());
        String ubicacion = ReglasEntrega.ubicacion(tipo, request.ubicacion());

        Pedido pedido = new Pedido();
        pedido.setRestauranteId(restauranteId);
        pedido.setTipo(tipo);
        pedido.setMozo(nombreDeQuienAtiende(restauranteId));
        pedido.setMozoId(SesionActual.usuarioId());
        pedido.setAbiertoEn(ahora());
        pedido.setEtapa(Pedido.EN_PREPARACION);
        pedido.setNumeroOrden(contador.siguiente(restauranteId, LocalDate.now(LIMA)));
        aplicarEntrega(pedido, datos);
        pedido.setUbicacion(ubicacion);
        if (request.clienteId() != null) {
            clientes.findByIdAndRestauranteId(request.clienteId(), sucursales.cuentaClientes(restauranteId))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado"));
            pedido.setClienteId(request.clienteId());
        }
        return armar(pedidos.save(pedido));
    }

    /**
     * Cambia los datos de entrega (nombre, teléfono, dirección, envío, "paga con", nota) mientras no se haya
     * entregado. El costo de envío solo se puede cambiar mientras no se haya cobrado.
     */
    @Transactional
    public PedidoDto editarEntrega(Long pedidoId, EntregaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = sinMesaBloqueado(pedidoId, restauranteId);
        if (Pedido.ENTREGADO.equals(pedido.getEtapa())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este pedido ya se entregó");
        }
        ReglasEntrega.Datos datos = ReglasEntrega.datos(pedido.getTipo(), request.contactoNombre(),
                request.contactoTelefono(), request.direccion(), request.referencia(), request.costoEnvio(),
                request.pagaCon(), request.nota());
        if (!ABIERTO.equals(pedido.getEstado()) && datos.costoEnvio().compareTo(pedido.getCostoEnvio()) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El pedido ya se cobró: el costo de envío ya no se puede cambiar");
        }
        aplicarEntrega(pedido, datos);
        pedido.setUbicacion(ReglasEntrega.ubicacion(pedido.getTipo(), request.ubicacion()));
        if (ABIERTO.equals(pedido.getEstado())) {
            pedido.quitarPrecuenta();
        }
        pedidos.save(pedido);
        return armar(pedido);
    }

    /** Pasa el pedido a otra etapa (ver ReglasEntrega.etapa). */
    @Transactional
    public PedidoLlevarDto cambiarEtapa(Long pedidoId, EtapaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = sinMesaBloqueado(pedidoId, restauranteId);
        String nueva = ReglasEntrega.etapa(pedido.getTipo(), pedido.getEstado(), pedido.getEtapa(), request.etapa(),
                request.repartidor());
        LocalDateTime ahora = ahora();
        switch (nueva) {
            case Pedido.EN_PREPARACION -> pedido.setListoEn(null);
            case Pedido.LISTO -> {
                if (Pedido.EN_CAMINO.equals(pedido.getEtapa())) {
                    // Vuelve del "en camino": todavía no salió.
                    pedido.setEnCaminoEn(null);
                    pedido.setRepartidor(null);
                } else {
                    pedido.setListoEn(ahora);
                }
            }
            case Pedido.EN_CAMINO -> {
                pedido.setEnCaminoEn(ahora);
                pedido.setRepartidor(ReglasEntrega.limpiar(request.repartidor()));
            }
            case Pedido.ENTREGADO -> pedido.setEntregadoEn(ahora);
            default -> {
            }
        }
        pedido.setEtapa(nueva);
        pedidos.save(pedido);
        return llevarDto(pedido, items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId()));
    }

    /**
     * El tablero: los pedidos para llevar y delivery que faltan entregar (cobrados o no, de cualquier día) y los
     * entregados hoy (hora de Lima). Los anulados no salen.
     */
    @Transactional(readOnly = true)
    public List<PedidoLlevarDto> sinMesa() {
        Long restauranteId = SesionActual.restauranteId();
        LocalDateTime inicioDelDia = LocalDate.now(LIMA).atStartOfDay(LIMA).withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
        List<Pedido> lista = pedidos.sinMesaDelTablero(restauranteId, inicioDelDia);
        if (lista.isEmpty()) {
            return List.of();
        }
        Map<Long, List<PedidoItem>> porPedido = items.findByRestauranteIdAndPedidoIdIn(restauranteId,
                        lista.stream().map(Pedido::getId).toList()).stream()
                .collect(Collectors.groupingBy(PedidoItem::getPedidoId));
        return lista.stream().map(p -> llevarDto(p, porPedido.getOrDefault(p.getId(), List.of()))).toList();
    }

    private Pedido sinMesaBloqueado(Long pedidoId, Long restauranteId) {
        Pedido pedido = pedidos.bloquearPorId(pedidoId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
        if (!pedido.esSinMesa()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este pedido es de una mesa");
        }
        if (ANULADO.equals(pedido.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este pedido está anulado");
        }
        return pedido;
    }

    private static void aplicarEntrega(Pedido pedido, ReglasEntrega.Datos datos) {
        pedido.setContactoNombre(datos.nombre());
        pedido.setContactoTelefono(datos.telefono());
        pedido.setDireccion(datos.direccion());
        pedido.setReferencia(datos.referencia());
        pedido.setCostoEnvio(datos.costoEnvio());
        pedido.setPagaCon(datos.pagaCon());
        pedido.setNotaEntrega(datos.nota());
    }

    private PedidoLlevarDto llevarDto(Pedido p, List<PedidoItem> lista) {
        BigDecimal total = Pedido.PAGADO.equals(p.getEstado()) && p.getTotalCobrado() != null ? p.getTotalCobrado()
                : CalculosPedido.totales(p, lista).total();
        String cliente = p.getClienteId() == null ? null
                : clientes.findByIdAndRestauranteId(p.getClienteId(), sucursales.cuentaClientes(p.getRestauranteId()))
                        .map(c -> c.getNombre())
                        .orElse(null);
        return new PedidoLlevarDto(p.getId(), p.getTipo(), ReglasEntrega.etiqueta(p, null), p.getEstado(), p.getMozo(),
                iso(p.getAbiertoEn()), entrega(p), cliente, total, unidades(lista), pendientes(lista),
                cuantos(lista, ENVIADO), cuantos(lista, LISTO));
    }

    /** Los datos de entrega, o null si es una cuenta de mesa. */
    private static EntregaDto entrega(Pedido p) {
        if (!p.esSinMesa()) {
            return null;
        }
        return new EntregaDto(p.getNumeroOrden(), p.getEtapa(), p.getContactoNombre(), p.getContactoTelefono(),
                p.getDireccion(), p.getReferencia(), p.getCostoEnvio(), p.getPagaCon(), p.getRepartidor(),
                p.getNotaEntrega(), iso(p.getListoEn()), iso(p.getEnCaminoEn()), iso(p.getEntregadoEn()),
                p.getUbicacion());
    }

    // ------------------------------------------------------- mover y juntar mesas
    // Mozo, cajero y administrador (ver SecurityConfig). Primero se bloquea la cuenta y luego la mesa de destino, para
    // que nadie abra una cuenta en esa mesa (ni la junte con otra) mientras tanto.

    /** Pasa la cuenta a otra mesa libre. Las mesas que tenía unidas siguen unidas. */
    @Transactional
    public PedidoDto mover(Long pedidoId, Long mesaId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        exigirDeMesa(pedido);
        Mesa destino = mesaBloqueada(mesaId, restauranteId);

        ReglasMesas.exigirMover(pedido.getId(), pedido.getMesaId(), destinoDe(destino, restauranteId));
        pedido.setMesaId(destino.getId());
        pedidos.save(pedido);
        return armar(pedido);
    }

    /**
     * Une otra mesa a la cuenta. Si esa mesa tenía su propia cuenta abierta, sus platos (y sus mesas unidas) pasan a
     * esta cuenta, y la otra queda cerrada como "UNIDA" (no es venta ni anulación).
     */
    @Transactional
    public PedidoDto juntar(Long pedidoId, Long mesaId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        exigirDeMesa(pedido);
        Mesa destino = mesaBloqueada(mesaId, restauranteId);
        ReglasMesas.Destino estado = destinoDe(destino, restauranteId);

        ReglasMesas.Juntar accion = ReglasMesas.exigirJuntar(pedido.getId(), pedido.getMesaId(), estado,
                mesasUnidas.countByRestauranteIdAndPedidoId(restauranteId, pedido.getId()));

        if (accion == ReglasMesas.Juntar.JUNTAR_CUENTAS) {
            Pedido otra = pedidos.bloquearPorId(estado.cuentaPropia(), restauranteId)
                    .filter(p -> ABIERTO.equals(p.getEstado()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                            "La cuenta de la " + destino.getNombre() + " cambió. Actualiza e inténtalo de nuevo."));
            List<PedidoItem> platosDeLaOtra = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, otra.getId());
            boolean otraTienePlatos = platosDeLaOtra.stream().anyMatch(i -> !ANULADO.equals(i.getEstado()));
            ReglasMesas.exigirSinDescuentoDeCuenta(pedido.getDescuentoTipo() != null, otra.getDescuentoTipo() != null,
                    otraTienePlatos, destino.getNombre());

            // Los platos (con su estado de cocina y sus descuentos) pasan a esta cuenta.
            for (PedidoItem plato : platosDeLaOtra) {
                plato.setPedidoId(pedido.getId());
            }
            items.saveAll(platosDeLaOtra);
            impresiones.moverDeCuenta(restauranteId, otra.getId(), pedido.getId());

            // Las mesas que la otra cuenta tenía unidas también pasan a esta.
            List<MesaUnida> unidasDeLaOtra = mesasUnidas.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId,
                    otra.getId());
            for (MesaUnida u : unidasDeLaOtra) {
                u.setPedidoId(pedido.getId());
            }
            mesasUnidas.saveAll(unidasDeLaOtra);

            // Si esta cuenta no tenía cliente, se queda con el de la otra.
            if (pedido.getClienteId() == null) {
                pedido.setClienteId(otra.getClienteId());
                pedidos.save(pedido);
            }

            otra.setEstado(Pedido.UNIDA);
            otra.setCerradoEn(ahora());
            otra.quitarPrecuenta();
            pedidos.saveAndFlush(otra);
            pedido.quitarPrecuenta();
        }

        MesaUnida unida = new MesaUnida();
        unida.setRestauranteId(restauranteId);
        unida.setPedidoId(pedido.getId());
        unida.setMesaId(destino.getId());
        unida.setUnidaEn(ahora());
        mesasUnidas.save(unida);
        return armar(pedido);
    }

    /** Separa una mesa unida: vuelve a quedar libre. Los platos se quedan en la cuenta. */
    @Transactional
    public PedidoDto separarMesa(Long pedidoId, Long mesaId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        MesaUnida unida = mesasUnidas.findByRestauranteIdAndMesaId(restauranteId, mesaId)
                .filter(u -> u.getPedidoId().equals(pedido.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Esa mesa no está unida a esta cuenta"));
        mesasUnidas.delete(unida);
        return armar(pedido);
    }

    private static void exigirDeMesa(Pedido pedido) {
        if (pedido.esSinMesa()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Los pedidos para llevar y delivery no usan mesa");
        }
    }

    private Mesa mesaBloqueada(Long mesaId, Long restauranteId) {
        return mesas.bloquearPorId(mesaId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Mesa no encontrada"));
    }

    /** Cómo está la mesa: si tiene su propia cuenta abierta o si está unida a una. */
    private ReglasMesas.Destino destinoDe(Mesa mesa, Long restauranteId) {
        Long cuentaPropia = pedidos.findByRestauranteIdAndMesaIdAndEstado(restauranteId, mesa.getId(), ABIERTO)
                .map(Pedido::getId)
                .orElse(null);
        Long unidaACuenta = mesasUnidas.findByRestauranteIdAndMesaId(restauranteId, mesa.getId())
                .map(MesaUnida::getPedidoId)
                .orElse(null);
        return new ReglasMesas.Destino(mesa.getId(), mesa.getNombre(), mesa.isActivo(), cuentaPropia, unidaACuenta);
    }

    private String nombreDeMesa(Long mesaId, Long restauranteId) {
        return mesas.findByIdAndRestauranteId(mesaId, restauranteId).map(Mesa::getNombre).orElse("—");
    }

    // ---------------------------------------------------------------- cliente
    // Mozo, cajero y administrador ponen o quitan el cliente frecuente de la cuenta (ver SecurityConfig).

    @Transactional
    public PedidoDto asignarCliente(Long pedidoId, Long clienteId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        clientes.findByIdAndRestauranteId(clienteId, sucursales.cuentaClientes(restauranteId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado"));
        pedido.setClienteId(clienteId);
        pedidos.save(pedido);
        return armar(pedido);
    }

    @Transactional
    public PedidoDto quitarCliente(Long pedidoId) {
        Pedido pedido = abierto(pedidoId);
        pedido.setClienteId(null);
        pedidos.save(pedido);
        return armar(pedido);
    }

    // ---------------------------------------------------------------- descuentos
    // Solo el administrador (ver SecurityConfig). Se guarda la regla (porcentaje o monto), no el monto: el monto se
    // calcula siempre con lo que hay en la cuenta (CalculosPedido). Solo en cuentas abiertas.

    /** Descuento a toda la cuenta, sobre lo que queda después de los descuentos de cada plato. Reemplaza al anterior. */
    @Transactional
    public PedidoDto descuentoCuenta(Long pedidoId, DescuentoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        List<PedidoItem> lista = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId());

        ReglasDescuento.Descuento d = ReglasDescuento.validar(request.tipo(), request.valor(), request.motivo(),
                CalculosPedido.baseCuenta(lista));
        pedido.setDescuentoTipo(d.tipo());
        pedido.setDescuentoValor(d.valor());
        pedido.setDescuentoMotivo(d.motivo());
        pedido.setDescuentoPor(nombreDeQuienAtiende(restauranteId));
        pedido.quitarPrecuenta();
        pedidos.save(pedido);
        return armar(pedido);
    }

    @Transactional
    public PedidoDto quitarDescuentoCuenta(Long pedidoId) {
        Pedido pedido = abierto(pedidoId);
        pedido.setDescuentoTipo(null);
        pedido.setDescuentoValor(null);
        pedido.setDescuentoMotivo(null);
        pedido.setDescuentoPor(null);
        pedido.quitarPrecuenta();
        pedidos.save(pedido);
        return armar(pedido);
    }

    /** Descuento a un plato, sobre su precio por cantidad. Reemplaza al anterior. */
    @Transactional
    public PedidoDto descuentoItem(Long pedidoId, Long itemId, DescuentoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        PedidoItem item = item(itemId, pedido.getId(), restauranteId);
        if (ANULADO.equals(item.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este producto está anulado: no se cobra");
        }

        ReglasDescuento.Descuento d = ReglasDescuento.validar(request.tipo(), request.valor(), request.motivo(),
                CalculosPedido.importe(item));
        item.setDescuentoTipo(d.tipo());
        item.setDescuentoValor(d.valor());
        item.setDescuentoMotivo(d.motivo());
        item.setDescuentoPor(nombreDeQuienAtiende(restauranteId));
        items.save(item);
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    @Transactional
    public PedidoDto quitarDescuentoItem(Long pedidoId, Long itemId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = abierto(pedidoId);
        PedidoItem item = item(itemId, pedido.getId(), restauranteId);
        item.setDescuentoTipo(null);
        item.setDescuentoValor(null);
        item.setDescuentoMotivo(null);
        item.setDescuentoPor(null);
        items.save(item);
        pedido.quitarPrecuenta();
        return armar(pedido);
    }

    /**
     * Anula un plato. Si cocina todavía lo tenía en pantalla (en preparación o ya listo, pero sin servir),
     * queda marcado para avisarle.
     */
    private void anularPlato(PedidoItem item, LocalDateTime ahora) {
        boolean cocinaDebeSaberlo = item.isPasaPorCocina()
                && (ENVIADO.equals(item.getEstado()) || LISTO.equals(item.getEstado()));
        item.setEstado(ANULADO);
        item.setAnuladoEn(ahora);
        item.setAvisoCocina(cocinaDebeSaberlo);
    }

    /** El mozo marca un plato como servido en la mesa. */
    @Transactional
    public PedidoDto servir(Long pedidoId, Long itemId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = pedidoParaServir(pedidoId, restauranteId);
        PedidoItem item = item(itemId, pedido.getId(), restauranteId);

        if (SERVIDO.equals(item.getEstado())) {
            return armar(pedido);
        }
        if (!ENVIADO.equals(item.getEstado()) && !LISTO.equals(item.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este producto no se puede marcar como servido");
        }
        marcarServido(item, ahora());
        return armar(pedido);
    }

    /** El mozo se lleva todo lo que está listo y lo marca como servido de una vez. */
    @Transactional
    public PedidoDto servirListos(Long pedidoId) {
        Long restauranteId = SesionActual.restauranteId();
        Pedido pedido = pedidoParaServir(pedidoId, restauranteId);

        LocalDateTime ahora = ahora();
        for (PedidoItem item : items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId())) {
            if (LISTO.equals(item.getEstado())) {
                marcarServido(item, ahora);
            }
        }
        return armar(pedido);
    }

    // ------------------------------------------------------------------ ayudas

    private Pedido pedido(Long id, Long restauranteId) {
        return pedidos.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
    }

    /**
     * El pedido, pero solo si todavía se puede modificar. Queda bloqueado hasta que termine la operación:
     * así no se le puede agregar un producto a una cuenta que en ese mismo instante se está cobrando.
     */
    private Pedido abierto(Long id) {
        Pedido pedido = pedidos.bloquearPorId(id, SesionActual.restauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
        if (Pedido.UNIDA.equals(pedido.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Esta cuenta se juntó con la de otra mesa. Vuelve al mapa de mesas y ábrela de nuevo.");
        }
        if (!ABIERTO.equals(pedido.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este pedido ya está cerrado");
        }
        return pedido;
    }

    /** La cuenta bloqueada para servir. Se puede servir aunque ya esté cobrada, pero no si está anulada. */
    private Pedido pedidoParaServir(Long pedidoId, Long restauranteId) {
        Pedido pedido = pedidos.bloquearPorId(pedidoId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
        if (ANULADO.equals(pedido.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este pedido está anulado");
        }
        return pedido;
    }

    private void marcarServido(PedidoItem item, LocalDateTime ahora) {
        item.setEstado(SERVIDO);
        item.setServidoEn(ahora);
        items.save(item);
    }

    /** Si un producto se prepara y en qué área (null = Cocina). */
    private record Preparacion(boolean pasa, Long areaId) {
    }

    /** Para cada producto de la carta, dónde se prepara según su categoría. */
    private Map<Long, Preparacion> preparacionPorProducto(Long restauranteId) {
        Map<Long, Preparacion> porCategoria = new HashMap<>();
        for (Categoria c : categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(restauranteId)) {
            porCategoria.put(c.getId(), new Preparacion(c.isPasaPorCocina(), c.getAreaId()));
        }
        Map<Long, Preparacion> porProducto = new HashMap<>();
        for (Producto p : productos.findByRestauranteIdOrderByNombreAsc(restauranteId)) {
            porProducto.put(p.getId(), porCategoria.getOrDefault(p.getCategoriaId(), new Preparacion(true, null)));
        }
        return porProducto;
    }

    private PedidoItem item(Long itemId, Long pedidoId, Long restauranteId) {
        return items.findByIdAndPedidoIdAndRestauranteId(itemId, pedidoId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto del pedido no encontrado"));
    }

    private void exigirPendiente(PedidoItem item) {
        if (!PENDIENTE.equals(item.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este producto ya se envió a cocina y no se puede cambiar");
        }
    }

    private String nombreDeQuienAtiende(Long restauranteId) {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> u.getNombre())
                .orElseGet(SesionActual::usuario);
    }

    private PedidoDto armar(Pedido pedido) {
        Long restauranteId = pedido.getRestauranteId();

        Mesa mesa = pedido.getMesaId() == null ? null
                : mesas.findByIdAndRestauranteId(pedido.getMesaId(), restauranteId).orElse(null);
        Salon salon = mesa == null ? null
                : salones.findByIdAndRestauranteId(mesa.getSalonId(), restauranteId).orElse(null);

        List<PedidoItem> lista = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId());
        CalculosPedido.Totales totales = CalculosPedido.totales(pedido, lista);

        List<MesaUnidaDto> unidas = new ArrayList<>();
        for (MesaUnida u : mesasUnidas.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId())) {
            unidas.add(new MesaUnidaDto(u.getMesaId(), nombreDeMesa(u.getMesaId(), restauranteId)));
        }

        return new PedidoDto(
                pedido.getId(),
                pedido.getMesaId(),
                mesa == null ? "" : mesa.getNombre(),
                salon == null ? "" : salon.getNombre(),
                pedido.getEstado(),
                pedido.getMozo(),
                iso(pedido.getAbiertoEn()),
                pedido.getTipo(),
                ReglasEntrega.etiqueta(pedido, mesa == null ? null : mesa.getNombre()),
                entrega(pedido),
                unidas,
                pedido.getClienteId() == null ? null
                        : clientes.findByIdAndRestauranteId(pedido.getClienteId(), sucursales.cuentaClientes(restauranteId))
                                .map(ClienteEnCuentaDto::desde)
                                .orElse(null),
                lista.stream().map(ItemDto::desde).toList(),
                totales.subtotal(),
                totales.descuentoItems(),
                totales.descuentoCuenta(),
                pedido.getDescuentoTipo(),
                pedido.getDescuentoValor(),
                pedido.getDescuentoMotivo(),
                pedido.getDescuentoPor(),
                totales.total(),
                pendientes(lista),
                pedido.getPrecuentaEn() == null ? null
                        : new PrecuentaEstadoDto(iso(pedido.getPrecuentaEn()), pedido.getPrecuentaPor()));
    }

    private static int unidades(List<PedidoItem> lista) {
        return lista.stream().filter(i -> !ANULADO.equals(i.getEstado())).mapToInt(PedidoItem::getCantidad).sum();
    }

    private static int cuantos(List<PedidoItem> lista, String estado) {
        return (int) lista.stream().filter(i -> estado.equals(i.getEstado())).count();
    }

    private static int pendientes(List<PedidoItem> lista) {
        return (int) lista.stream().filter(i -> PENDIENTE.equals(i.getEstado())).count();
    }

    /** En microsegundos, como los guarda MySQL: así la hora de un envío es igual en sus platos y en su comanda. */
    private static LocalDateTime ahora() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static String iso(LocalDateTime fecha) {
        return fecha == null ? null : fecha.toInstant(ZoneOffset.UTC).toString();
    }

    private static String limpiar(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        return texto.trim();
    }
}
