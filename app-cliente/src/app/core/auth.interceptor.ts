import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';

import { AuthService } from './auth.service';
import { API_URL } from './config';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);

  const esApi = req.url.startsWith(API_URL);
  const esLogin = req.url.endsWith('/api/auth/login');
  const esLogout = req.url.endsWith('/api/auth/logout');

  // El token viaja en una cookie httpOnly: el navegador la manda solo si la petición pide "credentials". Cada sucursal
  // tiene su propia cookie: el encabezado le dice al servidor de qué sucursal es esta pantalla.
  const sucursal = auth.subdominioActual();
  const peticion = esApi
    ? req.clone({ withCredentials: true, setHeaders: sucursal ? { 'X-Yuzu-Sucursal': sucursal } : {} })
    : req;

  return next(peticion).pipe(
    catchError((err: HttpErrorResponse) => {
      // Token vencido o inválido: se cierra la sesión y vuelve al login (con el motivo, si el servidor lo dijo).
      if (err.status === 401 && esApi && !esLogin && !esLogout) {
        const mensaje: unknown = err.error?.mensaje;
        auth.logout(typeof mensaje === 'string' ? mensaje : '');
      }
      return throwError(() => err);
    }),
  );
};
