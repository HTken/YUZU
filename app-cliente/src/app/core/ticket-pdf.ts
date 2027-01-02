import { TicketVenta } from './caja.api';
import { ticketNumero } from './formato';
import { ImagenPdf, LineaPdf, TextoPdf, crearPdf } from './pdf';
import { construirTicketHtml } from './ticket';

/**
 * El ticket, la boleta o la factura como archivo PDF. Se dibuja el mismo documento que se imprime (con el logo, el
 * mensaje y lo que se haya ocultado en Configuración) en un marco fuera de la pantalla, y se copia cada renglón, línea
 * e imagen a la misma posición del PDF.
 */
export async function ticketPdf(ticket: TicketVenta): Promise<File> {
  const marco = document.createElement('iframe');
  marco.setAttribute('aria-hidden', 'true');
  marco.setAttribute('tabindex', '-1');
  const milimetros = (ticket.formato?.anchoMm ?? ticket.negocio.anchoTicketMm) === 58 ? 58 : 80;
  marco.style.cssText = `position:fixed;left:-10000px;top:0;width:${milimetros}mm;height:2000px;border:0;`;
  const cargado = new Promise<void>((listo) => marco.addEventListener('load', () => listo(), { once: true }));
  marco.srcdoc = construirTicketHtml(ticket);
  document.body.appendChild(marco);
  try {
    await cargado;
    const doc = marco.contentDocument!;
    await Promise.all(Array.from(doc.images).map((img) => img.decode().catch(() => undefined)));
    const nombre = nombreArchivo(ticket);
    // Una sola copia, aunque la impresora saque dos.
    return new File([dibujar(doc, doc.querySelector<HTMLElement>('.hoja')!, nombre)], nombre, {
      type: 'application/pdf',
    });
  } finally {
    marco.remove();
  }
}

/** "Boleta-B001-00000001.pdf" o "Nota-de-venta-000041.pdf". */
export function nombreArchivo(t: TicketVenta): string {
  const c = t.comprobante;
  if (!c) {
    return `Nota-de-venta-${ticketNumero(t.ticket)}.pdf`;
  }
  const tipo = c.tipo === 'FACTURA' ? 'Factura' : c.tipo === 'NOTA_CREDITO' ? 'Nota-de-credito' : 'Boleta';
  return `${tipo}-${c.numero}.pdf`;
}

/** De píxeles de pantalla a puntos del PDF. */
const PUNTOS = 0.75;

