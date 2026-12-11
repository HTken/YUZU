package com.yuzu.backend.suscripcion;

/** El texto de los avisos de vencimiento, sin base de datos ni correo, para poder probarlo solo. */
final class ReglasAvisoVencimiento {

    /** El asunto y el cuerpo de un correo. */
    record Correo(String asunto, String cuerpo) {
    }

    private ReglasAvisoVencimiento() {
    }

    /** El plan todavía está activo, pero vence pronto. */
    static Correo proximoAVencer(String nombreRestaurante, String fechaVencimiento, int diasRestantes) {
        String dias = texto(diasRestantes);
        return new Correo(
                "Tu plan de Yuzu vence en " + dias,
                "Hola,\n\n"
                        + "El plan de " + nombreRestaurante + " vence el " + fechaVencimiento + " (en " + dias + ").\n\n"
                        + "Para seguir usando Yuzu sin interrupciones, activa el cobro automático o renueva tu plan "
                        + "desde Configuración > Mi Plan. Si ya tienes el cobro automático activado, no necesitas "
                        + "hacer nada.\n\n"
                        + "Equipo Yuzu");
    }

    /** El plan ya venció, pero todavía hay unos días de gracia antes de que se suspenda. */
    static Correo enGracia(String nombreRestaurante, String fechaVencimiento, int diasGracia) {
        String dias = texto(diasGracia);
        return new Correo(
                "Tu plan de Yuzu venció",
                "Hola,\n\n"
                        + "El plan de " + nombreRestaurante + " venció el " + fechaVencimiento + ".\n\n"
                        + "Tienes " + dias + " para renovarlo antes de que tu cuenta se suspenda. Ingresa a "
                        + "Configuración > Mi Plan para renovar.\n\n"
                        + "Equipo Yuzu");
    }

    /** La cuenta ya quedó suspendida. */
    static Correo suspendido(String nombreRestaurante) {
        return new Correo(
                "Tu cuenta de Yuzu fue suspendida",
                "Hola,\n\n"
                        + "La cuenta de " + nombreRestaurante + " fue suspendida por falta de pago.\n\n"
                        + "Renueva tu plan desde Configuración > Mi Plan para reactivarla.\n\n"
                        + "Equipo Yuzu");
    }

    /**
     * El cobro automático se desactivó porque cambió el precio del plan (o el restaurante pasó a otro plan): Culqi
     * seguía cobrando el monto anterior, así que hay que activarlo de nuevo con el precio nuevo.
     */
    static Correo cobroAutomaticoDesactivado(String nombreRestaurante, String nombrePlan, String precioAnterior,
                                             String precioNuevo, boolean porCambioDePlan) {
        String queCambio = porCambioDePlan
                ? "El plan de " + nombreRestaurante + " cambió a " + nombrePlan + ", que cuesta " + precioNuevo
                        + " al mes (antes pagabas " + precioAnterior + ")."
                : "El precio del plan " + nombrePlan + " de " + nombreRestaurante + " cambió de " + precioAnterior
                        + " a " + precioNuevo + " al mes.";
        return new Correo(
                "Activa de nuevo el cobro automático de Yuzu",
                "Hola,\n\n"
                        + queCambio + "\n\n"
                        + "Por eso tu cobro automático con tarjeta se desactivó: ya no se te cobrará el monto anterior. "
                        + "Para seguir pagando solo cada mes, entra a Configuración > Mi Plan y toca «Activar el cobro "
                        + "automático». Ese día se cobra " + precioNuevo + " y se suma un mes a tu plan (no pierdes los "
                        + "días que ya pagaste). Si prefieres, también puedes seguir pagando a mano desde ahí.\n\n"
                        + "Equipo Yuzu");
    }

    private static String texto(int dias) {
        return dias == 1 ? "1 día" : dias + " días";
    }
}
