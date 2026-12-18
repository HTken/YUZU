import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { API_URL } from './config';

/** El correo de la cuenta propia (MiCorreoDto del backend). */
export interface MiCorreo {
  correo: string | null;
  /** Si lo confirmó con el código que le llegó: solo así puede recuperar su contraseña. */
  confirmado: boolean;
  confirmadoEn: string | null;
  /** El correo al que se mandó un código que todavía no escribe (aún no está guardado en la cuenta). */
  pendiente: string | null;
  pendienteVenceEn: string | null;
  /** Si YUZU puede mandar correos (si no, no tiene sentido pedir un código). */
  correoConfigurado: boolean;
}

/**
 * "Olvidé mi contraseña" (sin sesión) y el correo de la cuenta propia (Configuración > Seguridad). Los códigos llegan
 * por correo: 6 números, sirven 15 minutos y una sola vez.
 */
@Injectable({ providedIn: 'root' })
export class CorreoCuentaApi {
  private readonly http = inject(HttpClient);

  /** Siempre responde el mismo mensaje, exista o no el usuario. */
  pedirCodigoRecuperacion(subdominio: string, usuario: string): Observable<string> {
    return this.http
      .post<{ mensaje: string }>(`${API_URL}/api/auth/recuperar/pedir`, { subdominio, usuario })
      .pipe(map((r) => r.mensaje));
  }

  recuperar(subdominio: string, usuario: string, codigo: string, claveNueva: string): Observable<string> {
    return this.http
      .post<{ mensaje: string }>(`${API_URL}/api/auth/recuperar/cambiar`, { subdominio, usuario, codigo, claveNueva })
      .pipe(map((r) => r.mensaje));
  }

  miCorreo(): Observable<MiCorreo> {
    return this.http.get<MiCorreo>(`${API_URL}/api/usuarios/mi-correo`);
  }

  /** Manda un código a ese correo. No se guarda en la cuenta hasta confirmarlo. */
  pedirCodigoCorreo(correo: string): Observable<MiCorreo> {
    return this.http.post<MiCorreo>(`${API_URL}/api/usuarios/mi-correo/codigo`, { correo });
  }

  confirmarCorreo(codigo: string): Observable<MiCorreo> {
    return this.http.post<MiCorreo>(`${API_URL}/api/usuarios/mi-correo/confirmar`, { codigo });
  }
}
