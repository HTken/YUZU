package com.yuzu.backend.inventario;

import java.util.Comparator;
import com.yuzu.backend.compra.ProveedorRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.suscripcion.SuscripcionService;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Insumos y su stock. El restaurante sale siempre del token (SesionActual) y todas las búsquedas lo incluyen:
 * lo que pertenece a otro restaurante responde "no encontrado".
 * El stock nunca se edita directamente: solo cambia registrando un movimiento, y cada movimiento queda guardado.
 */
@Service
public class InventarioService {

    private final InsumoRepository insumos;
    private final MovimientoInsumoRepository movimientos;
    private final RecetaRepository recetas;
    private final UsuarioRepository usuarios;
    private final SuscripcionService suscripcion;
    private final CategoriaInsumoRepository categorias;
    private final CostosInsumoService costos;
    private final ProveedorRepository proveedores;

    public InventarioService(InsumoRepository insumos,
                             MovimientoInsumoRepository movimientos,
                             RecetaRepository recetas,
                             UsuarioRepository usuarios,
                             SuscripcionService suscripcion,
                             CategoriaInsumoRepository categorias,
                             CostosInsumoService costos, ProveedorRepository proveedores) {
        this.insumos = insumos;
        this.movimientos = movimientos;
        this.recetas = recetas;
        this.usuarios = usuarios;
        this.suscripcion = suscripcion;
        this.categorias = categorias;
        this.costos = costos;
        this.proveedores = proveedores;
    }

