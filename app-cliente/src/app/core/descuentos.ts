import { TipoDescuento } from './pedidos.api';
import { centavos, soles } from './formato';

/**
 * Cuentas de descuentos y propinas que se hacen en la pantalla, para mostrar el resultado antes de guardar.
 * Son las mismas que hace el servidor (CalculosPedido), que es quien manda: lo que se cobra lo calcula él.
 */

/** Porcentajes rápidos al dar un descuento. 100 % es una cortesía. */
export const PORCENTAJES_DESCUENTO = [5, 10, 15, 20, 50, 100];

/** Motivos que se repiten; tocar uno lo escribe en el campo (se puede cambiar). */
export const MOTIVOS_DESCUENTO = ['Cliente frecuente', 'Cortesía de la casa', 'Demora en el pedido', 'Promoción'];

/** Los botones de propina al cobrar. */
export const PORCENTAJES_PROPINA = [5, 10, 15];

/**
 * Cuánto se descuenta de una base con esa regla, en soles. El porcentaje se redondea al céntimo y un monto mayor
 * que la base se recorta a la base: nunca deja nada en negativo.
 */
export function montoDescuento(base: number, tipo: TipoDescuento | null, valor: number | null): number {
  if (!tipo || valor === null || !(valor > 0) || !(base > 0)) {
    return 0;
  }
  const baseCent = centavos(base);
  const cent = tipo === 'PORCENTAJE' ? Math.round((baseCent * valor) / 100) : centavos(valor);
  return Math.min(cent, baseCent) / 100;
}

/** "10 %" o "S/ 5.00", para decir qué descuento se dio. */
export function textoDescuento(tipo: TipoDescuento | null, valor: number | null): string {
  if (!tipo || valor === null) {
    return '';
  }
  return tipo === 'PORCENTAJE' ? `${Number(valor.toFixed(2))} %` : soles(valor);
}

/** Propina de un porcentaje del total, redondeada al céntimo. */
export function propinaPorcentaje(total: number, porcentaje: number): number {
  if (!(total > 0) || !(porcentaje > 0)) {
    return 0;
  }
  return Math.round((centavos(total) * porcentaje) / 100) / 100;
}
