import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { Observable } from 'rxjs';

import { Cocina as EstadoCocina, CocinaApi, TicketCocina } from '../../core/cocina.api';
import { imprimirDocumentoDe } from '../../core/documentos';
import { ImpresionApi } from '../../core/impresion.api';
import { EnVivo } from '../../core/en-vivo.service';
import { hora } from '../../core/formato';
import { Sonido } from '../../core/sonido';

type Prioridad = 'normal' | 'atencion' | 'urgente';

/** Desde cuántos minutos esperando un ticket se pinta de amarillo y de rojo. */
const MINUTOS_ATENCION = 10;
const MINUTOS_URGENTE = 20;

/** Pantalla de cocina: los pedidos por preparar, del más antiguo al más nuevo. */
@Component({
  selector: 'app-cocina',
  templateUrl: './cocina.html',
  styleUrls: ['./cocina.css', './cocina-en-vivo.css', './cocina-areas.css', './cocina-opciones.css'],
})
export class Cocina implements OnInit {
  private readonly api = inject(CocinaApi);
  private readonly destruccion = inject(DestroyRef);
  private readonly enVivo = inject(EnVivo);
  private readonly sonidos = inject(Sonido);
  private readonly impresionApi = inject(ImpresionApi);

  protected readonly hora = hora;

  /** Todo lo que mandó el servidor; en pantalla se ve lo del área elegida. */
  private readonly todo = signal<EstadoCocina>({ pendientes: [], listos: [], anulados: [], areas: [] });
  protected readonly areas = computed(() => this.todo().areas ?? []);
  /** null = todas las áreas. Se recuerda en este equipo (por ejemplo, la pantalla del bar). */
  private readonly elegida = signal<number | null>(leerArea());
  protected readonly areaElegida = computed(() => {
    const id = this.elegida();
    return id !== null && this.areas().some((a) => a.id === id) ? id : null;
  });
  protected readonly pendientes = computed(() => this.delArea(this.todo().pendientes));
  protected readonly listos = computed(() => this.delArea(this.todo().listos));
  protected readonly anulados = computed(() => this.delArea(this.todo().anulados));
  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');

  /** Se actualiza con cada recarga para que los minutos de espera avancen solos. */
  protected readonly ahora = signal(Date.now());

  /** Tickets que llegaron en la última actualización, para resaltarlos. */
  protected readonly nuevos = signal<ReadonlySet<string>>(new Set());

  /** Se recuerda en este equipo: por defecto suena. */
  protected readonly sonido = this.sonidos.activado('cocina');

  /** El sonido está activado, pero el navegador no deja sonar hasta que alguien toque la pantalla. */
  protected readonly sonidoBloqueado = computed(() => this.sonido() && this.sonidos.bloqueado());

  /** null hasta la primera carga: lo que ya estaba al abrir la pantalla no se considera "nuevo". */
  private conocidos: Set<string> | null = null;
  private anuladosConocidos: Set<number> | null = null;

  protected readonly totalPlatos = computed(() =>
    this.pendientes().reduce((suma, t) => suma + t.items.reduce((s, i) => s + i.cantidad, 0), 0),
  );

