import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, map, of, tap } from 'rxjs';

import { API_URL, DOMINIO_BASE } from './config';

export interface LoginRequest {
  subdominio: string;
  usuario: string;
  clave: string;
  /** Código de la app autenticadora. Solo hace falta si el servidor respondió requiere2fa=true. */
  codigoTotp?: string;
}

interface SesionApi {
  expiraEnSegundos: number;
  usuario: string;
  nombre: string;
  rol: string;
  restaurante: string;
  /** La sucursal de esta sesión (su subdominio). */
  subdominio: string;
  /** A cuántas sucursales puede entrar (más de 1 = es el dueño de varias sucursales). */
  sucursales: number;
  /** true = es una sesión del soporte de YUZU, abierta desde la consola. */
  soporte?: boolean;
}

/** Una sucursal a la que puede entrar el dueño (Mejora 12). */
export interface Sucursal {
  id: number;
  nombre: string;
  subdominio: string;
  estado: string;
  plan: string;
  venceEn: string;
  /** La de esta sesión. */
  actual: boolean;
  /** La sucursal principal del grupo. */
  principal: boolean;
}

interface LoginRespuestaApi {
  requiere2fa: boolean;
  sesion: SesionApi | null;
  /** Si entró con un código de respaldo del 2FA: cuántos le quedan. Si no, viene vacío. */
  codigosRespaldoRestantes?: number | null;
}

export interface ResultadoLogin {
  requiere2fa: boolean;
  codigosRespaldoRestantes: number | null;
}

export interface Sesion extends SesionApi {
  /** Momento en que vence el token, en milisegundos desde 1970. */
  expiraEn: number;
}

