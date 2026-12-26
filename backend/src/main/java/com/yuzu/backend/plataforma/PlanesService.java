package com.yuzu.backend.plataforma;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.pago.CulqiSuscripcion;
import com.yuzu.backend.pago.CulqiSuscripcionService;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.plan.ReglasPlanes;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.suscripcion.AvisoVencimientoService;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Los planes desde la consola de YUZU: crearlos y cambiarlos (nombre, precio, límites y si se venden).
 *
 * Decisiones del dueño (Mejora 10): si cambia el precio, a los restaurantes que pagan con cobro automático se les
 * cancela en Culqi (Culqi seguiría cobrando el monto anterior) y en "Mi plan" se les pide activarlo de nuevo; si baja un
 * límite y un restaurante ya tiene más, se avisa antes y se deja guardar (se queda con lo que tiene, pero no puede
 * agregar más).
 *
 * Ojo: cambiar el plan y cancelar en Culqi NO es una sola transacción. Lo de Culqi no se puede deshacer, así que primero
 * se guarda el plan y después se cancela cada cobro; el que falle queda "por cancelar" y se puede reintentar.
 */
@Service
public class PlanesService {

    private static final Logger log = LoggerFactory.getLogger(PlanesService.class);

    private final PlanRepository planes;
    private final RestauranteRepository restaurantes;
    private final UsuarioRepository usuarios;
    private final ProductoRepository productos;
    private final MesaRepository mesas;
    private final InsumoRepository insumos;
    private final CulqiSuscripcionService cobros;
    private final AvisoVencimientoService avisos;
    private final TransactionTemplate transaccion;

