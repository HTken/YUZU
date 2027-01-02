package com.yuzu.backend.pedido;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.negocio.NegocioService;

/** Lo que necesita el mapa del delivery. Lo puede leer quien toma pedidos (ver SecurityConfig: /api/pedidos/**). */
@RestController
@RequestMapping("/api/pedidos/origen")
public class OrigenController {

    private final NegocioService negocio;
    private final String claveMapa;

    public OrigenController(NegocioService negocio, @Value("${yuzu.mapas.google-key:}") String claveMapa) {
        this.negocio = negocio;
        this.claveMapa = claveMapa.trim();
    }

    @GetMapping
    public OrigenDto origen() {
        String direccion = negocio.datos(SesionActual.restauranteId()).direccion();
        return new OrigenDto(direccion == null ? "" : direccion, claveMapa);
    }
}
