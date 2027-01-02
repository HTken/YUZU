package com.yuzu.backend.caja;

import com.yuzu.backend.comprobante.ReglasComprobante;
import com.yuzu.backend.comprobante.ComprobantesService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.cliente.CalculosPuntos;
import com.yuzu.backend.cliente.Cliente;
import com.yuzu.backend.cliente.ProgramaPuntosDto;
import com.yuzu.backend.cliente.PuntosService;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.inventario.ConsumoProducto;
import com.yuzu.backend.inventario.ConsumoService;
import com.yuzu.backend.pedido.CalculosPedido;
import com.yuzu.backend.pedido.MesaUnidaRepository;
import com.yuzu.backend.pedido.Pedido;
import com.yuzu.backend.pedido.PedidoItem;
import com.yuzu.backend.pedido.PedidoItemRepository;
import com.yuzu.backend.pedido.PedidoRepository;
import com.yuzu.backend.pedido.PedidosService;
import com.yuzu.backend.pedido.ReglasEntrega;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Cobro de una cuenta. Al cobrar, la cuenta pasa a PAGADO y la mesa queda libre sola.
 *
 * El orden importa: primero se bloquea la caja abierta y luego la cuenta. Así el número de ticket
 * (el último + 1) se calcula con todos los cobros anteriores ya confirmados, y nadie puede agregar
 * un producto a la cuenta mientras se está cobrando.
 */
@Service
public class CobroService {

    private final TurnoRepository turnos;
    private final PedidoRepository pedidos;
    private final PedidoItemRepository items;
    private final PagoPedidoRepository pagos;
    private final UsuarioRepository usuarios;
    private final ConsumoService consumo;
    private final MesaUnidaRepository mesasUnidas;
    private final PuntosService puntos;
    private final ComprobantesService comprobantes;

    public CobroService(TurnoRepository turnos,
                        PedidoRepository pedidos,
                        PedidoItemRepository items,
                        PagoPedidoRepository pagos,
                        UsuarioRepository usuarios,
                        ConsumoService consumo,
                        MesaUnidaRepository mesasUnidas,
                        PuntosService puntos,
                        ComprobantesService comprobantes) {
        this.turnos = turnos;
        this.pedidos = pedidos;
        this.items = items;
        this.pagos = pagos;
        this.usuarios = usuarios;
        this.consumo = consumo;
        this.mesasUnidas = mesasUnidas;
        this.puntos = puntos;
        this.comprobantes = comprobantes;
    }

