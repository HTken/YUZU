import { centavos } from './formato';
import { ProgramaPuntos } from './clientes.api';

/**
 * Reglas y cuentas de clientes y puntos que se hacen en la pantalla, para avisar antes de enviar. Son las mismas que
 * revisa el servidor (ReglasCliente y CalculosPuntos), que es quien manda.
 */

/** DNI peruano: exactamente 8 números (los espacios no cuentan). */
export function dniValido(texto: string): boolean {
  return /^\d{8}$/.test(texto.replace(/\s+/g, ''));
}

/** Celular peruano: 9 números que empiezan con 9 (se ignoran espacios, guiones y el +51). Vacío también vale. */
export function celularValido(texto: string): boolean {
  const limpio = texto.replace(/[\s-]+/g, '').replace(/^\+51/, '');
  return limpio === '' || /^9\d{8}$/.test(limpio);
}

/** Vacío o algo con forma de correo. */
export function correoValido(texto: string): boolean {
  const limpio = texto.trim();
  return limpio === '' || /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(limpio);
}

const ZONA = 'America/Lima';

/** El mes (1 a 12) y el día de hoy en Lima. */
function hoyEnLima(ahora: Date): { mes: number; dia: number } {
  const partes = new Intl.DateTimeFormat('en-CA', { timeZone: ZONA, month: 'numeric', day: 'numeric' }).formatToParts(
    ahora,
  );
  const valor = (tipo: string): number => Number(partes.find((p) => p.type === tipo)?.value ?? 0);
  return { mes: valor('month'), dia: valor('day') };
}

/** Si el cumpleaños (1990-05-21) cae en el mes de hoy (en Lima). */
export function cumpleEsteMes(cumpleanos: string | null, ahora: Date = new Date()): boolean {
  if (!cumpleanos) {
    return false;
  }
  const mes = Number(cumpleanos.slice(5, 7));
  return mes === hoyEnLima(ahora).mes;
}

/** Si el cumpleaños es hoy (en Lima). */
export function cumpleHoy(cumpleanos: string | null, ahora: Date = new Date()): boolean {
  if (!cumpleanos) {
    return false;
  }
  const hoy = hoyEnLima(ahora);
  return Number(cumpleanos.slice(5, 7)) === hoy.mes && Number(cumpleanos.slice(8, 10)) === hoy.dia;
}

/** "21/05" para mostrar un cumpleaños sin el año. */
export function textoCumple(cumpleanos: string | null): string {
  return cumpleanos ? `${cumpleanos.slice(8, 10)}/${cumpleanos.slice(5, 7)}` : '';
}

/** Puntos que da un pago: 1 por cada tramo completo de "soles por punto". */
export function puntosGanados(pagado: number, programa: ProgramaPuntos | null): number {
  if (!programa || !programa.activo || !(pagado > 0) || !(programa.solesPorPunto > 0)) {
    return 0;
  }
  return Math.floor(centavos(pagado) / centavos(programa.solesPorPunto));
}

/** Cuántos soles descuentan esos puntos. */
export function montoCanje(puntos: number, programa: ProgramaPuntos | null): number {
  if (!programa || !(puntos > 0)) {
    return 0;
  }
  return (centavos(programa.valorPunto) * Math.floor(puntos)) / 100;
}

/** Lo más que se puede canjear: lo que tiene el cliente, sin que el descuento pase del total. */
export function maximoCanjeable(saldo: number, total: number, programa: ProgramaPuntos | null): number {
  if (!programa || !programa.activo || saldo <= 0 || !(total > 0) || !(programa.valorPunto > 0)) {
    return 0;
  }
  return Math.min(saldo, Math.floor(centavos(total) / centavos(programa.valorPunto)));
}

/** Cómo se llama cada tipo de movimiento de puntos en pantalla. */
export function etiquetaMovimiento(tipo: string): string {
  switch (tipo) {
    case 'GANADOS':
      return 'Ganó';
    case 'CANJEADOS':
      return 'Canjeó';
    case 'AJUSTE':
      return 'Ajuste';
    case 'ANULACION':
      return 'Venta anulada';
    default:
      return tipo;
  }
}
