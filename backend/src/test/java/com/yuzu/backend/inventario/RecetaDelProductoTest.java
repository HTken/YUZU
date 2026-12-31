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
 * La receta dentro del producto contra un MySQL 8 real: el costo de cada insumo sale de su última entrada, "Descontar
 * inventario al vender" se respeta al cobrar, y ni el cajero ni otro restaurante ven costos ajenos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class RecetaDelProductoTest {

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
    void descontarInventarioAlVenderSeRespeta() throws Exception {
        String s = sufijo();
        Long r = restaurante("Pollería " + s, "p-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");
        String cajero = token(r, "cajero", "CAJERO");
        String ajeno = token(restaurante("Ajeno " + s, "q-" + s), "admin", "ADMIN");

        long categoria = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Brasa", "orden", 1, "activo", true, "pasaPorCocina", true), 201).get("id").asLong();
        long plato = producto(admin, categoria, "1 pollo", "70.00");
        long pollo = enviar(admin, post("/api/inventario/insumos"),
                Map.of("nombre", "Pollo", "unidad", "UNIDAD", "stockMinimo", 0, "activo", true), 201).get("id").asLong();
        enviar(admin, post("/api/inventario/insumos/" + pollo + "/movimientos"),
                Map.of("tipo", "ENTRADA", "cantidad", "10", "costoTotal", "160.00"), 201);

        // El costo por unidad sale de la última entrada.
        JsonNode costos = leer(admin, "/api/inventario/recetas/costos");
        assertThat(costos.get(0).get("insumoId").asLong()).isEqualTo(pollo);
        assertThat(costos.get(0).get("costoUnitario").asDouble()).isEqualTo(16.0);
        enviar(cajero, get("/api/inventario/recetas/costos"), null, 403);
        assertThat(leer(ajeno, "/api/inventario/recetas/costos").size()).isZero();
        enviar(ajeno, get("/api/inventario/recetas/" + plato), null, 404);

        // Apagado: la receta queda guardada, pero vender no mueve el stock.
        List<Map<String, Object>> lineas = List.of(Map.of("insumoId", pollo, "cantidad", "1"));
        enviar(admin, put("/api/inventario/recetas/" + plato),
                Map.of("lineas", lineas, "descuentaInventario", false), 200);
        enviar(cajero, post("/api/caja/abrir"), Map.of("montoInicial", "100.00"), 201);
        vender(mozo, cajero, plato);
        assertThat(stock(admin)).isEqualTo(10.0);

        // Guardar sin decir nada del interruptor no lo cambia.
        JsonNode guardada = enviar(admin, put("/api/inventario/recetas/" + plato), Map.of("lineas", lineas), 200);
        assertThat(guardada.get("descuentaInventario").asBoolean()).isFalse();

        // Encendido: ya descuenta.
        enviar(admin, put("/api/inventario/recetas/" + plato),
                Map.of("lineas", lineas, "descuentaInventario", true), 200);
        assertThat(leer(admin, "/api/inventario/recetas/" + plato).get("descuentaInventario").asBoolean()).isTrue();
        vender(mozo, cajero, plato);
        assertThat(stock(admin)).isEqualTo(8.0);
    }

    private void vender(String mozo, String cajero, long plato) throws Exception {
        long pedido = enviar(mozo, post("/api/pedidos/llevar"),
                Map.of("tipo", "PARA_LLEVAR", "contactoNombre", "Rosa", "costoEnvio", 0), 201).get("id").asLong();
        item(mozo, pedido, plato, 2);
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), null, 200);
        enviar(cajero, post("/api/caja/pedidos/" + pedido + "/cobrar"),
                Map.of("pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", "140.00"))), 200);
    }

    private double stock(String admin) throws Exception {
        return leer(admin, "/api/inventario/insumos").get(0).get("stockActual").asDouble();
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
