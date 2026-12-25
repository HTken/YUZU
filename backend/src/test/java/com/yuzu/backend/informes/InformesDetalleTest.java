package com.yuzu.backend.informes;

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

/**
 * Los informes de detalle contra un MySQL 8 real (Testcontainers): canales, mozos, propinas, descuentos, anuladas,
 * margen, kardex y cierres de caja; solo para el administrador y sin mezclar restaurantes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class InformesDetalleTest {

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
    void informesDeDetalle() throws Exception {
        String s = sufijo();
        Long r = restaurante("Local " + s, "i-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");
        String cajero = token(r, "cajero", "CAJERO");
        String otro = token(restaurante("Ajeno " + s, "j-" + s), "admin", "ADMIN");

        long categoria = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Marina", "orden", 1, "activo", true, "pasaPorCocina", true), 201).get("id").asLong();
        long ceviche = producto(admin, categoria, "Ceviche", "20.00");
        long choros = producto(admin, categoria, "Choros", "18.00");
        long salon = enviar(admin, post("/api/salones"), Map.of("nombre", "Salón", "orden", 1, "activo", true), 201)
                .get("id").asLong();
        enviar(admin, post("/api/mesas/lote"),
                Map.of("salonId", salon, "prefijo", "Mesa", "desde", 1, "cantidad", 3, "capacidad", 4), 201);
        JsonNode mesas = leer(admin, "/api/mesas");
        long mesa1 = mesas.get(0).get("id").asLong();
        long mesa2 = mesas.get(1).get("id").asLong();

        // Insumo: 4 kg de pescado por S/ 80 (S/ 20 el kilo); el ceviche usa 0.25 kg.
        long pescado = enviar(admin, post("/api/inventario/insumos"),
                Map.of("nombre", "Pescado", "unidad", "KG", "stockMinimo", 0, "activo", true), 201).get("id").asLong();
        enviar(admin, post("/api/inventario/insumos/" + pescado + "/movimientos"),
                Map.of("tipo", "ENTRADA", "cantidad", "4", "costoTotal", "80.00"), 201);
        enviar(admin, put("/api/inventario/recetas/" + ceviche),
                Map.of("lineas", List.of(Map.of("insumoId", pescado, "cantidad", "0.25"))), 200);

        enviar(cajero, post("/api/caja/abrir"), Map.of("montoInicial", "100.00"), 201);

        // Mesa 1: 2 ceviches y 1 choros, 10 % de descuento a la cuenta, con S/ 5 de propina en Yape.
        long uno = enviar(mozo, post("/api/pedidos"), Map.of("mesaId", mesa1), 201).get("id").asLong();
        item(mozo, uno, ceviche, 2);
        item(mozo, uno, choros, 1);
        enviar(mozo, post("/api/pedidos/" + uno + "/enviar"), null, 200);
        enviar(admin, put("/api/pedidos/" + uno + "/descuento"),
                Map.of("tipo", "PORCENTAJE", "valor", "10", "motivo", "Cliente de la casa"), 200);
        enviar(cajero, post("/api/caja/pedidos/" + uno + "/cobrar"),
                Map.of("pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", "52.20")), "propina", "5.00",
                        "metodoPropina", "YAPE"), 200);

        // Mesa 2: se anula sin cobrar.
        long dos = enviar(mozo, post("/api/pedidos"), Map.of("mesaId", mesa2), 201).get("id").asLong();
        item(mozo, dos, choros, 2);
        enviar(mozo, post("/api/pedidos/" + dos + "/enviar"), null, 200);
        enviar(admin, post("/api/pedidos/" + dos + "/anular"), null, 200);

        // Para llevar: se cobra y después se anula la venta.
        long llevar = enviar(mozo, post("/api/pedidos/llevar"),
                Map.of("tipo", "PARA_LLEVAR", "contactoNombre", "Rosa", "costoEnvio", 0), 201).get("id").asLong();
        item(mozo, llevar, ceviche, 1);
        enviar(mozo, post("/api/pedidos/" + llevar + "/enviar"), null, 200);
        enviar(cajero, post("/api/caja/pedidos/" + llevar + "/cobrar"),
                Map.of("pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", "20.00"))), 200);
        enviar(admin, post("/api/caja/ventas/" + llevar + "/anular"),
                Map.of("motivo", "Se equivocaron de pedido", "devolverInsumos", false), 200);

        enviar(cajero, post("/api/caja/cerrar"), Map.of("efectivoContado", "150.00", "nota", "Faltó sencillo"), 200);

        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();
        String rango = "?desde=" + hoy + "&hasta=" + hoy;

        JsonNode cuentas = leer(admin, "/api/informes/cuentas" + rango);
        assertThat(cuentas.get("canales").get(0).get("total").asDouble()).isEqualTo(52.20);
        assertThat(cuentas.get("canales").get(1).get("cuentas").asInt()).isZero();
        assertThat(cuentas.get("mozos").get(0).get("mozo").asString()).isEqualTo("Mozo");
        assertThat(cuentas.get("propinas").get("total").asDouble()).isEqualTo(5.0);
        assertThat(cuentas.get("propinas").get("detalle").get(0).get("lugar").asString()).isEqualTo("Mesa 1");

        JsonNode descuentos = leer(admin, "/api/informes/descuentos" + rango);
        assertThat(descuentos.get("total").asDouble()).isEqualTo(5.80);
        assertThat(descuentos.get("cuentas").get(0).get("motivo").asString()).isEqualTo("Cuenta 10 %: Cliente de la casa");
        assertThat(descuentos.get("cuentas").get(0).get("por").asString()).isEqualTo("Admin");

        JsonNode anuladas = leer(admin, "/api/informes/anuladas" + rango);
        assertThat(anuladas.get("sinCobrar").asInt()).isEqualTo(1);
        assertThat(anuladas.get("cobradas").asInt()).isEqualTo(1);
        assertThat(anuladas.get("montoCobradas").asDouble()).isEqualTo(20.0);
        JsonNode sinCobrar = buscar(anuladas.get("cuentas"), "cobrada", "false");
        assertThat(sinCobrar.get("anuladaPor").asString()).isEqualTo("Admin");
        assertThat(sinCobrar.get("monto").asDouble()).isEqualTo(36.0);
        assertThat(buscar(anuladas.get("cuentas"), "cobrada", "true").get("motivo").asString())
                .isEqualTo("Se equivocaron de pedido");

        JsonNode margen = leer(admin, "/api/informes/margen" + rango);
        JsonNode delCeviche = buscar(margen.get("productos"), "nombre", "Ceviche");
        assertThat(delCeviche.get("costo").asDouble()).isEqualTo(10.0);
        assertThat(delCeviche.get("ganancia").asDouble()).isEqualTo(30.0);
        assertThat(buscar(margen.get("productos"), "nombre", "Choros").get("estado").asString()).isEqualTo("SIN_RECETA");

        JsonNode kardex = leer(admin, "/api/informes/kardex" + rango);
        assertThat(kardex.get("recortado").asBoolean()).isFalse();
        assertThat(kardex.get("movimientos").size()).isGreaterThanOrEqualTo(3);
        assertThat(kardex.get("movimientos").get(0).get("insumo").asString()).isEqualTo("Pescado");

        JsonNode cierres = leer(admin, "/api/informes/cierres" + rango);
        assertThat(cierres.get("turnos").size()).isEqualTo(1);
        assertThat(cierres.get("turnos").get(0).get("nota").asString()).isEqualTo("Faltó sencillo");

        // Otro restaurante no ve nada; el cajero no entra a los informes; las fechas mal escritas se explican.
        assertThat(leer(otro, "/api/informes/anuladas" + rango).get("cuentas").size()).isZero();
        assertThat(leer(otro, "/api/informes/kardex" + rango).get("movimientos").size()).isZero();
        assertThat(leer(otro, "/api/informes/cierres" + rango).get("turnos").size()).isZero();
        assertThat(leer(otro, "/api/informes/cuentas" + rango).get("mozos").size()).isZero();
        for (String informe : List.of("cuentas", "descuentos", "anuladas", "margen", "kardex", "cierres")) {
            enviar(cajero, get("/api/informes/" + informe + rango), null, 403);
            enviar(admin, get("/api/informes/" + informe + "?desde=ayer&hasta=" + hoy), null, 400);
        }
    }

    private static JsonNode buscar(JsonNode lista, String campo, String valor) {
        for (JsonNode n : lista) {
            if (n.get(campo).asString().equals(valor)) {
                return n;
            }
        }
        throw new AssertionError("No está " + campo + "=" + valor + " en " + lista);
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
