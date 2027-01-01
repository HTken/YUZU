package com.yuzu.backend.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.Collections;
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
 * El precio según el día contra un MySQL 8 real: se cobra el de hoy (hora de Lima) al pedir y en la carta QR, viaja al
 * copiar la carta y se puede volver al mismo precio todos los días.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class PrecioPorDiaTest {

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
    void seCobraElPrecioDeHoy() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        Long r = restaurante("Precios " + s, "p-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");

        // Todos los días a 10, menos hoy a 12.50.
        int hoy = LocalDate.now(ZoneId.of("America/Lima")).getDayOfWeek().getValue() - 1;
        List<String> semana = new ArrayList<>(Collections.nCopies(7, "10.00"));
        semana.set(hoy, "12.50");

        long categoria = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Platos", "orden", 1, "activo", true, "pasaPorCocina", true), 201).get("id").asLong();
        enviar(admin, post("/api/productos"), plato(categoria, semana.subList(0, 6)), 400);
        JsonNode creado = enviar(admin, post("/api/productos"), plato(categoria, semana), 201);
        long id = creado.get("id").asLong();
        assertThat(creado.get("precio").asDouble()).isEqualTo(12.5);
        assertThat(leer(mozo, "/api/productos").get(0).get("preciosDia").size()).isEqualTo(7);

        // Al pedir se cobra el de hoy.
        long pedido = enviar(mozo, post("/api/pedidos/llevar"),
                Map.of("tipo", "PARA_LLEVAR", "contactoNombre", "Rosa", "costoEnvio", 0), 201).get("id").asLong();
        JsonNode cuenta = enviar(mozo, post("/api/pedidos/" + pedido + "/items"),
                Map.of("productoId", id, "cantidad", 2), 201);
        assertThat(cuenta.get("items").get(0).get("precioUnitario").asDouble()).isEqualTo(12.5);

        // Y es el que ve el comensal en la carta QR.
        long salon = enviar(admin, post("/api/salones"), Map.of("nombre", "Salón", "orden", 1, "activo", true), 201)
                .get("id").asLong();
        enviar(admin, post("/api/mesas/lote"),
                Map.of("salonId", salon, "prefijo", "Mesa", "desde", 1, "cantidad", 1, "capacidad", 4), 201);
        String codigo = leer(admin, "/api/mesas").get(0).get("codigoQr").asString();
        JsonNode carta = json.readTree(mockMvc.perform(get("/api/carta/" + codigo)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(carta.get("categorias").get(0).get("productos").get(0).get("precio").asDouble()).isEqualTo(12.5);

        // Viaja al copiar la carta a otra sucursal.
        Long destino = restaurante("Sucursal " + s, "q-" + s);
        copiaCarta.copiar(r, destino, false);
        JsonNode copiado = leer(token(destino, "admin", "ADMIN"), "/api/productos").get(0);
        assertThat(copiado.get("precio").asDouble()).isEqualTo(12.5);
        assertThat(copiado.get("preciosDia").size()).isEqualTo(7);

        // De vuelta al mismo precio todos los días.
        JsonNode igual = enviar(admin, put("/api/productos/" + id), plato(categoria, null), 200);
        assertThat(igual.get("preciosDia").isNull()).isTrue();
        assertThat(igual.get("precio").asDouble()).isEqualTo(9.0);
    }

    private static Map<String, Object> plato(long categoria, List<String> semana) {
        Map<String, Object> cuerpo = new LinkedHashMap<>(
                Map.of("categoriaId", categoria, "nombre", "Ceviche", "precio", "9.00", "activo", true));
        cuerpo.put("preciosDia", semana);
        return cuerpo;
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
