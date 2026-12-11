package com.yuzu.backend.compra;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Proveedores y compras: solo el administrador (ver SecurityConfig). */
@RestController
public class ComprasController {

    private final ComprasService compras;
    private final ProveedoresService proveedores;

    public ComprasController(ComprasService compras, ProveedoresService proveedores) {
        this.compras = compras;
        this.proveedores = proveedores;
    }

    // ---------------------------------------------------------------- proveedores

    @GetMapping("/api/proveedores")
    public List<ProveedorDto> proveedores() {
        return proveedores.listar();
    }

    @PostMapping("/api/proveedores")
    public ProveedorDto crearProveedor(@RequestBody ProveedorRequest request) {
        return proveedores.crear(request);
    }

    @PutMapping("/api/proveedores/{id}")
    public ProveedorDto actualizarProveedor(@PathVariable Long id, @RequestBody ProveedorRequest request) {
        return proveedores.actualizar(id, request);
    }

    // -------------------------------------------------------------------- compras

    /** ?desde=2026-12-01&hasta=2026-12-31&proveedorId=3&estado=POR_PAGAR (todo opcional; por defecto, el mes). */
    @GetMapping("/api/compras")
    public ComprasDto listar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                             @RequestParam(required = false) Long proveedorId,
                             @RequestParam(required = false) String estado) {
        return compras.listar(desde, hasta, proveedorId, estado);
    }

    @GetMapping("/api/compras/ultimos-precios")
    public List<UltimoPrecioDto> ultimosPrecios() {
        return compras.ultimosPrecios();
    }

    @GetMapping("/api/compras/{id}")
    public CompraDto detalle(@PathVariable Long id) {
        return compras.detalle(id);
    }

    @PostMapping("/api/compras")
    public CompraDto registrar(@RequestBody CompraRequest request) {
        return compras.registrar(request);
    }

    @PostMapping("/api/compras/{id}/pagos")
    public CompraDto pagar(@PathVariable Long id, @RequestBody PagoProveedorRequest request) {
        return compras.registrarPago(id, request);
    }

    @PostMapping("/api/compras/{id}/pagos/{pagoId}/anular")
    public CompraDto anularPago(@PathVariable Long id, @PathVariable Long pagoId) {
        return compras.anularPago(id, pagoId);
    }

    @PostMapping("/api/compras/{id}/anular")
    public CompraDto anular(@PathVariable Long id, @RequestBody(required = false) AnularCompraRequest request) {
        return compras.anular(id, request);
    }
}
