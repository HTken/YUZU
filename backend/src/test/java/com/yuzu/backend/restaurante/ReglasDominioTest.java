package com.yuzu.backend.restaurante;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReglasDominioTest {

    @Test
    void sacaElSubdominioDeUnDominioCompleto() {
        assertThat(ReglasDominio.subdominioDe("demo.yuzusato.com", "yuzusato.com")).isEqualTo("demo");
    }

    @Test
    void noLeImportanLasMayusculas() {
        assertThat(ReglasDominio.subdominioDe("DEMO.YUZUSATO.COM", "yuzusato.com")).isEqualTo("demo");
    }

    @Test
    void elDominioBaseSoloDevuelveVacio() {
        assertThat(ReglasDominio.subdominioDe("yuzusato.com", "yuzusato.com")).isEqualTo("");
    }

    @Test
    void unDominioDeOtroSitioDevuelveNull() {
        assertThat(ReglasDominio.subdominioDe("demo.otrosaas.com", "yuzusato.com")).isNull();
        assertThat(ReglasDominio.subdominioDe("yuzusato.com.ar", "yuzusato.com")).isNull();
    }

    @Test
    void sinDominioBaseConfiguradoSiempreDevuelveNull() {
        assertThat(ReglasDominio.subdominioDe("demo.yuzusato.com", "")).isNull();
        assertThat(ReglasDominio.subdominioDe("demo.yuzusato.com", null)).isNull();
    }
}
