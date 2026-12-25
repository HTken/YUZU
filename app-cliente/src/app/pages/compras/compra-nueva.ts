import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';

import { CajaApi } from '../../core/caja.api';
import {
  CompraRequest,
  ComprasApi,
  Condicion,
  IgvModo,
  MetodoProveedor,
  Proveedor,
  TipoComprobante,
  UltimoPrecio,
} from '../../core/compras.api';
import { COMPROBANTES, METODOS_PROVEEDOR, fechaCompra, precioUnitario, totalesCompra } from '../../core/compras';
import { PATRON_MONTO, aNumero, centavos, soles } from '../../core/formato';
import { Insumo, InventarioApi, abreviatura, cantidadTexto, cantidadValida } from '../../core/inventario.api';
import { hoyLima, sumarDias } from '../../core/periodo';
import { ProveedorForm } from './proveedor-form';

interface Linea {
  insumoId: number;
  nombre: string;
  unidad: string;
  cantidad: number;
  importe: number;
}

const MAXIMO_LINEAS = 50;
const SERIES: Partial<Record<TipoComprobante, string>> = { FACTURA: 'F001', BOLETA: 'B001' };

/** Un número escrito con hasta "decimales" cifras, sin ceros de más: 9.5 → "9.50", 8.3333 → "8.3333". */
function escrito(valor: number, decimales: number): string {
  const fijo = valor.toFixed(decimales);
  return decimales > 2 ? fijo.replace(/(\.\d{2}\d*?)0+$/, '$1') : fijo;
}

/**
 * Registrar lo que llegó de un proveedor: a la izquierda el comprobante, el pago y el proveedor; a la derecha los
 * insumos, uno por uno, y los totales con descuento e IGV. Al guardar, el stock sube.
 */
