import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { EnVivo } from '../../core/en-vivo.service';
import { CobroHecho, cobroPendiente, lluviaDeBilletes } from '../../core/lluvia-billetes';
import { AnimoYuzito, Yuzito } from '../../core/yuzito';
import { textoTiempo, soles } from '../../core/formato';
import { Mesa, MesasApi, Salon } from '../../core/mesas.api';
import { LlamadaMesa, LlamadasApi } from '../../core/llamadas.api';
import { PedidoResumen, PedidosApi } from '../../core/pedidos.api';
import { Reserva, ReservasApi } from '../../core/reservas.api';
import { horaReserva, textoCorto } from '../../core/reservas';

interface MesaEnSalon {
  mesa: Mesa;
  /** La cuenta abierta de la mesa (la suya o a la que está unida), o null si está libre. */
  pedido: PedidoResumen | null;
  /** Si la mesa está unida a la cuenta de otra mesa: el nombre de esa mesa (la principal). */
  unidaA: string | null;
  /** A qué mesa lleva tocarla: a la principal si está unida. */
  irA: number;
  /** Las otras mesas que ocupa su cuenta ("Mesa 2, Mesa 3"), si es la principal. */
  conMesas: string;
  /** La reserva que ahora mismo tiene esta mesa (desde 1 hora antes hasta 15 minutos después), o null. */
  reserva: Reserva | null;
  /** Avisos sin atender desde la carta QR de esta mesa ("Llama al mozo", "Pide la cuenta"). */
  llamadas: LlamadaMesa[];
}

/** Qué mesas se ven: todas o las de un estado. */
type FiltroMesas = 'todas' | 'libre' | 'atencion' | 'cobrar' | 'reservada';

interface GrupoSalon {
  salon: Salon;
  mesas: MesaEnSalon[];
}

/** Dónde se recuerda, en este equipo, el salón que se estaba viendo. */
const CLAVE_SALON = 'yuzu.salon';

function salonGuardado(): number | null {
  try {
    return Number(localStorage.getItem(CLAVE_SALON)) || null;
  } catch {
    return null;
  }
}

/** Mapa de mesas: un salón a la vez, con cuáles están libres, cuáles ocupadas y cuánto lleva cada cuenta. */
@Component({
  selector: 'app-salon-mesas',
  imports: [RouterLink, Yuzito],
  templateUrl: './salon.html',
  styleUrls: ['./salon.css', './salon-unidas.css', './salon-reservas.css', './salon-llamadas.css', './salon-fases.css', './salon-sin-comanda.css', './salon-tarjetas.css', './salon-por-salon.css'],
})
export class SalonMesas implements OnInit {
  private readonly mesasApi = inject(MesasApi);
  private readonly pedidosApi = inject(PedidosApi);
  private readonly reservasApi = inject(ReservasApi);
  private readonly llamadasApi = inject(LlamadasApi);
  private readonly destruccion = inject(DestroyRef);
  private readonly enVivo = inject(EnVivo);
  private readonly auth = inject(AuthService);
  private readonly pagina = inject<ElementRef<HTMLElement>>(ElementRef);
  /** El cobro recién hecho (se vuelve del cobro): se celebra una vez sobre su mesa. */
  private cobroPorCelebrar: CobroHecho | null = null;

  protected readonly soles = soles;
  protected readonly horaReserva = horaReserva;
  protected readonly textoCorto = textoCorto;

