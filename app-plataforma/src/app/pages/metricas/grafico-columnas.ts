import { Component, DestroyRef, ElementRef, computed, inject, input, signal } from '@angular/core';

import { escala, mesConAnio } from '../../core/metricas';
import {
  EJE_X,
  MARGEN_ARRIBA,
  altoGrafico,
  etiquetasMeses,
  margenIzquierdo,
  moverConTeclado,
  observarAncho,
  posicionDetalle,
  rutaBarra,
} from './graficos';

export interface SerieMeses {
  nombre: string;
  /** El nombre cuando el valor es 1 ("1 alta" en vez de "1 altas"). */
  nombreUno?: string;
  valores: number[];
  color: string;
}

/**
 * Columnas por mes. Con `abajo`, la segunda serie va hacia abajo de la línea base (altas arriba, bajas abajo). Al
 * pasar el mouse (o con las flechas del teclado) se ve el detalle del mes.
 */
@Component({
  selector: 'app-grafico-columnas',
  templateUrl: './grafico-columnas.html',
  styleUrls: ['./graficos.css'],
})
export class GraficoColumnas {
  readonly titulo = input.required<string>();
  readonly meses = input.required<string[]>();
  readonly arriba = input.required<SerieMeses>();
  readonly abajo = input<SerieMeses | null>(null);
  /** Para el detalle (con céntimos) y para el eje y las etiquetas (redondo). */
  readonly formato = input<(n: number) => string>((n) => String(n));
  readonly formatoEje = input<(n: number) => string>((n) => String(n));
  readonly pasoMinimo = input(1);
  /** Líneas de más en el detalle de cada mes (por ejemplo, "3 pagos"). */
  readonly detalle = input<((i: number) => string[]) | null>(null);

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly ancho = signal(0);
  protected readonly foco = signal<number | null>(null);
  protected readonly mesConAnio = mesConAnio;

  constructor() {
    observarAncho(this.host, this.ancho, inject(DestroyRef));
  }

  protected readonly geo = computed(() => {
    const ancho = this.ancho();
    const meses = this.meses();
    const n = meses.length;
    const arriba = this.arriba().valores;
    const abajo = this.abajo()?.valores ?? null;
    const maxArriba = Math.max(0, ...arriba);
    const maxAbajo = abajo ? Math.max(0, ...abajo) : 0;
    const { paso } = escala(maxArriba + maxAbajo, 4, this.pasoMinimo());
    const topeArriba = Math.max(paso, Math.ceil(maxArriba / paso - 1e-9) * paso);
    const topeAbajo = abajo ? Math.max(paso, Math.ceil(maxAbajo / paso - 1e-9) * paso) : 0;
    const valoresEje: number[] = [];
    for (let v = -topeAbajo; v <= topeArriba + paso / 1000; v += paso) {
      valoresEje.push(Math.round(v * 100) / 100);
    }
    const fEje = this.formatoEje();
    const textosEje = valoresEje.map((v) => fEje(Math.abs(v)));
    const izq = margenIzquierdo(textosEje);
    const der = 10;
    const alto = altoGrafico(ancho);
    const util = Math.max(10, ancho - izq - der);
    const banda = util / Math.max(n, 1);
    const grosor = Math.min(24, Math.max(2, banda * 0.62));
    const y = (v: number) => MARGEN_ARRIBA + ((topeArriba - v) / (topeArriba + topeAbajo)) * alto;
    const base = y(0);
    const centro = (i: number) => izq + banda * (i + 0.5);

    const columnas = meses.map((mes, i) => ({
      i,
      mes,
      x: centro(i),
      banda: { x: izq + banda * i, ancho: banda },
      arriba: rutaBarra(centro(i), grosor, base, y(arriba[i] ?? 0)),
      abajo: abajo ? rutaBarra(centro(i), grosor, base, y(-(abajo[i] ?? 0))) : '',
    }));

    // Etiquetas solo en la última columna y en la más alta (una sola serie), si no chocan.
    const etiquetas: { x: number; y: number; texto: string }[] = [];
    if (!abajo && n > 0) {
      const ultimo = n - 1;
      const mayor = arriba.indexOf(maxArriba);
      const indices = [ultimo];
      const textoMayor = fEje(maxArriba);
      if (maxArriba > 0 && mayor !== ultimo && Math.abs(centro(mayor) - centro(ultimo)) > textoMayor.length * 7.5 + 8) {
        indices.unshift(mayor);
      }
      for (const i of indices) {
        if ((arriba[i] ?? 0) > 0) {
          etiquetas.push({ x: centro(i), y: y(arriba[i]) - 7, texto: fEje(arriba[i]) });
        }
      }
    }

    return {
      ancho,
      altoTotal: MARGEN_ARRIBA + alto + EJE_X,
      izq,
      der: ancho - der,
      arribaY: MARGEN_ARRIBA,
      abajoY: MARGEN_ARRIBA + alto,
      base,
      eje: valoresEje.map((v, k) => ({ y: y(v), texto: textosEje[k], cero: v === 0 })),
      columnas,
      etiquetas,
      meses: etiquetasMeses(meses, centro, util),
      ejeMesesY: MARGEN_ARRIBA + alto + 18,
    };
  });

  protected readonly cuadro = computed(() => {
    const i = this.foco();
    const g = this.geo();
    if (i === null || i >= this.meses().length) {
      return null;
    }
    const fila = (s: SerieMeses) => {
      const v = s.valores[i] ?? 0;
      return { color: s.color, nombre: v === 1 && s.nombreUno ? s.nombreUno : s.nombre, valor: this.formato()(v) };
    };
    const filas = [fila(this.arriba())];
    const abajo = this.abajo();
    if (abajo) {
      filas.push(fila(abajo));
    }
    return {
      titulo: mesConAnio(this.meses()[i]),
      filas,
      extra: this.detalle()?.(i) ?? [],
      left: posicionDetalle(g.columnas[i].x, g.ancho),
    };
  });

  protected teclado(evento: KeyboardEvent): void {
    const nuevo = moverConTeclado(evento, this.foco(), this.meses().length);
    if (nuevo !== undefined) {
      evento.preventDefault();
      this.foco.set(nuevo);
    }
  }
}
