package com.yuzu.backend.comprobante;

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
 * Boletas y facturas contra un MySQL 8 real: se numeran al cobrar, dejan nota de crédito al anular, se listan y no se
 * mezclan entre restaurantes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class ComprobantesTest {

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
    void seEmitenAlCobrarSeAnulanYSeListan() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        Long r = restaurante("Comprobantes " + s, "c-" + s);
        String admin = token(r, "admin", "ADMIN");
        String cajero = token(r, "cajera", "CAJERO");
        String mozo = token(r, "mozo", "MOZO");
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();

        long categoria = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Platos", "orden", 1, "activo", true, "pasaPorCocina", false), 201).get("id").asLong();
        long plato = enviar(admin, post("/api/productos"),
                Map.of("categoriaId", categoria, "nombre", "Pollo", "precio", "50.00", "activo", true), 201)
                .get("id").asLong();
        enviar(cajero, post("/api/caja/abrir"), Map.of("montoInicial", 100), 201);

        // Sin RUC del negocio no hay boletas.
        long primero = cuenta(mozo, plato);
        JsonNode sinRuc = cobrar(cajero, primero, Map.of("tipo", "BOLETA"), 409);
        assertThat(sinRuc.get("mensaje").asString()).contains("RUC");
        enviar(admin, put("/api/negocio"), Map.of("razonSocial", "Pruebas S.A.C.", "ruc", "20608133161",
                "anchoTicketMm", 80), 200);

        // Boleta sin datos, factura con RUC y nota de venta.
        JsonNode boleta = cobrar(cajero, primero, Map.of("tipo", "BOLETA"), 200);
        assertThat(boleta.get("comprobante").get("numero").asString()).isEqualTo("B001-00000001");
        long segundo = cuenta(mozo, plato);
        cobrar(cajero, segundo, Map.of("tipo", "FACTURA", "documento", "123", "nombre", "X"), 400);
        JsonNode factura = cobrar(cajero, segundo, Map.of("tipo", "FACTURA", "documento", "10466234970",
                "nombre", "Celis Moya", "direccion", "Av. Lima 123"), 200);
        assertThat(factura.get("comprobante").get("numero").asString()).isEqualTo("F001-00000001");
        long tercero = cuenta(mozo, plato);
        JsonNode nota = cobrar(cajero, tercero, null, 200);
        assertThat(nota.get("comprobante").isNull()).isTrue();

        // Los datos del RUC se recuerdan.
        assertThat(leer(cajero, "/api/comprobantes/cliente?documento=10466234970").get("nombre").asString())
                .isEqualTo("Celis Moya");
        assertThat(leer(cajero, "/api/comprobantes/emisor").get("ruc").asString()).isEqualTo("20608133161");

        // El ticket lleva el comprobante.
        JsonNode ticket = leer(cajero, "/api/caja/ventas/" + segundo + "/ticket");
        assertThat(ticket.get("comprobante").get("direccion").asString()).isEqualTo("Av. Lima 123");

        // Al anular la factura queda su nota de crédito, y el documento se puede seguir viendo.
        enviar(admin, post("/api/caja/ventas/" + segundo + "/anular"),
                Map.of("motivo", "Se cobró dos veces", "devolverInsumos", false), 200);
        JsonNode filas = leer(cajero, "/api/comprobantes?desde=" + hoy + "&hasta=" + hoy);
        assertThat(filas.size()).isEqualTo(4);
        JsonNode credito = fila(filas, "NOTA_CREDITO");
        assertThat(credito.get("numero").asString()).isEqualTo("FC01-00000001");
        assertThat(credito.get("anula").asString()).isEqualTo("F001-00000001");
        assertThat(fila(filas, "FACTURA").get("anulado").asBoolean()).isTrue();
        assertThat(fila(filas, "BOLETA").get("anulado").asBoolean()).isFalse();
        assertThat(fila(filas, "NOTA_VENTA").get("numero").asString()).isEqualTo("000003");

        JsonNode anulada = leer(cajero, "/api/comprobantes/ventas/" + segundo);
        assertThat(anulada.get("anulado").asBoolean()).isTrue();
        JsonNode documentoNota = leer(cajero, "/api/comprobantes/notas/" + credito.get("notaId").asLong());
        assertThat(documentoNota.get("comprobante").get("motivo").asString()).isEqualTo("Se cobró dos veces");
        assertThat(documentoNota.get("comprobante").get("anula").asString()).isEqualTo("F001-00000001");

        // El mozo no entra, y otro restaurante no ve nada de esto.
        mockMvc.perform(get("/api/comprobantes?desde=" + hoy + "&hasta=" + hoy)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + mozo)).andExpect(status().isForbidden());
        Long otro = restaurante("Otro " + s, "o-" + s);
        String adminOtro = token(otro, "admin", "ADMIN");
        assertThat(leer(adminOtro, "/api/comprobantes?desde=" + hoy + "&hasta=" + hoy).size()).isZero();
        mockMvc.perform(get("/api/comprobantes/ventas/" + segundo)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminOtro)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/comprobantes/notas/" + credito.get("notaId").asLong())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminOtro)).andExpect(status().isNotFound());
    }

    private long cuenta(String mozo, long plato) throws Exception {
        long pedido = enviar(mozo, post("/api/pedidos/llevar"),
                Map.of("tipo", "PARA_LLEVAR", "contactoNombre", "Rosa", "costoEnvio", 0), 201).get("id").asLong();
        enviar(mozo, post("/api/pedidos/" + pedido + "/items"), Map.of("productoId", plato, "cantidad", 1), 201);
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), Map.of(), 200);
        return pedido;
    }

    private JsonNode cobrar(String token, long pedido, Map<String, ?> comprobante, int esperado) throws Exception {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", "50.00")));
        cuerpo.put("comprobante", comprobante);
        return enviar(token, post("/api/caja/pedidos/" + pedido + "/cobrar"), cuerpo, esperado);
    }

    private static JsonNode fila(JsonNode filas, String tipo) {
        for (JsonNode f : filas) {
            if (f.get("tipo").asString().equals(tipo)) {
                return f;
            }
        }
        throw new AssertionError("Falta " + tipo);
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
