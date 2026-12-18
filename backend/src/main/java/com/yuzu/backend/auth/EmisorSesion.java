package com.yuzu.backend.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.usuario.Usuario;

/**
 * Arma el token de la sesión de un usuario en un restaurante. Cuando el dueño entra a otra de sus sucursales (Mejora
 * 12), el token es de esa sucursal y además dice a qué restaurante pertenece el usuario ("usuarioRestauranteId"), para
 * poder buscarlo y revisar en cada petición que todavía tenga acceso.
 */
@Component
public class EmisorSesion {

    private final JwtEncoder jwtEncoder;
    private final long minutos;

    public EmisorSesion(JwtEncoder jwtEncoder, @Value("${yuzu.jwt.minutos:480}") long minutos) {
        this.jwtEncoder = jwtEncoder;
        this.minutos = minutos;
    }

    public LoginResponse emitir(Usuario usuario, Restaurante restaurante, int sucursales) {
        Instant emitido = Instant.now();
        Instant expira = emitido.plus(minutos, ChronoUnit.MINUTES);

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("yuzu")
                .issuedAt(emitido)
                .expiresAt(expira)
                .subject(String.valueOf(usuario.getId()))
                .claim("restauranteId", restaurante.getId())
                .claim("subdominio", restaurante.getSubdominio())
                .claim("usuario", usuario.getUsuario())
                .claim("rol", usuario.getRol())
                // La versión de la contraseña: si cambia, esta sesión deja de servir (SesionUsuarioInterceptor).
                .claim("cv", usuario.getClaveVersion());
        if (!usuario.getRestauranteId().equals(restaurante.getId())) {
            claims.claim("usuarioRestauranteId", usuario.getRestauranteId());
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new LoginResponse(token, minutos * 60, usuario.getUsuario(), usuario.getNombre(), usuario.getRol(),
                restaurante.getNombre(), restaurante.getSubdominio(), sucursales);
    }
}