    @Transactional
    public CobroDto cobrar(Long pedidoId, CobrarRequest request) {
        Long restauranteId = SesionActual.restauranteId();

        // 1) La caja primero. 2) La cuenta (si es de otro restaurante, responde "no encontrada").
        Turno turno = cajaAbierta(restauranteId);
        Pedido pedido = cuentaAbierta(pedidoId, restauranteId);

        List<PedidoItem> lista = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId());
        if (lista.stream().anyMatch(i -> PedidosService.PENDIENTE.equals(i.getEstado()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay productos sin enviar a cocina. Envíalos o quítalos antes de cobrar.");
        }
        // Con los descuentos ya aplicados. Una cuenta puede quedar en 0 si se le dio el 100 % (una cortesía), pero
        // tiene que tener algo pedido.
        CalculosPedido.Totales totales = CalculosPedido.totales(pedido, lista);
        if (totales.subtotal().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La cuenta no tiene nada que cobrar. Si no se va a cobrar, anúlala.");
        }

        // 3) Cliente frecuente y canje de puntos (el de la cuenta, si no se eligió otro al cobrar). Luego pagos y propina.
        Long clienteId = request.clienteId() != null ? request.clienteId() : pedido.getClienteId();
        PuntosDeLaVenta deLaVenta = puntosDeLaVenta(clienteId, request.puntosCanjear(), totales.total(), restauranteId);
        Map<String, BigDecimal> porMetodo = pagosQueCuadran(request.pagos(), deLaVenta.aPagar(totales));
        ReglasPropina.Propina propina = ReglasPropina.validar(request.propina(), request.metodoPropina(),
                totales.subtotal());

        ReglasComprobante.Datos comprobante = comprobantes.revisar(request.comprobante(), deLaVenta.aPagar(totales),
                restauranteId);

        // 4) Se cobra. Las mesas que la cuenta tenía unidas quedan libres.
        CobroDto cobro = registrar(pedido, turno, totales, deLaVenta, propina, porMetodo, restauranteId, comprobante);
        mesasUnidas.liberarDeLaCuenta(restauranteId, pedido.getId());

        // 5) Se descuentan del inventario los insumos de lo vendido (lo anulado no cuenta).
        descontarInsumos(restauranteId, pedido, lista);
        return cobro;
    }

    /**
     * Cobra por separado una parte de la cuenta (lo que consumió una persona): lo elegido pasa a una venta nueva, con
     * su propio ticket, y el resto sigue en la mesa. Mismo orden de bloqueos que al cobrar.
     */
    @Transactional
    public CobroDto cobrarParte(Long pedidoId, CobrarParteRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Turno turno = cajaAbierta(restauranteId);
        Pedido cuenta = cuentaAbierta(pedidoId, restauranteId);

        if (cuenta.esSinMesa()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Los pedidos para llevar y delivery se cobran completos");
        }
        List<PedidoItem> lista = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, cuenta.getId());
        ReglasDivision.exigirDescuentoDeCuentaDivisible(cuenta.getDescuentoTipo(), cuenta.getDescuentoValor());
        Map<Long, Integer> elegidas = ReglasDivision.validar(lista, request.items().stream()
                .map(i -> new ReglasDivision.Parte(i.itemId(), i.cantidad()))
                .toList());

        // Lo elegido: los platos enteros pasan tal cual; de los demás se sacan las unidades a una línea nueva.
        List<PedidoItem> parte = new ArrayList<>();
        List<PedidoItem> partidos = new ArrayList<>();
        for (PedidoItem plato : lista) {
            Integer unidades = elegidas.get(plato.getId());
            if (unidades == null) {
                continue;
            }
            if (unidades == plato.getCantidad()) {
                parte.add(plato);
            } else {
                parte.add(ReglasDivision.partir(plato, unidades));
                partidos.add(plato);
            }
        }

        // Un descuento en porcentaje a toda la cuenta también vale para la parte.
        CalculosPedido.Totales totales = CalculosPedido.totales(parte, cuenta.getDescuentoTipo(),
                cuenta.getDescuentoValor());
        // El cliente de esta parte es el que se elija al cobrarla (no el de la cuenta: puede pagar otra persona).
        PuntosDeLaVenta deLaVenta = puntosDeLaVenta(request.clienteId(), request.puntosCanjear(), totales.total(),
                restauranteId);
        Map<String, BigDecimal> porMetodo = pagosQueCuadran(request.pagos(), deLaVenta.aPagar(totales));
        ReglasPropina.Propina propina = ReglasPropina.validar(request.propina(), request.metodoPropina(),
                totales.subtotal());

        ReglasComprobante.Datos comprobante = comprobantes.revisar(request.comprobante(), deLaVenta.aPagar(totales),
                restauranteId);

        // La venta nueva nace ya cobrada (así no ocupa la mesa, que sigue con la cuenta abierta).
        Pedido venta = new Pedido();
        venta.setRestauranteId(restauranteId);
        venta.setMesaId(cuenta.getMesaId());
        venta.setMozo(cuenta.getMozo());
        venta.setMozoId(cuenta.getMozoId());
        venta.setAbiertoEn(cuenta.getAbiertoEn());
        venta.setEstado(Pedido.PAGADO);
        venta.setDescuentoTipo(cuenta.getDescuentoTipo());
        venta.setDescuentoValor(cuenta.getDescuentoValor());
        venta.setDescuentoMotivo(cuenta.getDescuentoMotivo());
        venta.setDescuentoPor(cuenta.getDescuentoPor());
        CobroDto cobro = registrar(venta, turno, totales, deLaVenta, propina, porMetodo, restauranteId, comprobante);

        for (PedidoItem plato : parte) {
            plato.setPedidoId(venta.getId());
        }
        items.saveAll(partidos);
        items.saveAll(parte);
        // Lo que queda en la mesa cambió: su precuenta ya no vale.
        cuenta.quitarPrecuenta();

        descontarInsumos(restauranteId, venta, parte);
        return cobro;
    }

    // ------------------------------------------------------------------ ayudas

