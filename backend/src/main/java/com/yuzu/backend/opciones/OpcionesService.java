package com.yuzu.backend.opciones;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

/** Los toppings y opciones de la carta: se administran aquí y el pedido valida con esto lo que se elige. */
@Service
public class OpcionesService {

    /** Primero lo obligatorio (por ejemplo, el tamaño) y luego en el orden en que se crearon. */
    private static final Comparator<GrupoOpciones> ORDEN = Comparator
            .<GrupoOpciones, Boolean>comparing(g -> g.getMinimo() == 0)
            .thenComparing(GrupoOpciones::getId);

    private final GrupoOpcionesRepository grupos;
    private final OpcionRepository opciones;
    private final ProductoGrupoRepository asignados;
    private final ProductoRepository productos;

    public OpcionesService(GrupoOpcionesRepository grupos, OpcionRepository opciones, ProductoGrupoRepository asignados,
                           ProductoRepository productos) {
        this.grupos = grupos;
        this.opciones = opciones;
        this.asignados = asignados;
        this.productos = productos;
    }

    @Transactional(readOnly = true)
    public List<GrupoDto> listar() {
        Long restauranteId = SesionActual.restauranteId();
        Map<Long, List<Opcion>> porGrupo = opcionesPorGrupo(restauranteId);
        Map<Long, List<Long>> platos = asignados.findByRestauranteId(restauranteId).stream()
                .collect(Collectors.groupingBy(ProductoGrupo::getGrupoId,
                        Collectors.mapping(ProductoGrupo::getProductoId, Collectors.toList())));
        return grupos.findByRestauranteIdOrderByIdAsc(restauranteId).stream()
                .sorted(ORDEN)
                .map(g -> new GrupoDto(g.getId(), g.getNombre(), g.getMinimo(), g.getMaximo(),
                        porGrupo.getOrDefault(g.getId(), List.of()).stream()
                                .map(o -> new OpcionDto(o.getId(), o.getNombre(), o.getPrecio(), o.isActivo()))
                                .toList(),
                        platos.getOrDefault(g.getId(), List.of())))
                .toList();
    }

    @Transactional
    public List<GrupoDto> crear(GrupoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        GrupoOpciones grupo = new GrupoOpciones();
        grupo.setRestauranteId(restauranteId);
        grupo.setCreadoEn(Tiempo.ahora());
        guardar(grupo, request);
        return listar();
    }

    @Transactional
    public List<GrupoDto> actualizar(Long id, GrupoRequest request) {
        guardar(grupo(id), request);
        return listar();
    }

    @Transactional
    public List<GrupoDto> eliminar(Long id) {
        GrupoOpciones grupo = grupo(id);
        Long restauranteId = grupo.getRestauranteId();
        asignados.deleteAll(asignados.findByRestauranteIdAndGrupoId(restauranteId, id));
        opciones.deleteAll(opciones.findByRestauranteIdAndGrupoIdOrderByOrdenAscIdAsc(restauranteId, id));
        opciones.flush();
        grupos.delete(grupo);
        grupos.flush();
        return listar();
    }

    /** Lo elegido al pedir ese plato, ya revisado (ver ReglasOpciones). */
    @Transactional(readOnly = true)
    public List<OpcionElegida> elegir(Long restauranteId, Long productoId, List<Long> ids) {
        Set<Long> suyos = asignados.findByRestauranteIdAndProductoId(restauranteId, productoId).stream()
                .map(ProductoGrupo::getGrupoId)
                .collect(Collectors.toSet());
        if (suyos.isEmpty()) {
            return ReglasOpciones.elegir(List.of(), ids);
        }
        Map<Long, List<Opcion>> porGrupo = opcionesPorGrupo(restauranteId);
        return ReglasOpciones.elegir(grupos.findByRestauranteIdOrderByIdAsc(restauranteId).stream()
                .filter(g -> suyos.contains(g.getId()))
                .sorted(ORDEN)
                .map(g -> disponible(g, porGrupo))
                .filter(g -> !g.opciones().isEmpty())
                .toList(), ids);
    }

    /** Para la carta pública: los grupos de cada plato, con lo disponible. */
    @Transactional(readOnly = true)
    public Map<Long, List<ReglasOpciones.Grupo>> gruposPorProducto(Long restauranteId) {
        Map<Long, List<Opcion>> porGrupo = opcionesPorGrupo(restauranteId);
        Map<Long, ReglasOpciones.Grupo> porId = new LinkedHashMap<>();
        grupos.findByRestauranteIdOrderByIdAsc(restauranteId).stream()
                .sorted(ORDEN)
                .forEach(g -> porId.put(g.getId(), disponible(g, porGrupo)));
        Map<Long, Set<Long>> porProducto = new HashMap<>();
        asignados.findByRestauranteId(restauranteId)
                .forEach(a -> porProducto.computeIfAbsent(a.getProductoId(), k -> new HashSet<>()).add(a.getGrupoId()));
        Map<Long, List<ReglasOpciones.Grupo>> resultado = new HashMap<>();
        porProducto.forEach((producto, suyos) -> resultado.put(producto, porId.entrySet().stream()
                .filter(e -> suyos.contains(e.getKey()) && !e.getValue().opciones().isEmpty())
                .map(Map.Entry::getValue)
                .toList()));
        return resultado;
    }

