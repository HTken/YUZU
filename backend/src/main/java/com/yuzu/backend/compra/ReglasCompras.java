package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.negocio.ReglasNegocio;

/** Las reglas de proveedores, compras y pagos, sin base de datos para poder probarlas solas. */
final class ReglasCompras {

    static final String FACTURA = "FACTURA";
    static final String BOLETA = "BOLETA";
    static final String GUIA = "GUIA";
    static final String NOTA_VENTA = "NOTA_VENTA";
    static final String NINGUNO = "NINGUNO";
    static final List<String> COMPROBANTES = List.of(FACTURA, BOLETA, NOTA_VENTA, GUIA, NINGUNO);

    /** Cómo se trató el IGV del comprobante. */
    static final String IGV_INCLUIDO = "INCLUIDO";
    static final String IGV_SUMADO = "SUMADO";
    static final String IGV_EXONERADO = "EXONERADO";
    static final BigDecimal IGV = new BigDecimal("0.18");

    static final String CONTADO = "CONTADO";
    static final String CREDITO = "CREDITO";

    static final String EFECTIVO = "EFECTIVO";
    static final List<String> METODOS = List.of(EFECTIVO, "TRANSFERENCIA", "YAPE", "PLIN", "TARJETA");

    static final String REGISTRADA = "REGISTRADA";
    static final String ANULADA = "ANULADA";

    /** Estado del pago de una compra (se calcula, no se guarda). */
    static final String POR_PAGAR = "POR_PAGAR";
    static final String VENCIDA = "VENCIDA";
    static final String PAGADA = "PAGADA";

    static final int MAXIMO_LINEAS = 50;
    static final int DIAS_ATRAS_MAXIMO = 366;
    static final int DIAS_CREDITO_MAXIMO = 365;
    static final BigDecimal MONTO_MAXIMO = new BigDecimal("99999999.99");
    static final int CONCEPTO_CAJA_MAXIMO = 120;

    private static final Pattern NUMERO = Pattern.compile("[A-Z0-9][A-Z0-9 /.-]{0,29}");
    private static final Pattern CORREO = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Pattern TELEFONO = Pattern.compile("[0-9+()\\-./ ]{6,20}");

    private ReglasCompras() {
    }

    // ---------------------------------------------------------------- proveedor

    record DatosProveedor(String nombre, String ruc, String contacto, String telefono, String correo, String direccion,
                          Integer diasCredito, String notas) {
    }

    static DatosProveedor proveedor(String nombre, String ruc, String contacto, String telefono, String correo,
                                    String direccion, Integer diasCredito, String notas) {
        String nombreLimpio = limpiar(nombre);
        if (nombreLimpio == null || nombreLimpio.length() < 2) {
            throw malo("Escribe el nombre del proveedor");
        }
        exigirLargo(nombreLimpio, 120, "El nombre");
        String telefonoLimpio = limpiar(telefono);
        if (telefonoLimpio != null && !TELEFONO.matcher(telefonoLimpio).matches()) {
            throw malo("El teléfono solo puede tener números (de 6 a 20 caracteres)");
        }
        String correoLimpio = limpiar(correo);
        if (correoLimpio != null && (correoLimpio.length() > 150 || !CORREO.matcher(correoLimpio).matches())) {
            throw malo("El correo no es válido (por ejemplo: ventas@proveedor.com)");
        }
        if (diasCredito != null && (diasCredito < 0 || diasCredito > DIAS_CREDITO_MAXIMO)) {
            throw malo("Los días de crédito van de 0 a " + DIAS_CREDITO_MAXIMO);
        }
        return new DatosProveedor(nombreLimpio, ReglasNegocio.ruc(ruc),
                exigirLargo(limpiar(contacto), 100, "El contacto"), telefonoLimpio, correoLimpio,
                exigirLargo(limpiar(direccion), 200, "La dirección"), diasCredito,
                exigirLargo(limpiar(notas), 300, "Las notas"));
    }