    private Turno cajaAbierta(Long restauranteId) {
        return turnos.bloquearAbierto(restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Abre la caja antes de cobrar"));
    }

    /** El cliente de la venta (bloqueado, o null), el programa de puntos y cuánto descuentan los puntos canjeados. */
    private record PuntosDeLaVenta(Cliente cliente, ProgramaPuntosDto programa, int canjeados, BigDecimal descuento) {

        /** Lo que queda por pagar después del canje de puntos. */
        BigDecimal aPagar(CalculosPedido.Totales totales) {
            return totales.total().subtract(descuento);
        }

        /** Los puntos que gana con lo que paga (sin propina, sin envío y sin lo pagado con puntos). */
        int ganados(BigDecimal pagado, BigDecimal envio) {
            if (cliente == null || !programa.activo()) {
                return 0;
            }
            return CalculosPuntos.ganados(pagado.subtract(envio).max(BigDecimal.ZERO), programa.solesPorPunto());
        }
    }

    private PuntosDeLaVenta puntosDeLaVenta(Long clienteId, Integer canjear, BigDecimal total, Long restauranteId) {
        ProgramaPuntosDto programa = puntos.programa(restauranteId);
        Cliente cliente = clienteId == null ? null : puntos.bloquear(clienteId, restauranteId);
        BigDecimal descuento = CalculosPuntos.canje(canjear, cliente == null ? null : cliente.getPuntos(),
                programa.activo(), programa.valorPunto(), total);
        return new PuntosDeLaVenta(cliente, programa, canjear == null ? 0 : canjear, descuento);
    }

    private Pedido cuentaAbierta(Long pedidoId, Long restauranteId) {
        Pedido pedido = pedidos.bloquearPorId(pedidoId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
        if (!Pedido.ABIERTO.equals(pedido.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta cuenta ya fue cobrada o anulada");
        }
        return pedido;
    }

    /**
     * Los pagos tienen que sumar exactamente el total (una cortesía, en 0, va sin pagos). Devuelve lo pagado con cada
     * método, sumando los pagos del mismo método (por ejemplo, tres personas que pagan en efectivo).
     */
    private static Map<String, BigDecimal> pagosQueCuadran(List<PagoRequest> lista, BigDecimal total) {
        if (total.signum() > 0 && lista.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica cómo se paga la cuenta");
        }
        Map<String, BigDecimal> porMetodo = new LinkedHashMap<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (PagoRequest pago : lista) {
            String metodo = pago.metodo().trim().toUpperCase(Locale.ROOT);
            if (!CajaService.METODOS.contains(metodo)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El método de pago no es válido");
            }
            porMetodo.merge(metodo, pago.monto(), BigDecimal::add);
            suma = suma.add(pago.monto());
        }
        if (suma.compareTo(total) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Los pagos suman S/ " + suma.setScale(2).toPlainString() + " y la cuenta es de S/ "
                            + total.setScale(2).toPlainString()
                            + ". Si alguien agregó o anuló productos o cambió un descuento, vuelve a abrir la cuenta.");
        }
        return porMetodo;
    }

    /**
     * Deja la cuenta cobrada (número de ticket, totales, propina, cliente y puntos, quién cobró), guarda sus pagos y
     * mueve los puntos del cliente.
     */
    private CobroDto registrar(Pedido pedido, Turno turno, CalculosPedido.Totales totales, PuntosDeLaVenta deLaVenta,
                               ReglasPropina.Propina propina, Map<String, BigDecimal> porMetodo, Long restauranteId,
                               ReglasComprobante.Datos comprobante) {
        int ticket = pedidos.ultimoTicket(restauranteId) + 1;
        var ahora = Tiempo.ahora();
        BigDecimal aPagar = deLaVenta.aPagar(totales);
        Cliente cliente = deLaVenta.cliente();
        int ganados = deLaVenta.ganados(aPagar, totales.envio());

        pedido.setEstado(Pedido.PAGADO);
        pedido.setCerradoEn(ahora);
        pedido.setTurnoId(turno.getId());
        pedido.setNumeroTicket(ticket);
        pedido.setTotalCobrado(aPagar);
        pedido.setDescuentoTotal(totales.descuentos().add(deLaVenta.descuento()));
        pedido.setPropina(propina.monto());
        pedido.setPropinaMetodo(propina.metodo());
        pedido.setClienteId(cliente == null ? null : cliente.getId());
        pedido.setPuntosCanjeados(deLaVenta.canjeados());
        pedido.setDescuentoPuntos(deLaVenta.descuento());
        pedido.setPuntosGanados(ganados);
        pedido.setCobradoPor(Operador.nombre(usuarios, restauranteId));
        // Para llevar o delivery que ya estaba listo o en camino: se paga al recibirlo, así que queda entregado.
        if (pedido.esSinMesa() && ReglasEntrega.seEntregaAlCobrar(pedido.getEtapa())) {
            pedido.setEtapa(Pedido.ENTREGADO);
            pedido.setEntregadoEn(ahora);
        }
        pedidos.save(pedido);

        if (cliente != null) {
            puntos.registrarCobro(cliente, pedido.getRestauranteId(), pedido.getId(), ticket, deLaVenta.canjeados(), ganados, pedido.getCobradoPor());
        }

        List<PagoPedido> filas = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> e : porMetodo.entrySet()) {
            PagoPedido fila = new PagoPedido();
            fila.setRestauranteId(restauranteId);
            fila.setPedidoId(pedido.getId());
            fila.setMetodo(e.getKey());
            fila.setMonto(e.getValue());
            fila.setCreadoEn(ahora);
            filas.add(fila);
        }
        pagos.saveAll(filas);
        return new CobroDto(pedido.getId(), ticket, aPagar, propina.monto(), Tiempo.iso(ahora),
                cliente == null ? null : cliente.getNombre(), ganados, deLaVenta.canjeados(),
                cliente == null ? null : cliente.getPuntos(), comprobantes.emitir(pedido, comprobante));
    }

    /**
     * Se descuentan del inventario los insumos de lo vendido (lo anulado no cuenta). Va en la misma transacción que
     * el cobro: o se cobra y se descuenta todo, o no se hace nada. Si falta stock registrado la venta sigue igual;
     * eso se anota en el inventario.
     */
    private void descontarInsumos(Long restauranteId, Pedido venta, List<PedidoItem> platos) {
        List<ConsumoProducto> vendidos = platos.stream()
                .filter(i -> !PedidoItem.ANULADO.equals(i.getEstado()))
                .map(i -> new ConsumoProducto(i.getProductoId(), i.getCantidad()))
                .toList();
        consumo.descontarVenta(restauranteId, venta.getId(), venta.getNumeroTicket(), venta.getCobradoPor(), vendidos);
    }
}
