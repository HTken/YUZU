import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { ClienteEnCuenta } from './clientes.api';
import { DocumentoImpresion } from './impresion.api';
import { OpcionElegida } from './opciones.api';
import { API_URL } from './config';

export type EstadoItem = 'PENDIENTE' | 'ENVIADO' | 'LISTO' | 'SERVIDO' | 'ANULADO';

/** PORCENTAJE: el valor es el porcentaje (10 = 10 %). MONTO: el valor es en soles. */
export type TipoDescuento = 'PORCENTAJE' | 'MONTO';

export interface ItemPedido {
  id: number;
  productoId: number;
  nombre: string;
  precioUnitario: number;
  cantidad: number;
  nota: string | null;
  /** PENDIENTE = aún en la mesa; ENVIADO = en cocina; LISTO = listo para servir; SERVIDO = ya en la mesa. */
  estado: EstadoItem;
  /** Precio por cantidad, sin descuento. */
  subtotal: number;
  /** Lo que se le descuenta a este plato (0 si no tiene descuento). */
  descuento: number;
  descuentoTipo: TipoDescuento | null;
  descuentoValor: number | null;
  descuentoMotivo: string | null;
  /** Quién dio el descuento. */
  descuentoPor: string | null;
  /** Los toppings elegidos (su precio ya está en precioUnitario). */
  opciones: OpcionElegida[];
}

/** MESA (en el salón), PARA_LLEVAR o DELIVERY. */
export type TipoPedido = 'MESA' | 'PARA_LLEVAR' | 'DELIVERY';

/** Etapa de un pedido para llevar o delivery. EN_CAMINO es solo de delivery. */
export type EtapaEntrega = 'EN_PREPARACION' | 'LISTO' | 'EN_CAMINO' | 'ENTREGADO';

/** Los datos de un pedido para llevar o delivery. Las fechas en hora UTC (2026-11-18T07:05:12Z), o null. */
export interface Entrega {
  /** El número para llamar el pedido; empieza en 1 cada día. */
  numeroOrden: number;
  etapa: EtapaEntrega;
  contactoNombre: string;
  contactoTelefono: string | null;
  direccion: string | null;
  referencia: string | null;
  /** Suma al total de la cuenta. */
  costoEnvio: number;
  /** Si paga en efectivo al recibir: con cuánto paga. */
  pagaCon: number | null;
  repartidor: string | null;
  nota: string | null;
  listoEn: string | null;
  enCaminoEn: string | null;
  entregadoEn: string | null;
  /** Enlace de Google o Apple Maps, o "lat,lng", que mandó el cliente. */
  ubicacion?: string | null;
}

/** Un pedido para llevar o delivery en el tablero. */
export interface PedidoLlevar {
  id: number;
  tipo: TipoPedido;
  /** "Para llevar N.° 12" o "Delivery N.° 13". */
  etiqueta: string;
  /** ABIERTO (por cobrar) o PAGADO. */
  estado: string;
  mozo: string;
  abiertoEn: string;
  entrega: Entrega;
  /** El nombre del cliente frecuente, o null. */
  cliente: string | null;
  /** Lo que cuesta (con envío y descuentos), o lo cobrado si ya se pagó. */
  total: number;
  productos: number;
  pendientes: number;
  enCocina: number;
  listos: number;
}

/** Crear un pedido para llevar o delivery (con tipo), o cambiar sus datos de entrega (sin tipo). */
export interface EntregaRequest {
  tipo?: TipoPedido;
  contactoNombre: string;
  contactoTelefono: string | null;
  direccion: string | null;
  referencia: string | null;
  costoEnvio: number;
  pagaCon: number | null;
  nota: string | null;
  clienteId?: number | null;
  ubicacion?: string | null;
}

/** Una mesa unida a la cuenta, además de la principal. */
export interface MesaUnida {
  id: number;
  nombre: string;
}

export interface Pedido {
  id: number;
  /** La mesa principal de la cuenta; null en para llevar y delivery. */
  mesaId: number | null;
  mesa: string;
  salon: string;
  estado: string;
  mozo: string;
  /** Fecha en formato 2026-11-18T07:05:12Z (hora UTC). */
  abiertoEn: string;
  tipo: TipoPedido;
  /** Cómo se llama en pantalla: "Mesa 1" o "Delivery N.° 12". */
  etiqueta: string;
  /** Datos de entrega (null en los de mesa). */
  entrega: Entrega | null;
  /** Las otras mesas que ocupa la cuenta (vacío si es una sola). */
  mesasUnidas: MesaUnida[];
  /** El cliente frecuente de la cuenta, o null. */
  cliente: ClienteEnCuenta | null;
  items: ItemPedido[];
  /** Lo pedido sin descuentos (sin contar lo anulado). */
  subtotal: number;
  /** La suma de los descuentos de cada plato. */
  descuentoItems: number;
  /** El descuento a toda la cuenta, ya calculado (se aplica después del de cada plato). */
  descuentoCuenta: number;
  descuentoTipo: TipoDescuento | null;
  descuentoValor: number | null;
  descuentoMotivo: string | null;
  descuentoPor: string | null;
  /** Lo que se cobra: subtotal menos todos los descuentos, más el envío si es delivery. */
  total: number;
  /** Cuántos productos faltan por enviar a cocina. */
  pendientes: number;
  /** La precuenta entregada (la mesa está "Por cobrar"), o null. */
  precuenta: { en: string; por: string } | null;
}

