import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { EnVivo, hayVentanaAbierta } from '../../core/en-vivo.service';
import { Mesa, MesasApi, Salon } from '../../core/mesas.api';
import { PedidoResumen, PedidosApi } from '../../core/pedidos.api';
import { etiquetaDia, hoyLima, sumarDias } from '../../core/periodo';
import { Reserva, ReservasApi } from '../../core/reservas.api';
import {
  aunATiempo,
  enlaceWhatsApp,
  horaReserva,
  partesEnLima,
  textoEstado,
  textoMesas,
  textoPersonas,
} from '../../core/reservas';
import { ReservaForm } from './reserva-form';

/** Una mesa en la ventana "Llegó": si está libre u ocupada ahora mismo. */
interface MesaParaSentar {
  mesa: Mesa;
  libre: boolean;
  estado: string;
}

interface Confirmacion {
  titulo: string;
  mensaje: string;
  boton: string;
  accion: () => void;
}

/** Reservas de mesas: las del día, tomar una nueva, cambiarla, cancelarla y sentar al cliente cuando llega. */
@Component({
  selector: 'app-reservas',
  imports: [RouterLink, ReservaForm],
  templateUrl: './reservas.html',
  styleUrls: ['../caja/caja.css', './reservas.css'],
})
export class Reservas implements OnInit {
  private readonly api = inject(ReservasApi);
  private readonly mesasApi = inject(MesasApi);
  private readonly pedidosApi = inject(PedidosApi);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly enVivo = inject(EnVivo);
  private readonly destruccion = inject(DestroyRef);
  private readonly formulario = viewChild.required(ReservaForm);
  private readonly dialogoSentar = viewChild.required<ElementRef<HTMLDialogElement>>('dlgSentar');
  private readonly dialogoConfirmar = viewChild.required<ElementRef<HTMLDialogElement>>('dlgConfirmar');

  protected readonly horaReserva = horaReserva;
  protected readonly textoEstado = textoEstado;
  protected readonly textoMesas = textoMesas;
  protected readonly textoPersonas = textoPersonas;
  protected readonly etiquetaDia = etiquetaDia;

  protected readonly hoy = signal(hoyLima());
  protected readonly dia = signal(hoyLima());
  protected readonly reservas = signal<Reserva[]>([]);
  private readonly mesas = signal<Mesa[]>([]);
  private readonly salones = signal<Salon[]>([]);
  private readonly abiertos = signal<PedidoResumen[]>([]);

  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly error = signal('');
  protected readonly aviso = signal('');
  /** La reserva en la que se está haciendo algo (para desactivar sus botones). */
  protected readonly ocupado = signal<number | null>(null);

  protected readonly confirmacion = signal<Confirmacion | null>(null);

  // ---- ventana "Llegó"
  protected readonly sentando = signal<Reserva | null>(null);
  protected readonly mesasSentar = signal<number[]>([]);
  protected readonly errorSentar = signal('');

  /** Las activas primero (por hora); las canceladas al final. */
  protected readonly lista = computed(() => {
    const todas = this.reservas();
    return [...todas.filter((r) => r.estado !== 'CANCELADA'), ...todas.filter((r) => r.estado === 'CANCELADA')];
  });

  protected readonly resumen = computed(() => {
    const vigentes = this.reservas().filter((r) => r.estado !== 'CANCELADA');
    return {
      reservas: vigentes.length,
      personas: vigentes.reduce((suma, r) => suma + r.personas, 0),
      pendientes: vigentes.filter((r) => r.estado === 'PENDIENTE').length,
      llegaron: vigentes.filter((r) => r.estado === 'LLEGO').length,
    };
  });

  /** Las mesas activas con su estado de ahora, para elegir dónde se sienta. */
  protected readonly mesasParaSentar = computed<MesaParaSentar[]>(() => {
    const propias = new Set(this.abiertos().map((p) => p.mesaId));
    const unidas = new Set(this.abiertos().flatMap((p) => p.mesasUnidas));
    const orden = new Map(this.salones().map((s, i) => [s.id, i]));
    return this.mesas()
      .filter((m) => m.activo)
      .sort((a, b) => (orden.get(a.salonId) ?? 0) - (orden.get(b.salonId) ?? 0))
      .map((mesa) => {
        const ocupada = propias.has(mesa.id) || unidas.has(mesa.id);
        return { mesa, libre: !ocupada, estado: ocupada ? 'Ocupada' : 'Libre' };
      });
  });