    public PlanesService(PlanRepository planes, RestauranteRepository restaurantes, UsuarioRepository usuarios,
                         ProductoRepository productos, MesaRepository mesas, InsumoRepository insumos,
                         CulqiSuscripcionService cobros, AvisoVencimientoService avisos,
                         PlatformTransactionManager transacciones) {
        this.planes = planes;
        this.restaurantes = restaurantes;
        this.usuarios = usuarios;
        this.productos = productos;
        this.mesas = mesas;
        this.insumos = insumos;
        this.cobros = cobros;
        this.avisos = avisos;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** Todos los planes (los que se venden y los que no), del más barato al más caro. */
    public List<PlanDto> listar() {
        List<Restaurante> todos = restaurantes.findAll();
        Map<Long, List<Restaurante>> porPlan = todos.stream().collect(Collectors.groupingBy(Restaurante::getPlanId));
        Map<Long, CulqiSuscripcion> activos = cobros.activasDe(todos.stream().map(Restaurante::getId).toList())
                .stream().collect(Collectors.toMap(CulqiSuscripcion::getRestauranteId, Function.identity()));
        return planes.findAll().stream()
                .sorted(Comparator.comparing(Plan::getPrecioMensual).thenComparing(Plan::getId))
                .map(p -> {
                    List<Restaurante> suyos = porPlan.getOrDefault(p.getId(), List.of());
                    List<CulqiSuscripcion> susCobros = suyos.stream().map(r -> activos.get(r.getId()))
                            .filter(c -> c != null).toList();
                    long porCancelar = susCobros.stream().filter(c -> conOtroPrecio(c, p)).count();
                    return PlanDto.desde(p, suyos.size(), susCobros.size(), (int) porCancelar);
                })
                .toList();
    }

    public PlanDto crear(PlanRequest request) {
        ReglasPlanes.Datos datos = datos(request);
        Plan guardado = transaccion.execute(t -> {
            List<Plan> existentes = planes.findAll();
            exigirNombreLibre(existentes, datos.nombre(), null);
            Plan plan = new Plan();
            plan.setCodigo(ReglasPlanes.codigoNuevo(datos.nombre(), existentes.stream().map(Plan::getCodigo).toList()));
            copiar(datos, plan);
            plan.setActivo(request.activo() == null || request.activo());
            marcarCambio(plan);
            return planes.save(plan);
        });
        log.info("{} creó el plan {} ({})", SesionActual.usuario(), guardado.getNombre(), guardado.getCodigo());
        return PlanDto.desde(guardado, 0, 0, 0);
    }

    /** Qué pasaría al guardar estos cambios (no cambia nada). */
    public ImpactoPlanDto impacto(Long id, PlanRequest request) {
        ReglasPlanes.Datos datos = datos(request);
        Plan plan = plan(id);
        List<Restaurante> suyos = restaurantes.findByPlanIdOrderByNombreAsc(id);
        boolean cambiaPrecio = ReglasPlanes.cambiaPrecio(plan.getPrecioMensual(), datos.precio());

        List<String> aCancelar = new ArrayList<>();
        if (cambiaPrecio) {
            Map<Long, CulqiSuscripcion> activos = activosDe(suyos);
            for (Restaurante r : suyos) {
                CulqiSuscripcion c = activos.get(r.getId());
                if (c != null && conOtroPrecio(c, datos.precio())) {
                    aCancelar.add(r.getNombre());
                }
            }
        }

        List<ImpactoPlanDto.ExcesoDto> excesos = new ArrayList<>();
        for (Restaurante r : suyos) {
            List<ReglasPlanes.Exceso> suyosExcesos = ReglasPlanes.excesos(uso(r.getId()), datos);
            if (!suyosExcesos.isEmpty()) {
                excesos.add(new ImpactoPlanDto.ExcesoDto(r.getId(), r.getNombre(),
                        suyosExcesos.stream().map(ReglasPlanes.Exceso::texto).toList()));
            }
        }
        boolean dejaDeVenderse = plan.isActivo() && request.activo() != null && !request.activo();
        return new ImpactoPlanDto(suyos.size(), cambiaPrecio, plan.getPrecioMensual(), datos.precio(), aCancelar,
                excesos, dejaDeVenderse);
    }

    public ResultadoPlanDto actualizar(Long id, PlanRequest request) {
        ReglasPlanes.Datos datos = datos(request);
        BigDecimal[] precioAnterior = new BigDecimal[1];
        Plan guardado = transaccion.execute(t -> {
            Plan plan = planes.bloquearPorId(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan no encontrado"));
            List<Plan> todos = planes.findAll();
            exigirNombreLibre(todos, datos.nombre(), id);
            boolean activo = request.activo() == null ? plan.isActivo() : request.activo();
            if (plan.isActivo() && !activo && todos.stream().noneMatch(p -> p.isActivo() && !p.getId().equals(id))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Tiene que quedar al menos un plan a la venta, para poder crear restaurantes. Crea o activa "
                                + "otro plan antes de dejar de vender este.");
            }
            precioAnterior[0] = plan.getPrecioMensual();
            if (ReglasPlanes.cambiaPrecio(plan.getPrecioMensual(), datos.precio())) {
                // En Culqi cada plan tiene un monto fijo: el próximo cobro automático usará uno nuevo.
                plan.setCulqiPlanId(null);
            }
            copiar(datos, plan);
            plan.setActivo(activo);
            marcarCambio(plan);
            return planes.save(plan);
        });
        log.info("{} cambió el plan {} (precio {} → {})", SesionActual.usuario(), guardado.getNombre(),
                precioAnterior[0], guardado.getPrecioMensual());

        Cancelaciones c = cancelarCobrosConOtroPrecio(guardado, CulqiSuscripcion.MOTIVO_CAMBIO_PRECIO);
        return new ResultadoPlanDto(planDto(guardado), c.canceladas(), c.fallidas());
    }

    /** Vuelve a intentar cancelar en Culqi los cobros automáticos que siguen con un precio que no es el del plan. */
    public ResultadoPlanDto cancelarCobrosPendientes(Long id) {
        Plan plan = plan(id);
        Cancelaciones c = cancelarCobrosConOtroPrecio(plan, CulqiSuscripcion.MOTIVO_CAMBIO_PRECIO);
        return new ResultadoPlanDto(planDto(plan), c.canceladas(), c.fallidas());
    }

    /**
     * Después de pasar un restaurante a otro plan (desde la consola): si paga con cobro automático y el monto ya no es
     * el del plan nuevo, se cancela y se le pide activarlo de nuevo. Devuelve false si Culqi no lo canceló.
     */
    public boolean alCambiarDePlan(Long restauranteId) {
        Restaurante restaurante = restaurantes.findById(restauranteId).orElse(null);
        if (restaurante == null) {
            return true;
        }
        Plan plan = plan(restaurante.getPlanId());
        CulqiSuscripcion cobro = activosDe(List.of(restaurante)).get(restauranteId);
        if (cobro == null || !conOtroPrecio(cobro, plan)) {
            return true;
        }
        CulqiSuscripcionService.ResultadoCancelacion r =
                cobros.cancelarPorCambio(restauranteId, CulqiSuscripcion.MOTIVO_CAMBIO_PLAN);
        if (r == CulqiSuscripcionService.ResultadoCancelacion.CANCELADA) {
            avisos.avisarCobroAutomaticoDesactivado(restaurante, plan.getNombre(), cobro.getMonto(),
                    plan.getPrecioMensual(), true);
        }
        return r != CulqiSuscripcionService.ResultadoCancelacion.FALLO;
    }

    private record Cancelaciones(int canceladas, List<String> fallidas) {
    }

    private Cancelaciones cancelarCobrosConOtroPrecio(Plan plan, String motivo) {
        List<Restaurante> suyos = restaurantes.findByPlanIdOrderByNombreAsc(plan.getId());
        Map<Long, CulqiSuscripcion> activos = activosDe(suyos);
        int canceladas = 0;
        List<String> fallidas = new ArrayList<>();
        for (Restaurante r : suyos) {
            CulqiSuscripcion cobro = activos.get(r.getId());
            if (cobro == null || !conOtroPrecio(cobro, plan)) {
                continue;
            }
            CulqiSuscripcionService.ResultadoCancelacion resultado = cobros.cancelarPorCambio(r.getId(), motivo);
            if (resultado == CulqiSuscripcionService.ResultadoCancelacion.FALLO) {
                fallidas.add(r.getNombre());
                continue;
            }
            canceladas++;
            // Si Culqi ya la tenía cancelada, no se le escribe "por el cambio de precio": ya no pagaba solo.
            if (resultado == CulqiSuscripcionService.ResultadoCancelacion.CANCELADA) {
                avisos.avisarCobroAutomaticoDesactivado(r, plan.getNombre(), cobro.getMonto(), plan.getPrecioMensual(),
                        false);
            }
        }
        return new Cancelaciones(canceladas, fallidas);
    }

    private PlanDto planDto(Plan plan) {
        return listar().stream().filter(p -> p.id().equals(plan.getId())).findFirst()
                .orElseGet(() -> PlanDto.desde(plan, 0, 0, 0));
    }

    private Map<Long, CulqiSuscripcion> activosDe(List<Restaurante> lista) {
        return cobros.activasDe(lista.stream().map(Restaurante::getId).toList()).stream()
                .collect(Collectors.toMap(CulqiSuscripcion::getRestauranteId, Function.identity()));
    }

    /** Un cobro automático cuyo monto ya no es el precio del plan (o no se sabe cuál es). */
    private static boolean conOtroPrecio(CulqiSuscripcion cobro, Plan plan) {
        return conOtroPrecio(cobro, plan.getPrecioMensual());
    }

    private static boolean conOtroPrecio(CulqiSuscripcion cobro, BigDecimal precio) {
        return cobro.getMonto() == null || ReglasPlanes.cambiaPrecio(cobro.getMonto(), precio);
    }

    private ReglasPlanes.Uso uso(Long restauranteId) {
        return new ReglasPlanes.Uso(usuarios.countByRestauranteIdAndActivoTrueAndSoporteFalse(restauranteId),
                productos.countByRestauranteIdAndActivoTrue(restauranteId),
                mesas.countByRestauranteIdAndActivoTrue(restauranteId),
                insumos.countByRestauranteIdAndActivoTrue(restauranteId));
    }

    private static ReglasPlanes.Datos datos(PlanRequest r) {
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Faltan los datos del plan.");
        }
        return ReglasPlanes.datos(r.nombre(), r.precioMensual(), r.maxUsuarios(), r.maxProductos(), r.maxMesas(),
                r.maxInsumos());
    }

    private static void exigirNombreLibre(List<Plan> todos, String nombre, Long menosEste) {
        todos.stream()
                .filter(p -> !p.getId().equals(menosEste) && ReglasPlanes.mismoNombre(p.getNombre(), nombre))
                .findFirst()
                .ifPresent(p -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ya hay un plan que se llama «" + p.getNombre() + "». Usa otro nombre.");
                });
    }

    private static void copiar(ReglasPlanes.Datos datos, Plan plan) {
        plan.setNombre(datos.nombre());
        plan.setPrecioMensual(datos.precio());
        plan.setMaxUsuarios(datos.maxUsuarios());
        plan.setMaxProductos(datos.maxProductos());
        plan.setMaxMesas(datos.maxMesas());
        plan.setMaxInsumos(datos.maxInsumos());
    }

    private static void marcarCambio(Plan plan) {
        plan.setActualizadoEn(Tiempo.ahora());
        plan.setActualizadoPor(SesionActual.usuario());
    }

    private Plan plan(Long id) {
        return planes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan no encontrado"));
    }
}
