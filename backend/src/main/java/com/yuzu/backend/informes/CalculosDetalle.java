package com.yuzu.backend.informes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.yuzu.backend.catalogo.ReglasCopiaCarta;
import com.yuzu.backend.config.Tiempo;

/** Las cuentas de los informes de detalle, separadas de la base de datos para poder probarlas solas. */
public final class CalculosDetalle {

    public static final String OK = "OK";
    public static final String SIN_RECETA = "SIN_RECETA";
    public static final String SIN_COSTO = "SIN_COSTO";

    /** Los canales de venta, en el orden en que se muestran. */
    private static final List<String> CANALES = List.of("MESA", "PARA_LLEVAR", "DELIVERY");

    private CalculosDetalle() {
    }

    /** "Mesa 3", "Para llevar N.° 4" o "Delivery N.° 2". */
    public static String lugar(String tipo, Long mesaId, Integer numeroOrden, Map<Long, String> mesas) {
        if ("PARA_LLEVAR".equals(tipo)) {
            return "Para llevar N.° " + numeroOrden;
        }
        if ("DELIVERY".equals(tipo)) {
            return "Delivery N.° " + numeroOrden;
        }
        return mesas.getOrDefault(mesaId, "Mesa");
    }

    // ------------------------------------------------------------------ canal, mozo y propinas

    /** Siempre los tres canales, aunque alguno no haya vendido. */
    public static List<DetalleDtos.Canal> canales(List<FilasDetalle.Cuenta> cuentas) {
        BigDecimal total = sumar(cuentas, FilasDetalle.Cuenta::total);
        return CANALES.stream().map(canal -> {
            List<FilasDetalle.Cuenta> suyas = cuentas.stream().filter(c -> canal.equals(c.tipo())).toList();
            BigDecimal vendido = sumar(suyas, FilasDetalle.Cuenta::total);
            return new DetalleDtos.Canal(canal, suyas.size(), vendido,
                    CalculosInforme.ticketPromedio(vendido, suyas.size()), porcentaje(vendido, total));
        }).toList();
    }

    /** Lo vendido por cada mozo (quien abrió la cuenta), del que más vendió al que menos. */
    public static List<DetalleDtos.Mozo> mozos(String sucursal, List<FilasDetalle.Cuenta> cuentas) {
        return porMozo(cuentas).entrySet().stream().map(e -> {
            List<FilasDetalle.Cuenta> suyas = e.getValue();
            BigDecimal vendido = sumar(suyas, FilasDetalle.Cuenta::total);
            int mesas = (int) suyas.stream().filter(c -> "MESA".equals(c.tipo())).count();
            return new DetalleDtos.Mozo(sucursal, e.getKey(), suyas.size(), mesas, vendido,
                    CalculosInforme.ticketPromedio(vendido, suyas.size()), sumar(suyas, FilasDetalle.Cuenta::propina));
        }).sorted(Comparator.comparing(DetalleDtos.Mozo::total).reversed().thenComparing(DetalleDtos.Mozo::mozo))
                .toList();
    }

    /** Las propinas de cada mozo, solo de quienes recibieron alguna. */
    public static List<DetalleDtos.PropinaMozo> propinasPorMozo(String sucursal, List<FilasDetalle.Cuenta> cuentas) {
        return porMozo(conPropina(cuentas)).entrySet().stream()
                .map(e -> new DetalleDtos.PropinaMozo(sucursal, e.getKey(), e.getValue().size(),
                        sumar(e.getValue(), FilasDetalle.Cuenta::propina)))
                .sorted(Comparator.comparing(DetalleDtos.PropinaMozo::total).reversed())
                .toList();
    }

    public static List<MetodoPagoDto> propinasPorMetodo(List<FilasDetalle.Cuenta> cuentas, List<String> orden) {
        List<MetodoFila> filas = new ArrayList<>();
        for (String metodo : orden) {
            List<FilasDetalle.Cuenta> suyas = conPropina(cuentas).stream()
                    .filter(c -> metodo.equals(c.propinaMetodo())).toList();
            if (!suyas.isEmpty()) {
                filas.add(new MetodoFila(metodo, sumar(suyas, FilasDetalle.Cuenta::propina), (long) suyas.size()));
            }
        }
        return CalculosInforme.porMetodo(filas, orden);
    }

    public static List<DetalleDtos.Propina> detallePropinas(String sucursal, List<FilasDetalle.Cuenta> cuentas,
                                                            Map<Long, String> mesas) {
        return conPropina(cuentas).stream()
                .map(c -> new DetalleDtos.Propina(sucursal, Tiempo.iso(c.cobradoEn()), c.ticket(),
                        lugar(c.tipo(), c.mesaId(), c.numeroOrden(), mesas), c.mozo(), c.propinaMetodo(),
                        dinero(c.propina())))
                .toList();
    }

