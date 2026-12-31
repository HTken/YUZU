import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

export interface ProductoCarta {
  id: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  /** La ruta de la foto en la API (/api/fotos/...), o null. */
  foto: string | null;
  /** Tamaños, extras… que se pueden pedir con el plato. */
  opciones: { nombre: string; minimo: number; maximo: number; opciones: { nombre: string; precio: number }[] }[];
}

export interface CategoriaCarta {
  id: number;
  nombre: string;
  productos: ProductoCarta[];
}

/** La carta pública de una mesa (la que ve el comensal al escanear el QR). */
export interface CartaMesa {
  restaurante: string;
  mesa: string;
  direccion: string | null;
  telefono: string | null;
  categorias: CategoriaCarta[];
}

/** MOZO = "Llamar al mozo"; CUENTA = "Pedir la cuenta". */
export type TipoLlamada = 'MOZO' | 'CUENTA';

/** La dirección completa de una foto de la carta. */
export function urlFoto(ruta: string | null): string | null {
  return ruta ? `${API_URL}${ruta}` : null;
}

/** La carta digital: no necesita sesión, la mesa sale del código del QR. */
@Injectable({ providedIn: 'root' })
export class CartaApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/carta`;

  carta(codigo: string): Observable<CartaMesa> {
    return this.http.get<CartaMesa>(`${this.url}/${encodeURIComponent(codigo)}`);
  }

  llamar(codigo: string, tipo: TipoLlamada): Observable<{ mensaje: string }> {
    return this.http.post<{ mensaje: string }>(`${this.url}/${encodeURIComponent(codigo)}/llamar`, { tipo });
  }
}
