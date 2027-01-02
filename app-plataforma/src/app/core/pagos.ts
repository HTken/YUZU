import { fechaHoraLima, formatearFecha } from './formato';
import { PagoConsola } from './plataforma.api';

export const METODOS_PAGO = [
  { valor: 'EFECTIVO', etiqueta: 'Efectivo' },
  { valor: 'TRANSFERENCIA', etiqueta: 'Transferencia' },
  { valor: 'YAPE', etiqueta: 'Yape' },
  { valor: 'PLIN', etiqueta: 'Plin' },
  { valor: 'OTRO', etiqueta: 'Otro' },
];

export function etiquetaMetodoPago(metodo: string): string {
  return METODOS_PAGO.find((m) => m.valor === metodo)?.etiqueta ?? (metodo === 'TARJETA' ? 'Tarjeta' : metodo);
}

export function soles(monto: number): string {
  return `S/ ${monto.toFixed(2)}`;
}

export function meses(n: number): string {
  return `${n} ${n === 1 ? 'mes' : 'meses'}`;
}

/** La fecha de Lima de hoy, "2027-01-02". */
export function hoyLima(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(new Date());
}

/** Igual que el servidor: los meses se cuentan desde el vencimiento o, si ya pasó, desde hoy. */
export function nuevoVencimiento(venceEn: string, mesesPagados: number, desdeDia: string = hoyLima()): string {
  const [anio, mes, dia] = (venceEn > desdeDia ? venceEn : desdeDia).split('-').map(Number);
  // El 31 de enero más un mes es el último día de febrero, no el 3 de marzo.
  const ultimo = new Date(Date.UTC(anio, mes - 1 + mesesPagados + 1, 0)).getUTCDate();
  return new Date(Date.UTC(anio, mes - 1 + mesesPagados, Math.min(dia, ultimo))).toISOString().slice(0, 10);
}

/** El mensaje que se le manda al restaurante por un pago. */
export function constancia(restaurante: string, p: PagoConsola): string {
  const operacion = p.referencia ? ` (operación ${p.referencia})` : '';
  return [
    '*YUZU* · Constancia de pago',
    `Restaurante: ${restaurante}`,
    `Plan: ${p.plan} · ${meses(p.meses)}`,
    `Monto: ${soles(p.monto)}`,
    `Método: ${etiquetaMetodoPago(p.metodo)}${operacion}`,
    `Fecha: ${fechaHoraLima(p.creadoEn)}`,
    `Tu plan vence el ${formatearFecha(p.venceDespues)}.`,
    '',
    '¡Gracias! (Constancia interna: no es un comprobante de pago de SUNAT.)',
  ].join('\n');
}
