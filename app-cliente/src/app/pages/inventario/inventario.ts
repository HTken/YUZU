import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Observable } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { EnVivo, hayVentanaAbierta } from '../../core/en-vivo.service';
import { PATRON_MONTO, aNumero, fechaHora, normalizar, soles } from '../../core/formato';
import {
  CategoriaInsumo,
  CostoInsumo as Costo,
  FichaCosto,
  Insumo,
  InsumoDatos,
  InventarioApi,
  MovimientoDatos,
  MovimientoInsumo,
  PATRON_CANTIDAD,
  TIPOS_MOVIMIENTO,
  TipoMovimiento,
  UNIDADES,
  Unidad,
  abreviatura,
  calcularMovimiento,
  cantidadConSigno,
  cantidadValida,
  conUnidad,
  etiquetaTipo,
} from '../../core/inventario.api';
import { PlanService } from '../../core/plan.service';
import { ClaveCategoria, ItemPanel, PanelCategorias } from '../configuracion/catalogo/panel-categorias';
import { ComprasApi, Proveedor } from '../../core/compras.api';
import { CostoInsumo } from './costo-insumo';

type Filtro = 'TODOS' | 'BAJO' | 'AGOTADO' | 'SIN_COSTO' | 'INACTIVO';

/** Cada cuánto se vuelve a pedir el inventario, por si se corta la conexión en vivo. */
const REFRESCO_MS = 30000;

/** Lo que se muestra mientras la persona escribe la cantidad de un movimiento. */
interface VistaCalculo {
  vacio: boolean;
  error: string;
  /** "17.5 kg"; vacío si todavía no se puede calcular. */
  resultado: string;
}

/** Inventario: insumos con su stock, entradas, salidas, mermas, ajustes por conteo y alertas de stock bajo. */
@Component({
  selector: 'app-inventario',
  imports: [ReactiveFormsModule, PanelCategorias, CostoInsumo],
  templateUrl: './inventario.html',
  styleUrls: ['./inventario.css', './tabla-celular.css', '../configuracion/catalogo/con-categorias.css', './inventario-categorias.css', '../configuracion/catalogo/ventana-doble.css', './insumo-ficha.css', './inventario-panel.css'],
})
export class Inventario implements OnInit {
  /** true si se abrió como pestaña de Productos: el título y los enlaces de arriba ya están en las pestañas. */
  protected readonly enProductos = inject(ActivatedRoute).snapshot.data['enProductos'] === true;