/** Un descuento a un plato o a toda la cuenta. Solo el administrador puede darlo (el servidor lo exige). */
export interface DescuentoRequest {
  tipo: TipoDescuento;
  valor: number;
  motivo: string | null;
}

/** Lo mínimo de cada cuenta abierta, para pintar el mapa de mesas. */
export interface PedidoResumen {
  id: number;
  mesaId: number;
  mozo: string;
  abiertoEn: string;
  total: number;
  productos: number;
  pendientes: number;
  /** Platos que cocina todavía prepara. */
  enCocina: number;
  /** Platos listos para que el mozo los sirva. */
  listos: number;
  /** Ids de las otras mesas que ocupa esta cuenta: en el mapa también se ven ocupadas. */
  mesasUnidas: number[];
  /** Cuándo se entregó la precuenta ("Por cobrar"), o null. */
  precuentaEn: string | null;
  /** Si ya se envió algo a cocina (si no, todavía se está tomando el pedido). */
  conComanda: boolean;
}

export interface ItemRequest {
  productoId: number;
  cantidad: number;
  nota: string | null;
  /** Los ids de los toppings elegidos. */
  opciones?: number[];
}

export interface ItemActualizar {
  cantidad: number;
  nota: string | null;
  /** Si no va, se conservan los toppings. */
  opciones?: number[];
}

/**
 * Completa lo que un servidor con una versión anterior todavía no manda (por ejemplo, las mesas unidas), para que
 * una pantalla nunca se rompa por un dato que falta: se toma como "no hay".
 */
export function normalizarPedido(p: Pedido): Pedido {
  return {
    ...p,
    mesasUnidas: p.mesasUnidas ?? [],
    items: (p.items ?? []).map((i) => ({ ...i, opciones: i.opciones ?? [] })),
    cliente: p.cliente ?? null,
    tipo: p.tipo ?? 'MESA',
    etiqueta: p.etiqueta ?? p.mesa,
    entrega: p.entrega ?? null,
    precuenta: p.precuenta ?? null,
  };
}

export function normalizarResumen(p: PedidoResumen): PedidoResumen {
  return { ...p, mesasUnidas: p.mesasUnidas ?? [], precuentaEn: p.precuentaEn ?? null, conComanda: p.conComanda ?? true };
}

