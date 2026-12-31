package com.yuzu.backend.opciones;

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
import java.util.ArrayList;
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
 * Toppings y opciones contra un MySQL 8 real: el administrador arma los grupos, el mozo elige al pedir (con su precio),
 * sale en Cocina, comanda, precuenta, ticket y carta, se respeta al cobrar por separado y se copia a otra sucursal.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class ToppingsTest {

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
    void losToppingsSeEligenAlPedirYLleganATodosLosPapeles() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        Long r = restaurante("Toppings " + s, "t-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");
        String cocina = token(r, "cocina", "COCINA");
        String ajeno = token(restaurante("Ajeno " + s, "a-" + s), "admin", "ADMIN");

        long platos = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Platos", "orden", 1, "activo", true, "pasaPorCocina", true), 201).get("id").asLong();
        long lomo = producto(admin, platos, "Lomo saltado", "30.00");
        long kola = producto(admin, platos, "Inca Kola", "4.00");

        // Solo el administrador arma los grupos, y con sus reglas.
        enviar(mozo, post("/api/opciones"), grupo("Extras", 0, 1, List.of(opcion("Huevo", 2)), List.of(lomo)), 403);
        enviar(admin, post("/api/opciones"), grupo("Extras", 2, 1, List.of(opcion("Huevo", 2)), List.of()), 400);
        enviar(admin, post("/api/opciones"), grupo("Extras", 0, 1, List.of(), List.of()), 400);
        enviar(admin, post("/api/opciones"),
                grupo("Extras", 0, 3, List.of(opcion("Huevo frito", 2), opcion("Arroz", 4), agotada("Queso", 3)),
                        List.of(lomo)), 201);
        JsonNode grupos = enviar(admin, post("/api/opciones"),
                grupo("Tamaño", 1, 1, List.of(opcion("Personal", 0), opcion("Fuente", 18)), List.of(lomo)), 201);
        enviar(admin, post("/api/opciones"), grupo("tamaño", 0, 1, List.of(opcion("X", 0)), List.of()), 409);
        // Lo obligatorio va primero.
        assertThat(grupos.get(0).get("nombre").asString()).isEqualTo("Tamaño");
        long idTamano = grupos.get(0).get("id").asLong();
        long personal = grupos.get(0).get("opciones").get(0).get("id").asLong();
        long fuente = grupos.get(0).get("opciones").get(1).get("id").asLong();
        long huevo = grupos.get(1).get("opciones").get(0).get("id").asLong();
        long arroz = grupos.get(1).get("opciones").get(1).get("id").asLong();
        long queso = grupos.get(1).get("opciones").get(2).get("id").asLong();
        assertThat(leer(mozo, "/api/opciones").size()).isEqualTo(2);
        assertThat(leer(ajeno, "/api/opciones").size()).isZero();
        enviar(ajeno, put("/api/opciones/" + idTamano), grupo("Robo", 0, 1, List.of(opcion("X", 0)), List.of()), 404);
        enviar(ajeno, delete("/api/opciones/" + idTamano), null, 404);
        enviar(ajeno, post("/api/opciones"), grupo("Intruso", 0, 1, List.of(opcion("X", 0)), List.of(lomo)), 404);

        long salon = enviar(admin, post("/api/salones"), Map.of("nombre", "Salón", "orden", 1, "activo", true), 201)
                .get("id").asLong();
        JsonNode mesa = enviar(admin, post("/api/mesas"),
                Map.of("salonId", salon, "nombre", "Mesa 1", "capacidad", 4, "activo", true), 201);
        long pedido = enviar(mozo, post("/api/pedidos"), Map.of("mesaId", mesa.get("id").asLong()), 201)
                .get("id").asLong();

        // Lo que no cumple las reglas no entra.
        assertThat(agregar(mozo, pedido, lomo, List.of(), 400).get("mensaje").asString()).contains("«Tamaño»");
        agregar(mozo, pedido, lomo, List.of(personal, fuente), 400);
        agregar(mozo, pedido, lomo, List.of(personal, queso), 409);
        agregar(mozo, pedido, kola, List.of(huevo), 409);

        // El precio suma lo elegido; lo igual se junta en una línea y lo distinto va aparte.
        agregar(mozo, pedido, lomo, List.of(huevo, fuente), 201);
        agregar(mozo, pedido, lomo, List.of(fuente, huevo), 201);
        JsonNode cuenta = agregar(mozo, pedido, lomo, List.of(personal), 201);
        assertThat(cuenta.get("items").size()).isEqualTo(2);
        JsonNode grande = cuenta.get("items").get(0);
        assertThat(grande.get("cantidad").asInt()).isEqualTo(2);
        assertThat(grande.get("precioUnitario").asDouble()).isEqualTo(50.0);
        assertThat(grande.get("opciones").toString()).contains("Fuente", "Huevo frito");
        assertThat(cuenta.get("total").asDouble()).isEqualTo(130.0);

        // Cambiar los toppings de algo que aún no se envió.
        long chico = cuenta.get("items").get(1).get("id").asLong();
        enviar(mozo, put("/api/pedidos/" + pedido + "/items/" + chico),
                Map.of("cantidad", 1, "opciones", List.of(arroz)), 400);
        JsonNode cambiada = enviar(mozo, put("/api/pedidos/" + pedido + "/items/" + chico),
                Map.of("cantidad", 1, "opciones", List.of(personal, arroz)), 200);
        assertThat(cambiada.get("total").asDouble()).isEqualTo(134.0);
        // Sin mandar opciones se conservan.
        JsonNode conNota = enviar(mozo, put("/api/pedidos/" + pedido + "/items/" + chico),
                Map.of("cantidad", 1, "nota", "Sin ají"), 200);
        assertThat(conNota.get("items").get(1).get("opciones").toString()).contains("Arroz");

        // Cocina y la comanda lo muestran.
        String desde = Instant.now().minus(1, ChronoUnit.MINUTES).toString();
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), null, 200);
        JsonNode enCocina = leer(cocina, "/api/cocina").get("pendientes").get(0).get("items");
        assertThat(enCocina.get(0).get("opciones").toString()).isEqualTo("[\"Fuente\",\"Huevo frito\"]");
        JsonNode comanda = leer(cocina, "/api/impresiones/pendientes?areas=0&precuentas=false&desde=" + desde)
                .get(0).get("comanda");
        assertThat(comanda.get("items").get(0).get("opciones").get(0).get("nombre").asString()).isEqualTo("Fuente");

        // Precuenta, cobro por separado y ticket.
        enviar(admin, post("/api/caja/abrir"), Map.of("montoInicial", 100), 201);
        JsonNode precuenta = enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 200)
                .get("documento").get("precuenta");
        assertThat(precuenta.get("items").get(0).get("opciones").toString()).contains("Huevo frito");
        long linea = conNota.get("items").get(0).get("id").asLong();
        JsonNode cobro = enviar(admin, post("/api/caja/pedidos/" + pedido + "/cobrar-parte"),
                Map.of("items", List.of(Map.of("itemId", linea, "cantidad", 1)),
                        "pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", 50))), 200);
        JsonNode ticket = leer(admin, "/api/caja/ventas/" + cobro.get("pedidoId").asLong() + "/ticket");
        assertThat(ticket.get("lineas").get(0).get("opciones").toString()).contains("Fuente", "Huevo frito");
        assertThat(ticket.get("total").asDouble()).isEqualTo(50.0);
        assertThat(leer(mozo, "/api/pedidos/" + pedido).get("total").asDouble()).isEqualTo(84.0);

        // La carta del QR dice qué se puede elegir (sin lo agotado).
        JsonNode carta = json.readTree(mockMvc.perform(get("/api/carta/" + mesa.get("codigoQr").asString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        JsonNode lomoEnCarta = null;
        for (JsonNode p : carta.get("categorias").get(0).get("productos")) {
            if ("Lomo saltado".equals(p.get("nombre").asString())) {
                lomoEnCarta = p;
            }
        }
        assertThat(lomoEnCarta.get("opciones").get(0).get("nombre").asString()).isEqualTo("Tamaño");
        assertThat(lomoEnCarta.get("opciones").toString()).doesNotContain("Queso");

        // Copiar la carta a otra sucursal lleva los grupos y sus platos.
        Long destino = restaurante("Sucursal " + s, "s-" + s);
        assertThat(copiaCarta.copiar(r, destino, false).gruposDeOpciones()).isEqualTo(2);
        String adminDestino = token(destino, "admin", "ADMIN");
        JsonNode copiados = leer(adminDestino, "/api/opciones");
        assertThat(copiados.size()).isEqualTo(2);
        assertThat(copiados.get(0).get("productoIds").size()).isEqualTo(1);
        assertThat(copiados.get(0).get("productoIds").get(0).asLong()).isNotEqualTo(lomo);

        // Guardar de nuevo actualiza las opciones; las que ya no vienen se quitan.
        Map<String, Object> cambio = grupo("Tamaño", 1, 1,
                List.of(conId(fuente, "Fuente familiar", 20), opcion("Mediana", 8)), List.of(kola));
        JsonNode despues = enviar(admin, put("/api/opciones/" + idTamano), cambio, 200);
        assertThat(despues.get(0).get("opciones").size()).isEqualTo(2);
        assertThat(despues.get(0).get("opciones").get(0).get("id").asLong()).isEqualTo(fuente);
        assertThat(despues.get(0).get("productoIds").get(0).asLong()).isEqualTo(kola);
        // Lo ya pedido no cambia.
        assertThat(leer(mozo, "/api/pedidos/" + pedido).get("items").toString()).contains("\"Fuente\"");

        // Eliminar el grupo no toca los pedidos, y el plato deja de exigirlo.
        enviar(admin, delete("/api/opciones/" + idTamano), null, 200);
        agregar(mozo, pedido, kola, List.of(), 201);
        assertThat(leer(mozo, "/api/pedidos/" + pedido).get("items").toString()).contains("Huevo frito");
    }

    private static Map<String, Object> grupo(String nombre, int minimo, int maximo, List<Map<String, Object>> opciones,
                                             List<Long> productos) {
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("nombre", nombre);
        g.put("minimo", minimo);
        g.put("maximo", maximo);
        g.put("opciones", opciones);
        g.put("productoIds", new ArrayList<>(productos));
        return g;
    }

    private static Map<String, Object> opcion(String nombre, int precio) {
        return new LinkedHashMap<>(Map.of("nombre", nombre, "precio", precio));
    }

    private static Map<String, Object> agotada(String nombre, int precio) {
        Map<String, Object> o = opcion(nombre, precio);
        o.put("activo", false);
        return o;
    }

    private static Map<String, Object> conId(long id, String nombre, int precio) {
        Map<String, Object> o = opcion(nombre, precio);
        o.put("id", id);
        return o;
    }

    private JsonNode agregar(String token, long pedido, long producto, List<Long> opciones, int estado)
            throws Exception {
        return enviar(token, post("/api/pedidos/" + pedido + "/items"),
                Map.of("productoId", producto, "cantidad", 1, "opciones", opciones), estado);
    }

    private long producto(String token, long categoria, String nombre, String precio) throws Exception {
        return enviar(token, post("/api/productos"),
                Map.of("categoriaId", categoria, "nombre", nombre, "precio", precio, "activo", true), 201)
                .get("id").asLong();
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
