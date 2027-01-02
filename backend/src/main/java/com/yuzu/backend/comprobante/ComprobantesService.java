package com.yuzu.backend.comprobante;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.cliente.Cliente;
import com.yuzu.backend.cliente.ClienteRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.informes.PeriodoInforme;
import com.yuzu.backend.negocio.NegocioService;
import com.yuzu.backend.pedido.Pedido;
import com.yuzu.backend.pedido.PedidoRepository;
import com.yuzu.backend.restaurante.Sucursales;

/**
 * Boletas, facturas y notas de crédito. Se numeran y guardan aquí, sin enviarse a SUNAT. Quien cobra o anula ya tiene
 * bloqueada la caja abierta, así que dos ventas no pueden tomar el mismo número.
 */
@Service
public class ComprobantesService {

    private final ComprobanteRepository comprobantes;
    private final PedidoRepository pedidos;
    private final ClienteRepository clientes;
    private final Sucursales sucursales;
    private final NegocioService negocio;

    public ComprobantesService(ComprobanteRepository comprobantes, PedidoRepository pedidos,
                               ClienteRepository clientes, Sucursales sucursales, NegocioService negocio) {
        this.comprobantes = comprobantes;
        this.pedidos = pedidos;
        this.clientes = clientes;
        this.sucursales = sucursales;
        this.negocio = negocio;
    }

    // ------------------------------------------------------------- al cobrar y al anular

    /** Revisa lo pedido antes de cobrar. null = nota de venta. */
    public ReglasComprobante.Datos revisar(ComprobanteRequest pedido, java.math.BigDecimal total, Long restauranteId) {
        ReglasComprobante.Datos datos = ReglasComprobante.validar(pedido, total);
        if (datos != null && rucDelNegocio(restauranteId) == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Para elegir boleta o factura, primero pon el RUC de tu negocio en Configuración > Datos del negocio");
        }
        return datos;
    }

    public ComprobanteDto emitir(Pedido venta, ReglasComprobante.Datos datos) {
        if (datos == null) {
            return null;
        }
        Comprobante c = nuevo(venta, datos.tipo(), ReglasComprobante.serie(datos.tipo()));
        c.setClienteDocumento(datos.documento());
        c.setClienteNombre(datos.nombre());
        c.setClienteDireccion(datos.direccion());
        c.setEmitidoEn(venta.getCerradoEn());
        return ComprobanteDto.de(comprobantes.save(c), null, null);
    }

    /** Al anular una venta con boleta o factura queda su nota de crédito. */
    public void anular(Pedido venta) {
        comprobantes.findByRestauranteIdAndPedidoId(venta.getRestauranteId(), venta.getId()).stream()
                .filter(c -> !ReglasComprobante.NOTA_CREDITO.equals(c.getTipo()))
                .findFirst()
                .ifPresent(original -> {
                    Comprobante nota = nuevo(venta, ReglasComprobante.NOTA_CREDITO,
                            ReglasComprobante.serieNota(original.getTipo()));
                    nota.setClienteDocumento(original.getClienteDocumento());
                    nota.setClienteNombre(original.getClienteNombre());
                    nota.setClienteDireccion(original.getClienteDireccion());
                    nota.setEmitidoEn(venta.getAnuladoCobroEn());
                    nota.setAnulaId(original.getId());
                    comprobantes.save(nota);
                });
    }

    private Comprobante nuevo(Pedido venta, String tipo, String serie) {
        Comprobante c = new Comprobante();
        c.setRestauranteId(venta.getRestauranteId());
        c.setPedidoId(venta.getId());
        c.setTipo(tipo);
        c.setSerie(serie);
        c.setNumero(comprobantes.ultimoNumero(venta.getRestauranteId(), serie) + 1);
        c.setTotal(venta.getTotalCobrado());
        return c;
    }

    // ------------------------------------------------------------- para mostrar

    /** La boleta o factura de una venta (null si fue nota de venta). */
    public ComprobanteDto deLaVenta(Long restauranteId, Long pedidoId) {
        return comprobantes.findByRestauranteIdAndPedidoId(restauranteId, pedidoId).stream()
                .filter(c -> !ReglasComprobante.NOTA_CREDITO.equals(c.getTipo()))
                .findFirst()
                .map(c -> ComprobanteDto.de(c, null, null))
                .orElse(null);
    }

    /** Una nota de crédito, con lo que anula y el motivo, y la venta de la que sale. */
    public record Nota(Long pedidoId, ComprobanteDto comprobante) {
    }

