package com.yuzu.backend.config;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.DispatcherType;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final SecretKey clave;
    private final List<String> origenesCors;

    /**
     * {@code yuzu.cors.origenes} son los orígenes (protocolo + dominio) desde donde el navegador puede
     * llamar a la API, separados por coma; por defecto los de desarrollo local. En producción se
     * sobrescribe con una variable de entorno, por ejemplo: {@code https://tudominio.com,https://*.tudominio.com}
     * (el segundo cubre tanto el subdominio de cada restaurante como el de la consola de plataforma).
     */
    public SecurityConfig(@Value("${yuzu.jwt.secret}") String secreto,
                          @Value("${yuzu.cors.origenes:http://localhost:4200,http://*.localhost:4200,http://localhost:4300}")
                          String origenesCors) {
        this.clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.origenesCors = Arrays.stream(origenesCors.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // La conexión en vivo (/api/eventos) se revisa al abrirse; cuando Spring la termina de cerrar vuelve
                // a pasar por aquí sin token (es un "despacho asíncrono"): eso se deja pasar.
                .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                // /api/auth/soporte no lleva sesión: entra con un código de un solo uso creado en la consola.
                .requestMatchers("/api/auth/login", "/api/auth/logout", "/api/auth/soporte",
                        "/api/plataforma/auth/login", "/api/plataforma/auth/logout", "/error").permitAll()
                // "Olvidé mi contraseña": sin sesión (el código llega al correo confirmado; ver CodigosCorreoService).
                .requestMatchers("/api/auth/recuperar/**").permitAll()
                // Lo que llama Culqi, no el navegador: no manda ningún token (ver CulqiWebhookController).
                .requestMatchers("/api/pagos/culqi/webhook").permitAll()
                // Lo llama Caddy (el reverse proxy), no el navegador: ver DominioController.
                .requestMatchers("/api/dominios/verificar").permitAll()
                // La carta digital (QR de cada mesa) la ve el comensal sin iniciar sesión; el restaurante sale de la mesa
                // del código QR (ver CartaService). Las fotos de los platos también son públicas.
                .requestMatchers("/api/carta/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/fotos/**").permitAll()
                .requestMatchers("/api/plataforma/**").hasRole("SUPERADMIN")
                // Cambiar de sucursal: solo administradores (y el servicio revisa que sea el dueño del grupo).
                .requestMatchers("/api/auth/sucursales/*/entrar").hasRole("ADMIN")
                .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                .requestMatchers("/api/pagos/**").hasRole("ADMIN")
                // La carta la puede ver cualquier usuario del restaurante (los mozos la necesitan);
                // solo el administrador la modifica.
                .requestMatchers(HttpMethod.GET, "/api/categorias/**", "/api/productos/**").authenticated()
                .requestMatchers("/api/categorias/**", "/api/productos/**").hasRole("ADMIN")
                // Toppings y opciones: igual que la carta.
                .requestMatchers(HttpMethod.GET, "/api/opciones/**").authenticated()
                .requestMatchers("/api/opciones/**").hasRole("ADMIN")
                // Igual con los salones y mesas: todos los ven, solo el administrador los modifica.
                .requestMatchers(HttpMethod.GET, "/api/salones/**", "/api/mesas/**").authenticated()
                .requestMatchers("/api/salones/**", "/api/mesas/**").hasRole("ADMIN")
                // Pedidos: administrador, cajero y mozo los toman; anular algo ya enviado es solo del administrador.
                .requestMatchers("/api/pedidos/*/anular", "/api/pedidos/*/items/*/anular").hasRole("ADMIN")
                // Descuentos (a la cuenta o a un plato): solo el administrador.
                .requestMatchers("/api/pedidos/*/descuento", "/api/pedidos/*/items/*/descuento").hasRole("ADMIN")
                .requestMatchers("/api/pedidos/**").hasAnyRole("ADMIN", "CAJERO", "MOZO")
                // Comandas y precuentas por imprimir: cualquiera del local (el equipo con la impresora y quien reimprime).
                .requestMatchers("/api/impresiones/**").authenticated()
                // Cómo salen la comanda, la precuenta y el ticket, y el logo: todos los ven (para imprimir),
                // solo el administrador los cambia.
                .requestMatchers(HttpMethod.GET, "/api/formatos/**").authenticated()
                .requestMatchers("/api/formatos/**").hasRole("ADMIN")
                // Áreas de preparación: todos las ven, solo el administrador las cambia.
                .requestMatchers(HttpMethod.GET, "/api/areas/**").authenticated()
                .requestMatchers("/api/areas/**").hasRole("ADMIN")
                // Clientes frecuentes: administrador, cajero y mozo los registran y los ven. Ajustar puntos a mano y
                // cambiar el programa de puntos es solo del administrador (van antes de la regla general).
                .requestMatchers("/api/clientes/*/ajustes").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/clientes/programa").hasRole("ADMIN")
                .requestMatchers("/api/clientes/**").hasAnyRole("ADMIN", "CAJERO", "MOZO")
                // Avisos de las mesas ("llama al mozo", "pide la cuenta"): administrador, cajero y mozo los atienden.
                .requestMatchers("/api/llamadas/**").hasAnyRole("ADMIN", "CAJERO", "MOZO")
                // Reservas de mesas: administrador, cajero y mozo las toman, cambian y cancelan. Cocina no las usa.
                .requestMatchers("/api/reservas/**").hasAnyRole("ADMIN", "CAJERO", "MOZO")
                // Cocina (ver lo que hay que preparar y marcarlo como listo): administrador y cocina.
                .requestMatchers("/api/cocina/**").hasAnyRole("ADMIN", "COCINA")
                // Caja (abrir, cerrar, cobrar, ingresos y egresos): administrador y cajero.
                // Anular una venta ya cobrada: solo el administrador (va antes de la regla de la caja).
                .requestMatchers("/api/caja/ventas/*/anular").hasRole("ADMIN")
                .requestMatchers("/api/caja/**").hasAnyRole("ADMIN", "CAJERO")
                .requestMatchers("/api/comprobantes/**").hasAnyRole("ADMIN", "CAJERO")
                // Inventario: administrador, cajero y cocina lo ven y registran entradas, salidas y mermas
                // (el ajuste por conteo lo limita el servicio al administrador). Crear o editar insumos: solo el administrador.
                // Las recetas (qué insumos gasta cada producto) las ve y edita solo el administrador.
                // Lo que cuesta cada insumo también es solo del administrador.
                .requestMatchers("/api/inventario/recetas/**", "/api/inventario/costos/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/inventario/insumos/*/movimientos")
                    .hasAnyRole("ADMIN", "CAJERO", "COCINA")
                .requestMatchers(HttpMethod.GET, "/api/inventario/**").hasAnyRole("ADMIN", "CAJERO", "COCINA")
                .requestMatchers("/api/inventario/**").hasRole("ADMIN")
                // Proveedores y compras (con sus deudas y pagos): solo el administrador.
                .requestMatchers("/api/proveedores/**", "/api/compras/**").hasRole("ADMIN")
                // Informes (ventas, productos, insumos): solo el administrador.
                .requestMatchers("/api/informes/**").hasRole("ADMIN")
                // Datos del negocio (razón social, RUC, ticket): solo el administrador. El ticket de una venta
                // lo piden el administrador y el cajero por /api/caja.
                .requestMatchers("/api/negocio/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth
                .bearerTokenResolver(new CookieBearerTokenResolver())
                .jwt(jwt -> jwt.jwtAuthenticationConverter(convertidorJwt())));
        return http.build();
    }

    /** Convierte el campo "rol" del token (por ejemplo ADMIN) en la autoridad ROLE_ADMIN. */
    private JwtAuthenticationConverter convertidorJwt() {
        JwtGrantedAuthoritiesConverter autoridades = new JwtGrantedAuthoritiesConverter();
        autoridades.setAuthoritiesClaimName("rol");
        autoridades.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(autoridades);
        return convertidor;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
    }

    @Bean
    JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(origenesCors);
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        // Para que el navegador mande y guarde la cookie httpOnly de la sesión entre orígenes distintos.
        cfg.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }
}
