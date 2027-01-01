package com.yuzu.backend.catalogo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.informes.PeriodoInforme;

/** Cuánto vale un producto. Puede tener un precio distinto según el día de la semana (en hora de Lima). */
public final class ReglasPrecio {

    private static final BigDecimal MINIMO = new BigDecimal("0.01");
    private static final BigDecimal MAXIMO = new BigDecimal("99999999.99");

    private ReglasPrecio() {
    }

    public static BigDecimal delDia(Producto producto, LocalDate dia) {
        List<BigDecimal> semana = producto.getPreciosDia();
        return semana == null ? producto.getPrecio() : semana.get(dia.getDayOfWeek().getValue() - 1);
    }

    /** El precio que se cobra ahora. */
    public static BigDecimal hoy(Producto producto) {
        return delDia(producto, PeriodoInforme.diaLima(Tiempo.ahora()));
    }

    /** Los 7 precios revisados, con 2 decimales; null si no se usa el precio según el día. */
    static List<BigDecimal> semana(List<BigDecimal> precios) {
        if (precios == null || precios.isEmpty()) {
            return null;
        }
        if (precios.size() != 7) {
            throw malo("Indica el precio de los 7 días, de lunes a domingo");
        }
        return precios.stream().map(p -> {
            if (p == null || p.compareTo(MINIMO) < 0 || p.compareTo(MAXIMO) > 0 || p.stripTrailingZeros().scale() > 2) {
                throw malo("El precio de cada día debe ser mayor que cero y tener hasta 2 decimales");
            }
            return p.setScale(2, RoundingMode.HALF_UP);
        }).toList();
    }

    private static ResponseStatusException malo(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
