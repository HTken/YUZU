package com.yuzu.backend.impresion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
 * Comandas por área, precuenta y formatos, contra un MySQL 8 real (Testcontainers): cada área recibe su comanda, la
 * precuenta solo sale después de enviar y deja la mesa "Por cobrar" hasta que la cuenta cambie, nada sale dos veces
 * y otro restaurante no ve nada de esto.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class PrecuentaComandaTest {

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
    @Autowired
    private ImpresionRepository impresiones;

    @Test
    void comandasPorAreaPrecuentaYReimpresion() throws Exception {
        String s = sufijo();
        Long r = restaurante("Local " + s, "l-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");
        String cocina = token(r, "cocina", "COCINA");
        String otro = token(restaurante("Ajeno " + s, "a-" + s), "admin", "ADMIN");

        // Áreas: la Cocina está siempre; se crea "Bar".
        JsonNode areas = enviar(admin, post("/api/areas"), Map.of("nombre", "Bar"), 201);
        assertThat(areas.get(0).get("nombre").asString()).isEqualTo("Cocina");
        long bar = areas.get(1).get("id").asLong();
        enviar(admin, post("/api/areas"), Map.of("nombre", "bar"), 409);
        enviar(mozo, post("/api/areas"), Map.of("nombre", "Parrilla"), 403);

        long platos = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Platos", "orden", 1, "activo", true, "pasaPorCocina", true), 201).get("id").asLong();
        long tragos = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Tragos", "orden", 2, "activo", true, "pasaPorCocina", true, "areaId", bar), 201)
                .get("id").asLong();
        long gaseosas = enviar(admin, post("/api/categorias"),
                Map.of("nombre", "Gaseosas", "orden", 3, "activo", true, "pasaPorCocina", false), 201)
                .get("id").asLong();
        // La categoría de otro local no puede ir a un área ajena.
        enviar(otro, post("/api/categorias"),
                Map.of("nombre", "Intrusa", "orden", 1, "activo", true, "pasaPorCocina", true, "areaId", bar), 404);
        // No se puede apagar un área que tiene categorías.
        enviar(admin, put("/api/areas/" + bar), Map.of("nombre", "Bar", "activo", false), 409);

        long ceviche = producto(admin, platos, "Ceviche", "20.00");
        long pisco = producto(admin, tragos, "Pisco sour", "18.00");
        long kola = producto(admin, gaseosas, "Inca Kola", "4.00");

        long salon = enviar(admin, post("/api/salones"), Map.of("nombre", "Salón", "orden", 1, "activo", true), 201)
                .get("id").asLong();
        long mesa = enviar(admin, post("/api/mesas"),
                Map.of("salonId", salon, "nombre", "Mesa 1", "capacidad", 4, "activo", true), 201).get("id").asLong();

        long pedido = enviar(mozo, post("/api/pedidos"), Map.of("mesaId", mesa), 201).get("id").asLong();
        item(mozo, pedido, ceviche, 2);
        item(mozo, pedido, pisco, 1);
        item(mozo, pedido, kola, 1);
        assertThat(leer(mozo, "/api/pedidos/abiertos").get(0).get("conComanda").asBoolean()).isFalse();

        // Sin comanda enviada no hay precuenta.
        JsonNode sinComanda = enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 409);
        assertThat(sinComanda.get("mensaje").asString()).contains("Primero envía la comanda");

        String desde = Instant.now().minus(1, ChronoUnit.MINUTES).toString();
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), null, 200);

        assertThat(leer(mozo, "/api/pedidos/abiertos").get(0).get("conComanda").asBoolean()).isTrue();

        // Dos comandas (Cocina y Bar); la gaseosa se sirve directo y no sale.
        JsonNode comandas = leer(mozo, "/api/impresiones?pedidoId=" + pedido);
        assertThat(comandas.size()).isEqualTo(2);
        assertThat(nombres(comandas)).containsExactlyInAnyOrder("Cocina", "Bar");
        assertThat(comandas.toString()).doesNotContain("Inca Kola");

        JsonNode deCocina = pendientes(cocina, "0", false, desde);
        assertThat(deCocina.size()).isEqualTo(1);
        assertThat(deCocina.get(0).get("comanda").get("etiqueta").asString()).isEqualTo("Mesa 1");
        assertThat(deCocina.get(0).get("comanda").get("items").get(0).get("nombre").asString()).isEqualTo("Ceviche");
        // Cada plato lleva su categoría (para agruparlos) y su precio (por si la comanda lo muestra).
        assertThat(deCocina.get(0).get("comanda").get("items").get(0).get("categoria").asString()).isEqualTo("Platos");
        assertThat(deCocina.get(0).get("comanda").get("items").get(0).get("categoriaOrden").asInt()).isEqualTo(1);
        assertThat(deCocina.get(0).get("comanda").get("items").get(0).get("precio").asDouble()).isEqualTo(20.0);
        assertThat(deCocina.get(0).get("comanda").get("tipo").asString()).isEqualTo("MESA");
        assertThat(deCocina.get(0).get("formato").get("letra").asString()).isEqualTo("GRANDE");
        assertThat(pendientes(cocina, String.valueOf(bar), false, desde).size()).isEqualTo(1);
        assertThat(pendientes(cocina, "0," + bar, false, desde).size()).isEqualTo(2);
        assertThat(pendientes(cocina, "0", false, Instant.now().plus(1, ChronoUnit.MINUTES).toString()).size()).isZero();

        // Se toma una sola vez, y otro restaurante ni la ve.
        long comandaCocina = deCocina.get(0).get("id").asLong();
        enviar(otro, post("/api/impresiones/" + comandaCocina + "/tomar"), null, 404);
        mockMvc.perform(get("/api/impresiones/" + comandaCocina).header(HttpHeaders.AUTHORIZATION, "Bearer " + otro))
                .andExpect(status().isNotFound());
        assertThat(pendientes(otro, "0," + bar, true, desde).size()).isZero();
        assertThat(leer(otro, "/api/impresiones?pedidoId=" + pedido).size()).isZero();
        enviar(cocina, post("/api/impresiones/" + comandaCocina + "/tomar"), null, 204);
        enviar(cocina, post("/api/impresiones/" + comandaCocina + "/tomar"), null, 409);
        assertThat(pendientes(cocina, "0", false, desde).size()).isZero();

        // Una comanda guardada antes de V37 (sin categoría, precio ni datos de entrega) se sigue abriendo.
        Impresion guardada = impresiones.findById(comandaCocina).orElseThrow();
        String contenido = guardada.getContenido();
        guardada.setContenido("{\"numero\":1,\"area\":\"Cocina\",\"etiqueta\":\"Mesa 1\",\"salon\":\"Salón\",\"mozo\":\"Mozo\","
                + "\"contacto\":null,\"hora\":\"2026-12-01T12:00:00Z\",\"items\":[{\"cantidad\":2,\"nombre\":\"Ceviche\",\"nota\":null}]}");
        impresiones.save(guardada);
        JsonNode antigua = leer(admin, "/api/impresiones/" + comandaCocina).get("comanda");
        assertThat(antigua.get("items").get(0).get("nombre").asString()).isEqualTo("Ceviche");
        assertThat(antigua.get("items").get(0).get("categoria").isNull()).isTrue();
        assertThat(antigua.get("tipo").isNull()).isTrue();
        assertThat(leer(mozo, "/api/impresiones?pedidoId=" + pedido).size()).isEqualTo(2);
        guardada.setContenido(contenido);
        impresiones.save(guardada);

        // Cocina ve un ticket por área, con su comanda para reimprimir.
        JsonNode pantalla = leer(admin, "/api/cocina");
        assertThat(pantalla.get("pendientes").size()).isEqualTo(2);
        assertThat(pantalla.get("areas").size()).isEqualTo(2);
        for (JsonNode ticket : pantalla.get("pendientes")) {
            assertThat(ticket.get("impresionId").isNull()).isFalse();
        }

        // Precuenta: la mesa queda "por cobrar".
        enviar(cocina, post("/api/pedidos/" + pedido + "/precuenta"), null, 403);
        JsonNode pre = enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 200);
        assertThat(pre.get("pedido").get("precuenta").get("por").asString()).isEqualTo("Mozo");
        assertThat(pre.get("documento").get("precuenta").get("total").asDouble()).isEqualTo(62.0);
        assertThat(pre.get("documento").get("copia").asBoolean()).isFalse();
        assertThat(leer(mozo, "/api/pedidos/abiertos").get(0).get("precuentaEn").isNull()).isFalse();
        assertThat(pendientes(admin, "", true, desde).size()).isEqualTo(1);
        JsonNode segunda = enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 200);
        assertThat(segunda.get("documento").get("copia").asBoolean()).isTrue();

        // Si la cuenta cambia, la precuenta deja de valer.
        JsonNode conOtro = item(mozo, pedido, ceviche, 1);
        assertThat(conOtro.get("precuenta").isNull()).isTrue();
        enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 409);
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), null, 200);
        JsonNode nueva = enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 200);
        assertThat(nueva.get("documento").get("copia").asBoolean()).isFalse();

        // Anular un plato ya enviado saca un aviso de anulación en su área.
        long itemPisco = -1;
        for (JsonNode i : nueva.get("pedido").get("items")) {
            if ("Pisco sour".equals(i.get("nombre").asString())) {
                itemPisco = i.get("id").asLong();
            }
        }
        JsonNode anulado = enviar(admin, post("/api/pedidos/" + pedido + "/items/" + itemPisco + "/anular"), null, 200);
        assertThat(anulado.get("precuenta").isNull()).isTrue();
        JsonNode delBar = pendientes(cocina, String.valueOf(bar), false, desde);
        assertThat(delBar.get(delBar.size() - 1).get("tipo").asString()).isEqualTo("ANULACION");

        // Reimprimir pone una copia en la cola, pero no aparece como otra comanda en la cuenta.
        int antes = leer(mozo, "/api/impresiones?pedidoId=" + pedido).size();
        JsonNode copia = enviar(mozo, post("/api/impresiones/" + comandaCocina + "/reimprimir"), null, 201);
        assertThat(copia.get("copia").asBoolean()).isTrue();
        assertThat(pendientes(cocina, "0", false, desde).toString()).contains("\"copia\":true");
        assertThat(leer(mozo, "/api/impresiones?pedidoId=" + pedido).size()).isEqualTo(antes);

        // Juntar otra cuenta: sus comandas pasan a esta y la precuenta deja de valer.
        long mesa2 = enviar(admin, post("/api/mesas"),
                Map.of("salonId", salon, "nombre", "Mesa 2", "capacidad", 4, "activo", true), 201).get("id").asLong();
        long otraCuenta = enviar(mozo, post("/api/pedidos"), Map.of("mesaId", mesa2), 201).get("id").asLong();
        item(mozo, otraCuenta, ceviche, 1);
        enviar(mozo, post("/api/pedidos/" + otraCuenta + "/enviar"), null, 200);
        enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 200);
        JsonNode juntas = enviar(mozo, post("/api/pedidos/" + pedido + "/juntar"), Map.of("mesaId", mesa2), 200);
        assertThat(juntas.get("precuenta").isNull()).isTrue();
        assertThat(leer(mozo, "/api/impresiones?pedidoId=" + pedido).size()).isEqualTo(antes + 1);
        assertThat(leer(mozo, "/api/impresiones?pedidoId=" + otraCuenta).size()).isZero();

        // Cobrar una parte cambia lo que queda en la mesa: la precuenta deja de valer.
        enviar(admin, post("/api/caja/abrir"), Map.of("montoInicial", 100), 201);
        JsonNode conPrecuenta = enviar(mozo, post("/api/pedidos/" + pedido + "/precuenta"), null, 200);
        long itemKola = -1;
        for (JsonNode i : conPrecuenta.get("pedido").get("items")) {
            if ("Inca Kola".equals(i.get("nombre").asString())) {
                itemKola = i.get("id").asLong();
            }
        }
        enviar(admin, post("/api/caja/pedidos/" + pedido + "/cobrar-parte"), Map.of(
                "items", List.of(Map.of("itemId", itemKola, "cantidad", 1)),
                "pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", 4))), 200);
        assertThat(leer(mozo, "/api/pedidos/" + pedido).get("precuenta").isNull()).isTrue();

        // Con la impresión automática apagada, la comanda queda guardada pero ningún equipo la saca sola; se puede
        // reimprimir a mano. Volver a encenderla no saca las que se enviaron mientras estaba apagada.
        Map<String, Object> comanda = new LinkedHashMap<>(Map.of("anchoMm", 80, "letra", "GRANDE", "copias", 1,
                "titulo", "COMANDA", "ocultos", List.of()));
        comanda.put("automatica", false);
        JsonNode formatos = enviar(admin, put("/api/formatos/COMANDA"), comanda, 200);
        assertThat(formatos.get("formatos").get(0).get("automatica").asBoolean()).isFalse();
        String marca = Instant.now().toString();
        item(mozo, pedido, ceviche, 1);
        enviar(mozo, post("/api/pedidos/" + pedido + "/enviar"), null, 200);
        assertThat(pendientes(cocina, "0", false, marca).size()).isZero();
        JsonNode lista = leer(mozo, "/api/impresiones?pedidoId=" + pedido);
        comanda.put("automatica", true);
        enviar(admin, put("/api/formatos/COMANDA"), comanda, 200);
        assertThat(pendientes(cocina, "0", false, marca).size()).isZero();
        long sinImprimir = lista.get(lista.size() - 1).get("id").asLong();
        enviar(mozo, post("/api/impresiones/" + sinImprimir + "/reimprimir"), null, 201);
        assertThat(pendientes(cocina, "0", false, marca).size()).isEqualTo(1);

        // Copiar la carta a otra sucursal crea allí las áreas con el mismo nombre.
        Long destino = restaurante("Copia " + s, "c-" + s);
        copiaCarta.copiar(r, destino, false);
        String adminDestino = token(destino, "admin", "ADMIN");
        JsonNode copiadas = leer(adminDestino, "/api/areas");
        assertThat(copiadas.get(1).get("nombre").asString()).isEqualTo("Bar");
        assertThat(copiadas.get(1).get("categorias").asInt()).isEqualTo(1);
    }

    @Test
    void losFormatosYElLogoSeGuardanPorRestaurante() throws Exception {
        String s = sufijo();
        Long r = restaurante("Formatos " + s, "f-" + s);
        String admin = token(r, "admin", "ADMIN");
        String mozo = token(r, "mozo", "MOZO");
        String otro = token(restaurante("Ajeno " + s, "z-" + s), "admin", "ADMIN");

        JsonNode todos = leer(admin, "/api/formatos");
        assertThat(todos.get("formatos").size()).isEqualTo(3);
        assertThat(todos.get("logo").isNull()).isTrue();
        // El mozo los ve (para imprimir), pero no los cambia (se comprueba más abajo).
        assertThat(leer(mozo, "/api/formatos").get("formatos").size()).isEqualTo(3);

        Map<String, Object> ticket = new LinkedHashMap<>();
        ticket.put("anchoMm", 58);
        ticket.put("letra", "GRANDE");
        ticket.put("copias", 2);
        ticket.put("titulo", "Nota de venta");
        ticket.put("mensaje", "Vuelve pronto");
        ticket.put("ocultos", List.of("RUC", "PUNTOS", "OTRA"));
        JsonNode guardado = enviar(admin, put("/api/formatos/TICKET"), ticket, 200).get("formatos").get(2);
        assertThat(guardado.get("anchoMm").asInt()).isEqualTo(58);
        assertThat(guardado.get("ocultos").toString()).isEqualTo("[\"RUC\",\"PUNTOS\"]");

        // El ancho y el mensaje del ticket son los de "Datos del negocio", y guardar esos datos no los borra.
        JsonNode negocio = enviar(admin, put("/api/negocio"), Map.of("direccion", "Av. Siempre Viva 1"), 200);
        assertThat(negocio.get("anchoTicketMm").asInt()).isEqualTo(58);
        assertThat(negocio.get("mensajeTicket").asString()).isEqualTo("Vuelve pronto");

        // Secciones en grande o negrita, IGV y "lo de fábrica".
        assertThat(guardado.get("estilos").toString()).contains("NOMBRE_GRANDE", "TOTAL_NEGRITA");
        assertThat(guardado.get("igv").isNull()).isTrue();
        ticket.put("estilos", List.of("TOTAL_GRANDE", "OTRO_GRANDE"));
        ticket.put("igv", 10.5);
        JsonNode conIgv = enviar(admin, put("/api/formatos/TICKET"), ticket, 200);
        assertThat(conIgv.get("formatos").get(2).get("estilos").toString()).isEqualTo("[\"TOTAL_GRANDE\"]");
        assertThat(conIgv.get("formatos").get(2).get("igv").asDouble()).isEqualTo(10.5);
        assertThat(conIgv.get("fabrica").get(0).get("ocultos").toString()).contains("PRECIO_UNITARIO", "TOTAL");
        // Sin mandar los estilos se conservan; todo apagado se guarda como apagado, no vuelve a lo de fábrica.
        ticket.remove("estilos");
        assertThat(enviar(admin, put("/api/formatos/TICKET"), ticket, 200).get("formatos").get(2).get("estilos")
                .toString()).isEqualTo("[\"TOTAL_GRANDE\"]");
        ticket.put("estilos", List.of());
        assertThat(enviar(admin, put("/api/formatos/TICKET"), ticket, 200).get("formatos").get(2).get("estilos")
                .size()).isZero();
        ticket.put("igv", 40);
        enviar(admin, put("/api/formatos/TICKET"), ticket, 400);
        ticket.put("igv", 0);

        ticket.put("copias", 9);
        enviar(admin, put("/api/formatos/TICKET"), ticket, 400);
        enviar(mozo, put("/api/formatos/TICKET"), ticket, 403);

        // El logo: se achica a 400 px y solo lo ve su restaurante.
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1000, 500, BufferedImage.TYPE_INT_ARGB), "png", png);
        mockMvc.perform(multipart("/api/formatos/logo")
                        .file(new MockMultipartFile("logo", "logo.png", "image/png", png.toByteArray()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logo", containsString("data:image/jpeg;base64,")));
        assertThat(leer(admin, "/api/formatos").get("logo").isNull()).isFalse();
        assertThat(leer(otro, "/api/formatos").get("logo").isNull()).isTrue();
        mockMvc.perform(delete("/api/formatos/logo").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isOk());
        assertThat(leer(admin, "/api/formatos").get("logo").isNull()).isTrue();
    }

    // ------------------------------------------------------------------ ayudas

    private static List<String> nombres(JsonNode comandas) {
        List<String> lista = new ArrayList<>();
        comandas.forEach(c -> lista.add(c.get("area").asString()));
        return lista;
    }

    private JsonNode pendientes(String token, String areas, boolean precuentas, String desde) throws Exception {
        return leer(token, "/api/impresiones/pendientes?areas=" + areas + "&precuentas=" + precuentas
                + "&desde=" + desde);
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
