package com.yuzu.backend.pedido;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Las reglas para mover una cuenta a otra mesa y para juntar mesas, sin base de datos para poder probarlas solas.
 *
 * Mover: la cuenta pasa a otra mesa libre (su mesa principal cambia). Juntar: otra mesa queda unida a la cuenta; si esa
 * mesa ya tenía su propia cuenta abierta, las dos cuentas se juntan en una sola.
 */
final class ReglasMesas {

    /** Más que esto es casi seguro un error (y el mapa se volvería confuso). */
    static final int MAX_MESAS_UNIDAS = 10;

    private ReglasMesas() {
    }

    /**
     * Cómo está la mesa de destino. cuentaPropia: la cuenta abierta cuya mesa principal es esta (o null);
     * unidaACuenta: la cuenta a la que está unida (o null).
     */
    record Destino(Long mesaId, String nombre, boolean activa, Long cuentaPropia, Long unidaACuenta) {
    }

    /** Qué hace "juntar": unir una mesa libre, o juntar con la cuenta que esa mesa ya tenía. */
    enum Juntar {
        UNIR_MESA_LIBRE,
        JUNTAR_CUENTAS
    }

    /** La cuenta (pedidoId, hoy en la mesa mesaActual) se puede pasar a la mesa de destino: tiene que estar libre. */
    static void exigirMover(Long pedidoId, Long mesaActual, Destino destino) {
        if (destino.mesaId().equals(mesaActual)) {
            throw conflicto("La cuenta ya está en la " + destino.nombre());
        }
        exigirActiva(destino);
        if (pedidoId.equals(destino.unidaACuenta())) {
            throw conflicto("La " + destino.nombre() + " ya está unida a esta cuenta");
        }
        if (destino.cuentaPropia() != null || destino.unidaACuenta() != null) {
            throw conflicto("La " + destino.nombre() + " está ocupada. Si quieres juntar las dos cuentas, usa \"Juntar mesas\".");
        }
    }

    /** Revisa si la mesa de destino se puede juntar con la cuenta y dice qué hay que hacer. */
    static Juntar exigirJuntar(Long pedidoId, Long mesaActual, Destino destino, long mesasYaUnidas) {
        if (destino.mesaId().equals(mesaActual)) {
            throw conflicto("La " + destino.nombre() + " es la mesa de esta cuenta");
        }
        exigirActiva(destino);
        if (pedidoId.equals(destino.unidaACuenta())) {
            throw conflicto("La " + destino.nombre() + " ya está unida a esta cuenta");
        }
        if (destino.unidaACuenta() != null) {
            throw conflicto("La " + destino.nombre() + " ya está unida a otra cuenta. Sepárala de esa cuenta primero.");
        }
        if (mesasYaUnidas >= MAX_MESAS_UNIDAS) {
            throw conflicto("No se pueden unir más de " + MAX_MESAS_UNIDAS + " mesas a una cuenta");
        }
        return destino.cuentaPropia() != null ? Juntar.JUNTAR_CUENTAS : Juntar.UNIR_MESA_LIBRE;
    }

    /**
     * Al juntar dos cuentas, un descuento "a toda la cuenta" no se puede pasar sin adivinar a qué se quería aplicar:
     * hay que quitarlo antes (y luego se puede volver a dar a la cuenta ya junta).
     */
    static void exigirSinDescuentoDeCuenta(boolean estaTieneDescuento, boolean otraTieneDescuento, boolean otraTienePlatos,
                                           String mesaDeLaOtra) {
        if (otraTieneDescuento) {
            throw conflicto("La cuenta de la " + mesaDeLaOtra + " tiene un descuento a toda la cuenta. "
                    + "Quítalo antes de juntarlas; después puedes volver a darlo a la cuenta ya junta.");
        }
        if (estaTieneDescuento && otraTienePlatos) {
            throw conflicto("Esta cuenta tiene un descuento a toda la cuenta. "
                    + "Quítalo antes de juntarlas; después puedes volver a darlo a la cuenta ya junta.");
        }
    }

    private static void exigirActiva(Destino destino) {
        if (!destino.activa()) {
            throw conflicto("La " + destino.nombre() + " está desactivada");
        }
    }

    private static ResponseStatusException conflicto(String mensaje) {
        return new ResponseStatusException(HttpStatus.CONFLICT, mensaje);
    }
}
