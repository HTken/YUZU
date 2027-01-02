import { Routes } from '@angular/router';

import { authGuard } from './core/auth.guard';
import { soloRoles } from './core/rol.guard';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () => import('./pages/login/login').then((m) => m.Login),
  },
  {
    // El soporte de YUZU entra desde la consola con un código de un solo uso.
    path: 'soporte',
    loadComponent: () => import('./pages/soporte/soporte').then((m) => m.Soporte),
  },
  {
    // "Olvidé mi contraseña": sin sesión; el código llega al correo confirmado.
    path: 'recuperar',
    loadComponent: () => import('./pages/recuperar/recuperar').then((m) => m.Recuperar),
  },
  {
    // La carta digital del comensal (QR de cada mesa): pública, sin iniciar sesión.
    path: 'carta/:codigo',
    loadComponent: () => import('./pages/carta/carta').then((m) => m.CartaPublica),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/shell/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        loadComponent: () => import('./pages/inicio/inicio').then((m) => m.Inicio),
      },
      {
        // Ventas > Resumen: cómo están ahora las mesas, los pedidos para llevar y las reservas.
        path: 'ventas',
        canActivate: [soloRoles('ADMIN', 'CAJERO', 'MOZO')],
        loadComponent: () => import('./pages/ventas/ventas').then((m) => m.Ventas),
      },
      {
        path: 'mesas',
        children: [
          {
            path: '',
            pathMatch: 'full',
            loadComponent: () => import('./pages/salon/salon').then((m) => m.SalonMesas),
          },
          {
            path: ':mesaId',
            loadComponent: () => import('./pages/salon/pedido').then((m) => m.PedidoMesa),
          },
        ],
      },
      {
        path: 'cocina',
        loadComponent: () => import('./pages/cocina/cocina').then((m) => m.Cocina),
      },
      {
        path: 'caja',
        loadComponent: () => import('./pages/caja/caja').then((m) => m.Caja),
      },
      {
        // Boletas, facturas y notas de las ventas (se entra desde la franja del plan).
        path: 'comprobantes',
        canActivate: [soloRoles('ADMIN', 'CAJERO')],
        loadComponent: () => import('./pages/comprobantes/comprobantes').then((m) => m.Comprobantes),
      },
      {
        path: 'inventario',
        children: [
          {
            path: '',
            pathMatch: 'full',
            loadComponent: () => import('./pages/inventario/inventario').then((m) => m.Inventario),
          },
          {
            path: 'recetas',
            loadComponent: () => import('./pages/inventario/recetas').then((m) => m.Recetas),
          },
        ],
      },
      {
        path: 'llevar',
        canActivate: [soloRoles('ADMIN', 'CAJERO', 'MOZO')],
        children: [
          {
            path: '',
            pathMatch: 'full',
            loadComponent: () => import('./pages/llevar/llevar').then((m) => m.Llevar),
          },
          {
            path: ':pedidoId',
            loadComponent: () => import('./pages/salon/pedido').then((m) => m.PedidoMesa),
          },
        ],
      },
      {
        path: 'reservas',
        canActivate: [soloRoles('ADMIN', 'CAJERO', 'MOZO')],
        loadComponent: () => import('./pages/reservas/reservas').then((m) => m.Reservas),
      },
      {
        path: 'clientes',
        canActivate: [soloRoles('ADMIN', 'CAJERO', 'MOZO')],
        loadComponent: () => import('./pages/clientes/clientes').then((m) => m.Clientes),
      },
      {
        path: 'compras',
        canActivate: [soloRoles('ADMIN')],
        loadComponent: () => import('./pages/compras/compras').then((m) => m.Compras),
      },
      {
        path: 'compras/nueva',
        canActivate: [soloRoles('ADMIN')],
        loadComponent: () => import('./pages/compras/compra-nueva').then((m) => m.CompraNueva),
      },
      {
        path: 'informes',
        canActivate: [soloRoles('ADMIN')],
        loadComponent: () => import('./pages/informes/informes').then((m) => m.Informes),
      },
      {
        path: 'informes/:informe',
        canActivate: [soloRoles('ADMIN')],
        loadComponent: () => import('./pages/informes/informe').then((m) => m.Informe),
      },
      {
        path: 'configuracion',
        children: [
          {
            path: '',
            pathMatch: 'full',
            loadComponent: () =>
              import('./pages/configuracion/configuracion').then((m) => m.Configuracion),
          },
          {
            path: 'usuarios',
            loadComponent: () =>
              import('./pages/configuracion/usuarios/usuarios').then((m) => m.Usuarios),
          },
          {
            path: 'plan',
            loadComponent: () => import('./pages/configuracion/plan/plan').then((m) => m.Plan),
          },
          {
            // La carta y lo que va con ella, en pestañas.
            path: 'productos',
            loadComponent: () =>
              import('./pages/configuracion/catalogo/catalogo').then((m) => m.Catalogo),
            children: [
              {
                path: '',
                pathMatch: 'full',
                loadComponent: () =>
                  import('./pages/configuracion/productos/productos').then((m) => m.Productos),
              },
              {
                path: 'insumos',
                canActivate: [soloRoles('ADMIN', 'CAJERO', 'COCINA')],
                data: { enProductos: true },
                loadComponent: () => import('./pages/inventario/inventario').then((m) => m.Inventario),
              },
              // La receta ahora está dentro de cada plato.
              { path: 'recetas', redirectTo: '' },
              {
                path: 'toppings',
                canActivate: [soloRoles('ADMIN')],
                loadComponent: () => import('./pages/configuracion/toppings/toppings').then((m) => m.Toppings),
              },
            ],
          },
          {
            path: 'mesas',
            loadComponent: () => import('./pages/configuracion/mesas/mesas').then((m) => m.Mesas),
          },
          {
            path: 'mesas/qr',
            canActivate: [soloRoles('ADMIN')],
            loadComponent: () =>
              import('./pages/configuracion/mesas/codigos-qr').then((m) => m.CodigosQrMesas),
          },
          {
            path: 'negocio',
            canActivate: [soloRoles('ADMIN')],
            loadComponent: () =>
              import('./pages/configuracion/negocio/negocio').then((m) => m.DatosNegocio),
          },
          {
            path: 'impresion',
            canActivate: [soloRoles('ADMIN')],
            loadComponent: () =>
              import('./pages/configuracion/impresion/impresion').then((m) => m.FormatosImpresion),
          },
          {
            path: 'areas',
            canActivate: [soloRoles('ADMIN')],
            loadComponent: () => import('./pages/configuracion/areas/areas').then((m) => m.Areas),
          },
          // Toppings estaba aquí antes de ser una pestaña de Productos.
          { path: 'toppings', redirectTo: 'productos/toppings' },
          {
            path: 'puntos',
            canActivate: [soloRoles('ADMIN')],
            loadComponent: () => import('./pages/configuracion/puntos/puntos').then((m) => m.ConfigPuntos),
          },
          {
            path: 'seguridad',
            canActivate: [soloRoles('ADMIN')],
            loadComponent: () =>
              import('./pages/configuracion/seguridad/seguridad').then((m) => m.Seguridad),
          },
        ],
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
