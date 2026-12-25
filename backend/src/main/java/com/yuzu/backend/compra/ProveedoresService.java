package com.yuzu.backend.compra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

/** Los proveedores del restaurante (solo el administrador, ver SecurityConfig). */
@Service
public class ProveedoresService {

    private final ProveedorRepository proveedores;
    private final CompraRepository compras;

    public ProveedoresService(ProveedorRepository proveedores, CompraRepository compras) {
        this.proveedores = proveedores;
        this.compras = compras;
    }

    @Transactional(readOnly = true)
    public List<ProveedorDto> listar() {
        Long restauranteId = SesionActual.restauranteId();
        LocalDate hoy = ComprasService.hoyLima();
        Map<Long, BigDecimal[]> deudas = new HashMap<>();
        Map<Long, Long> cuantas = new HashMap<>();
        Map<Long, LocalDate> ultimas = new HashMap<>();
        for (Compra c : compras.findByRestauranteIdAndEstado(restauranteId, ReglasCompras.REGISTRADA)) {
            BigDecimal[] d = deudas.computeIfAbsent(c.getProveedorId(), k -> new BigDecimal[] {
                    BigDecimal.ZERO, BigDecimal.ZERO});
            d[0] = d[0].add(c.saldo());
            if (ReglasCompras.VENCIDA.equals(
                    ReglasCompras.estadoPago(c.getEstado(), c.getTotal(), c.getPagado(), c.getVenceEn(), hoy))) {
                d[1] = d[1].add(c.saldo());
            }
            cuantas.merge(c.getProveedorId(), 1L, Long::sum);
            ultimas.merge(c.getProveedorId(), c.getFecha(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return proveedores.findByRestauranteIdOrderByNombreAsc(restauranteId).stream().map(p -> {
            BigDecimal[] d = deudas.getOrDefault(p.getId(), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            LocalDate ultima = ultimas.get(p.getId());
            return armar(p, d[0], d[1], cuantas.getOrDefault(p.getId(), 0L), ultima);
        }).toList();
    }

    @Transactional
    public ProveedorDto crear(ProveedorRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        ReglasCompras.DatosProveedor datos = datos(request);
        if (proveedores.existsByRestauranteIdAndNombreIgnoreCase(restauranteId, datos.nombre())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes un proveedor llamado " + datos.nombre());
        }
        Proveedor p = new Proveedor();
        p.setRestauranteId(restauranteId);
        p.setCreadoEn(Tiempo.ahora());
        aplicar(p, datos, request.activo() == null || request.activo(), ReglasCompras.rubro(request.rubro()));
        proveedores.save(p);
        return armar(p, BigDecimal.ZERO, BigDecimal.ZERO, 0, null);
    }

    @Transactional
    public ProveedorDto actualizar(Long id, ProveedorRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Proveedor p = proveedor(id, restauranteId);
        ReglasCompras.DatosProveedor datos = datos(request);
        if (proveedores.existsByRestauranteIdAndNombreIgnoreCaseAndIdNot(restauranteId, datos.nombre(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes otro proveedor llamado " + datos.nombre());
        }
        aplicar(p, datos, request.activo() == null || request.activo(), ReglasCompras.rubro(request.rubro()));
        proveedores.save(p);
        return listar().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
    }

    Proveedor proveedor(Long id, Long restauranteId) {
        return proveedores.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proveedor no encontrado"));
    }

    private static ReglasCompras.DatosProveedor datos(ProveedorRequest r) {
        return ReglasCompras.proveedor(r.nombre(), r.ruc(), r.contacto(), r.telefono(), r.correo(), r.direccion(),
                r.diasCredito(), r.notas());
    }

    private static void aplicar(Proveedor p, ReglasCompras.DatosProveedor d, boolean activo, String rubro) {
        p.setNombre(d.nombre());
        p.setRuc(d.ruc());
        p.setRubro(rubro);
        p.setContacto(d.contacto());
        p.setTelefono(d.telefono());
        p.setCorreo(d.correo());
        p.setDireccion(d.direccion());
        p.setDiasCredito(d.diasCredito());
        p.setNotas(d.notas());
        p.setActivo(activo);
        p.setActualizadoEn(Tiempo.ahora());
    }

    private static ProveedorDto armar(Proveedor p, BigDecimal deuda, BigDecimal vencido, long compras,
                                      LocalDate ultima) {
        return new ProveedorDto(p.getId(), p.getNombre(), p.getRuc(), p.getContacto(), p.getTelefono(), p.getCorreo(),
                p.getDireccion(), p.getDiasCredito(), p.getNotas(), p.isActivo(), deuda, vencido, compras,
                ultima == null ? null : ultima.toString(), p.getRubro());
    }
}
