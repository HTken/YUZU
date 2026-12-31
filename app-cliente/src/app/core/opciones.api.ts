import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

/** Una opción ya elegida en un plato pedido. Su precio va sumado en el precio unitario del plato. */
export interface OpcionElegida {
  id: number;
  grupo: string;
  nombre: string;
  precio: number;
}

export interface Opcion {
  id: number;
  nombre: string;
  /** Lo que se suma al precio del plato (0 = sin costo). */
  precio: number;
  /** false = agotada: no se ofrece. */
  activo: boolean;
}

/** Un grupo de toppings u opciones ("Extras", "Tamaño") con los platos donde se ofrece. */
export interface GrupoOpciones {
  id: number;
  nombre: string;
  /** 0 = opcional. */
  minimo: number;
  /** 1 = solo una. */
  maximo: number;
  opciones: Opcion[];
  productoIds: number[];
}

export interface GrupoRequest {
  nombre: string;
  minimo: number;
  maximo: number;
  opciones: { id: number | null; nombre: string; precio: number; activo: boolean }[];
  productoIds: number[];
}

/** Los grupos que se ofrecen en un plato: solo los que tienen algo disponible. */
export function gruposDelPlato(grupos: readonly GrupoOpciones[], productoId: number): GrupoOpciones[] {
  return grupos
    .filter((g) => g.productoIds.includes(productoId))
    .map((g) => ({ ...g, opciones: g.opciones.filter((o) => o.activo) }))
    .filter((g) => g.opciones.length > 0);
}

/** "Elige 1", "Opcional · hasta 3"… */
export function reglaDeGrupo(minimo: number, maximo: number): string {
  const cuantas = maximo === 1 ? (minimo === 1 ? 'Elige 1' : 'Máximo 1') : `Hasta ${maximo}`;
  if (minimo === 0) {
    return `Opcional · ${cuantas.toLowerCase()}`;
  }
  return maximo === 1 ? cuantas : `Elige al menos ${minimo} · hasta ${maximo}`;
}

/** Los toppings de la carta. El restaurante lo decide el servidor según tu sesión. */
@Injectable({ providedIn: 'root' })
export class OpcionesApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/opciones`;

  listar(): Observable<GrupoOpciones[]> {
    return this.http.get<GrupoOpciones[]>(this.url);
  }

  crear(grupo: GrupoRequest): Observable<GrupoOpciones[]> {
    return this.http.post<GrupoOpciones[]>(this.url, grupo);
  }

  actualizar(id: number, grupo: GrupoRequest): Observable<GrupoOpciones[]> {
    return this.http.put<GrupoOpciones[]>(`${this.url}/${id}`, grupo);
  }

  eliminar(id: number): Observable<GrupoOpciones[]> {
    return this.http.delete<GrupoOpciones[]>(`${this.url}/${id}`);
  }
}
