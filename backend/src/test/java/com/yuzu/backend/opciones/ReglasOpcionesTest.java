package com.yuzu.backend.opciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.opciones.ReglasOpciones.Disponible;
import com.yuzu.backend.opciones.ReglasOpciones.Grupo;

class ReglasOpcionesTest {

    private final Grupo tamano = new Grupo("Tamaño", 1, 1,
            List.of(new Disponible(1L, "Personal", dinero("0")), new Disponible(2L, "Fuente", dinero("18"))));
    private final Grupo extras = new Grupo("Extras", 0, 2,
            List.of(new Disponible(3L, "Huevo frito", dinero("2")), new Disponible(4L, "Arroz", dinero("4")),
                    new Disponible(5L, "Queso", dinero("3"))));

    @Test
    void loElegidoSaleEnElOrdenDeLosGruposYSumaAlPrecio() {
        List<OpcionElegida> elegidas = ReglasOpciones.elegir(List.of(tamano, extras), List.of(4L, 2L, 3L));
        assertThat(elegidas).extracting(OpcionElegida::nombre).containsExactly("Fuente", "Huevo frito", "Arroz");
        assertThat(elegidas).extracting(OpcionElegida::grupo).containsExactly("Tamaño", "Extras", "Extras");
        assertThat(ReglasOpciones.precioCon(dinero("32"), elegidas)).isEqualByComparingTo("56");
        assertThat(ReglasOpciones.precioCon(dinero("32"), List.of())).isEqualByComparingTo("32");
    }

    @Test
    void cadaGrupoRespetaSuMinimoYSuMaximo() {
        malo("Elige una opción de «Tamaño»", List.of(3L));
        malo("solo una", List.of(1L, 2L));
        malo("hasta 2", List.of(1L, 3L, 4L, 5L));
        malo("No repitas", List.of(1L, 3L, 3L));
        malo("ya no está disponible", List.of(1L, 99L));
        assertThat(ReglasOpciones.elegir(List.of(tamano, extras), List.of(1L))).hasSize(1);
        assertThat(ReglasOpciones.elegir(List.of(), null)).isEmpty();
    }

    @Test
    void siCasiTodoEstaAgotadoNoSeExigeMasDeLoQueQueda() {
        Grupo pide2 = new Grupo("Cremas", 2, 3, List.of(new Disponible(9L, "Ají", dinero("0"))));
        assertThat(ReglasOpciones.elegir(List.of(pide2), List.of(9L))).hasSize(1);
    }

    @Test
    void losNombresLosPreciosYCuantasSeEligenSeRevisanAlGuardar() {
        assertThat(ReglasOpciones.nombre("  Huevo   frito ", 60, "de cada opción")).isEqualTo("Huevo frito");
        assertThatThrownBy(() -> ReglasOpciones.nombre(" ", 40, "del grupo")).hasMessageContaining("del grupo");
        assertThat(ReglasOpciones.precio(null)).isEqualByComparingTo("0");
        assertThatThrownBy(() -> ReglasOpciones.precio(dinero("-1"))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> ReglasOpciones.precio(dinero("2.555"))).isInstanceOf(ResponseStatusException.class);
        ReglasOpciones.cuantas(0, 3, 2);
        assertThatThrownBy(() -> ReglasOpciones.cuantas(2, 1, 3)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> ReglasOpciones.cuantas(2, 3, 1)).hasMessageContaining("solo tiene 1 opción");
    }

    private void malo(String mensaje, List<Long> ids) {
        assertThatThrownBy(() -> ReglasOpciones.elegir(List.of(tamano, extras), ids))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining(mensaje);
    }

    private static BigDecimal dinero(String valor) {
        return new BigDecimal(valor);
    }
}
