import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';
import { OpcionElegida } from './opciones.api';
import { Formato } from './impresion.api';
import { Negocio } from './negocio.api';

export type MetodoPago = 'EFECTIVO' | 'YAPE' | 'PLIN' | 'TARJETA';

export const METODOS: { valor: MetodoPago; etiqueta: string }[] = [
  { valor: 'EFECTIVO', etiqueta: 'Efectivo' },
  { valor: 'YAPE', etiqueta: 'Yape' },
  { valor: 'PLIN', etiqueta: 'Plin' },
  { valor: 'TARJETA', etiqueta: 'Tarjeta' },
];

export function etiquetaMetodo(metodo: string): string {
  return METODOS.find((m) => m.valor === metodo)?.etiqueta ?? metodo;
}

/** Un turno de caja. Las fechas van en formato 2026-11-18T07:05:12Z (hora UTC). */
export interface Turno {
  id: number;
  estado: 'ABIERTA' | 'CERRADA';
  abiertaPor: string;
  abiertaEn: string;
  montoInicial: number;
  cerradaPor: string | null;
  cerradaEn: string | null;
  totalVentas: number | null;
  numVentas: number | null;
  /** Propinas del turno (aparte de las ventas). Null en las cajas cerradas antes de que existieran las propinas. */
  totalPropinas: number | null;
  efectivoEsperado: number | null;
  efectivoContado: number | null;
  diferencia: number | null;
  notaCierre: string | null;
}

export type TipoComprobante = 'NOTA_VENTA' | 'BOLETA' | 'FACTURA';

/** Lo que se pide al cobrar. La nota de venta es el ticket de siempre. */
export interface DatosComprobante {
  tipo: TipoComprobante;
  documento: string | null;
  nombre: string | null;
  direccion: string | null;
}

/** La boleta, factura o nota de crédito de una venta (interna: todavía no se envía a SUNAT). */
export interface Comprobante {
  tipo: TipoComprobante | 'NOTA_CREDITO';
  /** "B001-00000012". */
  numero: string;
  documento: string | null;
  nombre: string | null;
  direccion: string | null;
  /** En una nota de crédito: lo que anula, y por qué. */
  anula: string | null;
  motivo: string | null;
}

export interface Pago {
  metodo: MetodoPago;
  monto: number;
}

export interface Venta {
  pedidoId: number;
  ticket: number;
  mesa: string;
  mozo: string;
  cobradoPor: string;
  cobradoEn: string;
  /** Lo cobrado, ya con descuentos. */
  total: number;
  /** Sin pagos = cortesía (la cuenta quedó en 0). */
  pagos: Pago[];
  /** Lo que se descontó en esta venta. */
  descuento: number;
  /** Va aparte del total. */
  propina: number;
  propinaMetodo: MetodoPago | null;
}

/** Una venta que se cobró y luego se anuló en el mismo turno. Ya no suma; queda como constancia. */
export interface VentaAnulada {
  pedidoId: number;
  ticket: number;
  mesa: string;
  total: number;
  cobradoEn: string;
  anuladoPor: string;
  anuladoEn: string;
  motivo: string;
}

/** Una línea del ticket. El importe es cantidad por precio unitario, sin descuento. */
export interface LineaTicket {
  nombre: string;
  cantidad: number;
  precioUnitario: number;
  importe: number;
  nota: string | null;
  /** Lo que se le descontó a este plato (0 si nada). */
  descuento: number;
  opciones?: OpcionElegida[] | null;
}

/**
 * Todo lo que lleva el ticket de una venta cobrada, para imprimirlo o volver a imprimirlo.
 * No es un comprobante de pago electrónico: es el ticket interno del local.
 */
export interface TicketVenta {
  negocio: Negocio;
  /** Cómo sale el ticket y el logo (Configuración > Comandas, precuenta y ticket). */
  formato?: Formato;
  logo?: string | null;
  ticket: number;
  mesa: string;
  mozo: string;
  cobradoPor: string;
  cobradoEn: string;
  lineas: LineaTicket[];
  /** La suma de los importes, sin descuentos. */
  subtotal: number;
  /** Todo lo descontado (platos + cuenta). */
  descuentos: number;
  /** Lo cobrado. */
  total: number;
  pagos: Pago[];
  /** Va aparte del total. */
  propina: number;
  propinaMetodo: MetodoPago | null;
  /** El cliente frecuente de la venta, o null. */
  cliente: string | null;
  puntosGanados: number;
  puntosCanjeados: number;
  /** Lo que descontaron los puntos canjeados (ya incluido en descuentos). */
  descuentoPuntos: number;
  /** MESA, PARA_LLEVAR o DELIVERY. En "mesa" va la etiqueta ("Delivery N.° 12"). */
  tipo?: string;
  /** El envío del delivery (va dentro del total). */
  costoEnvio?: number;
  contacto?: string | null;
  telefono?: string | null;
  direccion?: string | null;
  referencia?: string | null;
  /** El salón de la mesa y el DNI del cliente frecuente. */
  salon?: string | null;
  clienteDni?: string | null;
  /** Boleta, factura o nota de crédito (sin nada = nota de venta), y si la venta se anuló. */
  comprobante?: Comprobante | null;
  anulado?: boolean;
  /** El celular del cliente frecuente, para enviarle el documento por WhatsApp. */
  clienteCelular?: string | null;
}

export interface Movimiento {
  id: number;
  tipo: 'INGRESO' | 'EGRESO';
  concepto: string;
  monto: number;
  registradoPor: string;
  creadoEn: string;
}

export interface TotalMetodo {
  metodo: MetodoPago;
  monto: number;
}

