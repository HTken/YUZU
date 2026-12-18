import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

/** Lo que Mi cuenta muestra de la cuenta propia (CuentaPlataformaDto del backend). */
export interface CuentaPlataforma {
  usuario: string;
  nombre: string;
  /** Cuándo cambió su contraseña desde Mi cuenta (UTC, ISO). Vacío si nunca la cambió. */
  claveCambiadaEn: string | null;
}

@Injectable({ providedIn: 'root' })
export class CuentaApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/plataforma/cuenta`;

  cuenta(): Observable<CuentaPlataforma> {
    return this.http.get<CuentaPlataforma>(this.url);
  }

  /**
   * Cambia la contraseña. El backend responde con una cookie de sesión nueva (esta sesión sigue abierta) y las otras
   * sesiones abiertas de esta cuenta dejan de servir.
   */
  cambiarClave(claveActual: string, claveNueva: string): Observable<CuentaPlataforma> {
    return this.http.post<CuentaPlataforma>(`${this.url}/clave`, { claveActual, claveNueva });
  }
}
