package com.yuzu.backend.caja;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.pedido.CalculosPedido;
import com.yuzu.backend.pedido.PedidoItem;

/**
 * Las reglas para cobrar por separado una parte de la cuenta (lo que consumió una persona), sin base de datos para
 * poder probarlas solas.
 *
 * Lo elegido se cobra como una venta aparte, con su propio ticket; el resto sigue en la mesa. Un plato del que se
 * cobran solo algunas unidades se parte en dos líneas.
 */
final class ReglasDivision {

    private ReglasDivision() {
    }

    /** De qué plato y cuántas unidades se cobran. */
    record Parte(Long itemId, Integer cantidad) {
    }

    /**
     * Revisa lo elegido contra los platos de la cuenta y devuelve, por plato, cuántas unidades se cobran. Solo se
     * cobra lo que ya se envió a cocina y no está anulado; tiene que quedar algo en la cuenta (si no, es "Cobrar").
     */
    static Map<Long, Integer> validar(List<PedidoItem> platos, List<Parte> elegidas) {
        if (elegidas == null || elegidas.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige al menos un plato para cobrar por separado");
        }
        Map<Long, PedidoItem> porId = new LinkedHashMap<>();
        for (PedidoItem plato : platos) {
            porId.put(plato.getId(), plato);
        }

        Map<Long, Integer> resultado = new LinkedHashMap<>();
        for (Parte parte : elegidas) {
            if (parte == null || parte.itemId() == null || parte.cantidad() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige al menos un plato para cobrar por separado");
            }
            if (resultado.containsKey(parte.itemId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elegiste el mismo plato dos veces");
            }
            PedidoItem plato = porId.get(parte.itemId());
            if (plato == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Uno de los platos ya no está en esta cuenta. Actualiza la cuenta e inténtalo de nuevo.");
            }
            if (PedidoItem.ANULADO.equals(plato.getEstado())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "\"" + plato.getNombre() + "\" está anulado: no se cobra");
            }
            if (PedidoItem.PENDIENTE.equals(plato.getEstado())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "\"" + plato.getNombre() + "\" todavía no se envió a cocina. Envíalo antes de cobrarlo.");
            }
            if (parte.cantidad() < 1 || parte.cantidad() > plato.getCantidad()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "De \"" + plato.getNombre() + "\" puedes cobrar de 1 a " + plato.getCantidad());
            }
            resultado.put(plato.getId(), parte.cantidad());
        }

        boolean todo = platos.stream()
                .filter(p -> !PedidoItem.ANULADO.equals(p.getEstado()))
                .allMatch(p -> resultado.getOrDefault(p.getId(), 0) == p.getCantidad());
        if (todo) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Elegiste toda la cuenta: para eso usa \"Cobrar\".");
        }
        return resultado;
    }

    /**
     * Un descuento en soles a toda la cuenta no se puede repartir sin adivinar cuánto le toca a cada uno. Uno en
     * porcentaje sí: a la parte se le aplica el mismo porcentaje.
     */
    static void exigirDescuentoDeCuentaDivisible(String tipo, BigDecimal valor) {
        if (CalculosPedido.MONTO.equals(tipo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La cuenta tiene un descuento de S/ " + valor.setScale(2, RoundingMode.HALF_UP).toPlainString()
                            + " a toda la cuenta. Para cobrar por separado, cámbialo a porcentaje o quítalo.");
        }
    }

    /** Lo que le toca a una parte de un descuento en soles: lo proporcional a las unidades, redondeado al céntimo. */
    static BigDecimal montoDeLaParte(BigDecimal valor, int unidadesDeLaParte, int unidadesDelPlato) {
        return valor.multiply(BigDecimal.valueOf(unidadesDeLaParte))
                .divide(BigDecimal.valueOf(unidadesDelPlato), 2, RoundingMode.HALF_UP);
    }

    /**
     * Saca unas unidades de un plato a una línea nueva (sin guardar): todo igual (estado de cocina, nota, precio),
     * salvo la cantidad. Al plato original le quedan las demás. Un descuento en porcentaje se queda igual en las dos
     * líneas; uno en soles se reparte en proporción (lo que no llega a un céntimo no se descuenta).
     */
    static PedidoItem partir(PedidoItem original, int unidades) {
        int total = original.getCantidad();
        PedidoItem parte = new PedidoItem();
        parte.setRestauranteId(original.getRestauranteId());
        parte.setPedidoId(original.getPedidoId());
        parte.setProductoId(original.getProductoId());
        parte.setNombre(original.getNombre());
        parte.setPrecioUnitario(original.getPrecioUnitario());
        parte.setCantidad(unidades);
        parte.setNota(original.getNota());
        parte.setOpciones(new ArrayList<>(original.getOpciones()));
        parte.setEstado(original.getEstado());
        parte.setEnviadoEn(original.getEnviadoEn());
        parte.setPasaPorCocina(original.isPasaPorCocina());
        parte.setAreaId(original.getAreaId());
        parte.setListoEn(original.getListoEn());
        parte.setServidoEn(original.getServidoEn());
        parte.setDescuentoTipo(original.getDescuentoTipo());
        parte.setDescuentoValor(original.getDescuentoValor());
        parte.setDescuentoMotivo(original.getDescuentoMotivo());
        parte.setDescuentoPor(original.getDescuentoPor());

        if (CalculosPedido.MONTO.equals(original.getDescuentoTipo()) && original.getDescuentoValor() != null) {
            BigDecimal deLaParte = montoDeLaParte(original.getDescuentoValor(), unidades, total);
            BigDecimal queda = original.getDescuentoValor().subtract(deLaParte);
            ponerMonto(parte, deLaParte);
            ponerMonto(original, queda);
        }
        original.setCantidad(total - unidades);
        return parte;
    }

    /** Deja ese monto como descuento del plato; si no llega a un céntimo, el plato queda sin descuento. */
    private static void ponerMonto(PedidoItem plato, BigDecimal monto) {
        if (monto.signum() > 0) {
            plato.setDescuentoValor(monto);
        } else {
            plato.setDescuentoTipo(null);
            plato.setDescuentoValor(null);
            plato.setDescuentoMotivo(null);
            plato.setDescuentoPor(null);
        }
    }
}
