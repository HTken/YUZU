package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Las reglas de los documentos impresos y de las áreas (sin base de datos, para poder probarlas solas). */
public final class ReglasImpresion {

    public static final String COMANDA = "COMANDA";
    public static final String PRECUENTA = "PRECUENTA";
    public static final String TICKET = "TICKET";
    /** El aviso en papel de que se anuló un plato. Sale con el formato de la comanda. */
    public static final String ANULACION = "ANULACION";

    public static final List<String> DOCUMENTOS = List.of(COMANDA, PRECUENTA, TICKET);
    public static final List<String> LETRAS = List.of("NORMAL", "GRANDE", "MUY_GRANDE");

    /** Los datos que se pueden mostrar u ocultar en cada documento. */
    static final Map<String, List<String>> CAMPOS = Map.of(
            COMANDA, List.of("NOMBRE_LOCAL", "NUMERO", "SALON", "MOZO", "HORA", "CLIENTE", "TELEFONO", "DIRECCION",
                    "OBSERVACION", "CATEGORIAS", "NOTAS", "OPCIONES", "PRECIO_OPCIONES", "PRECIO_UNITARIO", "TOTAL",
                    "LINEAS_CABECERA",
                    "LINEAS_FINAL"),
            PRECUENTA, List.of("LOGO", "NOMBRE_COMERCIAL", "RAZON_SOCIAL", "RUC", "DIRECCION", "TELEFONO", "HORA",
                    "ATENCION", "MOZO", "CLIENTE", "CLIENTE_DNI", "CLIENTE_TELEFONO", "CLIENTE_DIRECCION",
                    "CLIENTE_REFERENCIA", "NOTAS", "OPCIONES", "PRECIO_OPCIONES", "PRECIO_UNITARIO", "EN_LETRAS",
                    "LINEAS"),
            TICKET, List.of("LOGO", "NOMBRE_COMERCIAL", "RAZON_SOCIAL", "RUC", "DIRECCION", "TELEFONO", "HORA",
                    "ATENCION", "MOZO", "CAJERO", "CLIENTE", "CLIENTE_DNI", "CLIENTE_TELEFONO", "CLIENTE_DIRECCION",
                    "CLIENTE_REFERENCIA", "NOTAS", "OPCIONES", "PRECIO_OPCIONES", "PRECIO_UNITARIO", "EN_LETRAS",
                    "PUNTOS", "LINEAS"));

    /** Las secciones de cada documento; cada una puede ir grande (_GRANDE) o en negrita (_NEGRITA). */
    static final Map<String, List<String>> SECCIONES = Map.of(
            COMANDA, List.of("CABECERA", "DATOS", "PRODUCTOS", "NOTAS"),
            PRECUENTA, List.of("NOMBRE", "DATOS", "PRODUCTOS", "TOTAL"),
            TICKET, List.of("NOMBRE", "DATOS", "PRODUCTOS", "TOTAL"));

    static final int IGV_MAXIMO = 25;

    static final int MAX_COPIAS = 3;
    static final int TITULO_MAXIMO = 40;
    static final int MENSAJE_MAXIMO = 120;
    /** Sin contar la Cocina. */
    static final int MAX_AREAS = 6;
    static final int AREA_MAXIMO = 30;
    public static final String COCINA = "Cocina";

    private ReglasImpresion() {
    }

    static String documento(String valor) {
        if (valor == null || !DOCUMENTOS.contains(valor)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ese documento no existe");
        }
        return valor;
    }

    static String letra(String valor) {
        if (valor == null || !LETRAS.contains(valor)) {
            throw malo("Elige el tamaño de letra: normal, grande o muy grande");
        }
        return valor;
    }

    static int copias(Integer valor) {
        if (valor == null || valor < 1 || valor > MAX_COPIAS) {
            throw malo("Las copias van de 1 a " + MAX_COPIAS);
        }
        return valor;
    }

    static int ancho(Integer valor) {
        if (valor == null || (valor != 58 && valor != 80)) {
            throw malo("El ancho del papel debe ser 58 u 80 mm");
        }
        return valor;
    }

    /** El texto sin espacios en los bordes; null si queda vacío. */
    static String texto(String valor, int maximo, String nombre) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.strip();
        if (limpio.length() > maximo) {
            throw malo(nombre + " no puede pasar de " + maximo + " caracteres");
        }
        return limpio;
    }

    /** Los datos ocultos, sin repetidos ni nombres que ese documento no tenga, en el orden de siempre. */
    static List<String> ocultos(String documento, List<String> pedidos) {
        if (pedidos == null) {
            return List.of();
        }
        return CAMPOS.get(documento).stream().filter(pedidos::contains).toList();
    }

    /** Los estilos, sin repetidos ni nombres que ese documento no tenga, en el orden de siempre. */
    static List<String> estilos(String documento, List<String> pedidos) {
        return SECCIONES.get(documento).stream()
                .flatMap(seccion -> java.util.stream.Stream.of(seccion + "_GRANDE", seccion + "_NEGRITA"))
                .filter(pedidos::contains)
                .toList();
    }

    /** El porcentaje de IGV a desglosar: null o 0 = no se muestra. Con un decimal como mucho (10.5). */
    static BigDecimal igv(BigDecimal valor) {
        if (valor == null || valor.signum() == 0) {
            return null;
        }
        if (valor.signum() < 0 || valor.compareTo(BigDecimal.valueOf(IGV_MAXIMO)) > 0
                || valor.stripTrailingZeros().scale() > 1) {
            throw malo("El IGV va de 0 a " + IGV_MAXIMO + " %, con un decimal como mucho (por ejemplo 18 o 10.5)");
        }
        return valor.setScale(1);
    }

    /** El nombre de un área nueva o renombrada. "Cocina" ya existe siempre. */
    static String nombreArea(String valor) {
        String nombre = texto(valor, AREA_MAXIMO, "El nombre del área");
        if (nombre == null) {
            throw malo("Escribe el nombre del área, por ejemplo Bar");
        }
        nombre = nombre.replaceAll("\\s+", " ");
        if (nombre.equalsIgnoreCase(COCINA)) {
            throw malo("La Cocina ya existe. Escribe otro nombre, por ejemplo Bar o Parrilla");
        }
        return nombre;
    }

    /**
     * La precuenta sale de lo que ya se pidió: tiene que haberse enviado al menos una comanda y no quedar nada sin
     * enviar (el cliente vería un total que no es el final).
     */
    public static void exigirPrecuenta(boolean hayEnviados, boolean hayPendientes) {
        if (!hayEnviados) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Primero envía la comanda: la precuenta sale de lo que ya se pidió.");
        }
        if (hayPendientes) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay productos sin enviar. Envíalos o quítalos antes de sacar la precuenta.");
        }
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