  ngOnInit(): void {
    this.cargar();
    // En vivo: si otro equipo toma, cambia o sienta una reserva, la lista se actualiza sola.
    this.enVivo.alCambiar(['RESERVAS', 'PEDIDOS'], this.destruccion, () => this.cargar(true), () => !hayVentanaAbierta());
    // Cada minuto: así las que pasan su hora se ven "No llegó" sin tocar nada.
    const reloj = setInterval(() => {
      this.hoy.set(hoyLima());
      if (!hayVentanaAbierta()) {
        this.cargar(true);
      }
    }, 60000);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  protected cargar(silencioso = false): void {
    if (!silencioso) {
      this.cargando.set(true);
      this.errorCarga.set('');
    }
    forkJoin({
      reservas: this.api.delDia(this.dia()),
      mesas: this.mesasApi.mesas(),
      salones: this.mesasApi.salones(),
      abiertos: this.pedidosApi.abiertos(),
    }).subscribe({
      next: ({ reservas, mesas, salones, abiertos }) => {
        this.reservas.set(reservas);
        this.mesas.set(mesas);
        this.salones.set(salones);
        this.abiertos.set(abiertos);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        if (!silencioso) {
          this.errorCarga.set(this.textoError(e, 'No se pudieron cargar las reservas. Revisa tu conexión e inténtalo de nuevo.'));
        }
      },
    });
  }

  // ---------------------------------------------------------------------- días

  protected irA(dia: string): void {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(dia)) {
      return;
    }
    this.dia.set(dia);
    this.limpiarMensajes();
    this.cargar();
  }

  protected moverDia(cambio: number): void {
    this.irA(sumarDias(this.dia(), cambio));
  }

  protected nombreDelDia(): string {
    const dia = this.dia();
    if (dia === this.hoy()) {
      return 'Hoy';
    }
    if (dia === sumarDias(this.hoy(), 1)) {
      return 'Mañana';
    }
    if (dia === sumarDias(this.hoy(), -1)) {
      return 'Ayer';
    }
    return etiquetaDia(dia);
  }

  // ----------------------------------------------------------- tomar y cambiar

  protected nueva(): void {
    this.limpiarMensajes();
    const dia = this.dia() < this.hoy() ? this.hoy() : this.dia();
    this.formulario().abrirNueva(dia, this.mesas(), this.salones());
  }

  protected editar(r: Reserva): void {
    this.limpiarMensajes();
    this.formulario().abrirEditar(r, this.mesas(), this.salones());
  }

  protected alGuardar(r: Reserva): void {
    this.aviso.set(`Reserva de ${r.nombre} guardada: ${horaReserva(r.fechaHora)}, ${textoPersonas(r.personas)}.`);
    // Si la reserva es de otro día, se pasa a ese día para verla.
    const dia = partesEnLima(r.fechaHora).fecha;
    if (dia !== this.dia()) {
      this.dia.set(dia);
    }
    this.cargar(true);
  }

  protected whatsApp(r: Reserva): string | null {
    return enlaceWhatsApp(r, this.auth.sesion()?.restaurante ?? 'el restaurante');
  }

  protected puedeRecuperar(r: Reserva): boolean {
    return r.estado === 'CANCELADA' && aunATiempo(r);
  }

  protected cancelar(r: Reserva): void {
    this.confirmar({
      titulo: 'Cancelar la reserva',
      mensaje: `¿Cancelar la reserva de ${r.nombre} (${horaReserva(r.fechaHora)}, ${textoPersonas(r.personas)})? Sus mesas quedan libres para otra reserva.`,
      boton: 'Sí, cancelar',
      accion: () => this.cambiarEstado(r, 'CANCELADA', `Se canceló la reserva de ${r.nombre}.`),
    });
  }

