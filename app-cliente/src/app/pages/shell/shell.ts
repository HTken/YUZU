import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { Tema } from '../../core/tema';
import { EnVivo } from '../../core/en-vivo.service';
import { EstacionImpresion } from '../../core/estacion-impresion.service';
import { MiPlan, PlanService, textoVencimiento } from '../../core/plan.service';
import { Sonido } from '../../core/sonido';
import { VentasEnCurso, esRutaDeVentas } from '../../core/ventas';
import { AvisosListos } from './avisos-listos';
import { AvisosLlamadas } from './avisos-llamadas';
import { ElegirSucursal } from './elegir-sucursal';
import { ImpresoraEquipo } from './impresora-equipo';

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterLinkActive, RouterOutlet, AvisosListos, AvisosLlamadas, ElegirSucursal, ImpresoraEquipo],
  templateUrl: './shell.html',
  styleUrls: ['./shell.css', './shell-en-vivo.css', './shell-plan-cobro.css', './shell-menu-alto.css', './shell-sucursal.css', './shell-ventas.css', './shell-soporte.css', './shell-pie.css'],
})
export class Shell implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly tema = inject(Tema);
  protected readonly planes = inject(PlanService);
  protected readonly textoVencimiento = textoVencimiento;
  protected readonly enVivo = inject(EnVivo);
  private readonly sonido = inject(Sonido);
  private readonly destruccion = inject(DestroyRef);

  /** La impresora de este equipo: si está activada, las comandas y precuentas salen solas aquí. */
  protected readonly impresora = inject(EstacionImpresion);

  /** El sonido de los avisos (platos listos y mesas que llaman) en este equipo. */
  protected readonly sonidoAvisos = this.sonido.activado('avisos');

  protected readonly textoEnVivo = computed(() => {
    switch (this.enVivo.estado()) {
      case 'en-vivo':
        return 'En vivo';
      case 'sin-conexion':
        return 'Sin conexión en vivo';
      default:
        return 'Conectando…';
    }
  });

  /** Solo se usa en pantallas angostas, donde el menú se abre y se cierra. */
  protected readonly menuAbierto = signal(false);

  // ------------------------------------------------------------------ grupo "Ventas" del menú

  private readonly router = inject(Router);
  protected readonly ventas = inject(VentasEnCurso);
  /** Si la pantalla actual es un punto de venta (Resumen, Mesas, Para llevar o Reservas). */
  protected readonly enVentas = signal(esRutaDeVentas(this.router.url));
  /** Abierto o cerrado; se recuerda en cada equipo. Al entrar a un punto de venta se abre solo. */
  protected readonly ventasAbierto = signal(this.enVentas() || leerGrupoAbierto());

  protected alternarVentas(): void {
    const abrir = !this.ventasAbierto();
    this.ventasAbierto.set(abrir);
    guardarGrupoAbierto(abrir);
  }

  ngOnInit(): void {
    this.planes.cargar();

    // Pantallas en tiempo real: mientras se está dentro del sistema, las pantallas se actualizan solas.
    this.enVivo.conectar();
    this.destruccion.onDestroy(() => this.enVivo.desconectar());
    this.impresora.iniciar(this.destruccion);

    // Los contadores de Mesas, Para llevar y Reservas (solo quien atiende: cocina no los ve).
    if (this.puede('ADMIN', 'CAJERO', 'MOZO')) {
      this.ventas.seguir(this.destruccion);
    }
    const navegacion = this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe((e) => {
        const dentro = esRutaDeVentas(e.urlAfterRedirects);
        this.enVentas.set(dentro);
        if (dentro) {
          this.ventasAbierto.set(true);
        }
      });
    this.destruccion.onDestroy(() => navegacion.unsubscribe());
  }

  /** Las dos letras del círculo de la tarjeta: "Frankie Ruíz" es FR. */
  protected iniciales(nombre: string | null | undefined): string {
    const palabras = (nombre ?? '').trim().split(/\s+/).filter(Boolean);
    const letras = palabras.length > 1 ? palabras[0][0] + palabras[1][0] : (palabras[0] ?? '').slice(0, 2);
    return letras.toUpperCase();
  }

  protected alternarSonidoAvisos(): void {
    const activar = !this.sonidoAvisos();
    this.sonido.cambiar('avisos', activar);
    if (activar) {
      this.sonido.pitar('listo');
    }
  }

  /** Si el rol de quien inició sesión es uno de los indicados. Sirve para mostrar solo lo que le corresponde. */
  protected puede(...roles: string[]): boolean {
    const rol = this.auth.sesion()?.rol;
    return rol !== undefined && roles.includes(rol);
  }

  protected cerrarMenu(): void {
    this.menuAbierto.set(false);
  }

  protected nivel(p: MiPlan): 'ok' | 'aviso' | 'critico' {
    if (p.estado === 'SUSPENDIDO' || p.diasRestantes < 0) {
      return 'critico';
    }
    if (p.estado === 'EN_GRACIA' || p.diasRestantes <= 7 || p.usuariosActivos >= p.maxUsuarios) {
      return 'aviso';
    }
    return 'ok';
  }
}

const CLAVE_GRUPO_VENTAS = 'yuzu_menu_ventas';

function leerGrupoAbierto(): boolean {
  try {
    return localStorage.getItem(CLAVE_GRUPO_VENTAS) === '1';
  } catch {
    return false;
  }
}

function guardarGrupoAbierto(abierto: boolean): void {
  try {
    localStorage.setItem(CLAVE_GRUPO_VENTAS, abierto ? '1' : '0');
  } catch {
    // Sin almacenamiento: el grupo vuelve cerrado la próxima vez.
  }
}
