import { Routes } from '@angular/router';

import { authGuard } from './core/auth.guard';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () => import('./pages/login/login').then((m) => m.Login),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/shell/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () =>
          import('./pages/restaurantes/restaurantes').then((m) => m.Restaurantes),
      },
      {
        path: 'planes',
        loadComponent: () => import('./pages/planes/planes').then((m) => m.Planes),
      },
      {
        path: 'cuenta',
        loadComponent: () => import('./pages/cuenta/cuenta').then((m) => m.Cuenta),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