  protected noLlego(r: Reserva): void {
    this.confirmar({
      titulo: 'No llegó',
      mensaje: `¿Marcar que ${r.nombre} no llegó? Su mesa deja de verse reservada. Si llega después, igual puedes usar «Llegó».`,
      boton: 'Sí, no llegó',
      accion: () => this.cambiarEstado(r, 'NO_LLEGO', `Se marcó que ${r.nombre} no llegó.`),
    });
  }

  protected recuperar(r: Reserva): void {
    this.cambiarEstado(r, 'PENDIENTE', `La reserva de ${r.nombre} volvió a quedar pendiente.`);
  }

  private cambiarEstado(r: Reserva, estado: 'CANCELADA' | 'NO_LLEGO' | 'PENDIENTE', mensaje: string): void {
    this.limpiarMensajes();
    this.ocupado.set(r.id);
    this.api.cambiarEstado(r.id, estado).subscribe({
      next: () => {
        this.ocupado.set(null);
        this.aviso.set(mensaje);
        this.cargar(true);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(null);
        this.error.set(this.textoError(e, 'No se pudo cambiar la reserva. Revisa tu conexión e inténtalo de nuevo.'));
      },
    });
  }

  // --------------------------------------------------------------------- llegó

  /** Abre la ventana para elegir dónde se sienta (ya vienen elegidas las mesas de la reserva que estén libres). */
  protected llego(r: Reserva): void {
    this.limpiarMensajes();
    this.errorSentar.set('');
    this.sentando.set(r);
    const libres = new Set(this.mesasParaSentar().filter((m) => m.libre).map((m) => m.mesa.id));
    this.mesasSentar.set(r.mesas.map((m) => m.id).filter((id) => libres.has(id)));
    if (r.mesas.length > 0 && this.mesasSentar().length < r.mesas.length) {
      this.errorSentar.set('Alguna mesa de la reserva está ocupada ahora. Elige otra o espera a que se libere.');
    }
    this.dialogoSentar().nativeElement.showModal();
  }

  protected elegidaParaSentar(id: number): boolean {
    return this.mesasSentar().includes(id);
  }

  protected posicionParaSentar(id: number): number {
    return this.mesasSentar().indexOf(id) + 1;
  }

  protected alternarParaSentar(m: MesaParaSentar): void {
    if (!m.libre) {
      return;
    }
    this.errorSentar.set('');
    this.mesasSentar.update((ids) => (ids.includes(m.mesa.id) ? ids.filter((id) => id !== m.mesa.id) : [...ids, m.mesa.id]));
  }

  protected cerrarSentar(): void {
    this.dialogoSentar().nativeElement.close();
  }

  protected sentar(): void {
    const r = this.sentando();
    if (!r || this.ocupado() !== null) {
      return;
    }
    if (this.mesasSentar().length === 0) {
      this.errorSentar.set('Elige al menos una mesa libre.');
      return;
    }
    this.errorSentar.set('');
    this.ocupado.set(r.id);
    this.api.llego(r.id, this.mesasSentar()).subscribe({
      next: (llegada) => {
        this.ocupado.set(null);
        this.dialogoSentar().nativeElement.close();
        void this.router.navigate(['/mesas', llegada.mesaId], {
          state: { aviso: `${r.nombre} llegó: se abrió su cuenta en ${textoMesas(llegada.reserva)}.` },
        });
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(null);
        this.errorSentar.set(this.textoError(e, 'No se pudo abrir la cuenta. Revisa tu conexión e inténtalo de nuevo.'));
        this.cargar(true);
      },
    });
  }

  // ------------------------------------------------------------------- ayudas

  private confirmar(c: Confirmacion): void {
    this.confirmacion.set(c);
    this.dialogoConfirmar().nativeElement.showModal();
  }

  protected cancelarConfirmacion(): void {
    this.dialogoConfirmar().nativeElement.close();
  }

  protected aceptarConfirmacion(): void {
    const c = this.confirmacion();
    this.dialogoConfirmar().nativeElement.close();
    c?.accion();
  }

  private limpiarMensajes(): void {
    this.error.set('');
    this.aviso.set('');
  }

  private textoError(e: HttpErrorResponse, porDefecto: string): string {
    if (e.error?.mensaje) {
      return e.error.mensaje;
    }
    return e.status === 403 ? 'Tu rol no tiene acceso a las reservas.' : porDefecto;
  }
}
