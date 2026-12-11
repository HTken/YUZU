import { DestroyRef, ElementRef, WritableSignal, afterNextRender } from '@angular/core';

import { anioDe, mesCorto } from '../../core/metricas';

/** Piezas comunes de los gráficos de Métricas (SVG dibujado a mano, sin librerías). */

/** Alto del área de dibujo (sin el eje de abajo): más bajo en celular. */
export function altoGrafico(ancho: number): number {
  return ancho < 560 ? 170 : 210;
}

/** Espacio arriba (para las etiquetas sobre las barras) y abajo (los meses, en dos líneas). */
export const MARGEN_ARRIBA = 24;
export const EJE_X = 40;

/** Ancho a la izquierda para los números del eje, según el texto más largo. */
export function margenIzquierdo(textos: string[]): number {
  const largo = Math.max(1, ...textos.map((t) => t.length));
  return Math.round(10 + largo * 7.2);
}

/**
 * Una barra que sale de la línea base `y0` y llega a `y1` (arriba o abajo), con la punta redondeada (4 px) y la base
 * recta. Sin alto, no dibuja nada.
 */
export function rutaBarra(centro: number, ancho: number, y0: number, y1: number): string {
  const alto = Math.abs(y1 - y0);
  if (alto < 0.5) {
    return '';
  }
  const r = Math.min(4, ancho / 2, alto);
  const x0 = centro - ancho / 2;
  const x1 = centro + ancho / 2;
  const d = y1 < y0 ? 1 : -1; // hacia arriba: la curva baja desde la punta
  return (
    `M${x0},${y0} V${y1 + d * r} Q${x0},${y1} ${x0 + r},${y1} ` +
    `H${x1 - r} Q${x1},${y1} ${x1},${y1 + d * r} V${y0} Z`
  );
}

export interface EtiquetaMes {
  x: number;
  mes: string;
  anio: string | null;
}

/**
 * Las etiquetas de los meses que entran sin chocar: siempre el último (el actual) y, hacia atrás, uno de cada tantos.
 * El año va debajo en la primera etiqueta y en cada enero.
 */
export function etiquetasMeses(meses: string[], centro: (i: number) => number, anchoUtil: number): EtiquetaMes[] {
  const n = meses.length;
  const cada = Math.max(1, Math.ceil((n * 38) / Math.max(anchoUtil, 1)));
  const visibles: number[] = [];
  for (let i = n - 1; i >= 0; i -= cada) {
    visibles.unshift(i);
  }
  return visibles.map((i, k) => ({
    x: centro(i),
    mes: mesCorto(meses[i]),
    anio: k === 0 || meses[i].endsWith('-01') ? anioDe(meses[i]) : null,
  }));
}

/** Mide el ancho del elemento y lo actualiza cuando cambia (al girar el celular o cambiar el tamaño de la ventana). */
export function observarAncho(el: ElementRef<HTMLElement>, ancho: WritableSignal<number>, destroy: DestroyRef): void {
  afterNextRender(() => {
    ancho.set(el.nativeElement.clientWidth);
    const obs = new ResizeObserver((entradas) => {
      const w = Math.floor(entradas[0].contentRect.width);
      if (w !== ancho()) {
        ancho.set(w);
      }
    });
    obs.observe(el.nativeElement);
    destroy.onDestroy(() => obs.disconnect());
  });
}

/** Posición del cuadro de detalle: centrado en el mes, sin salirse por los costados. */
export function posicionDetalle(x: number, anchoTotal: number, anchoCuadro = 190): number {
  const mitad = anchoCuadro / 2;
  return Math.min(Math.max(x, mitad + 4), Math.max(mitad + 4, anchoTotal - mitad - 4));
}

/** Las flechas del teclado mueven el mes elegido (para quien no usa el mouse). */
export function moverConTeclado(evento: KeyboardEvent, actual: number | null, n: number): number | null | undefined {
  const i = actual ?? n - 1;
  switch (evento.key) {
    case 'ArrowLeft':
      return Math.max(0, i - 1);
    case 'ArrowRight':
      return Math.min(n - 1, i + 1);
    case 'Home':
      return 0;
    case 'End':
      return n - 1;
    case 'Escape':
      return null;
    default:
      return undefined;
  }
}
