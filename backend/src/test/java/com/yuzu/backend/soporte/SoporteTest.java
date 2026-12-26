package com.yuzu.backend.soporte;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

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

import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.plataforma.AdministradorPlataforma;
import com.yuzu.backend.plataforma.AdministradorPlataformaRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * El soporte de YUZU contra un MySQL 8 real: la consola crea un código, la página del cliente lo cambia por una sesión
 * (una sola vez), la cuenta de soporte queda escondida y sin contraseña, y la sesión muere si el administrador de la
 * consola cambia la suya.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class SoporteTest {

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
    private AdministradorPlataformaRepository administradores;

    @Autowired
    private AccesoSoporteRepository accesos;

    @Test
    void laConsolaEntraConUnCodigoDeUnSoloUsoYSinVerseEnElRestaurante() throws Exception {
        Long uno = restaurante("Soporte Uno", "sop-uno");
        Long otro = restaurante("Soporte Dos", "sop-dos");
        Long dueno = usuario(uno, "admin", "Rosa", "ADMIN");
        usuario(otro, "admin", "Luis", "ADMIN");
        AdministradorPlataforma admin = administrador("soporte.a");

        String codigo = pedirCodigo(uno, admin).get("codigo").asText();
        // El código no se guarda tal cual.
        assertThat(accesos.findAll()).noneMatch(a -> a.getCodigoHash().equals(codigo));

        Cookie cookie = entrar(codigo, 200);
        assertThat(cookie.getName()).isEqualTo("yuzu_token_sop-uno");
        assertThat(cookie.isHttpOnly()).isTrue();
        // El mismo código ya no sirve.
        entrar(codigo, 400);

        mockMvc.perform(get("/api/auth/sesion").with(en("sop-uno", cookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.soporte").value(true))
                .andExpect(jsonPath("$.nombre").value("Soporte YUZU"))
                .andExpect(jsonPath("$.rol").value("ADMIN"));

        // La cuenta de soporte no aparece entre los usuarios ni cuenta para el plan.
        mockMvc.perform(get("/api/usuarios").with(en("sop-uno", cookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/mi-plan").with(en("sop-uno", cookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuariosActivos").value(1));
        mockMvc.perform(get("/api/plataforma/restaurantes/" + uno + "/administradores")
                        .header("Authorization", "Bearer " + tokenPlataforma(admin)))
                .andExpect(jsonPath("$", hasSize(1)));

        // Nadie puede cambiarla desde el restaurante, ni ponerle correo o verificación en dos pasos.
        Long cuenta = usuarios.findByRestauranteIdAndSoporteTrue(uno).orElseThrow().getId();
        mockMvc.perform(put("/api/usuarios/" + cuenta).with(en("sop-uno", cookie))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("nombre", "X", "rol", "ADMIN", "activo", false))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/usuarios/mi-correo").with(en("sop-uno", cookie)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/usuarios/2fa/iniciar").with(en("sop-uno", cookie)))
                .andExpect(status().isForbidden());

        // La sesión es solo de ese restaurante.
        mockMvc.perform(get("/api/usuarios").with(en("sop-dos", cookie))).andExpect(status().isUnauthorized());

        // Con contraseña no se entra con esa cuenta.
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", "sop-uno", "usuario", ReglasSoporte.USUARIO,
                                "clave", CLAVE))))
                .andExpect(status().isUnauthorized());

        // La sesión normal del dueño sigue siendo suya y no es de soporte.
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", "sop-uno", "usuario", "admin", "clave", CLAVE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sesion.soporte").value(false))
                .andReturn();
        assertThat(r.getResponse().getCookie("yuzu_token_sop-uno")).isNotNull();
        assertThat(usuarios.findById(dueno).orElseThrow().isSoporte()).isFalse();

        // El historial de la consola dice quién entró y adónde.
        mockMvc.perform(get("/api/plataforma/soporte/accesos")
                        .header("Authorization", "Bearer " + tokenPlataforma(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subdominio").value("sop-uno"))
                .andExpect(jsonPath("$[0].administrador").value("Soporte de pruebas soporte.a"));

        // Entrar otra vez reutiliza la misma cuenta.
        entrar(pedirCodigo(uno, admin).get("codigo").asText(), 200);
        assertThat(usuarios.findByRestauranteIdAndSoporteTrue(uno).orElseThrow().getId()).isEqualTo(cuenta);
    }

    @Test
    void laSesionDeSoporteMuereSiElAdministradorCambiaSuClaveYElCodigoVencidoNoSirve() throws Exception {
        Long uno = restaurante("Soporte Tres", "sop-tres");
        AdministradorPlataforma admin = administrador("soporte.b");

        Cookie cookie = entrar(pedirCodigo(uno, admin).get("codigo").asText(), 200);
        mockMvc.perform(get("/api/usuarios").with(en("sop-tres", cookie))).andExpect(status().isOk());

        AdministradorPlataforma cambiado = administradores.findById(admin.getId()).orElseThrow();
        cambiado.setClaveVersion(cambiado.getClaveVersion() + 1);
        administradores.save(cambiado);
        mockMvc.perform(get("/api/usuarios").with(en("sop-tres", cookie)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje", containsString("soporte")));

        String codigo = pedirCodigo(uno, cambiado).get("codigo").asText();
        AccesoSoporte acceso = accesos.findByCodigoHash(ReglasSoporte.huella(codigo)).orElseThrow();
        acceso.setVenceEn(acceso.getVenceEn().minusMinutes(5));
        accesos.save(acceso);
        entrar(codigo, 400);
        entrar("un-codigo-inventado", 400);
    }

    @Test
    void soloLaConsolaPideCodigosYElRucSeValidaAlCrear() throws Exception {
        Long uno = restaurante("Soporte Cuatro", "sop-cuatro");
        usuario(uno, "admin", "Ana", "ADMIN");
        AdministradorPlataforma admin = administrador("soporte.c");

        // Ni sin sesión ni con la de un administrador de restaurante.
        mockMvc.perform(post("/api/plataforma/restaurantes/" + uno + "/soporte")).andExpect(status().isUnauthorized());
        Cookie delRestaurante = entrar(pedirCodigo(uno, admin).get("codigo").asText(), 200);
        mockMvc.perform(post("/api/plataforma/restaurantes/" + uno + "/soporte")
                        .header("Authorization", "Bearer " + delRestaurante.getValue()))
                .andExpect(status().isForbidden());

        Map<String, Object> nuevo = new LinkedHashMap<>();
        nuevo.put("nombre", "Con RUC");
        nuevo.put("subdominio", "sop-ruc");
        nuevo.put("planId", planes.findByCodigo("ESTANDAR").orElseThrow().getId());
        nuevo.put("diasDePrueba", 10);
        nuevo.put("adminUsuario", "jefe");
        nuevo.put("adminNombre", "Jefe");
        nuevo.put("adminClave", CLAVE);
        nuevo.put("ruc", "20123456789");
        mockMvc.perform(post("/api/plataforma/restaurantes").header("Authorization", "Bearer " + tokenPlataforma(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(nuevo)))
                .andExpect(status().isBadRequest());
        assertThat(restaurantes.findBySubdominio("sop-ruc")).isEmpty();

        nuevo.put("ruc", "20100070970");
        mockMvc.perform(post("/api/plataforma/restaurantes").header("Authorization", "Bearer " + tokenPlataforma(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json(nuevo)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.restaurante.ruc").value("20100070970"));
    }

    private JsonNode pedirCodigo(Long restauranteId, AdministradorPlataforma admin) throws Exception {
        return objectMapper.readTree(mockMvc
                .perform(post("/api/plataforma/restaurantes/" + restauranteId + "/soporte")
                        .header("Authorization", "Bearer " + tokenPlataforma(admin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private Cookie entrar(String codigo, int estado) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/soporte").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("codigo", codigo))))
                .andExpect(status().is(estado))
                .andReturn();
        return java.util.Arrays.stream(r.getResponse().getCookies()).findFirst().orElse(null);
    }

    private static RequestPostProcessor en(String subdominio, Cookie cookie) {
        return pedido -> {
            pedido.setCookies(cookie);
            pedido.addHeader("X-Yuzu-Sucursal", subdominio);
            return pedido;
        };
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
        u.setClaveHash(new BCryptPasswordEncoder().encode(CLAVE));
        return usuarios.save(u).getId();
    }

    private AdministradorPlataforma administrador(String usuario) {
        AdministradorPlataforma admin = new AdministradorPlataforma();
        admin.setUsuario(usuario);
        admin.setNombre("Soporte de pruebas " + usuario);
        admin.setClaveHash("sin-clave: solo entra con el token de la prueba");
        return administradores.save(admin);
    }

    private String tokenPlataforma(AdministradorPlataforma admin) {
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(admin.getId()))
                .claim("tipo", "PLATAFORMA").claim("rol", "SUPERADMIN").claim("usuario", admin.getUsuario())
                .claim("cv", admin.getClaveVersion()).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
    }
}
