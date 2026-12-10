import { centavos } from './formato';
import { ItemPedido, Pedido } from './pedidos.api';

/**
 * Cuentas para dividir una cuenta: en partes iguales, o lo que paga una persona por sus platos. Son las mismas que hace
 * el servidor (ReglasDivision y CalculosPedido), que es quien manda: si algo no cuadra, el cobro avisa.
 */

/** Cuántas personas como máximo al dividir en partes iguales (cada una es un pago). */
export const MAX_PERSONAS = 20;

/**
 * Divide un total en n partes iguales al céntimo. Si no sale exacto, los céntimos que sobran van a las primeras
 * partes: S/ 100 entre 3 = 33.34 + 33.33 + 33.33.
 */
export function partesIguales(total: number, n: number): number[] {
  const personas = Math.max(1, Math.floor(n));
  const cent = centavos(total);
  const base = Math.floor(cent / personas);
  const sobran = cent - base * personas;
  return Array.from({ length: personas }, (_, i) => (base + (i < sobran ? 1 : 0)) / 100);
}

/** Lo que paga una persona por los platos elegidos. */
export interface TotalesParte {
  subtotal: number;
  descuentos: number;
  total: number;
}

/** Descuento de una línea en centavos, con la misma regla que el servidor: nunca más que el importe. */
function descuentoCent(importeCent: number, tipo: string | null, valorCent: number): number {
  if (!tipo || valorCent <= 0 || importeCent <= 0) {
    return 0;
  }
  const cent = tipo === 'PORCENTAJE' ? Math.round((importeCent * valorCent) / 100 / 100) : valorCent;
  return Math.min(cent, importeCent);
}

/**
 * Lo que cuesta la parte elegida (unidades por id de plato), con sus descuentos: el de cada plato (uno en soles se
 * reparte en proporción a las unidades) y, si la cuenta tiene un descuento en porcentaje, ese mismo porcentaje.
 */
export function totalesParte(pedido: Pedido, elegidas: Map<number, number>): TotalesParte {
  let subtotal = 0;
  let descuentos = 0;
  for (const item of pedido.items) {
    const unidades = elegidas.get(item.id) ?? 0;
    if (unidades <= 0 || item.estado === 'ANULADO') {
      continue;
    }
    const importe = centavos(item.precioUnitario) * unidades;
    subtotal += importe;
    descuentos += descuentoCent(importe, item.descuentoTipo, valorDeLaParte(item, unidades));
  }
  const base = subtotal - descuentos;
  const deCuenta =
    pedido.descuentoTipo === 'PORCENTAJE'
      ? descuentoCent(base, 'PORCENTAJE', centavos(pedido.descuentoValor ?? 0))
      : 0;
  return { subtotal: subtotal / 100, descuentos: (descuentos + deCuenta) / 100, total: (base - deCuenta) / 100 };
}

/** El valor del descuento de un plato para esas unidades, en centavos (o en centésimas de % si es porcentaje). */
function valorDeLaParte(item: ItemPedido, unidades: number): number {
  const valor = centavos(item.descuentoValor ?? 0);
  if (item.descuentoTipo === 'MONTO' && unidades < item.cantidad) {
    return Math.round((valor * unidades) / item.cantidad);
  }
  return valor;
}
