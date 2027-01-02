import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { EnVivo } from '../../core/en-vivo.service';
import { centavos, hora, soles, textoTiempo } from '../../core/formato';
import { CobroHecho, cobroPendiente, lluviaDeBilletes } from '../../core/lluvia-billetes';
import { enlaceEntrega } from '../../core/mapas';
import { EtapaEntrega, Pedido, PedidoLlevar, PedidosApi, TipoPedido } from '../../core/pedidos.api';
import { AnimoYuzito, Yuzito } from '../../core/yuzito';
import { DatosEntrega } from './datos-entrega';

interface Columna {
  etapa: EtapaEntrega;
  titulo: string;
  vacio: string;
  pedidos: PedidoLlevar[];
}

const CLAVE_REPARTIDORES = 'yuzu.repartidores';

/**
 * El tablero de pedidos para llevar y delivery: en preparación → listos → en camino → entregados hoy. Cada pedido
 * tiene su número del día para llamarlo. Se refresca solo cada 15 segundos.
 */
@Component({
  selector: 'app-llevar',
  imports: [RouterLink, DatosEntrega, Yuzito],
  templateUrl: './llevar.html',
  styleUrls: ['../caja/caja.css', './llevar.css', './llevar-yuzitos.css', './llevar-mapa.css'],
})
export class Llevar implements OnInit {
  private readonly api = inject(PedidosApi);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);
  private readonly destruccion = inject(DestroyRef);
  private readonly enVivo = inject(EnVivo);
  private readonly pagina = inject<ElementRef<HTMLElement>>(ElementRef);
  /** El cobro recién hecho (se vuelve del cobro): se celebra una vez sobre su pedido. */
  private cobroPorCelebrar: CobroHecho | null = null;
  private readonly ventanaEntrega = viewChild.required(DatosEntrega);
  private readonly dialogoRepartidor = viewChild.required<ElementRef<HTMLDialogElement>>('dlgRepartidor');

  protected readonly soles = soles;
  protected readonly enlaceEntrega = enlaceEntrega;
  protected readonly hora = hora;

  protected readonly pedidos = signal<PedidoLlevar[]>([]);
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly aviso = signal('');
  protected readonly ocupado = signal<number | null>(null);
  /** Se actualiza con cada recarga para que "hace 12 min" avance solo. */
  protected readonly ahora = signal(Date.now());

  protected readonly columnas = computed<Columna[]>(() => {
    const de = (etapa: EtapaEntrega) => this.pedidos().filter((p) => p.entrega.etapa === etapa);
    return [
      { etapa: 'EN_PREPARACION', titulo: 'En preparación', vacio: 'Nada en preparación.', pedidos: de('EN_PREPARACION') },
      { etapa: 'LISTO', titulo: 'Listos', vacio: 'Nada listo por ahora.', pedidos: de('LISTO') },
      { etapa: 'EN_CAMINO', titulo: 'En camino', vacio: 'Ningún delivery en camino.', pedidos: de('EN_CAMINO') },
      {
        etapa: 'ENTREGADO',
        titulo: 'Entregados hoy',
        vacio: 'Todavía no se entregó nada hoy.',
        pedidos: de('ENTREGADO').slice().reverse(),
      },
    ];
  });

  // Mandar con repartidor
  protected readonly enviando = signal<PedidoLlevar | null>(null);
  protected readonly repartidor = signal('');
  protected readonly errorRepartidor = signal('');
  /** Los últimos repartidores usados en este equipo, para no escribirlos cada vez. */
  protected readonly repartidores = signal<string[]>(this.leerRepartidores());

  /** El Yuzito de cada columna: preparando, con su ticket, en moto o contento. */
  protected animo(etapa: EtapaEntrega): AnimoYuzito {
    switch (etapa) {
      case 'EN_PREPARACION':
        return 'jugando';
      case 'LISTO':
        return 'cobrar';
      case 'EN_CAMINO':
        return 'camino';
      default:
        return 'contento';
    }
  }

  private celebrar(): void {
    const cobro = this.cobroPorCelebrar;
    if (!cobro) {
      return;
    }
    this.cobroPorCelebrar = null;
    setTimeout(() => {
      const tarjeta = this.pagina.nativeElement.querySelector(`[data-pedido="${cobro.pedidoId}"]`);
      lluviaDeBilletes(tarjeta, cobro.titulo, cobro.detalle);
    }, 150);
  }

  ngOnInit(): void {
    // Desde Inicio, "+ Para llevar" llega con ?nuevo=1: se abre el formulario una sola vez.
    if (this.ruta.snapshot.queryParamMap.get('nuevo') === '1') {
      void this.router.navigate([], { relativeTo: this.ruta, queryParams: {}, replaceUrl: true });
      setTimeout(() => this.nuevo('PARA_LLEVAR'));
    }
    this.cobroPorCelebrar = cobroPendiente();
    this.cargar();
    // En vivo: pedidos nuevos, platos listos en cocina, cobros y etapas de otros equipos se ven al instante.
    this.enVivo.alCambiar(['PEDIDOS'], this.destruccion, () => this.cargar(true), () => this.ocupado() === null);
    // Por si se corta la conexión en vivo: igual se refresca solo cada 15 segundos.
    const reloj = setInterval(() => this.cargar(true), 15000);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  /** Con silencioso = true no se muestra "Cargando…" y, si falla, se conserva lo que ya había. */
  protected cargar(silencioso = false): void {
    if (!silencioso) {
      this.cargando.set(true);
      this.error.set('');
    }
    this.api.sinMesa().subscribe({
      next: (lista) => {
        this.pedidos.set(lista);
        this.ahora.set(Date.now());
        this.cargando.set(false);
        this.error.set('');
        this.celebrar();
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        if (!silencioso) {
          this.error.set(this.textoError(e, 'No se pudieron cargar los pedidos. Revisa tu conexión e inténtalo de nuevo.'));
        }
      },
    });
  }

  protected tiempo(p: PedidoLlevar): string {
    return textoTiempo(p.abiertoEn, this.ahora());
  }

  protected pagado(p: PedidoLlevar): boolean {
    return p.estado === 'PAGADO';
  }

  /** Vuelto que debe llevar el repartidor si el cliente paga con un billete grande; null si no aplica. */
  protected vuelto(p: PedidoLlevar): number | null {
    const paga = p.entrega.pagaCon;
    if (this.pagado(p) || paga === null || centavos(paga) < centavos(p.total)) {
      return null;
    }
    return (centavos(paga) - centavos(p.total)) / 100;
  }

  // ------------------------------------------------------------- nuevo

  protected nuevo(tipo: TipoPedido): void {
    this.aviso.set('');
    this.ventanaEntrega().abrirNuevo(tipo);
  }

  /** Recién creado: se va a la pantalla del pedido para agregar los productos. */
  protected alCrear(pedido: Pedido): void {
    void this.router.navigate(['/llevar', pedido.id]);
  }

  // ------------------------------------------------------------- etapas

  protected pasar(p: PedidoLlevar, etapa: EtapaEntrega, mensaje: string, repartidor: string | null = null): void {
    if (this.ocupado() !== null) {
      return;
    }
    this.error.set('');
    this.aviso.set('');
    this.ocupado.set(p.id);
    this.api.cambiarEtapa(p.id, etapa, repartidor).subscribe({
      next: (actualizado) => {
        this.ocupado.set(null);
        this.pedidos.update((lista) => lista.map((x) => (x.id === actualizado.id ? actualizado : x)));
        this.aviso.set(mensaje);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(null);
        this.error.set(this.textoError(e, 'No se pudo cambiar el pedido. Inténtalo de nuevo.'));
        this.cargar(true);
      },
    });
  }

  protected abrirRepartidor(p: PedidoLlevar): void {
    this.enviando.set(p);
    this.repartidor.set(this.repartidores()[0] ?? '');
    this.errorRepartidor.set('');
    this.dialogoRepartidor().nativeElement.showModal();
  }

  protected escribirRepartidor(texto: string): void {
    this.repartidor.set(texto);
  }

  protected usarRepartidor(nombre: string): void {
    this.repartidor.set(nombre);
  }

  protected confirmarRepartidor(evento: Event): void {
    evento.preventDefault();
    const p = this.enviando();
    const nombre = this.repartidor().trim().replace(/\s+/g, ' ');
    if (!p) {
      return;
    }
    if (nombre.length < 2) {
      this.errorRepartidor.set('Escribe quién lleva el pedido.');
      return;
    }
    this.guardarRepartidor(nombre);
    this.dialogoRepartidor().nativeElement.close();
    this.pasar(p, 'EN_CAMINO', `${p.etiqueta} salió con ${nombre}.`, nombre);
  }

  protected cancelarRepartidor(): void {
    this.dialogoRepartidor().nativeElement.close();
  }

  private leerRepartidores(): string[] {
    try {
      const guardado = JSON.parse(localStorage.getItem(CLAVE_REPARTIDORES) ?? '[]');
      return Array.isArray(guardado) ? guardado.filter((x) => typeof x === 'string').slice(0, 5) : [];
    } catch {
      return [];
    }
  }

  private guardarRepartidor(nombre: string): void {
    const lista = [nombre, ...this.repartidores().filter((x) => x.toLowerCase() !== nombre.toLowerCase())].slice(0, 5);
    this.repartidores.set(lista);
    try {
      localStorage.setItem(CLAVE_REPARTIDORES, JSON.stringify(lista));
    } catch {
      // Sin almacenamiento del navegador solo se pierde la sugerencia.
    }
  }

  private textoError(e: HttpErrorResponse, porDefecto: string): string {
    if (e.error?.mensaje) {
      return e.error.mensaje;
    }
    return e.status === 403 ? 'Tu rol no tiene acceso a los pedidos para llevar.' : porDefecto;
  }
}
