import { Component, computed, signal } from '@angular/core';

import { PATRON_MONTO, aNumero, soles } from '../../../core/formato';
import { hoyLima } from '../../../core/periodo';

const DIAS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
const DIAS_LARGOS = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo'];
const SEMANA = [0, 1, 2, 3, 4];
const FINDE = [5, 6];

/** El precio que hay que guardar: preciosDia = null es "el mismo todos los días". */
export interface PrecioPorGuardar {
  precio: number;
  preciosDia: number[] | null;
}

function valido(texto: string): number | null {
  const limpio = texto.trim();
  return PATRON_MONTO.test(limpio) && aNumero(limpio) > 0 ? aNumero(limpio) : null;
}

/** En las casillas de cada día el precio va corto (32, 36.5) para que entre; lo que no es un número queda igual. */
function corto(texto: string): string {
  const numero = valido(texto);
  return numero === null ? texto : String(numero);
}

/** "Precio de venta": el mismo todos los días o uno según el día (lunes a viernes y fin de semana, o día por día). */
@Component({
  selector: 'app-precio-dias',
  templateUrl: './precio-dias.html',
  styleUrl: './precio-dias.css',
})
export class PrecioDias {
  protected readonly dias = DIAS;
  protected readonly indices = [0, 1, 2, 3, 4, 5, 6];

  protected readonly modo = signal<'IGUAL' | 'DIA'>('IGUAL');
  protected readonly vista = signal<'FINDE' | 'CADA'>('FINDE');
  protected readonly unico = signal('');
  protected readonly semana = signal<string[]>(Array<string>(7).fill(''));
  protected readonly error = signal('');

  /** Los precios escritos que valen (sin repetir), para calcular el margen. */
  readonly validos = computed<number[]>(() => {
    const textos = this.modo() === 'IGUAL' ? [this.unico()] : this.semana();
    return [...new Set(textos.map(valido).filter((n): n is number => n !== null))];
  });

  /** 0 = lunes. */
  private readonly hoy = (() => {
    const [anio, mes, dia] = hoyLima().split('-').map(Number);
    return (new Date(anio, mes - 1, dia).getDay() + 6) % 7;
  })();

  protected readonly textoHoy = computed(() => {
    const precio = valido(this.semana()[this.hoy]);
    return precio === null ? '' : `Hoy es ${DIAS_LARGOS[this.hoy]}: se cobra ${soles(precio)}.`;
  });

  /** Se llama al abrir la ventana. */
  abrir(precio: number | null, preciosDia: number[] | null | undefined): void {
    const texto = precio === null ? '' : precio.toFixed(2);
    this.error.set('');
    this.modo.set(preciosDia ? 'DIA' : 'IGUAL');
    this.unico.set(preciosDia ? preciosDia[0].toFixed(2) : texto);
    this.semana.set(preciosDia ? preciosDia.map(String) : Array<string>(7).fill(precio === null ? '' : String(precio)));
    const parejo = !preciosDia || [SEMANA, FINDE].every((g) => new Set(g.map((i) => preciosDia[i])).size === 1);
    this.vista.set(parejo ? 'FINDE' : 'CADA');
  }

  /** null = falta algo (ya se muestra el mensaje). */
  paraGuardar(): PrecioPorGuardar | null {
    if (this.modo() === 'IGUAL') {
      const precio = valido(this.unico());
      if (precio === null) {
        this.error.set('Escribe un precio mayor que cero, con hasta 2 decimales.');
        return null;
      }
      return { precio, preciosDia: null };
    }
    const precios = this.semana().map(valido);
    const falta = precios.indexOf(null);
    if (falta >= 0) {
      this.error.set(`Revisa el precio del ${DIAS_LARGOS[falta]}: mayor que cero, con hasta 2 decimales.`);
      return null;
    }
    return { precio: precios[0]!, preciosDia: precios as number[] };
  }

  protected cambiarModo(modo: 'IGUAL' | 'DIA'): void {
    if (modo === this.modo()) {
      return;
    }
    // Lo ya escrito no se pierde: el precio único se copia a los 7 días, y al revés se toma el del lunes.
    if (modo === 'DIA' && this.semana().every((p) => p === this.semana()[0])) {
      this.semana.set(Array<string>(7).fill(corto(this.unico())));
    } else if (modo === 'IGUAL') {
      const lunes = valido(this.semana()[0]);
      this.unico.set(lunes === null ? this.semana()[0] : lunes.toFixed(2));
    }
    this.modo.set(modo);
    this.error.set('');
  }

  protected escribirUnico(texto: string): void {
    this.unico.set(texto);
    // Mientras sea "todos los días", la semana va igual.
    this.semana.set(Array<string>(7).fill(texto));
    this.error.set('');
  }

  protected escribirDia(dia: number, texto: string): void {
    this.semana.update((s) => s.map((p, i) => (i === dia ? texto : p)));
    this.error.set('');
  }

  /** El valor de un grupo de días, o vacío si no todos tienen el mismo. */
  protected deGrupo(grupo: 'semana' | 'finde'): string {
    const indices = grupo === 'semana' ? SEMANA : FINDE;
    const primero = this.semana()[indices[0]];
    return indices.every((i) => this.semana()[i] === primero) ? primero : '';
  }

  protected varios(grupo: 'semana' | 'finde'): boolean {
    const indices = grupo === 'semana' ? SEMANA : FINDE;
    return new Set(indices.map((i) => this.semana()[i])).size > 1;
  }

  protected escribirGrupo(grupo: 'semana' | 'finde', texto: string): void {
    const indices = grupo === 'semana' ? SEMANA : FINDE;
    this.semana.update((s) => s.map((p, i) => (indices.includes(i) ? texto : p)));
    this.error.set('');
  }

  /** Copia el primer precio escrito (normalmente el del lunes) a todos los días. */
  protected aplicarATodos(): void {
    const primero = this.semana().find((p) => p.trim() !== '') ?? '';
    this.semana.set(Array<string>(7).fill(primero));
    this.error.set('');
  }
}
