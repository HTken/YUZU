package com.yuzu.backend.multiempresa;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yuzu.backend.plataforma.AdministradorPlataforma;
import com.yuzu.backend.plataforma.AdministradorPlataformaRepository;
import com.yuzu.backend.auth.CodigosRespaldoService;
import com.yuzu.backend.auth.Totp;
import com.yuzu.backend.catalogo.Categoria;
import com.yuzu.backend.catalogo.CategoriaRepository;
import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.inventario.Insumo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.mesa.CodigosQr;
import com.yuzu.backend.mesa.Mesa;
import com.yuzu.backend.mesa.MesaRepository;
import com.yuzu.backend.mesa.Salon;
import com.yuzu.backend.mesa.SalonRepository;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * Prueba "de verdad" (contra un MySQL 8 real, levantado con Testcontainers) de la regla central del backend:
 * el restaurante siempre sale del token, nunca de lo que mande el cliente, y un dato de otro restaurante
 * responde 404. Usa la carta (productos) como caso representativo: si dos restaurantes con los mismos
 * datos (misma categoría, mismo producto) no se mezclan ni se pueden tocar entre sí, la regla funciona.
 *
 * Requiere Docker. Si no hay Docker disponible (por ejemplo, en una máquina sin él), esta prueba falla
 * al no poder levantar el contenedor; no es un fallo del código, sino del entorno donde se ejecuta.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class AislamientoEntreRestaurantesTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestauranteRepository restaurantes;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private PlanRepository planes;

    @Autowired
    private CategoriaRepository categorias;

    @Autowired
    private ProductoRepository productos;

    @Autowired
    private SalonRepository salones;

    @Autowired
    private InsumoRepository insumos;

    @Autowired
    private MesaRepository mesas;

    @Autowired
    private CodigosRespaldoService codigosRespaldo;

    private Long restauranteA;
    private Long restauranteB;
    private Long usuarioAdminA;
    private Long usuarioAdminB;
    private Long categoriaDeA;
    private Long productoDeA;

    /** Cada prueba usa el mismo contenedor de MySQL: un sufijo único evita chocar con datos de otra prueba. */
    private String sufijo;

    @BeforeEach
    void preparaDosRestaurantesConDatosDelMismoNombre() {
        sufijo = java.util.UUID.randomUUID().toString().substring(0, 8);
        Plan plan = planes.findByCodigo("ESTANDAR").orElseThrow();

        restauranteA = crearRestaurante(plan, "cocina-criolla-a-" + sufijo);
        restauranteB = crearRestaurante(plan, "cocina-criolla-b-" + sufijo);
        usuarioAdminA = crearUsuarioAdmin(restauranteA, "admin.a");
        usuarioAdminB = crearUsuarioAdmin(restauranteB, "admin.b");

        Categoria categoria = new Categoria();
        categoria.setRestauranteId(restauranteA);
        categoria.setNombre("Platos de fondo");
        categoria.setOrden(1);
        categoria.setActivo(true);
        categoriaDeA = categorias.save(categoria).getId();

        Producto producto = new Producto();
        producto.setRestauranteId(restauranteA);
        producto.setCategoriaId(categoriaDeA);
        producto.setNombre("Lomo saltado");
        producto.setPrecio(new BigDecimal("35.00"));
        producto.setActivo(true);
        productoDeA = productos.save(producto).getId();

        // El mismo nombre de producto en el restaurante B: si el filtro por restaurante fallara,
        // una búsqueda "a secas" por nombre podría confundirlos.
        Producto productoDeB = new Producto();
        productoDeB.setRestauranteId(restauranteB);
        productoDeB.setCategoriaId(crearCategoriaDeB());
        productoDeB.setNombre("Lomo saltado");
        productoDeB.setPrecio(new BigDecimal("28.00"));
        productoDeB.setActivo(true);
        productos.save(productoDeB);
    }

    @Test
    void elRestauranteBSoloVeSusPropiosProductosEnLaLista() throws Exception {
        mockMvc.perform(get("/api/productos").header("Authorization", "Bearer " + token(restauranteB, usuarioAdminB, "admin.b", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nombre").value("Lomo saltado"))
                .andExpect(jsonPath("$[0].precio").value(28.00))
                .andExpect(jsonPath("$[?(@.id == " + productoDeA + ")]").doesNotExist());
    }

    @Test
    void elRestauranteBNoPuedeModificarUnProductoDelRestauranteA() throws Exception {
        String cuerpo = objectMapper.writeValueAsString(Map.of(
                "categoriaId", categoriaDeA,
                "nombre", "Nombre cambiado por otro restaurante",
                "descripcion", "",
                "precio", new BigDecimal("1.00"),
                "activo", true));

        mockMvc.perform(put("/api/productos/" + productoDeA)
                        .header("Authorization", "Bearer " + token(restauranteB, usuarioAdminB, "admin.b", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("Producto no encontrado"));

        // El producto del restaurante A sigue intacto.
        Producto producto = productos.findByIdAndRestauranteId(productoDeA, restauranteA).orElseThrow();
        assertThatSigueIntacto(producto);
    }

    /**
     * Pantallas en tiempo real: cuando el restaurante A cambia algo, sus pantallas abiertas reciben el aviso y las del
     * restaurante B no (cada conexión en vivo es del restaurante de su token).
     */
    @Test
    void losAvisosEnVivoDeUnRestauranteNoLleganAOtro() throws Exception {
        String tokenA = token(restauranteA, usuarioAdminA, "admin.a", "ADMIN");
        String tokenB = token(restauranteB, usuarioAdminB, "admin.b", "ADMIN");

        MvcResult pantallaA = mockMvc.perform(get("/api/eventos").header("Authorization", "Bearer " + tokenA))
                .andExpect(request().asyncStarted())
                .andReturn();
        MvcResult pantallaB = mockMvc.perform(get("/api/eventos").header("Authorization", "Bearer " + tokenB))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(post("/api/salones")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nombre", "Terraza", "orden", 1, "activo", true))))
                .andExpect(status().is2xxSuccessful());

        // Los avisos salen desde otro hilo y se escriben por partes: se espera a que llegue completo.
        long limite = System.currentTimeMillis() + 5000;
        while (!pantallaA.getResponse().getContentAsString().contains("{\"temas\":[\"PEDIDOS\"]}")
                && System.currentTimeMillis() < limite) {
            Thread.sleep(50);
        }
        String recibidoA = pantallaA.getResponse().getContentAsString();
        String recibidoB = pantallaB.getResponse().getContentAsString();

        if (!recibidoA.contains("event:hola") || !recibidoA.contains("event:cambio") || !recibidoA.contains("PEDIDOS")) {
            throw new AssertionError("La pantalla del restaurante A no recibió el aviso de su cambio: " + recibidoA);
        }
        if (!recibidoB.contains("event:hola")) {
            throw new AssertionError("La pantalla del restaurante B no quedó conectada: " + recibidoB);
        }
        if (recibidoB.contains("event:cambio")) {
            throw new AssertionError("Un cambio del restaurante A le llegó al restaurante B: " + recibidoB);
        }
    }

    /** Reservas: el restaurante B no ve en su lista, no cambia ni cancela una reserva del restaurante A. */
    @Test
    void elRestauranteBNoVeNiTocaLasReservasDelRestauranteA() throws Exception {
        String tokenA = token(restauranteA, usuarioAdminA, "admin.a", "ADMIN");
        String tokenB = token(restauranteB, usuarioAdminB, "admin.b", "ADMIN");
        String manana = java.time.LocalDate.now(java.time.ZoneId.of("America/Lima")).plusDays(1).toString();
        String cuerpo = objectMapper.writeValueAsString(Map.of(
                "fechaHora", manana + "T20:00:00-05:00", "personas", 4, "nombre", "Juan Pérez"));

        String creada = mockMvc.perform(post("/api/reservas")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Juan Pérez"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andReturn().getResponse().getContentAsString();
        long reservaDeA = objectMapper.readTree(creada).get("id").asLong();

        mockMvc.perform(get("/api/reservas").param("fecha", manana).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(put("/api/reservas/" + reservaDeA)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("Reserva no encontrada"));
        mockMvc.perform(post("/api/reservas/" + reservaDeA + "/estado")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"CANCELADA\"}"))
                .andExpect(status().isNotFound());

        // Para el restaurante A sigue ahí, pendiente.
        mockMvc.perform(get("/api/reservas").param("fecha", manana).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].estado").value("PENDIENTE"));
    }

    /**
     * Carta digital (pública, sin token): con el QR de una mesa del restaurante A se ve solo la carta de A, y su aviso
     * "llama al mozo" le llega solo al personal de A.
     */
    @Test
    void laCartaDeUnaMesaSoloMuestraYAvisaASuRestaurante() throws Exception {
        String codigo = crearMesaConQr(restauranteA);
        mockMvc.perform(get("/api/carta/" + codigo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mesa").value("Mesa 1"))
                .andExpect(jsonPath("$.categorias", hasSize(1)))
                .andExpect(jsonPath("$.categorias[0].productos", hasSize(1)))
                .andExpect(jsonPath("$.categorias[0].productos[0].nombre").value("Lomo saltado"))
                .andExpect(jsonPath("$.categorias[0].productos[0].precio").value(35.00));
        mockMvc.perform(get("/api/carta/abcdefghij0123456789"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("Este código QR ya no es válido. Pide la carta al personal."));

        String cuerpo = "{\"tipo\":\"MOZO\"}";
        mockMvc.perform(post("/api/carta/" + codigo + "/llamar").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value("Listo, ya avisamos al personal. En un momento te atienden."));
        // Un segundo toque enseguida no crea otro aviso.
        mockMvc.perform(post("/api/carta/" + codigo + "/llamar").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value("Ya avisamos hace un momento. En breve te atienden."));

        String tokenA = token(restauranteA, usuarioAdminA, "admin.a", "ADMIN");
        String tokenB = token(restauranteB, usuarioAdminB, "admin.b", "ADMIN");
        String pendientes = mockMvc.perform(get("/api/llamadas").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].texto").value("Mesa 1 llama al mozo"))
                .andReturn().getResponse().getContentAsString();
        long llamada = objectMapper.readTree(pendientes).get(0).get("id").asLong();

        mockMvc.perform(get("/api/llamadas").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(post("/api/llamadas/" + llamada + "/atender").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/llamadas/" + llamada + "/atender").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    /**
     * Compras (Mejora 8): el restaurante A registra una compra a crédito de su proveedor, su stock sube y la paga en
     * parte; el restaurante B no la ve, no la paga y no puede usar al proveedor de A.
     */
    @Test
    void elRestauranteBNoVeNiPagaLasComprasDelRestauranteA() throws Exception {
        String tokenA = token(restauranteA, usuarioAdminA, "admin.a", "ADMIN");
        String tokenB = token(restauranteB, usuarioAdminB, "admin.b", "ADMIN");
        Insumo pollo = new Insumo();
        pollo.setRestauranteId(restauranteA);
        pollo.setNombre("Pollo " + sufijo);
        pollo.setUnidad("KG");
        pollo.setActivo(true);
        insumos.save(pollo);

        String proveedor = mockMvc.perform(post("/api/proveedores").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nombre", "Avícola " + sufijo))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long proveedorDeA = objectMapper.readTree(proveedor).get("id").asLong();
        String hoy = java.time.LocalDate.now(java.time.ZoneId.of("America/Lima")).toString();
        String compraJson = objectMapper.writeValueAsString(Map.of(
                "proveedorId", proveedorDeA, "fecha", hoy, "tipoComprobante", "FACTURA", "numeroComprobante", "F001-77",
                "condicion", "CREDITO", "venceEn", hoy,
                "lineas", java.util.List.of(Map.of("insumoId", pollo.getId(), "cantidad", 10, "costoTotal", 85.50))));

        // B no puede comprarle al proveedor de A.
        mockMvc.perform(post("/api/compras").header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content(compraJson))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("Proveedor no encontrado"));

        String compra = mockMvc.perform(post("/api/compras").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(compraJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compra.total").value(85.50))
                .andExpect(jsonPath("$.compra.estadoPago").value("POR_PAGAR"))
                .andReturn().getResponse().getContentAsString();
        long compraDeA = objectMapper.readTree(compra).get("compra").get("id").asLong();
        if (insumos.findById(pollo.getId()).orElseThrow().getStockActual().compareTo(new BigDecimal("10")) != 0) {
            throw new AssertionError("El stock del pollo no subió a 10 kg con la compra");
        }
        // La misma factura no se registra dos veces.
        mockMvc.perform(post("/api/compras").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content(compraJson))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/compras/" + compraDeA).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/compras/" + compraDeA + "/pagos").header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monto\":10,\"metodo\":\"YAPE\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/compras").param("estado", "POR_PAGAR").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compras", hasSize(0)))
                .andExpect(jsonPath("$.porPagar").value(0));

        // A abona una parte y ya no la puede anular sin anular antes el pago.
        mockMvc.perform(post("/api/compras/" + compraDeA + "/pagos").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monto\":50,\"metodo\":\"TRANSFERENCIA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compra.saldo").value(35.50));
        mockMvc.perform(post("/api/compras/" + compraDeA + "/anular").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Se registró mal\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Esta compra tiene pagos por S/ 50.00. Anula primero sus pagos."));

        // Una compra que se anula devuelve el stock y no cuenta en el informe de insumos (ni en el de B).
        String otraCompra = mockMvc.perform(post("/api/compras").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "proveedorId", proveedorDeA, "fecha", hoy, "tipoComprobante", "BOLETA",
                                "numeroComprobante", "B001-9", "condicion", "CREDITO", "venceEn", hoy,
                                "lineas", java.util.List.of(
                                        Map.of("insumoId", pollo.getId(), "cantidad", 4, "costoTotal", 36))))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long compraAnulada = objectMapper.readTree(otraCompra).get("compra").get("id").asLong();
        mockMvc.perform(post("/api/compras/" + compraAnulada + "/anular").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Se registró dos veces\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compra.estado").value("ANULADA"));
        if (insumos.findById(pollo.getId()).orElseThrow().getStockActual().compareTo(new BigDecimal("10")) != 0) {
            throw new AssertionError("Al anular la compra el stock del pollo no volvió a 10 kg");
        }
        mockMvc.perform(get("/api/informes/insumos").param("desde", hoy).param("hasta", hoy)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compras").value(85.50))
                .andExpect(jsonPath("$.insumos[0].entradas").value(10));
        mockMvc.perform(get("/api/informes/insumos").param("desde", hoy).param("hasta", hoy)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.compras").value(0));
    }

    @Test
    void losCodigosDeRespaldoSoloSirvenParaSuCuentaYLaConsolaPuedeQuitarEl2FA() throws Exception {
        for (Long id : java.util.List.of(usuarioAdminA, usuarioAdminB)) {
            Usuario admin = usuarios.findById(id).orElseThrow();
            admin.setTotpSecret(Totp.generarSecreto());
            usuarios.save(admin);
        }
        java.util.List<String> codigosDeA = codigosRespaldo.nuevosDeUsuario(usuarioAdminA);
        codigosRespaldo.nuevosDeUsuario(usuarioAdminB);
        String subdominioA = restaurantes.findById(restauranteA).orElseThrow().getSubdominio();
        String subdominioB = restaurantes.findById(restauranteB).orElseThrow().getSubdominio();

        // Un código de respaldo de A no le sirve al administrador de B.
        login(subdominioB, "admin.b", codigosDeA.get(0)).andExpect(status().isUnauthorized());
        // A entra con su código (escrito en minúsculas y sin guion) y le avisan cuántos le quedan.
        login(subdominioA, "admin.a", codigosDeA.get(0).replace("-", "").toLowerCase())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiere2fa").value(false))
                .andExpect(jsonPath("$.codigosRespaldoRestantes").value(9));
        // Ya se gastó: la segunda vez no sirve.
        login(subdominioA, "admin.a", codigosDeA.get(0)).andExpect(status().isUnauthorized());
        login(subdominioA, "admin.a", "").andExpect(jsonPath("$.requiere2fa").value(true));

        // La consola de YUZU ve a los administradores del restaurante; un administrador de restaurante, no.
        String soporte = tokenPlataforma("soporte.yuzu");
        mockMvc.perform(get("/api/plataforma/restaurantes/" + restauranteA + "/administradores")
                        .header("Authorization", "Bearer " + soporte))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].usuario").value("admin.a"))
                .andExpect(jsonPath("$[0].dosFactores").value(true))
                .andExpect(jsonPath("$[0].codigosRestantes").value(9));
        mockMvc.perform(get("/api/plataforma/restaurantes/" + restauranteA + "/administradores")
                        .header("Authorization", "Bearer " + token(restauranteA, usuarioAdminA, "admin.a", "ADMIN")))
                .andExpect(status().isForbidden());

        // El administrador de B no es del restaurante A: no se le puede quitar por ahí.
        mockMvc.perform(post("/api/plataforma/restaurantes/" + restauranteA + "/administradores/" + usuarioAdminB
                        + "/quitar-2fa").header("Authorization", "Bearer " + soporte))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/plataforma/restaurantes/" + restauranteA + "/administradores/" + usuarioAdminA
                        + "/quitar-2fa").header("Authorization", "Bearer " + soporte))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dosFactores").value(false))
                .andExpect(jsonPath("$.dosFactoresQuitadoPor").value("soporte.yuzu"));
        mockMvc.perform(post("/api/plataforma/restaurantes/" + restauranteA + "/administradores/" + usuarioAdminA
                        + "/quitar-2fa").header("Authorization", "Bearer " + soporte))
                .andExpect(status().isConflict());

        // A ya entra solo con usuario y clave, y en su pantalla ve que el soporte le quitó el 2FA.
        login(subdominioA, "admin.a", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiere2fa").value(false));
        mockMvc.perform(get("/api/usuarios/2fa")
                        .header("Authorization", "Bearer " + token(restauranteA, usuarioAdminA, "admin.a", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.quitadoPor").value("soporte.yuzu"));
        // A B no le cambió nada.
        if (usuarios.findById(usuarioAdminB).orElseThrow().getTotpSecret() == null
                || codigosRespaldo.restantesDeUsuario(usuarioAdminB) != 10) {
            throw new AssertionError("Quitarle el 2FA al administrador de A tocó el 2FA del administrador de B");
        }
    }

    private org.springframework.test.web.servlet.ResultActions login(String subdominio, String usuario, String codigo)
            throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("subdominio", subdominio, "usuario", usuario,
                        "clave", "clave-de-prueba", "codigoTotp", codigo))));
    }

    @Autowired
    private AdministradorPlataformaRepository administradoresConsola;

    /**
     * El id del administrador de la consola del token, que tiene que existir de verdad: desde V30 cada petición de la
     * consola revisa en la base que su contraseña no haya cambiado (SesionConsolaInterceptor).
     */
    private String idAdministradorConsola(String usuario) {
        return String.valueOf(administradoresConsola.findByUsuario(usuario).orElseGet(() -> {
            AdministradorPlataforma admin = new AdministradorPlataforma();
            admin.setUsuario(usuario);
            admin.setNombre("Soporte de pruebas");
            admin.setClaveHash("sin-clave: solo entra con el token de la prueba");
            return administradoresConsola.save(admin);
        }).getId());
    }

    /** Un token de la consola de YUZU, firmado igual que PlataformaAuthService.login(). */
    private String tokenPlataforma(String usuario) {
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("yuzu")
                .issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES))
                .subject(idAdministradorConsola(usuario))
                .claim("tipo", "PLATAFORMA")
                .claim("rol", "SUPERADMIN")
                .claim("usuario", usuario)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String crearMesaConQr(Long restauranteId) {
        Salon salon = new Salon();
        salon.setRestauranteId(restauranteId);
        salon.setNombre("Salón principal");
        salon.setOrden(1);
        salon.setActivo(true);
        salones.save(salon);
        Mesa mesa = new Mesa();
        mesa.setRestauranteId(restauranteId);
        mesa.setSalonId(salon.getId());
        mesa.setNombre("Mesa 1");
        mesa.setCapacidad(4);
        mesa.setActivo(true);
        mesa.setCodigoQr(CodigosQr.nuevo());
        return mesas.save(mesa).getCodigoQr();
    }

    private static void assertThatSigueIntacto(Producto producto) {
        if (!"Lomo saltado".equals(producto.getNombre()) || producto.getPrecio().compareTo(new BigDecimal("35.00")) != 0) {
            throw new AssertionError("El producto del restaurante A fue modificado por una petición del restaurante B: "
                    + producto.getNombre() + " / " + producto.getPrecio());
        }
    }

    private Long crearCategoriaDeB() {
        Categoria categoria = new Categoria();
        categoria.setRestauranteId(restauranteB);
        categoria.setNombre("Platos de fondo");
        categoria.setOrden(1);
        categoria.setActivo(true);
        return categorias.save(categoria).getId();
    }

    private Long crearRestaurante(Plan plan, String subdominio) {
        Restaurante restaurante = new Restaurante();
        restaurante.setNombre("Restaurante de prueba " + subdominio);
        restaurante.setSubdominio(subdominio);
        restaurante.setEstado("ACTIVO");
        restaurante.setPlanId(plan.getId());
        restaurante.setVenceEn(LocalDate.now().plusDays(30));
        return restaurantes.save(restaurante).getId();
    }

    private Long crearUsuarioAdmin(Long restauranteId, String usuario) {
        Usuario admin = new Usuario();
        admin.setRestauranteId(restauranteId);
        admin.setUsuario(usuario);
        admin.setNombre("Administrador de prueba");
        admin.setRol("ADMIN");
        admin.setActivo(true);
        admin.setClaveHash(new BCryptPasswordEncoder().encode("clave-de-prueba"));
        return usuarios.save(admin).getId();
    }

    /** Un token firmado igual que AuthService.login(), para no depender del endpoint de login en esta prueba. */
    private String token(Long restauranteId, Long usuarioId, String usuario, String rol) {
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("yuzu")
                .issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES))
                .subject(String.valueOf(usuarioId))
                .claim("restauranteId", restauranteId)
                .claim("usuario", usuario)
                .claim("rol", rol)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
