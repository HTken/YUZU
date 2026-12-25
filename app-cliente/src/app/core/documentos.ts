import { Comanda, DocumentoImpresion, Formato, Precuenta } from './impresion.api';
import { Negocio } from './negocio.api';
import { cabecera, documentoHtml, escaparHtml, fechaTicket, imprimirHtml, monto } from './ticket';

/** "14:05" en hora de Lima. */
function horaDe(iso: string): string {
  return fechaTicket(iso).slice(-5);
}

/**
 * La comanda (o el aviso de un plato anulado) para cocina, bar, etc.: sin precios, con el área y la mesa grandes para
 * leerlas de lejos. Todo lo que escribió una persona va escapado.
 */
export function construirComandaHtml(
  comanda: Comanda,
  formato: Formato,
  opciones: { nombreLocal: string; anulacion?: boolean; copia?: boolean },
): string {
  const ocultos = formato.ocultos;
  const partes: string[] = [];
  if (opciones.anulacion) {
    partes.push('<div class="prueba">ANULADO · NO PREPARAR</div>');
  }
  if (opciones.copia) {
    partes.push('<div class="prueba">REIMPRESIÓN</div>');
  }
  if (!ocultos.includes('NOMBRE_LOCAL')) {
    partes.push(`<div class="centro dato">${escaparHtml(opciones.nombreLocal)}</div>`);
  }
  if (formato.titulo && !opciones.anulacion) {
    partes.push(`<div class="titulo">${escaparHtml(formato.titulo)}</div>`);
  }
  partes.push(`<div class="area">${escaparHtml(comanda.area)}</div>`);
  partes.push(`<div class="lugar">${escaparHtml(comanda.etiqueta)}</div>`);
  if (comanda.salon && !ocultos.includes('SALON')) {
    partes.push(`<div class="centro dato">${escaparHtml(comanda.salon)}</div>`);
  }
  if (comanda.contacto) {
    partes.push(`<div class="centro dato fuerte">${escaparHtml(comanda.contacto)}</div>`);
  }
  const datos: string[] = [];
  if (comanda.numero != null && !ocultos.includes('NUMERO')) {
    datos.push(`Comanda N.° ${comanda.numero}`);
  }
  if (!ocultos.includes('HORA')) {
    datos.push(horaDe(comanda.hora));
  }
  if (datos.length > 0) {
    partes.push(`<div class="centro">${datos.join(' · ')}</div>`);
  }
  if (!ocultos.includes('MOZO')) {
    partes.push(`<div class="centro dato">Mozo: ${escaparHtml(comanda.mozo)}</div>`);
  }
  partes.push('<hr class="raya">');
  const filas = comanda.items.map((i) => {
    const nota = i.nota ? `<div class="detalle">» ${escaparHtml(i.nota)}</div>` : '';
    return `<tr><td class="cant">${i.cantidad}</td><td class="plato">${escaparHtml(i.nombre)}${nota}</td></tr>`;
  });
  partes.push(`<table class="platos"><tbody>${filas.join('')}</tbody></table>`);
  if (formato.mensaje) {
    partes.push(`<div class="pie fuerte">${escaparHtml(formato.mensaje)}</div>`);
  }
  return documentoHtml(`Comanda ${comanda.etiqueta}`, formato.anchoMm, formato.letra, partes.join(''), formato.copias);
}

