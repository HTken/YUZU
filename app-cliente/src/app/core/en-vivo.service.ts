import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { Observable, Subject, debounceTime, filter } from 'rxjs';

import { AuthService } from './auth.service';
import { API_URL } from './config';
import { LlamadaMesa } from './llamadas.api';
import { TipoPedido } from './pedidos.api';

/**
 * Qué cambió en el restaurante (el servidor lo decide, ver ReglasEnVivo en el backend):
 * PEDIDOS = el mapa de mesas, una cuenta o el tablero de para llevar; COCINA = la pantalla de cocina;
 * CAJA = la pantalla de caja; RESERVAS = la pantalla de reservas; LLAMADAS = los avisos de "llama al mozo" y "pide la
 * cuenta" de la carta QR; IMPRESION = hay comandas o precuentas por imprimir.
 */
export type TemaEnVivo = 'PEDIDOS' | 'COCINA' | 'CAJA' | 'RESERVAS' | 'LLAMADAS' | 'IMPRESION';

const TODOS_LOS_TEMAS: TemaEnVivo[] = ['PEDIDOS', 'COCINA', 'CAJA', 'RESERVAS', 'LLAMADAS', 'IMPRESION'];

/**
 * apagado: sin sesión. conectando: abriendo la conexión (o reconectando sola). en-vivo: conectada.
 * sin-conexion: el servidor la rechazó (por ejemplo, la sesión venció); se vuelve a intentar cada 30 segundos.
 */
export type EstadoEnVivo = 'apagado' | 'conectando' | 'en-vivo' | 'sin-conexion';

/** Aviso para el mozo que abrió la cuenta: cocina dejó listos sus platos. */
export interface AvisoListos {
  pedidoId: number;
  tipo: TipoPedido;
  /** La mesa de la cuenta, o null en para llevar y delivery. */
  mesaId: number | null;
  /** "Mesa 3" o "Delivery N.° 4". */
  etiqueta: string;
  /** Cuántas unidades quedaron listas. */
  platos: number;
}

/** Cada cuánto se reintenta si el servidor rechazó la conexión. */
const REINTENTO_MS = 30000;

/**
 * La conexión "en vivo" con el servidor (Server-Sent Events): cuando alguien del restaurante cambia algo, el servidor
 * avisa y las pantallas abiertas vuelven a pedir sus datos, sin esperar a su próxima actualización. Si la conexión se
 * corta, cada pantalla sigue actualizándose sola cada cierto tiempo, como antes.
 */
@Injectable({ providedIn: 'root' })
export class EnVivo {
  private readonly auth = inject(AuthService);
  private fuente: EventSource | null = null;
  private reintento: ReturnType<typeof setTimeout> | null = null;
  /** Si se cortó desde la última vez que estuvo en vivo: al volver, las pantallas se ponen al día. */
  private huboCorte = false;
  private activo = false;

  private readonly estadoActual = signal<EstadoEnVivo>('apagado');
  readonly estado = this.estadoActual.asReadonly();

  private readonly cambiosSubject = new Subject<TemaEnVivo[]>();
  readonly cambios: Observable<TemaEnVivo[]> = this.cambiosSubject.asObservable();

  private readonly listosSubject = new Subject<AvisoListos>();
  readonly listos: Observable<AvisoListos> = this.listosSubject.asObservable();

  /** Una mesa llamó desde la carta QR (solo llega a administradores, cajeros y mozos). */
  private readonly llamadasSubject = new Subject<LlamadaMesa>();
  readonly llamadas: Observable<LlamadaMesa> = this.llamadasSubject.asObservable();