    // ------------------------------------------------------- ayudas

    private void guardar(GrupoOpciones grupo, GrupoRequest request) {
        Long restauranteId = grupo.getRestauranteId();
        // Se revisa todo antes de tocar nada.
        String nombre = ReglasOpciones.nombre(request.nombre(), ReglasOpciones.NOMBRE_GRUPO_MAXIMO, "del grupo");
        boolean repetido = grupo.getId() == null
                ? grupos.existsByRestauranteIdAndNombreIgnoreCase(restauranteId, nombre)
                : grupos.existsByRestauranteIdAndNombreIgnoreCaseAndIdNot(restauranteId, nombre, grupo.getId());
        if (repetido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes un grupo llamado «" + nombre + "»");
        }
        ReglasOpciones.cuantas(request.minimo(), request.maximo(), request.opciones().size());

        Set<String> nombres = new HashSet<>();
        List<Opcion> anteriores = grupo.getId() == null ? List.of()
                : opciones.findByRestauranteIdAndGrupoIdOrderByOrdenAscIdAsc(restauranteId, grupo.getId());
        Map<Long, Opcion> porId = anteriores.stream().collect(Collectors.toMap(Opcion::getId, Function.identity()));
        List<Opcion> finales = new ArrayList<>();
        for (GrupoRequest.Linea linea : request.opciones()) {
            String suNombre = ReglasOpciones.nombre(linea.nombre(), ReglasOpciones.NOMBRE_OPCION_MAXIMO,
                    "de cada opción");
            if (!nombres.add(suNombre.toLowerCase())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hay dos opciones «" + suNombre + "»");
            }
            Opcion opcion = linea.id() == null ? new Opcion() : porId.remove(linea.id());
            if (opcion == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Opción no encontrada");
            }
            opcion.setRestauranteId(restauranteId);
            opcion.setNombre(suNombre);
            opcion.setPrecio(ReglasOpciones.precio(linea.precio()));
            opcion.setActivo(linea.activo() == null || linea.activo());
            opcion.setOrden(finales.size());
            finales.add(opcion);
        }
        List<Long> platos = request.productoIds() == null ? List.of()
                : request.productoIds().stream().distinct().toList();
        Set<Long> delRestaurante = productos.findByRestauranteIdOrderByNombreAsc(restauranteId).stream()
                .map(Producto::getId)
                .collect(Collectors.toSet());
        if (!delRestaurante.containsAll(platos)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado");
        }

        grupo.setNombre(nombre);
        grupo.setMinimo(request.minimo());
        grupo.setMaximo(request.maximo());
        Long grupoId = grupos.save(grupo).getId();
        finales.forEach(o -> o.setGrupoId(grupoId));
        opciones.saveAll(finales);
        opciones.deleteAll(porId.values());

        List<ProductoGrupo> antes = asignados.findByRestauranteIdAndGrupoId(restauranteId, grupoId);
        Set<Long> yaEstaban = antes.stream().map(ProductoGrupo::getProductoId).collect(Collectors.toSet());
        asignados.deleteAll(antes.stream().filter(a -> !platos.contains(a.getProductoId())).toList());
        asignados.saveAll(platos.stream()
                .filter(p -> !yaEstaban.contains(p))
                .map(p -> new ProductoGrupo(p, grupoId, restauranteId))
                .toList());
    }

    private GrupoOpciones grupo(Long id) {
        return grupos.findByIdAndRestauranteId(id, SesionActual.restauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Grupo no encontrado"));
    }

    private Map<Long, List<Opcion>> opcionesPorGrupo(Long restauranteId) {
        return opciones.findByRestauranteIdOrderByOrdenAscIdAsc(restauranteId).stream()
                .collect(Collectors.groupingBy(Opcion::getGrupoId));
    }

    private static ReglasOpciones.Grupo disponible(GrupoOpciones grupo, Map<Long, List<Opcion>> porGrupo) {
        return new ReglasOpciones.Grupo(grupo.getNombre(), grupo.getMinimo(), grupo.getMaximo(),
                porGrupo.getOrDefault(grupo.getId(), List.of()).stream()
                        .filter(Opcion::isActivo)
                        .map(o -> new ReglasOpciones.Disponible(o.getId(), o.getNombre(), o.getPrecio()))
                        .toList());
    }
}