  ngOnInit(): void {
    this.cargar();

    // En vivo: apenas un mozo envía algo (o se anula un plato), la pantalla se actualiza.
    this.enVivo.alCambiar(['COCINA', 'PEDIDOS'], this.destruccion, () => this.cargar(true), () => !this.ocupado());

    // Por si se corta la conexión en vivo: igual se refresca sola cada 8 segundos.
    const reloj = setInterval(() => {
      if (!this.ocupado()) {
        this.cargar(true);
      }
    }, 8000);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  protected cargar(silencioso = false): void {
    if (!silencioso) {
      this.cargando.set(true);
      this.errorCarga.set('');
    }

    this.api.estado().subscribe({
      next: (estado) => {
        this.aplicar(estado);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (!silencioso) {
          this.cargando.set(false);
          this.errorCarga.set(
            this.textoError(e, 'No se pudo cargar la cocina. Revisa tu conexión e inténtalo de nuevo.'),
          );
        }
      },
    });
  }

  private delArea<T extends { areaId: number }>(lista: T[]): T[] {
    const id = this.areaElegida();
    return id === null ? lista : lista.filter((x) => x.areaId === id);
  }

  protected elegirArea(id: number | null): void {
    this.elegida.set(id);
    guardarArea(id);
    // Lo que aparece al cambiar de área no es "nuevo": no suena.
    this.conocidos = new Set(this.pendientes().map((t) => t.clave));
    this.anuladosConocidos = new Set(this.anulados().map((a) => a.id));
    this.nuevos.set(new Set());
  }

  /** Vuelve a imprimir la comanda de este ticket en este equipo. */
  protected reimprimir(t: TicketCocina): void {
    if (t.impresionId === null) {
      return;
    }
    this.error.set('');
    this.impresionApi.documento(t.impresionId).subscribe({
      next: (d) => void imprimirDocumentoDe({ ...d, copia: true }),
      error: (e: HttpErrorResponse) => this.error.set(this.textoError(e, 'No se pudo preparar la comanda.')),
    });
  }

  private aplicar(estado: EstadoCocina): void {
    this.todo.set(estado);
    const claves = new Set(this.pendientes().map((t) => t.clave));
    const llegaron = new Set<string>();
    if (this.conocidos !== null) {
      for (const clave of claves) {
        if (!this.conocidos.has(clave)) {
          llegaron.add(clave);
        }
      }
    }
    this.conocidos = claves;

    // Avisos de plato anulado que no se habían visto antes en esta pantalla.
    const idsAnulados = new Set(this.anulados().map((a) => a.id));
    const anuladosNuevos =
      this.anuladosConocidos !== null && [...idsAnulados].some((id) => !this.anuladosConocidos?.has(id));
    this.anuladosConocidos = idsAnulados;

    this.nuevos.set(llegaron);
    this.ahora.set(Date.now());

    if (this.sonido()) {
      if (anuladosNuevos) {
        this.pitar(true);
      } else if (llegaron.size > 0) {
        this.pitar();
      }
    }
  }

  // ------------------------------------------------------------------ acciones

  /** Marca uno o varios platos como listos. */
  protected listo(ids: number[]): void {
    this.enviar(this.api.listo(ids));
  }

  /** Cocina confirma que vio el aviso de plato anulado. */
  protected entendido(ids: number[]): void {
    this.enviar(this.api.anuladosVistos(ids));
  }

  protected idsDeAnulados(): number[] {
    return this.anulados().map((a) => a.id);
  }

  /** Deshace un "listo" por error. */
  protected regresar(id: number): void {
    this.enviar(this.api.regresar([id]));
  }

  private enviar(peticion: Observable<EstadoCocina>): void {
    if (this.ocupado()) {
      return;
    }
    this.error.set('');
    this.ocupado.set(true);

    peticion.subscribe({
      next: (estado) => {
        this.todo.set(estado);
        // Lo que ya estaba en pantalla no vuelve a sonar como nuevo.
        this.conocidos = new Set(this.pendientes().map((t) => t.clave));
        this.anuladosConocidos = new Set(this.anulados().map((a) => a.id));
        this.nuevos.set(new Set());
        this.ahora.set(Date.now());
        this.ocupado.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(this.textoError(e, 'No se pudo completar la acción. Revisa tu conexión e inténtalo de nuevo.'));
      },
    });
  }

  private textoError(e: HttpErrorResponse, porDefecto: string): string {
    if (e.error?.mensaje) {
      return e.error.mensaje;
    }
    return e.status === 403
      ? 'Tu rol no tiene acceso a la pantalla de cocina. Solo el administrador y el personal de cocina la usan.'
      : porDefecto;
  }

  // ------------------------------------------------------------------- tiempos

  protected minutos(iso: string): number {
    return Math.max(0, Math.floor((this.ahora() - new Date(iso).getTime()) / 60000));
  }

  protected espera(iso: string): string {
    const minutos = this.minutos(iso);
    if (minutos < 1) {
      return 'Recién llegó';
    }
    if (minutos < 60) {
      return `${minutos} min`;
    }
    const horas = Math.floor(minutos / 60);
    return `${horas} h ${minutos % 60} min`;
  }

  protected prioridad(iso: string): Prioridad {
    const minutos = this.minutos(iso);
    if (minutos >= MINUTOS_URGENTE) {
      return 'urgente';
    }
    return minutos >= MINUTOS_ATENCION ? 'atencion' : 'normal';
  }

  protected haceCuanto(iso: string): string {
    const minutos = this.minutos(iso);
    return minutos < 1 ? 'hace un momento' : `hace ${minutos} min`;
  }

  protected idsDelTicket(ticket: TicketCocina): number[] {
    return ticket.items.map((i) => i.id);
  }

  // -------------------------------------------------------------------- sonido

  /** Activa o apaga el sonido en este equipo (se recuerda). Tocar el botón también le da permiso al navegador. */
  protected alternarSonido(): void {
    const activar = !this.sonido();
    this.sonidos.cambiar('cocina', activar);
    if (activar) {
      this.pitar();
    }
  }

  /** Un pitido para pedidos nuevos; dos pitidos más graves para un plato anulado. */
  private pitar(anulado = false): void {
    this.sonidos.pitar(anulado ? 'anulado' : 'nuevo');
  }
}

const CLAVE_AREA = 'yuzu_cocina_area';

function leerArea(): number | null {
  try {
    const guardada = localStorage.getItem(CLAVE_AREA);
    return guardada === null || guardada === '' ? null : Number(guardada);
  } catch {
    return null;
  }
}

function guardarArea(id: number | null): void {
  try {
    localStorage.setItem(CLAVE_AREA, id === null ? '' : String(id));
  } catch {
    // Sin almacenamiento: la próxima vez se ven todas.
  }
}
