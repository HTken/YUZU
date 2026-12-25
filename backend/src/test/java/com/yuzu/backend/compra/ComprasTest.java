package com.yuzu.backend.compra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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

/** Registrar compras contra un MySQL 8 real: descuento, IGV, precio de referencia, rubro y quién puede. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class ComprasTest {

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
    void compraConDescuentoIgvYSinActualizarElPrecio() throws Exception {
        String s = sufijo();
        Long r = restaurante("Local " + s, "c-" + s);
        String admin = token(r, "admin", "ADMIN");
        String cajero = token(r, "cajero", "CAJERO");
        String otro = token(restaurante("Ajeno " + s, "d-" + s), "admin", "ADMIN");
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();

        long proveedor = enviar(admin, post("/api/proveedores"),
                Map.of("nombre", "Mercado", "rubro", "Verduras y cítricos"), 200).get("id").asLong();
        assertThat(leer(admin, "/api/proveedores").get(0).get("rubro").asString()).isEqualTo("Verduras y cítricos");
        long limon = insumo(admin, "Limón");
        long cebolla = insumo(admin, "Cebolla");

        // Primera compra: la referencia de precio (S/ 5 el kilo de limón).
        JsonNode primera = enviar(admin, post("/api/compras"), compra(proveedor, hoy, "NOTA_VENTA", "001-1",
                List.of(Map.of("insumoId", limon, "cantidad", "2", "costoTotal", "10.00")), "0", "INCLUIDO", true), 200);
        assertThat(primera.get("compra").get("comprobante").asString()).isEqualTo("Nota de venta 001-1");
        assertThat(primera.get("igv").asDouble()).isEqualTo(1.53);
        assertThat(primera.get("compra").get("pagadaEn").asString()).isEqualTo(hoy);

        // Segunda: S/ 30 de líneas, S/ 5 de descuento y 18 % encima; más cara, sin actualizar el precio de referencia.
        JsonNode segunda = enviar(admin, post("/api/compras"), compra(proveedor, hoy, "FACTURA", "F001-9",
                List.of(Map.of("insumoId", limon, "cantidad", "1", "costoTotal", "20.00"),
                        Map.of("insumoId", cebolla, "cantidad", "4", "costoTotal", "10.00")),
                "5", "SUMADO", false), 200);
        assertThat(segunda.get("subtotal").asDouble()).isEqualTo(30.0);
        assertThat(segunda.get("igv").asDouble()).isEqualTo(4.5);
        assertThat(segunda.get("compra").get("total").asDouble()).isEqualTo(29.5);
        assertThat(segunda.get("lineas").get(0).get("costoTotal").asDouble()).isEqualTo(20.0);

        // Al inventario va lo que de verdad costó: 29.50 repartido (19.67 limón, 9.83 cebolla).
        JsonNode kardex = leer(admin, "/api/informes/kardex?desde=" + hoy + "&hasta=" + hoy).get("movimientos");
        double costoDeLaSegunda = 0;
        for (JsonNode m : kardex) {
            if (m.get("nota").asString().contains("F001-9")) {
                costoDeLaSegunda += m.get("costo").asDouble();
            }
        }
        assertThat(Math.round(costoDeLaSegunda * 100)).isEqualTo(2950);

        // La referencia sigue siendo la primera compra; la cebolla todavía no tiene.
        JsonNode precios = leer(admin, "/api/compras/ultimos-precios");
        assertThat(precios.size()).isEqualTo(1);
        assertThat(precios.get(0).get("costoUnitario").asDouble()).isEqualTo(5.0);

        // Descuento igual al subtotal: no. Otro rol y otro restaurante: tampoco.
        enviar(admin, post("/api/compras"), compra(proveedor, hoy, "FACTURA", "F001-10",
                List.of(Map.of("insumoId", limon, "cantidad", "1", "costoTotal", "8.00")), "8", "INCLUIDO", true), 400);
        enviar(cajero, post("/api/compras"), compra(proveedor, hoy, "FACTURA", "F001-11",
                List.of(Map.of("insumoId", limon, "cantidad", "1", "costoTotal", "8.00")), "0", "INCLUIDO", true), 403);
        enviar(otro, post("/api/compras"), compra(proveedor, hoy, "FACTURA", "F001-12",
                List.of(Map.of("insumoId", limon, "cantidad", "1", "costoTotal", "8.00")), "0", "INCLUIDO", true), 404);
    }

    private Map<String, Object> compra(long proveedor, String fecha, String tipo, String numero,
                                       List<Map<String, Object>> lineas, String descuento, String igv,
                                       boolean actualiza) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("proveedorId", proveedor);
        m.put("fecha", fecha);
        m.put("tipoComprobante", tipo);
        m.put("numeroComprobante", numero);
        m.put("condicion", "CONTADO");
        m.put("lineas", lineas);
        m.put("metodoPago", "YAPE");
        m.put("deCaja", false);
        m.put("descuento", descuento);
        m.put("igvModo", igv);
        m.put("actualizaPrecio", actualiza);
        return m;
    }

    private long insumo(String token, String nombre) throws Exception {
        return enviar(token, post("/api/inventario/insumos"),
                Map.of("nombre", nombre, "unidad", "KG", "stockMinimo", 0, "activo", true), 201).get("id").asLong();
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
