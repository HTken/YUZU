package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.caja.CajaService;
import com.yuzu.backend.caja.Movimiento;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.inventario.Insumo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.inventario.InventarioService;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Compras a proveedores (solo el administrador, ver SecurityConfig). Al registrar una compra sube el stock de sus
 * insumos; se paga al contado o a crédito con abonos; un pago en efectivo puede salir de la caja abierta. Nada se
 * borra: una compra o un pago equivocado se anula. El restaurante sale siempre del token.
 */
@Service
public class ComprasService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final int MAXIMO_EN_LISTA = 500;

    private final CompraRepository compras;
    private final CompraLineaRepository lineas;
    private final PagoProveedorRepository pagos;
    private final ProveedoresService proveedoresService;
    private final ProveedorRepository proveedores;
    private final InsumoRepository insumos;
    private final InventarioService inventario;
    private final CajaService caja;
    private final UsuarioRepository usuarios;

    public ComprasService(CompraRepository compras, CompraLineaRepository lineas, PagoProveedorRepository pagos,
                          ProveedoresService proveedoresService, ProveedorRepository proveedores,
                          InsumoRepository insumos, InventarioService inventario, CajaService caja,
                          UsuarioRepository usuarios) {
        this.compras = compras;
        this.lineas = lineas;
        this.pagos = pagos;
        this.proveedoresService = proveedoresService;
        this.proveedores = proveedores;
        this.insumos = insumos;
        this.inventario = inventario;
        this.caja = caja;
        this.usuarios = usuarios;
    }

    /** El día de hoy en Lima. */
    static LocalDate hoyLima() {
        return Tiempo.ahora().atOffset(ZoneOffset.UTC).atZoneSameInstant(LIMA).toLocalDate();
    }

    // ------------------------------------------------------------------ consultas

    /**
     * Las compras de un periodo (por defecto, el mes actual), con filtros, y las deudas de siempre.
     *
     * @param estado POR_PAGAR, VENCIDA, PAGADA, ANULADA o CON_SALDO (todo lo que se debe); vacío = todas las del
     *               periodo. Las deudas se buscan en todas las fechas (una deuda vieja no se pierde por el periodo)
     */
    @Transactional(readOnly = true)
    public ComprasDto listar(LocalDate desde, LocalDate hasta, Long proveedorId, String estado) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDate hoy = hoyLima();
        LocalDate inicio = desde != null ? desde : hoy.withDayOfMonth(1);
        LocalDate fin = hasta != null ? hasta : hoy;
        if (fin.isBefore(inicio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha final no puede ser antes de la inicial");
        }

        List<Compra> conSaldo = compras.conSaldo(restauranteId);
        BigDecimal porPagar = BigDecimal.ZERO;
        BigDecimal vencido = BigDecimal.ZERO;
        BigDecimal porVencer = BigDecimal.ZERO;
        for (Compra c : conSaldo) {
            porPagar = porPagar.add(c.saldo());
            Long dias = ReglasCompras.diasParaVencer(c.getVenceEn(), hoy);
            if (dias != null && dias < 0) {
                vencido = vencido.add(c.saldo());
            } else if (dias != null && dias <= 7) {
                porVencer = porVencer.add(c.saldo());
            }
        }

        List<Compra> delPeriodo = compras.entre(restauranteId, inicio, fin);
        BigDecimal comprado = delPeriodo.stream()
                .filter(c -> ReglasCompras.REGISTRADA.equals(c.getEstado()))
                .map(Compra::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String filtro = estado == null ? "" : estado.trim().toUpperCase();
        boolean todoLoQueDebo = "CON_SALDO".equals(filtro);
        List<Compra> base = todoLoQueDebo || ReglasCompras.POR_PAGAR.equals(filtro) || ReglasCompras.VENCIDA.equals(filtro)
                ? conSaldo : delPeriodo;
        List<Compra> elegidas = base.stream()
                .filter(c -> proveedorId == null || proveedorId.equals(c.getProveedorId()))
                .filter(c -> filtro.isEmpty() || todoLoQueDebo || filtro.equals(estadoPago(c, hoy)))
                .limit(MAXIMO_EN_LISTA)
                .toList();
        return new ComprasDto(porPagar, vencido, porVencer, comprado, resumir(elegidas, restauranteId, hoy));
    }

    @Transactional(readOnly = true)
    public CompraDto detalle(Long id) {
        Long restauranteId = SesionActual.restauranteId();
        return armar(compra(id, restauranteId), restauranteId);
    }

    /** Lo que costó cada unidad de cada insumo en su compra más reciente. */
    @Transactional(readOnly = true)
    public List<UltimoPrecioDto> ultimosPrecios() {
        Long restauranteId = SesionActual.restauranteId();
        Map<Long, String> nombres = nombresDeProveedores(restauranteId);
        Map<Long, UltimoPrecioDto> porInsumo = new LinkedHashMap<>();
        for (Object[] fila : lineas.lineasConCompra(restauranteId)) {
            CompraLinea l = (CompraLinea) fila[0];
            Compra c = (Compra) fila[1];
            porInsumo.putIfAbsent(l.getInsumoId(), new UltimoPrecioDto(l.getInsumoId(),
                    ReglasCompras.costoUnitario(l.getCostoTotal(), l.getCantidad()), c.getFecha().toString(),
                    nombres.get(c.getProveedorId())));
        }
        return List.copyOf(porInsumo.values());
    }

    // -------------------------------------------------------------------- cambios

    /** Registra lo que llegó: sube el stock de cada insumo y, si es al contado, deja el pago hecho. */
    @Transactional
    public CompraDto registrar(CompraRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        LocalDate hoy = hoyLima();
        if (request.proveedorId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige el proveedor");
        }
        Proveedor proveedor = proveedoresService.proveedor(request.proveedorId(), restauranteId);
        if (!proveedor.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El proveedor " + proveedor.getNombre() + " está desactivado. Actívalo para registrarle compras.");
        }
        LocalDate fecha = ReglasCompras.fecha(request.fecha(), hoy);
        ReglasCompras.Comprobante comprobante = ReglasCompras.comprobante(request.tipoComprobante(),
                request.numeroComprobante());
        String condicion = ReglasCompras.condicion(request.condicion());
        LocalDate venceEn = ReglasCompras.vencimiento(condicion, request.venceEn(), fecha);
        List<ReglasCompras.Linea> limpias = ReglasCompras.lineas(request.lineas() == null ? null
                : request.lineas().stream()
                        .map(l -> l == null ? null : new ReglasCompras.Linea(l.insumoId(), l.cantidad(), l.costoTotal()))
                        .toList());
        String igvModo = ReglasCompras.igvModo(request.igvModo());
        ReglasCompras.Totales cifras = ReglasCompras.totales(ReglasCompras.total(limpias), request.descuento(), igvModo);
        BigDecimal total = cifras.total();
        String metodo = ReglasCompras.CONTADO.equals(condicion) ? ReglasCompras.metodo(request.metodoPago()) : null;
        boolean deCaja = ReglasCompras.CONTADO.equals(condicion) && Boolean.TRUE.equals(request.deCaja());
        if (deCaja && !ReglasCompras.EFECTIVO.equals(metodo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo un pago en efectivo puede salir de la caja");
        }
        if (comprobante.numero() != null && compras.existsByRestauranteIdAndProveedorIdAndTipoComprobanteAndNumeroComprobante(
                restauranteId, proveedor.getId(), comprobante.tipo(), comprobante.numero())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La "
                    + ReglasCompras.textoComprobante(comprobante.tipo(), comprobante.numero()) + " de "
                    + proveedor.getNombre() + " ya está registrada. Búscala en la lista de compras.");
        }

        String quien = quienSoy(restauranteId);
        Compra compra = new Compra();
        compra.setRestauranteId(restauranteId);
        compra.setProveedorId(proveedor.getId());
        compra.setFecha(fecha);
        compra.setTipoComprobante(comprobante.tipo());
        compra.setNumeroComprobante(comprobante.numero());
        compra.setCondicion(condicion);
        compra.setVenceEn(venceEn);
        compra.setTotal(total);
        compra.setDescuento(cifras.descuento());
        compra.setIgvModo(igvModo);
        compra.setActualizaPrecio(!Boolean.FALSE.equals(request.actualizaPrecio()));
        compra.setNota(limpiar(request.nota(), 200));
        compra.setRegistradaPor(quien);
        compra.setRegistradaEn(Tiempo.ahora());
        compras.save(compra);

        // El stock sube; los insumos se bloquean siempre en el mismo orden (de menor a mayor id).
        String textoComprobante = ReglasCompras.textoComprobante(comprobante.tipo(), comprobante.numero());
        String notaStock = recortar("Compra a " + proveedor.getNombre() + " · " + textoComprobante, 150);
        List<ReglasCompras.Linea> enOrden = limpias.stream()
                .sorted(Comparator.comparing(ReglasCompras.Linea::insumoId)).toList();
        // Al inventario va lo que de verdad costó cada insumo (con descuento e IGV); en la compra, su importe.
        List<BigDecimal> costos = ReglasCompras.repartir(
                enOrden.stream().map(ReglasCompras.Linea::costoTotal).toList(), total);
        for (int i = 0; i < enOrden.size(); i++) {
            ReglasCompras.Linea l = enOrden.get(i);
            inventario.entradaDeCompra(restauranteId, l.insumoId(), l.cantidad(), costos.get(i), compra.getId(),
                    notaStock);
            CompraLinea linea = new CompraLinea();
            linea.setRestauranteId(restauranteId);
            linea.setCompraId(compra.getId());
            linea.setInsumoId(l.insumoId());
            linea.setCantidad(l.cantidad().setScale(3, java.math.RoundingMode.HALF_UP));
            linea.setCostoTotal(l.costoTotal());
            lineas.save(linea);
        }

        if (ReglasCompras.CONTADO.equals(condicion)) {
            pagar(compra, proveedor, total, metodo, deCaja, null, quien);
        }
        return armar(compra, restauranteId);
    }

    /** Un pago (o abono) de una compra. */
    @Transactional
    public CompraDto registrarPago(Long id, PagoProveedorRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Compra compra = compraBloqueada(id, restauranteId);
        exigirVigente(compra);
        String metodo = ReglasCompras.metodo(request.metodo());
        boolean deCaja = Boolean.TRUE.equals(request.deCaja());
        BigDecimal monto = ReglasCompras.pago(request.monto(), metodo, deCaja, compra.saldo());
        Proveedor proveedor = proveedoresService.proveedor(compra.getProveedorId(), restauranteId);
        pagar(compra, proveedor, monto, metodo, deCaja, limpiar(request.nota(), 150), quienSoy(restauranteId));
        return armar(compra, restauranteId);
    }

    /**
     * Anula un pago equivocado: la compra vuelve a deber ese monto. Si había salido de la caja, el efectivo vuelve a la
     * caja abierta (queda como ingreso, para que se vea).
     */
    @Transactional
    public CompraDto anularPago(Long compraId, Long pagoId) {
        Long restauranteId = SesionActual.restauranteId();
        Compra compra = compraBloqueada(compraId, restauranteId);
        PagoProveedor pago = pagos.findByIdAndRestauranteIdAndCompraId(pagoId, restauranteId, compraId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pago no encontrado"));
        if (pago.isAnulado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese pago ya estaba anulado");
        }
        String quien = quienSoy(restauranteId);
        if (pago.isDeCaja()) {
            Proveedor proveedor = proveedoresService.proveedor(compra.getProveedorId(), restauranteId);
            caja.movimientoDeOtroModulo(restauranteId, Movimiento.INGRESO,
                    ReglasCompras.conceptoCaja("Se anuló el pago a", proveedor.getNombre(),
                            ReglasCompras.textoComprobante(compra.getTipoComprobante(), compra.getNumeroComprobante())),
                    pago.getMonto(),
                    "Este pago salió de la caja y el efectivo tiene que volver a ella: abre la caja para anularlo.");
        }
        pago.setAnulado(true);
        pago.setAnuladoPor(quien);
        pago.setAnuladoEn(Tiempo.ahora());
        pagos.save(pago);
        compra.setPagado(compra.getPagado().subtract(pago.getMonto()));
        compras.save(compra);
        return armar(compra, restauranteId);
    }

    /** Anula una compra sin pagos: lo que entró al stock vuelve a salir. */
    @Transactional
    public CompraDto anular(Long id, AnularCompraRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Compra compra = compraBloqueada(id, restauranteId);
        exigirVigente(compra);
        String motivo = ReglasCompras.motivo(request == null ? null : request.motivo());
        if (compra.getPagado().signum() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta compra tiene pagos por S/ "
                    + ReglasCompras.texto(compra.getPagado()) + ". Anula primero sus pagos.");
        }
        Proveedor proveedor = proveedoresService.proveedor(compra.getProveedorId(), restauranteId);
        String nota = recortar("Compra anulada · " + proveedor.getNombre() + " · "
                + ReglasCompras.textoComprobante(compra.getTipoComprobante(), compra.getNumeroComprobante()), 150);
        for (CompraLinea l : lineas.findByRestauranteIdAndCompraIdOrderByIdAsc(restauranteId, id).stream()
                .sorted(Comparator.comparing(CompraLinea::getInsumoId)).toList()) {
            inventario.salidaPorCompraAnulada(restauranteId, l.getInsumoId(), l.getCantidad(), id, nota);
        }
        compra.setEstado(ReglasCompras.ANULADA);
        compra.setAnuladaPor(quienSoy(restauranteId));
        compra.setAnuladaEn(Tiempo.ahora());
        compra.setMotivoAnulacion(motivo);
        compras.save(compra);
        return armar(compra, restauranteId);
    }

    // ------------------------------------------------------------------- ayudas

    private void pagar(Compra compra, Proveedor proveedor, BigDecimal monto, String metodo, boolean deCaja,
                       String nota, String quien) {
        PagoProveedor pago = new PagoProveedor();
        pago.setRestauranteId(compra.getRestauranteId());
        pago.setCompraId(compra.getId());
        pago.setMonto(monto);
        pago.setMetodo(metodo);
        pago.setDeCaja(deCaja);
        pago.setNota(nota);
        pago.setRegistradoPor(quien);
        pago.setRegistradoEn(Tiempo.ahora());
        if (deCaja) {
            pago.setCajaMovimientoId(caja.movimientoDeOtroModulo(compra.getRestauranteId(), Movimiento.EGRESO,
                    ReglasCompras.conceptoCaja("Pago a", proveedor.getNombre(),
                            ReglasCompras.textoComprobante(compra.getTipoComprobante(), compra.getNumeroComprobante())),
                    monto, "No hay una caja abierta. Ábrela en Caja o desmarca «Sale de la caja» si se pagó con otro "
                            + "dinero."));
        }
        pagos.save(pago);
        compra.setPagado(compra.getPagado().add(monto));
        compras.save(compra);
    }

    private Compra compra(Long id, Long restauranteId) {
        return compras.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compra no encontrada"));
    }

    private Compra compraBloqueada(Long id, Long restauranteId) {
        return compras.bloquearPorId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compra no encontrada"));
    }

    private static void exigirVigente(Compra compra) {
        if (ReglasCompras.ANULADA.equals(compra.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta compra está anulada");
        }
    }

    private static String estadoPago(Compra c, LocalDate hoy) {
        return ReglasCompras.estadoPago(c.getEstado(), c.getTotal(), c.getPagado(), c.getVenceEn(), hoy);
    }

    private Map<Long, String> nombresDeProveedores(Long restauranteId) {
        return proveedores.findByRestauranteIdOrderByNombreAsc(restauranteId).stream()
                .collect(Collectors.toMap(Proveedor::getId, Proveedor::getNombre));
    }

    private List<CompraResumenDto> resumir(List<Compra> lista, Long restauranteId, LocalDate hoy) {
        if (lista.isEmpty()) {
            return List.of();
        }
        Map<Long, String> nombres = nombresDeProveedores(restauranteId);
        Map<Long, Long> insumosPorCompra = lineas.findByRestauranteIdAndCompraIdIn(restauranteId,
                        lista.stream().map(Compra::getId).toList()).stream()
                .collect(Collectors.groupingBy(CompraLinea::getCompraId, Collectors.counting()));
        Map<Long, String> pagadaEn = ultimoPago(restauranteId, lista);
        return lista.stream()
                .map(c -> resumen(c, nombres.get(c.getProveedorId()), insumosPorCompra.getOrDefault(c.getId(), 0L), hoy,
                        pagadaEn.get(c.getId())))
                .toList();
    }

    /** El día (de Lima) del último pago vigente de cada compra que ya está pagada. */
    private Map<Long, String> ultimoPago(Long restauranteId, List<Compra> lista) {
        List<Long> pagadas = lista.stream()
                .filter(c -> !ReglasCompras.ANULADA.equals(c.getEstado()) && c.saldo().signum() <= 0)
                .map(Compra::getId).toList();
        if (pagadas.isEmpty()) {
            return Map.of();
        }
        return pagos.findByRestauranteIdAndCompraIdInAndAnuladoFalse(restauranteId, pagadas).stream()
                .collect(Collectors.toMap(PagoProveedor::getCompraId, PagoProveedor::getRegistradoEn,
                        (a, b) -> a.isAfter(b) ? a : b))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        e -> e.getValue().atOffset(ZoneOffset.UTC).atZoneSameInstant(LIMA).toLocalDate().toString()));
    }

    private static CompraResumenDto resumen(Compra c, String proveedor, long insumos, LocalDate hoy, String pagadaEn) {
        return new CompraResumenDto(c.getId(), c.getFecha().toString(), c.getProveedorId(), proveedor,
                c.getTipoComprobante(), c.getNumeroComprobante(),
                ReglasCompras.textoComprobante(c.getTipoComprobante(), c.getNumeroComprobante()), c.getCondicion(),
                c.getVenceEn() == null ? null : c.getVenceEn().toString(), c.getTotal(), c.getPagado(),
                ReglasCompras.ANULADA.equals(c.getEstado()) ? BigDecimal.ZERO : c.saldo(), c.getEstado(),
                estadoPago(c, hoy), ReglasCompras.ANULADA.equals(c.getEstado()) || c.saldo().signum() <= 0 ? null
                        : ReglasCompras.diasParaVencer(c.getVenceEn(), hoy),
                (int) insumos, pagadaEn);
    }

    private CompraDto armar(Compra c, Long restauranteId) {
        String proveedor = proveedoresService.proveedor(c.getProveedorId(), restauranteId).getNombre();
        List<CompraLinea> suyas = lineas.findByRestauranteIdAndCompraIdOrderByIdAsc(restauranteId, c.getId());
        Map<Long, Insumo> porId = insumos.findByRestauranteIdAndIdIn(restauranteId,
                        suyas.stream().map(CompraLinea::getInsumoId).toList()).stream()
                .collect(Collectors.toMap(Insumo::getId, Function.identity()));
        List<CompraDto.LineaDto> lineasDto = suyas.stream().map(l -> {
            Insumo i = porId.get(l.getInsumoId());
            return new CompraDto.LineaDto(l.getInsumoId(), i == null ? "Insumo" : i.getNombre(),
                    i == null ? "" : i.getUnidad(), l.getCantidad(), l.getCostoTotal(),
                    ReglasCompras.costoUnitario(l.getCostoTotal(), l.getCantidad()));
        }).toList();
        List<CompraDto.PagoDto> pagosDto = pagos.findByRestauranteIdAndCompraIdOrderByIdAsc(restauranteId, c.getId())
                .stream()
                .map(p -> new CompraDto.PagoDto(p.getId(), p.getMonto(), p.getMetodo(), p.isDeCaja(), p.getNota(),
                        p.getRegistradoPor(), Tiempo.iso(p.getRegistradoEn()), p.isAnulado(), p.getAnuladoPor(),
                        p.getAnuladoEn() == null ? null : Tiempo.iso(p.getAnuladoEn())))
                .toList();
        BigDecimal subtotal = suyas.stream().map(CompraLinea::getCostoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        ReglasCompras.Totales cifras = ReglasCompras.totales(subtotal, c.getDescuento(), c.getIgvModo());
        return new CompraDto(resumen(c, proveedor, suyas.size(), hoyLima(), ultimoPago(restauranteId, List.of(c)).get(c.getId())),
                c.getNota(), lineasDto, pagosDto, c.getRegistradaPor(), Tiempo.iso(c.getRegistradaEn()),
                c.getAnuladaPor(), c.getAnuladaEn() == null ? null : Tiempo.iso(c.getAnuladaEn()),
                c.getMotivoAnulacion(), cifras.subtotal(), cifras.descuento(), c.getIgvModo(), cifras.igv());
    }

    private String quienSoy(Long restauranteId) {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> u.getNombre())
                .orElseGet(SesionActual::usuario);
    }

    private static String limpiar(String texto, int maximo) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        if (limpio.length() > maximo) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La nota puede tener hasta " + maximo + " letras");
        }
        return limpio;
    }

    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }
}
