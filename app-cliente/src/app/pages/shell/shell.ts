import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { EnVivo } from '../../core/en-vivo.service';
import { MiPlan, PlanService, textoVencimiento } from '../../core/plan.service';
import { Sonido } from '../../core/sonido';
import { AvisosListos } from './avisos-listos';
import { AvisosLlamadas } from './avisos-llamadas';
import { ElegirSucursal } from './elegir-sucursal';

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterLinkActive, RouterOutlet, AvisosListos, AvisosLlamadas, ElegirSucursal],
  templateUrl: './shell.html',
  styleUrls: ['./shell.css', './shell-en-vivo.css', './shell-plan-cobro.css', './shell-menu-alto.css', './shell-sucursal.css'],
})
export class Shell implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly planes = inject(PlanService);
  protected readonly textoVencimiento = textoVencimiento;
  protected readonly enVivo = inject(EnVivo);
  private readonly sonido = inject(Sonido);
  private readonly destruccion = inject(DestroyRef);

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

  ngOnInit(): void {
    this.planes.cargar();

    // Pantallas en tiempo real: mientras se está dentro del sistema, las pantallas se actualizan solas.
    this.enVivo.conectar();
    this.destruccion.onDestroy(() => this.enVivo.desconectar());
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
