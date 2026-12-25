package com.yuzu.backend.envivo;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Reglas de las pantallas en tiempo real (sin base de datos ni Spring, para poder probarlas solas).
 *
 * <p>Después de cada cambio que salió bien, el servidor avisa a las pantallas abiertas del mismo restaurante
 * qué "temas" cambiaron, y cada pantalla vuelve a pedir sus datos solo si le toca:
 * <ul>
 *   <li>{@link #PEDIDOS}: el mapa de mesas, la pantalla de una cuenta y el tablero de para llevar.</li>
 *   <li>{@link #COCINA}: la pantalla de cocina.</li>
 *   <li>{@link #CAJA}: la pantalla de caja.</li>
 *   <li>{@link #RESERVAS}: la pantalla de reservas.</li>
 *   <li>{@link #LLAMADAS}: los avisos de "llama al mozo" y "pide la cuenta" (menú y mapa de mesas).</li>
 *   <li>{@link #IMPRESION}: hay comandas o precuentas nuevas para el equipo que tiene la impresora.</li>
 * </ul>
 */
public final class ReglasEnVivo {

    public static final String PEDIDOS = "PEDIDOS";
    public static final String COCINA = "COCINA";
    public static final String CAJA = "CAJA";
    public static final String RESERVAS = "RESERVAS";
    public static final String LLAMADAS = "LLAMADAS";
    public static final String IMPRESION = "IMPRESION";

    private ReglasEnVivo() {
    }

    /**
     * Qué pantallas tienen que actualizarse después de una petición. Vacío si no cambió nada que se vea en vivo:
     * una consulta (GET), una petición que falló (código 400 o más) o algo que no está en esas pantallas.
     *
     * @param metodo     GET, POST, PUT, PATCH o DELETE
     * @param ruta       la ruta de la API, por ejemplo {@code /api/pedidos/12/enviar}
     * @param codigoHttp el código con el que respondió el servidor
     */
    public static List<String> temas(String metodo, String ruta, int codigoHttp) {
        if (metodo == null || ruta == null || codigoHttp < 200 || codigoHttp >= 400) {
            return List.of();
        }
        String verbo = metodo.toUpperCase(Locale.ROOT);
        if (verbo.equals("GET") || verbo.equals("HEAD") || verbo.equals("OPTIONS")) {
            return List.of();
        }
        if (empiezaCon(ruta, "/api/pedidos")) {
            // Platos nuevos, enviados a cocina, anulados, servidos, mesas movidas o juntadas, etapas de entrega...
            // Enviar, anular o sacar la precuenta deja algo por imprimir.
            return List.of(PEDIDOS, COCINA, IMPRESION);
        }
        if (empiezaCon(ruta, "/api/impresiones")) {
            // Una reimpresión entra a la cola. "Tomar" no: solo la saca de la cola.
            return ruta.endsWith("/reimprimir") ? List.of(IMPRESION) : List.of();
        }
        if (empiezaCon(ruta, "/api/cocina")) {
            // Platos listos: el mapa y la cuenta muestran cuántos hay para servir.
            return List.of(COCINA, PEDIDOS);
        }
        if (empiezaCon(ruta, "/api/caja")) {
            // Un cobro cierra la cuenta y libera la mesa.
            return List.of(CAJA, PEDIDOS);
        }
        if (empiezaCon(ruta, "/api/reservas")) {
            // La lista de reservas y el mapa de mesas (que muestra las mesas reservadas). "Llegó" abre una cuenta.
            return List.of(RESERVAS, PEDIDOS);
        }
        if (empiezaCon(ruta, "/api/compras")) {
            // Un pago a un proveedor puede salir de la caja (o volver a ella si se anula).
            return List.of(CAJA);
        }
        if (empiezaCon(ruta, "/api/llamadas")) {
            // Alguien tocó "Voy": el aviso desaparece de las demás pantallas y del mapa.
            return List.of(LLAMADAS);
        }
        if (empiezaCon(ruta, "/api/mesas") || empiezaCon(ruta, "/api/salones")) {
            return List.of(PEDIDOS);
        }
        return List.of();
    }

    private static boolean empiezaCon(String ruta, String prefijo) {
        return ruta.equals(prefijo) || ruta.startsWith(prefijo + "/");
    }

    /** Un plato que cocina acaba de marcar como listo. */
    public record PlatoListo(Long pedidoId, int cantidad) {
    }

    /**
     * Cuántas unidades quedaron listas en cada cuenta, en el orden en que aparecen. Sirve para mandar un solo aviso
     * por cuenta ("Mesa 3: 2 platos listos") aunque cocina marque varios platos a la vez.
     */
    public static Map<Long, Integer> unidadesPorCuenta(List<PlatoListo> platos) {
        Map<Long, Integer> porCuenta = new LinkedHashMap<>();
        for (PlatoListo plato : platos) {
            if (plato.pedidoId() != null && plato.cantidad() > 0) {
                porCuenta.merge(plato.pedidoId(), plato.cantidad(), Integer::sum);
            }
        }
        return porCuenta;
    }

    /**
     * Si se le avisa al mozo que sus platos están listos: solo si la cuenta tiene mozo conocido (las de antes de esta
     * mejora no lo guardaban) y no fue él mismo quien los marcó (por ejemplo, un administrador que también cocina).
     */
    public static boolean avisarAlMozo(Long mozoId, Long quienMarcoId) {
        return mozoId != null && !Objects.equals(mozoId, quienMarcoId);
    }
}