const CLAVE_ALMACEN = 'yuzu_sesion';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly estado = signal<Sesion | null>(this.leer());

  readonly sesion = this.estado.asReadonly();

  /** Si la dirección es demo.localhost devuelve "demo"; si es localhost (o www) devuelve "". */
  subdominioDelHost(): string {
    const host = window.location.hostname;
    const sufijo = '.' + DOMINIO_BASE;
    const subdominio = host.endsWith(sufijo) ? host.slice(0, -sufijo.length) : '';
    return subdominio === 'www' ? '' : subdominio;
  }

  /**
   * La sucursal en la que está esta pestaña: la del subdominio (demo.localhost → "demo") o, si se entró desde una
   * dirección sin subdominio, la de la sesión. Va en cada pedido al servidor (X-Yuzu-Sucursal) para que use la sesión
   * de esa sucursal: así el dueño puede tener dos sucursales abiertas en dos pestañas sin que se mezclen.
   */
  subdominioActual(): string {
    return this.subdominioDelHost() || this.estado()?.subdominio || '';
  }

  /** Si puede entrar a más de una sucursal (es el dueño de varias). */
  variasSucursales(): boolean {
    return (this.estado()?.sucursales ?? 1) > 1;
  }

  /**
   * Si esta pestaña no tiene la sesión guardada (por ejemplo, el dueño acaba de pasar a otra sucursal, o abrió una
   * pestaña nueva), se la pide al servidor: la cookie de esta sucursal puede seguir vigente.
   */
  restaurar(): Observable<boolean> {
    if (!this.subdominioDelHost()) {
      return of(false);
    }
    return this.http.get<SesionApi>(`${API_URL}/api/auth/sesion`, { withCredentials: true }).pipe(
      tap((s) => this.guardar({ ...s, expiraEn: Date.now() + s.expiraEnSegundos * 1000 })),
      map(() => true),
      catchError(() => of(false)),
    );
  }

  /** Cambia el código de la consola por una sesión de soporte (la de quien estaba antes en esta pestaña se olvida). */
  entrarComoSoporte(codigo: string): Observable<void> {
    this.limpiar();
    return this.http.post<SesionApi>(`${API_URL}/api/auth/soporte`, { codigo }, { withCredentials: true }).pipe(
      tap((s) => this.guardar({ ...s, expiraEn: Date.now() + s.expiraEnSegundos * 1000 })),
      map(() => undefined),
    );
  }

  /** Las sucursales a las que puede entrar quien inició sesión. */
  sucursales(): Observable<Sucursal[]> {
    return this.http.get<Sucursal[]>(`${API_URL}/api/auth/sucursales`, { withCredentials: true });
  }

  /** Deja lista la sesión en otra sucursal (sin volver a escribir la clave) y devuelve su dirección. */
  entrarA(sucursal: Sucursal): Observable<string> {
    return this.http
      .post<SesionApi>(`${API_URL}/api/auth/sucursales/${sucursal.id}/entrar`, {}, { withCredentials: true })
      .pipe(map((s) => this.direccionDe(s.subdominio)));
  }

  /** "http://miraflores.localhost:4200/" en tu PC, "https://miraflores.yuzusato.com/" en internet. */
  direccionDe(subdominio: string): string {
    const puerto = window.location.port ? `:${window.location.port}` : '';
    return `${window.location.protocol}//${subdominio}.${DOMINIO_BASE}${puerto}/`;
  }

  estaAutenticado(): boolean {
    const actual = this.estado();
    if (actual && actual.expiraEn <= Date.now()) {
      this.limpiar();
      return false;
    }
    return actual !== null;
  }

  /** Si requiere2fa viene en true, no se guarda ninguna sesión todavía: hay que reenviar el mismo login
   *  con el código de la app autenticadora en codigoTotp. */
  login(datos: LoginRequest): Observable<ResultadoLogin> {
    return this.http.post<LoginRespuestaApi>(`${API_URL}/api/auth/login`, datos, { withCredentials: true }).pipe(
      tap((r) => {
        if (!r.requiere2fa && r.sesion) {
          this.guardar({ ...r.sesion, expiraEn: Date.now() + r.sesion.expiraEnSegundos * 1000 });
        }
      }),
      map((r) => ({ requiere2fa: r.requiere2fa, codigosRespaldoRestantes: r.codigosRespaldoRestantes ?? null })),
    );
  }

  /** Por qué el servidor cerró la sesión (por ejemplo, la contraseña cambió), para decirlo en el login. */
  private motivoCierre = '';

  /** Lo devuelve una sola vez (el login lo muestra y no vuelve a aparecer). */
  tomarMotivoCierre(): string {
    const motivo = this.motivoCierre;
    this.motivoCierre = '';
    return motivo;
  }

  /** Cierra la sesión; si el servidor dijo por qué la cerró, el login lo muestra. */
  logout(motivo = ''): void {
    this.motivoCierre = motivo;
    // El token vive en una cookie httpOnly: solo el backend puede borrarla.
    this.http.post(`${API_URL}/api/auth/logout`, {}, { withCredentials: true }).subscribe({
      complete: () => this.cerrarSesionLocal(),
      error: () => this.cerrarSesionLocal(),
    });
  }

  private cerrarSesionLocal(): void {
    this.limpiar();
    void this.router.navigateByUrl('/login');
  }

  private guardar(sesion: Sesion): void {
    this.estado.set(sesion);
    try {
      localStorage.setItem(CLAVE_ALMACEN, JSON.stringify(sesion));
    } catch {
      // Sin almacenamiento disponible: la sesión dura solo mientras la pestaña esté abierta.
    }
  }

  private limpiar(): void {
    this.estado.set(null);
    try {
      localStorage.removeItem(CLAVE_ALMACEN);
    } catch {
      // Nada que limpiar.
    }
  }

  private leer(): Sesion | null {
    try {
      const crudo = localStorage.getItem(CLAVE_ALMACEN);
      if (!crudo) {
        return null;
      }
      const sesion = JSON.parse(crudo) as Sesion;
      return sesion.expiraEn > Date.now() ? sesion : null;
    } catch {
      return null;
    }
  }
}