  private readonly api = inject(InventarioApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly enVivo = inject(EnVivo);
  private readonly destruccion = inject(DestroyRef);
  private readonly dialogoConteo = viewChild.required<ElementRef<HTMLDialogElement>>('dlgConteo');
  private readonly dialogoInsumo = viewChild.required<ElementRef<HTMLDialogElement>>('dlgInsumo');
  private readonly dialogoMovimiento = viewChild.required<ElementRef<HTMLDialogElement>>('dlgMovimiento');
  private readonly dialogoHistorial = viewChild.required<ElementRef<HTMLDialogElement>>('dlgHistorial');
  private readonly dialogoCategoria = viewChild.required<ElementRef<HTMLDialogElement>>('dlgCategoria');

  protected readonly planes = inject(PlanService);

  protected readonly soles = soles;
  protected readonly fechaHora = fechaHora;
  protected readonly abreviatura = abreviatura;
  protected readonly conUnidad = conUnidad;
  protected readonly cantidadConSigno = cantidadConSigno;
  protected readonly etiquetaTipo = etiquetaTipo;
  protected readonly unidades = UNIDADES;

  /** Crear y editar insumos, y ajustar el stock después de contar, es del administrador. */
  protected readonly esAdmin = computed(() => this.auth.sesion()?.rol === 'ADMIN');

  protected readonly insumos = signal<Insumo[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorLista = signal('');
  protected readonly aviso = signal('');

  protected readonly filtro = signal<Filtro>('TODOS');
  protected readonly busqueda = signal('');

  // ------------------------------------------------------------------ costos (solo el administrador)

  private readonly comprasApi = inject(ComprasApi);
  private readonly costoInsumo = viewChild(CostoInsumo);
  private readonly costos = signal<ReadonlyMap<number, Costo>>(new Map());
  protected readonly proveedores = signal<Proveedor[]>([]);
  protected readonly ficha = signal<FichaCosto | null>(null);

  protected costoDe(insumo: Insumo): Costo | undefined {
    return this.costos().get(insumo.id);
  }

  protected precioUnitario(monto: number): string {
    return monto > 0 && monto < 0.1 ? `S/ ${monto.toFixed(4)}` : soles(monto);
  }

  private cargarCostos(): void {
    if (this.esAdmin()) {
      this.api.costos().subscribe({
        next: (lista) => this.costos.set(new Map(lista.map((c) => [c.insumoId, c]))),
        error: () => {},
      });
    }
  }

  /** La parte de costos de la ventana, y los proveedores para elegir el habitual. */
  private abrirCosto(insumoId: number | null): void {
    this.ficha.set(null);
    this.comprasApi.proveedores().subscribe({ next: (p) => this.proveedores.set(p), error: () => {} });
    this.costoInsumo()?.abrir(insumoId);
  }

  protected alCargarFicha(ficha: FichaCosto | null): void {
    this.ficha.set(ficha);
    this.formInsumo.controls.proveedorId.setValue(ficha?.proveedorId ?? 0);
  }

  /** Los proveedores activos y, si es otro, el que ya tiene. */
  protected opcionesProveedor(): Proveedor[] {
    const actual = this.ficha()?.proveedorId;
    return this.proveedores().filter((p) => p.activo || p.id === actual);
  }

  /** Lo que hay de este insumo: en uno nuevo, lo que se escribe como stock inicial. */
  protected stockDeLaFicha(): number {
    const editando = this.editando();
    if (editando) {
      return editando.stockActual;
    }
    const inicial = aNumero(this.formInsumo.controls.stockInicial.value.trim() || '0');
    return inicial > 0 ? inicial : 0;
  }

  // ------------------------------------------------------------------ categorías

  protected readonly categorias = signal<CategoriaInsumo[]>([]);
  protected readonly categoria = signal<ClaveCategoria>('TODAS');

  /** La lista de la izquierda: todas, cada categoría y, si hay, los que no tienen. */
  protected readonly itemsPanel = computed<ItemPanel[]>(() => {
    const activos = this.insumos().filter((i) => i.activo);
    if (this.categorias().length === 0) {
      return [];
    }
    const sin = activos.filter((i) => i.categoriaId === null).length;
    return [
      { clave: 'TODAS', nombre: 'Todas', cuenta: activos.length },
      ...this.categorias().map((c) => ({
        clave: c.id,
        nombre: c.nombre,
        cuenta: activos.filter((i) => i.categoriaId === c.id).length,
        editable: this.esAdmin(),
      })),
      ...(sin > 0 ? [{ clave: 'SIN' as const, nombre: 'Sin categoría', cuenta: sin }] : []),
    ];
  });

  /** Los insumos de la categoría elegida (los filtros y el buscador van sobre estos). */
  private readonly deLaCategoria = computed(() => {
    const c = this.categoria();
    return this.insumos().filter(
      (i) => c === 'TODAS' || (c === 'SIN' ? i.categoriaId === null : i.categoriaId === c),
    );
  });

  protected elegirCategoria(c: ClaveCategoria): void {
    this.categoria.set(c);
    if (this.filtro() === 'INACTIVO') {
      this.filtro.set('TODOS');
    }
  }

  protected nombreCategoria(id: number | null): string {
    return this.categorias().find((c) => c.id === id)?.nombre ?? '';
  }

  /** La ventana de una categoría: null = cerrada; id null = nueva. */
  protected readonly editandoCategoria = signal<{ id: number | null; nombre: string; insumos: ReadonlySet<number> } | null>(
    null,
  );
  protected readonly errorCategoria = signal('');
  protected readonly confirmaBorrar = signal(false);

  protected abrirCategoria(id: number | null): void {
    const actual = this.categorias().find((c) => c.id === id);
    this.errorCategoria.set('');
    this.confirmaBorrar.set(false);
    this.editandoCategoria.set({
      id: actual?.id ?? null,
      nombre: actual?.nombre ?? '',
      insumos: new Set(actual ? this.insumos().filter((i) => i.categoriaId === actual.id).map((i) => i.id) : []),
    });
    this.dialogoCategoria().nativeElement.showModal();
  }

  protected escribirCategoria(nombre: string): void {
    this.editandoCategoria.update((c) => (c ? { ...c, nombre } : c));
  }

  protected marcarEnCategoria(id: number, marcado: boolean): void {
    this.editandoCategoria.update((c) => {
      if (!c) {
        return c;
      }
      const insumos = new Set(c.insumos);
      if (marcado) {
        insumos.add(id);
      } else {
        insumos.delete(id);
      }
      return { ...c, insumos };
    });
  }

  protected guardarCategoria(): void {
    const c = this.editandoCategoria();
    if (!c || this.guardando()) {
      return;
    }
    if (!c.nombre.trim()) {
      this.errorCategoria.set('Escribe el nombre de la categoría, por ejemplo «Verduras».');
      return;
    }
    this.enviarCategoria(this.api.guardarCategoria(c.id, c.nombre.trim(), [...c.insumos]), `Categoría guardada: ${c.nombre.trim()}.`);
  }

  protected borrarCategoria(): void {
    const c = this.editandoCategoria();
    if (!c || c.id === null || this.guardando()) {
      return;
    }
    this.categoria.set('TODAS');
    this.enviarCategoria(this.api.eliminarCategoria(c.id), 'Categoría eliminada. Sus insumos quedaron sin categoría.');
  }

  private enviarCategoria(peticion: Observable<CategoriaInsumo[]>, aviso: string): void {
    this.guardando.set(true);
    this.errorCategoria.set('');
    peticion.subscribe({
      next: (categorias) => {
        this.guardando.set(false);
        this.categorias.set(categorias);
        this.dialogoCategoria().nativeElement.close();
        this.aviso.set(aviso);
        this.cargar(true);
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorCategoria.set(e.error?.mensaje ?? 'No se pudo guardar. Inténtalo de nuevo.');
      },
    });
  }

  protected readonly conteo = computed(() => {
    const lista = this.deLaCategoria();
    return {
      todos: lista.filter((i) => i.activo).length,
      bajo: lista.filter((i) => i.estado === 'BAJO').length,
      agotado: lista.filter((i) => i.estado === 'AGOTADO').length,
      sinCosto: lista.filter((i) => i.activo && !this.costos().has(i.id)).length,
      inactivo: lista.filter((i) => i.estado === 'INACTIVO').length,
    };
  });

  /** Las tarjetas de arriba: de todo el inventario, sin importar la categoría elegida. */
  protected readonly resumen = computed(() => {
    const activos = this.insumos().filter((i) => i.activo);
    const costos = this.costos();
    return {
      activos: activos.length,
      agotados: activos.filter((i) => i.estado === 'AGOTADO').length,
      bajos: activos.filter((i) => i.estado === 'BAJO').length,
      sinCosto: activos.filter((i) => !costos.has(i.id)).length,
      valorizado: activos.reduce((suma, i) => suma + (costos.get(i.id)?.costoUnitario ?? 0) * i.stockActual, 0),
    };
  });

  /** Lo que vale lo que hay de ese insumo; null si no tiene costo. */
  protected valorizado(insumo: Insumo): number | null {
    const costo = this.costos().get(insumo.id);
    return costo ? costo.costoUnitario * insumo.stockActual : null;
  }

  protected verFiltro(filtro: Filtro): void {
    this.categoria.set('TODAS');
    this.busqueda.set('');
    this.filtro.set(filtro);
  }

  // ------------------------------------------------------------------ conteo físico

  /** Lo que se va escribiendo: id del insumo -> lo contado. */
  protected readonly contados = signal<ReadonlyMap<number, string>>(new Map());
  protected readonly errorConteo = signal('');

  protected readonly paraContar = computed(() => this.insumos().filter((i) => i.activo));

  protected abrirConteo(): void {
    this.contados.set(new Map());
    this.errorConteo.set('');
    this.dialogoConteo().nativeElement.showModal();
  }

  protected escribirContado(id: number, texto: string): void {
    this.contados.update((mapa) => new Map(mapa).set(id, texto));
    this.errorConteo.set('');
  }

  /** Lo contado menos lo del sistema; null si no se escribió o no es un número válido. */
  protected diferenciaDe(insumo: Insumo): number | null {
    const texto = (this.contados().get(insumo.id) ?? '').trim();
    if (texto === '' || !cantidadValida(texto, insumo.unidad)) {
      return null;
    }
    return Math.round((aNumero(texto) - insumo.stockActual) * 1000) / 1000;
  }

  protected conDiferencia(): number {
    return this.paraContar().filter((i) => (this.diferenciaDe(i) ?? 0) !== 0).length;
  }

  protected guardarConteo(): void {
    if (this.guardando()) {
      return;
    }
    const lineas: { insumoId: number; contado: number }[] = [];
    for (const i of this.paraContar()) {
      const texto = (this.contados().get(i.id) ?? '').trim();
      if (texto === '') {
        continue;
      }
      if (!cantidadValida(texto, i.unidad)) {
        this.errorConteo.set(
          `Revisa lo contado de ${i.nombre}: ${i.unidad === 'UNIDAD' ? 'un número entero' : 'un número con hasta 3 decimales'}.`,
        );
        return;
      }
      lineas.push({ insumoId: i.id, contado: aNumero(texto) });
    }
    if (lineas.length === 0) {
      this.errorConteo.set('Escribe lo que contaste de al menos un insumo.');
      return;
    }
    this.guardando.set(true);
    this.api.contar(lineas).subscribe({
      next: (r) => {
        this.guardando.set(false);
        this.dialogoConteo().nativeElement.close();
        this.aviso.set(
          r.ajustados === 0
            ? `Conteo de ${r.contados} insumos: todo coincide, no hubo que ajustar nada.`
            : `Conteo guardado: se ajustaron ${r.ajustados} de ${r.contados} insumos.`,
        );
        this.cargar(true);
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorConteo.set(e.error?.mensaje ?? 'No se pudo guardar el conteo. Inténtalo de nuevo.');
      },
    });
  }

  protected readonly visibles = computed(() => {
    const filtro = this.filtro();
    const texto = normalizar(this.busqueda());

    return this.deLaCategoria().filter((i) => {
      const coincideFiltro =
        filtro === 'TODOS' ? i.activo : filtro === 'SIN_COSTO' ? i.activo && !this.costos().has(i.id) : i.estado === filtro;
      return coincideFiltro && (texto === '' || normalizar(i.nombre).includes(texto));
    });
  });

  protected readonly guardando = signal(false);

  // ------------------------------------------------------------------ insumo (crear y editar)

  /** null = creando; con valor = editando ese insumo. */
  protected readonly editando = signal<Insumo | null>(null);
  protected readonly errorForm = signal('');

  protected readonly formInsumo = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(80)]],
    unidad: this.fb.control<Unidad>('KG'),
    stockMinimo: ['0', [Validators.required, Validators.pattern(PATRON_CANTIDAD)]],
    stockInicial: ['', Validators.pattern(PATRON_CANTIDAD)],
    activo: [true],
    /** 0 = sin categoría. */
    categoriaId: [0],
    /** 0 = ninguno. */
    proveedorId: [0],
  });

  // ------------------------------------------------------------------ movimiento

  protected readonly movInsumo = signal<Insumo | null>(null);
  protected readonly tipo = signal<TipoMovimiento>('ENTRADA');
  protected readonly cantidadEscrita = signal('');
  protected readonly costoEscrito = signal('');
  protected readonly notaEscrita = signal('');
  protected readonly errorMovimiento = signal('');

  /** El ajuste (corregir el stock después de contar) solo lo ve el administrador. */
  protected readonly tiposDisponibles = computed(() =>
    TIPOS_MOVIMIENTO.filter((t) => t.valor !== 'AJUSTE' || this.esAdmin()),
  );

  protected readonly ayudaTipo = computed(
    () => TIPOS_MOVIMIENTO.find((t) => t.valor === this.tipo())?.ayuda ?? '',
  );

  protected readonly etiquetaCantidad = computed(() => {
    switch (this.tipo()) {
      case 'ENTRADA':
        return 'Cantidad que entra';
      case 'SALIDA':
        return 'Cantidad que sale';
      case 'MERMA':
        return 'Cantidad perdida';
      default:
        return 'Cantidad contada (el total que hay ahora)';
    }
  });

  /** Cuánto quedaría en el stock, o por qué no se puede, apenas la persona escribe la cantidad. */
  protected readonly calculo = computed<VistaCalculo>(() => {
    const insumo = this.movInsumo();
    const texto = this.cantidadEscrita().trim();
    if (!insumo || texto === '') {
      return { vacio: true, error: '', resultado: '' };
    }
    if (!cantidadValida(texto, insumo.unidad)) {
      return {
        vacio: false,
        error:
          insumo.unidad === 'UNIDAD'
            ? 'Escribe un número entero, sin decimales'
            : 'Escribe un número con hasta 3 decimales',
        resultado: '',
      };
    }
    const c = calcularMovimiento(this.tipo(), insumo.stockActual, aNumero(texto), insumo.unidad);
    return {
      vacio: false,
      error: c.error,
      resultado: c.resultado === null ? '' : conUnidad(c.resultado, insumo.unidad),
    };
  });

  // ------------------------------------------------------------------ historial

  protected readonly historialDe = signal<Insumo | null>(null);
  protected readonly movimientos = signal<MovimientoInsumo[]>([]);
  protected readonly cargandoHistorial = signal(false);
  protected readonly errorHistorial = signal('');

  ngOnInit(): void {
    this.planes.cargar();
    this.cargar();

    // En vivo: al cobrar (se descuentan insumos) el stock se actualiza solo. Con una ventana abierta, espera.
    this.enVivo.alCambiar(['CAJA'], this.destruccion, () => this.cargar(true), () => !hayVentanaAbierta());
    const reloj = setInterval(() => {
      if (!hayVentanaAbierta()) {
        this.cargar(true);
      }
    }, REFRESCO_MS);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  /** Con silencioso = true no se vuelve a mostrar "Cargando…" (por ejemplo, después de guardar). */
  protected cargar(silencioso = false): void {
    if (!silencioso) {
      this.cargando.set(true);
    }
    this.errorLista.set('');

    this.api.categorias().subscribe({ next: (c) => this.categorias.set(c), error: () => {} });
    this.cargarCostos();
    this.api.insumos().subscribe({
      next: (lista) => {
        this.insumos.set(lista);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorLista.set(
          e.error?.mensaje ?? 'No se pudo cargar el inventario. Revisa tu conexión e inténtalo de nuevo.',
        );
      },
    });
  }

  protected elegirFiltro(filtro: Filtro): void {
    this.filtro.set(filtro);
  }

  protected buscar(texto: string): void {
    this.busqueda.set(texto);
  }

  protected cerrar(dialogo: HTMLDialogElement): void {
    dialogo.close();
  }

  // ------------------------------------------------------------------ insumo

  protected nuevoInsumo(): void {
    this.editando.set(null);
    this.errorForm.set('');
    const c = this.categoria();
    this.formInsumo.reset({
      nombre: '',
      unidad: 'KG',
      stockMinimo: '0',
      stockInicial: '',
      activo: true,
      categoriaId: typeof c === 'number' ? c : 0,
      proveedorId: 0,
    });
    this.abrirCosto(null);
    this.formInsumo.controls.unidad.enable();
    this.dialogoInsumo().nativeElement.showModal();
  }

  protected editarInsumo(insumo: Insumo): void {
    this.editando.set(insumo);
    this.errorForm.set('');
    this.formInsumo.reset({
      nombre: insumo.nombre,
      unidad: insumo.unidad,
      stockMinimo: String(insumo.stockMinimo),
      stockInicial: '',
      activo: insumo.activo,
      categoriaId: insumo.categoriaId ?? 0,
      proveedorId: 0,
    });
    this.abrirCosto(insumo.id);
    // Con movimientos, la unidad ya no se cambia: el stock guardado dejaría de tener sentido.
    if (insumo.unidadFija) {
      this.formInsumo.controls.unidad.disable();
    } else {
      this.formInsumo.controls.unidad.enable();
    }
    this.dialogoInsumo().nativeElement.showModal();
  }

  protected guardarInsumo(): void {
    if (this.guardando()) {
      return;
    }
    if (this.formInsumo.invalid) {
      this.formInsumo.markAllAsTouched();
      return;
    }

    const v = this.formInsumo.getRawValue();
    const editando = this.editando();
    const inicial = v.stockInicial.trim();

    if (
      !cantidadValida(v.stockMinimo, v.unidad) ||
      (!editando && inicial !== '' && !cantidadValida(inicial, v.unidad))
    ) {
      this.errorForm.set('Si el insumo se cuenta por unidades, escribe números enteros, sin decimales.');
      return;
    }

    const datos: InsumoDatos = {
      nombre: v.nombre.trim(),
      unidad: v.unidad,
      stockMinimo: aNumero(v.stockMinimo),
      activo: v.activo,
      categoriaId: v.categoriaId || null,
    };
    // "¿Cómo lo compras?": si tiene un error se corrige antes de guardar; si no cargó, no se toca.
    const costo = this.costoInsumo()?.paraGuardar();
    if (costo === null) {
      return;
    }
    if (costo) {
      datos.costo = { ...costo, proveedorId: v.proveedorId || null };
    }
    if (!editando) {
      datos.stockInicial = inicial === '' ? 0 : aNumero(inicial);
    }

    this.guardando.set(true);
    this.errorForm.set('');

    const peticion: Observable<Insumo> = editando
      ? this.api.actualizar(editando.id, datos)
      : this.api.crear(datos);

    peticion.subscribe({
      next: (guardado) => {
        this.guardando.set(false);
        this.dialogoInsumo().nativeElement.close();
        this.aviso.set(`${editando ? 'Cambios guardados' : 'Insumo creado'}: ${guardado.nombre}.`);
        this.cargar(true);
        // El contador "Insumos activos: X de Y" cambia con cada guardado.
        this.planes.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorForm.set(
          e.error?.mensaje ?? 'No se pudo guardar. Revisa tu conexión e inténtalo de nuevo.',
        );
      },
    });
  }

  // ------------------------------------------------------------------ movimiento

  protected abrirMovimiento(insumo: Insumo, tipo: TipoMovimiento = 'ENTRADA'): void {
    this.movInsumo.set(insumo);
    this.tipo.set(tipo);
    this.cantidadEscrita.set('');
    this.costoEscrito.set('');
    this.notaEscrita.set('');
    this.errorMovimiento.set('');
    this.dialogoMovimiento().nativeElement.showModal();
  }

  protected elegirTipo(tipo: TipoMovimiento): void {
    this.tipo.set(tipo);
    this.errorMovimiento.set('');
  }

  protected escribirCantidad(texto: string): void {
    this.cantidadEscrita.set(texto);
    this.errorMovimiento.set('');
  }

  protected guardarMovimiento(): void {
    const insumo = this.movInsumo();
    if (!insumo || this.guardando()) {
      return;
    }

    const calculo = this.calculo();
    if (calculo.vacio) {
      this.errorMovimiento.set('Escribe la cantidad');
      return;
    }
    if (calculo.error) {
      this.errorMovimiento.set(calculo.error);
      return;
    }

    const tipo = this.tipo();
    const nota = this.notaEscrita().trim();
    if (nota.length > 150) {
      this.errorMovimiento.set('La nota no puede pasar de 150 caracteres');
      return;
    }
    if (tipo === 'MERMA' && nota === '') {
      this.errorMovimiento.set('Cuenta qué pasó con la merma (por ejemplo: se malogró, se cayó, venció)');
      return;
    }

    let costo: number | null = null;
    const costoTexto = this.costoEscrito().trim();
    if (tipo === 'ENTRADA' && costoTexto !== '') {
      if (!PATRON_MONTO.test(costoTexto)) {
        this.errorMovimiento.set('El costo no es válido: escribe un monto con hasta 2 decimales');
        return;
      }
      costo = aNumero(costoTexto);
    }

    const datos: MovimientoDatos = {
      tipo,
      cantidad: aNumero(this.cantidadEscrita()),
      costoTotal: costo,
      nota: nota === '' ? null : nota,
    };

    this.guardando.set(true);
    this.errorMovimiento.set('');

    this.api.movimiento(insumo.id, datos).subscribe({
      next: (actualizado) => {
        this.guardando.set(false);
        this.dialogoMovimiento().nativeElement.close();
        this.insumos.update((lista) => lista.map((i) => (i.id === actualizado.id ? actualizado : i)));
        this.aviso.set(this.mensajeMovimiento(datos, actualizado));
        this.cargarCostos();
        // Si se ajustó desde la ficha abierta, su stock (y su costo, si cambió) se ponen al día.
        if (this.editando()?.id === actualizado.id && this.dialogoInsumo().nativeElement.open) {
          this.editando.set(actualizado);
        }
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorMovimiento.set(
          e.error?.mensaje ?? 'No se pudo registrar. Revisa tu conexión e inténtalo de nuevo.',
        );
        if (e.status === 409) {
          this.refrescarMovimiento(insumo.id);
        }
      },
    });
  }

  /** Si otra persona movió el stock mientras tanto, se vuelve a mostrar el stock real en la ventana. */
  private refrescarMovimiento(id: number): void {
    this.api.insumos().subscribe({
      next: (lista) => {
        this.insumos.set(lista);
        const actual = lista.find((i) => i.id === id);
        if (actual && this.movInsumo()?.id === id) {
          this.movInsumo.set(actual);
        }
      },
    });
  }

  private mensajeMovimiento(datos: MovimientoDatos, insumo: Insumo): string {
    const ahora = `Ahora hay ${conUnidad(insumo.stockActual, insumo.unidad)}.`;
    const cantidad = conUnidad(datos.cantidad, insumo.unidad);
    switch (datos.tipo) {
      case 'ENTRADA':
        return `Entrada registrada: +${cantidad} de ${insumo.nombre}. ${ahora}`;
      case 'SALIDA':
        return `Salida registrada: −${cantidad} de ${insumo.nombre}. ${ahora}`;
      case 'MERMA':
        return `Merma registrada: −${cantidad} de ${insumo.nombre}. ${ahora}`;
      default:
        return `Ajuste registrado en ${insumo.nombre}. ${ahora}`;
    }
  }

  // ------------------------------------------------------------------ historial

  protected verHistorial(insumo: Insumo): void {
    this.historialDe.set(insumo);
    this.movimientos.set([]);
    this.errorHistorial.set('');
    this.cargandoHistorial.set(true);
    this.dialogoHistorial().nativeElement.showModal();

    this.api.historial(insumo.id).subscribe({
      next: (lista) => {
        // Si mientras tanto se abrió el historial de otro insumo, esta respuesta ya no corresponde.
        if (this.historialDe()?.id === insumo.id) {
          this.movimientos.set(lista);
          this.cargandoHistorial.set(false);
        }
      },
      error: (e: HttpErrorResponse) => {
        if (this.historialDe()?.id === insumo.id) {
          this.cargandoHistorial.set(false);
          this.errorHistorial.set(e.error?.mensaje ?? 'No se pudo cargar el historial.');
        }
      },
    });
  }

  protected textoEstado(insumo: Insumo): string {
    switch (insumo.estado) {
      case 'BAJO':
        return 'Stock bajo';
      case 'AGOTADO':
        return 'Agotado';
      case 'INACTIVO':
        return 'Inactivo';
      default:
        return 'Normal';
    }
  }
}
