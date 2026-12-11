package com.yuzu.backend.restaurante;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReglasSucursalesTest {

    @Test
    void laPrincipalDeUnGrupoEsLaQueNoEsSucursalDeNadie() {
        assertThat(ReglasSucursales.principal(5L, null)).isEqualTo(5L);
        assertThat(ReglasSucursales.principal(9L, 5L)).isEqualTo(5L);
    }

    @Test
    void cadaSucursalTieneSuCookieYNoSeAceptaCualquierTexto() {
        assertThat(ReglasSucursales.cookieDe("miraflores")).isEqualTo("yuzu_token_miraflores");
        assertThat(ReglasSucursales.cookieDe(" San-Isidro ")).isEqualTo("yuzu_token_san-isidro");
        assertThat(ReglasSucursales.cookieDe(null)).isNull();
        assertThat(ReglasSucursales.cookieDe("")).isNull();
        assertThat(ReglasSucursales.cookieDe("-mal")).isNull();
        assertThat(ReglasSucursales.cookieDe("a;b=c")).isNull();
        assertThat(ReglasSucursales.cookieDe("x".repeat(64))).isNull();
    }

    @Test
    void cadaUnoEntraASuRestauranteYSoloElDuenoALasOtrasSucursales() {
        // El suyo: cualquier rol, si está activo.
        assertThat(ReglasSucursales.puedeEntrar(true, "MOZO", false, 1L, 1L, 1L, 1L)).isTrue();
        assertThat(ReglasSucursales.puedeEntrar(false, "ADMIN", true, 1L, 1L, 1L, 1L)).isFalse();
        // Otra sucursal del grupo: solo un administrador con la marca.
        assertThat(ReglasSucursales.puedeEntrar(true, "ADMIN", true, 1L, 1L, 2L, 1L)).isTrue();
        assertThat(ReglasSucursales.puedeEntrar(true, "ADMIN", false, 1L, 1L, 2L, 1L)).isFalse();
        assertThat(ReglasSucursales.puedeEntrar(true, "CAJERO", true, 1L, 1L, 2L, 1L)).isFalse();
        // Un restaurante de otro grupo, nunca.
        assertThat(ReglasSucursales.puedeEntrar(true, "ADMIN", true, 1L, 1L, 7L, 7L)).isFalse();
    }
}
