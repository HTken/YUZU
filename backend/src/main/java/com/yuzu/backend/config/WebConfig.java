package com.yuzu.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.yuzu.backend.envivo.AvisoDeCambiosInterceptor;
import com.yuzu.backend.plataforma.SesionConsolaInterceptor;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AccesoSucursalInterceptor accesoSucursal;
    private final SuscripcionInterceptor suscripcionInterceptor;
    private final AvisoDeCambiosInterceptor avisoDeCambios;
    private final SesionConsolaInterceptor sesionConsola;

    public WebConfig(AccesoSucursalInterceptor accesoSucursal, SuscripcionInterceptor suscripcionInterceptor,
                     AvisoDeCambiosInterceptor avisoDeCambios, SesionConsolaInterceptor sesionConsola) {
        this.accesoSucursal = accesoSucursal;
        this.suscripcionInterceptor = suscripcionInterceptor;
        this.avisoDeCambios = avisoDeCambios;
        this.sesionConsola = sesionConsola;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Una sesión de la consola deja de servir si su contraseña cambió después de abrirla (Mi cuenta).
        registry.addInterceptor(sesionConsola)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/plataforma/auth/login", "/api/plataforma/auth/logout");

        // Primero: si el dueño entró a otra sucursal, que todavía pueda (Mejora 12).
        registry.addInterceptor(accesoSucursal)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/auth/logout", "/api/plataforma/**");

        // Un restaurante suspendido sí puede iniciar sesión y ver su plan, para poder renovarlo.
        // La consola de plataforma no depende de ningún restaurante.
        // Un restaurante suspendido también puede pagar, que es justo lo que lo reactiva.
        registry.addInterceptor(suscripcionInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**", "/api/plataforma/**", "/api/pagos/**", "/api/mi-plan", "/api/me");

        // Pantallas en tiempo real: después de cada cambio que salió bien, avisa a las pantallas del restaurante.
        registry.addInterceptor(avisoDeCambios).addPathPatterns("/api/**");
    }
}
