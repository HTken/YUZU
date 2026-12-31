import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { CatalogoApi } from '../../core/catalogo.api';
import { ClientesApi } from '../../core/clientes.api';
import { DosFactoresApi } from '../../core/dos-factores.api';
import { normalizar } from '../../core/formato';
import { ImpresionApi } from '../../core/impresion.api';
import { MesasApi } from '../../core/mesas.api';
import { NegocioApi } from '../../core/negocio.api';
import { PlanService } from '../../core/plan.service';
import { OpcionesApi } from '../../core/opciones.api';

type Grupo = 'carta' | 'operacion' | 'equipo';

interface Ajuste {
  id: string;
  grupo: Grupo;
  ruta: string;
  titulo: string;
  detalle: string;
  /** Otras palabras con las que alguien lo buscaría. */
  claves: string;
  soloAdmin: boolean;
  /** Trazos del icono (24 x 24). */
  icono: string;
}

/** El dato que se ve a la derecha de cada ajuste ("48 activos"); aviso: algo por completar. */
interface Dato {
  texto: string;
  aviso?: boolean;
}

const GRUPOS: { id: Grupo; titulo: string; detalle: string }[] = [
  { id: 'carta', titulo: 'Carta y salón', detalle: 'Lo que ve el cliente y atiende el mozo' },
  { id: 'operacion', titulo: 'Operación e impresión', detalle: 'Cocina, tickets y datos del negocio' },
  { id: 'equipo', titulo: 'Equipo y cuenta', detalle: 'Accesos, seguridad y suscripción' },
];

const AJUSTES: Ajuste[] = [
  {
    id: 'productos', grupo: 'carta', ruta: '/configuracion/productos', titulo: 'Productos', soloAdmin: false,
    detalle: 'Carta, categorías y precios.', claves: 'platos bebidas fotos carta',
    icono: 'M6 3v7a2 2 0 0 0 4 0V3M8 10v11M17 3c-2 1-3 4-3 7h3v11',
  },
  {
    id: 'toppings', grupo: 'carta', ruta: '/configuracion/toppings', titulo: 'Toppings y opciones', soloAdmin: true,
    detalle: 'Extras, tamaños y cremas que se eligen al pedir.', claves: 'topping extra adicional tamaño presentacion crema termino',
    icono: 'M12 5v14M5 12h14M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20z',
  },
  {
    id: 'mesas', grupo: 'carta', ruta: '/configuracion/mesas', titulo: 'Mesas', soloAdmin: false,
    detalle: 'Salones y mesas del local.', claves: 'salon qr carta digital',
    icono: 'M3 9h18M5 9l-1 11M19 9l1 11M7 14h10M7 4h10v5H7z',
  },
  {
    id: 'puntos', grupo: 'carta', ruta: '/configuracion/puntos', titulo: 'Puntos de clientes', soloAdmin: true,
    detalle: 'Cuántos soles dan 1 punto y cuánto vale al canjearlo.', claves: 'clientes frecuentes descuento fidelidad',
    icono: 'M3 12V4h8l10 10-8 8zM7.5 8.5h.01',
  },
  {
    id: 'impresion', grupo: 'operacion', ruta: '/configuracion/impresion', titulo: 'Comandas, precuenta y ticket',
    soloAdmin: true, detalle: 'Cómo sale cada papel: ancho, letra, copias y logo.',
    claves: 'impresora comanda precuenta ticket logo automatica',
    icono: 'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6',
  },
  {
    id: 'areas', grupo: 'operacion', ruta: '/configuracion/areas', titulo: 'Áreas de preparación', soloAdmin: true,
    detalle: 'Cocina, bar y demás: cada área recibe su comanda.', claves: 'cocina bar parrilla',
    icono: 'M4 11h16v5a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4zM8 8V5M12 8V3M16 8V5',
  },
  {
    id: 'negocio', grupo: 'operacion', ruta: '/configuracion/negocio', titulo: 'Datos del negocio', soloAdmin: true,
    detalle: 'Razón social, RUC, dirección y teléfono en los papeles.', claves: 'ruc direccion empresa',
    icono: 'M3 9l2-5h14l2 5M4 9v11h16V9M9 20v-6h6v6',
  },
  {
    id: 'usuarios', grupo: 'equipo', ruta: '/configuracion/usuarios', titulo: 'Usuarios', soloAdmin: false,
    detalle: 'Quién entra al sistema y qué puede hacer.', claves: 'mozo cajero cocina clave contraseña personal',
    icono: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 14.5a6.5 6.5 0 0 1 3.5 5.5',
  },
  {
    id: 'seguridad', grupo: 'equipo', ruta: '/configuracion/seguridad', titulo: 'Seguridad', soloAdmin: true,
    detalle: 'Verificación en dos pasos y correo de tu cuenta.', claves: '2fa codigo correo autenticadora',
    icono: 'M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6zM8.5 12l2.5 2.5 4.5-4.5',
  },
  {
    id: 'plan', grupo: 'equipo', ruta: '/configuracion/plan', titulo: 'Mi plan', soloAdmin: false,
    detalle: 'Tu plan, vencimiento y lo que incluye.', claves: 'pago suscripcion vence renovar tarjeta',
    icono: 'M12 14a5.5 5.5 0 1 0 0-11 5.5 5.5 0 0 0 0 11zM8.5 13L7 21l5-3 5 3-1.5-8',
  },
];

