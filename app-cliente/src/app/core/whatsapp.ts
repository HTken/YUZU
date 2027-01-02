import { TicketVenta } from './caja.api';
import { ticketNumero } from './formato';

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

/** El mensaje que acompaña al PDF: corto, porque los detalles van en el archivo. */
export function mensajePdf(t: TicketVenta): string {
  const c = t.comprobante ?? null;
  const documento = c
    ? `${c.tipo === 'FACTURA' ? 'factura' : c.tipo === 'NOTA_CREDITO' ? 'nota de crédito' : 'boleta'} ${c.numero}`
    : `nota de venta N.° ${ticketNumero(t.ticket)}`;
  return [
    `Hola, te envío tu ${documento} de *${t.negocio.nombre}* por S/ ${t.total.toFixed(2)}.`,
    t.anulado ? '*ANULADO*' : null,
    // Igual que lo impreso: no se presenta como comprobante válido.
    c ? '(Documento sin validez tributaria: no se envió a SUNAT.)' : null,
    '¡Gracias por tu visita!',
  ]
    .filter((linea) => linea !== null)
    .join('\n');
}
