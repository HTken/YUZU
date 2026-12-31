package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.Categoria;
import com.yuzu.backend.catalogo.CategoriaRepository;
import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.cliente.Cliente;
import com.yuzu.backend.cliente.ClienteRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.mesa.Salon;
import com.yuzu.backend.mesa.SalonRepository;
import com.yuzu.backend.negocio.NegocioService;
import com.yuzu.backend.pedido.CalculosPedido;
import com.yuzu.backend.pedido.Pedido;
import com.yuzu.backend.pedido.PedidoItem;
import com.yuzu.backend.pedido.ReglasEntrega;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * La cola de lo que hay que imprimir. Al enviar una comanda (o anular un plato, o sacar una precuenta) se guarda aquí;
 * el equipo que tenga la impresora la toma y la saca. Desde la cuenta o desde Cocina se puede reimprimir.
 */
@Service
public class ImpresionesService {

    /** Lo que nadie sacó en este tiempo ya no sale solo (se puede reimprimir a mano). */
    private static final Duration VIGENCIA = Duration.ofHours(3);

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final ImpresionRepository impresiones;
    private final ContadorComandas contador;
    private final AreaPreparacionRepository areas;
    private final FormatosService formatos;
    private final NegocioService negocio;
    private final MesaRepository mesas;
    private final SalonRepository salones;
    private final ClienteRepository clientes;
    private final Sucursales sucursales;
    private final UsuarioRepository usuarios;
    private final ProductoRepository productos;
    private final CategoriaRepository categorias;
    private final ObjectMapper json;

    public ImpresionesService(ImpresionRepository impresiones, ContadorComandas contador,
                              AreaPreparacionRepository areas, FormatosService formatos, NegocioService negocio,
                              MesaRepository mesas, SalonRepository salones, ClienteRepository clientes,
                              Sucursales sucursales, UsuarioRepository usuarios, ProductoRepository productos,
                              CategoriaRepository categorias, ObjectMapper json) {
        this.impresiones = impresiones;
        this.contador = contador;
        this.areas = areas;
        this.formatos = formatos;
        this.negocio = negocio;
        this.mesas = mesas;
        this.salones = salones;
        this.clientes = clientes;
        this.sucursales = sucursales;
        this.usuarios = usuarios;
        this.productos = productos;
        this.categorias = categorias;
        this.json = json;
    }

    // ------------------------------------------------------- lo que crea la toma de pedidos

    /** Una comanda por cada área, con los platos que se acaban de enviar y que se preparan en alguna. */
    @Transactional
    public void comandas(Pedido pedido, List<PedidoItem> enviados, LocalDateTime ahora) {
        boolean automatica = imprimeSola(pedido.getRestauranteId());
        porArea(enviados).forEach((areaId, platos) -> {
            int numero = contador.siguiente(pedido.getRestauranteId(), hoy(ahora));
            guardar(pedido, ReglasImpresion.COMANDA, areaId, numero, ahora, contenido(pedido, areaId, numero, platos, ahora),
                    ahora, automatica);
        });
    }

    /** El papel que avisa que no preparen un plato ya enviado. */
    @Transactional
    public void anulaciones(Pedido pedido, List<PedidoItem> anulados, LocalDateTime ahora) {
        boolean automatica = imprimeSola(pedido.getRestauranteId());
        porArea(anulados).forEach((areaId, platos) -> guardar(pedido, ReglasImpresion.ANULACION, areaId, null, null,
                contenido(pedido, areaId, null, platos, ahora), ahora, automatica));
    }