/**
 * Todo lo que pasó en el turno. El efectivo esperado es lo que debería haber en el cajón (incluye las propinas en
 * efectivo). Las ventas anuladas (y sus propinas) no suman en el total, en los métodos de pago ni en el efectivo.
 */
export interface ResumenTurno {
  turno: Turno;
  ventas: number;
  /** Lo cobrado, ya con descuentos y sin propinas. */
  totalVentas: number;
  porMetodo: TotalMetodo[];
  /** Lo descontado en las ventas del turno (ya restado de totalVentas). */
  descuentos: number;
  /** Las propinas del turno: van aparte de las ventas. */
  propinas: number;
  propinasPorMetodo: TotalMetodo[];
  ingresos: number;
  egresos: number;
  efectivoEsperado: number;
  /** Cuentas de mesas que todavía no se cobran. */
  cuentasAbiertas: number;
  detalleVentas: Venta[];
  ventasAnuladas: VentaAnulada[];
  movimientos: Movimiento[];
}

export interface EstadoCaja {
  abierta: boolean;
  resumen: ResumenTurno | null;
}

export interface Cobro {
  pedidoId: number;
  ticket: number;
  total: number;
  /** Va aparte del total. */
  propina: number;
  cobradoEn: string;
  /** El cliente frecuente de la venta, o null. */
  cliente: string | null;
  puntosGanados: number;
  puntosCanjeados: number;
  /** Saldo de puntos del cliente después del cobro (null si no hay cliente). */
  saldoPuntos: number | null;
  /** La boleta o factura que salió (null = nota de venta). */
  comprobante?: Comprobante | null;
}

/** Lo opcional de un cobro: propina, cliente frecuente y canje de puntos. */
export interface ExtrasCobro {
  propina?: number;
  metodoPropina?: MetodoPago | null;
  /** El cliente de la venta. Si no se manda: al cobrar toda la cuenta, el de la cuenta; por separado, ninguno. */
  clienteId?: number | null;
  /** Puntos del cliente que se canjean como descuento. */
  puntosCanjear?: number;
  /** Boleta o factura; sin nada, nota de venta. */
  comprobante?: DatosComprobante | null;
}

function cuerpoExtras(extras: ExtrasCobro): Record<string, unknown> {
  const propina = extras.propina ?? 0;
  return {
    propina: propina > 0 ? propina : null,
    metodoPropina: propina > 0 ? (extras.metodoPropina ?? null) : null,
    clienteId: extras.clienteId ?? null,
    puntosCanjear: extras.puntosCanjear && extras.puntosCanjear > 0 ? extras.puntosCanjear : null,
    comprobante: extras.comprobante && extras.comprobante.tipo !== 'NOTA_VENTA' ? extras.comprobante : null,
  };
}

export interface PagoRequest {
  metodo: MetodoPago;
  monto: number;
}

/** Al cobrar por separado: de qué plato de la cuenta y cuántas de sus unidades. */
export interface PlatoParte {
  itemId: number;
  cantidad: number;
}

/** Caja. El restaurante lo decide el servidor según tu sesión, nunca se envía desde aquí. */
@Injectable({ providedIn: 'root' })
export class CajaApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/caja`;

  estado(): Observable<EstadoCaja> {
    return this.http.get<EstadoCaja>(`${this.url}/actual`);
  }

  /** Los últimos turnos cerrados. */
  historial(): Observable<Turno[]> {
    return this.http.get<Turno[]>(`${this.url}/turnos`);
  }

  abrir(montoInicial: number): Observable<ResumenTurno> {
    return this.http.post<ResumenTurno>(`${this.url}/abrir`, { montoInicial });
  }

  movimiento(tipo: 'INGRESO' | 'EGRESO', concepto: string, monto: number): Observable<ResumenTurno> {
    return this.http.post<ResumenTurno>(`${this.url}/movimientos`, { tipo, concepto, monto });
  }

  cerrar(efectivoContado: number, nota: string | null): Observable<Turno> {
    return this.http.post<Turno>(`${this.url}/cerrar`, { efectivoContado, nota });
  }

  /**
   * Cobra la cuenta. Los pagos suman exactamente el total (si la cuenta quedó en 0 no hace falta ninguno).
   * La propina es opcional y va aparte, con su propio método.
   */
  cobrar(pedidoId: number, pagos: PagoRequest[], extras: ExtrasCobro = {}): Observable<Cobro> {
    return this.http.post<Cobro>(`${this.url}/pedidos/${pedidoId}/cobrar`, { pagos, ...cuerpoExtras(extras) });
  }

  /**
   * Cobra por separado una parte de la cuenta (lo que consumió una persona): se vuelve una venta aparte, con su propio
   * ticket, y el resto sigue en la mesa. Los pagos suman exactamente lo que cuesta la parte.
   */
  cobrarParte(pedidoId: number, items: PlatoParte[], pagos: PagoRequest[], extras: ExtrasCobro = {}): Observable<Cobro> {
    return this.http.post<Cobro>(`${this.url}/pedidos/${pedidoId}/cobrar-parte`, {
      items,
      pagos,
      ...cuerpoExtras(extras),
    });
  }

  /** Los datos del ticket de una venta cobrada (para imprimirlo de nuevo). Falla si la venta se anuló. */
  ticket(pedidoId: number): Observable<TicketVenta> {
    return this.http.get<TicketVenta>(`${this.url}/ventas/${pedidoId}/ticket`);
  }

  /** Anula una venta ya cobrada de la caja abierta (solo el administrador). Devuelve el resumen ya actualizado. */
  anularVenta(pedidoId: number, motivo: string, devolverInsumos: boolean): Observable<ResumenTurno> {
    return this.http.post<ResumenTurno>(`${this.url}/ventas/${pedidoId}/anular`, { motivo, devolverInsumos });
  }
}
