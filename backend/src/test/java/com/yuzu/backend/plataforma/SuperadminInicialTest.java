package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * El primer SUPERADMIN de producción se crea solo al arrancar, con los datos del .env (aquí, como propiedades), contra
 * un MySQL 8 real (Testcontainers) con las migraciones de verdad: queda con la clave cifrada, puede entrar a la consola,
 * y en los arranques siguientes esos datos ya no crean otro ni le cambian la clave.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = {
        "yuzu.jwt.secret=clave-de-pruebas-automatizadas-no-es-la-real-0123456789",
        "yuzu.superadmin.usuario=dueno.yuzu",
        "yuzu.superadmin.clave=Clave-Inicial-De-Prueba-2026",
        "yuzu.superadmin.nombre=Dueño de YUZU"})
class SuperadminInicialTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AdministradorPlataformaRepository administradores;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void creaElPrimeroUnaSolaVezYPuedeEntrarALaConsola() throws Exception {
        // Al arrancar se creó, con la clave cifrada (nunca tal cual).
        assertThat(administradores.count()).isEqualTo(1);
        AdministradorPlataforma admin = administradores.findByUsuario("dueno.yuzu").orElseThrow();
        assertThat(admin.getNombre()).isEqualTo("Dueño de YUZU");
        assertThat(admin.getClaveHash()).isNotEqualTo("Clave-Inicial-De-Prueba-2026").startsWith("$2");
        assertThat(admin.isActivo()).isTrue();
        assertThat(admin.getTotpSecret()).isNull();

        // Entra a la consola con esos datos.
        mockMvc.perform(post("/api/plataforma/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuario\":\"dueno.yuzu\",\"clave\":\"Clave-Inicial-De-Prueba-2026\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("yuzu_plataforma_token"));

        // Un arranque después, con otros datos en el .env: no crea otro ni cambia la clave del que ya existe.
        new SuperadminInicial(administradores, passwordEncoder, "otro.admin", "Otra-Clave-Distinta-99", null)
                .run(null);
        assertThat(administradores.count()).isEqualTo(1);
        assertThat(administradores.findByUsuario("otro.admin")).isEmpty();
        assertThat(passwordEncoder.matches("Clave-Inicial-De-Prueba-2026",
                administradores.findByUsuario("dueno.yuzu").orElseThrow().getClaveHash())).isTrue();
    }
}