@Component({
  selector: 'app-compra-nueva',
  imports: [RouterLink, ProveedorForm],
  templateUrl: './compra-nueva.html',
  styleUrl: './compra-nueva.css',
})
export class CompraNueva implements OnInit {
  private readonly api = inject(ComprasApi);
  private readonly inventario = inject(InventarioApi);
  private readonly caja = inject(CajaApi);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);
  private readonly ventanaProveedor = viewChild.required(ProveedorForm);
  private readonly selectorInsumo = viewChild<ElementRef<HTMLSelectElement>>('selectorInsumo');

  protected readonly comprobantes = COMPROBANTES;
  protected readonly metodos = METODOS_PROVEEDOR;
  protected readonly soles = soles;
  protected readonly abreviatura = abreviatura;
  protected readonly cantidadTexto = cantidadTexto;
  protected readonly precioUnitario = precioUnitario;
  protected readonly fechaCompra = fechaCompra;
  protected readonly hoy = hoyLima();

  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly insumos = signal<Insumo[]>([]);
  private readonly precios = signal<Map<number, UltimoPrecio>>(new Map());
  protected readonly cajaAbierta = signal(false);

  // ---- datos generales
  protected readonly condicion = signal<Condicion>('CONTADO');
  protected readonly tipoComprobante = signal<TipoComprobante>('FACTURA');
  protected readonly serie = signal('');
  protected readonly numero = signal('');
  protected readonly fecha = signal(hoyLima());
  protected readonly venceEn = signal('');
  protected readonly metodo = signal<MetodoProveedor>('EFECTIVO');
  protected readonly deCaja = signal(false);
  protected readonly proveedorId = signal<number | null>(null);
  protected readonly nota = signal('');

  // ---- lo que se está agregando
  protected readonly insumoId = signal<number | null>(null);
  protected readonly cantidad = signal('');
  protected readonly precio = signal('');
  protected readonly importe = signal('');
  protected readonly errorEntrada = signal('');

  // ---- detalle y totales
  protected readonly lineas = signal<Linea[]>([]);
  protected readonly actualizaPrecio = signal(true);
  protected readonly igvModo = signal<IgvModo>('INCLUIDO');
  protected readonly descuento = signal('');

  protected readonly intento = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');

  protected readonly proveedoresActivos = computed(() => this.proveedores().filter((p) => p.activo));
  protected readonly insumosActivos = computed(() => this.insumos().filter((i) => i.activo));
  protected readonly proveedor = computed(() => this.proveedores().find((p) => p.id === this.proveedorId()));
  protected readonly insumo = computed(() => this.insumos().find((i) => i.id === this.insumoId()));
  protected readonly ultimoPrecio = computed(() => {
    const id = this.insumoId();
    return id === null ? undefined : this.precios().get(id);
  });
  protected readonly seriePorDefecto = computed(() => SERIES[this.tipoComprobante()] ?? '001');

  protected readonly subtotal = computed(() => this.lineas().reduce((s, l) => s + centavos(l.importe), 0) / 100);
  private readonly descuentoNumero = computed(() => {
    const t = this.descuento().trim();
    return PATRON_MONTO.test(t) ? aNumero(t) : 0;
  });
  protected readonly totales = computed(() => totalesCompra(this.subtotal(), this.descuentoNumero(), this.igvModo()));

  /** El pago en efectivo al contado puede salir de la caja abierta. */
  protected readonly puedeSalirDeCaja = computed(() => this.condicion() === 'CONTADO' && this.metodo() === 'EFECTIVO');

  protected readonly errores = computed(() => {
    const e: Record<string, string> = {};
    if (this.proveedorId() === null) {
      e['proveedor'] = 'Elige el proveedor';
    }
    if (!this.fecha() || this.fecha() > this.hoy) {
      e['fecha'] = 'Elige el día (no puede ser futuro)';
    }
    if (this.tipoComprobante() !== 'NINGUNO' && !this.numero().trim()) {
      e['numero'] = 'Escribe el número';
    }
    if (this.condicion() === 'CREDITO' && (!this.venceEn() || this.venceEn() < this.fecha())) {
      e['venceEn'] = 'Elige hasta cuándo pagar';
    }
    const descuento = this.descuento().trim();
    if (descuento && !PATRON_MONTO.test(descuento)) {
      e['descuento'] = 'Ej.: 5 o 5.50';
    } else if (this.lineas().length > 0 && centavos(this.descuentoNumero()) >= centavos(this.subtotal())) {
      e['descuento'] = 'Debe ser menor que el subtotal';
    }
    if (this.lineas().length === 0) {
      e['lineas'] = 'Agrega al menos un insumo';
    } else if (this.insumoId() !== null && this.cantidad().trim()) {
      e['lineas'] = 'Tienes un insumo sin agregar: toca «Agregar» o borra su cantidad';
    }
    return e;
  });

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set('');
    forkJoin({
      proveedores: this.api.proveedores(),
      insumos: this.inventario.insumos(),
      precios: this.api.ultimosPrecios(),
      // Si no se puede saber si hay caja abierta, la compra se registra igual (el servidor lo revisa).
      caja: this.caja.estado().pipe(catchError(() => of(null))),
    }).subscribe({
      next: ({ proveedores, insumos, precios, caja }) => {
        this.proveedores.set(proveedores);
        this.insumos.set(insumos);
        this.precios.set(new Map(precios.map((p) => [p.insumoId, p])));
        this.cajaAbierta.set(!!caja?.abierta);
        this.deCaja.set(!!caja?.abierta);
        const pedido = Number(this.ruta.snapshot.queryParamMap.get('proveedor'));
        if (proveedores.some((p) => p.id === pedido && p.activo)) {
          this.proveedorId.set(pedido);
        }
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudo abrir el registro. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  // ------------------------------------------------------------- datos generales

  protected elegirCondicion(condicion: Condicion): void {
    this.condicion.set(condicion);
    this.proponerVencimiento();
  }

  protected elegirFecha(valor: string): void {
    this.fecha.set(valor);
    this.proponerVencimiento();
  }

  protected elegirProveedor(valor: string): void {
    this.proveedorId.set(valor ? Number(valor) : null);
    this.proponerVencimiento();
  }

  /** A crédito: el vencimiento se propone con los días de crédito del proveedor (o 15 si no tiene). */
  private proponerVencimiento(): void {
    if (this.condicion() === 'CREDITO' && this.fecha()) {
      this.venceEn.set(sumarDias(this.fecha(), this.proveedor()?.diasCredito ?? 15));
    }
  }

  protected nuevoProveedor(): void {
    this.ventanaProveedor().abrirNuevo();
  }

  protected alCrearProveedor(p: Proveedor): void {
    this.proveedores.update((lista) => [...lista, p].sort((a, b) => a.nombre.localeCompare(b.nombre)));
    this.proveedorId.set(p.id);
    this.proponerVencimiento();
  }

  // ------------------------------------------------------------- insumos

  /** Al elegir un insumo se propone lo que costó la última vez. */
  protected elegirInsumo(valor: string): void {
    this.insumoId.set(valor ? Number(valor) : null);
    this.errorEntrada.set('');
    const ultimo = this.ultimoPrecio();
    this.precio.set(ultimo ? escrito(ultimo.costoUnitario, 4) : '');
    this.calcularImporte();
  }

  protected escribirCantidad(valor: string): void {
    this.cantidad.set(valor);
    this.calcularImporte();
  }

  protected escribirPrecio(valor: string): void {
    this.precio.set(valor);
    this.calcularImporte();
  }

  /** Si se sabe cuánto costó todo junto, se escribe el importe y el precio por unidad sale solo. */
  protected escribirImporte(valor: string): void {
    this.importe.set(valor);
    const cantidad = aNumero(this.cantidad());
    const importe = aNumero(valor);
    if (cantidad > 0 && importe >= 0) {
      this.precio.set(escrito(importe / cantidad, 4));
    }
  }

  private calcularImporte(): void {
    const cantidad = aNumero(this.cantidad());
    const precio = aNumero(this.precio());
    this.importe.set(cantidad > 0 && precio >= 0 ? (Math.round(cantidad * precio * 100) / 100).toFixed(2) : '');
  }

  protected agregar(evento: Event): void {
    evento.preventDefault();
    this.aviso.set('');
    const insumo = this.insumo();
    const importe = this.importe().trim();
    if (!insumo) {
      this.errorEntrada.set('Elige el insumo.');
      return;
    }
    if (!cantidadValida(this.cantidad(), insumo.unidad) || !(aNumero(this.cantidad()) > 0)) {
      this.errorEntrada.set(insumo.unidad === 'UNIDAD' ? 'La cantidad va en números enteros.' : 'Escribe la cantidad, por ejemplo 2.5.');
      return;
    }
    if (!PATRON_MONTO.test(importe)) {
      this.errorEntrada.set('Escribe el precio por unidad o el importe.');
      return;
    }
    const cantidad = aNumero(this.cantidad());
    const ya = this.lineas().find((l) => l.insumoId === insumo.id);
    if (ya) {
      this.lineas.update((lista) =>
        lista.map((l) =>
          l.insumoId !== insumo.id
            ? l
            : {
                ...l,
                cantidad: Math.round((l.cantidad + cantidad) * 1000) / 1000,
                importe: (centavos(l.importe) + centavos(aNumero(importe))) / 100,
              },
        ),
      );
      this.aviso.set(`${insumo.nombre} ya estaba: se sumó a su línea.`);
    } else if (this.lineas().length >= MAXIMO_LINEAS) {
      this.errorEntrada.set(`Una compra puede tener hasta ${MAXIMO_LINEAS} insumos.`);
      return;
    } else {
      this.lineas.update((lista) => [
        ...lista,
        { insumoId: insumo.id, nombre: insumo.nombre, unidad: insumo.unidad, cantidad, importe: aNumero(importe) },
      ]);
    }
    this.insumoId.set(null);
    this.cantidad.set('');
    this.precio.set('');
    this.importe.set('');
    this.errorEntrada.set('');
    const selector = this.selectorInsumo()?.nativeElement;
    if (selector) {
      selector.value = '';
      selector.focus();
    }
  }

  protected quitar(insumoId: number): void {
    this.aviso.set('');
    this.lineas.update((lista) => lista.filter((l) => l.insumoId !== insumoId));
  }

  // ------------------------------------------------------------- guardar

  protected readonly faltaCorregir = computed(() => this.intento() && Object.keys(this.errores()).length > 0);

  protected mostrarError(campo: string): string {
    return this.intento() ? (this.errores()[campo] ?? '') : '';
  }

  protected guardar(): void {
    this.intento.set(true);
    this.error.set('');
    if (Object.keys(this.errores()).length > 0 || this.ocupado()) {
      return;
    }
    const contado = this.condicion() === 'CONTADO';
    const serie = this.serie().trim();
    const numero = this.numero().trim();
    const datos: CompraRequest = {
      proveedorId: this.proveedorId()!,
      fecha: this.fecha(),
      tipoComprobante: this.tipoComprobante(),
      numeroComprobante: this.tipoComprobante() === 'NINGUNO' ? null : serie ? `${serie}-${numero}` : numero,
      condicion: this.condicion(),
      venceEn: contado ? null : this.venceEn(),
      lineas: this.lineas().map((l) => ({ insumoId: l.insumoId, cantidad: l.cantidad, costoTotal: l.importe })),
      metodoPago: contado ? this.metodo() : null,
      deCaja: this.puedeSalirDeCaja() && this.deCaja(),
      nota: this.nota().trim() || null,
      descuento: this.descuentoNumero(),
      igvModo: this.igvModo(),
      actualizaPrecio: this.actualizaPrecio(),
    };
    this.ocupado.set(true);
    this.api.registrar(datos).subscribe({
      next: (c) => {
        const insumos = c.lineas.length === 1 ? 'el stock de 1 insumo subió' : `el stock de ${c.lineas.length} insumos subió`;
        void this.router.navigate(['/compras'], {
          state: { aviso: `Compra a ${c.compra.proveedor} por ${soles(c.compra.total)} registrada: ${insumos}.` },
        });
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo registrar la compra. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }
}