function dibujar(doc: Document, hoja: HTMLElement, titulo: string): Uint8Array<ArrayBuffer> {
  const ventana = doc.defaultView!;
  const base = hoja.getBoundingClientRect();
  const x = (px: number): number => (px - base.left) * PUNTOS;
  const y = (px: number): number => (px - base.top) * PUNTOS;

  // ---- el texto, renglón por renglón
  const textos: TextoPdf[] = [];
  const rango = doc.createRange();
  const recorrido = doc.createTreeWalker(hoja, NodeFilter.SHOW_TEXT);
  for (let nodo = recorrido.nextNode(); nodo; nodo = recorrido.nextNode()) {
    const estilo = ventana.getComputedStyle(nodo.parentElement!);
    const contenido = nodo.textContent ?? '';
    const renglones: { letras: { letra: string; caja: DOMRect }[]; arriba: number }[] = [];
    for (let i = 0; i < contenido.length; i++) {
      rango.setStart(nodo, i);
      rango.setEnd(nodo, i + 1);
      const caja = rango.getBoundingClientRect();
      if (caja.width === 0) {
        continue;
      }
      const ultimo = renglones[renglones.length - 1];
      const renglon = ultimo && Math.abs(ultimo.arriba - caja.top) < 2 ? ultimo : null;
      if (renglon) {
        renglon.letras.push({ letra: contenido[i], caja });
      } else {
        renglones.push({ letras: [{ letra: contenido[i], caja }], arriba: caja.top });
      }
    }
    const tamano = parseFloat(estilo.fontSize);
    for (const { letras } of renglones) {
      while (letras.length && !letras[0].letra.trim()) {
        letras.shift();
      }
      while (letras.length && !letras[letras.length - 1].letra.trim()) {
        letras.pop();
      }
      if (!letras.length) {
        continue;
      }
      let texto = letras.map((l) => (l.letra.trim() ? l.letra : ' ')).join('');
      if (estilo.textTransform === 'uppercase') {
        texto = texto.toUpperCase();
      }
      const izquierda = letras[0].caja.left;
      const { top, height } = letras[0].caja;
      textos.push({
        x: x(izquierda),
        // La línea base queda a 0,9 del tamaño desde lo alto de la letra.
        y: y(top + (height - tamano * 1.12) / 2 + tamano * 0.905),
        texto,
        tamano: tamano * PUNTOS,
        negrita: Number(estilo.fontWeight) >= 600,
        ancho: (letras[letras.length - 1].caja.right - izquierda) * PUNTOS,
      });
    }
  }

  // ---- las rayas (separadores, tabla y recuadros)
  const lineas: LineaPdf[] = [];
  for (const elemento of Array.from(hoja.querySelectorAll<HTMLElement>('*'))) {
    const estilo = ventana.getComputedStyle(elemento);
    const caja = elemento.getBoundingClientRect();
    for (const lado of ['top', 'bottom', 'left', 'right'] as const) {
      const grosor = parseFloat(estilo.getPropertyValue(`border-${lado}-width`));
      const tipo = estilo.getPropertyValue(`border-${lado}-style`);
      const color = estilo.getPropertyValue(`border-${lado}-color`);
      // "rgba(…, 0)" es transparente; "rgb(0, 0, 0)" es negro.
      const invisible = color === 'transparent' || (color.startsWith('rgba') && color.endsWith(', 0)'));
      if (!grosor || tipo === 'none' || invisible || !caja.width) {
        continue;
      }
      const horizontal = lado === 'top' || lado === 'bottom';
      const fijo = lado === 'top' ? caja.top : lado === 'bottom' ? caja.bottom : lado === 'left' ? caja.left : caja.right;
      // Una raya doble son dos finas.
      const posiciones = tipo === 'double' ? [fijo, fijo + (lado === 'bottom' ? -2 : 2)] : [fijo];
      for (const p of posiciones) {
        lineas.push({
          x1: x(horizontal ? caja.left : p),
          y1: y(horizontal ? p : caja.top),
          x2: x(horizontal ? caja.right : p),
          y2: y(horizontal ? p : caja.bottom),
          grosor: (tipo === 'double' ? 1 : grosor) * PUNTOS,
          guiones: tipo === 'dashed' || tipo === 'dotted',
        });
      }
    }
  }

  // ---- el logo
  const imagenes: ImagenPdf[] = [];
  for (const img of Array.from(hoja.querySelectorAll('img'))) {
    const caja = img.getBoundingClientRect();
    if (!img.naturalWidth || !caja.width) {
      continue;
    }
    const lienzo = document.createElement('canvas');
    lienzo.width = Math.min(img.naturalWidth, 600);
    lienzo.height = Math.round((img.naturalHeight * lienzo.width) / img.naturalWidth);
    const pincel = lienzo.getContext('2d')!;
    pincel.fillStyle = '#fff';
    pincel.fillRect(0, 0, lienzo.width, lienzo.height);
    pincel.filter = 'grayscale(1)';
    pincel.drawImage(img, 0, 0, lienzo.width, lienzo.height);
    const binario = atob(lienzo.toDataURL('image/jpeg', 0.9).split(',')[1]);
    imagenes.push({
      x: x(caja.left),
      y: y(caja.top),
      ancho: caja.width * PUNTOS,
      alto: caja.height * PUNTOS,
      jpeg: Uint8Array.from(binario, (c) => c.charCodeAt(0)),
      pixelesAncho: lienzo.width,
      pixelesAlto: lienzo.height,
    });
  }

  return crearPdf(base.width * PUNTOS, base.height * PUNTOS, textos, lineas, imagenes, titulo.replace('.pdf', ''));
}