  protected readonly salones = signal<Salon[]>([]);
  protected readonly mesas = signal<Mesa[]>([]);
  protected readonly abiertos = signal<PedidoResumen[]>([]);
  protected readonly reservas = signal<Reserva[]>([]);
  protected readonly llamadas = signal<LlamadaMesa[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorLista = signal('');

  /** Se actualiza con cada recarga para que "hace 12 min" avance solo. */
  protected readonly ahora = signal(Date.now());

  protected readonly grupos = computed<GrupoSalon[]>(() => {
    const porMesa = new Map(this.abiertos().map((p) => [p.mesaId, p]));
    const nombres = new Map(this.mesas().map((m) => [m.id, m.nombre]));
    // Si una mesa tiene dos reservas cerca, se muestra la más temprana (vienen ordenadas por hora).
    const reservadas = new Map<number, Reserva>();
    for (const r of this.reservas()) {
      for (const m of r.mesas) {
        if (!reservadas.has(m.id)) {
          reservadas.set(m.id, r);
        }
      }
    }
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
        mesas: this.mesas()
          .filter((m) => m.activo && m.salonId === salon.id)
          .map((mesa): MesaEnSalon => {
            const propia = porMesa.get(mesa.id) ?? null;
            const unida = propia ? null : (unidas.get(mesa.id) ?? null);
            return {
              mesa,
              pedido: propia ?? unida,
              unidaA: unida ? (nombres.get(unida.mesaId) ?? 'otra mesa') : null,
              irA: unida ? unida.mesaId : mesa.id,
              conMesas: propia ? propia.mesasUnidas.map((id) => nombres.get(id) ?? '').filter(Boolean).join(', ') : '',
              reserva: reservadas.get(mesa.id) ?? null,
              llamadas: this.llamadas().filter((l) => l.mesaId === mesa.id),
            };
          }),
      }))
      .filter((g) => g.mesas.length > 0);
  });

  /** El salón elegido; si ya no existe (o nunca se eligió), el primero. */
  private readonly salonElegido = signal<number | null>(salonGuardado());
  protected readonly actual = computed<GrupoSalon | null>(() => {
    const grupos = this.grupos();
    return grupos.find((g) => g.salon.id === this.salonElegido()) ?? grupos[0] ?? null;
  });

  protected elegirSalon(id: number): void {
    this.salonElegido.set(id);
    try {
      localStorage.setItem(CLAVE_SALON, String(id));
    } catch {
      // Sin almacenamiento (modo privado): solo no se recuerda.
    }
  }

  /**
   * La lista de salones, cada uno con lo que está pasando ahí: así no se pierde de vista un salón que no se está
   * mirando. Una cuenta que ocupa varias mesas se cuenta una vez.
   */
  protected readonly listaSalones = computed(() =>
    this.grupos().map((g) => {
      const cuentas = g.mesas.filter((m) => m.pedido !== null && m.unidaA === null);
      return {
        id: g.salon.id,
        nombre: g.salon.nombre,
        total: g.mesas.length,
        ocupadas: g.mesas.filter((m) => m.pedido !== null).length,
        porCobrar: cuentas.filter((m) => !!m.pedido!.precuentaEn).length,
        listos: cuentas.reduce((suma, m) => suma + m.pedido!.listos, 0),
        llaman: g.mesas.reduce((suma, m) => suma + m.llamadas.length, 0),
      };
    }),
  );

  // Los números de los filtros son del salón que se está viendo.
  private readonly delSalon = computed(() => this.actual()?.mesas ?? []);

  /** Con comanda (en atención): todavía sin precuenta. */
  protected readonly enAtencion = computed(
    () => this.delSalon().filter((m) => m.pedido !== null && !m.pedido.precuentaEn).length,
  );

  /** Ya se les llevó la precuenta: falta cobrar. */
  protected readonly porCobrar = computed(() => this.delSalon().filter((m) => !!m.pedido?.precuentaEn).length);

  protected readonly libres = computed(
    () => this.delSalon().filter((m) => m.pedido === null && m.reserva === null).length,
  );

  protected readonly total = computed(() => this.delSalon().length);

  protected readonly filtro = signal<FiltroMesas>('todas');
  protected readonly visibles = computed(() => {
    const filtro = this.filtro();
    return filtro === 'todas' ? this.delSalon() : this.delSalon().filter((m) => this.estadoDe(m) === filtro);
  });

  protected filtrar(filtro: FiltroMesas): void {
    this.filtro.set(filtro);
  }

  private estadoDe(m: MesaEnSalon): Exclude<FiltroMesas, 'todas'> {
    if (m.pedido) {
      return m.pedido.precuentaEn ? 'cobrar' : 'atencion';
    }
    return m.reserva ? 'reservada' : 'libre';
  }

  protected textoEstado(m: MesaEnSalon): string {
    if (m.unidaA) {
      return 'Unida';
    }
    if (m.pedido) {
      return m.pedido.precuentaEn ? 'Por cobrar' : m.pedido.conComanda ? 'En atención' : 'Tomando pedido';
    }
    return m.reserva ? 'Reservada' : 'Libre';
  }

  protected animo(m: MesaEnSalon): AnimoYuzito {
    const estado = this.estadoDe(m);
    return estado === 'cobrar' ? 'cobrar' : estado === 'atencion' ? 'jugando' : 'aburrido';
  }

  /** El botón "Cobrar" de la tarjeta: en las que están por cobrar, para quien cobra. */
  protected conAtajo(m: MesaEnSalon): boolean {
    const rol = this.auth.sesion()?.rol;
    return !m.unidaA && !!m.pedido?.precuentaEn && m.pedido.pendientes === 0 && (rol === 'ADMIN' || rol === 'CAJERO');
  }

  private celebrar(): void {
    const cobro = this.cobroPorCelebrar;
    if (!cobro) {
      return;
    }
    this.cobroPorCelebrar = null;
    // Se muestra el salón de la mesa que se cobró.
    const grupo = this.grupos().find((g) => g.mesas.some((m) => m.mesa.id === cobro.mesaId));
    if (grupo) {
      this.elegirSalon(grupo.salon.id);
      this.filtro.set('todas');
    }
    // Después de dibujar el mapa, para que los billetes salgan de la tarjeta de esa mesa.
    setTimeout(() => {
      const tarjeta = this.pagina.nativeElement.querySelector(`[data-mesa="${cobro.mesaId}"]`);
      lluviaDeBilletes(tarjeta, cobro.titulo, cobro.detalle);
    }, 150);
  }

  /** Libres, pero reservadas para dentro de poco. */
  protected readonly reservadas = computed(
    () => this.delSalon().filter((m) => m.pedido === null && m.reserva !== null).length,
  );

  ngOnInit(): void {
    this.cobroPorCelebrar = cobroPendiente();
    this.cargar();

    // En vivo: cuando otro mozo abre una mesa, cocina deja algo listo o se cobra, el mapa se actualiza al instante.
    this.enVivo.alCambiar(['PEDIDOS', 'LLAMADAS'], this.destruccion, () => this.cargar(true));

    // Por si se corta la conexión en vivo: igual se refresca solo cada 15 segundos.
    const reloj = setInterval(() => this.cargar(true), 15000);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  protected tiempo(p: PedidoResumen): string {
    return textoTiempo(p.abiertoEn, this.ahora());
  }

  protected etiquetaMesa(m: MesaEnSalon): string {
    const estado = m.unidaA
      ? `unida a ${m.unidaA}`
      : m.pedido
        ? m.pedido.precuentaEn
          ? 'por cobrar'
          : m.pedido.conComanda
            ? 'en atención'
            : 'tomando pedido'
        : 'libre';
    const reserva = m.reserva ? `, reservada a las ${horaReserva(m.reserva.fechaHora)}` : '';
    const llama = m.llamadas.map((l) => (l.tipo === 'CUENTA' ? ', pide la cuenta' : ', llama al mozo')).join('');
    return `${m.mesa.nombre}, ${estado}${reserva}${llama}`;
  }

  /** Con silencioso = true no se muestra "Cargando…" y, si falla, se conserva lo que ya había. */
  protected cargar(silencioso = false): void {
    if (!silencioso) {
      this.cargando.set(true);
      this.errorLista.set('');
    }

    forkJoin({
      salones: this.mesasApi.salones(),
      mesas: this.mesasApi.mesas(),
      abiertos: this.pedidosApi.abiertos(),
      // Si las reservas no cargan (por ejemplo, un servidor sin esta mejora), el mapa se dibuja igual, sin ellas.
      reservas: this.reservasApi.enElMapa().pipe(catchError(() => of([] as Reserva[]))),
      // Igual con los avisos de la carta QR.
      llamadas: this.llamadasApi.pendientes().pipe(catchError(() => of([] as LlamadaMesa[]))),
    }).subscribe({
      next: ({ salones, mesas, abiertos, reservas, llamadas }) => {
        this.llamadas.set(llamadas);
        this.salones.set(salones);
        this.mesas.set(mesas);
        this.abiertos.set(abiertos);
        this.reservas.set(reservas);
        this.ahora.set(Date.now());
        this.cargando.set(false);
        this.errorLista.set('');
        this.celebrar();
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        if (silencioso) {
          return;
        }
        this.errorLista.set(
          e.error?.mensaje ??
            (e.status === 403
              ? 'Tu rol no tiene acceso a la toma de pedidos.'
              : 'No se pudo cargar el mapa de mesas. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }
}
