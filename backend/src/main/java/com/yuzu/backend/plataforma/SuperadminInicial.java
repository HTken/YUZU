package com.yuzu.backend.plataforma;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Al arrancar, crea el primer administrador de la consola de YUZU (SUPERADMIN) con los datos del {@code .env} del
 * servidor, solo si la consola todavía no tiene ninguno (ver {@link ReglasSuperadminInicial}). En producción es la única
 * forma de tener el primero: el "superadmin" de prueba ({@code DatosDemo}) solo existe con el perfil {@code local}.
 * La clave nunca se escribe en el log.
 */
@Component
public class SuperadminInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperadminInicial.class);

    private final AdministradorPlataformaRepository administradores;
    private final PasswordEncoder passwordEncoder;
    private final String usuario;
    private final String clave;
    private final String nombre;

    public SuperadminInicial(AdministradorPlataformaRepository administradores,
                             PasswordEncoder passwordEncoder,
                             @Value("${yuzu.superadmin.usuario:}") String usuario,
                             @Value("${yuzu.superadmin.clave:}") String clave,
                             @Value("${yuzu.superadmin.nombre:}") String nombre) {
        this.administradores = administradores;
        this.passwordEncoder = passwordEncoder;
        this.usuario = usuario;
        this.clave = clave;
        this.nombre = nombre;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ReglasSuperadminInicial.Decision decision =
                ReglasSuperadminInicial.decidir(administradores.count() > 0, usuario, clave, nombre);
        switch (decision.accion()) {
            case YA_HAY_ADMINISTRADORES -> {
                if (!clave.isEmpty()) {
                    log.info("La consola ya tiene administradores: YUZU_SUPERADMIN_CLAVE del .env no se usa. Puedes"
                            + " borrar esa línea del .env.");
                }
            }
            case FALTAN_DATOS -> log.warn(decision.mensaje());
            case DATOS_INVALIDOS -> log.error("No se creó el primer administrador de la consola. {}", decision.mensaje());
            case CREAR -> {
                AdministradorPlataforma admin = new AdministradorPlataforma();
                admin.setUsuario(decision.usuario());
                admin.setNombre(decision.nombre());
                admin.setClaveHash(passwordEncoder.encode(clave));
                administradores.save(admin);
                log.info("Se creó el primer administrador de la consola de YUZU: {}. Entra a la consola y, en Mi"
                        + " cuenta, cambia la contraseña y activa la verificación en dos pasos; luego borra"
                        + " YUZU_SUPERADMIN_CLAVE del .env.", decision.usuario());
            }
        }
    }
}