    @Transactional(readOnly = true)
    public Nota nota(Long notaId) {
        Long restauranteId = SesionActual.restauranteId();
        Comprobante nota = comprobantes.findByIdAndRestauranteId(notaId, restauranteId)
                .filter(c -> ReglasComprobante.NOTA_CREDITO.equals(c.getTipo()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nota de crédito no encontrada"));
        String anula = comprobantes.findByIdAndRestauranteId(nota.getAnulaId(), restauranteId)
                .map(o -> ReglasComprobante.numero(o.getSerie(), o.getNumero()))
                .orElse(null);
        String motivo = pedidos.findByRestauranteIdAndIdIn(restauranteId, List.of(nota.getPedidoId())).stream()
                .findFirst()
                .map(Pedido::getMotivoAnulacion)
                .orElse(null);
        return new Nota(nota.getPedidoId(), ComprobanteDto.de(nota, anula, motivo));
    }

    /** Todas las ventas del periodo (con su boleta o factura si la tienen) y las notas de crédito. */
    @Transactional(readOnly = true)
    public List<ComprobanteFilaDto> listar(PeriodoInforme periodo) {
        Long restauranteId = SesionActual.restauranteId();
        List<Pedido> ventas = pedidos.ventasDelPeriodo(restauranteId, periodo.inicioUtc(), periodo.finUtc());

        Map<Long, Comprobante> porVenta = comprobantes
                .findByRestauranteIdAndPedidoIdIn(restauranteId, ventas.stream().map(Pedido::getId).toList())
                .stream()
                .filter(c -> !ReglasComprobante.NOTA_CREDITO.equals(c.getTipo()))
                .collect(Collectors.toMap(Comprobante::getPedidoId, Function.identity()));
        Map<Long, Cliente> frecuentes = clientes
                .findByRestauranteIdAndIdIn(sucursales.cuentaClientes(restauranteId),
                        ventas.stream().map(Pedido::getClienteId).filter(Objects::nonNull).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Cliente::getId, Function.identity()));

        List<ComprobanteFilaDto> filas = new ArrayList<>();
        for (Pedido venta : ventas) {
            boolean anulada = Pedido.ANULADO.equals(venta.getEstado());
            Comprobante c = porVenta.get(venta.getId());
            if (c != null) {
                filas.add(fila(c, anulada, null));
                continue;
            }
            Cliente cliente = venta.getClienteId() == null ? null : frecuentes.get(venta.getClienteId());
            filas.add(new ComprobanteFilaDto(venta.getId(), null, ReglasComprobante.NOTA_VENTA,
                    String.format("%06d", venta.getNumeroTicket()), Tiempo.iso(venta.getCerradoEn()),
                    cliente == null ? null : cliente.getDni(),
                    cliente == null ? venta.getContactoNombre() : cliente.getNombre(),
                    venta.getTotalCobrado(), anulada, null));
        }

        List<Comprobante> notas = comprobantes.findByRestauranteIdAndTipoAndEmitidoEnGreaterThanEqualAndEmitidoEnLessThan(
                restauranteId, ReglasComprobante.NOTA_CREDITO, periodo.inicioUtc(), periodo.finUtc());
        Map<Long, Comprobante> anulados = comprobantes
                .findByRestauranteIdAndIdIn(restauranteId, notas.stream().map(Comprobante::getAnulaId).toList())
                .stream()
                .collect(Collectors.toMap(Comprobante::getId, Function.identity()));
        for (Comprobante nota : notas) {
            String anula = Optional.ofNullable(anulados.get(nota.getAnulaId()))
                    .map(o -> ReglasComprobante.numero(o.getSerie(), o.getNumero()))
                    .orElse(null);
            filas.add(fila(nota, false, anula));
        }

        // Lo más nuevo primero (las fechas ISO se ordenan como texto).
        filas.sort(Comparator.comparing(ComprobanteFilaDto::fecha).reversed());
        return filas;
    }

    private static ComprobanteFilaDto fila(Comprobante c, boolean anulado, String anula) {
        boolean nota = ReglasComprobante.NOTA_CREDITO.equals(c.getTipo());
        return new ComprobanteFilaDto(c.getPedidoId(), nota ? c.getId() : null, c.getTipo(),
                ReglasComprobante.numero(c.getSerie(), c.getNumero()), Tiempo.iso(c.getEmitidoEn()),
                c.getClienteDocumento(), c.getClienteNombre(), c.getTotal(), anulado, anula);
    }

    /** Lo último que se puso para ese DNI o RUC (nombre y dirección), o vacío. */
    @Transactional(readOnly = true)
    public Optional<ComprobanteRequest> clientePorDocumento(String documento) {
        return comprobantes
                .findFirstByRestauranteIdAndClienteDocumentoAndClienteNombreNotNullOrderByIdDesc(
                        SesionActual.restauranteId(), documento)
                .map(c -> new ComprobanteRequest(null, c.getClienteDocumento(), c.getClienteNombre(),
                        c.getClienteDireccion()));
    }

    /** El RUC del negocio, o null si todavía no lo puso. */
    @Transactional(readOnly = true)
    public String rucDelNegocio(Long restauranteId) {
        String ruc = negocio.datos(restauranteId).ruc();
        return ruc == null || ruc.isBlank() ? null : ruc;
    }
}
