package com.yuzu.backend.pedido;

import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.net.URISyntaxException;
import java.net.URI;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas de los pedidos para llevar y delivery, sin base de datos para poder probarlas solas: sus datos de
 * entrega, cómo pasan de una etapa a otra y cómo se llaman en pantalla ("Delivery N.° 12").
 */
public final class ReglasEntrega {

    static final int NOMBRE_MAXIMO = 120;
    static final int DIRECCION_MAXIMO = 200;
    static final int REFERENCIA_MAXIMO = 200;
    static final int NOTA_MAXIMO = 200;
    static final BigDecimal ENVIO_MAXIMO = new BigDecimal("1000");
    static final BigDecimal PAGA_CON_MAXIMO = new BigDecimal("100000");

    private static final Pattern COORDENADAS =
            Pattern.compile("^(-?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*(-?\\d{1,3}(?:\\.\\d+)?)$");
    private static final Set<String> SERVIDORES_DE_MAPAS =
            Set.of("maps.app.goo.gl", "maps.google.com", "maps.apple.com", "maps.apple");
    /** google.com, www.google.com, www.google.com.pe… */
    private static final Pattern GOOGLE = Pattern.compile("^(www\\.)?google\\.com(\\.pe)?$");

    private ReglasEntrega() {
    }

    /** Los datos de entrega ya revisados y limpios. */
    record Datos(String nombre, String telefono, String direccion, String referencia, BigDecimal costoEnvio,
                 BigDecimal pagaCon, String nota) {
    }

    /**
     * La ubicación de un delivery: las coordenadas ("-12.09,-77.02") o un enlace https de Google Maps o Apple Maps.
     * Otras direcciones de internet no se aceptan: el repartidor la abre confiando en ella.
     */
    static String ubicacion(String tipo, String texto) {
        String limpio = limpiar(texto);
        if (limpio == null || !Pedido.DELIVERY.equals(tipo)) {
            return null;
        }
        Matcher coordenadas = COORDENADAS.matcher(limpio);
        if (coordenadas.matches()) {
            double lat = Double.parseDouble(coordenadas.group(1));
            double lng = Double.parseDouble(coordenadas.group(2));
            if (Math.abs(lat) <= 90 && Math.abs(lng) <= 180) {
                return coordenadas.group(1) + "," + coordenadas.group(2);
            }
        } else if (esEnlaceDeMapa(limpio)) {
            return limpio;
        }
        throw malo("Pega un enlace de Google Maps o Apple Maps, o las coordenadas (por ejemplo -12.09, -77.02)");
    }

