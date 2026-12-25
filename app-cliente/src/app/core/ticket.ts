import { TicketVenta, etiquetaMetodo } from './caja.api';
import { Formato, Letra } from './impresion.api';
import { AnchoTicket, Negocio } from './negocio.api';
import { centavos, ticketNumero } from './formato';
import { Pedido } from './pedidos.api';

/** Lo que cambia entre el ticket que se imprime al cobrar y los demás. */
export interface OpcionesTicket {
  /** Vuelto entregado al cobrar. Solo se conoce en el momento del cobro: el servidor no lo guarda. */
  vuelto?: number | null;
  /** Ticket de prueba de Configuración: lleva un letrero para que nadie lo confunda con una venta. */
  prueba?: boolean;
  /** Reimpresión desde Caja: lleva un letrero para distinguirla del ticket original. */
  copia?: boolean;
}

const ZONA = 'America/Lima';

/** Un texto escrito por una persona (nombre de plato, nota, dirección) listo para ir dentro de HTML. */
export function escaparHtml(texto: string): string {
  return texto
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/** "21/11/2026 19:30" en hora de Lima. Texto vacío si la fecha no es válida. */
export function fechaTicket(iso: string): string {
  const fecha = new Date(iso);
  if (Number.isNaN(fecha.getTime())) {
    return '';
  }
  const partes = new Intl.DateTimeFormat('es-PE', {
    timeZone: ZONA,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(fecha);
  const dato = (tipo: string): string => partes.find((p) => p.type === tipo)?.value ?? '';
  return `${dato('day')}/${dato('month')}/${dato('year')} ${dato('hour')}:${dato('minute')}`;
}

/** Ancho del papel: 58 o 80 mm. Cualquier otro valor (un dato dañado) se trata como 80. */
function anchoPapel(valor: number | null | undefined): AnchoTicket {
  return valor === 58 ? 58 : 80;
}

/** Alto de la hoja en mm para un contenido de tantos píxeles, con 3 mm de margen para que la última línea no pase a otra hoja. */
export function altoPaginaMm(altoPx: number): number {
  return Math.ceil((altoPx * 25.4) / 96) + 3;
}

export function monto(valor: number): string {
  return valor.toFixed(2);
}

/** Cuánto crece la letra en cada tamaño. */
const ESCALA: Record<Letra, number> = { NORMAL: 1, GRANDE: 1.2, MUY_GRANDE: 1.45 };

/** Medidas según el papel: lo que la impresora realmente imprime es unos 72 mm en el de 80 y unos 48 mm en el de 58. */
function medidas(ancho: AnchoTicket): { lado: number; letra: number } {
  return ancho === 58 ? { lado: 5, letra: 11 } : { lado: 4, letra: 12.5 };
}

function estilos(ancho: AnchoTicket, tamano: Letra = 'NORMAL'): string {
  const { lado, letra } = medidas(ancho);
  return `
@page { margin: 0; }
* { box-sizing: border-box; }
html, body { margin: 0; padding: 0; background: #fff; color: #000; }
body { width: ${ancho}mm; font-family: Arial, Helvetica, sans-serif; font-size: ${letra * (ESCALA[tamano] ?? 1)}px; line-height: 1.35; }
.hoja { padding: 4mm ${lado}mm 8mm; }
.hoja + .hoja { break-before: page; }
.centro { text-align: center; }
.logo { display: block; max-width: 70%; max-height: 24mm; margin: 0 auto 6px; filter: grayscale(1); }
.nombre { font-size: 1.45em; font-weight: 700; line-height: 1.2; overflow-wrap: anywhere; }
.dato { overflow-wrap: anywhere; }
.prueba { margin-bottom: 8px; padding: 3px 0; border: 1.5px solid #000; text-align: center; font-weight: 700; letter-spacing: 0.04em; }
.titulo { font-size: 1.2em; font-weight: 700; text-align: center; letter-spacing: 0.05em; overflow-wrap: anywhere; }
.raya { margin: 7px 0; border: 0; border-top: 1px dashed #000; }
.fuerte { font-weight: 700; }
table { width: 100%; border-collapse: collapse; }
th { padding: 0 0 3px; font-size: 0.9em; font-weight: 700; text-align: left; }
td { padding: 2px 0; vertical-align: top; }
.cant { width: 2.4em; }
.imp { padding-left: 6px; text-align: right; white-space: nowrap; }
th.imp { text-align: right; }
.plato { overflow-wrap: anywhere; }
.detalle { font-size: 0.88em; }
.fila { display: flex; justify-content: space-between; gap: 8px; }
.total { margin: 2px 0 4px; font-size: 1.4em; font-weight: 700; }
.pie { margin-top: 10px; text-align: center; overflow-wrap: anywhere; }
.aviso { margin-top: 6px; font-size: 0.82em; text-align: center; }
.area { font-size: 1.3em; font-weight: 700; text-align: center; text-transform: uppercase; overflow-wrap: anywhere; }
.lugar { font-size: 2em; font-weight: 800; text-align: center; line-height: 1.15; overflow-wrap: anywhere; }
.platos td { padding: 4px 0; font-size: 1.15em; font-weight: 700; border-bottom: 1px dotted #000; }
.platos .detalle { font-weight: 400; }
`;
}

/** Un documento listo para imprimir: el contenido repetido tantas veces como copias, cada una en su hoja. */
export function documentoHtml(titulo: string, ancho: AnchoTicket, letra: Letra, contenido: string, copias = 1): string {
  const hojas = Array.from({ length: Math.min(3, Math.max(1, copias)) }, () => `<div class="hoja">${contenido}</div>`);
  return (
    `<!doctype html><html lang="es"><head><meta charset="utf-8">` +
    `<title>${escaparHtml(titulo)}</title><style>${estilos(ancho, letra)}</style></head>` +
    `<body>${hojas.join('')}</body></html>`
  );
}

/** Solo una imagen embebida (lo que manda el servidor): así nunca se carga nada de fuera. */
function imagenLogo(logo: string | null | undefined): string {
  return logo && /^data:image\/(jpeg|png);base64,[A-Za-z0-9+/=]+$/.test(logo)
    ? `<img class="logo" alt="" src="${logo}">`
    : '';
}

/** El encabezado del local (logo, nombre, RUC, dirección y teléfono), sin lo que se haya ocultado. */
export function cabecera(negocio: Negocio, ocultos: readonly string[] = [], logo: string | null = null): string {
  const filas: string[] = [];
  if (!ocultos.includes('LOGO')) {
    filas.push(imagenLogo(logo));
  }
  filas.push(`<div class="nombre">${escaparHtml(negocio.nombre)}</div>`);
  const razon = negocio.razonSocial?.trim();
  if (razon && !ocultos.includes('RUC') && razon.toLowerCase() !== negocio.nombre.trim().toLowerCase()) {
    filas.push(`<div class="dato">${escaparHtml(razon)}</div>`);
  }
  if (negocio.ruc && !ocultos.includes('RUC')) {
    filas.push(`<div class="dato">RUC ${escaparHtml(negocio.ruc)}</div>`);
  }
  if (negocio.direccion && !ocultos.includes('DIRECCION')) {
    filas.push(`<div class="dato">${escaparHtml(negocio.direccion)}</div>`);
  }
  if (negocio.telefono && !ocultos.includes('TELEFONO')) {
    filas.push(`<div class="dato">Tel. ${escaparHtml(negocio.telefono)}</div>`);
  }
  return `<div class="centro">${filas.join('')}</div>`;
}

function lineas(ticket: TicketVenta): string {
  const filas = ticket.lineas.map((l) => {
    const detalle: string[] = [];
    if (l.cantidad > 1) {
      detalle.push(`${l.cantidad} x ${monto(l.precioUnitario)}`);
    }
    if (l.nota) {
      detalle.push(escaparHtml(l.nota));
    }
    if (l.descuento > 0) {
      detalle.push(`Desc. -${monto(l.descuento)}`);
    }
    const extra = detalle.length > 0 ? `<div class="detalle">${detalle.join(' · ')}</div>` : '';
    return (
      `<tr><td class="cant">${l.cantidad}</td>` +
      `<td class="plato">${escaparHtml(l.nombre)}${extra}</td>` +
      `<td class="imp">${monto(l.importe)}</td></tr>`
    );
  });
  return (
    `<table><thead><tr><th class="cant">Cant.</th><th>Descripción</th><th class="imp">Importe</th></tr></thead>` +
    `<tbody>${filas.join('')}</tbody></table>`
  );
}

/**
 * El ticket de una venta como un documento HTML completo, listo para imprimir. Los textos que escribió una persona
 * (nombres de platos, notas, dirección) se escapan: nada de lo guardado puede meter HTML en lo que se imprime.
 * No es un comprobante electrónico de SUNAT y el ticket lo dice.
 */
export function construirTicketHtml(ticket: TicketVenta, opciones: OpcionesTicket = {}): string {
  const formato = formatoTicket(ticket);
  const ocultos = formato.ocultos;
  const numero = ticketNumero(ticket.ticket);

  const partes: string[] = [];
  const rotulo = opciones.prueba ? 'TICKET DE PRUEBA' : opciones.copia ? 'REIMPRESIÓN' : '';
  if (rotulo) {
    partes.push(`<div class="prueba">${rotulo}</div>`);
  }
  partes.push(cabecera(ticket.negocio, ocultos, ticket.logo ?? null));
  partes.push('<hr class="raya">');
  if (formato.titulo) {
    partes.push(`<div class="titulo">${escaparHtml(formato.titulo)}</div>`);
  }

  const fecha = fechaTicket(ticket.cobradoEn);
  partes.push(`<div class="fuerte">Ticket N.° ${numero}</div>`);
  if (fecha) {
    partes.push(`<div>Fecha: ${fecha}</div>`);
  }
  if (!ticket.tipo || ticket.tipo === 'MESA') {
    partes.push(`<div class="dato">Mesa: ${escaparHtml(ticket.mesa)}</div>`);
  } else {
    // Para llevar o delivery: la etiqueta ("Delivery N.° 12") y a quién se entrega.
    partes.push(`<div class="dato fuerte">${escaparHtml(ticket.mesa)}</div>`);
    partes.push(...datosEntrega(ticket.contacto, ticket.telefono, ticket.direccion, ticket.referencia));
  }
  if (!ocultos.includes('MOZO')) {
    partes.push(`<div class="dato">Atendió: ${escaparHtml(ticket.mozo)}</div>`);
  }
  if (!ocultos.includes('CAJERO')) {
    partes.push(`<div class="dato">Cobró: ${escaparHtml(ticket.cobradoPor)}</div>`);
  }
  if (ticket.cliente && !ocultos.includes('CLIENTE')) {
    partes.push(`<div class="dato">Cliente: ${escaparHtml(ticket.cliente)}</div>`);
  }
  partes.push('<hr class="raya">');

  partes.push(lineas(ticket));
  partes.push('<hr class="raya">');

  const descuentoPuntos = ticket.descuentoPuntos ?? 0;
  const envio = ticket.costoEnvio ?? 0;
  if (ticket.descuentos > 0 || envio > 0) {
    partes.push(`<div class="fila"><span>Subtotal</span><span>S/ ${monto(ticket.subtotal)}</span></div>`);
  }
  if (ticket.descuentos > 0) {
    const otros = ticket.descuentos - descuentoPuntos;
    if (otros > 0.004) {
      partes.push(`<div class="fila"><span>Descuentos</span><span>-S/ ${monto(otros)}</span></div>`);
    }
    if (descuentoPuntos > 0) {
      partes.push(
        `<div class="fila"><span>Canje de ${ticket.puntosCanjeados} puntos</span><span>-S/ ${monto(descuentoPuntos)}</span></div>`,
      );
    }
  }
  if (envio > 0) {
    partes.push(`<div class="fila"><span>Envío</span><span>S/ ${monto(envio)}</span></div>`);
  }
  partes.push(`<div class="fila total"><span>TOTAL</span><span>S/ ${monto(ticket.total)}</span></div>`);
  for (const pago of ticket.pagos) {
    partes.push(`<div class="fila"><span>${escaparHtml(etiquetaMetodo(pago.metodo))}</span><span>S/ ${monto(pago.monto)}</span></div>`);
  }
  if (ticket.propina > 0) {
    // La propina va aparte del total: no es parte de lo consumido.
    const metodo = ticket.propinaMetodo ? ` (${escaparHtml(etiquetaMetodo(ticket.propinaMetodo))})` : '';
    partes.push(`<div class="fila"><span>Propina${metodo}</span><span>S/ ${monto(ticket.propina)}</span></div>`);
  }
  if ((ticket.puntosGanados ?? 0) > 0 && !ocultos.includes('PUNTOS')) {
    partes.push(`<div class="fila"><span>Puntos ganados</span><span>${ticket.puntosGanados}</span></div>`);
  }
  if (opciones.vuelto != null && opciones.vuelto > 0) {
    partes.push(`<div class="fila fuerte"><span>Vuelto</span><span>S/ ${monto(opciones.vuelto)}</span></div>`);
  }
  partes.push('<hr class="raya">');

  const mensaje = formato.mensaje?.trim();
  if (mensaje) {
    partes.push(`<div class="pie fuerte">${escaparHtml(mensaje)}</div>`);
  }
  // Este aviso no se puede quitar: el ticket no es un comprobante de SUNAT.
  partes.push('<div class="aviso">Ticket interno · no es comprobante de pago</div>');

  return documentoHtml(`Ticket ${numero}`, anchoPapel(formato.anchoMm), formato.letra, partes.join(''), formato.copias);
}

/** El formato que mandó el servidor o, si no vino, el de siempre con los datos del negocio. */
function formatoTicket(ticket: TicketVenta): Formato {
  return (
    ticket.formato ?? {
      documento: 'TICKET',
      anchoMm: ticket.negocio.anchoTicketMm,
      letra: 'NORMAL',
      copias: 1,
      titulo: null,
      mensaje: ticket.negocio.mensajeTicket,
      ocultos: [],
      automatica: true,
    }
  );
}

/** Las líneas de a quién se entrega: nombre, teléfono, dirección y referencia (las que haya). */
function datosEntrega(
  contacto: string | null | undefined,
  telefono: string | null | undefined,
  direccion: string | null | undefined,
  referencia: string | null | undefined,
): string[] {
  const filas: string[] = [];
  if (contacto) {
    filas.push(`<div class="dato">Cliente: ${escaparHtml(contacto)}</div>`);
  }
  if (telefono) {
    filas.push(`<div class="dato">Tel.: ${escaparHtml(telefono)}</div>`);
  }
  if (direccion) {
    filas.push(`<div class="dato fuerte">${escaparHtml(direccion)}</div>`);
  }
  if (referencia) {
    filas.push(`<div class="dato">Ref.: ${escaparHtml(referencia)}</div>`);
  }
  return filas;
}

/**
 * La nota de entrega de un pedido para llevar o delivery, para que viaje con el pedido (sobre todo con el
 * repartidor): a quién, dónde, qué lleva, cuánto es y, si paga en efectivo al recibir, el vuelto que debe llevar.
 * Se arma con lo que hay en pantalla, así que sirve también para un pedido que todavía no se cobró. No es un ticket
 * de venta (no tiene número de ticket).
 */
export function construirNotaEntregaHtml(pedido: Pedido, restaurante: string, ancho: AnchoTicket = 80): string {
  const entrega = pedido.entrega;
  const partes: string[] = [];
  partes.push('<div class="prueba">NOTA DE ENTREGA</div>');
  partes.push(`<div class="centro"><div class="nombre">${escaparHtml(restaurante)}</div></div>`);
  partes.push('<hr class="raya">');
  partes.push(`<div class="fuerte">${escaparHtml(pedido.etiqueta)}</div>`);
  const fecha = fechaTicket(new Date().toISOString());
  if (fecha) {
    partes.push(`<div>Fecha: ${fecha}</div>`);
  }
  if (entrega) {
    partes.push(...datosEntrega(entrega.contactoNombre, entrega.contactoTelefono, entrega.direccion, entrega.referencia));
    if (entrega.nota) {
      partes.push(`<div class="dato">Nota: ${escaparHtml(entrega.nota)}</div>`);
    }
    if (entrega.repartidor) {
      partes.push(`<div class="dato">Lleva: ${escaparHtml(entrega.repartidor)}</div>`);
    }
  }
  partes.push('<hr class="raya">');

  const filas = pedido.items
    .filter((i) => i.estado !== 'ANULADO')
    .map((i) => {
      const detalle: string[] = [];
      if (i.nota) {
        detalle.push(escaparHtml(i.nota));
      }
      if (i.descuento > 0) {
        detalle.push(`Desc. -${monto(i.descuento)}`);
      }
      const extra = detalle.length > 0 ? `<div class="detalle">${detalle.join(' · ')}</div>` : '';
      return (
        `<tr><td class="cant">${i.cantidad}</td><td class="plato">${escaparHtml(i.nombre)}${extra}</td>` +
        `<td class="imp">${monto(i.subtotal)}</td></tr>`
      );
    });
  partes.push(
    `<table><thead><tr><th class="cant">Cant.</th><th>Descripción</th><th class="imp">Importe</th></tr></thead>` +
      `<tbody>${filas.join('')}</tbody></table>`,
  );
  partes.push('<hr class="raya">');

  const envio = entrega?.costoEnvio ?? 0;
  const descuentos = (centavos(pedido.descuentoItems) + centavos(pedido.descuentoCuenta)) / 100;
  partes.push(`<div class="fila"><span>Subtotal</span><span>S/ ${monto(pedido.subtotal)}</span></div>`);
  if (descuentos > 0) {
    partes.push(`<div class="fila"><span>Descuentos</span><span>-S/ ${monto(descuentos)}</span></div>`);
  }
  if (envio > 0) {
    partes.push(`<div class="fila"><span>Envío</span><span>S/ ${monto(envio)}</span></div>`);
  }
  partes.push(`<div class="fila total"><span>TOTAL</span><span>S/ ${monto(pedido.total)}</span></div>`);
  if (pedido.estado === 'PAGADO') {
    partes.push('<div class="fila fuerte"><span>PAGADO</span><span></span></div>');
  } else {
    partes.push('<div class="fila fuerte"><span>POR COBRAR</span><span></span></div>');
    const pagaCon = entrega?.pagaCon ?? null;
    if (pagaCon !== null && centavos(pagaCon) >= centavos(pedido.total)) {
      partes.push(`<div class="fila"><span>Paga con</span><span>S/ ${monto(pagaCon)}</span></div>`);
      partes.push(
        `<div class="fila fuerte"><span>Llevar vuelto</span><span>S/ ${monto((centavos(pagaCon) - centavos(pedido.total)) / 100)}</span></div>`,
      );
    }
  }
  partes.push('<hr class="raya">');
  partes.push('<div class="aviso">Nota interna del local · no es comprobante de pago</div>');

  return documentoHtml(pedido.etiqueta, ancho, 'NORMAL', partes.join(''));
}

/** Abre el cuadro de impresión con la nota de entrega del pedido. */
export function imprimirNotaEntrega(pedido: Pedido, restaurante: string): void {
  void imprimirHtml(construirNotaEntregaHtml(pedido, restaurante, 80), 80);
}

/** Un ticket de ejemplo con los datos del negocio tal como están escritos (aunque todavía no se hayan guardado). */
export function ticketDePrueba(negocio: Negocio, formato?: Formato, logo: string | null = null): TicketVenta {
  return {
    negocio,
    formato,
    logo,
    ticket: 1,
    mesa: 'Mesa 1',
    mozo: 'Nombre del mozo',
    cobradoPor: 'Nombre del cajero',
    cobradoEn: new Date().toISOString(),
    lineas: [
      { nombre: 'Lomo saltado', cantidad: 1, precioUnitario: 32, importe: 32, nota: 'Sin cebolla', descuento: 0 },
      { nombre: 'Chicha morada (jarra)', cantidad: 1, precioUnitario: 12, importe: 12, nota: null, descuento: 0 },
      { nombre: 'Inca Kola 500 ml', cantidad: 2, precioUnitario: 5, importe: 10, nota: null, descuento: 0 },
    ],
    subtotal: 54,
    descuentos: 0,
    total: 54,
    pagos: [{ metodo: 'EFECTIVO', monto: 54 }],
    propina: 0,
    propinaMetodo: null,
    cliente: null,
    puntosGanados: 0,
    puntosCanjeados: 0,
    descuentoPuntos: 0,
  };
}

/** Abre el cuadro de impresión con el ticket, con las copias y el ancho que tenga su formato. */
export function imprimirTicket(ticket: TicketVenta, opciones: OpcionesTicket = {}): void {
  void imprimirHtml(construirTicketHtml(ticket, opciones), anchoPapel(formatoTicket(ticket).anchoMm));
}

/**
 * Imprime un documento HTML desde un marco fuera de la pantalla, para no tocar donde se está trabajando; el marco se
 * retira cuando termina. La hoja se ajusta al ancho del papel y al largo justo de una copia, para que la impresora de
 * rollo no deje papel en blanco. La promesa se cumple al terminar (o, como mucho, al minuto).
 */
export function imprimirHtml(html: string, ancho: AnchoTicket): Promise<void> {
  return new Promise((terminar) => {
    const marco = document.createElement('iframe');
    marco.setAttribute('aria-hidden', 'true');
    marco.setAttribute('tabindex', '-1');
    marco.style.cssText = `position:fixed;left:-10000px;top:0;width:${ancho}mm;height:100px;border:0;`;

    let listo = false;
    const quitar = (): void => {
      if (!listo) {
        listo = true;
        clearTimeout(respaldo);
        marco.remove();
        terminar();
      }
    };
    const respaldo = setTimeout(quitar, 60 * 1000);

    marco.onload = () => {
      const ventana = marco.contentWindow;
      if (!ventana) {
        quitar();
        return;
      }
      try {
        const documento = ventana.document;
        const copia = documento.querySelector<HTMLElement>('.hoja') ?? documento.body;
        const hoja = documento.createElement('style');
        hoja.textContent = `@page { size: ${ancho}mm ${altoPaginaMm(copia.offsetHeight)}mm; margin: 0; }`;
        documento.head.appendChild(hoja);
      } catch {
        // Si no se puede medir, se imprime igual con la hoja que elija la impresora.
      }
      ventana.addEventListener('afterprint', quitar);
      ventana.focus();
      ventana.print();
    };

    marco.srcdoc = html;
    document.body.appendChild(marco);
  });
}
