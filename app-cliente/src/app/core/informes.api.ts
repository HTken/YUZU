import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { etiquetaMetodo } from './caja.api';
import { API_URL } from './config';

/** Lo vendido en un día de Lima. La fecha va como AAAA-MM-DD. */
export interface VentaDia {
  fecha: string;
  ventas: number;
  total: number;
}

export interface MetodoPagoInforme {
  metodo: string;
  /** En cuántas cuentas se usó. Una cuenta pagada con dos métodos cuenta en los dos. */
  cuentas: number;
  total: number;
}

export interface ProductoVendido {
  productoId: number;
  nombre: string;
  categoria: string;
  cantidad: number;
  importe: number;
}

export interface InformeVentas {
  desde: string;
  hasta: string;
  dias: number;
  /** Cuentas cobradas. */
  ventas: number;
  /** Lo cobrado, ya con descuentos y sin propinas. */
  total: number;
  ticketPromedio: number;
  /** Lo descontado en esas ventas. total + descuentos = lo que suman los productos vendidos. */
  descuentos: number;
  /** Las propinas: van aparte, no son venta. */
  propinas: number;
  /** Cuentas anuladas sin cobrarse. */
  cuentasAnuladas: number;
  /** Ventas que se cobraron y luego se anularon. No suman en el total. */
  ventasAnuladas: number;
  porDia: VentaDia[];
  porMetodo: MetodoPagoInforme[];
  productos: ProductoVendido[];
  /** En el informe de todas las sucursales (Mejora 12), lo de cada una; vacío en el de una sola. */
  porSucursal: VentasSucursal[];
}

/** Lo vendido por una sucursal en el informe de todas. parte: % del total vendido del grupo. */
export interface VentasSucursal {
  restauranteId: number;
  nombre: string;
  ventas: number;
  total: number;
  ticketPromedio: number;
  descuentos: number;
  propinas: number;
  parte: number;
}

export interface InsumoPeriodo {
  insumoId: number;
  nombre: string;
  unidad: string;
  /** Lo que descontaron las ventas. */
  consumo: number;
  merma: number;
  entradas: number;
  /** Lo que costaron las entradas que tienen costo. */
  compras: number;
  /** Lo que se vendió sin que el stock registrado alcanzara. */
  faltante: number;
}

export interface InformeInsumos {
  desde: string;
  hasta: string;
  compras: number;
  insumosConFaltante: number;
  insumos: InsumoPeriodo[];
  /** En el informe de todas las sucursales, cuáles se sumaron (por nombre y unidad); vacío en el de una sola. */
  sucursales: string[];
}

export type CriterioProductos = 'CANTIDAD' | 'IMPORTE';

/** Los productos ordenados de mayor a menor por lo que se pide; a igualdad, por lo otro y luego por nombre. */
export function ordenarProductos(lista: ProductoVendido[], criterio: CriterioProductos): ProductoVendido[] {
  const principal = (p: ProductoVendido): number => (criterio === 'CANTIDAD' ? p.cantidad : p.importe);
  const otro = (p: ProductoVendido): number => (criterio === 'CANTIDAD' ? p.importe : p.cantidad);
  return [...lista].sort(
    (a, b) =>
      principal(b) - principal(a) || otro(b) - otro(a) || a.nombre.localeCompare(b.nombre, 'es', { sensitivity: 'base' }),
  );
}

/** Un monto en soles con separador de miles, por ejemplo "S/ 1,927.00". Es para cifras grandes que se leen de un vistazo. */
export function dinero(monto: number): string {
  return `S/ ${monto.toLocaleString('es-PE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

/** Ancho de una barra (0 a 100) respecto de la más larga. Lo que no es cero siempre se alcanza a ver. */
export function anchoBarra(valor: number, maximo: number): number {
  if (!(valor > 0) || !(maximo > 0)) {
    return 0;
  }
  return Math.round(Math.max(2, Math.min(100, (valor / maximo) * 100)) * 10) / 10;
}

/** "62 %" de un total; "menos de 1 %" si es muy poco; vacío si no hay total. */
export function porcentaje(parte: number, total: number): string {
  if (!(total > 0) || !(parte > 0)) {
    return '';
  }
  const valor = (parte / total) * 100;
  return valor < 1 ? 'menos de 1 %' : `${Math.round(valor)} %`;
}

// ------------------------------------------------------------------ exportar a CSV

/** Una celda de CSV: si tiene coma, comillas o salto de línea, va entre comillas (duplicando las que trae). */
function celdaCsv(valor: string | number): string {
  const texto = String(valor);
  return /[",\n]/.test(texto) ? `"${texto.replace(/"/g, '""')}"` : texto;
}

