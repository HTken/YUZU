import { CompraResumen, EstadoPago, MetodoProveedor, TipoComprobante } from './compras.api';

export const COMPROBANTES: { valor: TipoComprobante; etiqueta: string }[] = [
  { valor: 'FACTURA', etiqueta: 'Factura' },
  { valor: 'BOLETA', etiqueta: 'Boleta' },
  { valor: 'GUIA', etiqueta: 'Guía de remisión' },
  { valor: 'NINGUNO', etiqueta: 'Sin comprobante' },
];

export const METODOS_PROVEEDOR: { valor: MetodoProveedor; etiqueta: string }[] = [
  { valor: 'EFECTIVO', etiqueta: 'Efectivo' },
  { valor: 'TRANSFERENCIA', etiqueta: 'Transferencia' },
  { valor: 'YAPE', etiqueta: 'Yape' },
  { valor: 'PLIN', etiqueta: 'Plin' },
  { valor: 'TARJETA', etiqueta: 'Tarjeta' },
];

export const ESTADOS_PAGO: { valor: EstadoPago | ''; etiqueta: string }[] = [
  { valor: '', etiqueta: 'Todas las del periodo' },
  { valor: 'POR_PAGAR', etiqueta: 'Por pagar (todas)' },
  { valor: 'VENCIDA', etiqueta: 'Vencidas (todas)' },
  { valor: 'PAGADA', etiqueta: 'Pagadas' },
  { valor: 'ANULADA', etiqueta: 'Anuladas' },
];

export function etiquetaMetodoProveedor(metodo: string): string {
  return METODOS_PROVEEDOR.find((m) => m.valor === metodo)?.etiqueta ?? metodo;
}

/** "Pagada", "Vencida hace 3 días", "Vence hoy", "Vence en 5 días", "Por pagar", "Anulada". */
export function textoEstadoPago(c: CompraResumen): string {
  switch (c.estadoPago) {
    case 'PAGADA':
      return 'Pagada';
    case 'ANULADA':
      return 'Anulada';
    case 'VENCIDA': {
      const dias = Math.abs(c.diasParaVencer ?? 0);
      return dias === 1 ? 'Vencida hace 1 día' : `Vencida hace ${dias} días`;
    }
    default:
      if (c.diasParaVencer === null) {
        return 'Por pagar';
      }
      if (c.diasParaVencer === 0) {
        return 'Vence hoy';
      }
      return c.diasParaVencer === 1 ? 'Vence mañana' : `Vence en ${c.diasParaVencer} días`;
  }
}

/** "11/12/2026" a partir de "2026-12-11". */
export function fechaCompra(fecha: string | null): string {
  if (!fecha) {
    return '';
  }
  const [anio, mes, dia] = fecha.split('-');
  return `${dia}/${mes}/${anio}`;
}

/** Lo que costó cada unidad: S/ 8.55 (o con más decimales si es muy poco, como S/ 0.035 por gramo). */
export function precioUnitario(valor: number): string {
  const decimales = valor > 0 && valor < 0.1 ? 4 : 2;
  return `S/ ${valor.toFixed(decimales)}`;
}
