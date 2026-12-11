import { fechaHoraLima } from './formato';
import { Metricas } from './plataforma.api';

/** Ayudas puras para la pantalla Métricas de la consola (Mejora 11). */

const MESES_CORTOS = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'set', 'oct', 'nov', 'dic'];
const MESES_LARGOS = [
  'enero',
  'febrero',
  'marzo',
  'abril',
  'mayo',
  'junio',
  'julio',
  'agosto',
  'setiembre',
  'octubre',
  'noviembre',
  'diciembre',
];

/** "2026-12" → { anio: 2026, mes: 12 }. */
function partes(mes: string): { anio: number; mes: number } {
  const [a, m] = mes.split('-').map(Number);
  return { anio: a, mes: m };
}

/** "2026-12" → "dic". */
export function mesCorto(mes: string): string {
  return MESES_CORTOS[partes(mes).mes - 1] ?? mes;
}

/** "2026-12" → "diciembre". */
export function mesLargo(mes: string): string {
  return MESES_LARGOS[partes(mes).mes - 1] ?? mes;
}

/** "2026-12" → "diciembre de 2026". */
export function mesConAnio(mes: string): string {
  return `${mesLargo(mes)} de ${partes(mes).anio}`;
}

/** "2026-12" → "2026". */
export function anioDe(mes: string): string {
  return String(partes(mes).anio);
}

/** "S/ 1,234.50". */
export function soles(monto: number): string {
  // Espacio que no se parte: "S/" y el número siempre van juntos en la misma línea.
  return `S/\u00a0${monto.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

/** "S/ 1,235" (sin céntimos, para ejes y etiquetas de los gráficos). */
export function solesRedondo(monto: number): string {
  return `S/\u00a0${Math.round(monto).toLocaleString('en-US')}`;
}

/** "1,234". */
export function numero(n: number): string {
  return n.toLocaleString('en-US');
}

/** "12.5 %". */
export function porcentaje(n: number): string {
  return `${n.toLocaleString('en-US', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} %`;
}

/** Cómo se pagó, para mostrar. */
export function textoCanal(canal: string): string {
  switch (canal) {
    case 'AUTOMATICO':
      return 'Cobro automático';
    case 'TARJETA':
      return 'Tarjeta (Mi plan)';
    case 'EFECTIVO':
      return 'Efectivo';
    case 'TRANSFERENCIA':
      return 'Transferencia';
    case 'YAPE':
      return 'Yape';
    case 'PLIN':
      return 'Plin';
    case 'OTRO':
      return 'Otro';
    default:
      return canal;
  }
}

/**
 * Un eje "redondo": el paso (1, 2 o 5 × 10ⁿ; con 2.5 si se aceptan decimales) para que entren unas {@link marcas}
 * divisiones, y el tope (el primer múltiplo del paso que alcanza al valor más alto; nunca 0).
 */
export function escala(maximo: number, marcas = 4, pasoMinimo = 1): { paso: number; tope: number } {
  const bruto = Math.max(maximo, 0) / marcas;
  let paso = pasoMinimo;
  if (bruto > pasoMinimo) {
    const potencia = 10 ** Math.floor(Math.log10(bruto));
    const f = bruto / potencia;
    const nice = f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10;
    paso = Math.max(pasoMinimo, nice * potencia);
  }
  const tope = Math.max(paso, Math.ceil(maximo / paso - 1e-9) * paso);
  return { paso, tope };
}

/** Una celda de CSV: si tiene coma, comillas o salto de línea, va entre comillas. */
function celda(valor: string | number): string {
  const texto = String(valor);
  return /[",\n]/.test(texto) ? `"${texto.replace(/"/g, '""')}"` : texto;
}

function fila(valores: (string | number)[]): string {
  return valores.map(celda).join(',') + '\r\n';
}

/** Todo lo de la pantalla en un CSV, por bloques (resumen, meses, planes, formas de pago). */
export function csvMetricas(m: Metricas): string {
  const r = m.resumen;
  let csv = fila(['Métricas de YUZU', `Al ${fechaHoraLima(m.generadoEn)} (hora de Lima)`]);
  csv += fila(['Ingresos de este mes', r.ingresosMes.toFixed(2)]);
  csv += fila(['Ingresos del mes anterior', r.ingresosMesAnterior.toFixed(2)]);
  csv += fila(['Ingreso mensual recurrente', r.ingresoMensualRecurrente.toFixed(2)]);
  csv += fila(['Restaurantes activos', r.activos]);
  csv += fila(['En gracia', r.enGracia]);
  csv += fila(['En prueba (sin pagos todavía)', r.enPrueba]);
  csv += fila(['Suspendidos', r.suspendidos]);
  csv += fila(['Clientes que pagan', r.clientesQuePagan]);
  csv += fila(['Con cobro automático', r.cobrosAutomaticos]);
  csv += '\r\n';
  csv += fila(['Mes', 'Ingresos', 'Pagos', 'Altas', 'Bajas', 'Recuperados', 'Activos al cierre', 'Tasa de bajas (%)']);
  for (const mes of m.meses) {
    csv += fila([
      mes.mes,
      mes.ingresos.toFixed(2),
      mes.pagos,
      mes.altas,
      mes.bajas,
      mes.recuperados,
      mes.activosAlCierre,
      mes.tasaBajas === null ? '' : mes.tasaBajas.toFixed(1),
    ]);
  }
  csv += '\r\n';
  csv += fila([
    'Plan',
    'Precio mensual',
    'A la venta',
    'Restaurantes activos',
    'Clientes que pagan',
    'Ingreso mensual recurrente',
    'Ingresos del periodo',
  ]);
  for (const p of m.porPlan) {
    csv += fila([
      p.nombre,
      p.precioMensual.toFixed(2),
      p.aLaVenta ? 'Sí' : 'No',
      p.restaurantesActivos,
      p.clientesQuePagan,
      p.ingresoMensualRecurrente.toFixed(2),
      p.ingresosPeriodo.toFixed(2),
    ]);
  }
  csv += '\r\n';
  csv += fila(['Forma de pago', 'Monto', 'Pagos']);
  for (const c of m.porCanal) {
    csv += fila([textoCanal(c.canal), c.monto.toFixed(2), c.pagos]);
  }
  return csv;
}

/** Descarga un texto como archivo. El BOM al inicio es para que Excel lea bien las tildes y la "ñ". */
export function descargarCsv(nombreArchivo: string, contenido: string): void {
  const blob = new Blob(['﻿' + contenido], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = nombreArchivo;
  enlace.click();
  URL.revokeObjectURL(url);
}
