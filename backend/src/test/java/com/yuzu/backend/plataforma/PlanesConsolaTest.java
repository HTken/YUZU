package com.yuzu.backend.plataforma;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.mesa.Salon;
import com.yuzu.backend.mesa.SalonRepository;
import com.yuzu.backend.pago.CulqiClient;
import com.yuzu.backend.pago.CulqiSuscripcion;
import com.yuzu.backend.pago.CulqiSuscripcionRepository;
import com.yuzu.backend.pago.RespuestaCulqi;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * Editar planes desde la consola (Mejora 10), contra un MySQL 8 real (Testcontainers) y con Culqi simulado: al cambiar
 * el precio de un plan se cancela en Culqi el cobro automático de sus restaurantes (no el de otros planes), el que
 * Culqi no cancela queda "por cancelar" y se puede reintentar, y el restaurante ve en "Mi plan" que debe activarlo de
 * nuevo. También: avisar antes de guardar qué restaurantes pasan los límites nuevos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class PlanesConsolaTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @MockitoBean
    private CulqiClient culqi;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PlanRepository planes;

    @Autowired
    private RestauranteRepository restaurantes;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private SalonRepository salones;

    @Autowired
    private MesaRepository mesas;

    @Autowired
    private CulqiSuscripcionRepository cobros;

    @Test
    void cambiarElPrecioCancelaLosCobrosAutomaticosDeEsePlanYAvisaLosLimitesQueSePasan() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        String soporte = tokenPlataforma();

        // Un plan nuevo desde la consola: el código sale del nombre.
        String creado = mockMvc.perform(post("/api/plataforma/planes").header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(plan("Plan prueba " + sufijo, "100.00", 5, 50, 5, 50, true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(("PLAN_PRUEBA_" + sufijo).toUpperCase()))
                .andExpect(jsonPath("$.actualizadoPor").value("soporte.yuzu"))
                .andReturn().getResponse().getContentAsString();
        long planId = objectMapper.readTree(creado).get("id").asLong();
        // No se puede llamar igual que otro (sin importar tildes ni mayúsculas).
        mockMvc.perform(post("/api/plataforma/planes").header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(plan("estandar", "50", 1, 1, 1, 1, true))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ya hay un plan que se llama «Estándar». Usa otro nombre."));

        Long estandar = planes.findByCodigo("ESTANDAR").orElseThrow().getId();
        Long a = restaurante("a-" + sufijo, planId);
        Long b = restaurante("b-" + sufijo, planId);
        Long c = restaurante("c-" + sufijo, estandar);
        mesasActivas(a, 3);
        cobro(a, "sub-a-" + sufijo, "100.00");
        cobro(b, "sub-b-" + sufijo, "100.00");
        cobro(c, "sub-c-" + sufijo, planes.findById(estandar).orElseThrow().getPrecioMensual().toPlainString());

        // Antes de guardar: qué pasaría con S/ 120 y 2 mesas.
        Map<String, Object> cambio = plan("Plan prueba " + sufijo, "120", 5, 50, 2, 50, true);
        mockMvc.perform(post("/api/plataforma/planes/" + planId + "/impacto").header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON).content(json(cambio)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantes").value(2))
                .andExpect(jsonPath("$.cambiaPrecio").value(true))
                .andExpect(jsonPath("$.cobrosACancelar", contains("Local a-" + sufijo, "Local b-" + sufijo)))
                .andExpect(jsonPath("$.excesos[0].restaurante").value("Local a-" + sufijo))
                .andExpect(jsonPath("$.excesos[0].detalles[0]").value("3 mesas activas (el límite nuevo es 2)"));

        // Culqi cancela el cobro de A, pero falla con el de B.
        when(culqi.estaConfigurado()).thenReturn(true);
        when(culqi.cancelarSuscripcion("sub-a-" + sufijo)).thenReturn(new RespuestaCulqi(200, Map.of()));
        when(culqi.cancelarSuscripcion("sub-b-" + sufijo)).thenReturn(new RespuestaCulqi(502, Map.of()));
        mockMvc.perform(put("/api/plataforma/planes/" + planId).header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON).content(json(cambio)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan.precioMensual").value(120.00))
                .andExpect(jsonPath("$.plan.maxMesas").value(2))
                .andExpect(jsonPath("$.cobrosCancelados").value(1))
                .andExpect(jsonPath("$.cobrosNoCancelados", contains("Local b-" + sufijo)))
                .andExpect(jsonPath("$.plan.cobrosAutomaticos").value(1))
                .andExpect(jsonPath("$.plan.cobrosPorCancelar").value(1));
        verify(culqi, never()).cancelarSuscripcion("sub-c-" + sufijo);
        CulqiSuscripcion cobroA = cobros.findById(a).orElseThrow();
        if (cobroA.isActiva() || !CulqiSuscripcion.MOTIVO_CAMBIO_PRECIO.equals(cobroA.getCanceladaMotivo())
                || !cobros.findById(c).orElseThrow().isActiva()) {
            throw new AssertionError("El cobro de A debía quedar cancelado por el precio y el de C (otro plan), intacto");
        }
        if (planes.findById(planId).orElseThrow().getCulqiPlanId() != null) {
            throw new AssertionError("Con otro precio, el próximo cobro automático debe usar otro plan en Culqi");
        }

        // El restaurante A lo ve en Mi plan y en el estado de su cobro automático.
        String adminA = tokenRestaurante(a);
        mockMvc.perform(get("/api/mi-plan").header("Authorization", "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precioMensual").value(120.00))
                .andExpect(jsonPath("$.mesasActivas").value(3))
                .andExpect(jsonPath("$.maxMesas").value(2))
                .andExpect(jsonPath("$.cobroAutomaticoCanceladoPor").value("CAMBIO_PRECIO"));
        mockMvc.perform(get("/api/pagos/culqi/suscripcion").header("Authorization", "Bearer " + adminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activa").value(false))
                .andExpect(jsonPath("$.canceladoPor").value("CAMBIO_PRECIO"))
                .andExpect(jsonPath("$.montoAnterior").value(100.00));
        // Se pasa del límite nuevo de mesas: se queda con las 3, pero no puede agregar otra.
        mockMvc.perform(post("/api/mesas/lote").header("Authorization", "Bearer " + adminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"salonId\":" + salonDe(a) + ",\"prefijo\":\"Mesa\",\"desde\":10,\"cantidad\":1,\"capacidad\":4}"))
                .andExpect(status().isForbidden());

        // Reintentar: ahora Culqi sí cancela el de B.
        when(culqi.cancelarSuscripcion("sub-b-" + sufijo)).thenReturn(new RespuestaCulqi(200, Map.of()));
        mockMvc.perform(post("/api/plataforma/planes/" + planId + "/cancelar-cobros")
                        .header("Authorization", "Bearer " + soporte))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cobrosCancelados").value(1))
                .andExpect(jsonPath("$.plan.cobrosPorCancelar").value(0));

        // Pasar C a otro plan (con otro precio) también le cancela el cobro automático.
        Long premium = planes.findByCodigo("PREMIUM").orElseThrow().getId();
        when(culqi.cancelarSuscripcion("sub-c-" + sufijo)).thenReturn(new RespuestaCulqi(200, Map.of()));
        mockMvc.perform(put("/api/plataforma/restaurantes/" + c + "/plan").header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":" + premium + "}"))
                .andExpect(status().isOk());
        if (!CulqiSuscripcion.MOTIVO_CAMBIO_PLAN.equals(cobros.findById(c).orElseThrow().getCanceladaMotivo())) {
            throw new AssertionError("Al pasar a otro plan, el cobro automático de C debía cancelarse (CAMBIO_PLAN)");
        }

        // Dejar de venderlo: ya no se ofrece al cambiar de plan.
        Map<String, Object> sinVenta = plan("Plan prueba " + sufijo, "120", 5, 50, 2, 50, false);
        mockMvc.perform(put("/api/plataforma/planes/" + planId).header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON).content(json(sinVenta)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan.activo").value(false));
        mockMvc.perform(put("/api/plataforma/restaurantes/" + c + "/plan").header("Authorization", "Bearer " + soporte)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":" + planId + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Ese plan ya no se vende"));
        mockMvc.perform(get("/api/plataforma/planes").header("Authorization", "Bearer " + soporte))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem("Plan prueba " + sufijo)));

        // Un administrador de restaurante no entra a la consola.
        mockMvc.perform(get("/api/plataforma/planes").header("Authorization", "Bearer " + adminA))
                .andExpect(status().isForbidden());
        verify(culqi, never()).crearPlanRecurrente(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void siCulqiYaTeniaCanceladoElCobroAutomaticoYuzuLoMarcaYSiNoDiceQuePasa() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        Long estandar = planes.findByCodigo("ESTANDAR").orElseThrow().getId();
        String precio = planes.findById(estandar).orElseThrow().getPrecioMensual().toPlainString();
        Long x = restaurante("x-" + sufijo, estandar);
        Long y = restaurante("y-" + sufijo, estandar);
        cobro(x, "sub-x-" + sufijo, precio);
        cobro(y, "sub-y-" + sufijo, precio);
        when(culqi.estaConfigurado()).thenReturn(true);
        // X: Culqi no deja cancelarla porque ya la había cancelado él (status 4 = Cancelada).
        when(culqi.cancelarSuscripcion("sub-x-" + sufijo)).thenReturn(new RespuestaCulqi(400,
                Map.of("object", "error", "merchant_message", "La suscripción ya fue cancelada")));
        when(culqi.obtenerSuscripcion("sub-x-" + sufijo)).thenReturn(new RespuestaCulqi(200, Map.of("status", 4)));
        // Y: Culqi falla y la suscripción sigue activa (status 3).
        when(culqi.cancelarSuscripcion("sub-y-" + sufijo)).thenReturn(new RespuestaCulqi(500,
                Map.of("object", "error", "merchant_message", "Servicio no disponible")));
        when(culqi.obtenerSuscripcion("sub-y-" + sufijo)).thenReturn(new RespuestaCulqi(200, Map.of("status", 3)));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/pagos/culqi/suscripcion").header("Authorization", "Bearer " + tokenRestaurante(x)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activa").value(false))
                .andExpect(jsonPath("$.canceladoPor").value("CULQI"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/pagos/culqi/suscripcion").header("Authorization", "Bearer " + tokenRestaurante(y)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.mensaje").value("No se pudo cancelar el cobro automático en Culqi (Culqi dice: "
                        + "«Servicio no disponible»). Inténtalo de nuevo en unos minutos."));
        if (!cobros.findById(y).orElseThrow().isActiva()) {
            throw new AssertionError("Si Culqi no la canceló y sigue activa, en YUZU tiene que seguir activa");
        }
    }

    private Map<String, Object> plan(String nombre, String precio, int usuarios, int productos, int mesasMax,
                                     int insumos, boolean activo) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", nombre);
        m.put("precioMensual", new BigDecimal(precio));
        m.put("maxUsuarios", usuarios);
        m.put("maxProductos", productos);
        m.put("maxMesas", mesasMax);
        m.put("maxInsumos", insumos);
        m.put("activo", activo);
        return m;
    }

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
    }

    private Long restaurante(String subdominio, Long planId) {
        Restaurante r = new Restaurante();
        r.setNombre("Local " + subdominio);
        r.setSubdominio("plan-" + subdominio);
        r.setEstado("ACTIVO");
        r.setPlanId(planId);
        r.setVenceEn(LocalDate.now().plusDays(30));
        Long id = restaurantes.save(r).getId();
        Usuario admin = new Usuario();
        admin.setRestauranteId(id);
        admin.setUsuario("admin");
        admin.setNombre("Administrador " + subdominio);
        admin.setRol("ADMIN");
        admin.setActivo(true);
        admin.setClaveHash(new BCryptPasswordEncoder().encode("clave-de-prueba"));
        usuarios.save(admin);
        return id;
    }

    private Long salonDe(Long restauranteId) {
        return salones.findAll().stream().filter(s -> s.getRestauranteId().equals(restauranteId)).findFirst()
                .orElseThrow().getId();
    }

    private void mesasActivas(Long restauranteId, int cantidad) {
        Salon salon = new Salon();
        salon.setRestauranteId(restauranteId);
        salon.setNombre("Salón");
        salon.setOrden(1);
        salon.setActivo(true);
        salones.save(salon);
        for (int i = 1; i <= cantidad; i++) {
            Mesa mesa = new Mesa();
            mesa.setRestauranteId(restauranteId);
            mesa.setSalonId(salon.getId());
            mesa.setNombre("Mesa " + i);
            mesa.setCapacidad(4);
            mesa.setActivo(true);
            mesa.setCodigoQr(UUID.randomUUID().toString().replace("-", "").substring(0, 20));
            mesas.save(mesa);
        }
    }

    private void cobro(Long restauranteId, String suscripcionId, String monto) {
        CulqiSuscripcion fila = new CulqiSuscripcion();
        fila.setRestauranteId(restauranteId);
        fila.setCulqiCustomerId("cus-" + suscripcionId);
        fila.setCulqiCardId("crd-" + suscripcionId);
        fila.setCulqiPlanId("pln-prueba");
        fila.setCulqiSuscripcionId(suscripcionId);
        fila.setActiva(true);
        fila.setMonto(new BigDecimal(monto));
        cobros.save(fila);
    }

    @Autowired
    private AdministradorPlataformaRepository administradoresConsola;

    /**
     * El id del administrador de la consola del token, que tiene que existir de verdad: desde V30 cada petición de la
     * consola revisa en la base que su contraseña no haya cambiado (SesionConsolaInterceptor).
     */
    private String idAdministradorConsola(String usuario) {
        return String.valueOf(administradoresConsola.findByUsuario(usuario).orElseGet(() -> {
            AdministradorPlataforma admin = new AdministradorPlataforma();
            admin.setUsuario(usuario);
            admin.setNombre("Soporte de pruebas");
            admin.setClaveHash("sin-clave: solo entra con el token de la prueba");
            return administradoresConsola.save(admin);
        }).getId());
    }

    private String tokenPlataforma() {
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(idAdministradorConsola("soporte.yuzu"))
                .claim("tipo", "PLATAFORMA").claim("rol", "SUPERADMIN").claim("usuario", "soporte.yuzu").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private String tokenRestaurante(Long restauranteId) {
        Long usuarioId = usuarios.findByRestauranteIdAndUsuario(restauranteId, "admin").orElseThrow().getId();
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(usuarioId))
                .claim("restauranteId", restauranteId).claim("usuario", "admin").claim("rol", "ADMIN").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
