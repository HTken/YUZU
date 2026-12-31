import { Comanda, DocumentoImpresion, Formato, LineaComanda, Precuenta, TipoPedido } from './impresion.api';
import { Negocio } from './negocio.api';
import {
  atencion,
  cabecera,
  claseSeccion,
  documentoHtml,
  escaparHtml,
  fechaTicket,
  filaEnLetras,
  filasIgv,
  imprimirHtml,
  lineasCliente,
  lineasOpciones,
  monto,
  seccion,
} from './ticket';

/** Los platos agrupados por su categoría (en el orden de la carta) o, sin agrupar, en el orden en que se pidieron. */
function grupos(items: LineaComanda[], agrupar: boolean): { categoria: string | null; platos: LineaComanda[] }[] {
  if (!agrupar) {
    return [{ categoria: null, platos: items }];
  }
  const porNombre = new Map<string, { categoria: string | null; orden: number; platos: LineaComanda[] }>();
  for (const item of items) {
    const clave = item.categoria ?? '';
    const grupo = porNombre.get(clave) ?? { categoria: item.categoria ?? null, orden: item.categoriaOrden ?? 9999, platos: [] };
    grupo.platos.push(item);
    porNombre.set(clave, grupo);
  }
  return [...porNombre.values()].sort((a, b) => a.orden - b.orden);
}

/** La tabla de platos de la comanda, con las columnas de precio si se pidieron. */
function platosDeComanda(comanda: Comanda, formato: Formato): string[] {
  const ocultos = formato.ocultos;
  const conUnitario = !ocultos.includes('PRECIO_UNITARIO');
  const conTotal = !ocultos.includes('TOTAL');
  const columnas = 2 + (conUnitario ? 1 : 0) + (conTotal ? 1 : 0);
  const filas: string[] = [];
  for (const grupo of grupos(comanda.items, !ocultos.includes('CATEGORIAS'))) {
    if (grupo.categoria) {
      filas.push(`<tr class="grupo"><td colspan="${columnas}">${escaparHtml(grupo.categoria)}</td></tr>`);
    }
    for (const i of grupo.platos) {
      const nota =
        i.nota && !ocultos.includes('NOTAS')
          ? `<div class="detalle ${claseSeccion(formato, 'NOTAS')}">» ${escaparHtml(i.nota)}</div>`
          : '';
      const unitario = conUnitario ? `<td class="precio">${i.precio != null ? monto(i.precio) : ''}</td>` : '';
      const importe = conTotal ? `<td class="precio">${i.precio != null ? monto(i.precio * i.cantidad) : ''}</td>` : '';
      const opciones = lineasOpciones(i.opciones, ocultos, `detalle ${claseSeccion(formato, 'NOTAS')}`);
      filas.push(
        `<tr><td class="cant">${i.cantidad}</td><td class="plato">${escaparHtml(i.nombre)}${opciones}${nota}</td>${unitario}${importe}</tr>`,
      );
    }
  }
  const titulos =
    conUnitario || conTotal
      ? `<thead><tr><th class="cant">Cant.</th><th>Descripción</th>${conUnitario ? '<th class="imp">P.U.</th>' : ''}` +
        `${conTotal ? '<th class="imp">Total</th>' : ''}</tr></thead>`
      : '';
  const partes = [`<table class="platos">${titulos}<tbody>${filas.join('')}</tbody></table>`];
  if (conTotal) {
    const suma = comanda.items.reduce((s, i) => s + Math.round((i.precio ?? 0) * 100) * i.cantidad, 0);
    partes.push(`<div class="fila fuerte"><span>TOTAL</span><span>S/ ${monto(suma / 100)}</span></div>`);
  }
  return partes;
}

