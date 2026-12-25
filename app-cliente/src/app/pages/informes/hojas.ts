import { etiquetaMetodo } from '../../core/caja.api';
import { fechaHora, ticketNumero } from '../../core/formato';
import {
  InformeAnuladas,
  InformeCierres,
  InformeCuentas,
  InformeDescuentos,
  InformeInsumos,
  InformeKardex,
  InformeMargen,
  InformeVentas,
  anchoBarra,
  dinero,
  ordenarProductos,
  porcentaje,
} from '../../core/informes.api';
import { cantidadConSigno, conUnidad } from '../../core/inventario.api';
import { etiquetaDia } from '../../core/periodo';
import { Celda, Columna, Hoja, Tabla } from './hoja';

// Cómo se arma cada informe a partir de lo que responde el servidor.

const texto = (valor: string, detalle?: string): Celda => ({ texto: valor, detalle });
const numero = (valor: number): Celda => ({ texto: String(valor), csv: valor });
const monto = (valor: number, detalle?: string): Celda => ({ texto: dinero(valor), csv: valor.toFixed(2), detalle });
const cuando = (iso: string): Celda => ({ texto: fechaHora(iso) });
/** Una diferencia de caja con su signo delante: "+S/ 1.00" o "−S/ 0.20". */
const conSigno = (valor: number): string => (valor > 0 ? '+' : valor < 0 ? '−' : '') + dinero(Math.abs(valor));
const num = (titulo: string): Columna => ({ titulo, num: true });
const col = (titulo: string, detalle?: string): Columna => ({ titulo, detalle });

const maximoDe = <T>(lista: T[], valor: (t: T) => number): number =>
  lista.reduce((mayor, t) => Math.max(mayor, valor(t)), 0);

/** Si el informe junta varias sucursales, les pone su columna al inicio. */
function conSucursal<T extends { sucursal: string | null }>(tabla: Tabla, lista: T[]): Tabla {
  if (!lista.some((x) => x.sucursal)) {
    return tabla;
  }
  return {
    ...tabla,
    columnas: [col('Sucursal'), ...tabla.columnas],
    filas: tabla.filas.map((f, i) => ({ ...f, celdas: [texto(lista[i].sucursal ?? ''), ...f.celdas] })),
  };
}

export function hojaVentasPorDia(v: InformeVentas): Hoja {
  const maximo = maximoDe(v.porDia, (d) => d.total);
  const tablas: Tabla[] = [
    {
      titulo: 'Ventas por día',
      columnas: [col('Día'), num('Ventas'), num('Total')],
      barras: true,
      vacio: 'No hay días en este periodo.',
      filas: v.porDia.map((d) => ({
        celdas: [{ texto: etiquetaDia(d.fecha), csv: d.fecha }, numero(d.ventas), monto(d.total)],
        barra: anchoBarra(d.total, maximo),
        apagada: d.ventas === 0,
      })),
    },
  ];
  if (v.porSucursal.length > 0) {
    const mayor = maximoDe(v.porSucursal, (s) => s.total);
    tablas.unshift({
      titulo: 'Por sucursal',
      columnas: [col('Sucursal'), num('Ventas'), num('Total'), num('Promedio'), num('Parte')],
      barras: true,
      vacio: 'Sin ventas.',
      filas: v.porSucursal.map((s) => ({
        celdas: [
          texto(s.nombre),
          numero(s.ventas),
          monto(s.total),
          monto(s.ticketPromedio),
          { texto: `${s.parte.toFixed(1)} %`, csv: s.parte.toFixed(1) },
        ],
        barra: anchoBarra(s.total, mayor),
      })),
    });
  }
  return {
    datos: [
      { etiqueta: 'Total vendido', valor: dinero(v.total), destacado: true },
      { etiqueta: 'Cuentas cobradas', valor: String(v.ventas) },
      { etiqueta: 'Ticket promedio', valor: dinero(v.ticketPromedio) },
    ],
    tablas,
  };
}

