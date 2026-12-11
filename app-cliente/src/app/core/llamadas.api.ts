import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { TipoLlamada } from './carta.api';
import { API_URL } from './config';

/** Un aviso de una mesa para el personal: "Mesa 3 llama al mozo" o "Mesa 3 pide la cuenta". */
export interface LlamadaMesa {
  id: number;
  mesaId: number;
  mesa: string;
  tipo: TipoLlamada;
  texto: string;
  /** UTC (2026-12-12T01:00:00Z). */
  creadaEn: string;
  /** La última vez que el comensal tocó el botón (si insistió, es más nueva que creadaEn). */
  ultimoAvisoEn: string;
  /** Quien atiende la cuenta de esa mesa, o null si la mesa está libre. */
  mozo: string | null;
}

/** Los avisos de las mesas. El restaurante lo decide el servidor según tu sesión. */
@Injectable({ providedIn: 'root' })
export class LlamadasApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/llamadas`;

  pendientes(): Observable<LlamadaMesa[]> {
    return this.http.get<LlamadaMesa[]>(this.url);
  }

  /** "Voy": el aviso desaparece de todas las pantallas. Devuelve los que siguen pendientes. */
  atender(id: number): Observable<LlamadaMesa[]> {
    return this.http.post<LlamadaMesa[]>(`${this.url}/${id}/atender`, {});
  }
}
