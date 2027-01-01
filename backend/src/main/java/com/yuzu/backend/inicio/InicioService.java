package com.yuzu.backend.inicio;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.informes.PeriodoInforme;
import com.yuzu.backend.pedido.PedidoItem;
import com.yuzu.backend.pedido.PedidoItemRepository;

@Service
public class InicioService {

    private final PedidoItemRepository items;

    public InicioService(PedidoItemRepository items) {
        this.items = items;
    }

    /** Los platos que cocina dejó listos hoy (día de Lima). Lo que no pasa por cocina no cuenta. */
    @Transactional(readOnly = true)
    public CocinaHoyDto cocinaHoy() {
        LocalDate hoy = PeriodoInforme.diaLima(Tiempo.ahora());
        LocalDateTime desde = hoy.atStartOfDay(PeriodoInforme.LIMA)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        List<PedidoItem> listos = items.listosDeCocinaDesde(SesionActual.restauranteId(), desde);
        if (listos.isEmpty()) {
            return new CocinaHoyDto(0, null);
        }
        long segundos = listos.stream()
                .mapToLong(i -> Duration.between(i.getEnviadoEn(), i.getListoEn()).getSeconds())
                .sum();
        int platos = listos.stream().mapToInt(PedidoItem::getCantidad).sum();
        return new CocinaHoyDto(platos, (int) Math.round(segundos / 60.0 / listos.size()));
    }
}