export function hojaPagos(v: InformeVentas): Hoja {
  const usados = v.porMetodo.filter((m) => m.total > 0 || m.cuentas > 0).sort((a, b) => b.total - a.total);
  const maximo = maximoDe(usados, (m) => m.total);
  const suma = usados.reduce((s, m) => s + m.total, 0);
  return {
    datos: [{ etiqueta: 'Total vendido', valor: dinero(v.total), destacado: true }],
    tablas: [
      {
        titulo: 'Cómo pagaron',
        columnas: [col('Forma de pago'), num('Cuentas'), num('Total'), num('Parte')],
        barras: true,
        vacio: 'No hay ventas cobradas en este periodo.',
        filas: usados.map((m) => ({
          celdas: [texto(etiquetaMetodo(m.metodo)), numero(m.cuentas), monto(m.total), texto(porcentaje(m.total, suma))],
          barra: anchoBarra(m.total, maximo),
        })),
      },
    ],
    notas: ['Si una cuenta se pagó con dos métodos, cuenta en los dos.'],
  };
}

export function hojaProductos(v: InformeVentas, criterio: string): Hoja {
  const porCantidad = criterio !== 'IMPORTE';
  const lista = ordenarProductos(v.productos, porCantidad ? 'CANTIDAD' : 'IMPORTE');
  const maximo = maximoDe(lista, (p) => (porCantidad ? p.cantidad : p.importe));
  return {
    datos: [
      { etiqueta: 'Productos distintos', valor: String(lista.length), destacado: true },
      { etiqueta: 'Unidades vendidas', valor: String(lista.reduce((s, p) => s + p.cantidad, 0)) },
      { etiqueta: 'Importe', valor: dinero(lista.reduce((s, p) => s + p.importe, 0)) },
    ],
    tablas: [
      {
        titulo: porCantidad ? 'Los que más salieron' : 'Los que más dinero trajeron',
        columnas: [col('Producto', 'Categoría'), num('Unidades'), num('Importe')],
        barras: true,
        vacio: 'No se vendieron productos en este periodo.',
        filas: lista.map((p, i) => ({
          celdas: [{ texto: `${i + 1}. ${p.nombre}`, csv: p.nombre, detalle: p.categoria }, numero(p.cantidad), monto(p.importe)],
          barra: anchoBarra(porCantidad ? p.cantidad : p.importe, maximo),
        })),
      },
    ],
    notas: [
      'El importe es lo vendido a los precios de cada cuenta, antes de descuentos. No incluye los platos anulados ni las ventas anuladas.',
    ],
  };
}

export function hojaPropinas(c: InformeCuentas): Hoja {
  const p = c.propinas;
  const porMozo = maximoDe(p.porMozo, (m) => m.total);
  const usados = p.porMetodo.filter((m) => m.total > 0);
  return {
    datos: [
      { etiqueta: 'Propinas del periodo', valor: dinero(p.total), destacado: true },
      { etiqueta: 'Cuentas con propina', valor: String(p.detalle.length) },
    ],
    tablas: [
      conSucursal(
        {
          titulo: 'Por mozo',
          columnas: [col('Mozo'), num('Cuentas'), num('Propinas')],
          barras: true,
          vacio: 'Nadie recibió propinas en este periodo.',
          filas: p.porMozo.map((m) => ({
            celdas: [texto(m.mozo), numero(m.cuentas), monto(m.total)],
            barra: anchoBarra(m.total, porMozo),
          })),
        },
        p.porMozo,
      ),
      {
        titulo: 'Por forma de pago',
        columnas: [col('Forma de pago'), num('Cuentas'), num('Propinas')],
        vacio: 'Sin propinas.',
        filas: usados.map((m) => ({ celdas: [texto(etiquetaMetodo(m.metodo)), numero(m.cuentas), monto(m.total)] })),
      },
      conSucursal(
        {
          titulo: 'Cada propina',
          columnas: [col('Fecha'), col('Cuenta', 'Ticket'), col('Mozo'), col('Pago'), num('Propina')],
          vacio: 'Sin propinas.',
          filas: p.detalle.map((d) => ({
            celdas: [
              cuando(d.cuando),
              texto(d.lugar, `Ticket ${ticketNumero(d.ticket)}`),
              texto(d.mozo),
              texto(etiquetaMetodo(d.metodo)),
              monto(d.monto),
            ],
          })),
        },
        p.detalle,
      ),
    ],
    notas: ['La propina se le cuenta al mozo que abrió la cuenta. Van aparte de las ventas.'],
  };
}

