package com.yuzu.backend.cliente;

import java.math.BigDecimal;
import java.util.List;

/**
 * Todo lo de un cliente: sus datos, cuánto gasta en promedio, sus últimas visitas, sus platos favoritos y sus últimos
 * movimientos de puntos.
 */
public record ClienteDetalleDto(
        ClienteDto cliente,
        BigDecimal ticketPromedio,
        List<VisitaDto> visitas,
        List<FavoritoDto> favoritos,
        List<MovimientoPuntosDto> movimientos) {

    /**
     * Una venta cobrada al cliente. fecha en formato 2026-11-18T07:05:12Z (hora UTC). sucursal: en cuál, si el
     * restaurante tiene varias (los clientes se comparten entre sucursales); si no, null.
     */
    public record VisitaDto(Long pedidoId, Integer ticket, String fecha, String mesa, BigDecimal total,
                            int puntosGanados, int puntosCanjeados, String sucursal) {
    }

    /** Un plato que pide seguido, con cuántas unidades lleva en total. */
    public record FavoritoDto(String nombre, long cantidad) {
    }

    /** Un cambio en sus puntos, con el saldo que quedó. creadoEn en formato 2026-11-18T07:05:12Z (hora UTC). */
    public record MovimientoPuntosDto(Long id, String tipo, int puntos, int saldo, Integer ticket, String motivo,
                                      String registradoPor, String creadoEn, String sucursal) {
    }
}