    /** La precuenta de la cuenta como está ahora. vez = cuántas se han sacado desde que la cuenta no cambia. */
    @Transactional
    public DocumentoImpresionDto precuenta(Pedido pedido, List<PedidoItem> lista, int vez, LocalDateTime ahora) {
        Long restauranteId = pedido.getRestauranteId();
        CalculosPedido.Totales totales = CalculosPedido.totales(pedido, lista);
        List<LineaPrecuenta> lineas = lista.stream()
                .filter(i -> !PedidoItem.ANULADO.equals(i.getEstado()))
                .map(i -> new LineaPrecuenta(i.getCantidad(), i.getNombre(), i.getNota(), i.getPrecioUnitario(),
                        CalculosPedido.importe(i), CalculosPedido.descuentoItem(i), i.getOpciones()))
                .toList();
        Cliente cliente = pedido.getClienteId() == null ? null
                : clientes.findByIdAndRestauranteId(pedido.getClienteId(), sucursales.cuentaClientes(restauranteId))
                        .orElse(null);
        boolean sinMesa = pedido.esSinMesa();
        Lugar lugar = lugar(pedido);
        BigDecimal descuentos = totales.descuentoItems().add(totales.descuentoCuenta());
        PrecuentaContenido contenido = new PrecuentaContenido(lugar.etiqueta(), lugar.salon(), pedido.getMozo(),
                cliente == null ? null : cliente.getNombre(), Tiempo.iso(ahora), vez, lineas, totales.subtotal(),
                descuentos, pedido.getCostoEnvio(), totales.total(), pedido.getTipo(),
                cliente == null ? null : cliente.getDni(), sinMesa ? pedido.getContactoNombre() : null,
                sinMesa ? pedido.getContactoTelefono() : null, sinMesa ? pedido.getDireccion() : null,
                sinMesa ? pedido.getReferencia() : null);

        Impresion fila = nueva(pedido, ReglasImpresion.PRECUENTA, null, null, null, json.writeValueAsString(contenido),
                ahora);
        fila.setCopia(vez > 1);
        return documento(impresiones.save(fila));
    }

    /** Al juntar dos cuentas, las comandas de la otra pasan a esta. */
    @Transactional
    public void moverDeCuenta(Long restauranteId, Long desde, Long hacia) {
        impresiones.moverDeCuenta(restauranteId, desde, hacia);
    }