export function hojaDescuentos(d: InformeDescuentos): Hoja {
  return {
    datos: [
      { etiqueta: 'Total descontado', valor: dinero(d.total), destacado: true },
      { etiqueta: 'Cuentas con descuento', valor: String(d.cuentas.length) },
      { etiqueta: 'Cortesías (sin costo)', valor: String(d.cortesias) },
    ],
    tablas: [
      conSucursal(
        {
          titulo: 'Cuentas con descuento',
          columnas: [
            col('Fecha'),
            col('Cuenta', 'Ticket'),
            col('Mozo'),
            col('Motivo', 'Dado por'),
            num('Descuento'),
            num('Cobrado'),
          ],
          vacio: 'No hubo descuentos en este periodo.',
          filas: d.cuentas.map((x) => ({
            celdas: [
              cuando(x.cuando),
              texto(x.lugar, `Ticket ${ticketNumero(x.ticket)}`),
              texto(x.mozo),
              texto(x.motivo || '—', x.por ? `Lo dio ${x.por}` : undefined),
              monto(x.descuento),
              monto(x.cobrado, x.cortesia ? 'Cortesía' : undefined),
            ],
          })),
        },
        d.cuentas,
      ),
    ],
    notas: ['Lo descontado ya está restado del total vendido. Las ventas anuladas no cuentan.'],
  };
}

export function hojaAnuladas(a: InformeAnuladas): Hoja {
  return {
    datos: [
      { etiqueta: 'Anuladas sin cobrar', valor: String(a.sinCobrar), destacado: true },
      { etiqueta: 'Ventas cobradas y anuladas', valor: String(a.cobradas), alerta: a.cobradas > 0 },
      { etiqueta: 'Monto de esas ventas', valor: dinero(a.montoCobradas), alerta: a.cobradas > 0 },
    ],
    tablas: [
      conSucursal(
        {
          titulo: 'Historial',
          columnas: [col('Fecha'), col('Cuenta', 'Tipo'), col('Mozo'), num('Monto'), col('La anuló'), col('Motivo')],
          vacio: 'No se anuló ninguna cuenta en este periodo.',
          filas: a.cuentas.map((x) => ({
            celdas: [
              cuando(x.cuando),
              texto(x.lugar, x.cobrada && x.ticket !== null ? `Ticket ${ticketNumero(x.ticket)} (cobrada)` : 'Sin cobrar'),
              texto(x.mozo),
              monto(x.monto),
              texto(x.anuladaPor ?? 'Sin dato'),
              texto(x.motivo ?? '—'),
            ],
          })),
        },
        a.cuentas,
      ),
    ],
    notas: [
      'Las cuentas sin cobrar no piden motivo al anularse. Las anuladas antes de esta versión no tienen quién las anuló.',
    ],
  };
}

export function hojaMargen(m: InformeMargen): Hoja {
  const maximo = maximoDe(m.productos, (p) => p.ganancia ?? 0);
  return {
    datos: [
      { etiqueta: 'Ganancia estimada', valor: dinero(m.ganancia), destacado: true },
      { etiqueta: 'Venta (con costo)', valor: dinero(m.venta) },
      { etiqueta: 'Costo de insumos', valor: dinero(m.costo) },
      { etiqueta: 'Margen', valor: m.venta > 0 ? `${m.margen.toFixed(1)} %` : '—' },
      { etiqueta: 'Productos sin calcular', valor: String(m.sinCalcular), alerta: m.sinCalcular > 0 },
    ],
    tablas: [
      {
        titulo: 'Por plato',
        columnas: [col('Producto', 'Categoría'), num('Unidades'), num('Venta'), num('Costo'), num('Ganancia'), num('Margen')],
        barras: true,
        vacio: 'No se vendieron productos en este periodo.',
        filas: m.productos.map((p) => {
          const falta = p.estado === 'SIN_RECETA' ? 'Sin receta' : 'Sin precio de compra';
          return {
            celdas: [
              texto(p.nombre, p.categoria),
              numero(p.unidades),
              monto(p.venta),
              p.costo === null ? texto(falta) : monto(p.costo),
              p.ganancia === null ? texto('—') : { ...monto(p.ganancia), alerta: p.ganancia < 0 },
              p.margen === null ? texto('—') : { texto: `${p.margen.toFixed(1)} %`, csv: p.margen.toFixed(1) },
            ],
            barra: anchoBarra(p.ganancia ?? 0, maximo),
          };
        }),
      },
    ],
    notas: [
      'Es una estimación: el costo sale de la receta de cada plato y del precio de la última entrada de cada insumo. La venta es antes de descuentos, y las cifras de arriba son solo de los productos que se pudieron calcular.',
    ],
    enlaces: [
      { texto: 'Ir a Recetas', ruta: '/inventario/recetas' },
      { texto: 'Ir a Inventario', ruta: '/inventario' },
    ],
  };
}

