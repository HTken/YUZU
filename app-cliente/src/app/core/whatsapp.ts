import { TicketVenta, etiquetaMetodo } from './caja.api';
import { ticketNumero } from './formato';
import { fechaTicket, monto } from './ticket';

/** Enviar por WhatsApp: YUZU escribe el mensaje y lo manda quien tiene la sesión, desde su propio WhatsApp. */

/** "987 654 321" o "+51 987654321" → "51987654321"; null si no parece un número. */
export function numeroWhatsapp(texto: string): string | null {
  const cifras = texto.replace(/[\s()+.-]/g, '');
  if (/^9\d{8}$/.test(cifras)) {
    return `51${cifras}`;
  }
  return /^\d{10,15}$/.test(cifras) ? cifras : null;
}

/** Abre el chat con ese número y el mensaje ya escrito (en la app o en WhatsApp Web). */
export function enlaceWhatsapp(numero: string, mensaje: string): string {
  return `https://wa.me/${numero}?text=${encodeURIComponent(mensaje)}`;
}

const TITULOS: Record<string, string> = {
  BOLETA: 'Boleta',
  FACTURA: 'Factura',
  NOTA_CREDITO: 'Nota de crédito',
};

/** Con más platos que esto el mensaje sería demasiado largo para el enlace. */
const MAXIMO_LINEAS = 30;

/** El documento de una venta escrito como mensaje. */
export function mensajeVenta(t: TicketVenta): string {
  const c = t.comprobante ?? null;
  const lineas = t.lineas
    .slice(0, MAXIMO_LINEAS)
    .map((l) => `${l.cantidad} x ${l.nombre}  S/ ${monto(l.importe)}`);
  if (t.lineas.length > MAXIMO_LINEAS) {
    lineas.push(`… y ${t.lineas.length - MAXIMO_LINEAS} más`);
  }
  const envio = t.costoEnvio ?? 0;
  const esNota = c?.tipo === 'NOTA_CREDITO';
  const pagos = t.pagos.map((p) => `${etiquetaMetodo(p.metodo)} S/ ${monto(p.monto)}`).join(', ');
  const despedida = (t.formato?.mensaje ?? t.negocio.mensajeTicket)?.trim() || '¡Gracias por tu visita!';

  return [
    `*${t.negocio.nombre}*${t.negocio.ruc ? ` (RUC ${t.negocio.ruc})` : ''}`,
    c ? `${TITULOS[c.tipo]} ${c.numero}` : `Nota de venta · Ticket N.° ${ticketNumero(t.ticket)}`,
    fechaTicket(t.cobradoEn),
    t.anulado ? '*ANULADO*' : null,
    c?.anula ? `Anula: ${c.anula}` : null,
    c?.nombre ? `Cliente: ${c.nombre}` : null,
    '',
    ...lineas,
    envio > 0 ? `Envío  S/ ${monto(envio)}` : null,
    t.descuentos > 0 ? `Descuentos  -S/ ${monto(t.descuentos)}` : null,
    `*Total: S/ ${monto(t.total)}*`,
    pagos && !esNota ? `Pago: ${pagos}` : null,
    '',
    // Igual que lo impreso: no se presenta como comprobante válido.
    c ? 'Documento sin validez tributaria (no enviado a SUNAT).' : 'No es un comprobante de pago.',
    esNota ? null : despedida,
  ]
    .filter((linea) => linea !== null)
    .join('\n');
}
