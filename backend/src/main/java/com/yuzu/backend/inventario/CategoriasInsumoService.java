package com.yuzu.backend.inventario;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

/** Las categorías de los insumos del restaurante de la sesión. */
@Service
public class CategoriasInsumoService {

    private final CategoriaInsumoRepository categorias;
    private final InsumoRepository insumos;

    public CategoriasInsumoService(CategoriaInsumoRepository categorias, InsumoRepository insumos) {
        this.categorias = categorias;
        this.insumos = insumos;
    }

    @Transactional(readOnly = true)
    public List<CategoriaInsumoDto> listar() {
        return categorias.findByRestauranteIdOrderByNombreAsc(SesionActual.restauranteId()).stream()
                .map(c -> new CategoriaInsumoDto(c.getId(), c.getNombre()))
                .toList();
    }

    @Transactional
    public List<CategoriaInsumoDto> crear(CategoriaInsumoRequest request) {
        CategoriaInsumo categoria = new CategoriaInsumo();
        categoria.setRestauranteId(SesionActual.restauranteId());
        categoria.setCreadoEn(Tiempo.ahora());
        guardar(categoria, request);
        return listar();
    }

    @Transactional
    public List<CategoriaInsumoDto> actualizar(Long id, CategoriaInsumoRequest request) {
        guardar(categoria(id), request);
        return listar();
    }

    /** Sus insumos no se borran: quedan sin categoría. */
    @Transactional
    public List<CategoriaInsumoDto> eliminar(Long id) {
        CategoriaInsumo categoria = categoria(id);
        insumos.findByRestauranteIdOrderByNombreAsc(categoria.getRestauranteId()).stream()
                .filter(i -> id.equals(i.getCategoriaId()))
                .forEach(i -> i.setCategoriaId(null));
        insumos.flush();
        categorias.delete(categoria);
        categorias.flush();
        return listar();
    }

    private void guardar(CategoriaInsumo categoria, CategoriaInsumoRequest request) {
        Long restauranteId = categoria.getRestauranteId();
        String nombre = request.nombre().strip().replaceAll("\\s+", " ");
        boolean repetido = categoria.getId() == null
                ? categorias.existsByRestauranteIdAndNombreIgnoreCase(restauranteId, nombre)
                : categorias.existsByRestauranteIdAndNombreIgnoreCaseAndIdNot(restauranteId, nombre, categoria.getId());
        if (repetido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes una categoría «" + nombre + "»");
        }

        List<Insumo> todos = insumos.findByRestauranteIdOrderByNombreAsc(restauranteId);
        Set<Long> propios = todos.stream().map(Insumo::getId).collect(Collectors.toSet());
        if (request.insumoIds() != null && !propios.containsAll(request.insumoIds())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Insumo no encontrado");
        }

        categoria.setNombre(nombre);
        Long id = categorias.save(categoria).getId();
        if (request.insumoIds() != null) {
            Set<Long> elegidos = Set.copyOf(request.insumoIds());
            for (Insumo insumo : todos) {
                if (elegidos.contains(insumo.getId())) {
                    insumo.setCategoriaId(id);
                } else if (id.equals(insumo.getCategoriaId())) {
                    insumo.setCategoriaId(null);
                }
            }
        }
    }

    private CategoriaInsumo categoria(Long id) {
        return categorias.findByIdAndRestauranteId(id, SesionActual.restauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));
    }
}
