import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';
import { forkJoin } from 'rxjs';

import { soles } from '../../core/formato';
import { Mesa, MesasApi, Salon } from '../../core/mesas.api';
import { Pedido, PedidoResumen, PedidosApi } from '../../core/pedidos.api';

/** MOVER: la cuenta pasa a otra mesa libre. JUNTAR: otra mesa queda unida a la cuenta (si tenía cuenta, se juntan). */
export type ModoMesas = 'MOVER' | 'JUNTAR';

/** Lo que pasó: la cuenta ya cambiada y un mensaje para mostrar. */
export interface CambioDeMesa {
  pedido: Pedido;
  mensaje: string;
}

type EstadoOpcion = 'LIBRE' | 'CON_CUENTA' | 'UNIDA_A_OTRA' | 'DE_ESTA_CUENTA';

interface OpcionMesa {
  mesa: Mesa;
  estado: EstadoOpcion;
  /** Texto corto del estado para mostrar debajo del nombre. */
  detalle: string;
  /** La cuenta abierta de esa mesa, si tiene una propia. */
  cuenta: PedidoResumen | null;
  disponible: boolean;
}

interface GrupoOpciones {
  salon: Salon;
  opciones: OpcionMesa[];
}

/**
 * La ventana para mover la cuenta a otra mesa o juntar mesas. Muestra las mesas del local con su estado; solo se
 * pueden elegir las que sirven para lo que se quiere hacer. El servidor vuelve a revisar todo al confirmar.
 */
@Component({
  selector: 'app-mesas-cuenta',
  templateUrl: './mesas-cuenta.html',
  styleUrls: ['./pedido.css', './mesas-cuenta.css'],
})
export class MesasCuenta {
  private readonly mesasApi = inject(MesasApi);
  private readonly pedidosApi = inject(PedidosApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  /** Se movió o se juntó: la pantalla de la mesa se actualiza. */
  readonly listo = output<CambioDeMesa>();

  protected readonly soles = soles;

  protected readonly modo = signal<ModoMesas>('MOVER');
  protected readonly pedido = signal<Pedido | null>(null);
  protected readonly cargando = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly elegida = signal<OpcionMesa | null>(null);

  private readonly salones = signal<Salon[]>([]);
  private readonly mesas = signal<Mesa[]>([]);
  private readonly abiertos = signal<PedidoResumen[]>([]);

  protected readonly grupos = computed<GrupoOpciones[]>(() => {
    const pedido = this.pedido();
    if (!pedido) {
      return [];
    }
    const nombres = new Map(this.mesas().map((m) => [m.id, m.nombre]));
    const propias = new Map(this.abiertos().map((p) => [p.mesaId, p]));
    const unidas = new Map<number, PedidoResumen>();
    for (const p of this.abiertos()) {
      for (const id of p.mesasUnidas) {
        unidas.set(id, p);
      }
    }

    return this.salones()
      .filter((s) => s.activo)
      .map((salon) => ({
        salon,
        opciones: this.mesas()
          .filter((m) => m.activo && m.salonId === salon.id)
          .map((mesa) => this.opcion(mesa, pedido, propias.get(mesa.id) ?? null, unidas.get(mesa.id) ?? null, nombres)),
      }))
      .filter((g) => g.opciones.length > 0);
  });

  protected readonly hayDisponibles = computed(() => this.grupos().some((g) => g.opciones.some((o) => o.disponible)));

  /** Abre la ventana para la cuenta y carga cómo están las mesas ahora. */
  abrir(modo: ModoMesas, pedido: Pedido): void {
    this.modo.set(modo);
    this.pedido.set(pedido);
    this.elegida.set(null);
    this.error.set('');
    this.ocupado.set(false);
    this.cargando.set(true);
    this.dialogo().nativeElement.showModal();

    forkJoin({
      salones: this.mesasApi.salones(),
      mesas: this.mesasApi.mesas(),
      abiertos: this.pedidosApi.abiertos(),
    }).subscribe({
      next: ({ salones, mesas, abiertos }) => {
        this.salones.set(salones);
        this.mesas.set(mesas);
        this.abiertos.set(abiertos);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(this.textoError(e, 'No se pudieron cargar las mesas. Revisa tu conexión e inténtalo de nuevo.'));
      },
    });
  }

  protected elegir(opcion: OpcionMesa): void {
    if (opcion.disponible) {
      this.elegida.set(opcion);
      this.error.set('');
    }
  }

  protected cancelar(): void {
    this.dialogo().nativeElement.close();
  }

  protected confirmar(): void {
    const pedido = this.pedido();
    const opcion = this.elegida();
    if (!pedido || !opcion || this.ocupado()) {
      return;
    }
    const nombre = opcion.mesa.nombre;
    const mover = this.modo() === 'MOVER';
    const peticion = mover
      ? this.pedidosApi.mover(pedido.id, opcion.mesa.id)
      : this.pedidosApi.juntar(pedido.id, opcion.mesa.id);
    const mensaje = mover
      ? `La cuenta pasó a la ${nombre}.`
      : opcion.estado === 'CON_CUENTA'
        ? `Se juntaron las cuentas: lo de la ${nombre} ya está en esta cuenta.`
        : `La ${nombre} quedó unida a esta cuenta.`;

    this.error.set('');
    this.ocupado.set(true);
    peticion.subscribe({
      next: (actualizado) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.listo.emit({ pedido: actualizado, mensaje });
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(this.textoError(e, 'No se pudo completar. Revisa tu conexión e inténtalo de nuevo.'));
      },
    });
  }

  private opcion(
    mesa: Mesa,
    pedido: Pedido,
    propia: PedidoResumen | null,
    unidaA: PedidoResumen | null,
    nombres: Map<number, string>,
  ): OpcionMesa {
    const mover = this.modo() === 'MOVER';
    if (mesa.id === pedido.mesaId || pedido.mesasUnidas.some((u) => u.id === mesa.id) || unidaA?.id === pedido.id) {
      return { mesa, estado: 'DE_ESTA_CUENTA', detalle: 'Es de esta cuenta', cuenta: null, disponible: false };
    }
    if (unidaA) {
      const principal = nombres.get(unidaA.mesaId) ?? 'otra mesa';
      return { mesa, estado: 'UNIDA_A_OTRA', detalle: `Unida a ${principal}`, cuenta: null, disponible: false };
    }
    if (propia) {
      return {
        mesa,
        estado: 'CON_CUENTA',
        detalle: `Ocupada · ${soles(propia.total)}`,
        cuenta: propia,
        disponible: !mover,
      };
    }
    return { mesa, estado: 'LIBRE', detalle: 'Libre', cuenta: null, disponible: true };
  }

  private textoError(e: HttpErrorResponse, porDefecto: string): string {
    if (e.error?.mensaje) {
      return e.error.mensaje;
    }
    return e.status === 403 ? 'Tu rol no tiene permiso para hacer esto.' : porDefecto;
  }
}
