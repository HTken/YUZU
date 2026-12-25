package com.yuzu.backend.informes;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Los informes son solo del administrador. Ver SecurityConfig.
 * Las fechas llegan como AAAA-MM-DD (días de Lima, ambas incluidas). Con {@code sucursales=todas}, el informe de
 * todas las sucursales del grupo juntas (solo el dueño; Mejora 12). Se reciben como texto para poder
 * responder con un mensaje claro si falta alguna o está mal escrita.
 */
@RestController
@RequestMapping("/api/informes")
public class InformesController {

    private final InformesService informes;
    private final InformesDetalleService detalle;

    public InformesController(InformesService informes, InformesDetalleService detalle) {
        this.informes = informes;
        this.detalle = detalle;
    }

    @GetMapping("/ventas")
    public InformeVentasDto ventas(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return informes.ventas(desde, hasta, "todas".equals(sucursales));
    }

    @GetMapping("/insumos")
    public InformeInsumosDto insumos(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return informes.insumos(desde, hasta, "todas".equals(sucursales));
    }

    /** Ventas por canal, ventas por mozo y propinas. */
    @GetMapping("/cuentas")
    public DetalleDtos.Cuentas cuentas(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return detalle.cuentas(desde, hasta, "todas".equals(sucursales));
    }

    @GetMapping("/descuentos")
    public DetalleDtos.Descuentos descuentos(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return detalle.descuentos(desde, hasta, "todas".equals(sucursales));
    }

    @GetMapping("/anuladas")
    public DetalleDtos.Anuladas anuladas(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return detalle.anuladas(desde, hasta, "todas".equals(sucursales));
    }

    @GetMapping("/margen")
    public DetalleDtos.Margen margen(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return detalle.margen(desde, hasta, "todas".equals(sucursales));
    }

    @GetMapping("/kardex")
    public DetalleDtos.Kardex kardex(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return detalle.kardex(desde, hasta, "todas".equals(sucursales));
    }

    @GetMapping("/cierres")
    public DetalleDtos.Cierres cierres(
            @RequestParam(required = false) String desde, @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String sucursales) {
        return detalle.cierres(desde, hasta, "todas".equals(sucursales));
    }
}
