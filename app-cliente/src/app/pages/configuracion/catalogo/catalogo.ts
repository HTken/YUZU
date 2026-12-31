import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AuthService } from '../../../core/auth.service';

interface Pestana {
  ruta: string;
  nombre: string;
  /** Quién la ve; null = cualquiera que entre a Productos. */
  roles: string[] | null;
  /** Trazos del icono (24 x 24). */
  icono: string;
}

const PESTANAS: Pestana[] = [
  {
    ruta: '/configuracion/productos', nombre: 'Platos y bebidas', roles: null,
    icono: 'M4 3v5a2.5 2.5 0 0 0 5 0V3M6.5 3v18M12.5 9h8l-1.2 12h-5.6zM16 9l1.5-6h3',
  },
  {
    ruta: '/configuracion/productos/insumos', nombre: 'Insumos', roles: ['ADMIN', 'CAJERO', 'COCINA'],
    icono: 'M5 3h4v4l1.5 2.5V21h-7V9.5L5 7zM12.5 15h9a4.5 4.5 0 0 1-9 0zM17 15l2.5-6',
  },
  {
    ruta: '/configuracion/productos/recetas', nombre: 'Recetas', roles: ['ADMIN'],
    icono: 'M5 5a2 2 0 0 1 2-2h12v15H7a2 2 0 0 0-2 2zM5 20a1 1 0 0 0 1 1h13v-3M9 8h6M9 12h4',
  },
  {
    ruta: '/configuracion/productos/toppings', nombre: 'Toppings', roles: ['ADMIN'],
    icono: 'M12 3a9 9 0 1 0 9 9 3 3 0 0 1-3.5-3.5A3 3 0 0 1 14 5a3 3 0 0 1-2-2zM8 10h.01M8.5 15.5h.01M13 12h.01M14 17h.01',
  },
];

/** Productos: la carta y lo que va con ella (insumos, recetas y toppings), en pestañas sin salir de la pantalla. */
@Component({
  selector: 'app-catalogo',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './catalogo.html',
  styleUrl: './catalogo.css',
})
export class Catalogo {
  private readonly auth = inject(AuthService);

  protected readonly pestanas = computed(() => {
    const rol = this.auth.sesion()?.rol ?? '';
    return PESTANAS.filter((p) => p.roles === null || p.roles.includes(rol));
  });
}
