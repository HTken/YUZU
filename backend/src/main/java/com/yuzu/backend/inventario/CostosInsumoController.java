package com.yuzu.backend.inventario;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Los costos son solo para el administrador (ver SecurityConfig). Se cambian al guardar el insumo. */
@RestController
@RequestMapping("/api/inventario/costos")
public class CostosInsumoController {

    private final CostosInsumoService costos;

    public CostosInsumoController(CostosInsumoService costos) {
        this.costos = costos;
    }

    @GetMapping
    public List<CostoInsumoDto> listar() {
        return costos.listar();
    }

    @GetMapping("/{insumoId}")
    public FichaCostoDto ficha(@PathVariable Long insumoId) {
        return costos.ficha(insumoId);
    }
}
