package com.yuzu.backend.carta;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;

/** Las fotos de los platos: subirlas (el administrador), quitarlas y servirlas en la carta. */
@Service
public class FotosService {

    private static final SecureRandom AZAR = new SecureRandom();

    private final ProductoRepository productos;
    private final ProductoFotoRepository fotos;

    public FotosService(ProductoRepository productos, ProductoFotoRepository fotos) {
        this.productos = productos;
        this.fotos = fotos;
    }

    /** La ruta pública de una foto, para la carta y la configuración. */
    public static String ruta(String clave) {
        return clave == null ? null : "/api/fotos/" + clave;
    }

    /** Sube (o cambia) la foto de un plato. Se achica y se guarda como JPG; la clave cambia con cada foto. */
    @Transactional
    public FotoDto subir(Long productoId, byte[] datos) {
        Long restauranteId = SesionActual.restauranteId();
        exigirProducto(productoId, restauranteId);
        ProcesadorFotos.Foto lista = ProcesadorFotos.procesar(datos);

        ProductoFoto foto = fotos.findByRestauranteIdAndProductoId(restauranteId, productoId).orElseGet(ProductoFoto::new);
        foto.setRestauranteId(restauranteId);
        foto.setProductoId(productoId);
        foto.setClave(nuevaClave());
        foto.setTipo("image/jpeg");
        foto.setDatos(lista.jpg());
        foto.setAncho(lista.ancho());
        foto.setAlto(lista.alto());
        foto.setActualizadoEn(Tiempo.ahora());
        fotos.save(foto);
        return new FotoDto(ruta(foto.getClave()));
    }

    @Transactional
    public FotoDto quitar(Long productoId) {
        Long restauranteId = SesionActual.restauranteId();
        exigirProducto(productoId, restauranteId);
        fotos.findByRestauranteIdAndProductoId(restauranteId, productoId).ifPresent(fotos::delete);
        return new FotoDto(null);
    }

    /** Para servir la foto (público: la clave es imposible de adivinar). */
    @Transactional(readOnly = true)
    public Optional<ProductoFoto> porClave(String clave) {
        return ReglasFotos.claveValida(clave) ? fotos.findByClave(clave) : Optional.empty();
    }

    /** La ruta de la foto de cada plato del restaurante que tiene una. */
    @Transactional(readOnly = true)
    public Map<Long, String> rutasDe(Long restauranteId) {
        return fotos.clavesDe(restauranteId).stream()
                .collect(Collectors.toMap(ProductoFotoRepository.ClaveDeFoto::getProductoId, f -> ruta(f.getClave())));
    }

    @Transactional(readOnly = true)
    public String rutaDe(Long restauranteId, Long productoId) {
        return fotos.claveDe(restauranteId, productoId).map(FotosService::ruta).orElse(null);
    }

    private void exigirProducto(Long productoId, Long restauranteId) {
        productos.findByIdAndRestauranteId(productoId, restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado"));
    }

    /** Una clave nueva al azar para una foto (también la usa la copia de la carta entre sucursales). */
    public static String nuevaClave() {
        byte[] bytes = new byte[16];
        AZAR.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