const CANALES = { MESA: 'Salón (mesas)', PARA_LLEVAR: 'Para llevar', DELIVERY: 'Delivery' };

export function hojaCanales(c: InformeCuentas): Hoja {
  const maximo = maximoDe(c.canales, (x) => x.total);
  const mayor = c.canales.filter((x) => x.total > 0).sort((a, b) => b.total - a.total)[0];
  return {
    datos: [
      { etiqueta: 'Total vendido', valor: dinero(c.canales.reduce((s, x) => s + x.total, 0)), destacado: true },
      { etiqueta: 'Canal que más vende', valor: mayor ? CANALES[mayor.canal] : '—' },
    ],
    tablas: [
      {
        titulo: 'Ventas por canal',
        columnas: [col('Canal'), num('Cuentas'), num('Total'), num('Promedio'), num('Parte')],
        barras: true,
        vacio: 'Sin ventas.',
        filas: c.canales.map((x) => ({
          celdas: [
            texto(CANALES[x.canal]),
            numero(x.cuentas),
            monto(x.total),
            monto(x.ticketPromedio),
            { texto: `${x.parte.toFixed(1)} %`, csv: x.parte.toFixed(1) },
          ],
          barra: anchoBarra(x.total, maximo),
          apagada: x.cuentas === 0,
        })),
      },
    ],
    notas: ['En delivery el total incluye el costo de envío.'],
  };
}

export function hojaMozos(c: InformeCuentas): Hoja {
  const maximo = maximoDe(c.mozos, (m) => m.total);
  return {
    datos: [
      { etiqueta: 'Total vendido', valor: dinero(c.mozos.reduce((s, m) => s + m.total, 0)), destacado: true },
      { etiqueta: 'Personas que atendieron', valor: String(c.mozos.length) },
    ],
    tablas: [
      conSucursal(
        {
          titulo: 'Ventas por mozo',
          columnas: [col('Mozo'), num('Cuentas'), num('De mesa'), num('Total'), num('Promedio'), num('Propinas')],
          barras: true,
          vacio: 'No hay ventas cobradas en este periodo.',
          filas: c.mozos.map((m) => ({
            celdas: [
              texto(m.mozo),
              numero(m.cuentas),
              numero(m.mesas),
              monto(m.total),
              monto(m.ticketPromedio),
              monto(m.propinas),
            ],
            barra: anchoBarra(m.total, maximo),
          })),
        },
        c.mozos,
      ),
    ],
    notas: ['La venta se le cuenta a quien abrió la cuenta, aunque la haya cobrado otra persona.'],
  };
}

export function hojaInsumos(i: InformeInsumos): Hoja {
  const o = (valor: number, unidad: string): Celda =>
    valor !== 0 ? { texto: conUnidad(valor, unidad), csv: valor } : texto('—');
  const notas = [
    'Faltante: lo que se vendió cuando el stock registrado no alcanzaba. Si aparece, cuenta lo que hay de verdad y haz un ajuste en Inventario. Las devoluciones por ventas anuladas se restan del consumo; las salidas manuales y los ajustes salen en el Kardex.',
  ];
  if (i.sucursales.length > 0) {
    notas.unshift(
      `Suma de ${i.sucursales.join(', ')}. Cada sucursal tiene su inventario: aquí se juntan los insumos con el mismo nombre y unidad.`,
    );
  }
  return {
    datos: [
      { etiqueta: 'Compras de insumos', valor: dinero(i.compras), destacado: true },
      { etiqueta: 'Insumos con faltante', valor: String(i.insumosConFaltante), alerta: i.insumosConFaltante > 0 },
    ],
    tablas: [
      {
        titulo: 'Insumos',
        columnas: [
          col('Insumo', 'Unidad'),
          num('Consumo por ventas'),
          num('Mermas'),
          num('Entradas'),
          num('Compras'),
          num('Faltante'),
        ],
        vacio:
          'No hubo consumo, mermas ni entradas de insumos en este periodo. Para que las ventas descuenten insumos, crea las recetas.',
        filas: i.insumos.map((x) => ({
          celdas: [
            texto(x.nombre, x.unidad === 'UNIDAD' ? 'unidades' : x.unidad.toLowerCase()),
            o(x.consumo, x.unidad),
            o(x.merma, x.unidad),
            o(x.entradas, x.unidad),
            x.compras > 0 ? monto(x.compras) : texto('—'),
            { ...o(x.faltante, x.unidad), alerta: x.faltante > 0 },
          ],
        })),
      },
    ],
    notas,
    enlaces: [
      { texto: 'Ir a Recetas', ruta: '/inventario/recetas' },
      { texto: 'Ir a Inventario', ruta: '/inventario' },
    ],
  };
}

