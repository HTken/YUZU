package com.yuzu.backend.catalogo;

import com.yuzu.backend.inventario.CostosInsumoService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.opciones.GrupoOpciones;
import com.yuzu.backend.opciones.GrupoOpcionesRepository;
import com.yuzu.backend.opciones.Opcion;
import com.yuzu.backend.opciones.OpcionRepository;
import com.yuzu.backend.opciones.ProductoGrupo;
import com.yuzu.backend.opciones.ProductoGrupoRepository;
import com.yuzu.backend.impresion.AreaPreparacion;
import com.yuzu.backend.impresion.AreaPreparacionRepository;
import com.yuzu.backend.carta.FotosService;
import com.yuzu.backend.carta.ProductoFoto;
import com.yuzu.backend.carta.ProductoFotoRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.inventario.CategoriaInsumo;
import com.yuzu.backend.inventario.CategoriaInsumoRepository;
import com.yuzu.backend.inventario.Insumo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.inventario.RecetaLinea;
import com.yuzu.backend.inventario.RecetaRepository;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.restaurante.Sucursales;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Copia la carta de una sucursal a otra del mismo grupo (Mejora 12): categorías, productos con su precio y su foto y,
 * si se pide, los insumos (con stock 0: cada sucursal tiene su propio inventario) y las recetas. Lo que ya existe en
 * la sucursal (por nombre) no se toca, y no se pasa de los límites de su plan. Después cada sucursal cambia su carta
 * por su cuenta.
 */
@Service
public class CopiaCartaService {

    private final CategoriaRepository categorias;
    private final ProductoRepository productos;
    private final ProductoFotoRepository fotos;
    private final InsumoRepository insumos;
    private final RecetaRepository recetas;
    private final RestauranteRepository restaurantes;
    private final PlanRepository planes;
    private final UsuarioRepository usuarios;
    private final Sucursales sucursales;
    private final AreaPreparacionRepository areas;
    private final GrupoOpcionesRepository grupos;
    private final OpcionRepository opciones;
    private final ProductoGrupoRepository asignados;
    private final CategoriaInsumoRepository categoriasInsumo;
    private final CostosInsumoService costosInsumo;

    public CopiaCartaService(CategoriaRepository categorias, ProductoRepository productos, ProductoFotoRepository fotos,
                             InsumoRepository insumos, RecetaRepository recetas, RestauranteRepository restaurantes,
                             PlanRepository planes, UsuarioRepository usuarios, Sucursales sucursales,
                             AreaPreparacionRepository areas, GrupoOpcionesRepository grupos,
                             OpcionRepository opciones, ProductoGrupoRepository asignados,
                             CategoriaInsumoRepository categoriasInsumo, CostosInsumoService costosInsumo) {
        this.categorias = categorias;
        this.productos = productos;
        this.fotos = fotos;
        this.insumos = insumos;
        this.recetas = recetas;
        this.restaurantes = restaurantes;
        this.planes = planes;
        this.usuarios = usuarios;
        this.sucursales = sucursales;
        this.areas = areas;
        this.grupos = grupos;
        this.opciones = opciones;
        this.asignados = asignados;
        this.categoriasInsumo = categoriasInsumo;
        this.costosInsumo = costosInsumo;
    }

    /** Desde Configuración > Productos: solo el dueño, que puede entrar a las dos sucursales. */
    @Transactional
    public CopiaCartaDto copiarAqui(CopiarCartaRequest request) {
        Long aqui = SesionActual.restauranteId();
        Usuario usuario = usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vuelve a iniciar sesión."));
        Restaurante desde = restaurantes.findById(request.desdeRestauranteId())
                .filter(r -> !r.getId().equals(aqui))
                .filter(r -> sucursales.principal(r.getId()).equals(sucursales.principal(aqui)))
                .filter(r -> sucursales.puedeEntrar(usuario, r))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sucursal no encontrada"));
        return copiar(desde.getId(), aqui, request.insumosYRecetas());
    }