    private static boolean esEnlaceDeMapa(String texto) {
        try {
            URI uri = new URI(texto);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                return false;
            }
            String servidor = uri.getHost().toLowerCase(Locale.ROOT);
            String ruta = uri.getPath() == null ? "" : uri.getPath();
            if (SERVIDORES_DE_MAPAS.contains(servidor)) {
                return true;
            }
            return (servidor.equals("goo.gl") || GOOGLE.matcher(servidor).matches()) && ruta.startsWith("/maps");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /** PARA_LLEVAR o DELIVERY (en mayúsculas). Un pedido de mesa no se crea por aquí. */
    static String tipo(String texto) {
        String limpio = texto == null ? "" : texto.trim().toUpperCase(Locale.ROOT);
        if (!Pedido.PARA_LLEVAR.equals(limpio) && !Pedido.DELIVERY.equals(limpio)) {
            throw malo("Elige si el pedido es para llevar o delivery");
        }
        return limpio;
    }

    /**
     * Revisa los datos de entrega. Para llevar: el nombre (para llamarlo). Delivery: además teléfono y dirección. El
     * costo de envío solo existe en delivery; "paga con" es opcional.
     */
    static Datos datos(String tipo, String nombre, String telefono, String direccion, String referencia,
                       BigDecimal costoEnvio, BigDecimal pagaCon, String nota) {
        boolean delivery = Pedido.DELIVERY.equals(tipo);

        String nombreLimpio = limpiar(nombre);
        if (nombreLimpio == null || nombreLimpio.length() < 2) {
            throw malo("Escribe el nombre de quien hace el pedido");
        }
        if (nombreLimpio.length() > NOMBRE_MAXIMO) {
            throw malo("El nombre no puede pasar de " + NOMBRE_MAXIMO + " caracteres");
        }

        String telefonoLimpio = telefono(telefono);
        if (delivery && telefonoLimpio == null) {
            throw malo("Escribe un teléfono para el delivery");
        }

        String direccionLimpia = limpiar(direccion);
        if (delivery && (direccionLimpia == null || direccionLimpia.length() < 5)) {
            throw malo("Escribe la dirección de entrega");
        }
        if (direccionLimpia != null && direccionLimpia.length() > DIRECCION_MAXIMO) {
            throw malo("La dirección no puede pasar de " + DIRECCION_MAXIMO + " caracteres");
        }
        String referenciaLimpia = limpiar(referencia);
        if (referenciaLimpia != null && referenciaLimpia.length() > REFERENCIA_MAXIMO) {
            throw malo("La referencia no puede pasar de " + REFERENCIA_MAXIMO + " caracteres");
        }

        BigDecimal envio = costoEnvio == null ? BigDecimal.ZERO : costoEnvio;
        if (envio.signum() < 0 || envio.compareTo(ENVIO_MAXIMO) > 0) {
            throw malo("El costo de envío debe ir de 0 a " + ENVIO_MAXIMO.toPlainString());
        }
        if (!delivery && envio.signum() > 0) {
            throw malo("Un pedido para llevar no tiene costo de envío");
        }

        if (pagaCon != null && (pagaCon.signum() <= 0 || pagaCon.compareTo(PAGA_CON_MAXIMO) > 0)) {
            throw malo("\"Paga con\" debe ser un monto mayor a 0");
        }

        String notaLimpia = limpiar(nota);
        if (notaLimpia != null && notaLimpia.length() > NOTA_MAXIMO) {
            throw malo("La nota no puede pasar de " + NOTA_MAXIMO + " caracteres");
        }

        return new Datos(nombreLimpio, telefonoLimpio, delivery ? direccionLimpia : null,
                delivery ? referenciaLimpia : null, envio.setScale(2, RoundingMode.HALF_UP),
                pagaCon == null ? null : pagaCon.setScale(2, RoundingMode.HALF_UP), notaLimpia);
    }

    /** Opcional. De 7 a 12 números (también fijos); se quitan espacios, guiones y el +51. */
    static String telefono(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.replaceAll("[\\s()-]+", "");
        if (limpio.startsWith("+51")) {
            limpio = limpio.substring(3);
        }
        if (!limpio.matches("\\d{7,12}")) {
            throw malo("El teléfono debe tener solo números (de 7 a 12)");
        }
        return limpio;
    }

    private static final Set<String> ETAPAS = Set.of(Pedido.EN_PREPARACION, Pedido.LISTO, Pedido.EN_CAMINO,
            Pedido.ENTREGADO);

    /**
     * Revisa el paso a otra etapa y devuelve la etapa nueva (en mayúsculas). El camino es: en preparación → listo →
     * (delivery: en camino) → entregado; se puede volver un paso atrás por si se marcó antes de tiempo. Para
     * marcarlo como entregado tiene que estar cobrado; para mandarlo en camino hace falta el repartidor.
     */
    static String etapa(String tipo, String estado, String actual, String destino, String repartidor) {
        String nueva = destino == null ? "" : destino.trim().toUpperCase(Locale.ROOT);
        if (!ETAPAS.contains(nueva)) {
            throw malo("La etapa no es válida");
        }
        if (Pedido.ANULADO.equals(estado) || Pedido.UNIDA.equals(estado)) {
            throw conflicto("Este pedido está anulado");
        }
        if (Pedido.ENTREGADO.equals(actual)) {
            throw conflicto("Este pedido ya se entregó");
        }
        boolean delivery = Pedido.DELIVERY.equals(tipo);
        boolean valido = switch (nueva) {
            case Pedido.LISTO -> Pedido.EN_PREPARACION.equals(actual) || Pedido.EN_CAMINO.equals(actual);
            case Pedido.EN_PREPARACION -> Pedido.LISTO.equals(actual);
            case Pedido.EN_CAMINO -> delivery && Pedido.LISTO.equals(actual);
            case Pedido.ENTREGADO -> delivery ? Pedido.EN_CAMINO.equals(actual) : Pedido.LISTO.equals(actual);
            default -> false;
        };
        if (!valido) {
            throw conflicto(delivery && Pedido.ENTREGADO.equals(nueva)
                    ? "Primero manda el pedido con el repartidor"
                    : "El pedido no puede pasar de \"" + nombreEtapa(actual) + "\" a \"" + nombreEtapa(nueva) + "\"");
        }
        if (Pedido.EN_CAMINO.equals(nueva)) {
            String nombre = limpiar(repartidor);
            if (nombre == null || nombre.length() < 2) {
                throw malo("Escribe quién lleva el pedido");
            }
            if (nombre.length() > NOMBRE_MAXIMO) {
                throw malo("El nombre del repartidor no puede pasar de " + NOMBRE_MAXIMO + " caracteres");
            }
        }
        if (Pedido.ENTREGADO.equals(nueva) && !Pedido.PAGADO.equals(estado)) {
            throw conflicto("Cobra el pedido antes de marcarlo como entregado");
        }
        return nueva;
    }

    /** Al cobrar un pedido que ya está listo o en camino, se da por entregado (se paga al recibirlo). */
    public static boolean seEntregaAlCobrar(String etapa) {
        return Pedido.LISTO.equals(etapa) || Pedido.EN_CAMINO.equals(etapa);
    }

    /** Cómo se llama el pedido en pantalla: la mesa, o "Para llevar N.° 12" / "Delivery N.° 12". */
    public static String etiqueta(String tipo, Integer numeroOrden, String nombreMesa) {
        if (Pedido.PARA_LLEVAR.equals(tipo)) {
            return "Para llevar" + numero(numeroOrden);
        }
        if (Pedido.DELIVERY.equals(tipo)) {
            return "Delivery" + numero(numeroOrden);
        }
        return nombreMesa == null || nombreMesa.isBlank() ? "—" : nombreMesa;
    }

    /** Lo mismo, para un pedido ya cargado. */
    public static String etiqueta(Pedido pedido, String nombreMesa) {
        return etiqueta(pedido.getTipo(), pedido.getNumeroOrden(), nombreMesa);
    }

    static String nombreEtapa(String etapa) {
        if (etapa == null) {
            return "—";
        }
        return switch (etapa) {
            case Pedido.EN_PREPARACION -> "En preparación";
            case Pedido.LISTO -> "Listo";
            case Pedido.EN_CAMINO -> "En camino";
            case Pedido.ENTREGADO -> "Entregado";
            default -> etapa;
        };
    }

    private static String numero(Integer numeroOrden) {
        return numeroOrden == null ? "" : " N.° " + numeroOrden;
    }

    static String limpiar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }

    private static ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }
}
