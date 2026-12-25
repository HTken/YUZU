import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { CompraDetalle, CompraResumen, ComprasApi, EstadoPago, ListaCompras, Proveedor } from '../../core/compras.api';
import { fechaCompra } from '../../core/compras';
import { normalizar } from '../../core/formato';
import { dinero } from '../../core/informes.api';
import { hoyLima, rangoDe, sumarDias } from '../../core/periodo';
import { CompraDetalleVentana } from './compra-detalle';
import { ProveedorForm } from './proveedor-form';

type Pestana = 'compras' | 'proveedores';
type Periodo = 'MES' | 'SIETE' | 'MES_PASADO' | 'ANIO' | 'PERSONALIZADO';
type Estado = EstadoPago | 'CON_SALDO' | '';

/**
 * Compras a proveedores (solo el administrador): lo que se debe (y qué vence), la tabla de compras con sus filtros y
 * el botón de pago, y los proveedores con lo que se le debe a cada uno. Registrar una compra es otra pantalla.
 */
@Component({
  selector: 'app-compras',
  imports: [RouterLink, CompraDetalleVentana, ProveedorForm],
  templateUrl: './compras.html',
  styleUrls: ['./compras-panel.css', './compras-tabla.css'],
})
export class Compras implements OnInit {
  private readonly api = inject(ComprasApi);
  private readonly router = inject(Router);
  private readonly ventanaDetalle = viewChild.required(CompraDetalleVentana);
  private readonly ventanaProveedor = viewChild.required(ProveedorForm);

  /** Montos con separador de miles, por ejemplo S/ 1,020.00. */
  protected readonly soles = dinero;
  protected readonly fechaCompra = fechaCompra;

  protected readonly pestana = signal<Pestana>('compras');
  protected readonly lista = signal<ListaCompras | null>(null);
  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly aviso = signal('');

  // ---- filtros (por defecto, el mes actual)
  protected readonly periodo = signal<Periodo>('MES');
  protected readonly desde = signal(rangoDe('MES', hoyLima()).desde);
  protected readonly hasta = signal(hoyLima());
  protected readonly proveedorId = signal<number | null>(null);
  protected readonly estado = signal<Estado>('');
  protected readonly busqueda = signal('');
  /** Para ignorar la respuesta de una consulta vieja si mientras tanto se cambió un filtro. */
  private secuencia = 0;

  /** Las deudas se buscan en todas las fechas: el periodo no cuenta. */
  protected readonly sinPeriodo = computed(() => ['CON_SALDO', 'POR_PAGAR', 'VENCIDA'].includes(this.estado()));

  protected readonly proveedorElegido = computed(() => this.proveedores().find((p) => p.id === this.proveedorId()));

  /** Lo que se ve: la lista del servidor filtrada por proveedor o número de comprobante. */
  protected readonly compras = computed(() => {
    const texto = normalizar(this.busqueda());
    const todas = this.lista()?.compras ?? [];
    return texto ? todas.filter((c) => normalizar(`${c.proveedor} ${c.comprobante}`).includes(texto)) : todas;
  });

  /** Sin nada registrado todavía y sin deudas: se muestra la guía para empezar. */
  protected readonly sinDatos = computed(() => {
    const l = this.lista();
    return (
      !!l &&
      l.compras.length === 0 &&
      l.porPagar === 0 &&
      this.estado() === '' &&
      this.proveedorId() === null &&
      this.periodo() === 'MES'
    );
  });

  ngOnInit(): void {
    // Al volver de registrar una compra se muestra qué pasó.
    const aviso = (history.state as { aviso?: unknown } | null)?.aviso;
    if (typeof aviso === 'string') {
      this.aviso.set(aviso);
      history.replaceState({ ...history.state, aviso: null }, '');
    }
    this.cargar();
  }