    /** El área con el mismo nombre en la sucursal de destino (se crea si no la tiene); null es la Cocina. */
    private Long areaEnDestino(Long areaOrigen, Long desdeId, Long haciaId) {
        if (areaOrigen == null) {
            return null;
        }
        AreaPreparacion origen = areas.findByIdAndRestauranteId(areaOrigen, desdeId).orElse(null);
        if (origen == null) {
            return null;
        }
        AreaPreparacion destino = areas.findByRestauranteIdOrderByIdAsc(haciaId).stream()
                .filter(a -> a.getNombre().equalsIgnoreCase(origen.getNombre()))
                .findFirst()
                .orElseGet(() -> {
                    AreaPreparacion nueva = new AreaPreparacion();
                    nueva.setRestauranteId(haciaId);
                    nueva.setNombre(origen.getNombre());
                    nueva.setCreadoEn(Tiempo.ahora());
                    return areas.save(nueva);
                });
        if (!destino.isActivo()) {
            destino.setActivo(true);
        }
        return destino.getId();
    }

    /** Copia de una sucursal a otra (también lo usa la consola al crear una sucursal). */
    @Transactional
    public CopiaCartaDto copiar(Long desdeId, Long haciaId, boolean insumosYRecetas) {
        Restaurante desde = restaurante(desdeId);
        Restaurante hacia = restaurante(haciaId);
        Plan plan = planes.findById(hacia.getPlanId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan no encontrado"));

        // Categorías: las que faltan, con su mismo orden.
        Map<String, Long> categoriaDestino = new HashMap<>();
        for (Categoria c : categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(haciaId)) {
            categoriaDestino.putIfAbsent(ReglasCopiaCarta.clave(c.getNombre()), c.getId());
        }
        Map<Long, Long> categoriaPorOrigen = new HashMap<>();
        int categoriasNuevas = 0;
        for (Categoria c : categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(desdeId)) {
            String clave = ReglasCopiaCarta.clave(c.getNombre());
            Long destino = categoriaDestino.get(clave);
            if (destino == null) {
                Categoria nueva = new Categoria();
                nueva.setRestauranteId(haciaId);
                nueva.setNombre(c.getNombre());
                nueva.setOrden(c.getOrden());
                nueva.setActivo(c.isActivo());
                nueva.setPasaPorCocina(c.isPasaPorCocina());
                nueva.setAreaId(areaEnDestino(c.getAreaId(), desdeId, haciaId));
                destino = categorias.save(nueva).getId();
                categoriaDestino.put(clave, destino);
                categoriasNuevas++;
            }
            categoriaPorOrigen.put(c.getId(), destino);
        }

        // Productos (y su foto): los que faltan, sin pasar el límite del plan.
        Set<String> productosDestino = new HashSet<>();
        productos.findByRestauranteIdOrderByNombreAsc(haciaId)
                .forEach(p -> productosDestino.add(ReglasCopiaCarta.clave(p.getNombre())));
        long cupoProductos = ReglasCopiaCarta.cupo(productos.countByRestauranteIdAndActivoTrue(haciaId),
                plan.getMaxProductos());
        List<Producto> origen = new ArrayList<>(productos.findByRestauranteIdOrderByNombreAsc(desdeId));
        origen.sort(Comparator.comparing(Producto::isActivo).reversed());
        Map<Long, Long> productoPorOrigen = new HashMap<>();
        int productosNuevos = 0;
        int fotosNuevas = 0;
        int repetidos = 0;
        int sinCupo = 0;
        for (Producto p : origen) {
            if (!productosDestino.add(ReglasCopiaCarta.clave(p.getNombre()))) {
                repetidos++;
                continue;
            }
            if (p.isActivo()) {
                if (cupoProductos <= 0) {
                    sinCupo++;
                    continue;
                }
                cupoProductos--;
            }
            Producto nuevo = new Producto();
            nuevo.setRestauranteId(haciaId);
            nuevo.setCategoriaId(categoriaPorOrigen.get(p.getCategoriaId()));
            nuevo.setNombre(p.getNombre());
            nuevo.setDescripcion(p.getDescripcion());
            nuevo.setPrecio(p.getPrecio());
            nuevo.setPreciosDia(p.getPreciosDia() == null ? null : new ArrayList<>(p.getPreciosDia()));
            nuevo.setActivo(p.isActivo());
            nuevo.setDescuentaInventario(p.isDescuentaInventario());
            nuevo = productos.save(nuevo);
            productoPorOrigen.put(p.getId(), nuevo.getId());
            productosNuevos++;

            ProductoFoto foto = fotos.findByRestauranteIdAndProductoId(desdeId, p.getId()).orElse(null);
            if (foto != null) {
                ProductoFoto copia = new ProductoFoto();
                copia.setRestauranteId(haciaId);
                copia.setProductoId(nuevo.getId());
                copia.setClave(FotosService.nuevaClave());
                copia.setTipo(foto.getTipo());
                copia.setDatos(foto.getDatos());
                copia.setAncho(foto.getAncho());
                copia.setAlto(foto.getAlto());
                copia.setActualizadoEn(Tiempo.ahora());
                fotos.save(copia);
                fotosNuevas++;
            }
        }

        int insumosNuevos = 0;
        int insumosSinCupo = 0;
        int recetasNuevas = 0;
        int recetasIncompletas = 0;
        if (insumosYRecetas) {
            // Insumos: los que faltan, con stock 0 (el inventario es de cada sucursal).
            Map<String, Long> insumoDestino = new HashMap<>();
            insumos.findByRestauranteIdOrderByNombreAsc(haciaId)
                    .forEach(i -> insumoDestino.putIfAbsent(ReglasCopiaCarta.clave(i.getNombre()), i.getId()));
            long cupoInsumos = ReglasCopiaCarta.cupo(insumos.countByRestauranteIdAndActivoTrue(haciaId),
                    plan.getMaxInsumos());
            Map<Long, Long> insumoPorOrigen = new HashMap<>();
            for (Insumo i : insumos.findByRestauranteIdOrderByNombreAsc(desdeId)) {
                String clave = ReglasCopiaCarta.clave(i.getNombre());
                Long destino = insumoDestino.get(clave);
                if (destino == null && i.isActivo()) {
                    if (cupoInsumos <= 0) {
                        insumosSinCupo++;
                        continue;
                    }
                    cupoInsumos--;
                    Insumo nuevo = new Insumo();
                    nuevo.setRestauranteId(haciaId);
                    nuevo.setCategoriaId(categoriaDeInsumo(i.getCategoriaId(), desdeId, haciaId));
                    // El costo viaja con el insumo (el proveedor no: cada sucursal tiene los suyos).
                    costosInsumo.copiarCosto(i, nuevo);
                    nuevo.setNombre(i.getNombre());
                    nuevo.setUnidad(i.getUnidad());
                    nuevo.setStockMinimo(i.getStockMinimo());
                    nuevo.setActivo(true);
                    destino = insumos.save(nuevo).getId();
                    insumoDestino.put(clave, destino);
                    insumosNuevos++;
                }
                if (destino != null) {
                    insumoPorOrigen.put(i.getId(), destino);
                }
            }

            // Recetas de los productos que se copiaron: solo si la sucursal tiene todos sus insumos.
            if (!productoPorOrigen.isEmpty()) {
                Map<Long, List<RecetaLinea>> porProducto = new HashMap<>();
                for (RecetaLinea linea : recetas.findByRestauranteIdAndProductoIdIn(desdeId, productoPorOrigen.keySet())) {
                    porProducto.computeIfAbsent(linea.getProductoId(), k -> new ArrayList<>()).add(linea);
                }
                for (Map.Entry<Long, List<RecetaLinea>> receta : porProducto.entrySet()) {
                    if (!receta.getValue().stream().allMatch(l -> insumoPorOrigen.containsKey(l.getInsumoId()))) {
                        recetasIncompletas++;
                        continue;
                    }
                    for (RecetaLinea l : receta.getValue()) {
                        RecetaLinea nueva = new RecetaLinea();
                        nueva.setRestauranteId(haciaId);
                        nueva.setProductoId(productoPorOrigen.get(receta.getKey()));
                        nueva.setInsumoId(insumoPorOrigen.get(l.getInsumoId()));
                        nueva.setCantidad(l.getCantidad());
                        recetas.save(nueva);
                    }
                    recetasNuevas++;
                }
            }
        }

        int gruposNuevos = copiarToppings(desdeId, haciaId, productoPorOrigen);

        return new CopiaCartaDto(desde.getNombre(), categoriasNuevas, productosNuevos, fotosNuevas, insumosNuevos,
                recetasNuevas, gruposNuevos, ReglasCopiaCarta.aviso(repetidos, sinCupo, plan.getMaxProductos(), insumosSinCupo,
                        plan.getMaxInsumos(), recetasIncompletas));
    }

    /** La categoría de insumos con el mismo nombre en la sucursal de destino (se crea si no la tiene). */
    private Long categoriaDeInsumo(Long categoriaOrigen, Long desdeId, Long haciaId) {
        if (categoriaOrigen == null) {
            return null;
        }
        CategoriaInsumo origen = categoriasInsumo.findByIdAndRestauranteId(categoriaOrigen, desdeId).orElse(null);
        if (origen == null) {
            return null;
        }
        return categoriasInsumo.findByRestauranteIdOrderByNombreAsc(haciaId).stream()
                .filter(c -> c.getNombre().equalsIgnoreCase(origen.getNombre()))
                .findFirst()
                .orElseGet(() -> {
                    CategoriaInsumo nueva = new CategoriaInsumo();
                    nueva.setRestauranteId(haciaId);
                    nueva.setNombre(origen.getNombre());
                    nueva.setCreadoEn(Tiempo.ahora());
                    return categoriasInsumo.save(nueva);
                })
                .getId();
    }

    /**
     * Los grupos de toppings: los que faltan se crean con sus opciones, y los productos recién copiados quedan con los
     * mismos grupos. Un grupo que ya existe en la sucursal (por nombre) no se toca.
     */
    private int copiarToppings(Long desdeId, Long haciaId, Map<Long, Long> productoPorOrigen) {
        Map<String, Long> grupoDestino = new HashMap<>();
        grupos.findByRestauranteIdOrderByIdAsc(haciaId)
                .forEach(g -> grupoDestino.putIfAbsent(ReglasCopiaCarta.clave(g.getNombre()), g.getId()));
        Map<Long, Long> grupoPorOrigen = new HashMap<>();
        int nuevos = 0;
        for (GrupoOpciones g : grupos.findByRestauranteIdOrderByIdAsc(desdeId)) {
            Long destino = grupoDestino.get(ReglasCopiaCarta.clave(g.getNombre()));
            if (destino == null) {
                GrupoOpciones nuevo = new GrupoOpciones();
                nuevo.setRestauranteId(haciaId);
                nuevo.setNombre(g.getNombre());
                nuevo.setMinimo(g.getMinimo());
                nuevo.setMaximo(g.getMaximo());
                nuevo.setCreadoEn(Tiempo.ahora());
                destino = grupos.save(nuevo).getId();
                for (Opcion o : opciones.findByRestauranteIdAndGrupoIdOrderByOrdenAscIdAsc(desdeId, g.getId())) {
                    Opcion copia = new Opcion();
                    copia.setRestauranteId(haciaId);
                    copia.setGrupoId(destino);
                    copia.setNombre(o.getNombre());
                    copia.setPrecio(o.getPrecio());
                    copia.setOrden(o.getOrden());
                    copia.setActivo(o.isActivo());
                    opciones.save(copia);
                }
                nuevos++;
            }
            grupoPorOrigen.put(g.getId(), destino);
        }
        for (ProductoGrupo asignado : asignados.findByRestauranteId(desdeId)) {
            Long producto = productoPorOrigen.get(asignado.getProductoId());
            Long grupo = grupoPorOrigen.get(asignado.getGrupoId());
            if (producto != null && grupo != null) {
                asignados.save(new ProductoGrupo(producto, grupo, haciaId));
            }
        }
        return nuevos;
    }

    private Restaurante restaurante(Long id) {
        return restaurantes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
    }
}
