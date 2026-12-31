package com.yuzu.backend.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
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

import com.yuzu.backend.catalogo.CopiaCartaService;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Categorías de insumos contra un MySQL 8 real: el administrador las arma, los insumos se asignan desde la categoría o
 * desde su ficha, otro restaurante no puede tocarlas, al borrarlas no se pierde nada y se copian a otra sucursal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class CategoriasInsumoTest {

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
    @Autowired
    private CopiaCartaService copiaCarta;

    @Test
    void losInsumosSeOrdenanEnCategorias() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        Long r = restaurante("Insumos " + s, "i-" + s);
        String admin = token(r, "admin", "ADMIN");
        String cocina = token(r, "cocina", "COCINA");
        String ajeno = token(restaurante("Ajeno " + s, "a-" + s), "admin", "ADMIN");

        long aji = insumo(admin, "Ají limo", null, 201).get("id").asLong();
        long cebolla = insumo(admin, "Cebolla", null, 201).get("id").asLong();

        // Solo el administrador las arma; la cocina las ve.
        enviar(cocina, post("/api/inventario/categorias"), categoria("Verduras", List.of()), 403);
        JsonNode lista = enviar(admin, post("/api/inventario/categorias"),
                categoria("Verduras", List.of(aji, cebolla)), 201);
        long verduras = lista.get(0).get("id").asLong();
        enviar(admin, post("/api/inventario/categorias"), categoria("verduras", null), 409);
        assertThat(leer(cocina, "/api/inventario/categorias").get(0).get("nombre").asString()).isEqualTo("Verduras");
        assertThat(leer(admin, "/api/inventario/insumos").get(0).get("categoriaId").asLong()).isEqualTo(verduras);

        // Otro restaurante ni las ve ni las usa.
        assertThat(leer(ajeno, "/api/inventario/categorias").size()).isZero();
        enviar(ajeno, put("/api/inventario/categorias/" + verduras), categoria("Robo", null), 404);
        enviar(ajeno, delete("/api/inventario/categorias/" + verduras), null, 404);
        insumo(ajeno, "Intruso", verduras, 404);
        enviar(ajeno, post("/api/inventario/categorias"), categoria("Suyos", List.of(aji)), 404);

        // Desde la ficha del insumo y desde la categoría; la que no se marca queda sin categoría.
        JsonNode arroz = insumo(admin, "Arroz", verduras, 201);
        assertThat(arroz.get("categoriaId").asLong()).isEqualTo(verduras);
        enviar(admin, put("/api/inventario/categorias/" + verduras), categoria("Verduras frescas", List.of(aji)), 200);
        JsonNode insumos = leer(admin, "/api/inventario/insumos");
        assertThat(buscar(insumos, "Ají limo").get("categoriaId").asLong()).isEqualTo(verduras);
        assertThat(buscar(insumos, "Cebolla").get("categoriaId").isNull()).isTrue();
        assertThat(buscar(insumos, "Arroz").get("categoriaId").isNull()).isTrue();

        // Copiar la carta con sus insumos a otra sucursal lleva la categoría.
        Long destino = restaurante("Sucursal " + s, "s-" + s);
        copiaCarta.copiar(r, destino, true);
        String adminDestino = token(destino, "admin", "ADMIN");
        JsonNode copiadas = leer(adminDestino, "/api/inventario/categorias");
        assertThat(copiadas.size()).isEqualTo(1);
        assertThat(buscar(leer(adminDestino, "/api/inventario/insumos"), "Ají limo").get("categoriaId").asLong())
                .isEqualTo(copiadas.get(0).get("id").asLong());

        // Borrar la categoría no borra los insumos.
        assertThat(enviar(admin, delete("/api/inventario/categorias/" + verduras), null, 200).size()).isZero();
        JsonNode despues = leer(admin, "/api/inventario/insumos");
        assertThat(despues.size()).isEqualTo(3);
        assertThat(buscar(despues, "Ají limo").get("categoriaId").isNull()).isTrue();
    }

    private JsonNode insumo(String token, String nombre, Long categoriaId, int estado) throws Exception {
        Map<String, Object> cuerpo = new LinkedHashMap<>(
                Map.of("nombre", nombre, "unidad", "KG", "stockMinimo", 0, "activo", true));
        cuerpo.put("categoriaId", categoriaId);
        return enviar(token, post("/api/inventario/insumos"), cuerpo, estado);
    }

    private static Map<String, Object> categoria(String nombre, List<Long> insumos) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("nombre", nombre);
        cuerpo.put("insumoIds", insumos);
        return cuerpo;
    }

    private static JsonNode buscar(JsonNode lista, String nombre) {
        for (JsonNode n : lista) {
            if (nombre.equals(n.get("nombre").asString())) {
                return n;
            }
        }
        throw new AssertionError("No está " + nombre);
    }

    private JsonNode leer(String token, String ruta) throws Exception {
        return enviar(token, get(ruta), null, 200);
    }

    private JsonNode enviar(String token, MockHttpServletRequestBuilder peticion, Object cuerpo, int esperado)
            throws Exception {
        peticion.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
        }
        String texto = mockMvc.perform(peticion).andExpect(status().is(esperado))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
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

    private String token(Long restauranteId, String usuario, String rol) {
        Usuario u = new Usuario();
        u.setRestauranteId(restauranteId);
        u.setUsuario(usuario);
        u.setNombre(usuario);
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
}
