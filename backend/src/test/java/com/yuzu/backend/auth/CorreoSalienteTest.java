package com.yuzu.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class CorreoSalienteTest {

    @Test
    void sinServidorDeCorreoNoCuentaComoConfigurado() {
        assertThat(correo(null).configurado()).isFalse();

        // SPRING_MAIL_HOST vacío en el .env: Spring crea el "cartero" igual, pero sin servidor.
        assertThat(correo(new JavaMailSenderImpl()).configurado()).isFalse();
        JavaMailSenderImpl enBlanco = new JavaMailSenderImpl();
        enBlanco.setHost("  ");
        assertThat(correo(enBlanco).configurado()).isFalse();

        JavaMailSenderImpl gmail = new JavaMailSenderImpl();
        gmail.setHost("smtp.gmail.com");
        assertThat(correo(gmail).configurado()).isTrue();
        assertThat(correo(mock(JavaMailSender.class)).configurado()).isTrue();
    }

    @Test
    void sinConfigurarNoMandaNadaNiFalla() {
        assertThat(correo(null).enviar("kenji@gmail.com", new ReglasCodigosCorreo.Correo("Código 123456", "x")))
                .isFalse();
    }

    private static CorreoSaliente correo(JavaMailSender cartero) {
        DefaultListableBeanFactory fabrica = new DefaultListableBeanFactory();
        if (cartero != null) {
            fabrica.registerSingleton("cartero", cartero);
        }
        return new CorreoSaliente(fabrica.getBeanProvider(JavaMailSender.class), "no-responder@yuzusato.com");
    }
}
