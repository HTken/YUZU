package com.yuzu.backend.impresion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.Categoria;
import com.yuzu.backend.catalogo.CategoriaRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

/** Las áreas donde se preparan las cosas. La Cocina (id 0) está siempre; el administrador crea las demás. */
@Service
public class AreasService {

    private final AreaPreparacionRepository areas;
    private final CategoriaRepository categorias;

    public AreasService(AreaPreparacionRepository areas, CategoriaRepository categorias) {
        this.areas = areas;
        this.categorias = categorias;
    }

    @Transactional(readOnly = true)
    public List<AreaDto> listar() {
        return listar(SesionActual.restauranteId());
    }

    /** La Cocina primero y luego las demás, con cuántas categorías se preparan en cada una. */
    @Transactional(readOnly = true)
    public List<AreaDto> listar(Long restauranteId) {
        Map<Long, Integer> usos = new HashMap<>();
        for (Categoria c : categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(restauranteId)) {
            if (c.isPasaPorCocina()) {
                usos.merge(c.getAreaId() == null ? 0L : c.getAreaId(), 1, Integer::sum);
            }
        }
        List<AreaDto> lista = new ArrayList<>();
        lista.add(new AreaDto(0, ReglasImpresion.COCINA, true, usos.getOrDefault(0L, 0)));
        for (AreaPreparacion a : areas.findByRestauranteIdOrderByIdAsc(restauranteId)) {
            lista.add(new AreaDto(a.getId(), a.getNombre(), a.isActivo(), usos.getOrDefault(a.getId(), 0)));
        }
        return lista;
    }

    @Transactional
    public List<AreaDto> crear(AreaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        String nombre = ReglasImpresion.nombreArea(request.nombre());
        List<AreaPreparacion> actuales = areas.findByRestauranteIdOrderByIdAsc(restauranteId);
        exigirNombreLibre(actuales, nombre, null);
        if (actuales.size() >= ReglasImpresion.MAX_AREAS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Se pueden crear hasta " + ReglasImpresion.MAX_AREAS + " áreas además de la Cocina. "
                            + "Cambia el nombre de una que no uses.");
        }
        AreaPreparacion area = new AreaPreparacion();
        area.setRestauranteId(restauranteId);
        area.setNombre(nombre);
        area.setCreadoEn(Tiempo.ahora());
        areas.save(area);
        return listar(restauranteId);
    }

    @Transactional
    public List<AreaDto> cambiar(Long id, AreaRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        AreaPreparacion area = areas.findByIdAndRestauranteId(id, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Área no encontrada"));
        String nombre = ReglasImpresion.nombreArea(request.nombre());
        exigirNombreLibre(areas.findByRestauranteIdOrderByIdAsc(restauranteId), nombre, id);
        boolean activo = request.activo() == null ? area.isActivo() : request.activo();
        if (area.isActivo() && !activo) {
            long usan = categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(restauranteId).stream()
                    .filter(c -> c.isPasaPorCocina() && id.equals(c.getAreaId()))
                    .count();
            if (usan > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        (usan == 1 ? "Hay 1 categoría que se prepara en " : "Hay " + usan + " categorías que se preparan en ")
                                + area.getNombre() + ". Cámbialas en Configuración > Productos y vuelve a intentarlo.");
            }
        }
        area.setNombre(nombre);
        area.setActivo(activo);
        areas.save(area);
        return listar(restauranteId);
    }

    private static void exigirNombreLibre(List<AreaPreparacion> actuales, String nombre, Long menos) {
        boolean repetido = actuales.stream()
                .anyMatch(a -> !a.getId().equals(menos) && a.getNombre().equalsIgnoreCase(nombre));
        if (repetido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay un área que se llama " + nombre);
        }
    }
}