  constructor() {
    // Al volver a la pestaña o desbloquear el celular: si se había cortado, se reconecta de inmediato.
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible' && this.activo && this.estadoActual() === 'sin-conexion') {
        this.abrir();
      }
    });
  }

  /** Se llama al entrar al sistema (lo hace el menú principal). */
  conectar(): void {
    this.activo = true;
    if (!this.fuente) {
      this.abrir();
    }
  }

  /** Se llama al salir del sistema. */
  desconectar(): void {
    this.activo = false;
    this.cerrar();
    this.huboCorte = false;
    this.estadoActual.set('apagado');
  }

  /**
   * Para una pantalla: llama a `recargar` cada vez que cambie alguno de esos temas (si llegan varios avisos seguidos,
   * recarga una sola vez). Si la pantalla está ocupada en ese momento (`puedeAhora` da false: guardando algo, con una
   * ventana abierta), espera a que se desocupe. Deja de escuchar sola cuando se cierra la pantalla.
   */
  alCambiar(
    temas: TemaEnVivo[],
    destruccion: DestroyRef,
    recargar: () => void,
    puedeAhora: () => boolean = () => true,
  ): void {
    let espera: ReturnType<typeof setTimeout> | null = null;
    const intentar = (): void => {
      espera = null;
      if (puedeAhora()) {
        recargar();
      } else {
        espera = setTimeout(intentar, 1500);
      }
    };
    const suscripcion = this.cambios
      .pipe(
        filter((cambiaron) => cambiaron.some((t) => temas.includes(t))),
        debounceTime(300),
      )
      .subscribe(() => {
        if (espera === null) {
          intentar();
        }
      });
    destruccion.onDestroy(() => {
      suscripcion.unsubscribe();
      if (espera !== null) {
        clearTimeout(espera);
      }
    });
  }

  private abrir(): void {
    this.cerrar();
    if (typeof EventSource === 'undefined') {
      this.estadoActual.set('sin-conexion');
      return;
    }
    this.estadoActual.set('conectando');
    // La conexión en vivo no admite encabezados: la sucursal va en la dirección (ver auth.interceptor).
    const sucursal = this.auth.subdominioActual();
    const consulta = sucursal ? `?sucursal=${encodeURIComponent(sucursal)}` : '';
    const fuente = new EventSource(`${API_URL}/api/eventos${consulta}`, { withCredentials: true });
    this.fuente = fuente;

    fuente.addEventListener('hola', () => {
      this.estadoActual.set('en-vivo');
      if (this.huboCorte) {
        this.huboCorte = false;
        // Mientras estuvo cortada pudo cambiar cualquier cosa.
        this.cambiosSubject.next(TODOS_LOS_TEMAS);
      }
    });

    fuente.addEventListener('cambio', (evento) => {
      const temas = leer<{ temas?: unknown }>(evento)?.temas;
      if (Array.isArray(temas)) {
        this.cambiosSubject.next(temas.filter((t): t is TemaEnVivo => TODOS_LOS_TEMAS.includes(t as TemaEnVivo)));
      }
    });

    fuente.addEventListener('listos', (evento) => {
      const aviso = leer<AvisoListos>(evento);
      if (aviso && typeof aviso.pedidoId === 'number' && typeof aviso.etiqueta === 'string') {
        this.listosSubject.next({ ...aviso, tipo: aviso.tipo ?? 'MESA', platos: aviso.platos ?? 1 });
      }
    });

    fuente.addEventListener('llamada', (evento) => {
      const llamada = leer<LlamadaMesa>(evento);
      if (llamada && typeof llamada.id === 'number' && typeof llamada.texto === 'string') {
        this.llamadasSubject.next(llamada);
      }
    });

    fuente.onerror = () => {
      if (this.fuente !== fuente) {
        return;
      }
      this.huboCorte = true;
      if (fuente.readyState === EventSource.CLOSED) {
        // El servidor no la aceptó (sesión vencida, plan suspendido, servidor reiniciándose...): se reintenta luego.
        this.cerrar();
        this.estadoActual.set('sin-conexion');
        this.reintento = setTimeout(() => {
          this.reintento = null;
          if (this.activo) {
            this.abrir();
          }
        }, REINTENTO_MS);
      } else {
        // Se cortó: el navegador se reconecta solo en unos segundos.
        this.estadoActual.set('conectando');
      }
    };
  }

  private cerrar(): void {
    if (this.reintento !== null) {
      clearTimeout(this.reintento);
      this.reintento = null;
    }
    this.fuente?.close();
    this.fuente = null;
  }
}

function leer<T>(evento: Event): T | null {
  try {
    return JSON.parse((evento as MessageEvent<string>).data) as T;
  } catch {
    return null;
  }
}

/** Si hay una ventana (un `<dialog>`) abierta en la pantalla: mientras tanto conviene no cambiarle los datos. */
export function hayVentanaAbierta(): boolean {
  return document.querySelector('dialog[open]') !== null;
}
