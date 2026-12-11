package com.yuzu.backend.restaurante;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.usuario.Usuario;

/**
 * Los grupos de sucursales (Mejora 12): qué restaurantes son del mismo dueño y a cuáles puede entrar cada usuario. Lo
 * usan el inicio de sesión, los clientes frecuentes (compartidos en el grupo), los informes y la copia de la carta.
 */
@Service
public class Sucursales {

    private final RestauranteRepository restaurantes;

    public Sucursales(RestauranteRepository restaurantes) {
        this.restaurantes = restaurantes;
    }

    /** El id de la principal del grupo del restaurante (el propio si no tiene sucursales). */
    @Transactional(readOnly = true)
    public Long principal(Long restauranteId) {
        Restaurante r = restaurante(restauranteId);
        return ReglasSucursales.principal(r.getId(), r.getSucursalDe());
    }

    /**
     * Con qué id se guardan los clientes frecuentes y el programa de puntos del restaurante: el de la principal, así son
     * los mismos en todas las sucursales.
     */
    @Transactional(readOnly = true)
    public Long cuentaClientes(Long restauranteId) {
        return principal(restauranteId);
    }

    /** Todos los restaurantes del grupo (la principal primero), o solo él si no tiene sucursales. */
    @Transactional(readOnly = true)
    public List<Restaurante> delGrupo(Long restauranteId) {
        Long principal = principal(restauranteId);
        return restaurantes.findByIdOrSucursalDeOrderByIdAsc(principal, principal);
    }

    /** Los ids del grupo (para consultar los consumos de un cliente en todas las sucursales). */
    @Transactional(readOnly = true)
    public List<Long> idsDelGrupo(Long restauranteId) {
        return delGrupo(restauranteId).stream().map(Restaurante::getId).toList();
    }

    /** Si el usuario puede entrar a ese restaurante (el suyo, o cualquiera de su grupo si es el dueño). */
    @Transactional(readOnly = true)
    public boolean puedeEntrar(Usuario usuario, Restaurante destino) {
        return ReglasSucursales.puedeEntrar(usuario.isActivo(), usuario.getRol(), usuario.isTodasLasSucursales(),
                usuario.getRestauranteId(), principal(usuario.getRestauranteId()), destino.getId(),
                ReglasSucursales.principal(destino.getId(), destino.getSucursalDe()));
    }

    /** Los restaurantes a los que puede entrar el usuario: todo su grupo si es el dueño; si no, solo el suyo. */
    @Transactional(readOnly = true)
    public List<Restaurante> accesibles(Usuario usuario) {
        if (usuario.isActivo() && "ADMIN".equals(usuario.getRol()) && usuario.isTodasLasSucursales()) {
            return delGrupo(usuario.getRestauranteId());
        }
        return List.of(restaurante(usuario.getRestauranteId()));
    }

    private Restaurante restaurante(Long id) {
        return restaurantes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
    }
}
