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
 * El costo de un insumo contra un MySQL 8 real: se escribe en su ficha (cómo se compra, merma, proveedor), una compra más
 * nueva lo reemplaza, solo lo ve el administrador y viaja al copiarlo a otra sucursal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class CostoInsumoTest {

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
    void elCostoSaleDeLaFichaOdeLaUltimaCompra() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        Long r = restaurante("Costos " + s, "c-" + s);
        String admin = token(r, "admin", "ADMIN");
        String cocina = token(r, "cocina", "COCINA");
        String ajeno = token(restaurante("Ajeno " + s, "d-" + s), "admin", "ADMIN");

        long proveedor = enviar(admin, post("/api/proveedores"), Map.of("nombre", "Avícola"), 200).get("id").asLong();
        long suyo = enviar(ajeno, post("/api/proveedores"), Map.of("nombre", "Otra"), 200).get("id").asLong();

        // Jaba de 10 a S/ 160, con 5 % de merma.
        long pollo = enviar(admin, post("/api/inventario/insumos"),
                pollo(costo("Jaba", "10", "160.00", "5", proveedor)), 201).get("id").asLong();
        JsonNode costos = leer(admin, "/api/inventario/costos");
        assertThat(costos.get(0).get("costoUnitario").asDouble()).isEqualTo(16.0);
        assertThat(costos.get(0).get("costoReal").asDouble()).isEqualTo(16.842105);

        JsonNode ficha = leer(admin, "/api/inventario/costos/" + pollo);
        assertThat(ficha.get("origen").asString()).isEqualTo("FICHA");
        assertThat(ficha.get("presentacion").asString()).isEqualTo("Jaba");
        assertThat(ficha.get("proveedorId").asLong()).isEqualTo(proveedor);
        assertThat(ficha.get("recetas").size()).isZero();

        // Los costos no salen para cocina ni para otro restaurante, ni van en la lista de insumos.
        enviar(cocina, get("/api/inventario/costos"), null, 403);
        enviar(cocina, get("/api/inventario/costos/" + pollo), null, 403);
        enviar(ajeno, get("/api/inventario/costos/" + pollo), null, 404);
        assertThat(leer(cocina, "/api/inventario/insumos").get(0).has("costoUnitario")).isFalse();
        enviar(admin, put("/api/inventario/insumos/" + pollo),
                pollo(costo("Jaba", "10", "160.00", "5", suyo)), 404);
        enviar(admin, put("/api/inventario/insumos/" + pollo),
                pollo(costo("Jaba", "10", null, "5", null)), 400);

        // Una entrada con precio más nueva manda.
        enviar(admin, post("/api/inventario/insumos/" + pollo + "/movimientos"),
                Map.of("tipo", "ENTRADA", "cantidad", "10", "costoTotal", "200.00"), 201);
        assertThat(leer(admin, "/api/inventario/costos/" + pollo).get("origen").asString()).isEqualTo("COMPRA");

        // Guardar sin cambiar los números de la compra no los vuelve "escritos a mano"; sin "costo" no se toca nada.
        enviar(admin, put("/api/inventario/insumos/" + pollo),
                pollo(costo("Jaba", "10", "200.00", "0", proveedor)), 200);
        enviar(admin, put("/api/inventario/insumos/" + pollo), pollo(null), 200);
        JsonNode trasGuardar = leer(admin, "/api/inventario/costos/" + pollo);
        assertThat(trasGuardar.get("origen").asString()).isEqualTo("COMPRA");
        assertThat(trasGuardar.get("proveedorId").asLong()).isEqualTo(proveedor);

        // Si se escriben otros, mandan los de la ficha.
        enviar(admin, put("/api/inventario/insumos/" + pollo),
                pollo(costo("Jaba", "8", "136.00", "0", proveedor)), 200);
        assertThat(leer(admin, "/api/inventario/costos").get(0).get("costoReal").asDouble()).isEqualTo(17.0);

        // Al copiar la carta con sus insumos, el costo viaja.
        Long destino = restaurante("Sucursal " + s, "e-" + s);
        copiaCarta.copiar(r, destino, true);
        JsonNode copiado = leer(token(destino, "admin", "ADMIN"), "/api/inventario/costos");
        assertThat(copiado.get(0).get("costoUnitario").asDouble()).isEqualTo(17.0);
    }

    private static Map<String, Object> pollo(Map<String, Object> costo) {
        Map<String, Object> cuerpo = new LinkedHashMap<>(
                Map.of("nombre", "Pollo", "unidad", "UNIDAD", "stockMinimo", 0, "activo", true));
        if (costo != null) {
            cuerpo.put("costo", costo);
        }
        return cuerpo;
    }

    private static Map<String, Object> costo(String presentacion, String cantidad, String total, String merma,
                                             Long proveedor) {
        Map<String, Object> costo = new LinkedHashMap<>();
        costo.put("presentacion", presentacion);
        costo.put("cantidad", cantidad);
        costo.put("total", total);
        costo.put("mermaPct", merma);
        costo.put("proveedorId", proveedor);
        return costo;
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