/** Configuración: los ajustes en tres grupos, con lo más importante de cada uno a la vista y un buscador. */
@Component({
  selector: 'app-configuracion',
  imports: [RouterLink],
  templateUrl: './configuracion.html',
  styleUrl: './configuracion.css',
})
export class Configuracion implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly planes = inject(PlanService);
  private readonly catalogo = inject(CatalogoApi);
  private readonly mesasApi = inject(MesasApi);
  private readonly clientesApi = inject(ClientesApi);
  private readonly impresionApi = inject(ImpresionApi);
  private readonly opcionesApi = inject(OpcionesApi);
  private readonly negocioApi = inject(NegocioApi);
  private readonly dosFactoresApi = inject(DosFactoresApi);

  /** Los datos del negocio y demás los cambia solo el administrador (el servidor también lo exige). */
  protected readonly esAdmin = computed(() => this.auth.sesion()?.rol === 'ADMIN');
  protected readonly busqueda = signal('');

  private readonly datos = signal<Record<string, Dato>>({});

  protected readonly grupos = computed(() => {
    const texto = normalizar(this.busqueda());
    const visibles = AJUSTES.filter(
      (a) =>
        (!a.soloAdmin || this.esAdmin()) &&
        // En una sesión de soporte no hay "Seguridad": el correo y el 2FA son de la cuenta de cada persona.
        !(a.id === 'seguridad' && this.auth.sesion()?.soporte) &&
        (!texto || normalizar(`${a.titulo} ${a.detalle} ${a.claves}`).includes(texto)),
    );
    const datos = this.todosLosDatos();
    return GRUPOS.map((g) => ({
      ...g,
      ajustes: visibles.filter((a) => a.grupo === g.id).map((a) => ({ ...a, dato: datos[a.id] ?? null })),
    })).filter((g) => g.ajustes.length > 0);
  });

  /** Lo que se trajo del servidor más lo que sale del plan (usuarios y días). */
  private readonly todosLosDatos = computed<Record<string, Dato>>(() => {
    const plan = this.planes.plan();
    if (!plan) {
      return this.datos();
    }
    const dias = plan.diasRestantes;
    return {
      ...this.datos(),
      usuarios: { texto: `${plan.usuariosActivos} / ${plan.maxUsuarios}`, aviso: plan.usuariosActivos >= plan.maxUsuarios },
      plan: {
        texto: dias < 0 ? 'Vencido' : dias === 0 ? 'Vence hoy' : `${dias} ${dias === 1 ? 'día' : 'días'}`,
        aviso: dias <= 7,
      },
    };
  });

  ngOnInit(): void {
    this.cargarDatos();
  }

  /** Cada dato se pide por separado: si uno falla, los demás igual se muestran (es solo un resumen). */
  private cargarDatos(): void {
    const poner = (id: string, dato: Dato): void => this.datos.update((d) => ({ ...d, [id]: dato }));
    const sinError = () => {};

    this.catalogo.productos().subscribe({
      next: (lista) => {
        const activos = lista.filter((p) => p.activo).length;
        poner('productos', { texto: `${activos} ${activos === 1 ? 'activo' : 'activos'}`, aviso: activos === 0 });
      },
      error: sinError,
    });
    forkJoin({ salones: this.mesasApi.salones(), mesas: this.mesasApi.mesas() }).subscribe({
      next: ({ salones, mesas }) => {
        const s = salones.filter((x) => x.activo).length;
        const m = mesas.filter((x) => x.activo).length;
        poner('mesas', { texto: `${s} ${s === 1 ? 'salón' : 'salones'} · ${m}`, aviso: m === 0 });
      },
      error: sinError,
    });
    if (!this.esAdmin()) {
      return;
    }
    this.opcionesApi.listar().subscribe({
      next: (grupos) => poner('toppings', { texto: `${grupos.length} ${grupos.length === 1 ? 'grupo' : 'grupos'}` }),
      error: sinError,
    });
    this.clientesApi.programa().subscribe({
      next: (p) => poner('puntos', { texto: p.activo ? `S/ ${p.solesPorPunto} = 1 pt` : 'Apagado' }),
      error: sinError,
    });
    this.impresionApi.formatos().subscribe({
      next: (f) => {
        const ticket = f.formatos.find((x) => x.documento === 'TICKET');
        if (ticket) {
          poner('impresion', { texto: `${ticket.anchoMm} mm${f.logo ? ' · Logo' : ''}` });
        }
      },
      error: sinError,
    });
    this.impresionApi.areas().subscribe({
      next: (areas) => {
        const n = areas.filter((a) => a.activo).length;
        poner('areas', { texto: `${n} ${n === 1 ? 'área' : 'áreas'}` });
      },
      error: sinError,
    });
    this.negocioApi.obtener().subscribe({
      next: (n) => poner('negocio', n.ruc ? { texto: 'Con RUC' } : { texto: 'Sin RUC', aviso: true }),
      error: sinError,
    });
    if (!this.auth.sesion()?.soporte) {
      this.dosFactoresApi.estado().subscribe({
        next: (e) => poner('seguridad', e.activo ? { texto: '2FA activo' } : { texto: '2FA pendiente', aviso: true }),
        error: sinError,
      });
    }
  }
}