    private static List<FilasDetalle.Cuenta> conPropina(List<FilasDetalle.Cuenta> cuentas) {
        return cuentas.stream().filter(c -> positivo(c.propina())).toList();
    }

    private static Map<String, List<FilasDetalle.Cuenta>> porMozo(List<FilasDetalle.Cuenta> cuentas) {
        Map<String, List<FilasDetalle.Cuenta>> grupos = new LinkedHashMap<>();
        for (FilasDetalle.Cuenta c : cuentas) {
            grupos.computeIfAbsent(c.mozo(), m -> new ArrayList<>()).add(c);
        }
        return grupos;
    }

    // ------------------------------------------------------------------ descuentos

    /** Las cuentas cobradas que tuvieron descuento, con su motivo y quién lo dio. */
    public static List<DetalleDtos.Descuento> descuentos(String sucursal, List<FilasDetalle.Cuenta> cuentas,
                                                         List<FilasDetalle.PlatoConDescuento> platos,
                                                         Map<Long, String> mesas) {
        Map<Long, List<FilasDetalle.PlatoConDescuento>> porCuenta = new LinkedHashMap<>();
        for (FilasDetalle.PlatoConDescuento p : platos) {
            porCuenta.computeIfAbsent(p.pedidoId(), id -> new ArrayList<>()).add(p);
        }
        List<DetalleDtos.Descuento> resultado = new ArrayList<>();
        for (FilasDetalle.Cuenta c : cuentas) {
            if (!positivo(c.descuento())) {
                continue;
            }
            List<String> motivos = new ArrayList<>();
            Set<String> por = new LinkedHashSet<>();
            if (c.descuentoTipo() != null) {
                String cuanto = "PORCENTAJE".equals(c.descuentoTipo())
                        ? c.descuentoValor().stripTrailingZeros().toPlainString() + " %"
                        : "S/ " + dinero(c.descuentoValor()).toPlainString();
                motivos.add("Cuenta " + cuanto + conMotivo(c.descuentoMotivo()));
                agregar(por, c.descuentoPor());
            }
            for (FilasDetalle.PlatoConDescuento p : porCuenta.getOrDefault(c.id(), List.of())) {
                motivos.add(p.nombre() + conMotivo(p.motivo()));
                agregar(por, p.por());
            }
            if (c.puntosCanjeados() != null && c.puntosCanjeados() > 0) {
                motivos.add("Canje de " + c.puntosCanjeados() + " puntos");
            }
            resultado.add(new DetalleDtos.Descuento(sucursal, Tiempo.iso(c.cobradoEn()), c.ticket(),
                    lugar(c.tipo(), c.mesaId(), c.numeroOrden(), mesas), c.mozo(), dinero(c.descuento()),
                    dinero(c.total()), String.join(" · ", motivos), String.join(", ", por),
                    c.total().signum() == 0));
        }
        return resultado;
    }

    private static String conMotivo(String motivo) {
        return motivo == null || motivo.isBlank() ? "" : ": " + motivo;
    }

    private static void agregar(Set<String> nombres, String nombre) {
        if (nombre != null && !nombre.isBlank()) {
            nombres.add(nombre);
        }
    }

    // ------------------------------------------------------------------ margen

    /**
     * El margen de cada producto vendido: lo que se vendió menos lo que costaron sus insumos según la receta actual y el
     * precio de la última entrada de cada uno. Es una estimación: la venta es antes de los descuentos.
     */
    public static List<DetalleDtos.MargenProducto> margen(List<ProductoFila> vendidos,
                                                          Map<Long, Map<Long, BigDecimal>> recetas,
                                                          Map<Long, BigDecimal> costoPorUnidad) {
        return vendidos.stream().map(p -> {
            Map<Long, BigDecimal> receta = recetas.getOrDefault(p.productoId(), Map.of());
            if (receta.isEmpty()) {
                return sinCalcular(p, SIN_RECETA);
            }
            BigDecimal porPlato = BigDecimal.ZERO;
            for (Map.Entry<Long, BigDecimal> linea : receta.entrySet()) {
                BigDecimal costo = costoPorUnidad.get(linea.getKey());
                if (costo == null) {
                    return sinCalcular(p, SIN_COSTO);
                }
                porPlato = porPlato.add(costo.multiply(linea.getValue()));
            }
            return conCosto(p.nombre(), p.categoria(), p.cantidad(), p.importe(),
                    porPlato.multiply(BigDecimal.valueOf(p.cantidad())));
        }).toList();
    }

