package com.yuzu.backend.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ReglasClienteTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);

    @Test
    void elDniTieneOchoNumeros() {
        assertThat(ReglasCliente.dni(" 4567 8901 ")).isEqualTo("45678901");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.dni("1234567"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.dni("123456789"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.dni("1234567A"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.dni(null));
    }

    @Test
    void elNombreSeLimpiaYEsObligatorio() {
        assertThat(ReglasCliente.nombre("  Juan   Pérez ")).isEqualTo("Juan Pérez");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.nombre(" "));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.nombre("J"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.nombre("a".repeat(ReglasCliente.NOMBRE_MAXIMO + 1)));
    }

    @Test
    void elCelularEsOpcionalYDeNueveNumerosConNueve() {
        assertThat(ReglasCliente.celular(null)).isNull();
        assertThat(ReglasCliente.celular("  ")).isNull();
        assertThat(ReglasCliente.celular("987 654 321")).isEqualTo("987654321");
        assertThat(ReglasCliente.celular("+51 987-654-321")).isEqualTo("987654321");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.celular("887654321"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.celular("98765432"));
    }

    @Test
    void elCorreoEsOpcionalYSeGuardaEnMinusculas() {
        assertThat(ReglasCliente.correo("")).isNull();
        assertThat(ReglasCliente.correo(" Juan@Correo.PE ")).isEqualTo("juan@correo.pe");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.correo("juan@correo"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.correo("juan correo.pe"));
    }

    @Test
    void elCumpleanosNoPuedeSerFuturo() {
        assertThat(ReglasCliente.cumpleanos(null, HOY)).isNull();
        assertThat(ReglasCliente.cumpleanos(LocalDate.of(1990, 5, 21), HOY)).isEqualTo(LocalDate.of(1990, 5, 21));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.cumpleanos(HOY.plusDays(1), HOY));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.cumpleanos(LocalDate.of(1899, 1, 1), HOY));
    }

    @Test
    void lasNotasTienenUnLimite() {
        assertThat(ReglasCliente.notas("  Alérgico al   maní ")).isEqualTo("Alérgico al maní");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.notas("a".repeat(ReglasCliente.NOTAS_MAXIMO + 1)));
    }

    @Test
    void unAjustePideMotivoYNoDejaElSaldoNegativo() {
        assertThat(ReglasCliente.ajuste(50, 0, "  Regalo  de bienvenida ")).isEqualTo("Regalo de bienvenida");
        assertThat(ReglasCliente.ajuste(-20, 20, "Corrección")).isEqualTo("Corrección");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ReglasCliente.ajuste(-30, 20, "Corrección"));
        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getReason()).contains("20").contains("30");

        assertThrows(ResponseStatusException.class, () -> ReglasCliente.ajuste(0, 20, "Corrección"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.ajuste(null, 20, "Corrección"));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.ajuste(10, 20, "ab"));
        assertThrows(ResponseStatusException.class,
                () -> ReglasCliente.ajuste(ReglasCliente.AJUSTE_MAXIMO + 1, 0, "Corrección"));
    }

    @Test
    void elProgramaTieneLimitesRazonables() {
        assertThat(ReglasCliente.solesPorPunto(new BigDecimal("10"))).isEqualByComparingTo("10");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.solesPorPunto(new BigDecimal("0.05")));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.solesPorPunto(null));
        assertThat(ReglasCliente.valorPunto(new BigDecimal("0.10"))).isEqualByComparingTo("0.10");
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.valorPunto(BigDecimal.ZERO));
        assertThrows(ResponseStatusException.class, () -> ReglasCliente.valorPunto(new BigDecimal("1000.01")));
    }
}
