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
} from './graficos';
import { SerieMeses } from './grafico-columnas';

/** Una línea por mes (por ejemplo, restaurantes activos al cierre de cada mes), con el detalle al pasar el mouse. */
@Component({
  selector: 'app-grafico-linea',
  templateUrl: './grafico-linea.html',
  styleUrls: ['./graficos.css'],
})
export class GraficoLinea {
  readonly titulo = input.required<string>();
  readonly meses = input.required<string[]>();
  readonly serie = input.required<SerieMeses>();
  readonly formato = input<(n: number) => string>((n) => String(n));
  readonly detalle = input<((i: number) => string[]) | null>(null);

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly ancho = signal(0);
  protected readonly foco = signal<number | null>(null);

  constructor() {
    observarAncho(this.host, this.ancho, inject(DestroyRef));
  }

  protected readonly geo = computed(() => {
    const ancho = this.ancho();
    const meses = this.meses();
    const n = meses.length;
    const valores = this.serie().valores;
    const maximo = Math.max(0, ...valores);
    const { paso, tope } = escala(maximo, 4, 1);
    const valoresEje: number[] = [];
    for (let v = 0; v <= tope + paso / 1000; v += paso) {
      valoresEje.push(v);
    }
    const f = this.formato();
    const textosEje = valoresEje.map((v) => f(v));
    const izq = margenIzquierdo(textosEje);
    const der = 14;
    const alto = altoGrafico(ancho);
    const util = Math.max(10, ancho - izq - der);
    const banda = util / Math.max(n, 1);
    const y = (v: number) => MARGEN_ARRIBA + ((tope - v) / tope) * alto;
    const centro = (i: number) => izq + banda * (i + 0.5);
    const puntos = valores.map((v, i) => ({ x: centro(i), y: y(v) }));
    const linea = puntos.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
    const base = y(0);
    const area =
      puntos.length > 0
        ? `${linea} L${puntos[puntos.length - 1].x.toFixed(1)},${base} L${puntos[0].x.toFixed(1)},${base} Z`
        : '';
    const ultimo = puntos[puntos.length - 1] ?? null;
    return {
      ancho,
      altoTotal: MARGEN_ARRIBA + alto + EJE_X,
      izq,
      der: ancho - der,
      arribaY: MARGEN_ARRIBA,
      abajoY: MARGEN_ARRIBA + alto,
      eje: valoresEje.map((v, k) => ({ y: y(v), texto: textosEje[k], cero: v === 0 })),
      linea,
      area,
      puntos,
      ultimo,
      etiquetaUltimo: ultimo ? f(valores[valores.length - 1]) : '',
      bandas: meses.map((mes, i) => ({ i, mes, x: izq + banda * i, ancho: banda })),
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
    return {
      titulo: mesConAnio(this.meses()[i]),
      color: this.serie().color,
      nombre: this.serie().nombre,
      valor: this.formato()(this.serie().valores[i] ?? 0),
      extra: this.detalle()?.(i) ?? [],
      punto: g.puntos[i],
      left: posicionDetalle(g.puntos[i].x, g.ancho),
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
