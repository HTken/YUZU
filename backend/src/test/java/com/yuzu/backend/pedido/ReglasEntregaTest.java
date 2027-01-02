package com.yuzu.backend.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ReglasEntregaTest {

    @Test
    void laUbicacionSoloPuedeSerUnMapaOCoordenadas() {
        assertThat(ReglasEntrega.ubicacion(DELIVERY, " -12.0908, -77.0226 ")).isEqualTo("-12.0908,-77.0226");
        for (String bueno : new String[] { "https://maps.app.goo.gl/AbC123", "https://www.google.com/maps/place/x",
                "https://google.com.pe/maps?q=1,2", "https://maps.google.com/?q=-12,-77", "https://goo.gl/maps/xyz",
                "https://maps.apple.com/?ll=-12.09,-77.02" }) {
            assertThat(ReglasEntrega.ubicacion(DELIVERY, bueno)).as(bueno).isEqualTo(bueno);
        }
        for (String malo : new String[] { "http://maps.google.com/?q=1", "https://malo.com/maps",
                "https://www.google.com/search?q=x", "https://maps.google.com.malo.com/", "javascript:alert(1)",
                "https://maps.google.com@malo.com/", "91.0, 10.0", "Av. Larco 345" }) {
            falla(() -> ReglasEntrega.ubicacion(DELIVERY, malo));
        }
        assertThat(ReglasEntrega.ubicacion(DELIVERY, "  ")).isNull();
        // Un pedido para llevar no tiene ubicación.
        assertThat(ReglasEntrega.ubicacion(LLEVAR, "cualquier cosa")).isNull();
    }


    private static final String LLEVAR = Pedido.PARA_LLEVAR;
    private static final String DELIVERY = Pedido.DELIVERY;

    private static ResponseStatusException falla(org.junit.jupiter.api.function.Executable accion) {
        return assertThrows(ResponseStatusException.class, accion);
    }

    // ----------------------------------------------------------------- tipo

    @Test
    void elTipoEsParaLlevarODelivery() {
        assertThat(ReglasEntrega.tipo(" delivery ")).isEqualTo(DELIVERY);
        assertThat(ReglasEntrega.tipo("PARA_LLEVAR")).isEqualTo(LLEVAR);
        falla(() -> ReglasEntrega.tipo("MESA"));
        falla(() -> ReglasEntrega.tipo(null));
    }

    // ---------------------------------------------------------------- datos

    @Test
    void paraLlevarSoloPideElNombre() {
        ReglasEntrega.Datos d = ReglasEntrega.datos(LLEVAR, "  Juan  ", null, "Av. Ignorada 123", null, null, null,
                " Recoge 8 pm ");
        assertThat(d.nombre()).isEqualTo("Juan");
        assertThat(d.telefono()).isNull();
        assertThat(d.direccion()).isNull();
        assertThat(d.costoEnvio()).isEqualByComparingTo("0");
        assertThat(d.nota()).isEqualTo("Recoge 8 pm");
        falla(() -> ReglasEntrega.datos(LLEVAR, " ", null, null, null, null, null, null));
    }

    @Test
    void deliveryPideTelefonoYDireccion() {
        ReglasEntrega.Datos d = ReglasEntrega.datos(DELIVERY, "María", "+51 987-654-321", "Av. Larco 345",
                "Frente al parque", new BigDecimal("5"), new BigDecimal("100"), null);
        assertThat(d.telefono()).isEqualTo("987654321");
        assertThat(d.direccion()).isEqualTo("Av. Larco 345");
        assertThat(d.referencia()).isEqualTo("Frente al parque");
        assertThat(d.costoEnvio()).isEqualByComparingTo("5.00");
        assertThat(d.pagaCon()).isEqualByComparingTo("100.00");

        assertThat(falla(() -> ReglasEntrega.datos(DELIVERY, "María", null, "Av. Larco 345", null, null, null, null))
                .getReason()).contains("teléfono");
        assertThat(falla(() -> ReglasEntrega.datos(DELIVERY, "María", "987654321", " ", null, null, null, null))
                .getReason()).contains("dirección");
    }

    @Test
    void elTelefonoAceptaFijosYCelulares() {
        assertThat(ReglasEntrega.telefono("01 234 5678")).isEqualTo("012345678");
        assertThat(ReglasEntrega.telefono("2345678")).isEqualTo("2345678");
        assertThat(ReglasEntrega.telefono(" ")).isNull();
        falla(() -> ReglasEntrega.telefono("12345"));
        falla(() -> ReglasEntrega.telefono("98765432a"));
    }

    @Test
    void elEnvioSoloEnDeliveryYSinNegativos() {
        falla(() -> ReglasEntrega.datos(LLEVAR, "Juan", null, null, null, new BigDecimal("3"), null, null));
        falla(() -> ReglasEntrega.datos(DELIVERY, "Ana", "987654321", "Av. Arequipa 1", null, new BigDecimal("-1"),
                null, null));
        falla(() -> ReglasEntrega.datos(DELIVERY, "Ana", "987654321", "Av. Arequipa 1", null, new BigDecimal("1001"),
                null, null));
    }

    @Test
    void pagaConTieneQueSerMayorACero() {
        falla(() -> ReglasEntrega.datos(LLEVAR, "Juan", null, null, null, null, BigDecimal.ZERO, null));
    }

    // ---------------------------------------------------------------- etapas

    @Test
    void paraLlevarVaDePreparacionAListoYAEntregado() {
        assertThat(ReglasEntrega.etapa(LLEVAR, Pedido.ABIERTO, Pedido.EN_PREPARACION, "listo", null))
                .isEqualTo(Pedido.LISTO);
        assertThat(ReglasEntrega.etapa(LLEVAR, Pedido.PAGADO, Pedido.LISTO, Pedido.ENTREGADO, null))
                .isEqualTo(Pedido.ENTREGADO);
    }

    @Test
    void paraLlevarNoVaEnCamino() {
        falla(() -> ReglasEntrega.etapa(LLEVAR, Pedido.PAGADO, Pedido.LISTO, Pedido.EN_CAMINO, "Pepe"));
    }

    @Test
    void deliveryNecesitaRepartidorParaSalirYPasarPorEnCamino() {
        assertThat(falla(() -> ReglasEntrega.etapa(DELIVERY, Pedido.ABIERTO, Pedido.LISTO, Pedido.EN_CAMINO, " "))
                .getReason()).contains("quién lleva");
        assertThat(ReglasEntrega.etapa(DELIVERY, Pedido.ABIERTO, Pedido.LISTO, Pedido.EN_CAMINO, "Pepe"))
                .isEqualTo(Pedido.EN_CAMINO);
        assertThat(falla(() -> ReglasEntrega.etapa(DELIVERY, Pedido.PAGADO, Pedido.LISTO, Pedido.ENTREGADO, null))
                .getReason()).contains("repartidor");
        assertThat(ReglasEntrega.etapa(DELIVERY, Pedido.PAGADO, Pedido.EN_CAMINO, Pedido.ENTREGADO, null))
                .isEqualTo(Pedido.ENTREGADO);
    }

    @Test
    void paraEntregarTieneQueEstarCobrado() {
        ResponseStatusException ex = falla(
                () -> ReglasEntrega.etapa(DELIVERY, Pedido.ABIERTO, Pedido.EN_CAMINO, Pedido.ENTREGADO, null));
        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getReason()).contains("Cobra");
    }

    @Test
    void sePuedeVolverUnPasoAtras() {
        assertThat(ReglasEntrega.etapa(LLEVAR, Pedido.ABIERTO, Pedido.LISTO, Pedido.EN_PREPARACION, null))
                .isEqualTo(Pedido.EN_PREPARACION);
        assertThat(ReglasEntrega.etapa(DELIVERY, Pedido.ABIERTO, Pedido.EN_CAMINO, Pedido.LISTO, null))
                .isEqualTo(Pedido.LISTO);
    }

    @Test
    void unoEntregadoOAnuladoYaNoCambia() {
        falla(() -> ReglasEntrega.etapa(LLEVAR, Pedido.PAGADO, Pedido.ENTREGADO, Pedido.LISTO, null));
        falla(() -> ReglasEntrega.etapa(LLEVAR, Pedido.ANULADO, Pedido.EN_PREPARACION, Pedido.LISTO, null));
        falla(() -> ReglasEntrega.etapa(LLEVAR, Pedido.ABIERTO, Pedido.EN_PREPARACION, "VOLANDO", null));
    }

    @Test
    void alCobrarSeEntregaSiYaEstabaListoOEnCamino() {
        assertThat(ReglasEntrega.seEntregaAlCobrar(Pedido.LISTO)).isTrue();
        assertThat(ReglasEntrega.seEntregaAlCobrar(Pedido.EN_CAMINO)).isTrue();
        assertThat(ReglasEntrega.seEntregaAlCobrar(Pedido.EN_PREPARACION)).isFalse();
        assertThat(ReglasEntrega.seEntregaAlCobrar(null)).isFalse();
    }

    // -------------------------------------------------------------- etiqueta

    @Test
    void laEtiquetaDiceMesaOTipoYNumero() {
        assertThat(ReglasEntrega.etiqueta(Pedido.MESA, null, "Mesa 4")).isEqualTo("Mesa 4");
        assertThat(ReglasEntrega.etiqueta(Pedido.MESA, null, null)).isEqualTo("—");
        assertThat(ReglasEntrega.etiqueta(LLEVAR, 12, null)).isEqualTo("Para llevar N.° 12");
        assertThat(ReglasEntrega.etiqueta(DELIVERY, 3, null)).isEqualTo("Delivery N.° 3");
    }
}