    // ------------------------------------------------------------------- compra

    record Comprobante(String tipo, String numero) {
    }

    /** El tipo de comprobante y su número (obligatorio, salvo "sin comprobante"). */
    static Comprobante comprobante(String tipo, String numero) {
        String t = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!COMPROBANTES.contains(t)) {
            throw malo("Elige el comprobante: factura, boleta, guía, nota de venta o sin comprobante");
        }
        if (NINGUNO.equals(t)) {
            return new Comprobante(t, null);
        }
        String n = numero == null ? "" : numero.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        if (n.isEmpty()) {
            throw malo("Escribe el número de la " + nombreComprobante(t).toLowerCase(Locale.ROOT)
                    + " (por ejemplo: F001-123)");
        }
        if (!NUMERO.matcher(n).matches()) {
            throw malo("El número del comprobante solo puede tener letras, números y guiones (hasta 30)");
        }
        return new Comprobante(t, n);
    }

    /** El día de la compra: no puede ser futuro ni de hace más de un año. */
    static LocalDate fecha(LocalDate fecha, LocalDate hoy) {
        if (fecha == null) {
            throw malo("Indica el día de la compra");
        }
        if (fecha.isAfter(hoy)) {
            throw malo("La fecha de la compra no puede ser futura");
        }
        if (fecha.isBefore(hoy.minusDays(DIAS_ATRAS_MAXIMO))) {
            throw malo("La compra es de hace más de un año: revisa la fecha");
        }
        return fecha;
    }

    /** CONTADO no lleva vencimiento; CRÉDITO sí, desde el día de la compra hasta un año después. */
    static LocalDate vencimiento(String condicion, LocalDate venceEn, LocalDate fecha) {
        if (CONTADO.equals(condicion)) {
            return null;
        }
        if (!CREDITO.equals(condicion)) {
            throw malo("Elige si la compra es al contado o a crédito");
        }
        if (venceEn == null) {
            throw malo("Indica hasta cuándo hay que pagar la compra a crédito");
        }
        if (venceEn.isBefore(fecha)) {
            throw malo("El vencimiento no puede ser antes del día de la compra");
        }
        if (venceEn.isAfter(fecha.plusDays(DIAS_CREDITO_MAXIMO))) {
            throw malo("El vencimiento no puede ser más de un año después de la compra");
        }
        return venceEn;
    }

    static String condicion(String texto) {
        String c = texto == null ? "" : texto.trim().toUpperCase(Locale.ROOT);
        if (!CONTADO.equals(c) && !CREDITO.equals(c)) {
            throw malo("Elige si la compra es al contado o a crédito");
        }
        return c;
    }

    record Linea(Long insumoId, BigDecimal cantidad, BigDecimal costoTotal) {
    }

    /** Las líneas de la compra: de 1 a 50, sin repetir insumo, con cantidad y lo que costó cada una. */
    static List<Linea> lineas(List<Linea> lineas) {
        if (lineas == null || lineas.isEmpty()) {
            throw malo("Agrega al menos un insumo a la compra");
        }
        if (lineas.size() > MAXIMO_LINEAS) {
            throw malo("Una compra puede tener hasta " + MAXIMO_LINEAS + " insumos");
        }
        Set<Long> vistos = new HashSet<>();
        List<Linea> limpias = lineas.stream().map(l -> {
            if (l == null || l.insumoId() == null) {
                throw malo("Elige el insumo de cada línea");
            }
            if (!vistos.add(l.insumoId())) {
                throw malo("Un insumo está dos veces en la compra: suma sus cantidades en una sola línea");
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                throw malo("La cantidad de cada insumo debe ser mayor a 0");
            }
            return new Linea(l.insumoId(), l.cantidad(), monto(l.costoTotal(), "El costo de cada insumo", true));
        }).toList();
        if (total(limpias).signum() <= 0) {
            throw malo("El total de la compra debe ser mayor a S/ 0.00");
        }
        return limpias;
    }

    static BigDecimal total(List<Linea> lineas) {
        return lineas.stream().map(Linea::costoTotal).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Las cifras de una compra: total = subtotal − descuento (+ IGV si se suma). igv es el que va dentro o encima. */
    record Totales(BigDecimal subtotal, BigDecimal descuento, BigDecimal igv, BigDecimal total) {
    }

    /** null = sin dato (compras de antes, o un cliente que no lo manda): se trata como que no hay que sumar nada. */
    static String igvModo(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String m = texto.trim().toUpperCase(Locale.ROOT);
        if (!IGV_INCLUIDO.equals(m) && !IGV_SUMADO.equals(m) && !IGV_EXONERADO.equals(m)) {
            throw malo("Elige cómo va el IGV: incluido, sumado o exonerada");
        }
        return m;
    }

    static Totales totales(BigDecimal subtotal, BigDecimal descuento, String igvModo) {
        BigDecimal rebaja = descuento == null ? BigDecimal.ZERO : monto(descuento, "El descuento", true);
        if (rebaja.compareTo(subtotal) >= 0) {
            throw malo("El descuento no puede ser igual o mayor que el subtotal (S/ " + texto(subtotal) + ")");
        }
        BigDecimal base = subtotal.subtract(rebaja);
        BigDecimal total = base;
        BigDecimal igv = BigDecimal.ZERO;
        if (IGV_SUMADO.equals(igvModo)) {
            igv = base.multiply(IGV).setScale(2, RoundingMode.HALF_UP);
            total = base.add(igv);
        } else if (IGV_INCLUIDO.equals(igvModo)) {
            igv = total.subtract(total.divide(BigDecimal.ONE.add(IGV), 2, RoundingMode.HALF_UP));
        }
        if (total.compareTo(MONTO_MAXIMO) > 0) {
            throw malo("El total de la compra es demasiado grande: revisa los importes");
        }
        return new Totales(subtotal.setScale(2, RoundingMode.HALF_UP), rebaja.setScale(2, RoundingMode.HALF_UP),
                igv.setScale(2, RoundingMode.HALF_UP), total.setScale(2, RoundingMode.HALF_UP));
    }

    /**
     * Reparte el total entre las líneas según su importe: lo que de verdad costó cada insumo (con el descuento y el IGV
     * sumado ya aplicados), que es lo que va al inventario. La suma da exactamente el total.
     */
    static List<BigDecimal> repartir(List<BigDecimal> importes, BigDecimal total) {
        BigDecimal suma = importes.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> costos = new ArrayList<>(importes.size());
        BigDecimal acumulado = BigDecimal.ZERO;
        BigDecimal antes = BigDecimal.ZERO;
        for (BigDecimal importe : importes) {
            acumulado = acumulado.add(importe);
            // Se redondea lo acumulado y se resta lo ya repartido: así no se pierde ni sobra un céntimo.
            BigDecimal hasta = suma.signum() == 0 ? BigDecimal.ZERO
                    : total.multiply(acumulado).divide(suma, 2, RoundingMode.HALF_UP);
            costos.add(hasta.subtract(antes));
            antes = hasta;
        }
        return costos;
    }

    /** El rubro del proveedor, opcional. */
    static String rubro(String texto) {
        return exigirLargo(limpiar(texto), 80, "El rubro");
    }

    /** Lo que costó cada unidad (kg, litro, unidad...) para comparar precios entre compras. */
    static BigDecimal costoUnitario(BigDecimal costoTotal, BigDecimal cantidad) {
        if (cantidad == null || cantidad.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return costoTotal.divide(cantidad, 4, RoundingMode.HALF_UP);
    }

    // -------------------------------------------------------------------- pagos

    static String metodo(String texto) {
        String m = texto == null ? "" : texto.trim().toUpperCase(Locale.ROOT);
        if (!METODOS.contains(m)) {
            throw malo("Elige cómo se pagó: efectivo, transferencia, Yape, Plin o tarjeta");
        }
        return m;
    }

    /** Un pago (abono): mayor a 0 y no más de lo que falta. Solo un pago en efectivo puede salir de la caja. */
    static BigDecimal pago(BigDecimal monto, String metodo, boolean deCaja, BigDecimal saldo) {
        BigDecimal m = monto(monto, "El monto del pago", false);
        if (saldo.signum() <= 0) {
            throw conflicto("Esta compra ya está pagada");
        }
        if (m.compareTo(saldo) > 0) {
            throw malo("El pago (S/ " + texto(m) + ") es más de lo que falta pagar de esta compra (S/ " + texto(saldo)
                    + ")");
        }
        if (deCaja && !EFECTIVO.equals(metodo)) {
            throw malo("Solo un pago en efectivo puede salir de la caja");
        }
        return m;
    }

    /** POR_PAGAR, VENCIDA (tiene saldo y ya pasó su vencimiento), PAGADA o ANULADA. */
    static String estadoPago(String estado, BigDecimal total, BigDecimal pagado, LocalDate venceEn, LocalDate hoy) {
        if (ANULADA.equals(estado)) {
            return ANULADA;
        }
        if (pagado.compareTo(total) >= 0) {
            return PAGADA;
        }
        return venceEn != null && venceEn.isBefore(hoy) ? VENCIDA : POR_PAGAR;
    }

    /** Cuántos días faltan para el vencimiento (negativo si ya venció); null si no tiene. */
    static Long diasParaVencer(LocalDate venceEn, LocalDate hoy) {
        return venceEn == null ? null : ChronoUnit.DAYS.between(hoy, venceEn);
    }

    static String motivo(String texto) {
        String m = limpiar(texto);
        if (m == null || m.length() < 3) {
            throw malo("Escribe por qué se anula (por ejemplo: se registró dos veces)");
        }
        return exigirLargo(m, 200, "El motivo");
    }

    // -------------------------------------------------------------------- textos

    static String nombreComprobante(String tipo) {
        return switch (tipo) {
            case FACTURA -> "Factura";
            case BOLETA -> "Boleta";
            case NOTA_VENTA -> "Nota de venta";
            case GUIA -> "Guía";
            default -> "Sin comprobante";
        };
    }

    /** "Factura F001-123" o "Sin comprobante". */
    static String textoComprobante(String tipo, String numero) {
        return numero == null ? nombreComprobante(tipo) : nombreComprobante(tipo) + " " + numero;
    }

    /** Lo que queda escrito en la caja: "Pago a Distribuidora Norte (Factura F001-123)", hasta 120 letras. */
    static String conceptoCaja(String prefijo, String proveedor, String comprobante) {
        String texto = prefijo + " " + proveedor + " (" + comprobante + ")";
        return texto.length() <= CONCEPTO_CAJA_MAXIMO ? texto : texto.substring(0, CONCEPTO_CAJA_MAXIMO - 1) + "…";
    }

    static String texto(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    // -------------------------------------------------------------------- ayudas

    private static BigDecimal monto(BigDecimal valor, String etiqueta, boolean ceroValido) {
        if (valor == null) {
            throw malo(etiqueta + " es obligatorio");
        }
        BigDecimal m = valor.setScale(2, RoundingMode.HALF_UP);
        if (m.signum() < 0 || (!ceroValido && m.signum() == 0)) {
            throw malo(etiqueta + " debe ser mayor a S/ 0.00");
        }
        if (m.compareTo(MONTO_MAXIMO) > 0) {
            throw malo(etiqueta + " es demasiado grande");
        }
        return m;
    }

    private static String limpiar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }

    private static String exigirLargo(String texto, int maximo, String etiqueta) {
        if (texto != null && texto.length() > maximo) {
            throw malo(etiqueta + " puede tener hasta " + maximo + " letras");
        }
        return texto;
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    private static ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }
}