  protected cargar(): void {
    const mia = ++this.secuencia;
    this.cargando.set(true);
    this.errorCarga.set('');
    forkJoin({
      lista: this.api.compras({
        desde: this.desde(),
        hasta: this.hasta(),
        proveedorId: this.proveedorId(),
        estado: this.estado(),
      }),
      proveedores: this.api.proveedores(),
    }).subscribe({
      next: ({ lista, proveedores }) => {
        if (mia !== this.secuencia) {
          return;
        }
        this.lista.set(lista);
        this.proveedores.set(proveedores);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (mia !== this.secuencia) {
          return;
        }
        this.cargando.set(false);
        this.errorCarga.set(
          e.error?.mensaje ??
            (e.status === 403
              ? 'Solo el administrador puede ver las compras.'
              : 'No se pudieron cargar las compras. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }

  // ---- filtros

  protected elegirEstado(estado: string): void {
    this.estado.set(estado as Estado);
    this.cargar();
  }

  protected elegirPeriodo(periodo: string): void {
    this.periodo.set(periodo as Periodo);
    const hoy = hoyLima();
    if (periodo === 'PERSONALIZADO') {
      return; // Se aplica al cambiar las fechas.
    }
    const rango = periodo === 'ANIO' ? { desde: sumarDias(hoy, -365), hasta: hoy } : rangoDe(periodo as 'MES', hoy);
    this.desde.set(rango.desde);
    this.hasta.set(rango.hasta);
    this.cargar();
  }

  protected cambiarFecha(campo: 'desde' | 'hasta', valor: string): void {
    if (valor) {
      this[campo].set(valor);
      this.cargar();
    }
  }

  /** Atajos de las tarjetas de arriba. */
  protected verDeudas(estado: 'CON_SALDO' | 'VENCIDA'): void {
    this.pestana.set('compras');
    this.elegirEstado(estado);
  }

  protected quitarProveedor(): void {
    this.proveedorId.set(null);
    this.cargar();
  }

  // ---- compras

  protected registrar(proveedorId: number | null = null): void {
    void this.router.navigate(['/compras/nueva'], { queryParams: proveedorId ? { proveedor: proveedorId } : {} });
  }

  protected ver(c: CompraResumen): void {
    this.ventanaDetalle().abrir(c.id);
  }

  protected pagar(c: CompraResumen): void {
    this.ventanaDetalle().abrir(c.id, true);
  }

  protected alCambiarCompra(_: CompraDetalle): void {
    this.cargar();
  }

  /** Lo que va en la columna "Vencimiento". */
  protected vencimiento(c: CompraResumen): { texto: string; detalle: string } {
    if (c.estadoPago === 'ANULADA') {
      return { texto: '—', detalle: '' };
    }
    if (c.estadoPago === 'PAGADA') {
      return { texto: c.pagadaEn ? `Pagada ${fechaCompra(c.pagadaEn)}` : 'Pagada', detalle: '' };
    }
    if (!c.venceEn) {
      return { texto: 'Sin fecha', detalle: '' };
    }
    const dias = c.diasParaVencer ?? 0;
    const detalle =
      dias < 0
        ? dias === -1 ? 'hace 1 día' : `hace ${-dias} días`
        : dias === 0 ? 'hoy' : dias === 1 ? 'mañana' : `en ${dias} días`;
    return { texto: fechaCompra(c.venceEn), detalle };
  }

  protected etiquetaEstado(c: CompraResumen): string {
    return { VENCIDA: 'Vencida', POR_PAGAR: 'Por pagar', PAGADA: 'Pagada', ANULADA: 'Anulada' }[c.estadoPago];
  }

  // ---- proveedores

  protected nuevoProveedor(): void {
    this.ventanaProveedor().abrirNuevo();
  }

  protected editarProveedor(p: Proveedor): void {
    this.ventanaProveedor().abrirEditar(p);
  }

  protected alGuardarProveedor(p: Proveedor): void {
    this.aviso.set(`Proveedor ${p.nombre} guardado.`);
    this.cargar();
  }

  /** Las compras de un proveedor: del último año. */
  protected verComprasDe(p: Proveedor): void {
    this.proveedorId.set(p.id);
    this.estado.set('');
    this.busqueda.set('');
    this.pestana.set('compras');
    this.elegirPeriodo('ANIO');
  }
}
