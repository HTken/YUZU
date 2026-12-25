package com.yuzu.backend.sucursal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yuzu.backend.plataforma.AdministradorPlataforma;
import com.yuzu.backend.plataforma.AdministradorPlataformaRepository;
import com.yuzu.backend.catalogo.Categoria;
import com.yuzu.backend.catalogo.CategoriaRepository;
import com.yuzu.backend.catalogo.Producto;
import com.yuzu.backend.catalogo.ProductoRepository;
import com.yuzu.backend.inventario.Insumo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.inventario.RecetaLinea;
import com.yuzu.backend.inventario.RecetaRepository;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Varias sucursales (Mejora 12), contra un MySQL 8 real (Testcontainers), con cookies de verdad: la consola crea una
 * sucursal copiando la carta; el dueño entra con su misma cuenta a todas sus sucursales (y a dos a la vez, cada una
 * con su cookie) pero el personal solo a la suya; los clientes y sus puntos se comparten; los informes se juntan; y
 * quitarle el permiso a alguien corta su sesión en la otra sucursal de inmediato.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class SucursalesTest {

    private static final String CLAVE = "clave-de-prueba-1";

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
    private PlanRepository planes;

    @Autowired
    private RestauranteRepository restaurantes;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private CategoriaRepository categorias;

    @Autowired
    private ProductoRepository productos;

    @Autowired
    private InsumoRepository insumos;

    @Autowired
    private RecetaRepository recetas;

    @Test
    void elDuenoEntraATodasSusSucursalesYElPersonalSoloALaSuya() throws Exception {
        String s = sufijo();
        Long principal = restaurante("Principal " + s, "p-" + s);
        usuario(principal, "dueno", "Dueño " + s, "ADMIN");
        usuario(principal, "mozo", "Mozo " + s, "MOZO");
        cartaDe(principal);
        Long otro = restaurante("Ajeno " + s, "x-" + s);

        // La consola crea la sucursal sin administrador propio y copiando la carta de la principal.
        JsonNode creada = crearSucursal("Sucursal Sur " + s, "s-" + s, principal, true, null);
        Long sur = creada.get("restaurante").get("id").asLong();
        assertThat(creada.get("restaurante").get("sucursalDe").asLong()).isEqualTo(principal);
        assertThat(creada.get("duenos").toString()).contains("Dueño " + s);
        assertThat(creada.get("copia").get("productos").asInt()).isEqualTo(1);
        assertThat(creada.get("copia").get("fotos").asInt()).isZero();
        assertThat(creada.get("copia").get("insumos").asInt()).isEqualTo(1);
        assertThat(creada.get("copia").get("recetas").asInt()).isEqualTo(1);
        assertThat(insumos.findByRestauranteIdOrderByNombreAsc(sur).get(0).getStockActual()).isEqualByComparingTo("0");
        // La sucursal de una sucursal queda colgando de la principal; esta sí lleva su propio administrador.
        JsonNode norte = crearSucursal("Sucursal Norte " + s, "n-" + s, sur, false, "gerente");
        Long idNorte = norte.get("restaurante").get("id").asLong();
        assertThat(norte.get("restaurante").get("sucursalDe").asLong()).isEqualTo(principal);
        assertThat(norte.get("copia").isNull()).isTrue();

        // El dueño entra a la sucursal con su misma cuenta: la cookie es de esa sucursal.
        Cookie cookieSur = login("s-" + s, "dueno", 200);
        assertThat(cookieSur.getName()).isEqualTo("yuzu_token_s-" + s);
        mockMvc.perform(get("/api/auth/sesion").with(en("s-" + s, cookieSur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurante").value("Sucursal Sur " + s))
                .andExpect(jsonPath("$.sucursales").value(3));
        mockMvc.perform(get("/api/productos").with(en("s-" + s, cookieSur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombre", hasItem("Lomo saltado")));
        // Sin decir en qué sucursal está, esa cookie no sirve (es la de esa sucursal).
        mockMvc.perform(get("/api/auth/sesion").cookie(cookieSur)).andExpect(status().isUnauthorized());

        // El mozo de la principal no entra a la sucursal; el gerente de Norte no puede pasar a otra.
        login("s-" + s, "mozo", 401);
        Cookie cookieGerente = login("n-" + s, "gerente", 200);
        mockMvc.perform(post("/api/auth/sucursales/" + principal + "/entrar").with(en("n-" + s, cookieGerente)))
                .andExpect(status().isNotFound());
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();
        mockMvc.perform(get("/api/informes/ventas").param("desde", hoy).param("hasta", hoy).param("sucursales", "todas")
                        .with(en("n-" + s, cookieGerente)))
                .andExpect(status().isForbidden());

        // Desde la principal, el dueño pasa a Norte sin volver a escribir la clave, y tiene las dos abiertas a la vez.
        Cookie cookiePrincipal = login("p-" + s, "dueno", 200);
        mockMvc.perform(get("/api/auth/sucursales").with(en("p-" + s, cookiePrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].principal").value(true))
                .andExpect(jsonPath("$[0].actual").value(true));
        MvcResult entrar = mockMvc.perform(post("/api/auth/sucursales/" + idNorte + "/entrar")
                        .with(en("p-" + s, cookiePrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subdominio").value("n-" + s))
                .andReturn();
        Cookie cookieNorte = entrar.getResponse().getCookie("yuzu_token_n-" + s);
        assertThat(cookieNorte).isNotNull();
        Cookie[] ambas = {cookiePrincipal, cookieNorte};
        mockMvc.perform(get("/api/auth/sesion").cookie(ambas).header("X-Yuzu-Sucursal", "p-" + s))
                .andExpect(jsonPath("$.restaurante").value("Principal " + s));
        mockMvc.perform(get("/api/auth/sesion").cookie(ambas).header("X-Yuzu-Sucursal", "n-" + s))
                .andExpect(jsonPath("$.restaurante").value("Sucursal Norte " + s));
        // Un restaurante que no es del grupo: no existe para él.
        mockMvc.perform(post("/api/auth/sucursales/" + otro + "/entrar").with(en("p-" + s, cookiePrincipal)))
                .andExpect(status().isNotFound());
    }

    @Test
    void losClientesYSusPuntosSeCompartenYLosInformesSeJuntan() throws Exception {
        String s = sufijo();
        Long principal = restaurante("Principal " + s, "p-" + s);
        usuario(principal, "dueno", "Dueño " + s, "ADMIN");
        cartaDe(principal);
        crearSucursal("Sucursal Sur " + s, "s-" + s, principal, true, null);
        Long ajeno = restaurante("Ajeno " + s, "x-" + s);
        usuario(ajeno, "admin", "Admin ajeno", "ADMIN");

        // El cliente se registra en la principal...
        Cookie cookiePrincipal = login("p-" + s, "dueno", 200);
        String dni = String.valueOf(40000000 + (int) (Math.random() * 9999999));
        String creado = mockMvc.perform(post("/api/clientes").with(en("p-" + s, cookiePrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("dni", dni, "nombre", "Juana Ruiz"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long clienteId = objectMapper.readTree(creado).get("id").asLong();

        // ...y en la sucursal se lo encuentra por su DNI y se le cobra una cuenta (gana puntos ahí).
        Cookie cookieSur = login("s-" + s, "dueno", 200);
        mockMvc.perform(get("/api/clientes").param("buscar", dni).with(en("s-" + s, cookieSur)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(clienteId));
        long lomo = objectMapper.readTree(mockMvc.perform(get("/api/productos").with(en("s-" + s, cookieSur)))
                .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
        mockMvc.perform(post("/api/caja/abrir").with(en("s-" + s, cookieSur)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("montoInicial", 0)))).andExpect(status().is2xxSuccessful());
        Map<String, Object> entrega = new LinkedHashMap<>();
        entrega.put("tipo", "PARA_LLEVAR");
        entrega.put("contactoNombre", "Juana");
        entrega.put("clienteId", clienteId);
        long pedido = objectMapper.readTree(mockMvc.perform(post("/api/pedidos/llevar").with(en("s-" + s, cookieSur))
                        .contentType(MediaType.APPLICATION_JSON).content(json(entrega)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mockMvc.perform(post("/api/pedidos/" + pedido + "/items").with(en("s-" + s, cookieSur))
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("productoId", lomo, "cantidad", 1))))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/pedidos/" + pedido + "/enviar").with(en("s-" + s, cookieSur)))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/caja/pedidos/" + pedido + "/cobrar").with(en("s-" + s, cookieSur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("pagos", List.of(Map.of("metodo", "EFECTIVO", "monto", 30))))))
                .andExpect(status().isOk());

        // En la principal se ve que ganó sus puntos en la sucursal.
        mockMvc.perform(get("/api/clientes/" + clienteId).with(en("p-" + s, cookiePrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cliente.puntos").value(3))
                .andExpect(jsonPath("$.visitas[0].sucursal").value("Sucursal Sur " + s))
                .andExpect(jsonPath("$.movimientos[0].sucursal").value("Sucursal Sur " + s));
        // Otro restaurante no lo ve.
        mockMvc.perform(get("/api/clientes/" + clienteId).header("Authorization", "Bearer " + token(ajeno)))
                .andExpect(status().isNotFound());

        // El informe de todas las sucursales suma lo de las dos; el de la principal sola, solo lo suyo.
        String hoy = LocalDate.now(ZoneId.of("America/Lima")).toString();
        mockMvc.perform(get("/api/informes/ventas").param("desde", hoy).param("hasta", hoy).param("sucursales", "todas")
                        .with(en("p-" + s, cookiePrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ventas").value(1))
                .andExpect(jsonPath("$.total").value(30.0))
                .andExpect(jsonPath("$.porSucursal.length()").value(2))
                .andExpect(jsonPath("$.porSucursal[1].nombre").value("Sucursal Sur " + s))
                .andExpect(jsonPath("$.porSucursal[1].parte").value(100.0))
                .andExpect(jsonPath("$.productos[0].nombre").value("Lomo saltado"));
        mockMvc.perform(get("/api/informes/ventas").param("desde", hoy).param("hasta", hoy)
                        .with(en("p-" + s, cookiePrincipal)))
                .andExpect(jsonPath("$.ventas").value(0))
                .andExpect(jsonPath("$.porSucursal.length()").value(0));
        mockMvc.perform(get("/api/informes/insumos").param("desde", hoy).param("hasta", hoy).param("sucursales", "todas")
                        .with(en("p-" + s, cookiePrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sucursales.length()").value(2));

        // Los informes de detalle también se juntan, con el nombre de la sucursal en cada fila.
        for (String informe : List.of("cuentas", "descuentos", "anuladas", "margen", "kardex", "cierres")) {
            mockMvc.perform(get("/api/informes/" + informe).param("desde", hoy).param("hasta", hoy)
                            .param("sucursales", "todas").with(en("p-" + s, cookiePrincipal)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/informes/cuentas").param("desde", hoy).param("hasta", hoy).param("sucursales", "todas")
                        .with(en("p-" + s, cookiePrincipal)))
                .andExpect(jsonPath("$.canales[1].total").value(30.0))
                .andExpect(jsonPath("$.mozos[0].sucursal").value("Sucursal Sur " + s));
    }

    @Test
    void quitarElPermisoCortaLaSesionEnLaOtraSucursalYLaCartaNoSeCopiaDosVeces() throws Exception {
        String s = sufijo();
        Long principal = restaurante("Principal " + s, "p-" + s);
        Long dueno = usuario(principal, "dueno", "Dueño " + s, "ADMIN");
        Long gerente = usuario(principal, "gerente", "Gerente " + s, "ADMIN");
        cartaDe(principal);
        crearSucursal("Sucursal Sur " + s, "s-" + s, principal, true, null);
        // Al crear la primera sucursal, los administradores de la principal pasan a entrar a todas.
        assertThat(usuarios.findById(gerente).orElseThrow().isTodasLasSucursales()).isTrue();

        Cookie gerenteEnSur = login("s-" + s, "gerente", 200);
        mockMvc.perform(get("/api/auth/sesion").with(en("s-" + s, gerenteEnSur))).andExpect(status().isOk());

        // El dueño le quita el permiso: su sesión en la sucursal deja de servir en ese momento.
        Cookie cookiePrincipal = login("p-" + s, "dueno", 200);
        mockMvc.perform(put("/api/usuarios/" + gerente).with(en("p-" + s, cookiePrincipal))
                        .contentType(MediaType.APPLICATION_JSON).content(json(cambioUsuario("Gerente " + s, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todasLasSucursales").value(false));
        mockMvc.perform(get("/api/auth/sesion").with(en("s-" + s, gerenteEnSur)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value(containsString("Ya no tienes acceso a esta sucursal")));
        // Nadie se cambia su propio permiso; y quien ya no lo tiene no se lo da a otro.
        mockMvc.perform(put("/api/usuarios/" + dueno).with(en("p-" + s, cookiePrincipal))
                        .contentType(MediaType.APPLICATION_JSON).content(json(cambioUsuario("Dueño " + s, false))))
                .andExpect(status().isBadRequest());
        Cookie gerenteEnPrincipal = login("p-" + s, "gerente", 200);
        mockMvc.perform(put("/api/usuarios/" + dueno).with(en("p-" + s, gerenteEnPrincipal))
                        .contentType(MediaType.APPLICATION_JSON).content(json(cambioUsuario("Dueño " + s, false))))
                .andExpect(status().isForbidden());

        // Copiar otra vez la carta de la principal: ya está todo, no se duplica nada.
        Cookie duenoEnSur = login("s-" + s, "dueno", 200);
        mockMvc.perform(post("/api/productos/copiar-carta").with(en("s-" + s, duenoEnSur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("desdeRestauranteId", principal, "insumosYRecetas", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productos").value(0))
                .andExpect(jsonPath("$.aviso").value("1 producto ya existía y no se cambió."));
    }

    // ------------------------------------------------------------------ ayudas

    private static String sufijo() {
        return UUID.randomUUID().toString().substring(0, 6);
    }

    /** La petición como la manda el navegador desde esa sucursal: su cookie y en qué sucursal está. */
    private static RequestPostProcessor en(String subdominio, Cookie cookie) {
        return pedido -> {
            pedido.setCookies(cookie);
            pedido.addHeader("X-Yuzu-Sucursal", subdominio);
            return pedido;
        };
    }

    private Cookie login(String subdominio, String usuario, int estado) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", subdominio, "usuario", usuario, "clave", CLAVE))))
                .andExpect(status().is(estado))
                .andReturn();
        return r.getResponse().getCookie("yuzu_token_" + subdominio);
    }

    private JsonNode crearSucursal(String nombre, String subdominio, Long de, boolean copiar, String admin)
            throws Exception {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("nombre", nombre);
        cuerpo.put("subdominio", subdominio);
        cuerpo.put("planId", planes.findByCodigo("ESTANDAR").orElseThrow().getId());
        cuerpo.put("diasDePrueba", 15);
        cuerpo.put("sucursalDe", de);
        cuerpo.put("copiarCarta", copiar);
        if (admin != null) {
            cuerpo.put("adminUsuario", admin);
            cuerpo.put("adminNombre", "Gerente de " + nombre);
            cuerpo.put("adminClave", CLAVE);
        }
        String respuesta = mockMvc.perform(post("/api/plataforma/restaurantes")
                        .header("Authorization", "Bearer " + tokenPlataforma())
                        .contentType(MediaType.APPLICATION_JSON).content(json(cuerpo)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(respuesta);
    }

    private static Map<String, Object> cambioUsuario(String nombre, boolean todas) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("nombre", nombre);
        cuerpo.put("rol", "ADMIN");
        cuerpo.put("activo", true);
        cuerpo.put("todasLasSucursales", todas);
        return cuerpo;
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

    private Long usuario(Long restauranteId, String usuario, String nombre, String rol) {
        Usuario u = new Usuario();
        u.setRestauranteId(restauranteId);
        u.setUsuario(usuario);
        u.setNombre(nombre);
        u.setRol(rol);
        u.setActivo(true);
        u.setClaveHash(new BCryptPasswordEncoder().encode(CLAVE));
        return usuarios.save(u).getId();
    }

    /** Una carta mínima: una categoría, el lomo saltado (S/ 30) y su receta con carne. */
    private void cartaDe(Long restauranteId) {
        Categoria c = new Categoria();
        c.setRestauranteId(restauranteId);
        c.setNombre("Platos");
        c.setOrden(1);
        Long categoria = categorias.save(c).getId();
        Producto p = new Producto();
        p.setRestauranteId(restauranteId);
        p.setCategoriaId(categoria);
        p.setNombre("Lomo saltado");
        p.setPrecio(new BigDecimal("30.00"));
        Long producto = productos.save(p).getId();
        Insumo i = new Insumo();
        i.setRestauranteId(restauranteId);
        i.setNombre("Carne de res");
        i.setUnidad(Insumo.KG);
        i.setStockActual(new BigDecimal("8"));
        Long insumo = insumos.save(i).getId();
        RecetaLinea l = new RecetaLinea();
        l.setRestauranteId(restauranteId);
        l.setProductoId(producto);
        l.setInsumoId(insumo);
        l.setCantidad(new BigDecimal("0.200"));
        recetas.save(l);
    }

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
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

    private String tokenPlataforma() {
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(idAdministradorConsola("soporte.yuzu"))
                .claim("tipo", "PLATAFORMA").claim("rol", "SUPERADMIN").claim("usuario", "soporte.yuzu").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private String token(Long restauranteId) {
        Long usuarioId = usuarios.findByRestauranteIdAndUsuario(restauranteId, "admin").orElseThrow().getId();
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(usuarioId))
                .claim("restauranteId", restauranteId).claim("usuario", "admin").claim("rol", "ADMIN").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
