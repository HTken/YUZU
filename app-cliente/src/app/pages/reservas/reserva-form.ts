import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';

import { ClienteEnCuenta, ClientesApi } from '../../core/clientes.api';
import { Mesa, Salon } from '../../core/mesas.api';
import { Reserva, ReservaRequest, ReservasApi } from '../../core/reservas.api';
import { isoDeLima, partesEnLima } from '../../core/reservas';
import { ElegirCliente } from '../salon/elegir-cliente';

interface GrupoDeMesas {
  salon: string;
  mesas: Mesa[];
}

const PERSONAS_MAXIMO = 200;
const MESAS_MAXIMO = 10;

/**
 * La ventana para tomar una reserva o cambiarla: día y hora, cuántas personas, a nombre de quién (o un cliente
 * frecuente), teléfono, mesas (opcional, una o varias) y una nota. Guarda por su cuenta y avisa con "guardada".
 */
@Component({
  selector: 'app-reserva-form',
  imports: [ElegirCliente],
  templateUrl: './reserva-form.html',
  styleUrls: ['../salon/pedido.css', './reserva-form.css'],
})
export class ReservaForm {
  private readonly api = inject(ReservasApi);
  private readonly clientesApi = inject(ClientesApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly ventanaCliente = viewChild.required(ElegirCliente);

  readonly guardada = output<Reserva>();

  protected readonly editando = signal<Reserva | null>(null);
  protected readonly mesas = signal<Mesa[]>([]);
  private readonly salones = signal<Salon[]>([]);

  protected readonly fecha = signal('');
  protected readonly hora = signal('');
  protected readonly personas = signal('2');
  protected readonly nombre = signal('');
  protected readonly telefono = signal('');
  protected readonly nota = signal('');
  protected readonly cliente = signal<ClienteEnCuenta | null>(null);
  /** Las mesas elegidas, en el orden en que se tocaron (la primera es la principal). */
  protected readonly elegidas = signal<number[]>([]);

  protected readonly intento = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');

  /** Las mesas activas, por salón (solo salones activos, en su orden). */
  protected readonly grupos = computed<GrupoDeMesas[]>(() => {
    const orden = this.salones().filter((s) => s.activo);
    return orden
      .map((s) => ({ salon: s.nombre, mesas: this.mesas().filter((m) => m.activo && m.salonId === s.id) }))
      .filter((g) => g.mesas.length > 0);
  });

  protected readonly capacidadElegida = computed(() =>
    this.mesas()
      .filter((m) => this.elegidas().includes(m.id))
      .reduce((suma, m) => suma + m.capacidad, 0),
  );

  protected readonly numeroPersonas = computed(() => Number(this.personas()));

  /** Lo que falta o está mal, campo por campo. Son las mismas reglas que revisa el servidor. */
  protected readonly errores = computed(() => {
    const e: Record<string, string> = {};
    if (!/^\d{4}-\d{2}-\d{2}$/.test(this.fecha())) {
      e['fecha'] = 'Elige el día';
    }
    if (!/^\d{2}:\d{2}$/.test(this.hora())) {
      e['hora'] = 'Elige la hora';
    }
    const n = this.numeroPersonas();
    if (!Number.isInteger(n) || n < 1 || n > PERSONAS_MAXIMO) {
      e['personas'] = `De 1 a ${PERSONAS_MAXIMO} personas`;
    }
    if (this.nombre().trim().length < 2) {
      e['nombre'] = 'Escribe a nombre de quién es la reserva';
    }
    const tel = this.telefono().replace(/[\s()+.-]+/g, '');
    if (tel !== '' && !/^\d{7,12}$/.test(tel)) {
      e['telefono'] = 'Solo números (de 7 a 12)';
    }
    return e;
  });

  protected readonly hayErrores = computed(() => Object.keys(this.errores()).length > 0);

  /** Para tomar una reserva nueva en ese día (de Lima). */
  abrirNueva(dia: string, mesas: Mesa[], salones: Salon[]): void {
    this.editando.set(null);
    this.mesas.set(mesas);
    this.salones.set(salones);
    this.fecha.set(dia);
    this.hora.set('20:00');
    this.personas.set('2');
    this.nombre.set('');
    this.telefono.set('');
    this.nota.set('');
    this.cliente.set(null);
    this.elegidas.set([]);
    this.abrir();
  }

  /** Para cambiar una reserva pendiente. */
  abrirEditar(reserva: Reserva, mesas: Mesa[], salones: Salon[]): void {
    const { fecha, hora } = partesEnLima(reserva.fechaHora);
    this.editando.set(reserva);
    this.mesas.set(mesas);
    this.salones.set(salones);
    this.fecha.set(fecha);
    this.hora.set(hora);
    this.personas.set(String(reserva.personas));
    this.nombre.set(reserva.nombre);
    this.telefono.set(reserva.telefono ?? '');
    this.nota.set(reserva.nota ?? '');
    this.cliente.set(reserva.cliente ? { ...reserva.cliente, puntos: 0 } : null);
    this.elegidas.set(reserva.mesas.map((m) => m.id));
    this.abrir();
  }

  private abrir(): void {
    this.intento.set(false);
    this.error.set('');
    this.ocupado.set(false);
    this.dialogo().nativeElement.showModal();
  }

  protected escribir(campo: 'fecha' | 'hora' | 'personas' | 'nombre' | 'telefono' | 'nota', texto: string): void {
    this[campo].set(texto);
  }

  protected sumarPersonas(cambio: number): void {
    const actual = Number.isInteger(this.numeroPersonas()) ? this.numeroPersonas() : 0;
    this.personas.set(String(Math.min(PERSONAS_MAXIMO, Math.max(1, actual + cambio))));
  }

  protected mostrarError(campo: string): string {
    return this.intento() ? (this.errores()[campo] ?? '') : '';
  }

  protected elegida(mesa: Mesa): boolean {
    return this.elegidas().includes(mesa.id);
  }

  /** 1 = la principal (ahí se abre la cuenta al llegar). */
  protected posicion(mesa: Mesa): number {
    return this.elegidas().indexOf(mesa.id) + 1;
  }

  protected alternarMesa(mesa: Mesa): void {
    this.error.set('');
    if (this.elegida(mesa)) {
      this.elegidas.update((ids) => ids.filter((id) => id !== mesa.id));
    } else if (this.elegidas().length >= MESAS_MAXIMO) {
      this.error.set(`Una reserva puede ocupar hasta ${MESAS_MAXIMO} mesas.`);
    } else {
      this.elegidas.update((ids) => [...ids, mesa.id]);
    }
  }

  // ---- cliente frecuente

  protected elegirCliente(): void {
    this.ventanaCliente().abrir('Cliente frecuente');
  }

  /** Con el cliente elegido se llenan el nombre y, si lo tiene, el celular. */
  protected alElegirCliente(cliente: ClienteEnCuenta): void {
    this.cliente.set(cliente);
    this.nombre.set(cliente.nombre);
    this.clientesApi.obtener(cliente.id).subscribe({
      next: (d) => {
        if (d.cliente.celular && this.telefono().trim() === '') {
          this.telefono.set(d.cliente.celular);
        }
      },
    });
  }

  protected quitarCliente(): void {
    this.cliente.set(null);
  }

  protected cancelar(): void {
    this.dialogo().nativeElement.close();
  }

  protected guardar(evento: Event): void {
    evento.preventDefault();
    this.intento.set(true);
    if (this.hayErrores() || this.ocupado()) {
      return;
    }
    const datos: ReservaRequest = {
      fechaHora: isoDeLima(this.fecha(), this.hora()),
      personas: this.numeroPersonas(),
      nombre: this.nombre().trim(),
      telefono: this.telefono().trim() || null,
      clienteId: this.cliente()?.id ?? null,
      nota: this.nota().trim() || null,
      mesaIds: this.elegidas(),
    };
    const actual = this.editando();
    const peticion = actual ? this.api.editar(actual.id, datos) : this.api.crear(datos);

    this.error.set('');
    this.ocupado.set(true);
    peticion.subscribe({
      next: (reserva) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.guardada.emit(reserva);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(
          e.error?.mensaje ??
            (e.status === 403
              ? 'Tu rol no tiene permiso para tomar reservas.'
              : 'No se pudo guardar la reserva. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }
}