/** La precuenta que se le lleva al cliente antes de pagar. Siempre dice que no es comprobante de pago. */
export function construirPrecuentaHtml(
  precuenta: Precuenta,
  formato: Formato,
  negocio: Negocio,
  logo: string | null,
  opciones: { prueba?: boolean } = {},
): string {
  const ocultos = formato.ocultos;
  const partes: string[] = [];
  if (opciones.prueba) {
    partes.push('<div class="prueba">PRUEBA</div>');
  } else if (precuenta.vez > 1) {
    partes.push('<div class="prueba">COPIA</div>');
  }
  partes.push(cabecera(negocio, ocultos, logo));
  partes.push('<hr class="raya">');
  if (formato.titulo) {
    partes.push(`<div class="titulo">${escaparHtml(formato.titulo)}</div>`);
  }
  const salon = precuenta.salon ? ` · ${escaparHtml(precuenta.salon)}` : '';
  partes.push(`<div class="dato fuerte">${escaparHtml(precuenta.etiqueta)}${salon}</div>`);
  if (!ocultos.includes('HORA')) {
    partes.push(`<div>Fecha: ${fechaTicket(precuenta.hora)}</div>`);
  }
  if (!ocultos.includes('MOZO')) {
    partes.push(`<div class="dato">Atiende: ${escaparHtml(precuenta.mozo)}</div>`);
  }
  if (precuenta.cliente && !ocultos.includes('CLIENTE')) {
    partes.push(`<div class="dato">Cliente: ${escaparHtml(precuenta.cliente)}</div>`);
  }
  partes.push('<hr class="raya">');

  const filas = precuenta.items.map((l) => {
    const detalle: string[] = [];
    if (l.cantidad > 1 && !ocultos.includes('PRECIO_UNITARIO')) {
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
      `<tr><td class="cant">${l.cantidad}</td><td class="plato">${escaparHtml(l.nombre)}${extra}</td>` +
      `<td class="imp">${monto(l.importe)}</td></tr>`
    );
  });
  partes.push(
    `<table><thead><tr><th class="cant">Cant.</th><th>Descripción</th><th class="imp">Importe</th></tr></thead>` +
      `<tbody>${filas.join('')}</tbody></table>`,
  );
  partes.push('<hr class="raya">');
  if (precuenta.descuentos > 0 || precuenta.envio > 0) {
    partes.push(`<div class="fila"><span>Subtotal</span><span>S/ ${monto(precuenta.subtotal)}</span></div>`);
  }
  if (precuenta.descuentos > 0) {
    partes.push(`<div class="fila"><span>Descuentos</span><span>-S/ ${monto(precuenta.descuentos)}</span></div>`);
  }
  if (precuenta.envio > 0) {
    partes.push(`<div class="fila"><span>Envío</span><span>S/ ${monto(precuenta.envio)}</span></div>`);
  }
  partes.push(`<div class="fila total"><span>TOTAL</span><span>S/ ${monto(precuenta.total)}</span></div>`);
  partes.push('<hr class="raya">');
  if (formato.mensaje) {
    partes.push(`<div class="pie fuerte">${escaparHtml(formato.mensaje)}</div>`);
  }
  partes.push('<div class="aviso">Precuenta · no es comprobante de pago</div>');
  return documentoHtml(
    `Precuenta ${precuenta.etiqueta}`,
    formato.anchoMm,
    formato.letra,
    partes.join(''),
    formato.copias,
  );
}

/** El HTML de algo que mandó el servidor (comanda, anulación o precuenta). */
export function construirDocumentoHtml(d: DocumentoImpresion): string {
  if (d.tipo === 'PRECUENTA' && d.precuenta) {
    return construirPrecuentaHtml(d.precuenta, d.formato, d.negocio, d.logo);
  }
  if (d.comanda) {
    return construirComandaHtml(d.comanda, d.formato, {
      nombreLocal: d.negocio.nombre,
      anulacion: d.tipo === 'ANULACION',
      copia: d.copia,
    });
  }
  return documentoHtml('Sin contenido', d.formato.anchoMm, 'NORMAL', '<div>No hay nada que imprimir.</div>');
}

/** Imprime algo de la cola en la impresora de este equipo. */
export function imprimirDocumentoDe(d: DocumentoImpresion): Promise<void> {
  return imprimirHtml(construirDocumentoHtml(d), d.formato.anchoMm);
}

/** Ejemplos para la vista previa y la impresión de prueba de Configuración. */
export function comandaDePrueba(): Comanda {
  return {
    numero: 1,
    area: 'Cocina',
    etiqueta: 'Mesa 1',
    salon: 'Salón principal',
    mozo: 'Nombre del mozo',
    contacto: null,
    hora: new Date().toISOString(),
    items: [
      { cantidad: 2, nombre: 'Ceviche', nota: 'Sin ají' },
      { cantidad: 1, nombre: 'Lomo saltado', nota: null },
    ],
  };
}

export function precuentaDePrueba(): Precuenta {
  return {
    etiqueta: 'Mesa 1',
    salon: 'Salón principal',
    mozo: 'Nombre del mozo',
    cliente: 'Cliente de ejemplo',
    hora: new Date().toISOString(),
    vez: 1,
    items: [
      { cantidad: 2, nombre: 'Ceviche', nota: null, precioUnitario: 20, importe: 40, descuento: 0 },
      { cantidad: 1, nombre: 'Chicha morada', nota: null, precioUnitario: 12, importe: 12, descuento: 0 },
    ],
    subtotal: 52,
    descuentos: 0,
    envio: 0,
    total: 52,
  };
}
