package com.yuzu.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

/**
 * Recuperar la contraseña por correo y confirmar el correo, contra un MySQL 8 real (Testcontainers), con cookies de
 * verdad y un servidor de correo simulado que guarda lo que se manda (de ahí se leen los códigos, como haría la persona
 * en su bandeja).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789")
class RecuperarClaveTest {

    private static final String CLAVE = "Clave-Inicial-2026";
    private static final Pattern CODIGO = Pattern.compile("Tu código es: (\\d{6})");

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @MockitoBean
    private JavaMailSender correoDePrueba;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private PlanRepository planes;

    @Autowired
    private RestauranteRepository restaurantes;

    @Autowired
    private UsuarioRepository usuarios;

    private String sub;

    @BeforeEach
    void restaurante() {
        sub = "r" + UUID.randomUUID().toString().substring(0, 8);
        Restaurante r = new Restaurante();
        r.setNombre("Cevichería Ñuñoa");
        r.setSubdominio(sub);
        r.setPlanId(planes.findByCodigo("ESTANDAR").orElseThrow().getId());
        r.setVenceEn(LocalDate.now().plusDays(30));
        Long id = restaurantes.save(r).getId();
        usuario(id, "admin", "Kenji", "ADMIN", "viejo@correo.pe");
        usuario(id, "pepe", "Pepe", "MOZO", null);
        clearInvocations(correoDePrueba);
    }

    @Test
    void confirmaElCorreoYRecuperaLaContrasenaCerrandoLasOtrasSesiones() throws Exception {
        Cookie pc = login("admin", CLAVE, 200);
        Cookie celular = login("admin", CLAVE, 200);

        // Sin correo confirmado, "Olvidé mi contraseña" responde lo mismo pero no manda nada.
        String generico = pedir("admin");
        assertThat(generico).contains("Si ese usuario existe y tiene un correo confirmado");
        verify(correoDePrueba, never()).send(any(SimpleMailMessage.class));

        // Configuración > Seguridad: el correo que ya tenía está sin confirmar.
        mockMvc.perform(get("/api/usuarios/mi-correo").with(en(pc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("viejo@correo.pe"))
                .andExpect(jsonPath("$.confirmado").value(false))
                .andExpect(jsonPath("$.correoConfigurado").value(true));

        // Pide el código para un correo nuevo: no se guarda todavía.
        mockMvc.perform(post("/api/usuarios/mi-correo/codigo").with(en(pc))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("correo", "  Kenji@Gmail.com "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("viejo@correo.pe"))
                .andExpect(jsonPath("$.pendiente").value("kenji@gmail.com"));
        SimpleMailMessage confirmacion = ultimoCorreo();
        assertThat(confirmacion.getTo()).containsExactly("kenji@gmail.com");
        assertThat(confirmacion.getText()).contains("Cevichería Ñuñoa", "«admin»");
        String codigoCorreo = codigo(confirmacion);

        // Un código equivocado no confirma; el bueno sí (con espacios también vale).
        mockMvc.perform(post("/api/usuarios/mi-correo/confirmar").with(en(pc))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("codigo", otro(codigoCorreo)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(CodigosCorreoService.MENSAJE_CODIGO_MALO));
        mockMvc.perform(post("/api/usuarios/mi-correo/confirmar").with(en(pc)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("codigo", codigoCorreo.substring(0, 3) + " " + codigoCorreo.substring(3)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("kenji@gmail.com"))
                .andExpect(jsonPath("$.confirmado").value(true))
                .andExpect(jsonPath("$.pendiente").doesNotExist());

        // Olvidé mi contraseña: ahora sí llega el código al correo confirmado.
        clearInvocations(correoDePrueba);
        assertThat(pedir("ADMIN ")).isEqualTo(generico);
        SimpleMailMessage recuperacion = ultimoCorreo();
        assertThat(recuperacion.getTo()).containsExactly("kenji@gmail.com");
        assertThat(recuperacion.getSubject()).contains("recuperar tu contraseña");
        String codigo = codigo(recuperacion);

        // Código equivocado, o bueno con una contraseña que no sirve: no cambia nada.
        cambiar("admin", otro(codigo), "Ceviche con ají 2027", 400, CodigosCorreoService.MENSAJE_CODIGO_MALO);
        cambiar("admin", codigo, "corta", 400, "La contraseña nueva debe tener entre 8 y 64 caracteres.");
        login("admin", CLAVE, 200);

        // Bueno: cambia la contraseña.
        clearInvocations(correoDePrueba);
        cambiar("admin", codigo, "Ceviche con ají 2027", 200, "Listo: ya puedes entrar con tu contraseña nueva.");
        login("admin", CLAVE, 401);
        Cookie nueva = login("admin", "Ceviche con ají 2027", 200);
        assertThat(ultimoCorreo().getSubject()).isEqualTo("Tu contraseña de YUZU cambió");

        // Las sesiones de antes ya no sirven y dicen por qué; la nueva sí.
        mockMvc.perform(get("/api/usuarios").with(en(pc)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value(SesionUsuarioInterceptor.MENSAJE));
        mockMvc.perform(get("/api/productos").with(en(celular))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/usuarios").with(en(nueva))).andExpect(status().isOk());

        // El mismo código no sirve dos veces.
        cambiar("admin", codigo, "Otra clave distinta 2028", 400, CodigosCorreoService.MENSAJE_CODIGO_MALO);
    }

    @Test
    void noDelataUsuariosYLimitaLosCodigosYLosIntentos() throws Exception {
        confirmarCorreo("admin", "kenji@gmail.com");
        clearInvocations(correoDePrueba);

        // Un usuario que no existe, uno de otro restaurante o sin correo: misma respuesta y ningún correo.
        String respuesta = pedir("admin");
        assertThat(pedir("no-existe")).isEqualTo(respuesta);
        assertThat(pedir("pepe")).isEqualTo(respuesta);
        mockMvc.perform(post("/api/auth/recuperar/pedir").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", "otro-restaurante", "usuario", "admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value(respuesta));
        assertThat(correos()).hasSize(1);

        // Como mucho 3 códigos por hora: el 4.º no se manda (la respuesta es la misma).
        pedir("admin");
        pedir("admin");
        pedir("admin");
        assertThat(correos()).hasSize(3);

        // 5 intentos equivocados agotan el código: ni el bueno sirve después.
        String ultimo = codigo(ultimoCorreo());
        for (int i = 0; i < 5; i++) {
            cambiar("admin", otro(ultimo), "Ceviche con ají 2027", 400, null);
        }
        cambiar("admin", ultimo, "Ceviche con ají 2027", 400, CodigosCorreoService.MENSAJE_CODIGO_MALO);
        login("admin", CLAVE, 200);

        // Una cookie vencida o ajena no impide recuperar la contraseña.
        mockMvc.perform(post("/api/auth/recuperar/pedir").cookie(new Cookie("yuzu_token_" + sub, "token-viejo"))
                        .header("X-Yuzu-Sucursal", sub).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", sub, "usuario", "no-existe"))))
                .andExpect(status().isOk());
    }

    @Test
    void recuperarLaContrasenaDesbloqueaAQuienSeEquivocoCincoVeces() throws Exception {
        confirmarCorreo("admin", "kenji@gmail.com");
        for (int i = 0; i < 5; i++) {
            login("admin", "No-Es-La-Clave", i < 4 ? 401 : 403);
        }
        login("admin", CLAVE, 403);
        clearInvocations(correoDePrueba);
        pedir("admin");
        cambiar("admin", codigo(ultimoCorreo()), "Ceviche con ají 2027", 200, null);
        login("admin", "Ceviche con ají 2027", 200);
    }

    @Test
    void cambiarContrasenasYCorreosEnUsuariosCierraSesionesYPideConfirmar() throws Exception {
        Cookie admin = login("admin", CLAVE, 200);
        Cookie otraPestana = login("admin", CLAVE, 200);
        Cookie mozo = login("pepe", CLAVE, 200);
        Long idPepe = usuarios.findByRestauranteIdAndUsuario(restaurantes.findBySubdominio(sub).orElseThrow().getId(),
                "pepe").orElseThrow().getId();
        Long idAdmin = usuarios.findByRestauranteIdAndUsuario(restaurantes.findBySubdominio(sub).orElseThrow().getId(),
                "admin").orElseThrow().getId();

        // Un token de antes de V31 (sin la versión): sirve mientras la contraseña no cambie.
        String tokenAntiguo = tokenSinVersion(idPepe, "pepe", "MOZO");
        mockMvc.perform(get("/api/productos").header("Authorization", "Bearer " + tokenAntiguo))
                .andExpect(status().isOk());

        // El administrador le cambia la contraseña al mozo: las sesiones del mozo se cierran; la del admin no.
        actualizar(admin, idPepe, "Pepe", null, "MOZO", "Nueva-Clave-Pepe-1")
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/productos").with(en(mozo)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").value(SesionUsuarioInterceptor.MENSAJE));
        mockMvc.perform(get("/api/productos").header("Authorization", "Bearer " + tokenAntiguo))
                .andExpect(status().isUnauthorized());
        login("pepe", "Nueva-Clave-Pepe-1", 200);
        mockMvc.perform(get("/api/usuarios").with(en(admin))).andExpect(status().isOk());

        // El administrador se cambia su propia contraseña: esta pestaña recibe la cookie nueva y sigue; la otra no.
        MvcResult propio = actualizar(admin, idAdmin, "Kenji", "viejo@correo.pe", "ADMIN", "Mi-Clave-Nueva-2027")
                .andExpect(status().isOk()).andReturn();
        Cookie renovada = propio.getResponse().getCookie("yuzu_token_" + sub);
        assertThat(renovada).isNotNull();
        assertThat(renovada.isHttpOnly()).isTrue();
        mockMvc.perform(get("/api/usuarios").with(en(renovada))).andExpect(status().isOk());
        mockMvc.perform(get("/api/usuarios").with(en(otraPestana))).andExpect(status().isUnauthorized());

        // Un correo confirmado que se cambia en Usuarios queda sin confirmar.
        confirmarCorreo("admin", "kenji@gmail.com");
        Cookie conCorreo = login("admin", "Mi-Clave-Nueva-2027", 200);
        actualizar(conCorreo, idAdmin, "Kenji", "KENJI@gmail.com", "ADMIN", null)
                .andExpect(jsonPath("$.emailConfirmado").value(true));
        actualizar(conCorreo, idAdmin, "Kenji", "otro@gmail.com", "ADMIN", null)
                .andExpect(jsonPath("$.emailConfirmado").value(false));
        mockMvc.perform(get("/api/usuarios/mi-correo").with(en(conCorreo)))
                .andExpect(jsonPath("$.confirmado").value(false));

        // El mozo no llega a Configuración > Seguridad.
        Cookie mozoNuevo = login("pepe", "Nueva-Clave-Pepe-1", 200);
        mockMvc.perform(get("/api/usuarios/mi-correo").with(en(mozoNuevo))).andExpect(status().isForbidden());
    }

    // ---------- Ayudas ----------

    private void confirmarCorreo(String usuario, String correo) throws Exception {
        Cookie sesion = login(usuario, claveActual(usuario), 200);
        clearInvocations(correoDePrueba);
        mockMvc.perform(post("/api/usuarios/mi-correo/codigo").with(en(sesion))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("correo", correo))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/usuarios/mi-correo/confirmar").with(en(sesion))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("codigo", codigo(ultimoCorreo())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmado").value(true));
    }

    private String claveActual(String usuario) {
        Usuario u = usuarios.findByRestauranteIdAndUsuario(restaurantes.findBySubdominio(sub).orElseThrow().getId(),
                usuario).orElseThrow();
        for (String c : List.of(CLAVE, "Mi-Clave-Nueva-2027", "Ceviche con ají 2027")) {
            if (new BCryptPasswordEncoder().matches(c, u.getClaveHash())) {
                return c;
            }
        }
        throw new IllegalStateException("No conozco la clave de " + usuario);
    }

    private String pedir(String usuario) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/recuperar/pedir").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", sub, "usuario", usuario))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("mensaje").asString();
    }

    private void cambiar(String usuario, String codigo, String clave, int estado, String mensaje) throws Exception {
        var resultado = mockMvc.perform(post("/api/auth/recuperar/cambiar").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", sub, "usuario", usuario, "codigo", codigo,
                                "claveNueva", clave))))
                .andExpect(status().is(estado));
        if (mensaje != null) {
            resultado.andExpect(jsonPath("$.mensaje").value(mensaje));
        }
    }

    private org.springframework.test.web.servlet.ResultActions actualizar(Cookie sesion, Long id, String nombre,
            String email, String rol, String clave) throws Exception {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("nombre", nombre);
        cuerpo.put("email", email);
        cuerpo.put("rol", rol);
        cuerpo.put("activo", true);
        cuerpo.put("clave", clave);
        return mockMvc.perform(put("/api/usuarios/" + id).with(en(sesion))
                .contentType(MediaType.APPLICATION_JSON).content(json(cuerpo)));
    }

    private Cookie login(String usuario, String clave, int estado) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subdominio", sub, "usuario", usuario, "clave", clave))))
                .andExpect(status().is(estado))
                .andReturn();
        return r.getResponse().getCookie("yuzu_token_" + sub);
    }

    private RequestPostProcessor en(Cookie cookie) {
        return pedido -> {
            pedido.setCookies(cookie);
            pedido.addHeader("X-Yuzu-Sucursal", sub);
            return pedido;
        };
    }

    private List<SimpleMailMessage> correos() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        try {
            verify(correoDePrueba, atLeastOnce()).send(captor.capture());
        } catch (AssertionError ninguno) {
            return List.of();
        }
        return captor.getAllValues();
    }

    private SimpleMailMessage ultimoCorreo() {
        List<SimpleMailMessage> todos = correos();
        assertThat(todos).as("se mandó al menos un correo").isNotEmpty();
        return todos.get(todos.size() - 1);
    }

    private static String codigo(SimpleMailMessage correo) {
        Matcher m = CODIGO.matcher(correo.getText());
        assertThat(m.find()).as("el correo trae el código").isTrue();
        return m.group(1);
    }

    /** Un código que no es el bueno. */
    private static String otro(String codigo) {
        return String.format("%06d", (Integer.parseInt(codigo) + 1) % 1_000_000);
    }

    private String tokenSinVersion(Long usuarioId, String usuario, String rol) {
        Long restauranteId = restaurantes.findBySubdominio(sub).orElseThrow().getId();
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("yuzu").issuedAt(ahora)
                .expiresAt(ahora.plus(10, ChronoUnit.MINUTES)).subject(String.valueOf(usuarioId))
                .claim("restauranteId", restauranteId).claim("subdominio", sub).claim("usuario", usuario)
                .claim("rol", rol).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private void usuario(Long restauranteId, String usuario, String nombre, String rol, String email) {
        Usuario u = new Usuario();
        u.setRestauranteId(restauranteId);
        u.setUsuario(usuario);
        u.setNombre(nombre);
        u.setRol(rol);
        u.setEmail(email);
        u.setActivo(true);
        u.setClaveHash(new BCryptPasswordEncoder().encode(CLAVE));
        usuarios.save(u);
    }

    private String json(Object o) throws Exception {
        return objectMapper.writeValueAsString(o);
    }
}
