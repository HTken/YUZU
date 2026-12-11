import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';

import { AuthService } from './auth.service';

/**
 * Sin sesión guardada en esta pestaña, primero pregunta al servidor si la cookie de esta sucursal sigue vigente (el
 * dueño que acaba de pasar de una sucursal a otra no tiene que volver a escribir su clave); si no, al login.
 */
export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.estaAutenticado()) {
    return true;
  }
  return auth.restaurar().pipe(map((ok) => (ok ? true : router.createUrlTree(['/login']))));
};