/**
 * La comanda (o el aviso de un plato anulado) para cocina, bar, etc.: con el área y la mesa grandes para leerlas de
 * lejos; los precios solo si el formato los pide. Todo lo que escribió una persona va escapado.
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

  const cabeza: string[] = [];
  const conLineas = !ocultos.includes('LINEAS_CABECERA');
  if (conLineas) {
    cabeza.push('<hr class="doble">');
  }
  if (!ocultos.includes('NOMBRE_LOCAL')) {
    cabeza.push(`<div class="centro dato">${escaparHtml(opciones.nombreLocal)}</div>`);
  }
  if (formato.titulo && !opciones.anulacion) {
    cabeza.push(`<div class="titulo">${escaparHtml(formato.titulo)}</div>`);
  }
  cabeza.push(`<div class="area">${escaparHtml(comanda.area)}</div>`);
  cabeza.push(`<div class="lugar">${escaparHtml(comanda.etiqueta)}</div>`);
  if (comanda.numero != null && !ocultos.includes('NUMERO')) {
    cabeza.push(`<div class="centro">Comanda N.° ${comanda.numero}</div>`);
  }
  if (conLineas) {
    cabeza.push('<hr class="doble">');
  }
  partes.push(seccion(formato, 'CABECERA', cabeza));

  const datos: string[] = [];
  const dato = (campo: string, texto: string | null | undefined, rotulo: string, clase = 'dato'): void => {
    if (texto && !ocultos.includes(campo)) {
      datos.push(`<div class="${clase}">${rotulo}: ${escaparHtml(texto)}</div>`);
    }
  };
  dato('HORA', fechaTicket(comanda.hora), 'Fecha');
  dato('SALON', comanda.salon, 'Salón');
  dato('MOZO', comanda.mozo, 'Mozo');
  dato('CLIENTE', comanda.contacto, 'Cliente', 'dato fuerte');
  dato('TELEFONO', comanda.telefono, 'Tel.');
  dato('DIRECCION', comanda.direccion, 'Dirección', 'dato fuerte');
  dato('DIRECCION', comanda.referencia, 'Ref.');
  dato('OBSERVACION', comanda.observacion, 'Observación', 'dato fuerte');
  if (datos.length > 0) {
    partes.push(seccion(formato, 'DATOS', datos));
  }
  partes.push('<hr class="raya">');
  partes.push(seccion(formato, 'PRODUCTOS', platosDeComanda(comanda, formato)));
  if (formato.mensaje) {
    partes.push(`<div class="pie fuerte">${escaparHtml(formato.mensaje)}</div>`);
  }
  if (!ocultos.includes('LINEAS_FINAL')) {
    partes.push(`<div class="final">${'_'.repeat(24)}<br>${'*'.repeat(24)}</div>`);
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
  partes.push(seccion(formato, 'NOMBRE', [cabecera(negocio, ocultos, logo)]));
  partes.push('<hr class="raya">');
  if (formato.titulo) {
    partes.push(`<div class="titulo">${escaparHtml(formato.titulo)}</div>`);
  }
  const datos: string[] = [];
  if (!ocultos.includes('ATENCION')) {
    datos.push(atencion(precuenta.etiqueta, precuenta.salon, precuenta.tipo));
  }
  if (!ocultos.includes('HORA')) {
    datos.push(`<div>Fecha: ${fechaTicket(precuenta.hora)}</div>`);
  }
  if (!ocultos.includes('MOZO')) {
    datos.push(`<div class="dato">Atiende: ${escaparHtml(precuenta.mozo)}</div>`);
  }
  datos.push(
    ...lineasCliente(
      {
        cliente: precuenta.cliente,
        dni: precuenta.clienteDni,
        contacto: precuenta.contacto,
        telefono: precuenta.telefono,
        direccion: precuenta.direccion,
        referencia: precuenta.referencia,
      },
      ocultos,
    ),
  );
  partes.push(seccion(formato, 'DATOS', datos));
  partes.push('<hr class="raya">');

  const filas = precuenta.items.map((l) => {
    const detalle: string[] = [];
    if (l.cantidad > 1 && !ocultos.includes('PRECIO_UNITARIO')) {
      detalle.push(`${l.cantidad} x ${monto(l.precioUnitario)}`);
    }
    if (l.nota && !ocultos.includes('NOTAS')) {
      detalle.push(escaparHtml(l.nota));
    }
    if (l.descuento > 0) {
      detalle.push(`Desc. -${monto(l.descuento)}`);
    }
    const extra = detalle.length > 0 ? `<div class="detalle">${detalle.join(' · ')}</div>` : '';
    return (
      `<tr><td class="cant">${l.cantidad}</td>` +
      `<td class="plato">${escaparHtml(l.nombre)}${lineasOpciones(l.opciones, ocultos)}${extra}</td>` +
      `<td class="imp">${monto(l.importe)}</td></tr>`
    );
  });
  partes.push(
    seccion(formato, 'PRODUCTOS', [
      `<table><thead><tr><th class="cant">Cant.</th><th>Descripción</th><th class="imp">Importe</th></tr></thead>` +
        `<tbody>${filas.join('')}</tbody></table>`,
    ]),
  );
  partes.push('<hr class="raya">');

  const totales: string[] = [];
  if (precuenta.descuentos > 0 || precuenta.envio > 0) {
    totales.push(`<div class="fila"><span>Subtotal</span><span>S/ ${monto(precuenta.subtotal)}</span></div>`);
  }
  if (precuenta.descuentos > 0) {
    totales.push(`<div class="fila"><span>Descuentos</span><span>-S/ ${monto(precuenta.descuentos)}</span></div>`);
  }
  if (precuenta.envio > 0) {
    totales.push(`<div class="fila"><span>Envío</span><span>S/ ${monto(precuenta.envio)}</span></div>`);
  }
  totales.push(...filasIgv(precuenta.total, formato.igv));
  totales.push(`<div class="fila total"><span>TOTAL</span><span>S/ ${monto(precuenta.total)}</span></div>`);
  totales.push(...filaEnLetras(precuenta.total, ocultos));
  partes.push(seccion(formato, 'TOTAL', totales));
  partes.push('<hr class="raya">');
  if (formato.mensaje) {
    partes.push(`<div class="pie fuerte">${escaparHtml(formato.mensaje)}</div>`);
  }
  partes.push('<div class="aviso">Precuenta · no es comprobante de pago</div>');
  const cuerpo = ocultos.includes('LINEAS') ? `<div class="sin-lineas">${partes.join('')}</div>` : partes.join('');
  return documentoHtml(`Precuenta ${precuenta.etiqueta}`, formato.anchoMm, formato.letra, cuerpo, formato.copias);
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
export function comandaDePrueba(tipo: TipoPedido = 'MESA'): Comanda {
  const sinMesa = tipo !== 'MESA';
  return {
    numero: 12,
    area: 'Cocina',
    etiqueta: tipo === 'MESA' ? 'Mesa 5' : tipo === 'DELIVERY' ? 'Delivery N.° 4' : 'Para llevar N.° 4',
    salon: sinMesa ? null : 'Salón principal',
    mozo: 'Nombre del mozo',
    contacto: sinMesa ? 'Juan Pérez' : null,
    hora: new Date().toISOString(),
    tipo,
    telefono: sinMesa ? '987 654 321' : null,
    direccion: tipo === 'DELIVERY' ? 'Jr. Las Flores 456' : null,
    referencia: tipo === 'DELIVERY' ? 'Frente al parque' : null,
    observacion: tipo === 'DELIVERY' ? 'Tocar el timbre 2 veces' : tipo === 'PARA_LLEVAR' ? 'Recoge a las 8 pm' : null,
    items: [
      { cantidad: 2, nombre: 'Ceviche', nota: 'Sin ají', categoria: 'Entradas', categoriaOrden: 1, precio: 20 },
      {
        cantidad: 1,
        nombre: 'Lomo saltado',
        nota: null,
        categoria: 'Fondos',
        categoriaOrden: 2,
        precio: 34,
        opciones: [{ id: 0, grupo: 'Extras', nombre: 'Huevo frito', precio: 2 }],
      },
      { cantidad: 1, nombre: 'Tallarín verde', nota: 'Poco queso', categoria: 'Fondos', categoriaOrden: 2, precio: 24 },
    ],
  };
}

export function precuentaDePrueba(tipo: TipoPedido = 'MESA'): Precuenta {
  const sinMesa = tipo !== 'MESA';
  const envio = tipo === 'DELIVERY' ? 5 : 0;
  return {
    etiqueta: tipo === 'MESA' ? 'Mesa 5' : tipo === 'DELIVERY' ? 'Delivery N.° 4' : 'Para llevar N.° 4',
    salon: sinMesa ? null : 'Salón principal',
    mozo: 'Nombre del mozo',
    cliente: 'Juan Pérez',
    clienteDni: '12345678',
    hora: new Date().toISOString(),
    vez: 1,
    items: [
      {
        cantidad: 2,
        nombre: 'Ceviche',
        nota: null,
        precioUnitario: 25,
        importe: 50,
        descuento: 0,
        opciones: [{ id: 0, grupo: 'Tamaño', nombre: 'Fuente', precio: 5 }],
      },
      { cantidad: 1, nombre: 'Chicha morada', nota: 'Sin azúcar', precioUnitario: 12, importe: 12, descuento: 0 },
    ],
    subtotal: 62,
    descuentos: 0,
    envio,
    total: 62 + envio,
    tipo,
    contacto: sinMesa ? 'Juan Pérez' : null,
    telefono: sinMesa ? '987 654 321' : null,
    direccion: tipo === 'DELIVERY' ? 'Jr. Las Flores 456' : null,
    referencia: tipo === 'DELIVERY' ? 'Frente al parque' : null,
  };
}
