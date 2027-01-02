package com.yuzu.backend.plataforma;

import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Las reglas de lo que se corrige desde la consola. */
final class ReglasCorrecciones {

    private ReglasCorrecciones() {
    }

    /**
     * El número de WhatsApp con su código de país y solo cifras ("51987654321"), o null si viene vacío. Un celular de
     * Perú (9 cifras que empiezan en 9) no necesita escribir el 51.
     */
    static String whatsapp(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String cifras = texto.replaceAll("[\\s()+.-]", "");
        if (cifras.matches("9\\d{8}")) {
            return "51" + cifras;
        }
        if (!cifras.matches("\\d{10,15}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Revisa el WhatsApp: un celular de 9 números, o con el código de país (por ejemplo 51987654321)");
        }
        return cifras;
    }

    /**
     * Cómo queda el estado cuando cambia la fecha de vencimiento. A quien suspendieron a mano (todavía no le tocaba
     * vencer) no se le reactiva solo.
     */
    static String estadoTras(String estado, LocalDate antes, LocalDate despues, LocalDate hoy, int diasGracia) {
        if (despues.equals(antes)) {
            return estado;
        }
        if (despues.isBefore(hoy.minusDays(diasGracia))) {
            return "SUSPENDIDO";
        }
        if (despues.isBefore(hoy)) {
            return "SUSPENDIDO".equals(estado) ? estado : "EN_GRACIA";
        }
        return "SUSPENDIDO".equals(estado) && !antes.isBefore(hoy) ? estado : "ACTIVO";
    }

    /** El vencimiento que deja un pago: los meses se cuentan desde el vencimiento o, si ya había pasado, desde el día. */
    static LocalDate vencimiento(LocalDate venceAntes, LocalDate diaDelPago, int meses) {
        LocalDate base = venceAntes.isAfter(diaDelPago) ? venceAntes : diaDelPago;
        return base.plusMonths(meses);
    }
}
