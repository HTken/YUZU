package com.yuzu.backend.plan;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas de los planes de YUZU (lo que se edita desde la consola): datos válidos, el código interno y qué
 * restaurantes quedan por encima de un límite nuevo. Lógica pura, sin base de datos.
 */
public final class ReglasPlanes {

    public static final BigDecimal PRECIO_MINIMO = new BigDecimal("5.00");
    public static final BigDecimal PRECIO_MAXIMO = new BigDecimal("10000.00");
    public static final int LIMITE_MAXIMO = 10_000;
    static final int NOMBRE_MAXIMO = 40;
    static final int CODIGO_MAXIMO = 20;

    private ReglasPlanes() {
    }

    /** Lo que se puede editar de un plan, ya limpio. */
    public record Datos(String nombre, BigDecimal precio, int maxUsuarios, int maxProductos, int maxMesas,
                        int maxInsumos) {
    }

    /** Cuánto usa hoy un restaurante (lo que tiene activo). */
    public record Uso(long usuarios, long productos, long mesas, long insumos) {
    }

    /** Un límite que el restaurante ya pasa: "15 mesas (el límite nuevo es 10)". */
    public record Exceso(String recurso, long tiene, int limite) {

        public String texto() {
            return tiene + " " + recurso + " (el límite nuevo es " + limite + ")";
        }
    }

    public static Datos datos(String nombre, BigDecimal precio, Integer maxUsuarios, Integer maxProductos,
                              Integer maxMesas, Integer maxInsumos) {
        String limpio = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (limpio.length() < 2) {
            throw invalido("Escribe el nombre del plan (por ejemplo, «Estándar»).");
        }
        if (limpio.length() > NOMBRE_MAXIMO) {
            throw invalido("El nombre del plan puede tener hasta " + NOMBRE_MAXIMO + " letras.");
        }
        if (precio == null) {
            throw invalido("Escribe el precio mensual del plan.");
        }
        if (precio.stripTrailingZeros().scale() > 2) {
            throw invalido("El precio puede tener como mucho 2 decimales (céntimos).");
        }
        if (precio.compareTo(PRECIO_MINIMO) < 0 || precio.compareTo(PRECIO_MAXIMO) > 0) {
            throw invalido("El precio mensual debe estar entre S/ 5.00 y S/ 10,000.00.");
        }
        return new Datos(limpio, precio.setScale(2), limite(maxUsuarios, "usuarios"), limite(maxProductos, "productos"),
                limite(maxMesas, "mesas"), limite(maxInsumos, "insumos"));
    }

    private static int limite(Integer valor, String recurso) {
        if (valor == null || valor < 1 || valor > LIMITE_MAXIMO) {
            throw invalido("El límite de " + recurso + " debe ser un número entre 1 y 10,000.");
        }
        return valor;
    }

    /** Dos planes no se pueden llamar igual (sin importar mayúsculas ni tildes). */
    public static boolean mismoNombre(String a, String b) {
        return sinTildes(a).equalsIgnoreCase(sinTildes(b));
    }

    /**
     * El código interno del plan, a partir del nombre: "Premium Plus" → "PREMIUM_PLUS". Si ya existe, le agrega un
     * número ("PREMIUM_PLUS_2"). Se usa por dentro (por ejemplo, en el nombre del plan en Culqi) y no cambia después.
     */
    public static String codigoNuevo(String nombre, Collection<String> existentes) {
        String base = sinTildes(nombre).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.isEmpty()) {
            base = "PLAN";
        }
        if (base.length() > CODIGO_MAXIMO) {
            base = base.substring(0, CODIGO_MAXIMO).replaceAll("_+$", "");
        }
        String codigo = base;
        for (int n = 2; contiene(existentes, codigo); n++) {
            String sufijo = "_" + n;
            String recortado = base.length() + sufijo.length() > CODIGO_MAXIMO
                    ? base.substring(0, CODIGO_MAXIMO - sufijo.length())
                    : base;
            codigo = recortado + sufijo;
        }
        return codigo;
    }

    /** Lo que el restaurante ya tiene por encima de los límites (para avisar antes de guardar). */
    public static List<Exceso> excesos(Uso uso, Datos limites) {
        List<Exceso> excesos = new ArrayList<>();
        agregarSiPasa(excesos, "usuarios activos", uso.usuarios(), limites.maxUsuarios());
        agregarSiPasa(excesos, "productos activos", uso.productos(), limites.maxProductos());
        agregarSiPasa(excesos, "mesas activas", uso.mesas(), limites.maxMesas());
        agregarSiPasa(excesos, "insumos activos", uso.insumos(), limites.maxInsumos());
        return excesos;
    }

    /** true si el precio nuevo es distinto (S/ 129 y S/ 129.00 son el mismo precio). */
    public static boolean cambiaPrecio(BigDecimal anterior, BigDecimal nuevo) {
        return anterior.compareTo(nuevo) != 0;
    }

    private static void agregarSiPasa(List<Exceso> excesos, String recurso, long tiene, int limite) {
        if (tiene > limite) {
            excesos.add(new Exceso(recurso, tiene, limite));
        }
    }

    private static boolean contiene(Collection<String> existentes, String codigo) {
        return existentes.stream().anyMatch(e -> e.equalsIgnoreCase(codigo));
    }

    private static String sinTildes(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static ResponseStatusException invalido(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
