package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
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
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.EventoRestaurante;
import com.yuzu.backend.restaurante.EventoRestauranteRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Métricas del negocio YUZU (Mejora 11), contra un MySQL 8 real (Testcontainers): cada suspensión (desde la consola o
 * por no pagar) queda en el historial como una baja, y si después paga o lo reactivan cuenta como recuperado; los
 * pagos suman en el mes en que entraron. Solo la consola (SUPERADMIN) ve las métricas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class MetricasConsolaTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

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
    private EventoRestauranteRepository eventos;

    @Test
    void lasSuspensionesYLosPagosQuedanEnElHistorialYSumanEnLasMetricas() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        String soporte = tokenPlataforma();
        Long estandar = planes.findByCodigo("ESTANDAR").orElseThrow().getId();
        BigDecimal precio = planes.findById(estandar).orElseThrow().getPrecioMensual();
        LocalDate hoy = LocalDate.now(LIMA);

        JsonNode antes = metricas(soporte, 6);
        assertThat(antes.get("meses")).hasSize(6);

        Long suspendidoAMano = restaurante("m1-" + sufijo, estandar, "ACTIVO", hoy.plusDays(20));
        Long noPago = restaurante("m2-" + sufijo, estandar, "ACTIVO", hoy.minusDays(10));
        Long vencePronto = restaurante("m3-" + sufijo, estandar, "ACTIVO", hoy.plusDays(3));

        // La consola lo suspende (baja) y luego registra su pago (recuperado).
        accion(soporte, "/api/plataforma/restaurantes/" + suspendidoAMano + "/suspender", null);
        accion(soporte, "/api/plataforma/restaurantes/" + suspendidoAMano + "/suspender", null); // otra vez: no cuenta
        accion(soporte, "/api/plataforma/restaurantes/" + suspendidoAMano + "/renovar",
                "{\"meses\": 1, \"metodo\": \"YAPE\", \"referencia\": \"op-" + sufijo + "\"}");
        // El que no pagó se suspende al revisar los vencimientos (venció hace 10 días, la gracia es de 3).
        accion(soporte, "/api/plataforma/vencimientos/procesar", null);

        List<EventoRestaurante> deUno = eventos.findAll().stream()
                .filter(e -> e.getRestauranteId().equals(suspendidoAMano)).toList();
        assertThat(deUno).extracting(EventoRestaurante::getTipo).containsExactly("SUSPENDIDO", "REACTIVADO");
        assertThat(deUno).extracting(EventoRestaurante::getDetalle)
                .containsExactly("Lo suspendió soporte.yuzu", "Pagó (yape)");
        assertThat(deUno).allMatch(e -> !e.isAproximado());
        assertThat(eventos.findAll().stream().filter(e -> e.getRestauranteId().equals(noPago)))
                .extracting(EventoRestaurante::getDetalle).containsExactly("No pagó a tiempo");

        JsonNode despues = metricas(soporte, 6);
        JsonNode r0 = antes.get("resumen");
        JsonNode r1 = despues.get("resumen");
        assertThat(r1.get("altasMes").asInt()).isEqualTo(r0.get("altasMes").asInt() + 3);
        assertThat(r1.get("bajasMes").asInt()).isEqualTo(r0.get("bajasMes").asInt() + 2);
        assertThat(r1.get("recuperadosMes").asInt()).isEqualTo(r0.get("recuperadosMes").asInt() + 1);
        assertThat(r1.get("suspendidos").asInt()).isEqualTo(r0.get("suspendidos").asInt() + 1);
        assertThat(new BigDecimal(r1.get("ingresosMes").asText()))
                .isEqualByComparingTo(new BigDecimal(r0.get("ingresosMes").asText()).add(precio));
        // El que pagó ya es un cliente que paga: suma su plan al ingreso mensual recurrente.
        assertThat(r1.get("clientesQuePagan").asInt()).isEqualTo(r0.get("clientesQuePagan").asInt() + 1);
        assertThat(new BigDecimal(r1.get("ingresoMensualRecurrente").asText())).isEqualByComparingTo(
                new BigDecimal(r0.get("ingresoMensualRecurrente").asText()).add(precio));

        // Las bajas recientes dicen si se recuperó; el último mes de la serie es el actual.
        JsonNode bajas = despues.get("bajasRecientes");
        assertThat(buscar(bajas, suspendidoAMano).get("recuperado").asBoolean()).isTrue();
        assertThat(buscar(bajas, suspendidoAMano).get("estadoActual").asText()).isEqualTo("ACTIVO");
        assertThat(buscar(bajas, noPago).get("recuperado").asBoolean()).isFalse();
        assertThat(buscar(bajas, noPago).get("detalle").asText()).isEqualTo("No pagó a tiempo");
        JsonNode meses = despues.get("meses");
        assertThat(meses.get(meses.size() - 1).get("mes").asText()).isEqualTo(java.time.YearMonth.from(hoy).toString());

        // Vence en 3 días y no tiene cobro automático: está en "vencen pronto" y en lo que hay que cobrar.
        JsonNode vence = buscar(despues.get("vencenPronto"), vencePronto);
        assertThat(vence.get("dias").asInt()).isEqualTo(3);
        assertThat(vence.get("cobroAutomatico").asBoolean()).isFalse();
        assertThat(buscar(despues.get("porCanal"), "YAPE")).isNotNull();

        // Un administrador de restaurante no ve las métricas de YUZU.
        mockMvc.perform(get("/api/plataforma/metricas").header("Authorization", "Bearer " + tokenRestaurante(noPago)))
                .andExpect(status().isForbidden());
    }

    private JsonNode metricas(String token, int meses) throws Exception {
        String cuerpo = mockMvc.perform(get("/api/plataforma/metricas").param("meses", String.valueOf(meses))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(cuerpo);
    }

    private void accion(String token, String ruta, String cuerpo) throws Exception {
        var pedido = post(ruta).header("Authorization", "Bearer " + token);
        if (cuerpo != null) {
            pedido = pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        }
        mockMvc.perform(pedido).andExpect(status().isOk());
    }

    private static JsonNode buscar(JsonNode lista, Long restauranteId) {
        for (JsonNode n : lista) {
            if (n.get("restauranteId").asLong() == restauranteId) {
                return n;
            }
        }
        throw new AssertionError("No está el restaurante " + restauranteId + " en " + lista);
    }

    private static JsonNode buscar(JsonNode lista, String canal) {
        for (JsonNode n : lista) {
            if (canal.equals(n.get("canal").asText())) {
                return n;
            }
        }
        throw new AssertionError("No está el canal " + canal + " en " + lista);
    }

    private Long restaurante(String subdominio, Long planId, String estado, LocalDate venceEn) {
        Restaurante r = new Restaurante();
        r.setNombre("Local " + subdominio);
        r.setSubdominio("met-" + subdominio);
        r.setEstado(estado);
        r.setPlanId(planId);
        r.setVenceEn(venceEn);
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
