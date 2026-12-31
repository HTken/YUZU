package com.yuzu.backend.opciones;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Las reglas de los grupos de opciones (toppings), sin base de datos, para poder probarlas solas. */
public final class ReglasOpciones {

    static final int NOMBRE_GRUPO_MAXIMO = 40;
    static final int NOMBRE_OPCION_MAXIMO = 60;
    static final int MAXIMO_OPCIONES = 30;
    static final int MAXIMO_A_ELEGIR = 20;
    static final BigDecimal PRECIO_MAXIMO = new BigDecimal("9999.99");

    /** Un grupo como se ofrece en un plato: solo con las opciones disponibles. */
    public record Grupo(String nombre, int minimo, int maximo, List<Disponible> opciones) {
    }

    public record Disponible(Long id, String nombre, BigDecimal precio) {
    }

    private ReglasOpciones() {
    }

    static String nombre(String valor, int maximo, String que) {
        String limpio = valor == null ? "" : valor.strip().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            throw malo("Escribe el nombre " + que);
        }
        if (limpio.length() > maximo) {
            throw malo("El nombre " + que + " no puede pasar de " + maximo + " caracteres");
        }
        return limpio;
    }

    /** El recargo de una opción: nada es gratis (0); con 2 decimales como mucho. */
    static BigDecimal precio(BigDecimal valor) {
        if (valor == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (valor.signum() < 0 || valor.compareTo(PRECIO_MAXIMO) > 0 || valor.stripTrailingZeros().scale() > 2) {
            throw malo("El precio de una opción va de 0 a " + PRECIO_MAXIMO + ", con 2 decimales como mucho");
        }
        return valor.setScale(2);
    }

    /** Cuántas se eligen: minimo 0 = opcional; maximo 1 = solo una. */
    static void cuantas(Integer minimo, Integer maximo, int opciones) {
        if (minimo == null || maximo == null || minimo < 0 || maximo < 1 || maximo > MAXIMO_A_ELEGIR
                || minimo > maximo) {
            throw malo("Revisa cuántas opciones se pueden elegir");
        }
        if (minimo > opciones) {
            throw malo("El grupo pide elegir " + minimo + " y solo tiene " + opciones
                    + (opciones == 1 ? " opción" : " opciones"));
        }
    }

    /**
     * Lo que se eligió para un plato, revisado contra sus grupos: cada opción tiene que ser de un grupo del plato y estar
     * disponible, sin repetir, y cada grupo dentro de su mínimo y máximo. Sale en el orden de los grupos y sus opciones.
     */
    public static List<OpcionElegida> elegir(List<Grupo> grupos, List<Long> pedidas) {
        List<Long> ids = pedidas == null ? List.of() : pedidas;
        Set<Long> quedan = new HashSet<>(ids);
        if (quedan.size() != ids.size()) {
            throw malo("No repitas la misma opción");
        }
        List<OpcionElegida> elegidas = new ArrayList<>();
        for (Grupo grupo : grupos) {
            List<Disponible> deEste = grupo.opciones().stream().filter(o -> quedan.remove(o.id())).toList();
            // Si casi todo está agotado, no se exige más de lo que queda.
            int minimo = Math.min(grupo.minimo(), grupo.opciones().size());
            if (deEste.size() < minimo) {
                throw malo(minimo == 1 ? "Elige una opción de «" + grupo.nombre() + "»"
                        : "Elige al menos " + minimo + " opciones de «" + grupo.nombre() + "»");
            }
            if (deEste.size() > grupo.maximo()) {
                throw malo("En «" + grupo.nombre() + "» puedes elegir "
                        + (grupo.maximo() == 1 ? "solo una" : "hasta " + grupo.maximo()));
            }
            deEste.forEach(o -> elegidas.add(new OpcionElegida(o.id(), grupo.nombre(), o.nombre(), o.precio())));
        }
        if (!quedan.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Una de las opciones ya no está disponible. Actualiza la pantalla y vuelve a elegir.");
        }
        return elegidas;
    }

    /** El precio por unidad de un plato con lo elegido. */
    public static BigDecimal precioCon(BigDecimal base, List<OpcionElegida> elegidas) {
        return elegidas.stream().map(OpcionElegida::precio).reduce(base, BigDecimal::add);
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
