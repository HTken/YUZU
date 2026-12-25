package com.yuzu.backend.impresion;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.yuzu.backend.config.Tiempo;

/** La cola de impresión: cualquier usuario del local (el que tiene la impresora y quien pide reimprimir). */
@RestController
@RequestMapping("/api/impresiones")
public class ImpresionesController {

    private final ImpresionesService servicio;

    public ImpresionesController(ImpresionesService servicio) {
        this.servicio = servicio;
    }

    /**
     * La hora del servidor. El equipo la guarda al activar su impresora ("imprime lo creado desde aquí"): así no
     * depende de que el reloj de esa computadora esté bien puesto.
     */
    @GetMapping("/ahora")
    public AhoraDto ahora() {
        return new AhoraDto(Tiempo.iso(Tiempo.ahora()));
    }

    @GetMapping("/pendientes")
    public List<DocumentoImpresionDto> pendientes(@RequestParam(required = false) String areas,
                                                  @RequestParam(defaultValue = "false") boolean precuentas,
                                                  @RequestParam(required = false) String desde) {
        return servicio.pendientes(areas, precuentas, desde);
    }

    @GetMapping
    public List<ImpresionResumenDto> deLaCuenta(@RequestParam Long pedidoId) {
        return servicio.deLaCuenta(pedidoId);
    }

    @GetMapping("/{id}")
    public DocumentoImpresionDto obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping("/{id}/tomar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void tomar(@PathVariable Long id) {
        servicio.tomar(id);
    }

    @PostMapping("/{id}/reimprimir")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentoImpresionDto reimprimir(@PathVariable Long id) {
        return servicio.reimprimir(id);
    }
}