    /** "¿Cómo lo compras?", la merma y el proveedor. Si no viene, no se toca nada. */
    private void aplicarCosto(Insumo insumo, CostoInsumoRequest costo) {
        if (costo == null) {
            return;
        }
        if ((costo.cantidad() == null) != (costo.total() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Para saber el costo escribe las dos cosas: cuánto trae y cuánto te costó.");
        }
        if (costo.proveedorId() != null) {
            proveedores.findByIdAndRestauranteId(costo.proveedorId(), insumo.getRestauranteId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proveedor no encontrado"));
        }
        insumo.setProveedorId(costo.proveedorId());
        String presentacion = costo.presentacion() == null ? "" : costo.presentacion().strip();
        insumo.setPresentacion(presentacion.isEmpty() ? null : presentacion);
        BigDecimal merma = costo.mermaPct() == null ? BigDecimal.ZERO : costo.mermaPct();

        if (costo.cantidad() == null) {
            insumo.setMermaPct(merma);
            insumo.setPresentacionCantidad(null);
            insumo.setPresentacionCosto(null);
            insumo.setCostoEn(null);
            return;
        }
        BigDecimal cantidad = ReglasStock.cantidad(costo.cantidad(), insumo.getUnidad(), "Lo que trae");
        // Si es lo mismo que ya vale (lo escrito antes o la última compra), no cambia quién manda.
        ReglasCosto.Vigente actual = insumo.getId() == null ? null : costos.vigente(insumo);
        insumo.setMermaPct(merma);
        if (actual != null && actual.cantidad().compareTo(cantidad) == 0
                && actual.total().compareTo(costo.total()) == 0) {
            return;
        }
        insumo.setPresentacionCantidad(cantidad);
        insumo.setPresentacionCosto(costo.total());
        insumo.setCostoEn(Tiempo.ahora());
    }

    /** La categoría elegida, que tiene que ser de este restaurante (o ninguna). */
    private Long categoria(Long restauranteId, Long id) {
        if (id == null) {
            return null;
        }
        return categorias.findByIdAndRestauranteId(id, restauranteId)
                .map(CategoriaInsumo::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));
    }

    @Transactional(readOnly = true)
    public List<InsumoDto> listar() {
        Long restauranteId = SesionActual.restauranteId();
        // Con movimientos o dentro de una receta, la unidad de medida ya no se puede cambiar.
        Set<Long> unidadFija = new HashSet<>(movimientos.insumosConMovimientos(restauranteId));
        unidadFija.addAll(recetas.insumosEnRecetas(restauranteId));

        return insumos.findByRestauranteIdOrderByNombreAsc(restauranteId).stream()
                .map(i -> InsumoDto.desde(i, unidadFija.contains(i.getId())))
                .toList();
    }

    @Transactional
    public InsumoDto crear(InsumoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        String nombre = request.nombre().trim();
        String unidad = unidad(request.unidad());

        BigDecimal minimo = ReglasStock.cantidad(request.stockMinimo(), unidad, "El stock mínimo");
        BigDecimal inicial = request.stockInicial() == null
                ? BigDecimal.ZERO.setScale(3)
                : ReglasStock.cantidad(request.stockInicial(), unidad, "El stock inicial");

        if (insumos.existsByRestauranteIdAndNombreIgnoreCase(restauranteId, nombre)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes un insumo con ese nombre");
        }
        if (request.activo()) {
            suscripcion.exigirCupoDeInsumos(restauranteId);
        }

        Insumo insumo = new Insumo();
        insumo.setRestauranteId(restauranteId);
        insumo.setNombre(nombre);
        insumo.setUnidad(unidad);
        insumo.setStockMinimo(minimo);
        insumo.setStockActual(inicial);
        insumo.setActivo(request.activo());
        insumo.setCategoriaId(categoria(restauranteId, request.categoriaId()));
        aplicarCosto(insumo, request.costo());
        insumos.save(insumo);

        // Lo que ya había en el local queda como el primer movimiento, para que el historial cuadre desde el inicio.
        boolean conStock = inicial.signum() > 0;
        if (conStock) {
            guardarMovimiento(insumo, MovimientoInsumo.AJUSTE, inicial, inicial, null, "Stock inicial");
        }
        return InsumoDto.desde(insumo, conStock);
    }

    @Transactional
    public InsumoDto actualizar(Long id, InsumoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        // Se bloquea primero para no cambiar la unidad mientras alguien registra un movimiento.
        Insumo insumo = insumos.bloquearPorId(id, restauranteId).orElseThrow(this::noEncontrado);

        String nombre = request.nombre().trim();
        String unidad = unidad(request.unidad());
        BigDecimal minimo = ReglasStock.cantidad(request.stockMinimo(), unidad, "El stock mínimo");

        if (insumos.existsByRestauranteIdAndNombreIgnoreCaseAndIdNot(restauranteId, nombre, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes un insumo con ese nombre");
        }

        // Si ya tiene movimientos o está en una receta, cambiar la unidad (de kg a g, por ejemplo)
        // dejaría mal el stock y las recetas.
        boolean unidadFija = movimientos.existsByRestauranteIdAndInsumoId(restauranteId, id)
                || recetas.existsByRestauranteIdAndInsumoId(restauranteId, id);
        if (unidadFija && !unidad.equals(insumo.getUnidad())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede cambiar la unidad de un insumo que ya tiene movimientos o está en una receta. "
                            + "Crea otro insumo con la unidad correcta y desactiva este.");
        }

        // Volver a activar un insumo también consume un cupo del plan.
        if (request.activo() && !insumo.isActivo()) {
            suscripcion.exigirCupoDeInsumos(restauranteId);
        }

        insumo.setNombre(nombre);
        insumo.setUnidad(unidad);
        insumo.setStockMinimo(minimo);
        insumo.setActivo(request.activo());
        insumo.setCategoriaId(categoria(restauranteId, request.categoriaId()));
        aplicarCosto(insumo, request.costo());
        insumos.save(insumo);
        return InsumoDto.desde(insumo, unidadFija);
    }

    /**
     * Registra una entrada, salida, merma o ajuste y devuelve el insumo con su nuevo stock.
     * El ajuste (corregir el stock después de contar) solo lo hace el administrador.
     */
    @Transactional
    public InsumoDto registrarMovimiento(Long insumoId, MovimientoInsumoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        String tipo = tipo(request.tipo());

        if (MovimientoInsumo.AJUSTE.equals(tipo) && !SesionActual.tieneRol("ADMIN")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Solo el administrador puede ajustar el stock después de un conteo");
        }

        // Lo primero que se lee: así el stock que se ve es el definitivo, aunque otro movimiento esté en curso.
        Insumo insumo = insumos.bloquearPorId(insumoId, restauranteId).orElseThrow(this::noEncontrado);
        if (!insumo.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este insumo está inactivo. Actívalo para registrar movimientos.");
        }

        BigDecimal cantidad = ReglasStock.cantidad(request.cantidad(), insumo.getUnidad(), "La cantidad");
        String nota = limpiar(request.nota());
        if (MovimientoInsumo.MERMA.equals(tipo) && nota == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cuenta qué pasó con la merma (por ejemplo: se malogró, se cayó, venció)");
        }

        BigDecimal cambio = ReglasStock.cambio(tipo, insumo.getStockActual(), cantidad, insumo.getUnidad());
        BigDecimal nuevo = insumo.getStockActual().add(cambio);

        BigDecimal costo = null;
        if (MovimientoInsumo.ENTRADA.equals(tipo) && request.costoTotal() != null) {
            costo = request.costoTotal().setScale(2, RoundingMode.HALF_UP);
        }

        insumo.setStockActual(nuevo);
        insumos.save(insumo);
        guardarMovimiento(insumo, tipo, cambio, nuevo, costo, nota);
        return InsumoDto.desde(insumo, true);
    }

    /**
     * Lo que llegó en una compra a un proveedor: sube el stock (una ENTRADA con su costo y la compra de donde salió).
     * Quien llama ya validó la compra; aquí se revisa el insumo y que la cantidad tenga sentido para su unidad.
     */
    @Transactional
    public void entradaDeCompra(Long restauranteId, Long insumoId, BigDecimal cantidad, BigDecimal costo,
                                Long compraId, String nota) {
        Insumo insumo = insumos.bloquearPorId(insumoId, restauranteId).orElseThrow(this::noEncontrado);
        if (!insumo.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El insumo " + insumo.getNombre() + " está inactivo. Actívalo en Inventario para comprarlo.");
        }
        BigDecimal c = ReglasStock.cantidad(cantidad, insumo.getUnidad(), "La cantidad de " + insumo.getNombre());
        BigDecimal cambio = ReglasStock.cambio(MovimientoInsumo.ENTRADA, insumo.getStockActual(), c,
                insumo.getUnidad());
        BigDecimal nuevo = insumo.getStockActual().add(cambio);
        insumo.setStockActual(nuevo);
        insumos.save(insumo);
        MovimientoInsumo m = guardarMovimiento(insumo, MovimientoInsumo.ENTRADA, cambio, nuevo, costo, nota);
        m.setCompraId(compraId);
        movimientos.save(m);
    }

    /**
     * Se anuló una compra: lo que entró vuelve a salir. Si parte ya se usó (no queda tanto stock), no se puede anular
     * así: primero hay que corregir el stock con un conteo (ajuste).
     */
    @Transactional
    public void salidaPorCompraAnulada(Long restauranteId, Long insumoId, BigDecimal cantidad, Long compraId,
                                       String nota) {
        Insumo insumo = insumos.bloquearPorId(insumoId, restauranteId).orElseThrow(this::noEncontrado);
        if (cantidad.compareTo(insumo.getStockActual()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede anular: de " + insumo.getNombre()
                    + " ya se usó parte de lo comprado (quedan " + ReglasStock.texto(insumo.getStockActual()) + " y la "
                    + "compra fue de " + ReglasStock.texto(cantidad) + "). Corrige primero el stock con un ajuste en "
                    + "Inventario.");
        }
        BigDecimal nuevo = insumo.getStockActual().subtract(cantidad);
        insumo.setStockActual(nuevo);
        insumos.save(insumo);
        MovimientoInsumo m = guardarMovimiento(insumo, MovimientoInsumo.SALIDA, cantidad.negate(), nuevo, null, nota);
        m.setCompraId(compraId);
        movimientos.save(m);
    }

    /** Conteo físico: ajusta de una vez los insumos cuyo stock no coincide con lo contado. */
    @Transactional
    public ConteoDto contar(ConteoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        Set<Long> vistos = new HashSet<>();
        // En orden de id, como al cobrar: así un conteo y una venta no se bloquean entre sí.
        List<ConteoRequest.Linea> lineas = request.lineas().stream()
                .sorted(Comparator.comparing(ConteoRequest.Linea::insumoId))
                .toList();
        int ajustados = 0;
        for (ConteoRequest.Linea linea : lineas) {
            if (!vistos.add(linea.insumoId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hay un insumo repetido en el conteo");
            }
            Insumo insumo = insumos.bloquearPorId(linea.insumoId(), restauranteId).orElseThrow(this::noEncontrado);
            if (!insumo.isActivo()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El insumo " + insumo.getNombre() + " está inactivo. Actívalo para contarlo.");
            }
            BigDecimal contado = ReglasStock.cantidad(linea.contado(), insumo.getUnidad(),
                    "Lo contado de " + insumo.getNombre());
            if (contado.compareTo(insumo.getStockActual()) == 0) {
                continue;
            }
            BigDecimal cambio = contado.subtract(insumo.getStockActual());
            insumo.setStockActual(contado);
            insumos.save(insumo);
            guardarMovimiento(insumo, MovimientoInsumo.AJUSTE, cambio, contado, null, "Conteo físico");
            ajustados++;
        }
        return new ConteoDto(lineas.size(), ajustados);
    }

    @Transactional(readOnly = true)
    public List<MovimientoInsumoDto> historial(Long insumoId) {
        Long restauranteId = SesionActual.restauranteId();
        insumos.findByIdAndRestauranteId(insumoId, restauranteId).orElseThrow(this::noEncontrado);

        return movimientos.findTop30ByRestauranteIdAndInsumoIdOrderByIdDesc(restauranteId, insumoId).stream()
                .map(MovimientoInsumoDto::desde)
                .toList();
    }

    // ------------------------------------------------------------------- ayudas

    private MovimientoInsumo guardarMovimiento(Insumo insumo, String tipo, BigDecimal cambio,
                                               BigDecimal stockResultante, BigDecimal costo, String nota) {
        MovimientoInsumo m = new MovimientoInsumo();
        m.setRestauranteId(insumo.getRestauranteId());
        m.setInsumoId(insumo.getId());
        m.setTipo(tipo);
        m.setCantidad(cambio);
        m.setStockResultante(stockResultante);
        m.setCostoTotal(costo);
        m.setNota(nota);
        m.setRegistradoPor(operador(insumo.getRestauranteId()));
        m.setCreadoEn(Tiempo.ahora());
        return movimientos.save(m);
    }

    private String operador(Long restauranteId) {
        return usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .map(u -> u.getNombre())
                .orElseGet(SesionActual::usuario);
    }

    private static String unidad(String texto) {
        String unidad = texto.trim().toUpperCase(Locale.ROOT);
        if (!Insumo.UNIDADES.contains(unidad)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La unidad de medida no es válida");
        }
        return unidad;
    }

    private static String tipo(String texto) {
        String tipo = texto.trim().toUpperCase(Locale.ROOT);
        if (!MovimientoInsumo.TIPOS.contains(tipo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El tipo de movimiento no es válido");
        }
        return tipo;
    }

    /** La nota sin espacios de más; si queda vacía, no se guarda nada. */
    private static String limpiar(String nota) {
        if (nota == null || nota.isBlank()) {
            return null;
        }
        return nota.trim();
    }

    private ResponseStatusException noEncontrado() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Insumo no encontrado");
    }
}
