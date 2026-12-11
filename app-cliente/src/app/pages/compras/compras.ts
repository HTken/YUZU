import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { forkJoin } from 'rxjs';

import { CompraDetalle, CompraResumen, ComprasApi, EstadoPago, ListaCompras, Proveedor } from '../../core/compras.api';
import { ESTADOS_PAGO, fechaCompra, textoEstadoPago } from '../../core/compras';
import { soles } from '../../core/formato';
import { InventarioApi } from '../../core/inventario.api';
import { hoyLima, sumarDias } from '../../core/periodo';
import { CompraDetalleVentana } from './compra-detalle';
import { CompraForm } from './compra-form';
import { ProveedorForm } from './proveedor-form';

type Pestana = 'compras' | 'proveedores';

/**
 * Compras a proveedores (solo el administrador): lo que se debe (y qué vence), las compras del periodo con sus filtros,
 * registrar una compra (el stock sube), pagarla o anularla; y la lista de proveedores con lo que se le debe a cada uno.
 */
@Component({
  selector: 'app-compras',
  imports: [CompraForm, CompraDetalleVentana, ProveedorForm],
  templateUrl: './compras.html',
  styleUrls: ['../caja/caja.css', './compras.css'],
})
export class Compras implements OnInit {
  private readonly api = inject(ComprasApi);
  private readonly inventario = inject(InventarioApi);
  private readonly formulario = viewChild.required(CompraForm);
  private readonly ventanaDetalle = viewChild.required(CompraDetalleVentana);
  private readonly ventanaProveedor = viewChild.required(ProveedorForm);

  protected readonly soles = soles;
  protected readonly fechaCompra = fechaCompra;
  protected readonly textoEstadoPago = textoEstadoPago;
  protected readonly estados = ESTADOS_PAGO;

  protected readonly pestana = signal<Pestana>('compras');
  protected readonly lista = signal<ListaCompras | null>(null);
  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly aviso = signal('');
  protected readonly abriendo = signal(false);

  // ---- filtros (por defecto, el mes actual)
  protected readonly desde = signal(hoyLima().slice(0, 8) + '01');
  protected readonly hasta = signal(hoyLima());
  protected readonly proveedorId = signal<number | null>(null);
  protected readonly estado = signal<EstadoPago | ''>('');

  /** Con "por pagar" o "vencidas" se ven todas las deudas, sin importar el periodo. */
  protected readonly sinPeriodo = computed(() => this.estado() === 'POR_PAGAR' || this.estado() === 'VENCIDA');

  protected readonly conDeuda = computed(() => this.proveedores().filter((p) => p.deuda > 0).length);

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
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
        this.lista.set(lista);
        this.proveedores.set(proveedores);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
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

  protected cambiarFiltro(campo: 'desde' | 'hasta' | 'proveedor' | 'estado', valor: string): void {
    if (campo === 'desde' && valor) {
      this.desde.set(valor);
    } else if (campo === 'hasta' && valor) {
      this.hasta.set(valor);
    } else if (campo === 'proveedor') {
      this.proveedorId.set(valor ? Number(valor) : null);
    } else if (campo === 'estado') {
      this.estado.set(valor as EstadoPago | '');
    }
    this.cargar();
  }

  /** Atajos de las tarjetas de arriba. */
  protected verDeudas(estado: EstadoPago): void {
    this.estado.set(estado);
    this.pestana.set('compras');
    this.cargar();
  }

  // ---- compras

  protected registrar(proveedorId: number | null = null): void {
    if (this.abriendo()) {
      return;
    }
    this.aviso.set('');
    this.abriendo.set(true);
    forkJoin({ insumos: this.inventario.insumos(), precios: this.api.ultimosPrecios() }).subscribe({
      next: ({ insumos, precios }) => {
        this.abriendo.set(false);
        this.formulario().abrir(this.proveedores(), insumos, precios, proveedorId);
      },
      error: () => {
        this.abriendo.set(false);
        this.aviso.set('No se pudieron cargar los insumos. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  protected alRegistrar(c: CompraDetalle): void {
    const insumos = c.lineas.length === 1 ? 'el stock de 1 insumo subió' : `el stock de ${c.lineas.length} insumos subió`;
    this.aviso.set(`Compra a ${c.compra.proveedor} por ${soles(c.compra.total)} registrada: ${insumos}.`);
    // Si se registró desde Proveedores, se pasa a la lista para verla.
    this.pestana.set('compras');
    this.cargar();
  }

  protected ver(c: CompraResumen): void {
    this.ventanaDetalle().abrir(c.id);
  }

  protected alCambiarCompra(): void {
    this.cargar();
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
    this.desde.set(sumarDias(hoyLima(), -365));
    this.hasta.set(hoyLima());
    this.pestana.set('compras');
    this.cargar();
  }
}
