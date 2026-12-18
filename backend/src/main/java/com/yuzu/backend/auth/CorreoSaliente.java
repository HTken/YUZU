package com.yuzu.backend.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/**
 * Manda un correo a una persona. Si el correo saliente no está configurado (spring.mail.*, en el .env del servidor o en
 * application-local.properties), no manda nada y lo deja en el log. Nunca escribe el contenido en el log (puede llevar
 * un código).
 */
@Component
public class CorreoSaliente {

    private static final Logger log = LoggerFactory.getLogger(CorreoSaliente.class);

    private final JavaMailSender mailSender;
    private final String remitente;

    public CorreoSaliente(ObjectProvider<JavaMailSender> mailSenderProvider,
                          @Value("${yuzu.correo.remitente:no-responder@yuzu.pe}") String remitente) {
        JavaMailSender cartero = mailSenderProvider.getIfAvailable();
        this.mailSender = sinServidor(cartero) ? null : cartero;
        this.remitente = remitente;
    }

    /** Con SPRING_MAIL_HOST vacío en el .env, Spring igual crea el "cartero", pero sin servidor: no cuenta. */
    private static boolean sinServidor(JavaMailSender cartero) {
        return cartero instanceof JavaMailSenderImpl real && (real.getHost() == null || real.getHost().isBlank());
    }

    public boolean configurado() {
        return mailSender != null;
    }

    /** true si el servidor de correo lo aceptó. */
    public boolean enviar(String para, ReglasCodigosCorreo.Correo correo) {
        if (mailSender == null) {
            log.warn("El correo saliente no está configurado: no se mandó «{}» a {}",
                    correo.asunto().replaceAll("\\d{6}", "••••••"), ReglasCodigosCorreo.enmascarar(para));
            return false;
        }
        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente);
            mensaje.setTo(para);
            mensaje.setSubject(correo.asunto());
            mensaje.setText(correo.cuerpo());
            mailSender.send(mensaje);
            return true;
        } catch (RuntimeException e) {
            log.error("No se pudo mandar un correo a {}: {}", ReglasCodigosCorreo.enmascarar(para), e.toString());
            return false;
        }
    }
}
