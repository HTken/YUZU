import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';

import {
  CompraDetalle,
  CompraRequest,
  ComprasApi,
  Condicion,
  MetodoProveedor,
  Proveedor,
  TipoComprobante,
  UltimoPrecio,
} from '../../core/compras.api';
import { COMPROBANTES, METODOS_PROVEEDOR, fechaCompra, precioUnitario } from '../../core/compras';
import { PATRON_MONTO, aNumero, soles } from '../../core/formato';
import { Insumo, abreviatura, cantidadValida } from '../../core/inventario.api';
import { hoyLima, sumarDias } from '../../core/periodo';
import { ProveedorForm } from './proveedor-form';

interface LineaForm {
  /** Solo para el @for. */
  clave: number;
  insumoId: number | null;
  cantidad: string;
  costo: string;
}

const MAXIMO_LINEAS = 50;

/**
 * La ventana para registrar lo que llegó de un proveedor: proveedor, día, comprobante, los insumos (cantidad y cuánto
 * costó cada uno) y si se pagó al contado (y cómo; en efectivo puede salir de la caja) o queda a crédito.
 */
@Component({
  selector: 'app-compra-form',
  imports: [ProveedorForm],
  templateUrl: './compra-form.html',
  styleUrls: ['../caja/caja.css', './compras-formularios.css', './compra-form.css'],
})
export class CompraForm {
  private readonly api = inject(ComprasApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly ventanaProveedor = viewChild.required(ProveedorForm);

  readonly registrada = output<CompraDetalle>();

  protected readonly comprobantes = COMPROBANTES;
  protected readonly metodos = METODOS_PROVEEDOR;
  protected readonly soles = soles;
  protected readonly abreviatura = abreviatura;
  protected readonly precioUnitario = precioUnitario;
  protected readonly fechaCompra = fechaCompra;

  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly insumos = signal<Insumo[]>([]);
  private readonly precios = signal<Map<number, UltimoPrecio>>(new Map());

  protected readonly proveedorId = signal<number | null>(null);
  protected readonly fecha = signal(hoyLima());
  protected readonly tipoComprobante = signal<TipoComprobante>('FACTURA');
  protected readonly numero = signal('');
  protected readonly lineas = signal<LineaForm[]>([]);
  protected readonly condicion = signal<Condicion>('CONTADO');
  protected readonly metodo = signal<MetodoProveedor>('EFECTIVO');
  protected readonly deCaja = signal(true);
  protected readonly venceEn = signal('');
  protected readonly nota = signal('');

  protected readonly intento = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  private siguienteClave = 1;

  protected readonly proveedoresActivos = computed(() => this.proveedores().filter((p) => p.activo));
  protected readonly insumosActivos = computed(() => this.insumos().filter((i) => i.activo));
  protected readonly hoy = hoyLima();

  protected readonly total = computed(() =>
    this.lineas().reduce((suma, l) => suma + (PATRON_MONTO.test(l.costo.trim()) ? aNumero(l.costo) : 0), 0),
  );

  protected readonly errores = computed(() => {
    const e: Record<string, string> = {};
    if (this.proveedorId() === null) {
      e['proveedor'] = 'Elige el proveedor';
    }
    if (!this.fecha() || this.fecha() > this.hoy) {
      e['fecha'] = 'Elige el día (no puede ser futuro)';
    }
    if (this.tipoComprobante() !== 'NINGUNO' && !this.numero().trim()) {
      e['numero'] = 'Escribe el número (ej.: F001-123)';
    }
    const ids = new Set<number>();
    this.lineas().forEach((l, i) => {
      const insumo = this.insumoDe(l);
      if (!insumo) {
        e[`insumo-${i}`] = 'Elige el insumo';
      } else if (ids.has(insumo.id)) {
        e[`insumo-${i}`] = 'Este insumo ya está en otra línea';
      } else {
        ids.add(insumo.id);
      }
      if (!insumo || !cantidadValida(l.cantidad, insumo.unidad) || aNumero(l.cantidad) <= 0) {
        e[`cantidad-${i}`] = insumo?.unidad === 'UNIDAD' ? 'Un número entero' : 'Ej.: 2.5';
      }
      if (!PATRON_MONTO.test(l.costo.trim())) {
        e[`costo-${i}`] = 'Ej.: 45.50';
      }
    });
    if (this.lineas().length === 0) {
      e['lineas'] = 'Agrega al menos un insumo';
    } else if (this.total() <= 0) {
      e['lineas'] = 'El total debe ser mayor a S/ 0.00';
    }
    if (this.condicion() === 'CREDITO' && (!this.venceEn() || this.venceEn() < this.fecha())) {
      e['venceEn'] = 'Elige hasta cuándo pagar (desde el día de la compra)';
    }
    return e;
  });

  protected readonly hayErrores = computed(() => Object.keys(this.errores()).length > 0);

  abrir(proveedores: Proveedor[], insumos: Insumo[], precios: UltimoPrecio[], proveedorId: number | null = null): void {
    this.proveedores.set(proveedores);
    this.insumos.set(insumos);
    this.precios.set(new Map(precios.map((p) => [p.insumoId, p])));
    this.proveedorId.set(proveedorId);
    this.fecha.set(hoyLima());
    this.tipoComprobante.set('FACTURA');
    this.numero.set('');
    this.lineas.set([this.lineaVacia()]);
    this.condicion.set('CONTADO');
    this.metodo.set('EFECTIVO');
    this.deCaja.set(true);
    this.venceEn.set('');
    this.nota.set('');
    this.intento.set(false);
    this.error.set('');
    this.ocupado.set(false);
    this.dialogo().nativeElement.showModal();
  }

  private lineaVacia(): LineaForm {
    return { clave: this.siguienteClave++, insumoId: null, cantidad: '', costo: '' };
  }

  protected insumoDe(l: LineaForm): Insumo | undefined {
    return this.insumos().find((i) => i.id === l.insumoId);
  }

  protected ultimoPrecio(l: LineaForm): UltimoPrecio | undefined {
    return l.insumoId === null ? undefined : this.precios().get(l.insumoId);
  }

  /** Lo que sale cada unidad con lo escrito (para compararlo con la última compra). */
  protected unitarioActual(l: LineaForm): number | null {
    const cantidad = aNumero(l.cantidad);
    if (!PATRON_MONTO.test(l.costo.trim()) || !(cantidad > 0)) {
      return null;
    }
    return aNumero(l.costo) / cantidad;
  }

  protected cambiarLinea(clave: number, campo: 'insumoId' | 'cantidad' | 'costo', valor: string): void {
    this.lineas.update((lista) =>
      lista.map((l) =>
        l.clave !== clave ? l : campo === 'insumoId' ? { ...l, insumoId: valor ? Number(valor) : null } : { ...l, [campo]: valor },
      ),
    );
  }

  protected agregarLinea(): void {
    if (this.lineas().length < MAXIMO_LINEAS) {
      this.lineas.update((lista) => [...lista, this.lineaVacia()]);
    }
  }

  protected quitarLinea(clave: number): void {
    this.lineas.update((lista) => lista.filter((l) => l.clave !== clave));
  }

  protected elegirProveedor(valor: string): void {
    this.proveedorId.set(valor ? Number(valor) : null);
    this.proponerVencimiento();
  }

  protected elegirCondicion(condicion: Condicion): void {
    this.condicion.set(condicion);
    this.proponerVencimiento();
  }

  protected elegirFecha(valor: string): void {
    this.fecha.set(valor);
    this.proponerVencimiento();
  }

  protected elegirMetodo(valor: string): void {
    this.metodo.set(valor as MetodoProveedor);
    if (valor !== 'EFECTIVO') {
      this.deCaja.set(false);
    }
  }

  /** A crédito: el vencimiento se propone con los días de crédito del proveedor (o 15 días si no tiene). */
  private proponerVencimiento(): void {
    if (this.condicion() !== 'CREDITO' || !this.fecha()) {
      return;
    }
    const proveedor = this.proveedores().find((p) => p.id === this.proveedorId());
    this.venceEn.set(sumarDias(this.fecha(), proveedor?.diasCredito ?? 15));
  }

  protected nuevoProveedor(): void {
    this.ventanaProveedor().abrirNuevo();
  }

  protected alCrearProveedor(p: Proveedor): void {
    this.proveedores.update((lista) => [...lista, p].sort((a, b) => a.nombre.localeCompare(b.nombre)));
    this.proveedorId.set(p.id);
    this.proponerVencimiento();
  }

  protected mostrarError(campo: string): string {
    return this.intento() ? (this.errores()[campo] ?? '') : '';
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
    const contado = this.condicion() === 'CONTADO';
    const datos: CompraRequest = {
      proveedorId: this.proveedorId()!,
      fecha: this.fecha(),
      tipoComprobante: this.tipoComprobante(),
      numeroComprobante: this.tipoComprobante() === 'NINGUNO' ? null : this.numero().trim(),
      condicion: this.condicion(),
      venceEn: contado ? null : this.venceEn(),
      lineas: this.lineas().map((l) => ({
        insumoId: l.insumoId!,
        cantidad: aNumero(l.cantidad),
        costoTotal: aNumero(l.costo),
      })),
      metodoPago: contado ? this.metodo() : null,
      deCaja: contado && this.metodo() === 'EFECTIVO' && this.deCaja(),
      nota: this.nota().trim() || null,
    };
    this.error.set('');
    this.ocupado.set(true);
    this.api.registrar(datos).subscribe({
      next: (compra) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.registrada.emit(compra);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo registrar la compra. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }
}
