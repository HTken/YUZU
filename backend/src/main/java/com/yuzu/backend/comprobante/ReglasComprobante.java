package com.yuzu.backend.comprobante;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Qué datos lleva cada comprobante y cómo se numera. */
public final class ReglasComprobante {

    public static final String NOTA_VENTA = "NOTA_VENTA";
    public static final String BOLETA = "BOLETA";
    public static final String FACTURA = "FACTURA";
    public static final String NOTA_CREDITO = "NOTA_CREDITO";

    /** Una boleta por más de este monto tiene que decir quién compró (regla de SUNAT). */
    private static final BigDecimal BOLETA_CON_DNI = new BigDecimal("700.00");

    private static final Set<String> INICIOS_RUC = Set.of("10", "15", "16", "17", "20");
    private static final int[] PESOS_RUC = { 5, 4, 3, 2, 7, 6, 5, 4, 3, 2 };

    private ReglasComprobante() {
    }

    /** Los datos ya revisados y limpios de una boleta o factura. */
    public record Datos(String tipo, String documento, String nombre, String direccion) {
    }

    /** null si es nota de venta; si no, los datos de la boleta o factura, o un error que dice qué falta. */
    public static Datos validar(ComprobanteRequest pedido, BigDecimal total) {
        String tipo = pedido == null || pedido.tipo() == null || pedido.tipo().isBlank()
                ? NOTA_VENTA : pedido.tipo().trim().toUpperCase(Locale.ROOT);
        if (NOTA_VENTA.equals(tipo)) {
            return null;
        }
        if (!BOLETA.equals(tipo) && !FACTURA.equals(tipo)) {
            throw malo("El tipo de comprobante no es válido");
        }
        if (total.signum() <= 0) {
            throw malo("Una cortesía en S/ 0 no lleva boleta ni factura: elige Nota de venta");
        }
        String documento = limpio(pedido.documento());
        String nombre = limpio(pedido.nombre());
        String direccion = limpio(pedido.direccion());

        if (FACTURA.equals(tipo)) {
            if (documento == null || !esRuc(documento)) {
                throw malo("Revisa el RUC del cliente: son 11 números");
            }
            if (nombre == null) {
                throw malo("Escribe la razón social del cliente");
            }
        } else {
            if (documento != null && !documento.matches("\\d{8}")) {
                throw malo("El DNI tiene 8 números");
            }
            if (total.compareTo(BOLETA_CON_DNI) > 0 && (documento == null || nombre == null)) {
                throw malo("Una boleta de más de S/ 700 necesita el DNI y el nombre del cliente");
            }
        }
        return new Datos(tipo, documento, nombre, direccion);
    }

    /** 11 números, con un inicio válido y el último que cuadra con los demás (dígito verificador). */
    static boolean esRuc(String ruc) {
        if (!ruc.matches("\\d{11}") || !INICIOS_RUC.contains(ruc.substring(0, 2))) {
            return false;
        }
        int suma = 0;
        for (int i = 0; i < PESOS_RUC.length; i++) {
            suma += (ruc.charAt(i) - '0') * PESOS_RUC[i];
        }
        return (11 - suma % 11) % 10 == ruc.charAt(10) - '0';
    }

    public static String serie(String tipo) {
        return BOLETA.equals(tipo) ? "B001" : "F001";
    }

    /** La serie de la nota de crédito que anula una boleta (BC01) o una factura (FC01). */
    public static String serieNota(String tipoAnulado) {
        return BOLETA.equals(tipoAnulado) ? "BC01" : "FC01";
    }

    /** "B001-00000012". */
    public static String numero(String serie, int numero) {
        return serie + "-" + String.format("%08d", numero);
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
