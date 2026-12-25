import { Observable } from 'rxjs';

import { InformesApi } from '../../core/informes.api';
import { Hoja } from './hoja';
import {
  hojaAnuladas,
  hojaCanales,
  hojaCierres,
  hojaDescuentos,
  hojaInsumos,
  hojaKardex,
  hojaMargen,
  hojaMozos,
  hojaPagos,
  hojaProductos,
  hojaPropinas,
  hojaVentasPorDia,
} from './hojas';

export type Categoria = 'ventas' | 'productos' | 'insumos' | 'caja';

export const CATEGORIAS: { id: Categoria; titulo: string; detalle: string }[] = [
  { id: 'ventas', titulo: 'Ventas', detalle: 'Cuánto, cómo y en qué canales se vendió' },
  { id: 'productos', titulo: 'Productos', detalle: 'Qué platos se vendieron más y qué margen dejaron' },
  { id: 'insumos', titulo: 'Insumos y stock', detalle: 'Consumo de recetas e inventario' },
  { id: 'caja', titulo: 'Caja y equipo', detalle: 'Turnos, cierres y atención de mozos' },
];

export interface Reporte {
  id: string;
  categoria: Categoria;
  titulo: string;
  detalle: string;
  /** Otras palabras con las que alguien lo buscaría. */
  claves: string;
  /** Trazos del icono (24 x 24). */
  icono: string;
  /** Formas de ordenar o agrupar, si tiene. La primera es la de entrada. */
  opciones?: { valor: string; etiqueta: string }[];
  pedir: (api: InformesApi, desde: string, hasta: string, todas: boolean) => Observable<unknown>;
  armar: (datos: unknown, opcion: string) => Hoja;
}

/** Ata el tipo de los datos entre pedirlos y armarlos; la pantalla los trata como desconocidos. */
function reporte<D>(
  r: Omit<Reporte, 'pedir' | 'armar'> & {
    pedir: (api: InformesApi, desde: string, hasta: string, todas: boolean) => Observable<D>;
    armar: (datos: D, opcion: string) => Hoja;
  },
): Reporte {
  return r as Reporte;
}

export const REPORTES: Reporte[] = [
  reporte({
    id: 'ventas-por-dia', categoria: 'ventas', titulo: 'Ventas por día', detalle: 'Detalle diario y barras comparativas',
    claves: 'horario calendario sucursal', icono: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
    pedir: (api, d, h, t) => api.ventas(d, h, t), armar: hojaVentasPorDia,
  }),
  reporte({
    id: 'formas-de-pago', categoria: 'ventas', titulo: 'Formas de pago', detalle: 'Efectivo, tarjeta, Yape y Plin',
    claves: 'metodo cobro', icono: 'M3 6h18v12H3zM3 10h18M7 15h3',
    pedir: (api, d, h, t) => api.ventas(d, h, t), armar: hojaPagos,
  }),
  reporte({
    id: 'propinas', categoria: 'ventas', titulo: 'Propinas', detalle: 'Propinas por mozo y forma de pago',
    claves: 'mozos servicio', icono: 'M12 13s-5-2.8-5-6a2.6 2.6 0 0 1 5-1.2A2.6 2.6 0 0 1 17 7c0 3.2-5 6-5 6zM4 16l4 4h9l3-3',
    pedir: (api, d, h, t) => api.cuentas(d, h, t), armar: hojaPropinas,
  }),
  reporte({
    id: 'descuentos', categoria: 'ventas', titulo: 'Descuentos y cortesías', detalle: 'Rebajas aplicadas y cuentas sin costo',
    claves: 'promociones gratis', icono: 'M19 5L5 19M7.5 9a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM16.5 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4z',
    pedir: (api, d, h, t) => api.descuentos(d, h, t), armar: hojaDescuentos,
  }),
  reporte({
    id: 'anuladas', categoria: 'ventas', titulo: 'Cuentas anuladas', detalle: 'Historial, usuario y motivo de anulación',
    claves: 'eliminadas canceladas', icono: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM15 9l-6 6M9 9l6 6',
    pedir: (api, d, h, t) => api.anuladas(d, h, t), armar: hojaAnuladas,
  }),
  reporte({
    id: 'productos', categoria: 'productos', titulo: 'Productos vendidos', detalle: 'Ranking por cantidad e importe',
    claves: 'mas vendidos platos ranking', icono: 'M6 3v7a2 2 0 0 0 4 0V3M8 10v11M17 3c-2 1-3 4-3 7h3v11',
    opciones: [
      { valor: 'CANTIDAD', etiqueta: 'Por unidades' },
      { valor: 'IMPORTE', etiqueta: 'Por importe' },
    ],
    pedir: (api, d, h, t) => api.ventas(d, h, t), armar: hojaProductos,
  }),
  reporte({
    id: 'margen', categoria: 'productos', titulo: 'Margen y rentabilidad', detalle: 'Costo y ganancia de cada plato',
    claves: 'costo ganancia receta utilidad', icono: 'M3 17l6-6 4 4 8-8M15 7h6v6',
    pedir: (api, d, h, t) => api.margen(d, h, t), armar: hojaMargen,
  }),
  reporte({
    id: 'canales', categoria: 'productos', titulo: 'Por canal de venta', detalle: 'Salón, para llevar y delivery',
    claves: 'mesa llevar delivery', icono: 'M12 21v-9M12 12L6 6M12 12l6-6M6 10V6h4M14 6h4v4',
    pedir: (api, d, h, t) => api.cuentas(d, h, t), armar: hojaCanales,
  }),
  reporte({
    id: 'insumos', categoria: 'insumos', titulo: 'Insumos consumidos', detalle: 'Consumo de recetas, mermas y compras',
    claves: 'recetas stock faltante', icono: 'M3 7l9-4 9 4-9 4zM3 7v10l9 4 9-4V7M12 11v10',
    pedir: (api, d, h, t) => api.insumos(d, h, t), armar: hojaInsumos,
  }),
  reporte({
    id: 'kardex', categoria: 'insumos', titulo: 'Kardex de movimientos', detalle: 'Entradas, salidas y ajustes',
    claves: 'inventario compras mermas', icono: 'M4 8h15l-4-4M20 16H5l4 4',
    pedir: (api, d, h, t) => api.kardex(d, h, t), armar: hojaKardex,
  }),
  reporte({
    id: 'cierres', categoria: 'caja', titulo: 'Cierres de caja', detalle: 'Arqueos, sobrantes y faltantes',
    claves: 'turnos arqueo diferencia efectivo', icono: 'M4 11h16v9H4zM7 11V5h10v6M8 15h2M14 15h2',
    pedir: (api, d, h, t) => api.cierres(d, h, t), armar: hojaCierres,
  }),
  reporte({
    id: 'mozos', categoria: 'caja', titulo: 'Ventas por mozo', detalle: 'Cuentas atendidas y ticket promedio',
    claves: 'usuario rendimiento personal', icono: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21c0-4 4-6 8-6s8 2 8 6',
    pedir: (api, d, h, t) => api.cuentas(d, h, t), armar: hojaMozos,
  }),
];
