import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

export interface RestauranteResumen {
  id: number;
  nombre: string;
  subdominio: string;
  estado: string;
  planId: number;
  plan: string;
  /** Fecha en formato 2026-12-14. */
  venceEn: string;
  diasRestantes: number;
  usuariosActivos: number;
  maxUsuarios: number;
}

export interface PlanInfo {
  id: number;
  codigo: string;
  nombre: string;
  precioMensual: number;
  maxUsuarios: number;
  maxProductos: number;
  maxMesas: number;
  maxInsumos: number;
  activo: boolean;
}

export interface ResultadoVencimientos {
  aGracia: number;
  suspendidos: number;
  /** A cuántos restaurantes se les avisó por correo que su plan vence pronto (sin cambiar de estado). */
  avisados: number;
}

export interface RestauranteCrear {
  nombre: string;
  subdominio: string;
  planId: number;
  diasDePrueba: number;
  adminUsuario: string;
  adminNombre: string;
  adminClave: string;
}

/** Un administrador de un restaurante, para ayudarlo si perdió el celular con la verificación en dos pasos. */
export interface AdministradorRestaurante {
  id: number;
  usuario: string;
  nombre: string;
  email: string | null;
  activo: boolean;
  dosFactores: boolean;
  codigosRestantes: number;
  /** Si está bloqueado por intentos fallidos: hasta cuándo (ISO, UTC). */
  bloqueadoHasta: string | null;
  /** Si ya se le quitó el 2FA desde la consola: cuándo (ISO, UTC) y quién. */
  dosFactoresQuitadoEn: string | null;
  dosFactoresQuitadoPor: string | null;
}

@Injectable({ providedIn: 'root' })
export class PlataformaApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/plataforma`;

  planes(): Observable<PlanInfo[]> {
    return this.http.get<PlanInfo[]>(`${this.url}/planes`);
  }

  restaurantes(): Observable<RestauranteResumen[]> {
    return this.http.get<RestauranteResumen[]>(`${this.url}/restaurantes`);
  }

  crear(datos: RestauranteCrear): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes`, datos);
  }

  cambiarPlan(id: number, planId: number): Observable<RestauranteResumen> {
    return this.http.put<RestauranteResumen>(`${this.url}/restaurantes/${id}/plan`, { planId });
  }

  suspender(id: number): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes/${id}/suspender`, {});
  }

  reactivar(id: number): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes/${id}/reactivar`, {});
  }

  renovar(
    id: number,
    meses: number,
    metodo: string,
    referencia: string | null,
  ): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes/${id}/renovar`, {
      meses,
      metodo,
      referencia,
    });
  }

  administradores(restauranteId: number): Observable<AdministradorRestaurante[]> {
    return this.http.get<AdministradorRestaurante[]>(`${this.url}/restaurantes/${restauranteId}/administradores`);
  }

  /** Le quita la verificación en dos pasos (y lo desbloquea si estaba bloqueado por intentos fallidos). */
  quitarDosFactores(restauranteId: number, usuarioId: number): Observable<AdministradorRestaurante> {
    return this.http.post<AdministradorRestaurante>(
      `${this.url}/restaurantes/${restauranteId}/administradores/${usuarioId}/quitar-2fa`,
      {},
    );
  }

  revisarVencimientos(): Observable<ResultadoVencimientos> {
    return this.http.post<ResultadoVencimientos>(`${this.url}/vencimientos/procesar`, {});
  }
}
