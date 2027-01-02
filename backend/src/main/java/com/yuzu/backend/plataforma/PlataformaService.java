package com.yuzu.backend.plataforma;

import java.math.RoundingMode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.catalogo.CopiaCartaDto;
import com.yuzu.backend.catalogo.CopiaCartaService;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.negocio.DatosNegocio;
import com.yuzu.backend.negocio.DatosNegocioRepository;
import com.yuzu.backend.negocio.ReglasNegocio;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.HistorialRestaurantes;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.suscripcion.ResultadoVencimientosDto;
import com.yuzu.backend.suscripcion.SuscripcionService;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

/** Operaciones del equipo de Yuzu sobre los restaurantes clientes. */
@Service
public class PlataformaService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final Pattern SUBDOMINIO = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Set<String> RESERVADOS =
            Set.of("www", "api", "app", "admin", "plataforma", "mail", "soporte", "yuzu");

    private final RestauranteRepository restaurantes;
    private final PlanRepository planes;
    private final UsuarioRepository usuarios;
    private final ProductoRepository productos;
    private final MesaRepository mesas;
    private final InsumoRepository insumos;
    private final PasswordEncoder passwordEncoder;
    private final SuscripcionService suscripcion;
    private final HistorialRestaurantes historial;
    private final CopiaCartaService copiaCarta;
    private final DatosNegocioRepository datosNegocio;
    private final CambioConsolaRepository cambios;

    public PlataformaService(RestauranteRepository restaurantes,
                             PlanRepository planes,
                             UsuarioRepository usuarios,
                             ProductoRepository productos,
                             MesaRepository mesas,
                             InsumoRepository insumos,
                             PasswordEncoder passwordEncoder,
                             SuscripcionService suscripcion,
                             HistorialRestaurantes historial,
                             CopiaCartaService copiaCarta,
                             DatosNegocioRepository datosNegocio,
                             CambioConsolaRepository cambios) {
        this.restaurantes = restaurantes;
        this.planes = planes;
        this.usuarios = usuarios;
        this.productos = productos;
        this.mesas = mesas;
        this.insumos = insumos;
        this.passwordEncoder = passwordEncoder;
        this.suscripcion = suscripcion;
        this.historial = historial;
        this.copiaCarta = copiaCarta;
        this.datosNegocio = datosNegocio;
        this.cambios = cambios;
    }

    @Transactional(readOnly = true)
    public List<RestauranteResumenDto> listarRestaurantes() {
        Map<Long, Plan> planesPorId = planes.findAll().stream()
                .collect(Collectors.toMap(Plan::getId, Function.identity()));

        List<Restaurante> todos = restaurantes.findAll(Sort.by("nombre"));
        Map<Long, Restaurante> porId = todos.stream().collect(Collectors.toMap(Restaurante::getId, Function.identity()));
        Map<Long, Long> sucursales = todos.stream().filter(r -> r.getSucursalDe() != null)
                .collect(Collectors.groupingBy(Restaurante::getSucursalDe, Collectors.counting()));
        Map<Long, DatosNegocio> negocios = datosNegocio.findAll().stream()
                .collect(Collectors.toMap(DatosNegocio::getRestauranteId, Function.identity()));
        return todos.stream()
                .map(r -> resumen(r, planesPorId.get(r.getPlanId()), porId, sucursales, negocios.get(r.getId())))
                .toList();
    }

    @Transactional
    public RestauranteCreadoDto crear(RestauranteCrearRequest request) {
        String subdominio = request.subdominio().trim().toLowerCase();
        if (!SUBDOMINIO.matcher(subdominio).matches() || RESERVADOS.contains(subdominio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El subdominio no es válido. Usa letras minúsculas, números y guiones, sin espacios.");
        }
        if (restaurantes.findBySubdominio(subdominio).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese subdominio ya está en uso");
        }

        Plan plan = plan(request.planId());
        if (!plan.isActivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ese plan ya no se vende");
        }

        // Sucursal de otro restaurante: siempre apunta a la principal del grupo.
        Restaurante principal = null;
        if (request.sucursalDe() != null) {
            Restaurante elegido = restaurante(request.sucursalDe());
            principal = elegido.getSucursalDe() == null ? elegido : restaurante(elegido.getSucursalDe());
        }

        String adminUsuario = texto(request.adminUsuario()).toLowerCase();
        String adminNombre = texto(request.adminNombre());
        String adminClave = request.adminClave() == null ? "" : request.adminClave();
        boolean conAdmin = !adminUsuario.isEmpty() || !adminNombre.isEmpty() || !adminClave.isEmpty();
        if (principal == null || conAdmin) {
            if (adminUsuario.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, principal == null
                        ? "El usuario administrador es obligatorio"
                        : "Completa el usuario del administrador de la sucursal o deja sus tres datos vacíos");
            }
            if (adminNombre.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del administrador es obligatorio");
            }
            if (adminClave.length() < 8) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La contraseña del administrador debe tener entre 8 y 64 caracteres");
            }
        }

        // Se revisa antes de crear nada: un RUC mal escrito no debe dejar un restaurante a medias.
        String ruc = ReglasNegocio.ruc(request.ruc());
        String whatsapp = ReglasCorrecciones.whatsapp(request.whatsapp());

        Restaurante restaurante = new Restaurante();
        restaurante.setNombre(request.nombre().trim());
        restaurante.setSubdominio(subdominio);
        restaurante.setPlanId(plan.getId());
        restaurante.setVenceEn(LocalDate.now(LIMA).plusDays(request.diasDePrueba()));
        restaurante.setSucursalDe(principal == null ? null : principal.getId());
        restaurante.setWhatsapp(whatsapp);
        restaurante = restaurantes.save(restaurante);

        if (ruc != null) {
            DatosNegocio datos = new DatosNegocio();
            datos.setRestauranteId(restaurante.getId());
            datos.setRuc(ruc);
            datos.setActualizadoEn(Tiempo.ahora());
            datosNegocio.save(datos);
        }

        if (principal == null || conAdmin) {
            Usuario admin = new Usuario();
            admin.setRestauranteId(restaurante.getId());
            admin.setUsuario(adminUsuario);
            admin.setNombre(adminNombre);
            admin.setRol("ADMIN");
            admin.setClaveHash(passwordEncoder.encode(adminClave));
            usuarios.save(admin);
        }

        CopiaCartaDto copia = null;
        List<String> duenos = List.of();
        if (principal != null) {
            duenos = duenosDelGrupo(principal);
            if (Boolean.TRUE.equals(request.copiarCarta())) {
                copia = copiaCarta.copiar(principal.getId(), restaurante.getId(), true);
            }
        }
        return new RestauranteCreadoDto(resumen(restaurante, plan), copia, duenos);
    }

    /**
     * Quiénes entran con su misma cuenta a todas las sucursales del grupo. La primera vez que una principal tiene una
     * sucursal, se les da ese permiso a sus administradores activos (el dueño); después se cambia en Configuración >
     * Usuarios.
     */
    private List<String> duenosDelGrupo(Restaurante principal) {
        List<Usuario> admins = usuarios.findByRestauranteIdAndRolAndActivoTrueAndSoporteFalse(principal.getId(), "ADMIN");
        if (admins.stream().noneMatch(Usuario::isTodasLasSucursales)) {
            admins.forEach(u -> u.setTodasLasSucursales(true));
            usuarios.saveAll(admins);
        }
        return admins.stream().filter(Usuario::isTodasLasSucursales).map(Usuario::getNombre).toList();
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }

    @Transactional
    public RestauranteResumenDto cambiarPlan(Long id, Long planId) {
        Restaurante restaurante = restaurante(id);
        Plan nuevo = plan(planId);

        if (!nuevo.isActivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ese plan ya no se vende");
        }

        long activos = usuarios.countByRestauranteIdAndActivoTrueAndSoporteFalse(id);
        if (activos > nuevo.getMaxUsuarios()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El restaurante tiene " + activos + " usuarios activos y el plan " + nuevo.getNombre()
                            + " permite " + nuevo.getMaxUsuarios()
                            + ". Debe desactivar usuarios antes de bajar de plan.");
        }

        long productosActivos = productos.countByRestauranteIdAndActivoTrue(id);
        if (productosActivos > nuevo.getMaxProductos()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El restaurante tiene " + productosActivos + " productos activos y el plan " + nuevo.getNombre()
                            + " permite " + nuevo.getMaxProductos()
                            + ". Debe desactivar productos antes de bajar de plan.");
        }

        long mesasActivas = mesas.countByRestauranteIdAndActivoTrue(id);
        if (mesasActivas > nuevo.getMaxMesas()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El restaurante tiene " + mesasActivas + " mesas activas y el plan " + nuevo.getNombre()
                            + " permite " + nuevo.getMaxMesas()
                            + ". Debe desactivar mesas antes de bajar de plan.");
        }

        long insumosActivos = insumos.countByRestauranteIdAndActivoTrue(id);
        if (insumosActivos > nuevo.getMaxInsumos()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El restaurante tiene " + insumosActivos + " insumos activos y el plan " + nuevo.getNombre()
                            + " permite " + nuevo.getMaxInsumos()
                            + ". Debe desactivar insumos antes de bajar de plan.");
        }

        if (!nuevo.getId().equals(restaurante.getPlanId())) {
            cambios.save(new CambioConsola(id, "Cambió el plan " + plan(restaurante.getPlanId()).getNombre() + " → "
                    + nuevo.getNombre(), SesionActual.usuario(), Tiempo.ahora()));
        }
        restaurante.setPlanId(nuevo.getId());
        restaurantes.save(restaurante);
        return resumen(restaurante, nuevo);
    }

    @Transactional
    public RestauranteResumenDto suspender(Long id) {
        Restaurante restaurante = restaurante(id);
        if (!"SUSPENDIDO".equals(restaurante.getEstado())) {
            historial.suspendido(id, "Lo suspendió " + SesionActual.usuario());
        }
        restaurante.setEstado("SUSPENDIDO");
        restaurantes.save(restaurante);
        return resumen(restaurante, plan(restaurante.getPlanId()));
    }

    @Transactional
    public RestauranteResumenDto reactivar(Long id) {
        Restaurante restaurante = restaurante(id);
        if ("SUSPENDIDO".equals(restaurante.getEstado())) {
            historial.reactivado(id, "Lo reactivó " + SesionActual.usuario());
        }
        restaurante.setEstado("ACTIVO");
        restaurantes.save(restaurante);
        return resumen(restaurante, plan(restaurante.getPlanId()));
    }

    /** Registra un pago hecho fuera del sistema (efectivo, transferencia, Yape...) y renueva. */
    @Transactional
    public RestauranteResumenDto renovar(Long id, int meses, String metodo, String referencia, Long planId,
                                         BigDecimal monto) {
        if (planId != null && !planId.equals(restaurante(id).getPlanId())) {
            cambiarPlan(id, planId);
        }
        suscripcion.registrarPago(id, meses, metodo, referencia, SesionActual.usuario(),
                monto == null ? null : monto.setScale(2, RoundingMode.HALF_UP));

        Restaurante restaurante = restaurante(id);
        return resumen(restaurante, plan(restaurante.getPlanId()));
    }

    /** Lo mismo que hace la revisión automática de cada noche, pero a pedido. */
    public ResultadoVencimientosDto procesarVencimientos() {
        return suscripcion.procesarVencimientos();
    }

    private RestauranteResumenDto resumen(Restaurante r, Plan p) {
        Map<Long, Restaurante> porId = new HashMap<>();
        if (r.getSucursalDe() != null) {
            restaurantes.findById(r.getSucursalDe()).ifPresent(principal -> porId.put(principal.getId(), principal));
        }
        return resumen(r, p, porId, Map.of(r.getId(), restaurantes.countBySucursalDe(r.getId())),
                datosNegocio.findById(r.getId()).orElse(null));
    }

    private RestauranteResumenDto resumen(Restaurante r, Plan p, Map<Long, Restaurante> porId,
                                          Map<Long, Long> sucursales, DatosNegocio negocio) {
        long activos = usuarios.countByRestauranteIdAndActivoTrueAndSoporteFalse(r.getId());
        Restaurante principal = r.getSucursalDe() == null ? null : porId.get(r.getSucursalDe());
        long dias = ChronoUnit.DAYS.between(LocalDate.now(LIMA), r.getVenceEn());
        return new RestauranteResumenDto(
                r.getId(),
                r.getNombre(),
                r.getSubdominio(),
                r.getEstado(),
                p.getId(),
                p.getNombre(),
                r.getVenceEn().toString(),
                (int) dias,
                (int) activos,
                p.getMaxUsuarios(),
                r.getSucursalDe(),
                principal == null ? null : principal.getNombre(),
                sucursales.getOrDefault(r.getId(), 0L).intValue(),
                negocio == null ? null : negocio.getRuc(),
                negocio == null ? null : negocio.getRazonSocial(),
                p.getPrecioMensual(),
                r.getWhatsapp());
    }

    private Restaurante restaurante(Long id) {
        return restaurantes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
    }

    private Plan plan(Long id) {
        return planes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan no encontrado"));
    }
}
