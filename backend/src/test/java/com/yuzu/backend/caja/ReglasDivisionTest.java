package com.yuzu.backend.caja;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.pedido.CalculosPedido;
import com.yuzu.backend.pedido.PedidoItem;

class ReglasDivisionTest {

    private static PedidoItem plato(long id, String nombre, String precio, int cantidad, String estado) {
        PedidoItem p = new PedidoItem();
        p.setId(id);
        p.setRestauranteId(1L);
        p.setPedidoId(5L);
        p.setProductoId(100 + id);
        p.setNombre(nombre);
        p.setPrecioUnitario(new BigDecimal(precio));
        p.setCantidad(cantidad);
        p.setEstado(estado);
        return p;
    }

    private static List<PedidoItem> cuenta() {
        return List.of(
                plato(1, "Lomo saltado", "30.00", 2, PedidoItem.SERVIDO),
                plato(2, "Ceviche", "35.50", 1, PedidoItem.ENVIADO),
                plato(3, "Chicha", "12.00", 1, PedidoItem.ANULADO));
    }

    private static ResponseStatusException falla(List<ReglasDivision.Parte> elegidas) {
        return assertThrows(ResponseStatusException.class, () -> ReglasDivision.validar(cuenta(), elegidas));
    }

    // --------------------------------------------------------------- validar

    @Test
    void devuelveLasUnidadesElegidasDeCadaPlato() {
        Map<Long, Integer> r = ReglasDivision.validar(cuenta(), List.of(new ReglasDivision.Parte(1L, 1)));
        assertThat(r).containsExactly(Map.entry(1L, 1));
    }

    @Test
    void hayQueElegirAlgo() {
        assertThat(falla(List.of()).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(falla(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void noSePuedeElegirTodaLaCuenta() {
        // Lo anulado no cuenta: con el lomo entero y el ceviche ya es toda la cuenta.
        ResponseStatusException ex = falla(List.of(new ReglasDivision.Parte(1L, 2), new ReglasDivision.Parte(2L, 1)));
        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getReason()).contains("Cobrar");
    }

    @Test
    void noSeCobraLoAnuladoNiLoPendiente() {
        assertThat(falla(List.of(new ReglasDivision.Parte(3L, 1))).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        List<PedidoItem> conPendiente = List.of(
                plato(1, "Lomo saltado", "30.00", 2, PedidoItem.SERVIDO),
                plato(4, "Postre", "10.00", 1, PedidoItem.PENDIENTE));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ReglasDivision.validar(conPendiente, List.of(new ReglasDivision.Parte(4L, 1))));
        assertThat(ex.getReason()).contains("no se envió a cocina");
    }

    @Test
    void laCantidadVaDeUnoALoPedido() {
        falla(List.of(new ReglasDivision.Parte(1L, 0)));
        falla(List.of(new ReglasDivision.Parte(1L, 3)));
    }

    @Test
    void unPlatoQueNoEstaEnLaCuentaResponde404() {
        assertThat(falla(List.of(new ReglasDivision.Parte(99L, 1))).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void noSeRepiteUnPlato() {
        falla(List.of(new ReglasDivision.Parte(1L, 1), new ReglasDivision.Parte(1L, 1)));
    }

    @Test
    void siQuedaUnPlatoPendienteNoEsTodaLaCuenta() {
        List<PedidoItem> conPendiente = List.of(
                plato(1, "Lomo saltado", "30.00", 2, PedidoItem.SERVIDO),
                plato(4, "Postre", "10.00", 1, PedidoItem.PENDIENTE));
        assertDoesNotThrow(() -> ReglasDivision.validar(conPendiente, List.of(new ReglasDivision.Parte(1L, 2))));
    }

    // ------------------------------------------------------ descuento de cuenta

    @Test
    void unDescuentoEnSolesATodaLaCuentaNoSeReparte() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ReglasDivision.exigirDescuentoDeCuentaDivisible(CalculosPedido.MONTO, new BigDecimal("5")));
        assertThat(ex.getReason()).contains("5.00").contains("porcentaje");
        assertDoesNotThrow(() -> ReglasDivision.exigirDescuentoDeCuentaDivisible(CalculosPedido.PORCENTAJE,
                new BigDecimal("10")));
        assertDoesNotThrow(() -> ReglasDivision.exigirDescuentoDeCuentaDivisible(null, null));
    }

    // ---------------------------------------------------------------- partir

    @Test
    void partirSacaLasUnidadesYCopiaTodoLoDemas() {
        PedidoItem lomo = plato(1, "Lomo saltado", "30.00", 3, PedidoItem.LISTO);
        lomo.setNota("Sin cebolla");

        PedidoItem parte = ReglasDivision.partir(lomo, 1);

        assertThat(parte.getId()).isNull();
        assertThat(parte.getCantidad()).isEqualTo(1);
        assertThat(lomo.getCantidad()).isEqualTo(2);
        assertThat(parte.getEstado()).isEqualTo(PedidoItem.LISTO);
        assertThat(parte.getNota()).isEqualTo("Sin cebolla");
        assertThat(parte.getPrecioUnitario()).isEqualByComparingTo("30.00");
        assertThat(parte.getProductoId()).isEqualTo(lomo.getProductoId());
    }

    @Test
    void unDescuentoEnPorcentajeSeQuedaIgualEnLasDosLineas() {
        PedidoItem lomo = plato(1, "Lomo saltado", "30.00", 2, PedidoItem.SERVIDO);
        lomo.setDescuentoTipo(CalculosPedido.PORCENTAJE);
        lomo.setDescuentoValor(new BigDecimal("10"));

        PedidoItem parte = ReglasDivision.partir(lomo, 1);

        assertThat(parte.getDescuentoTipo()).isEqualTo(CalculosPedido.PORCENTAJE);
        assertThat(parte.getDescuentoValor()).isEqualByComparingTo("10");
        assertThat(lomo.getDescuentoValor()).isEqualByComparingTo("10");
        assertThat(CalculosPedido.descuentoItem(parte)).isEqualByComparingTo("3.00");
        assertThat(CalculosPedido.descuentoItem(lomo)).isEqualByComparingTo("3.00");
    }

    @Test
    void unDescuentoEnSolesSeRepartePorUnidadesSinPerderCentimos() {
        // 10 soles en 3 unidades: a 1 unidad le tocan 3.33 y a las otras 2, 6.67. Suman 10.00.
        PedidoItem lomo = plato(1, "Lomo saltado", "30.00", 3, PedidoItem.SERVIDO);
        lomo.setDescuentoTipo(CalculosPedido.MONTO);
        lomo.setDescuentoValor(new BigDecimal("10.00"));

        PedidoItem parte = ReglasDivision.partir(lomo, 1);

        assertThat(parte.getDescuentoValor()).isEqualByComparingTo("3.33");
        assertThat(lomo.getDescuentoValor()).isEqualByComparingTo("6.67");
        assertThat(parte.getDescuentoValor().add(lomo.getDescuentoValor())).isEqualByComparingTo("10.00");
    }

    @Test
    void siAUnaLineaNoLeTocaNiUnCentimoQuedaSinDescuento() {
        PedidoItem pan = plato(1, "Pan", "1.00", 3, PedidoItem.SERVIDO);
        pan.setDescuentoTipo(CalculosPedido.MONTO);
        pan.setDescuentoValor(new BigDecimal("0.01"));

        PedidoItem parte = ReglasDivision.partir(pan, 1);

        assertThat(parte.getDescuentoTipo()).isNull();
        assertThat(parte.getDescuentoValor()).isNull();
        assertThat(pan.getDescuentoValor()).isEqualByComparingTo("0.01");
    }
}
