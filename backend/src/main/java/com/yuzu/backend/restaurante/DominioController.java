package com.yuzu.backend.restaurante;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Para que Caddy (el reverse proxy, en producción) sepa si debe pedirle un certificado HTTPS nuevo a un
 * subdominio: solo si el restaurante existe de verdad (ver "on_demand_tls" en el Caddyfile). Es público
 * (ver SecurityConfig) pero no expone ningún dato del restaurante, solo si existe o no.
 */
@RestController
@RequestMapping("/api/dominios")
public class DominioController {

    private final RestauranteRepository restaurantes;
    private final String dominioBase;

    public DominioController(RestauranteRepository restaurantes,
                             @Value("${yuzu.dominio-base:}") String dominioBase) {
        this.restaurantes = restaurantes;
        this.dominioBase = dominioBase;
    }

    @GetMapping("/verificar")
    public ResponseEntity<Void> verificar(@RequestParam("domain") String domain) {
        String subdominio = ReglasDominio.subdominioDe(domain, dominioBase);
        boolean existe = subdominio != null
                && (subdominio.isEmpty() || restaurantes.findBySubdominio(subdominio).isPresent());
        return existe ? ResponseEntity.ok().build() : ResponseEntity.notFound().build();
    }
}
