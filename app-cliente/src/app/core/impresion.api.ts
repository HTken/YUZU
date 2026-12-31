import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';
import { AnchoTicket, Negocio } from './negocio.api';
import { OpcionElegida } from './opciones.api';

export type Documento = 'COMANDA' | 'PRECUENTA' | 'TICKET';
export type Letra = 'NORMAL' | 'GRANDE' | 'MUY_GRANDE';

/** Cómo sale un documento. ocultos: los datos que no se imprimen. */
export interface Formato {
  documento: Documento;
  anchoMm: AnchoTicket;
  letra: Letra;
  copias: number;
  titulo: string | null;
  mensaje: string | null;
  ocultos: string[];
  /** Comanda: si sale sola al enviar a cocina (en los equipos con la impresora activada). */
  automatica: boolean;
  /** Qué secciones van grandes o en negrita: "CABECERA_GRANDE", "TOTAL_NEGRITA"… */
  estilos: string[];
  /** Porcentaje de IGV que se desglosa en la precuenta y el ticket; null = no se muestra. */
  igv: number | null;
}

export interface Formatos {
  formatos: Formato[];
  /** La imagen como "data:image/jpeg;base64,...", o null. */
  logo: string | null;
  negocio: Negocio;
  /** Cómo viene cada documento, para "Volver a lo de fábrica". */
  fabrica: Formato[];
}

export type FormatoRequest = Omit<Formato, 'documento'>;

/** Un área de preparación. id 0 es la Cocina, que siempre está. */
export interface Area {
  id: number;
  nombre: string;
  activo: boolean;
  /** Cuántas categorías de la carta se preparan ahí. */
  categorias: number;
}

export interface LineaComanda {
  cantidad: number;
  nombre: string;
  nota: string | null;
  /** Para agrupar en el papel (las comandas antiguas no lo traen). */
  categoria?: string | null;
  categoriaOrden?: number | null;
  /** El precio unitario; solo se imprime si el formato lo pide. */
  precio?: number | null;
  opciones?: OpcionElegida[] | null;
}

export type TipoPedido = 'MESA' | 'PARA_LLEVAR' | 'DELIVERY';

export interface Comanda {
  numero: number | null;
  area: string;
  /** "Mesa 1" o "Delivery N.° 4". */
  etiqueta: string;
  salon: string | null;
  mozo: string;
  /** A nombre de quién (para llevar y delivery). */
  contacto: string | null;
  hora: string;
  items: LineaComanda[];
  tipo?: TipoPedido | null;
  telefono?: string | null;
  direccion?: string | null;
  referencia?: string | null;
  /** La observación del pedido para llevar o delivery. */
  observacion?: string | null;
}

export interface LineaPrecuenta {
  cantidad: number;
  nombre: string;
  nota: string | null;
  precioUnitario: number;
  importe: number;
  descuento: number;
  opciones?: OpcionElegida[] | null;
}

export interface Precuenta {
  etiqueta: string;
  salon: string | null;
  mozo: string;
  cliente: string | null;
  hora: string;
  /** 1 la primera; desde 2 sale marcada como copia. */
  vez: number;
  items: LineaPrecuenta[];
  subtotal: number;
  descuentos: number;
  envio: number;
  total: number;
  tipo?: TipoPedido | null;
  clienteDni?: string | null;
  contacto?: string | null;
  telefono?: string | null;
  direccion?: string | null;
  referencia?: string | null;
}

/** Algo por imprimir: viene con el formato de ahora y los datos del negocio. */
export interface DocumentoImpresion {
  id: number;
  tipo: 'COMANDA' | 'ANULACION' | 'PRECUENTA';
  /** 0 = Cocina; null en una precuenta. */
  areaId: number | null;
  copia: boolean;
  creadoEn: string;
  formato: Formato;
  negocio: Negocio;
  logo: string | null;
  comanda: Comanda | null;
  precuenta: Precuenta | null;
}

/** Una comanda (o aviso de anulación) de una cuenta, para verla y reimprimirla. */
export interface ImpresionResumen {
  id: number;
  tipo: 'COMANDA' | 'ANULACION';
  numero: number | null;
  areaId: number;
  area: string;
  creadoEn: string;
  creadoPor: string;
  items: LineaComanda[];
}

/** Formatos, áreas y la cola de impresión. El restaurante lo decide el servidor según tu sesión. */
@Injectable({ providedIn: 'root' })
export class ImpresionApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/impresiones`;
  private readonly urlFormatos = `${API_URL}/api/formatos`;
  private readonly urlAreas = `${API_URL}/api/areas`;

  formatos(): Observable<Formatos> {
    return this.http.get<Formatos>(this.urlFormatos);
  }

  guardarFormato(documento: Documento, datos: FormatoRequest): Observable<Formatos> {
    return this.http.put<Formatos>(`${this.urlFormatos}/${documento}`, datos);
  }

  subirLogo(imagen: Blob): Observable<{ logo: string | null }> {
    const datos = new FormData();
    datos.append('logo', imagen, 'logo.jpg');
    return this.http.post<{ logo: string | null }>(`${this.urlFormatos}/logo`, datos);
  }

  quitarLogo(): Observable<{ logo: string | null }> {
    return this.http.delete<{ logo: string | null }>(`${this.urlFormatos}/logo`);
  }

  areas(): Observable<Area[]> {
    return this.http.get<Area[]>(this.urlAreas);
  }

  crearArea(nombre: string): Observable<Area[]> {
    return this.http.post<Area[]>(this.urlAreas, { nombre });
  }

  cambiarArea(id: number, nombre: string, activo: boolean): Observable<Area[]> {
    return this.http.put<Area[]>(`${this.urlAreas}/${id}`, { nombre, activo });
  }

  /** La hora del servidor: desde cuándo empieza a imprimir un equipo, sin depender de su reloj. */
  ahora(): Observable<{ ahora: string }> {
    return this.http.get<{ ahora: string }>(`${this.url}/ahora`);
  }

  /** Lo que un equipo con impresora todavía tiene que sacar. */
  pendientes(areas: number[], precuentas: boolean, desde: string | null): Observable<DocumentoImpresion[]> {
    let params = new HttpParams().set('areas', areas.join(',')).set('precuentas', precuentas);
    if (desde) {
      params = params.set('desde', desde);
    }
    return this.http.get<DocumentoImpresion[]>(`${this.url}/pendientes`, { params });
  }

  /** El servidor la marca como sacada; falla con 409 si otro equipo la tomó antes. */
  tomar(id: number): Observable<void> {
    return this.http.post<void>(`${this.url}/${id}/tomar`, {});
  }

  deLaCuenta(pedidoId: number): Observable<ImpresionResumen[]> {
    return this.http.get<ImpresionResumen[]>(this.url, { params: { pedidoId } });
  }

  documento(id: number): Observable<DocumentoImpresion> {
    return this.http.get<DocumentoImpresion>(`${this.url}/${id}`);
  }

  /** Vuelve a ponerla en la cola de la impresora de su área. */
  reimprimir(id: number): Observable<DocumentoImpresion> {
    return this.http.post<DocumentoImpresion>(`${this.url}/${id}/reimprimir`, {});
  }
}
