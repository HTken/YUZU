package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import com.yuzu.backend.plan.Plan;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Las correcciones de la consola contra un MySQL 8 real: renovar con otro plan y monto, corregir y anular el último
 * pago, cambiar el vencimiento, editar los datos, y que lo anulado no cuente como ingreso.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class CorreccionesConsolaTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtEncoder jwtEncoder;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private PlanRepository planes;

    @Test
    void seCorrigeSeAnulaYElVencimientoVuelve() throws Exception {
        String sub = "c" + UUID.randomUUID().toString().substring(0, 8);
        List<Long> porPrecio = planes.findAll().stream()
                .sorted(Comparator.comparing(Plan::getPrecioMensual)).map(Plan::getId).toList();
        Long barato = porPrecio.get(0);
        Long caro = porPrecio.get(porPrecio.size() - 1);
        BigDecimal precioCaro = planes.findById(caro).orElseThrow().getPrecioMensual();
        double ingresosAntes = leer("/api/plataforma/metricas").get("resumen").get("ingresosMes").asDouble();

        Map<String, Object> nuevo = new LinkedHashMap<>(Map.of("nombre", "Pollería " + sub, "subdominio", sub,
                "planId", barato, "diasDePrueba", 14, "adminUsuario", "dueno", "adminNombre", "Dueña",
                "adminClave", "clave-segura-1", "whatsapp", "987 654 321"));
        JsonNode creado = enviar(post("/api/plataforma/restaurantes"), nuevo, 201).get("restaurante");
        long id = creado.get("id").asLong();
        assertThat(creado.get("whatsapp").asString()).isEqualTo("51987654321");
        LocalDate prueba = LocalDate.parse(creado.get("venceEn").asString());

        // Renovar eligiendo por error el plan caro y 3 meses.
        Map<String, Object> pago = new LinkedHashMap<>(
                Map.of("meses", 3, "metodo", "YAPE", "referencia", "OP-" + sub, "planId", caro));
        JsonNode renovado = enviar(post("/api/plataforma/restaurantes/" + id + "/renovar"), pago, 200);
        assertThat(renovado.get("planId").asLong()).isEqualTo(caro);
        assertThat(LocalDate.parse(renovado.get("venceEn").asString())).isEqualTo(prueba.plusMonths(3));

        JsonNode historial = leer("/api/plataforma/restaurantes/" + id + "/pagos");
        JsonNode primero = historial.get("pagos").get(0);
        assertThat(primero.get("corregible").asBoolean()).isTrue();
        assertThat(primero.get("monto").asDouble()).isEqualTo(precioCaro.multiply(BigDecimal.valueOf(3)).doubleValue());
        long pagoId = primero.get("id").asLong();

        // Era el barato y 1 mes.
        Map<String, Object> bien = Map.of("planId", barato, "meses", 1, "metodo", "YAPE", "referencia", "OP-" + sub,
                "monto", "45.00");
        sinCuerpo(put("/api/plataforma/pagos/" + pagoId), bien, 204);
        JsonNode resumen = restaurante(id);
        assertThat(resumen.get("planId").asLong()).isEqualTo(barato);
        assertThat(LocalDate.parse(resumen.get("venceEn").asString())).isEqualTo(prueba.plusMonths(1));
        JsonNode corregido = leer("/api/plataforma/restaurantes/" + id + "/pagos");
        assertThat(corregido.get("pagos").get(0).get("monto").asDouble()).isEqualTo(45.0);
        assertThat(corregido.get("pagos").get(0).get("corregidoPor").asString()).isEqualTo("soporte.yuzu");
        assertThat(corregido.get("cambios").toString()).contains("Corrigió un pago", "meses 3 → 1");
        assertThat(leer("/api/plataforma/metricas").get("resumen").get("ingresosMes").asDouble())
                .isEqualTo(ingresosAntes + 45.0);

        // Un segundo pago: el primero ya no se puede tocar.
        enviar(post("/api/plataforma/restaurantes/" + id + "/renovar"),
                Map.of("meses", 1, "metodo", "EFECTIVO", "monto", "10.50"), 200);
        sinCuerpo(post("/api/plataforma/pagos/" + pagoId + "/anular"), Map.of("motivo", "x"), 409);
        long segundo = leer("/api/plataforma/restaurantes/" + id + "/pagos").get("pagos").get(0).get("id").asLong();

        // Se anula el segundo y luego el primero: la fecha vuelve a la de la prueba.
        sinCuerpo(post("/api/plataforma/pagos/" + segundo + "/anular"), Map.of("motivo", ""), 400);
        sinCuerpo(post("/api/plataforma/pagos/" + segundo + "/anular"), Map.of("motivo", "No era de ellos"), 204);
        sinCuerpo(post("/api/plataforma/pagos/" + pagoId + "/anular"), Map.of("motivo", "Duplicado"), 204);
        assertThat(LocalDate.parse(restaurante(id).get("venceEn").asString())).isEqualTo(prueba);
        assertThat(leer("/api/plataforma/metricas").get("resumen").get("ingresosMes").asDouble())
                .isEqualTo(ingresosAntes);
        // El número de operación queda libre para registrarlo bien.
        enviar(post("/api/plataforma/restaurantes/" + id + "/renovar"),
                Map.of("meses", 1, "metodo", "YAPE", "referencia", "OP-" + sub), 200);

        // Fecha puesta a mano: al pasado queda suspendido; al futuro vuelve a estar activo.
        LocalDate hoy = LocalDate.now(ZoneId.of("America/Lima"));
        sinCuerpo(put("/api/plataforma/restaurantes/" + id + "/vencimiento"),
                Map.of("fecha", hoy.minusDays(20).toString(), "motivo", "Prueba mal puesta"), 204);
        assertThat(restaurante(id).get("estado").asString()).isEqualTo("SUSPENDIDO");
        sinCuerpo(put("/api/plataforma/restaurantes/" + id + "/vencimiento"),
                Map.of("fecha", hoy.plusDays(7).toString(), "motivo", "Acordado"), 204);
        assertThat(restaurante(id).get("estado").asString()).isEqualTo("ACTIVO");

        // Editar los datos escritos mal.
        sinCuerpo(put("/api/plataforma/restaurantes/" + id),
                Map.of("nombre", "Pollería Bien Escrita", "ruc", "20608133161", "whatsapp", ""), 204);
        JsonNode editado = restaurante(id);
        assertThat(editado.get("nombre").asString()).isEqualTo("Pollería Bien Escrita");
        assertThat(editado.get("ruc").asString()).isEqualTo("20608133161");
        assertThat(editado.get("whatsapp").isNull()).isTrue();
    }

    private JsonNode restaurante(long id) throws Exception {
        for (JsonNode r : leer("/api/plataforma/restaurantes")) {
            if (r.get("id").asLong() == id) {
                return r;
            }
        }
        throw new AssertionError("No está el restaurante " + id);
    }

    private JsonNode leer(String ruta) throws Exception {
        return json.readTree(mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenPlataforma()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode enviar(MockHttpServletRequestBuilder peticion, Object cuerpo, int esperado) throws Exception {
        return json.readTree(mockMvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)))
                .andExpect(status().is(esperado))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private void sinCuerpo(MockHttpServletRequestBuilder peticion, Object cuerpo, int esperado) throws Exception {
        mockMvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)))
                .andExpect(status().is(esperado));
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
}