    /** El id de la comanda de cada envío, para reimprimir desde Cocina. La clave es la de {@link #claveDeEnvio}. */
    @Transactional(readOnly = true)
    public Map<String, Long> comandasPorEnvio(Long restauranteId, List<Long> pedidoIds) {
        if (pedidoIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Long> porClave = new HashMap<>();
        for (Impresion i : impresiones.findByRestauranteIdAndPedidoIdInAndTipoAndCopiaFalse(restauranteId, pedidoIds,
                ReglasImpresion.COMANDA)) {
            porClave.put(claveDeEnvio(i.getPedidoId(), i.getEnviadoEn(), i.getAreaId()), i.getId());
        }
        return porClave;
    }

    /** Identifica un envío: la cuenta, el momento y el área. */
    public static String claveDeEnvio(Long pedidoId, LocalDateTime enviadoEn, Long areaId) {
        return pedidoId + "-" + Tiempo.iso(enviadoEn) + "-" + (areaId == null ? 0 : areaId);
    }

    /** Los nombres de todas las áreas (también las apagadas), con la Cocina como 0. */
    @Transactional(readOnly = true)
    public Map<Long, String> nombresDeArea(Long restauranteId) {
        Map<Long, String> nombres = new HashMap<>();
        nombres.put(0L, ReglasImpresion.COCINA);
        areas.findByRestauranteIdOrderByIdAsc(restauranteId).forEach(a -> nombres.put(a.getId(), a.getNombre()));
        return nombres;
    }

    // ------------------------------------------------------- lo que usan las pantallas

    /**
     * Lo que este equipo tiene que sacar: las comandas (y anulaciones) de sus áreas y, si es la impresora de caja, las
     * precuentas. Solo lo creado desde que se activó la impresora ({@code desde}) y en las últimas 3 horas.
     */
    @Transactional(readOnly = true)
    public List<DocumentoImpresionDto> pendientes(String areasPedidas, boolean precuentas, String desde) {
        Long restauranteId = SesionActual.restauranteId();
        Set<Long> quiere = numeros(areasPedidas);
        LocalDateTime limite = Tiempo.ahora().minus(VIGENCIA);
        LocalDateTime activada = fecha(desde);
        if (activada != null && activada.isAfter(limite)) {
            limite = activada;
        }
        return impresiones.findByRestauranteIdAndTomadaEnIsNullAndCreadoEnAfterOrderByIdAsc(restauranteId, limite)
                .stream()
                .filter(i -> ReglasImpresion.PRECUENTA.equals(i.getTipo())
                        ? precuentas
                        : quiere.contains(i.getAreaId() == null ? 0L : i.getAreaId()))
                .limit(20)
                .map(this::documento)
                .toList();
    }

    /** El equipo la toma para sacarla. Si otro la tomó antes, responde 409 y este no la imprime. */
    @Transactional
    public void tomar(Long id) {
        Long restauranteId = SesionActual.restauranteId();
        if (impresiones.tomar(id, restauranteId, Tiempo.ahora()) == 0) {
            buscar(id, restauranteId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya la imprimió otro equipo");
        }
    }

    /** Las comandas de una cuenta (sin las reimpresiones), de la primera a la última. */
    @Transactional(readOnly = true)
    public List<ImpresionResumenDto> deLaCuenta(Long pedidoId) {
        Long restauranteId = SesionActual.restauranteId();
        Map<Long, String> nombres = nombresDeArea(restauranteId);
        return impresiones.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedidoId).stream()
                .filter(i -> !i.isCopia() && !ReglasImpresion.PRECUENTA.equals(i.getTipo()))
                .map(i -> {
                    ComandaContenido c = json.readValue(i.getContenido(), ComandaContenido.class);
                    long area = i.getAreaId() == null ? 0 : i.getAreaId();
                    return new ImpresionResumenDto(i.getId(), i.getTipo(), i.getNumero(), area,
                            nombres.getOrDefault(area, c.area()), Tiempo.iso(i.getCreadoEn()), i.getCreadoPor(),
                            c.items());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public DocumentoImpresionDto obtener(Long id) {
        return documento(buscar(id, SesionActual.restauranteId()));
    }

    /** Pone una copia en la cola: la saca el equipo que tenga la impresora de esa área. */
    @Transactional
    public DocumentoImpresionDto reimprimir(Long id) {
        Long restauranteId = SesionActual.restauranteId();
        Impresion original = buscar(id, restauranteId);
        Impresion copia = new Impresion();
        copia.setRestauranteId(restauranteId);
        copia.setPedidoId(original.getPedidoId());
        copia.setTipo(original.getTipo());
        copia.setAreaId(original.getAreaId());
        copia.setNumero(original.getNumero());
        copia.setContenido(original.getContenido());
        copia.setCopia(true);
        copia.setCreadoPor(quienEs(restauranteId));
        copia.setCreadoEn(Tiempo.ahora());
        return documento(impresiones.save(copia));
    }

    // ------------------------------------------------------- ayudas

    private Impresion buscar(Long id, Long restauranteId) {
        return impresiones.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Impresión no encontrada"));
    }

    private DocumentoImpresionDto documento(Impresion i) {
        Long restauranteId = i.getRestauranteId();
        boolean esPrecuenta = ReglasImpresion.PRECUENTA.equals(i.getTipo());
        return new DocumentoImpresionDto(
                i.getId(),
                i.getTipo(),
                esPrecuenta ? null : (i.getAreaId() == null ? 0L : i.getAreaId()),
                i.isCopia(),
                Tiempo.iso(i.getCreadoEn()),
                formatos.formato(restauranteId, esPrecuenta ? ReglasImpresion.PRECUENTA : ReglasImpresion.COMANDA),
                negocio.datos(restauranteId),
                esPrecuenta ? formatos.logo(restauranteId) : null,
                esPrecuenta ? null : json.readValue(i.getContenido(), ComandaContenido.class),
                esPrecuenta ? json.readValue(i.getContenido(), PrecuentaContenido.class) : null);
    }

    /** Si la comanda (y el aviso de anulación) sale sola o solo queda guardada para imprimirla a mano. */
    private boolean imprimeSola(Long restauranteId) {
        return formatos.formato(restauranteId, ReglasImpresion.COMANDA).automatica();
    }

    private void guardar(Pedido pedido, String tipo, Long areaId, Integer numero, LocalDateTime enviadoEn,
                         ComandaContenido contenido, LocalDateTime ahora, boolean automatica) {
        Impresion fila = nueva(pedido, tipo, areaId, numero, enviadoEn, json.writeValueAsString(contenido), ahora);
        if (!automatica) {
            // Ningún equipo la saca sola (tampoco si luego se vuelve a encender); queda para reimprimirla.
            fila.setTomadaEn(ahora);
        }
        impresiones.save(fila);
    }

    private Impresion nueva(Pedido pedido, String tipo, Long areaId, Integer numero, LocalDateTime enviadoEn,
                            String contenido, LocalDateTime ahora) {
        Impresion fila = new Impresion();
        fila.setRestauranteId(pedido.getRestauranteId());
        fila.setPedidoId(pedido.getId());
        fila.setTipo(tipo);
        fila.setAreaId(areaId);
        fila.setNumero(numero);
        fila.setEnviadoEn(enviadoEn);
        fila.setContenido(contenido);
        fila.setCreadoPor(quienEs(pedido.getRestauranteId()));
        fila.setCreadoEn(ahora);
        return fila;
    }

    private ComandaContenido contenido(Pedido pedido, Long areaId, Integer numero, List<PedidoItem> platos,
                                       LocalDateTime ahora) {
        Lugar lugar = lugar(pedido);
        String area = areaId == null ? ReglasImpresion.COCINA
                : areas.findByIdAndRestauranteId(areaId, pedido.getRestauranteId())
                        .map(AreaPreparacion::getNombre)
                        .orElse(ReglasImpresion.COCINA);
        boolean sinMesa = pedido.esSinMesa();
        return new ComandaContenido(numero, area, lugar.etiqueta(), lugar.salon(), pedido.getMozo(),
                sinMesa ? pedido.getContactoNombre() : null, Tiempo.iso(ahora),
                lineasDeComanda(pedido.getRestauranteId(), platos), pedido.getTipo(),
                sinMesa ? pedido.getContactoTelefono() : null, sinMesa ? pedido.getDireccion() : null,
                sinMesa ? pedido.getReferencia() : null, sinMesa ? pedido.getNotaEntrega() : null);
    }

    /** Los platos con la categoría de su producto, para poder agruparlos en el papel. */
    private List<LineaComanda> lineasDeComanda(Long restauranteId, List<PedidoItem> platos) {
        Map<Long, Categoria> porId = categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(restauranteId).stream()
                .collect(Collectors.toMap(Categoria::getId, Function.identity()));
        Map<Long, Long> categoriaDe = productos
                .findAllById(platos.stream().map(PedidoItem::getProductoId).distinct().toList()).stream()
                .filter(p -> p.getRestauranteId().equals(restauranteId))
                .collect(Collectors.toMap(Producto::getId, Producto::getCategoriaId));
        return platos.stream().map(p -> {
            Categoria c = porId.get(categoriaDe.get(p.getProductoId()));
            return new LineaComanda(p.getCantidad(), p.getNombre(), p.getNota(), c == null ? null : c.getNombre(),
                    c == null ? null : c.getOrden(), p.getPrecioUnitario(), p.getOpciones());
        }).toList();
    }

    private record Lugar(String etiqueta, String salon) {
    }

    private Lugar lugar(Pedido pedido) {
        Long restauranteId = pedido.getRestauranteId();
        Mesa mesa = pedido.getMesaId() == null ? null
                : mesas.findByIdAndRestauranteId(pedido.getMesaId(), restauranteId).orElse(null);
        String salon = mesa == null ? null
                : salones.findByIdAndRestauranteId(mesa.getSalonId(), restauranteId).map(Salon::getNombre).orElse(null);
        return new Lugar(ReglasEntrega.etiqueta(pedido, mesa == null ? null : mesa.getNombre()), salon);
    }

    /** Los platos de cada área, en el orden en que aparecen (null = Cocina). */
    private static Map<Long, List<PedidoItem>> porArea(List<PedidoItem> platos) {
        // LinkedHashMap admite la clave null (la Cocina); Collectors.groupingBy no.
        Map<Long, List<PedidoItem>> mapa = new LinkedHashMap<>();
        for (PedidoItem plato : platos) {
            mapa.computeIfAbsent(plato.getAreaId(), k -> new java.util.ArrayList<>()).add(plato);
        }
        return mapa;
    }

    private String quienEs(Long restauranteId) {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> u.getNombre())
                .orElseGet(SesionActual::usuario);
    }

    private static LocalDate hoy(LocalDateTime utc) {
        return utc.toInstant(ZoneOffset.UTC).atZone(LIMA).toLocalDate();
    }

    private static Set<Long> numeros(String lista) {
        if (lista == null || lista.isBlank()) {
            return Set.of();
        }
        try {
            return Arrays.stream(lista.split(",")).map(String::trim).map(Long::valueOf).collect(Collectors.toSet());
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las áreas van como números separados por comas");
        }
    }

    private static LocalDateTime fecha(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(iso), ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha no es válida");
        }
    }
}
