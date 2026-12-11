import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

export interface TotpEstado {
  activo: boolean;
  /** Cuántos códigos de respaldo le quedan sin usar (0 si el 2FA está apagado). */
  codigosRestantes: number;
  /** Si el soporte de YUZU le quitó el 2FA desde la consola (perdió el celular): cuándo (ISO, UTC) y quién. */
  quitadoEn: string | null;
  quitadoPor: string | null;
}

/** El secreto no queda guardado hasta que se confirma con un código (ver activar()). */
export interface TotpSetup {
  secreto: string;
  otpauthUrl: string;
}

/** Los códigos de respaldo recién creados: se muestran una sola vez. */
export interface CodigosRespaldo {
  codigos: string[];
}

@Injectable({ providedIn: 'root' })
export class DosFactoresApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/usuarios/2fa`;

  estado(): Observable<TotpEstado> {
    return this.http.get<TotpEstado>(this.url);
  }

  iniciar(): Observable<TotpSetup> {
    return this.http.post<TotpSetup>(`${this.url}/iniciar`, {});
  }

  /** Lo activa y devuelve los 10 códigos de respaldo. */
  activar(secreto: string, codigo: string): Observable<CodigosRespaldo> {
    return this.http.post<CodigosRespaldo>(`${this.url}/activar`, { secreto, codigo });
  }

  /** Códigos de respaldo nuevos: los anteriores dejan de servir. */
  nuevosCodigos(): Observable<CodigosRespaldo> {
    return this.http.post<CodigosRespaldo>(`${this.url}/codigos-respaldo`, {});
  }

  desactivar(): Observable<TotpEstado> {
    return this.http.post<TotpEstado>(`${this.url}/desactivar`, {});
  }
}