    /** Lo que cuesta una unidad de cada insumo, según su última entrada con precio. */
    public static Map<Long, BigDecimal> costoPorUnidad(List<FilasDetalle.Costo> costos) {
        Map<Long, BigDecimal> resultado = new LinkedHashMap<>();
        for (FilasDetalle.Costo c : costos) {
            if (c.cantidad() != null && c.cantidad().signum() > 0 && c.costoTotal() != null) {
                resultado.put(c.insumoId(), c.costoTotal().divide(c.cantidad(), 6, RoundingMode.HALF_UP));
            }
        }
        return resultado;
    }

    /**
     * Junta el margen de varias sucursales por nombre de producto. Si en alguna no se puede calcular, el del grupo
     * tampoco. Sale del que más ganancia deja al que menos; los que no se pueden calcular van al final.
     */
    public static List<DetalleDtos.MargenProducto> juntarMargen(List<DetalleDtos.MargenProducto> productos) {
        Map<String, DetalleDtos.MargenProducto> porNombre = new LinkedHashMap<>();
        for (DetalleDtos.MargenProducto p : productos) {
            porNombre.merge(ReglasCopiaCarta.clave(p.nombre()), p, (a, b) -> {
                long unidades = a.unidades() + b.unidades();
                BigDecimal venta = a.venta().add(b.venta());
                if (OK.equals(a.estado()) && OK.equals(b.estado())) {
                    return conCosto(a.nombre(), a.categoria(), unidades, venta, a.costo().add(b.costo()));
                }
                String estado = SIN_RECETA.equals(a.estado()) || SIN_RECETA.equals(b.estado()) ? SIN_RECETA : SIN_COSTO;
                return new DetalleDtos.MargenProducto(a.nombre(), a.categoria(), unidades, dinero(venta), null, null,
                        null, estado);
            });
        }
        return porNombre.values().stream()
                .sorted(Comparator.comparing(DetalleDtos.MargenProducto::ganancia,
                                Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()))
                        .thenComparing(DetalleDtos.MargenProducto::venta, Comparator.reverseOrder())
                        .thenComparing(DetalleDtos.MargenProducto::nombre, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public static DetalleDtos.Margen resumenMargen(String desde, String hasta,
                                                   List<DetalleDtos.MargenProducto> productos) {
        List<DetalleDtos.MargenProducto> calculados = productos.stream().filter(p -> OK.equals(p.estado())).toList();
        BigDecimal venta = sumar(calculados, DetalleDtos.MargenProducto::venta);
        BigDecimal costo = sumar(calculados, DetalleDtos.MargenProducto::costo);
        BigDecimal ganancia = venta.subtract(costo);
        return new DetalleDtos.Margen(desde, hasta, venta, costo, ganancia, porcentaje(ganancia, venta),
                productos.size() - calculados.size(), productos);
    }

    private static DetalleDtos.MargenProducto conCosto(String nombre, String categoria, long unidades, BigDecimal venta,
                                                       BigDecimal costo) {
        BigDecimal ganancia = dinero(venta).subtract(dinero(costo));
        return new DetalleDtos.MargenProducto(nombre, categoria, unidades, dinero(venta), dinero(costo), ganancia,
                porcentaje(ganancia, venta), OK);
    }

    private static DetalleDtos.MargenProducto sinCalcular(ProductoFila p, String estado) {
        return new DetalleDtos.MargenProducto(p.nombre(), p.categoria(), p.cantidad(), dinero(p.importe()), null, null,
                null, estado);
    }

    // ------------------------------------------------------------------ comunes

    /** parte de total, en %, con un decimal; 0 si no hay total. */
    static BigDecimal porcentaje(BigDecimal parte, BigDecimal total) {
        if (total.signum() == 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        return parte.multiply(BigDecimal.valueOf(100)).divide(total, 1, RoundingMode.HALF_UP);
    }

    static <T> BigDecimal sumar(List<T> lista, Function<T, BigDecimal> valor) {
        BigDecimal suma = BigDecimal.ZERO;
        for (T t : lista) {
            BigDecimal v = valor.apply(t);
            if (v != null) {
                suma = suma.add(v);
            }
        }
        return dinero(suma);
    }

    static boolean positivo(BigDecimal valor) {
        return valor != null && valor.signum() > 0;
    }

    static BigDecimal dinero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO.setScale(2) : valor.setScale(2, RoundingMode.HALF_UP);
    }
}