const MOVIMIENTOS: Record<string, string> = {
  ENTRADA: 'Entrada',
  SALIDA: 'Salida',
  MERMA: 'Merma',
  AJUSTE: 'Ajuste',
  VENTA: 'Venta',
  DEVOLUCION: 'Devolución',
};

export function hojaKardex(k: InformeKardex): Hoja {
  const de = (tipo: string): number => k.movimientos.filter((m) => m.tipo === tipo).length;
  return {
    datos: [
      { etiqueta: 'Movimientos', valor: String(k.movimientos.length), destacado: true },
      { etiqueta: 'Entradas', valor: String(de('ENTRADA')) },
      { etiqueta: 'Por ventas', valor: String(de('VENTA')) },
      { etiqueta: 'Mermas', valor: String(de('MERMA')) },
      { etiqueta: 'Ajustes', valor: String(de('AJUSTE')) },
    ],
    tablas: [
      conSucursal(
        {
          titulo: 'Movimientos',
          columnas: [
            col('Fecha'),
            col('Insumo'),
            col('Movimiento'),
            num('Cantidad'),
            num('Stock que quedó'),
            num('Costo'),
            col('Nota', 'Registrado por'),
          ],
          vacio: 'No hubo movimientos de inventario en este periodo.',
          filas: k.movimientos.map((m) => ({
            celdas: [
              cuando(m.cuando),
              texto(m.insumo),
              texto(MOVIMIENTOS[m.tipo] ?? m.tipo),
              { texto: cantidadConSigno(m.cantidad, m.unidad), csv: m.cantidad },
              { texto: conUnidad(m.stock, m.unidad), csv: m.stock },
              m.costo === null ? texto('—') : monto(m.costo),
              texto(m.nota ?? '—', m.por),
            ],
          })),
        },
        k.movimientos,
      ),
    ],
    notas: k.recortado ? ['Hay demasiados movimientos: se muestran los más recientes. Elige un periodo más corto.'] : [],
  };
}

export function hojaCierres(c: InformeCierres): Hoja {
  return {
    datos: [
      { etiqueta: 'Turnos cerrados', valor: String(c.turnos.length), destacado: true },
      { etiqueta: 'Sobró en total', valor: dinero(c.sobrante) },
      { etiqueta: 'Faltó en total', valor: dinero(c.faltante), alerta: c.faltante > 0 },
    ],
    tablas: [
      conSucursal(
        {
          titulo: 'Turnos de caja',
          columnas: [
            col('Cerrada', 'Cerrada por'),
            col('Abierta', 'Abierta por'),
            num('Inicial'),
            num('Ventas'),
            num('Propinas'),
            num('Efectivo esperado'),
            num('Contado'),
            num('Diferencia'),
            col('Nota'),
          ],
          vacio: 'No se cerró ninguna caja en este periodo.',
          filas: c.turnos.map((t) => ({
            celdas: [
              texto(fechaHora(t.cerradaEn), t.cerradaPor),
              texto(fechaHora(t.abiertaEn), t.abiertaPor),
              monto(t.montoInicial),
              monto(t.ventas, t.numVentas === 1 ? '1 venta' : `${t.numVentas} ventas`),
              monto(t.propinas),
              monto(t.esperado),
              monto(t.contado),
              { ...monto(t.diferencia), texto: conSigno(t.diferencia), alerta: t.diferencia < 0 },
              texto(t.nota ?? '—'),
            ],
          })),
        },
        c.turnos,
      ),
    ],
    notas: ['Diferencia: lo que se contó menos lo que debía haber. En negativo, faltó dinero.'],
  };
}
