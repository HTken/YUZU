package com.yuzu.backend.carta;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** La carta pública de cada mesa (sin iniciar sesión, ver SecurityConfig). El código sale del QR de la mesa. */
@RestController
@RequestMapping("/api/carta")
public class CartaController {

    private final CartaService servicio;

    public CartaController(CartaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/{codigo}")
    public CartaDto carta(@PathVariable String codigo) {
        return servicio.carta(codigo);
    }

    /** {"tipo": "MOZO"} = Llamar al mozo; {"tipo": "CUENTA"} = Pedir la cuenta. */
    @PostMapping("/{codigo}/llamar")
    public LlamadaRespuestaDto llamar(@PathVariable String codigo, @RequestBody LlamadaRequest request) {
        return servicio.llamar(codigo, request == null ? null : request.tipo());
    }
}