function filaCsv(valores: (string | number)[]): string {
  return valores.map(celdaCsv).join(',') + '\r\n';
}

/** Ventas por día, métodos de pago y productos del periodo, en un solo archivo por bloques. */
export function csvVentas(informe: InformeVentas): string {
  let csv = filaCsv(['Informe de ventas', `${informe.desde} a ${informe.hasta}`]);
  csv += filaCsv(['Ventas (cuentas cobradas)', informe.ventas]);
  csv += filaCsv(['Total vendido', informe.total.toFixed(2)]);
  csv += filaCsv(['Venta promedio por cuenta', informe.ticketPromedio.toFixed(2)]);
  csv += filaCsv(['Descuentos dados', informe.descuentos.toFixed(2)]);
  csv += filaCsv(['Propinas (aparte de las ventas)', informe.propinas.toFixed(2)]);
  csv += filaCsv(['Cuentas anuladas sin cobrarse', informe.cuentasAnuladas]);
  csv += filaCsv(['Ventas cobradas y luego anuladas', informe.ventasAnuladas]);

  const sucursales = informe.porSucursal ?? [];
  if (sucursales.length > 0) {
    csv += filaCsv([]);
    csv += filaCsv(['Por sucursal']);
    csv += filaCsv(['Sucursal', 'Ventas', 'Total', 'Venta promedio', 'Descuentos', 'Propinas', 'Parte del total (%)']);
    for (const s of sucursales) {
      csv += filaCsv([
        s.nombre,
        s.ventas,
        s.total.toFixed(2),
        s.ticketPromedio.toFixed(2),
        s.descuentos.toFixed(2),
        s.propinas.toFixed(2),
        s.parte.toFixed(1),
      ]);
    }
  }

  csv += filaCsv([]);
  csv += filaCsv(['Ventas por día']);
  csv += filaCsv(['Día', 'Ventas', 'Total']);
  for (const d of informe.porDia) {
    csv += filaCsv([d.fecha, d.ventas, d.total.toFixed(2)]);
  }

  csv += filaCsv([]);
  csv += filaCsv(['Cómo pagaron']);
  csv += filaCsv(['Método', 'Cuentas', 'Total']);
  for (const m of informe.porMetodo) {
    csv += filaCsv([etiquetaMetodo(m.metodo), m.cuentas, m.total.toFixed(2)]);
  }

  csv += filaCsv([]);
  csv += filaCsv(['Productos vendidos (importe sin descuentos)']);
  csv += filaCsv(['Producto', 'Categoría', 'Unidades', 'Importe']);
  for (const p of ordenarProductos(informe.productos, 'CANTIDAD')) {
    csv += filaCsv([p.nombre, p.categoria, p.cantidad, p.importe.toFixed(2)]);
  }

  return csv;
}

export function csvInsumos(informe: InformeInsumos): string {
  let csv = filaCsv(['Informe de insumos', `${informe.desde} a ${informe.hasta}`]);
  csv += filaCsv(['Compras de insumos', informe.compras.toFixed(2)]);
  csv += filaCsv(['Insumos con faltante', informe.insumosConFaltante]);

  csv += filaCsv([]);
  csv += filaCsv(['Insumo', 'Unidad', 'Consumo por ventas', 'Mermas', 'Entradas', 'Compras', 'Faltante']);
  for (const i of informe.insumos) {
    csv += filaCsv([i.nombre, i.unidad, i.consumo, i.merma, i.entradas, i.compras.toFixed(2), i.faltante]);
  }

  return csv;
}

/** Descarga un archivo de texto en el navegador. El BOM al inicio es para que Excel detecte bien los
 *  acentos y la "ñ" al abrirlo (sin él, los muestra mal mientras no se le indique UTF-8 a mano). */
export function descargarCsv(nombreArchivo: string, contenido: string): void {
  const blob = new Blob(['﻿' + contenido], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = nombreArchivo;
  enlace.click();
  URL.revokeObjectURL(url);
}

@Injectable({ providedIn: 'root' })
export class InformesApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/informes`;

  /** todas: el informe de todas las sucursales juntas (solo el dueño). */
  ventas(desde: string, hasta: string, todas = false): Observable<InformeVentas> {
    const params: Record<string, string> = todas ? { desde, hasta, sucursales: 'todas' } : { desde, hasta };
    return this.http.get<InformeVentas>(`${this.url}/ventas`, { params });
  }

  insumos(desde: string, hasta: string, todas = false): Observable<InformeInsumos> {
    const params: Record<string, string> = todas ? { desde, hasta, sucursales: 'todas' } : { desde, hasta };
    return this.http.get<InformeInsumos>(`${this.url}/insumos`, { params });
  }
}
