package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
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

import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import jakarta.servlet.http.Cookie;

/**
 * Cambiar la contraseña del SUPERADMIN desde Mi cuenta, contra un MySQL 8 real (Testcontainers) y con cookies de
 * verdad: pide la actual (equivocarse cuenta como intento fallido), revisa la nueva, cierra las otras sesiones abiertas
 * de esa cuenta y deja seguir a la que la cambió. Las sesiones de otro administrador no se tocan.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class CambioClaveConsolaTest {

    private static final String CLAVE_INICIAL = "Clave-Inicial-2026";
    private static final String CLAVE_NUEVA = "Ceviche con ají y limón 2027";

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AdministradorPlataformaRepository administradores;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private PlanRepository planes;

    @Autowired
    private RestauranteRepository restaurantes;

    @Autowired
    private UsuarioRepository usuarios;

    @Test
    void cambiaLaClaveCierraLasOtrasSesionesYDejaSeguirAEsta() throws Exception {
        String usuario = crearAdministrador();
        String otro = crearAdministrador();
        Cookie pcOficina = login(usuario, CLAVE_INICIAL, 200);
        Cookie celular = login(usuario, CLAVE_INICIAL, 200);
        Cookie delOtro = login(otro, CLAVE_INICIAL, 200);
        // Un token de antes de V30 (sin la versión de la contraseña): sirve mientras no se cambie.
        String tokenAntiguo = tokenSinVersion(usuario);
        mockMvc.perform(get("/api/plataforma/planes").cookie(celular)).andExpect(status().isOk());
        mockMvc.perform(get("/api/plataforma/planes").header("Authorization", "Bearer " + tokenAntiguo))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/plataforma/cuenta").cookie(pcOficina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario").value(usuario))
                .andExpect(jsonPath("$.claveCambiadaEn").doesNotExist());

        // Lo cambia desde la PC de la oficina: recibe una cookie nueva y sigue dentro.
        MvcResult cambio = mockMvc.perform(post("/api/plataforma/cuenta/clave").cookie(pcOficina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(CLAVE_INICIAL, CLAVE_NUEVA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claveCambiadaEn").isNotEmpty())
                .andReturn();
        Cookie pcOficinaNueva = cambio.getResponse().getCookie("yuzu_plataforma_token");
        assertThat(pcOficinaNueva).isNotNull();
        assertThat(pcOficinaNueva.getValue()).isNotEqualTo(pcOficina.getValue());
        assertThat(pcOficinaNueva.isHttpOnly()).isTrue();
        mockMvc.perform(get("/api/plataforma/planes").cookie(pcOficinaNueva)).andExpect(status().isOk());

        // Las otras sesiones de esa cuenta dejan de servir en ese momento, con un aviso que dice por qué.
        mockMvc.perform(get("/api/plataforma/planes").cookie(celular))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value(SesionConsolaInterceptor.MENSAJE));
        mockMvc.perform(get("/api/plataforma/planes").cookie(pcOficina)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/plataforma/planes").header("Authorization", "Bearer " + tokenAntiguo))
                .andExpect(status().isUnauthorized());
        // La sesión de otro administrador sigue igual.
        mockMvc.perform(get("/api/plataforma/planes").cookie(delOtro)).andExpect(status().isOk());

        // La clave anterior ya no entra; la nueva sí (y queda guardada cifrada).
        login(usuario, CLAVE_INICIAL, 401);
        login(usuario, CLAVE_NUEVA, 200);
        AdministradorPlataforma admin = administradores.findByUsuario(usuario).orElseThrow();
        assertThat(admin.getClaveHash()).doesNotContain(CLAVE_NUEVA);
        assertThat(passwordEncoder.matches(CLAVE_NUEVA, admin.getClaveHash())).isTrue();
        assertThat(admin.getClaveVersion()).isEqualTo(1);
        assertThat(admin.getClaveCambiadaEn()).isNotNull();
    }

    @Test
    void revisaLaNuevaAntesDeCambiarNada() throws Exception {
        String usuario = crearAdministrador();
        Cookie sesion = login(usuario, CLAVE_INICIAL, 200);

        cambiar(sesion, CLAVE_INICIAL, "corta-11ch!", 400, "La contraseña nueva debe tener entre 12 y 64 caracteres.");
        cambiar(sesion, CLAVE_INICIAL, CLAVE_INICIAL, 400, "La contraseña nueva es igual a la actual. Elige una distinta.");
        cambiar(sesion, CLAVE_INICIAL, "mi-clave-" + usuario, 400, "La contraseña nueva no puede contener tu usuario.");
        cambiar(sesion, CLAVE_INICIAL, "", 400, "Escribe la contraseña nueva");

        // Nada cambió: la sesión sigue y la clave de siempre entra.
        mockMvc.perform(get("/api/plataforma/planes").cookie(sesion)).andExpect(status().isOk());
        login(usuario, CLAVE_INICIAL, 200);
        assertThat(administradores.findByUsuario(usuario).orElseThrow().getClaveVersion()).isZero();
    }

    @Test
    void laClaveActualEquivocadaCuentaComoIntentoYBloquea() throws Exception {
        String usuario = crearAdministrador();
        Cookie sesion = login(usuario, CLAVE_INICIAL, 200);

        cambiar(sesion, "No-Es-La-Clave-1", CLAVE_NUEVA, 400,
                "La contraseña actual no es correcta. Te quedan 4 intentos antes de que tu cuenta se bloquee 15 minutos.");
        for (int i = 2; i <= 4; i++) {
            cambiar(sesion, "No-Es-La-Clave-" + i, CLAVE_NUEVA, 400, null);
        }
        cambiar(sesion, "No-Es-La-Clave-5", CLAVE_NUEVA, 403,
                "Demasiados intentos fallidos. Intenta de nuevo en 15 minutos.");
        // Bloqueada: ni con la actual correcta cambia, ni se puede entrar por el login; esta sesión no se cierra.
        cambiar(sesion, CLAVE_INICIAL, CLAVE_NUEVA, 403, null);
        login(usuario, CLAVE_INICIAL, 403);
        mockMvc.perform(get("/api/plataforma/planes").cookie(sesion)).andExpect(status().isOk());
        assertThat(administradores.findByUsuario(usuario).orElseThrow().getClaveVersion()).isZero();
    }

    @Test
    void unAdministradorDeRestauranteNoLlega() throws Exception {
        Restaurante r = new Restaurante();
        r.setNombre("Restaurante " + UUID.randomUUID().toString().substring(0, 6));
        r.setSubdominio("r" + UUID.randomUUID().toString().substring(0, 8));
        r.setPlanId(planes.findByCodigo("ESTANDAR").orElseThrow().getId());
        r.setVenceEn(LocalDate.now().plusDays(30));
        r = restaurantes.save(r);
        Usuario u = new Usuario();
        u.setRestauranteId(r.getId());
        u.setUsuario("admin");
        u.setNombre("Admin");
        u.setRol("ADMIN");
        u.setClaveHash(passwordEncoder.encode(CLAVE_INICIAL));
        u = usuarios.save(u);

        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(u.getId()))
                .claim("restauranteId", r.getId()).claim("usuario", "admin").claim("rol", "ADMIN").build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        mockMvc.perform(post("/api/plataforma/cuenta/clave").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(CLAVE_INICIAL, CLAVE_NUEVA)))
                .andExpect(status().isForbidden());
    }

    private String crearAdministrador() {
        AdministradorPlataforma admin = new AdministradorPlataforma();
        admin.setUsuario("sa" + UUID.randomUUID().toString().substring(0, 8));
        admin.setNombre("Soporte");
        admin.setClaveHash(passwordEncoder.encode(CLAVE_INICIAL));
        return administradores.save(admin).getUsuario();
    }

    private Cookie login(String usuario, String clave, int estado) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/plataforma/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"" + usuario + "\",\"clave\":\"" + clave + "\"}"))
                .andExpect(status().is(estado))
                .andReturn();
        return r.getResponse().getCookie("yuzu_plataforma_token");
    }

    private void cambiar(Cookie sesion, String actual, String nueva, int estado, String mensaje) throws Exception {
        var resultado = mockMvc.perform(post("/api/plataforma/cuenta/clave").cookie(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(actual, nueva)))
                .andExpect(status().is(estado));
        if (mensaje != null) {
            resultado.andExpect(jsonPath("$.mensaje").value(mensaje));
        }
    }

    private static String cuerpo(String actual, String nueva) {
        return "{\"claveActual\":\"" + actual + "\",\"claveNueva\":\"" + nueva + "\"}";
    }

    /** Como los tokens de antes de V30: sin "cv". */
    private String tokenSinVersion(String usuario) {
        Long id = administradores.findByUsuario(usuario).orElseThrow().getId();
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(id))
                .claim("tipo", "PLATAFORMA").claim("rol", "SUPERADMIN").claim("usuario", usuario).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
