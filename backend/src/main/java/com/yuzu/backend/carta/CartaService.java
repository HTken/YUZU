package com.yuzu.backend.carta;

import com.yuzu.backend.catalogo.ReglasPrecio;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.Categoria;
import com.yuzu.backend.catalogo.CategoriaRepository;
import com.yuzu.backend.opciones.OpcionesService;
import com.yuzu.backend.opciones.ReglasOpciones;
import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.mesa.CodigosQr;
import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.negocio.DatosNegocio;
import com.yuzu.backend.negocio.DatosNegocioRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;

/**
 * La carta pública: lo que ve el comensal al escanear el QR de su mesa, sin iniciar sesión. Aquí el restaurante NO sale
 * de un token (no hay): sale de la mesa del código QR, y todo se busca con ese restaurante.
 */
@Service
public class CartaService {

    private static final String QR_INVALIDO = "Este código QR ya no es válido. Pide la carta al personal.";

    private final MesaRepository mesas;
    private final RestauranteRepository restaurantes;
    private final DatosNegocioRepository datosNegocio;
    private final CategoriaRepository categorias;
    private final ProductoRepository productos;
    private final FotosService fotos;
    private final LlamadasService llamadas;

    private final OpcionesService opciones;

    public CartaService(MesaRepository mesas, RestauranteRepository restaurantes, DatosNegocioRepository datosNegocio,
                        CategoriaRepository categorias, ProductoRepository productos, FotosService fotos,
                        LlamadasService llamadas, OpcionesService opciones) {
        this.mesas = mesas;
        this.restaurantes = restaurantes;
        this.datosNegocio = datosNegocio;
        this.categorias = categorias;
        this.productos = productos;
        this.fotos = fotos;
        this.llamadas = llamadas;
        this.opciones = opciones;
    }

    @Transactional(readOnly = true)
    public CartaDto carta(String codigo) {
        Mesa mesa = mesaDelCodigo(codigo);
        Long restauranteId = mesa.getRestauranteId();
        Restaurante restaurante = restaurantes.findById(restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QR_INVALIDO));
        DatosNegocio datos = datosNegocio.findById(restauranteId).orElse(null);

        Map<Long, String> fotosPorProducto = fotos.rutasDe(restauranteId);
        Map<Long, List<Producto>> porCategoria = productos.findByRestauranteIdOrderByNombreAsc(restauranteId).stream()
                .filter(Producto::isActivo)
                .collect(Collectors.groupingBy(Producto::getCategoriaId));
        Map<Long, List<ReglasOpciones.Grupo>> toppings = opciones.gruposPorProducto(restauranteId);

        List<CartaDto.CategoriaCartaDto> secciones = categorias.findByRestauranteIdOrderByOrdenAscNombreAsc(restauranteId)
                .stream()
                .filter(Categoria::isActivo)
                .filter(c -> porCategoria.containsKey(c.getId()))
                .map(c -> new CartaDto.CategoriaCartaDto(c.getId(), c.getNombre(), porCategoria.get(c.getId()).stream()
                        .sorted(Comparator.comparing(Producto::getNombre, String.CASE_INSENSITIVE_ORDER))
                        .map(p -> new CartaDto.ProductoCartaDto(p.getId(), p.getNombre(), p.getDescripcion(),
                                ReglasPrecio.hoy(p), fotosPorProducto.get(p.getId()),
                                gruposDeCarta(toppings.getOrDefault(p.getId(), List.of()))))
                        .toList()))
                .toList();

        return new CartaDto(restaurante.getNombre(), mesa.getNombre(),
                datos == null ? null : datos.getDireccion(), datos == null ? null : datos.getTelefono(), secciones);
    }

    private static List<CartaDto.GrupoCartaDto> gruposDeCarta(List<ReglasOpciones.Grupo> grupos) {
        return grupos.stream()
                .map(g -> new CartaDto.GrupoCartaDto(g.nombre(), g.minimo(), g.maximo(), g.opciones().stream()
                        .map(o -> new CartaDto.OpcionCartaDto(o.nombre(), o.precio()))
                        .toList()))
                .toList();
    }

    /** "Llamar al mozo" o "Pedir la cuenta" desde la carta. */
    @Transactional
    public LlamadaRespuestaDto llamar(String codigo, String tipo) {
        String tipoValido = ReglasCarta.tipo(tipo);
        return llamadas.registrar(mesaDelCodigo(codigo), tipoValido);
    }

    /** La mesa del QR: tiene que existir, estar activa y su restaurante no estar suspendido. */
    private Mesa mesaDelCodigo(String codigo) {
        if (!CodigosQr.valido(codigo)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, QR_INVALIDO);
        }
        Mesa mesa = mesas.findByCodigoQr(codigo)
                .filter(Mesa::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, QR_INVALIDO));
        boolean suspendido = restaurantes.findById(mesa.getRestauranteId())
                .map(r -> "SUSPENDIDO".equals(r.getEstado()))
                .orElse(true);
        if (suspendido) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "La carta de este local no está disponible por ahora. Pide la carta al personal.");
        }
        return mesa;
    }
}