/** Pedidos de salón. El restaurante lo decide el servidor según tu sesión, nunca se envía desde aquí. */
@Injectable({ providedIn: 'root' })
export class PedidosApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/pedidos`;

  /** Saca la precuenta: la mesa queda "Por cobrar" y el documento entra a la cola de la impresora de caja. */
  precuenta(id: number): Observable<{ pedido: Pedido; documento: DocumentoImpresion }> {
    return this.http
      .post<{ pedido: Pedido; documento: DocumentoImpresion }>(`${this.url}/${id}/precuenta`, {})
      .pipe(map((r) => ({ ...r, pedido: normalizarPedido(r.pedido) })));
  }

  abiertos(): Observable<PedidoResumen[]> {
    return this.http.get<PedidoResumen[]>(`${this.url}/abiertos`).pipe(map((lista) => lista.map(normalizarResumen)));
  }

  obtener(id: number): Observable<Pedido> {
    return this.http.get<Pedido>(`${this.url}/${id}`).pipe(map(normalizarPedido));
  }

  /** Abre la cuenta de una mesa. Si ya había una abierta, devuelve esa misma. */
  abrir(mesaId: number): Observable<Pedido> {
    return this.http.post<Pedido>(this.url, { mesaId }).pipe(map(normalizarPedido));
  }

  agregar(pedidoId: number, datos: ItemRequest): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/items`, datos).pipe(map(normalizarPedido));
  }

  actualizar(pedidoId: number, itemId: number, datos: ItemActualizar): Observable<Pedido> {
    return this.http.put<Pedido>(`${this.url}/${pedidoId}/items/${itemId}`, datos).pipe(map(normalizarPedido));
  }

  quitar(pedidoId: number, itemId: number): Observable<Pedido> {
    return this.http.delete<Pedido>(`${this.url}/${pedidoId}/items/${itemId}`).pipe(map(normalizarPedido));
  }

  enviar(pedidoId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/enviar`, {}).pipe(map(normalizarPedido));
  }

  anular(pedidoId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/anular`, {}).pipe(map(normalizarPedido));
  }

  /** El mozo marca un plato como servido. */
  servir(pedidoId: number, itemId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/items/${itemId}/servir`, {}).pipe(map(normalizarPedido));
  }

  /** El mozo marca como servido todo lo que está listo. */
  servirListos(pedidoId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/servir`, {}).pipe(map(normalizarPedido));
  }

  anularItem(pedidoId: number, itemId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/items/${itemId}/anular`, {}).pipe(map(normalizarPedido));
  }

  /** El tablero de para llevar y delivery: lo que falta entregar y lo entregado hoy. */
  /** La dirección del local (para la ruta del delivery) y la clave del mapa de Google ("" si no hay). */
  origen(): Observable<{ direccion: string; claveMapa: string }> {
    return this.http.get<{ direccion: string; claveMapa: string }>(`${API_URL}/api/pedidos/origen`);
  }

  sinMesa(): Observable<PedidoLlevar[]> {
    return this.http.get<PedidoLlevar[]>(`${this.url}/llevar`);
  }

  /** Crea un pedido para llevar o delivery, vacío, con su número de orden del día. */
  crearSinMesa(datos: EntregaRequest): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/llevar`, datos).pipe(map(normalizarPedido));
  }

  editarEntrega(pedidoId: number, datos: EntregaRequest): Observable<Pedido> {
    return this.http.put<Pedido>(`${this.url}/${pedidoId}/entrega`, datos).pipe(map(normalizarPedido));
  }

  /** Pasa el pedido a otra etapa. El repartidor solo hace falta para mandarlo "en camino". */
  cambiarEtapa(pedidoId: number, etapa: EtapaEntrega, repartidor: string | null = null): Observable<PedidoLlevar> {
    return this.http.post<PedidoLlevar>(`${this.url}/${pedidoId}/etapa`, { etapa, repartidor });
  }

  /** Pasa la cuenta a otra mesa libre. Las mesas que tenía unidas siguen unidas. */
  mover(pedidoId: number, mesaId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/mover`, { mesaId }).pipe(map(normalizarPedido));
  }

  /** Une otra mesa a la cuenta. Si esa mesa tenía su propia cuenta, las dos cuentas se juntan en una. */
  juntar(pedidoId: number, mesaId: number): Observable<Pedido> {
    return this.http.post<Pedido>(`${this.url}/${pedidoId}/juntar`, { mesaId }).pipe(map(normalizarPedido));
  }

  /** Separa una mesa unida: vuelve a quedar libre. Los platos se quedan en la cuenta. */
  separarMesa(pedidoId: number, mesaId: number): Observable<Pedido> {
    return this.http.delete<Pedido>(`${this.url}/${pedidoId}/mesas/${mesaId}`).pipe(map(normalizarPedido));
  }

  /** Pone un cliente frecuente en la cuenta (reemplaza al que hubiera). */
  asignarCliente(pedidoId: number, clienteId: number): Observable<Pedido> {
    return this.http.put<Pedido>(`${this.url}/${pedidoId}/cliente`, { clienteId }).pipe(map(normalizarPedido));
  }

  quitarCliente(pedidoId: number): Observable<Pedido> {
    return this.http.delete<Pedido>(`${this.url}/${pedidoId}/cliente`).pipe(map(normalizarPedido));
  }

  /** Descuento a toda la cuenta (reemplaza al que hubiera). Solo el administrador. */
  descuentoCuenta(pedidoId: number, datos: DescuentoRequest): Observable<Pedido> {
    return this.http.put<Pedido>(`${this.url}/${pedidoId}/descuento`, datos).pipe(map(normalizarPedido));
  }

  quitarDescuentoCuenta(pedidoId: number): Observable<Pedido> {
    return this.http.delete<Pedido>(`${this.url}/${pedidoId}/descuento`).pipe(map(normalizarPedido));
  }

  /** Descuento a un plato (reemplaza al que hubiera). Solo el administrador. */
  descuentoItem(pedidoId: number, itemId: number, datos: DescuentoRequest): Observable<Pedido> {
    return this.http.put<Pedido>(`${this.url}/${pedidoId}/items/${itemId}/descuento`, datos).pipe(map(normalizarPedido));
  }

  quitarDescuentoItem(pedidoId: number, itemId: number): Observable<Pedido> {
    return this.http.delete<Pedido>(`${this.url}/${pedidoId}/items/${itemId}/descuento`).pipe(map(normalizarPedido));
  }
}
