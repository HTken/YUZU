package com.yuzu.backend.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * El conteo físico y el tiempo de cocina de hoy, contra un MySQL 8 real: el conteo ajusta solo lo que no coincide y es
 * del administrador; las bebidas que no pasan por cocina no cuentan en el tiempo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class ConteoYCocinaTest {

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
    @Autowired
    private RestauranteRepository restaurantes;
    @Autowired
    private UsuarioRepository usuarios;

    @Test
    void elConteoAjustaSoloLoQueNoCoincide() throws Exception {
        String s = sufijo();
        Long r = restaurante("Conteo " + s, "k-" + s);
        String admin = token(r, "admin", "ADMIN");
        String cajero = token(r, "cajero", "CAJERO");
        String ajeno = token(restaurante("Ajeno " + s, "l-" + s), "admin", "ADMIN");
        long arroz = insumo(admin, "Arroz", "KG", 20);
        long kola = insumo(admin, "Kola", "UNIDAD", 25);

        List<Map<String, Object>> lineas = List.of(
                Map.of("insumoId", arroz, "contado", "18.5"), Map.of("insumoId", kola, "contado", "25"));
        enviar(cajero, post("/api/inventario/conteo"), Map.of("lineas", lineas), 403);
        enviar(ajeno, post("/api/inventario/conteo"), Map.of("lineas", lineas), 404);
        enviar(admin, post("/api/inventario/conteo"), Map.of("lineas", List.of(lineas.get(0), lineas.get(0))), 400);
        enviar(admin, post("/api/inventario/conteo"),
                Map.of("lineas", List.of(Map.of("insumoId", kola, "contado", "2.5"))), 400);

        JsonNode hecho = enviar(admin, post("/api/inventario/conteo"), Map.of("lineas", lineas), 200);
        assertThat(hecho.get("contados").asInt()).isEqualTo(2);
        assertThat(hecho.get("ajustados").asInt()).isEqualTo(1);
        JsonNode historial = leer(admin, "/api/inventario/insumos/" + arroz + "/movimientos");
        assertThat(historial.get(0).get("tipo").asString()).isEqualTo("AJUSTE");
        assertThat(historial.get(0).get("stockResultante").asDouble()).isEqualTo(18.5);
        // La kola coincidía: sigue solo con su stock inicial.
        assertThat(leer(admin, "/api/inventario/insumos/" + kola + "/movimientos").size()).isEqualTo(1);
    }

    @Test
    void elTiempoDeCocinaCuentaSoloLoQuePasaPorCocina() throws Exception {
        String s = sufijo();
        Long r = restaurante("Cocina " + s, "m-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");
        String cocina = token(r, "cocina", "COCINA");

        assertThat(leer(mozo, "/api/inicio/cocina").get("minutos").isNull()).isTrue();

        long platos = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Platos", "orden", 1, "activo", true, "pasaPorCocina", true), 201).get("id").asLong();
        long bebidas = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Bebidas", "orden", 2, "activo", true, "pasaPorCocina", false), 201).get("id").asLong();
        long pollo = producto(admin, platos, "Pollo", "70.00");
        long kola = producto(admin, bebidas, "Kola", "5.00");
        long pedido = enviar(mozo, post("/api/pedidos/llevar"),
                Map.of("tipo", "PARA_LLEVAR", "contactoNombre", "Rosa", "costoEnvio", 0), 201).get("id").asLong();
        JsonNode conPollo = item(mozo, pedido, pollo, 2);
        item(mozo, pedido, kola, 1);
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), null, 200);
        long itemPollo = conPollo.get("items").get(0).get("id").asLong();
        enviar(cocina, post("/api/cocina/listo"), Map.of("itemIds", List.of(itemPollo)), 200);

        JsonNode hoy = leer(mozo, "/api/inicio/cocina");
        assertThat(hoy.get("platos").asInt()).isEqualTo(2);
        assertThat(hoy.get("minutos").asInt()).isZero();
    }

    private long insumo(String admin, String nombre, String unidad, int stock) throws Exception {
        return enviar(admin, post("/api/inventario/insumos"),
                Map.of("nombre", nombre, "unidad", unidad, "stockMinimo", 0, "stockInicial", stock, "activo", true), 201)
                .get("id").asLong();
    }

    private JsonNode item(String token, long pedido, long producto, int cantidad) throws Exception {
        return enviar(token, post("/api/pedidos/" + pedido + "/items"),
                Map.of("productoId", producto, "cantidad", cantidad), 201);
    }

    private long producto(String token, long categoria, String nombre, String precio) throws Exception {
        return enviar(token, post("/api/productos"),
                Map.of("categoriaId", categoria, "nombre", nombre, "precio", precio, "activo", true), 201)
                .get("id").asLong();
    }

    private JsonNode leer(String token, String ruta) throws Exception {
        return json.readTree(mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private JsonNode enviar(String token, MockHttpServletRequestBuilder peticion, Object cuerpo, int esperado)
            throws Exception {
        peticion.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
        }
        String texto = mockMvc.perform(peticion).andExpect(status().is(esperado))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return texto.isBlank() ? json.createObjectNode() : json.readTree(texto);
    }

    private Long restaurante(String nombre, String subdominio) {
        Restaurante r = new Restaurante();
        r.setNombre(nombre);
        r.setSubdominio(subdominio);
        r.setEstado("ACTIVO");
        r.setPlanId(planes.findByCodigo("ESTANDAR").orElseThrow().getId());
        r.setVenceEn(LocalDate.now().plusDays(30));
        return restaurantes.save(r).getId();
    }

    /** Crea el usuario (una vez) y devuelve su token. */
    private String token(Long restauranteId, String usuario, String rol) {
        Usuario u = new Usuario();
        u.setRestauranteId(restauranteId);
        u.setUsuario(usuario);
        u.setNombre(rol.substring(0, 1) + rol.substring(1).toLowerCase());
        u.setRol(rol);
        u.setActivo(true);
        u.setClaveHash("sin-uso-en-esta-prueba");
        Long id = usuarios.save(u).getId();
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(id))
                .claim("restauranteId", restauranteId).claim("usuario", usuario).claim("rol", rol).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().substring(0, 6);
    }
}
