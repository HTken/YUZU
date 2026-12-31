package com.yuzu.backend.inventario;

import com.yuzu.backend.config.Tiempo;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.compra.Compra;
import com.yuzu.backend.compra.CompraLineaRepository;
import com.yuzu.backend.compra.Proveedor;
import com.yuzu.backend.compra.ProveedorRepository;
import com.yuzu.backend.config.SesionActual;

/** Los costos de los insumos: los usan la ficha del insumo, la receta de cada plato y el informe de margen. */
@Service
public class CostosInsumoService {

    private final InsumoRepository insumos;
    private final MovimientoInsumoRepository movimientos;
    private final RecetaRepository recetas;
    private final ProductoRepository productos;
    private final CompraLineaRepository compras;
    private final ProveedorRepository proveedores;

    public CostosInsumoService(InsumoRepository insumos, MovimientoInsumoRepository movimientos,
                               RecetaRepository recetas, ProductoRepository productos,
                               CompraLineaRepository compras, ProveedorRepository proveedores) {
        this.insumos = insumos;
        this.movimientos = movimientos;
        this.recetas = recetas;
        this.productos = productos;
        this.compras = compras;
        this.proveedores = proveedores;
    }

    /** El costo de cada insumo del restaurante de la sesión que ya tenga uno. */
    @Transactional(readOnly = true)
    public List<CostoInsumoDto> listar() {
        return vigentes(SesionActual.restauranteId()).entrySet().stream()
                .map(e -> new CostoInsumoDto(e.getKey().getId(), e.getValue().unitario(), e.getValue().real(),
                        e.getKey().getMermaPct()))
                .toList();
    }

    /** Lo que cuesta una unidad de cada insumo, ya con su merma: con esto se calculan recetas y márgenes. */
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> realPorUnidad(Long restauranteId) {
        return vigentes(restauranteId).entrySet().stream()
                .collect(Collectors.toMap(e -> e.getKey().getId(), e -> e.getValue().real()));
    }

    @Transactional(readOnly = true)
    public FichaCostoDto ficha(Long insumoId) {
        Long restauranteId = SesionActual.restauranteId();
        Insumo insumo = insumos.findByIdAndRestauranteId(insumoId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Insumo no encontrado"));
        ReglasCosto.Vigente vigente = vigente(insumo);

        Map<Long, Producto> platos = productos.findByRestauranteIdOrderByNombreAsc(restauranteId).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        List<FichaCostoDto.EnReceta> enRecetas = recetas
                .findByRestauranteIdAndInsumoIdOrderByIdAsc(restauranteId, insumoId).stream()
                .map(l -> new FichaCostoDto.EnReceta(l.getProductoId(), platos.get(l.getProductoId()).getNombre(),
                        l.getCantidad()))
                .toList();

        FichaCostoDto.UltimaCompra ultima = compras
                .comprasDeInsumo(restauranteId, insumoId, PageRequest.of(0, 1)).stream()
                .findFirst()
                .map(c -> ultimaCompra(c, restauranteId))
                .orElse(null);

        return new FichaCostoDto(insumo.getPresentacion(),
                vigente == null ? null : vigente.cantidad(),
                vigente == null ? null : vigente.total(),
                vigente == null ? null : vigente.origen(),
                insumo.getMermaPct(), insumo.getProveedorId(), ultima, enRecetas);
    }

    /** Para copiar un insumo a otra sucursal: lleva su merma y el costo que vale hoy en el origen. */
    public void copiarCosto(Insumo origen, Insumo copia) {
        copia.setMermaPct(origen.getMermaPct());
        copia.setPresentacion(origen.getPresentacion());
        ReglasCosto.Vigente vigente = vigente(origen);
        if (vigente != null) {
            copia.setPresentacionCantidad(vigente.cantidad());
            copia.setPresentacionCosto(vigente.total());
            copia.setCostoEn(Tiempo.ahora());
        }
    }

    /** El costo que vale hoy para un insumo, o null. */
    ReglasCosto.Vigente vigente(Insumo insumo) {
        return ReglasCosto.vigente(insumo, entradas(insumo.getRestauranteId()).get(insumo.getId()));
    }

    /** Cada insumo con costo y cuál es. */
    Map<Insumo, ReglasCosto.Vigente> vigentes(Long restauranteId) {
        Map<Long, MovimientoInsumo> entradas = entradas(restauranteId);
        Map<Insumo, ReglasCosto.Vigente> resultado = new LinkedHashMap<>();
        for (Insumo insumo : insumos.findByRestauranteIdOrderByNombreAsc(restauranteId)) {
            ReglasCosto.Vigente vigente = ReglasCosto.vigente(insumo, entradas.get(insumo.getId()));
            if (vigente != null) {
                resultado.put(insumo, vigente);
            }
        }
        return resultado;
    }

    private Map<Long, MovimientoInsumo> entradas(Long restauranteId) {
        return movimientos.ultimasEntradasConCosto(restauranteId).stream()
                .collect(Collectors.toMap(MovimientoInsumo::getInsumoId, Function.identity()));
    }

    private FichaCostoDto.UltimaCompra ultimaCompra(Compra c, Long restauranteId) {
        String proveedor = proveedores.findByIdAndRestauranteId(c.getProveedorId(), restauranteId)
                .map(Proveedor::getNombre)
                .orElse(null);
        return new FichaCostoDto.UltimaCompra(c.getFecha().toString(), c.getTipoComprobante(),
                c.getNumeroComprobante(), proveedor);
    }
}
