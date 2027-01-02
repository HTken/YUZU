package com.yuzu.backend.caja;

import com.yuzu.backend.comprobante.ComprobantesService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.impresion.FormatosService;
import com.yuzu.backend.impresion.ReglasImpresion;
import com.yuzu.backend.cliente.Cliente;
import com.yuzu.backend.cliente.ClienteRepository;
import com.yuzu.backend.restaurante.Sucursales;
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
import com.yuzu.backend.pedido.PedidoItemRepository;
import com.yuzu.backend.pedido.PedidoRepository;
import com.yuzu.backend.pedido.ReglasEntrega;

/**
 * Arma el ticket de una venta cobrada, para imprimirlo al cobrar o volver a imprimirlo después. Solo lectura.
 * El restaurante sale del token: pedir el ticket de una venta de otro restaurante responde "no encontrada".
 */
@Service
public class TicketService {

    private final PedidoRepository pedidos;
    private final PedidoItemRepository items;
    private final PagoPedidoRepository pagos;
    private final MesaRepository mesas;
    private final NegocioService negocio;
    private final ClienteRepository clientes;
    private final Sucursales sucursales;
    private final FormatosService formatos;
    private final SalonRepository salones;
    private final ComprobantesService comprobantes;

    public TicketService(PedidoRepository pedidos,
                         PedidoItemRepository items,
                         PagoPedidoRepository pagos,
                         MesaRepository mesas,
                         NegocioService negocio,
                         ClienteRepository clientes, Sucursales sucursales,
                         FormatosService formatos,
                         SalonRepository salones,
                         ComprobantesService comprobantes) {
        this.pedidos = pedidos;
        this.items = items;
        this.pagos = pagos;
        this.mesas = mesas;
        this.negocio = negocio;
        this.clientes = clientes;
        this.sucursales = sucursales;
        this.formatos = formatos;
        this.salones = salones;
        this.comprobantes = comprobantes;
    }

    @Transactional(readOnly = true)
    public TicketVentaDto ticket(Long pedidoId) {
        Pedido pedido = venta(pedidoId);
        ReglasTicket.exigirCobrada(pedido.getEstado());
        return armar(pedido);
    }

    /** Como el ticket, pero también de una venta que se cobró y luego se anuló (pantalla de comprobantes). */
    @Transactional(readOnly = true)
    public TicketVentaDto documento(Long pedidoId) {
        Pedido pedido = venta(pedidoId);
        if (pedido.getNumeroTicket() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada");
        }
        return armar(pedido);
    }

    private Pedido venta(Long pedidoId) {
        return pedidos.findByRestauranteIdAndIdIn(SesionActual.restauranteId(), List.of(pedidoId)).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada"));
    }

    private TicketVentaDto armar(Pedido pedido) {
        Long restauranteId = SesionActual.restauranteId();

        List<PedidoItem> lista = items.findByRestauranteIdAndPedidoIdOrderByIdAsc(restauranteId, pedido.getId());
        List<LineaTicketDto> lineas = new ArrayList<>();
        for (PedidoItem item : lista) {
            if (PedidoItem.ANULADO.equals(item.getEstado())) {
                continue;
            }
            lineas.add(new LineaTicketDto(item.getNombre(), item.getCantidad(), item.getPrecioUnitario(),
                    CalculosPedido.importe(item), item.getNota(), CalculosPedido.descuentoItem(item), item.getOpciones()));
        }
        // Una cuenta cobrada ya no cambia, así que los descuentos se calculan igual que al cobrar. Lo descontado y
        // el total salen de lo guardado al cobrar; el subtotal es lo cobrado más lo descontado, sin el envío.
        BigDecimal descuentos = pedido.getDescuentoTotal();
        BigDecimal subtotal = pedido.getTotalCobrado().add(descuentos).subtract(pedido.getCostoEnvio());

        List<PagoDto> pagosDeLaVenta = pagos.findByRestauranteIdAndPedidoIdIn(restauranteId, List.of(pedido.getId()))
                .stream()
                .sorted(Comparator.comparingInt(p -> CajaService.METODOS.indexOf(p.getMetodo())))
                .map(p -> new PagoDto(p.getMetodo(), p.getMonto()))
                .toList();

        Cliente cliente = pedido.getClienteId() == null ? null
                : clientes.findByIdAndRestauranteId(pedido.getClienteId(), sucursales.cuentaClientes(restauranteId))
                        .orElse(null);

        Mesa deLaVenta = pedido.getMesaId() == null ? null
                : mesas.findByIdAndRestauranteId(pedido.getMesaId(), restauranteId).orElse(null);
        String mesa = ReglasEntrega.etiqueta(pedido, deLaVenta == null ? null : deLaVenta.getNombre());
        String salon = deLaVenta == null ? null
                : salones.findByIdAndRestauranteId(deLaVenta.getSalonId(), restauranteId).map(Salon::getNombre)
                        .orElse(null);

        return new TicketVentaDto(
                negocio.datos(restauranteId), pedido.getNumeroTicket(), mesa, pedido.getMozo(), pedido.getCobradoPor(),
                Tiempo.iso(pedido.getCerradoEn()), lineas, subtotal, descuentos, pedido.getTotalCobrado(),
                pagosDeLaVenta, pedido.getPropina(), pedido.getPropinaMetodo(),
                cliente == null ? null : cliente.getNombre(), pedido.getPuntosGanados(),
                pedido.getPuntosCanjeados(), pedido.getDescuentoPuntos(), pedido.getTipo(), pedido.getCostoEnvio(),
                pedido.getContactoNombre(), pedido.getContactoTelefono(), pedido.getDireccion(), pedido.getReferencia(),
                formatos.formato(restauranteId, ReglasImpresion.TICKET), formatos.logo(restauranteId), salon,
                cliente == null ? null : cliente.getDni(),
                comprobantes.deLaVenta(restauranteId, pedido.getId()), Pedido.ANULADO.equals(pedido.getEstado()),
                cliente == null ? null : cliente.getCelular());
    }
}
