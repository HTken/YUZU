import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

/** Lo que salió hoy de cocina; minutos = null si todavía no salió nada. */
export interface CocinaHoy {
  platos: number;
  minutos: number | null;
}

@Injectable({ providedIn: 'root' })
export class InicioApi {
  private readonly http = inject(HttpClient);

  cocinaHoy(): Observable<CocinaHoy> {
    return this.http.get<CocinaHoy>(`${API_URL}/api/inicio/cocina`);
  }
}
