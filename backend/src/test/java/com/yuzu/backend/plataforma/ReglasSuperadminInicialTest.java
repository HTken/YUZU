package com.yuzu.backend.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.yuzu.backend.plataforma.ReglasSuperadminInicial.Accion;
import com.yuzu.backend.plataforma.ReglasSuperadminInicial.Decision;

class ReglasSuperadminInicialTest {

    private static final String CLAVE = "Lima-Ceviche-2026";

    @Test
    void conAdministradoresNoHaceNadaAunqueHayaDatos() {
        Decision d = ReglasSuperadminInicial.decidir(true, "dueno", CLAVE, null);
        assertThat(d.accion()).isEqualTo(Accion.YA_HAY_ADMINISTRADORES);
        assertThat(ReglasSuperadminInicial.decidir(true, "", "", "").accion()).isEqualTo(Accion.YA_HAY_ADMINISTRADORES);
    }

    @Test
    void sinAdministradoresNiDatosAvisaQueNadiePodraEntrar() {
        Decision d = ReglasSuperadminInicial.decidir(false, "  ", "", null);
        assertThat(d.accion()).isEqualTo(Accion.FALTAN_DATOS);
        assertThat(d.mensaje()).contains("YUZU_SUPERADMIN_USUARIO", "YUZU_SUPERADMIN_CLAVE", ".env");
    }

    @Test
    void creaConElUsuarioLimpioYElNombrePorDefecto() {
        Decision d = ReglasSuperadminInicial.decidir(false, "  dueno.yuzu ", CLAVE, "  ");
        assertThat(d.accion()).isEqualTo(Accion.CREAR);
        assertThat(d.usuario()).isEqualTo("dueno.yuzu");
        assertThat(d.nombre()).isEqualTo("Administrador YUZU");
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", CLAVE, " Ken ").nombre()).isEqualTo("Ken");
    }

    @Test
    void avisaSiFaltaUnoDeLosDos() {
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", "", null).mensaje())
                .contains("Falta YUZU_SUPERADMIN_CLAVE");
        assertThat(ReglasSuperadminInicial.decidir(false, "", CLAVE, null).mensaje())
                .contains("Falta YUZU_SUPERADMIN_USUARIO");
    }

    @Test
    void elUsuarioNoAceptaEspaciosNiTildes() {
        assertThat(ReglasSuperadminInicial.decidir(false, "el dueño", CLAVE, null).accion())
                .isEqualTo(Accion.DATOS_INVALIDOS);
        assertThat(ReglasSuperadminInicial.decidir(false, "ab", CLAVE, null).accion())
                .isEqualTo(Accion.DATOS_INVALIDOS);
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno_yuzu-1", CLAVE, null).accion())
                .isEqualTo(Accion.CREAR);
    }

    @Test
    void laClaveTieneEntre12y64Caracteres() {
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", "corta-11ch!", null).mensaje())
                .contains("entre 12 y 64");
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", "a".repeat(65), null).accion())
                .isEqualTo(Accion.DATOS_INVALIDOS);
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", "x".repeat(12), null).accion())
                .isEqualTo(Accion.CREAR);
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", "x".repeat(64), null).accion())
                .isEqualTo(Accion.CREAR);
    }

    @Test
    void laClaveNoTieneEspaciosPegadosNiContieneElUsuario() {
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", CLAVE + " ", null).mensaje())
                .contains("espacio");
        assertThat(ReglasSuperadminInicial.decidir(false, "dueno", "MiClave-DUENO-2026", null).mensaje())
                .contains("no puede contener el usuario");
    }
}
