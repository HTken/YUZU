import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, catchError, forkJoin, of } from 'rxjs';

import { AuthService } from '../../../core/auth.service';
import { urlFoto } from '../../../core/carta.api';
import { CatalogoApi, Categoria, CopiaCarta, Producto } from '../../../core/catalogo.api';
import { InventarioApi, ResumenReceta } from '../../../core/inventario.api';
import { Area, ImpresionApi } from '../../../core/impresion.api';
import { PlanService } from '../../../core/plan.service';
import { CopiarCarta, textoCopia } from './copiar-carta';
import { FotoProducto } from './foto-producto';
import { RecetaProducto } from './receta-producto';
import { PrecioDias } from './precio-dias';
import { normalizar } from '../../../core/formato';

@Component({
  selector: 'app-productos',
  imports: [ReactiveFormsModule, RouterLink, FotoProducto, CopiarCarta, RecetaProducto, PrecioDias],
  templateUrl: './productos.html',
  styleUrls: ['./productos.css', './productos-fotos.css', './productos-sucursales.css', './productos-areas.css', './productos-celular.css', '../catalogo/ventana-doble.css', './productos-editar.css', '../catalogo/buscador.css'],
})
export class Productos implements OnInit {
  private readonly api = inject(CatalogoApi);
  private readonly impresionApi = inject(ImpresionApi);
  private readonly inventarioApi = inject(InventarioApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly dialogoCategoria = viewChild.required<ElementRef<HTMLDialogElement>>('dlgCategoria');
  private readonly dialogoProducto = viewChild.required<ElementRef<HTMLDialogElement>>('dlgProducto');
  private readonly ventanaFoto = viewChild.required(FotoProducto);
  protected readonly receta = viewChild(RecetaProducto);
  protected readonly precios = viewChild(PrecioDias);

  protected readonly urlFoto = urlFoto;

  protected readonly planes = inject(PlanService);

  /** Todos pueden ver la carta; solo el administrador la modifica. */
  protected readonly esAdmin = computed(() => this.auth.sesion()?.rol === 'ADMIN');

  /** Mejora 12: el dueño de varias sucursales puede copiar aquí la carta de otra. */
  protected readonly puedeCopiar = computed(() => this.esAdmin() && this.auth.variasSucursales());
  protected readonly resultadoCopia = signal<CopiaCarta | null>(null);
  protected readonly textoCopia = textoCopia;

  protected readonly categorias = signal<Categoria[]>([]);
  /** La Cocina (0) y las áreas que se hayan creado. */
  protected readonly areas = signal<Area[]>([]);
  protected readonly productos = signal<Producto[]>([]);
  /** Cuántos insumos tiene la receta de cada producto (solo para el administrador). */
  private readonly lineasReceta = signal<Record<number, number>>({});
  protected readonly cargando = signal(true);
  protected readonly errorLista = signal('');

  /** null = se muestran los productos de todas las categorías. */
  protected readonly filtro = signal<number | null>(null);

  protected readonly categoriasActivas = computed(() => this.categorias().filter((c) => c.activo));

  /** Lo escrito en el buscador. */
  protected readonly busqueda = signal('');

  protected readonly productosFiltrados = computed(() => {
    const id = this.filtro();
    const texto = normalizar(this.busqueda());
    return this.productos().filter(
      (p) =>
        (id === null || p.categoriaId === id) &&
        (texto === '' || normalizar(`${p.nombre} ${p.descripcion ?? ''}`).includes(texto)),
    );
  });

  protected readonly categoriaFiltrada = computed(() => {
    const id = this.filtro();
    return id === null ? null : (this.categorias().find((c) => c.id === id) ?? null);
  });

  /** null = creando; con valor = editando ese elemento. */
  protected readonly editandoCategoria = signal<Categoria | null>(null);
  protected readonly editandoProducto = signal<Producto | null>(null);
  protected readonly guardando = signal(false);
  protected readonly errorForm = signal('');

  /**
   * Categorías que se pueden elegir en el formulario de producto: las activas y, si se está
   * editando, también la categoría actual del producto aunque esté desactivada.
   */
  protected readonly opcionesCategoria = computed(() => {
    const actual = this.editandoProducto()?.categoriaId;
    return this.categorias().filter((c) => c.activo || c.id === actual);
  });

  protected readonly formCategoria = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(80)]],
    orden: [1, [Validators.required, Validators.min(0), Validators.max(9999), Validators.pattern(/^\d+$/)]],
    activo: [true],
    /** Dónde se prepara: -1 no se prepara, 0 Cocina, u otra área. */
    lugar: [0],
  });

  protected readonly formProducto = this.fb.group({
    categoriaId: this.fb.control<number | null>(null, Validators.required),
    nombre: ['', [Validators.required, Validators.maxLength(120)]],
    descripcion: ['', Validators.maxLength(300)],
    activo: [true],
  });

  ngOnInit(): void {
    this.planes.cargar();
    this.cargar();
  }

  protected alCopiar(resultado: CopiaCarta): void {
    this.resultadoCopia.set(resultado);
    this.planes.cargar();
    this.cargar();
  }

  /** Las áreas que se pueden elegir: las encendidas y la que ya tiene la categoría. */
  protected opcionesArea(): Area[] {
    const actual = this.editandoCategoria()?.areaId;
    return this.areas().filter((a) => a.activo || a.id === actual);
  }

  protected nombreArea(id: number): string {
    return this.areas().find((a) => a.id === id)?.nombre ?? '';
  }

  protected soles(monto: number): string {
    return `S/ ${monto.toFixed(2)}`;
  }

  protected textoReceta(productoId: number): string {
    const n = this.lineasReceta()[productoId] ?? 0;
    return n === 0 ? 'Sin receta' : n === 1 ? '1 insumo' : `${n} insumos`;
  }

  protected filtrar(categoriaId: number | null): void {
    this.filtro.set(categoriaId);
  }

  /** Con silencioso = true no se vuelve a mostrar "Cargando…" (por ejemplo, después de guardar). */
  protected cargar(silencioso = false): void {
    if (!silencioso) {
      this.cargando.set(true);
    }
    this.errorLista.set('');

    forkJoin({
      categorias: this.api.categorias(),
      productos: this.api.productos(),
      areas: this.impresionApi.areas().pipe(catchError(() => of([] as Area[]))),
      recetas: this.esAdmin()
        ? this.inventarioApi.resumenRecetas().pipe(catchError(() => of([] as ResumenReceta[])))
        : of([] as ResumenReceta[]),
    }).subscribe({
      next: ({ categorias, productos, areas, recetas }) => {
        this.lineasReceta.set(Object.fromEntries(recetas.map((r) => [r.productoId, r.lineas])));
        this.areas.set(areas);
        this.categorias.set(categorias);
        this.productos.set(productos);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorLista.set(
          e.error?.mensaje ?? 'No se pudo cargar la carta. Revisa tu conexión e inténtalo de nuevo.',
        );
      },
    });
  }

  // ------------------------------------------------------------------ categorías

  protected nuevaCategoria(): void {
    const siguiente = Math.max(0, ...this.categorias().map((c) => c.orden)) + 1;
    this.editandoCategoria.set(null);
    this.errorForm.set('');
    this.formCategoria.reset({ nombre: '', orden: siguiente, activo: true, lugar: 0 });
    this.dialogoCategoria().nativeElement.showModal();
  }

  protected editarCategoria(c: Categoria): void {
    this.editandoCategoria.set(c);
    this.errorForm.set('');
    this.formCategoria.reset({
      nombre: c.nombre,
      orden: c.orden,
      activo: c.activo,
      lugar: c.pasaPorCocina ? (c.areaId ?? 0) : -1,
    });
    this.dialogoCategoria().nativeElement.showModal();
  }

  protected guardarCategoria(): void {
    if (this.guardando()) {
      return;
    }
    if (this.formCategoria.invalid) {
      this.formCategoria.markAllAsTouched();
      return;
    }

    const v = this.formCategoria.getRawValue();
    const datos = {
      nombre: v.nombre.trim(),
      orden: Math.trunc(Number(v.orden)),
      activo: v.activo,
      pasaPorCocina: v.lugar !== -1,
      areaId: v.lugar === -1 ? 0 : Number(v.lugar),
    };
    const editando = this.editandoCategoria();

    this.enviar(
      editando ? this.api.actualizarCategoria(editando.id, datos) : this.api.crearCategoria(datos),
      this.dialogoCategoria().nativeElement,
    );
  }

  // ------------------------------------------------------------------- productos

  protected nuevoProducto(): void {
    const filtrada = this.categoriaFiltrada();
    const sugerida = filtrada?.activo ? filtrada : this.categoriasActivas()[0];

    this.editandoProducto.set(null);
    this.errorForm.set('');
    this.formProducto.reset({
      categoriaId: sugerida?.id ?? null,
      nombre: '',
      descripcion: '',
      activo: true,
    });
    this.precios()?.abrir(null, null);
    this.receta()?.abrir(null);
    this.dialogoProducto().nativeElement.showModal();
  }

  protected editarProducto(p: Producto): void {
    this.editandoProducto.set(p);
    this.errorForm.set('');
    this.formProducto.reset({
      categoriaId: p.categoriaId,
      nombre: p.nombre,
      descripcion: p.descripcion ?? '',
      activo: p.activo,
    });
    this.precios()?.abrir(p.precio, p.preciosDia);
    this.receta()?.abrir(p.id);
    this.dialogoProducto().nativeElement.showModal();
  }

  protected guardarProducto(): void {
    if (this.guardando()) {
      return;
    }
    const precio = this.precios()?.paraGuardar();
    if (this.formProducto.invalid) {
      this.formProducto.markAllAsTouched();
      return;
    }
    if (!precio) {
      return;
    }

    const v = this.formProducto.getRawValue();
    const datos = {
      categoriaId: v.categoriaId as number,
      nombre: v.nombre.trim(),
      descripcion: v.descripcion.trim() || null,
      precio: precio.precio,
      preciosDia: precio.preciosDia,
      activo: v.activo,
    };
    const editando = this.editandoProducto();

    // La receta se revisa antes de guardar nada: si tiene un error, se corrige primero.
    const receta = this.receta()?.paraGuardar();
    if (receta === null) {
      return;
    }

    const producto$ = editando ? this.api.actualizarProducto(editando.id, datos) : this.api.crearProducto(datos);
    const dialogo = this.dialogoProducto().nativeElement;
    if (receta === undefined) {
      this.enviar(producto$, dialogo);
      return;
    }

    this.guardando.set(true);
    this.errorForm.set('');
    producto$.subscribe({
      next: (guardado) => {
        this.inventarioApi.guardarReceta(guardado.id, receta.lineas, receta.descuentaInventario).subscribe({
          next: () => this.enviar(of(guardado), dialogo),
          error: (e: HttpErrorResponse) => {
            // El producto ya existe: si vuelve a guardar, se edita ese (no se crea otro).
            this.guardando.set(false);
            this.editandoProducto.set(guardado);
            this.errorForm.set(
              `El producto se guardó, pero la receta no: ${e.error?.mensaje ?? 'revisa tu conexión e inténtalo de nuevo.'}`,
            );
            this.cargar(true);
          },
        });
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  protected cerrar(dialogo: HTMLDialogElement): void {
    dialogo.close();
  }

  // ---------------------------------------------------------------------- común

  private enviar(peticion: Observable<unknown>, dialogo: HTMLDialogElement): void {
    this.guardando.set(true);
    this.errorForm.set('');

    peticion.subscribe({
      next: () => {
        this.guardando.set(false);
        dialogo.close();
        this.cargar(true);
        // El contador "Productos activos: X de Y" cambia con cada guardado.
        this.planes.cargar();
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  private fallo(e: HttpErrorResponse): void {
    this.guardando.set(false);
    this.errorForm.set(e.error?.mensaje ?? 'No se pudo guardar. Revisa tu conexión e inténtalo de nuevo.');
  }

  // ---------------------------------------------------------- fotos (carta QR)

  protected editarFoto(producto: Producto): void {
    this.ventanaFoto().abrir(producto);
  }

  protected alCambiarFoto(cambio: { id: number; foto: string | null }): void {
    this.productos.update((lista) => lista.map((p) => (p.id === cambio.id ? { ...p, foto: cambio.foto } : p)));
  }
}
