import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { Observable, forkJoin } from 'rxjs';

import { CatalogoApi, Categoria, Producto } from '../../../core/catalogo.api';
import { PATRON_MONTO, aNumero, normalizar, soles } from '../../../core/formato';
import { GrupoOpciones, GrupoRequest, Opcion, OpcionesApi, reglaDeGrupo } from '../../../core/opciones.api';
import { ClaveCategoria, ItemPanel, PanelCategorias } from '../catalogo/panel-categorias';

/** Una opción mientras se edita: el precio es lo que se escribe. */
interface Fila {
  clave: number;
  id: number | null;
  nombre: string;
  precio: string;
  activo: boolean;
}

interface Borrador {
  id: number | null;
  nombre: string;
  obligatorio: boolean;
  varias: boolean;
  /** Cuántas como mucho cuando son varias; vacío = todas. */
  hasta: string;
  filas: Fila[];
  productos: ReadonlySet<number>;
}

/** Configuración > Toppings y opciones: los grupos, sus opciones con precio y en qué platos se ofrecen. */
@Component({
  selector: 'app-toppings',
  imports: [PanelCategorias],
  templateUrl: './toppings.html',
  styleUrls: ['./toppings.css', './toppings-formulario.css', './toppings-tabla.css', '../catalogo/con-categorias.css', '../catalogo/buscador.css'],
})
export class Toppings implements OnInit {
  private readonly api = inject(OpcionesApi);
  private readonly catalogo = inject(CatalogoApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly dialogoBorrar = viewChild.required<ElementRef<HTMLDialogElement>>('dlgBorrar');
  private readonly dialogoTopping = viewChild.required<ElementRef<HTMLDialogElement>>('dlgTopping');

  protected readonly soles = soles;
  protected readonly regla = reglaDeGrupo;

  protected readonly grupos = signal<GrupoOpciones[]>([]);
  private readonly categorias = signal<Categoria[]>([]);
  private readonly productos = signal<Producto[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly borrador = signal<Borrador | null>(null);
  protected readonly aBorrar = signal<GrupoOpciones | null>(null);
  private siguienteClave = 0;

  /** Los productos activos por categoría, para marcar en cuáles va el grupo. */
  protected readonly porCategoria = computed(() =>
    this.categorias()
      .map((c) => ({ ...c, productos: this.productos().filter((p) => p.categoriaId === c.id && p.activo) }))
      .filter((c) => c.productos.length > 0),
  );

  // Los grupos hacen de categorías: a la izquierda se elige uno y a la derecha se ven sus toppings.
  protected readonly elegido = signal<ClaveCategoria>('TODAS');

  protected readonly itemsPanel = computed<ItemPanel[]>(() => {
    const grupos = this.grupos();
    if (grupos.length === 0) {
      return [];
    }
    return [
      { clave: 'TODAS', nombre: 'Todos', cuenta: grupos.reduce((s, g) => s + g.opciones.length, 0) },
      ...grupos.map((g) => ({ clave: g.id, nombre: g.nombre, cuenta: g.opciones.length, editable: true })),
    ];
  });

  protected readonly grupoElegido = computed(() => this.grupos().find((g) => g.id === this.elegido()) ?? null);

  /** Lo escrito en el buscador. */
  protected readonly busqueda = signal('');

  /** Las filas de la tabla: los toppings del grupo elegido (o todos) que coinciden con lo buscado. */
  protected readonly filas = computed(() => {
    const grupo = this.grupoElegido();
    const texto = normalizar(this.busqueda());
    return (grupo ? [grupo] : this.grupos())
      .flatMap((g) => g.opciones.map((o) => ({ grupo: g, opcion: o })))
      .filter((f) => texto === '' || normalizar(`${f.opcion.nombre} ${f.grupo.nombre}`).includes(texto));
  });

  /** Los nombres de los platos donde se ofrece el grupo. */
  protected platosDe(g: GrupoOpciones): string {
    return this.productos()
      .filter((p) => p.activo && g.productoIds.includes(p.id))
      .map((p) => p.nombre)
      .join(', ');
  }

  protected editarGrupo(id: number): void {
    this.abrir(this.grupos().find((g) => g.id === id) ?? null);
  }

  // ---------------------------------------------------------------------- un topping

  /** La ventana de un topping: null = cerrada; opcionId null = nuevo. */
  protected readonly topping = signal<{
    opcionId: number | null;
    grupoId: number;
    nombre: string;
    precio: string;
    activo: boolean;
  } | null>(null);

  protected abrirTopping(fila: { grupo: GrupoOpciones; opcion: Opcion } | null): void {
    const grupo = fila?.grupo ?? this.grupoElegido() ?? this.grupos()[0];
    if (!grupo) {
      return;
    }
    this.error.set('');
    const o = fila?.opcion;
    this.topping.set({
      opcionId: o?.id ?? null,
      grupoId: grupo.id,
      nombre: o?.nombre ?? '',
      precio: o && o.precio > 0 ? o.precio.toFixed(2) : '',
      activo: o?.activo ?? true,
    });
    this.dialogoTopping().nativeElement.showModal();
  }

  protected cambiarTopping(cambio: { grupoId?: number; nombre?: string; precio?: string; activo?: boolean }): void {
    this.topping.update((t) => (t ? { ...t, ...cambio } : t));
  }

  protected cerrarTopping(): void {
    this.dialogoTopping().nativeElement.close();
  }

  protected esElUnico(grupoId: number): boolean {
    return (this.grupos().find((g) => g.id === grupoId)?.opciones.length ?? 0) <= 1;
  }

  protected guardarTopping(): void {
    const t = this.topping();
    const grupo = this.grupos().find((g) => g.id === t?.grupoId);
    if (!t || !grupo || this.ocupado()) {
      return;
    }
    if (!t.nombre.trim()) {
      this.error.set('Escribe el nombre del topping.');
      return;
    }
    if (t.precio.trim() !== '' && !PATRON_MONTO.test(t.precio.trim())) {
      this.error.set('Revisa el precio: un número como 2.50, o vacío si no cuesta más.');
      return;
    }
    const nuevo = {
      id: t.opcionId,
      nombre: t.nombre.trim(),
      precio: t.precio.trim() === '' ? 0 : aNumero(t.precio),
      activo: t.activo,
    };
    const opciones = grupo.opciones.map((o) => (o.id === t.opcionId ? nuevo : { ...o }));
    if (t.opcionId === null) {
      opciones.push(nuevo as (typeof opciones)[number]);
    }
    this.guardarOpciones(grupo, opciones, () => this.cerrarTopping());
  }

  protected quitarTopping(): void {
    const t = this.topping();
    const grupo = this.grupos().find((g) => g.id === t?.grupoId);
    if (t && grupo && t.opcionId !== null && !this.ocupado()) {
      this.guardarOpciones(
        grupo,
        grupo.opciones.filter((o) => o.id !== t.opcionId),
        () => this.cerrarTopping(),
      );
    }
  }

  /** "Se acabó" o "ya hay" sin abrir nada. */
  protected alternarAgotado(fila: { grupo: GrupoOpciones; opcion: Opcion }): void {
    if (!this.ocupado()) {
      const opciones = fila.grupo.opciones.map((o) => (o.id === fila.opcion.id ? { ...o, activo: !o.activo } : { ...o }));
      this.guardarOpciones(fila.grupo, opciones, () => {});
    }
  }

  private guardarOpciones(grupo: GrupoOpciones, opciones: GrupoRequest['opciones'], alTerminar: () => void): void {
    // Si se podían elegir todas, al agregar una se sigue pudiendo elegir todas.
    const todas = grupo.maximo > 1 && grupo.maximo >= grupo.opciones.length;
    this.enviar(
      this.api.actualizar(grupo.id, {
        nombre: grupo.nombre,
        minimo: grupo.minimo,
        maximo: todas ? Math.min(20, Math.max(grupo.maximo, opciones.length)) : grupo.maximo,
        opciones,
        productoIds: grupo.productoIds,
      }),
      alTerminar,
    );
  }

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set('');
    forkJoin({
      grupos: this.api.listar(),
      categorias: this.catalogo.categorias(),
      productos: this.catalogo.productos(),
    }).subscribe({
      next: ({ grupos, categorias, productos }) => {
        this.grupos.set(grupos);
        this.categorias.set(categorias);
        this.productos.set(productos);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudieron cargar los toppings. Inténtalo de nuevo.');
      },
    });
  }

  protected cuantosPlatos(g: GrupoOpciones): string {
    const activos = new Set(this.productos().filter((p) => p.activo).map((p) => p.id));
    const n = g.productoIds.filter((id) => activos.has(id)).length;
    return n === 0 ? 'Todavía en ningún plato' : `En ${n} ${n === 1 ? 'plato' : 'platos'}`;
  }

  // ---------------------------------------------------------------------- formulario

  protected abrir(grupo: GrupoOpciones | null): void {
    this.error.set('');
    this.borrador.set(
      grupo
        ? {
            id: grupo.id,
            nombre: grupo.nombre,
            obligatorio: grupo.minimo > 0,
            varias: grupo.maximo > 1,
            hasta: grupo.maximo > 1 ? String(grupo.maximo) : '',
            filas: grupo.opciones.map((o) =>
              this.fila(o.id, o.nombre, o.precio > 0 ? o.precio.toFixed(2) : '', o.activo),
            ),
            productos: new Set(grupo.productoIds),
          }
        : {
            id: null,
            nombre: '',
            obligatorio: false,
            varias: true,
            hasta: '',
            filas: [this.fila(null, '', '', true), this.fila(null, '', '', true)],
            productos: new Set<number>(),
          },
    );
    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected cambiar(cambio: Partial<Borrador>): void {
    this.borrador.update((b) => (b ? { ...b, ...cambio } : b));
  }

  protected cambiarFila(clave: number, cambio: Partial<Fila>): void {
    this.cambiar({ filas: this.borrador()!.filas.map((f) => (f.clave === clave ? { ...f, ...cambio } : f)) });
  }

  protected agregarFila(): void {
    this.cambiar({ filas: [...this.borrador()!.filas, this.fila(null, '', '', true)] });
  }

  protected quitarFila(clave: number): void {
    this.cambiar({ filas: this.borrador()!.filas.filter((f) => f.clave !== clave) });
  }

  protected marcarProducto(id: number, marcado: boolean): void {
    this.marcarProductos([id], marcado);
  }

  protected todos(productos: Producto[]): boolean {
    return productos.every((p) => this.borrador()!.productos.has(p.id));
  }

  protected marcarProductos(ids: number[], marcado: boolean): void {
    const nuevos = new Set(this.borrador()!.productos);
    for (const id of ids) {
      if (marcado) {
        nuevos.add(id);
      } else {
        nuevos.delete(id);
      }
    }
    this.cambiar({ productos: nuevos });
  }

  protected idsDe(productos: Producto[]): number[] {
    return productos.map((p) => p.id);
  }

  protected guardar(): void {
    const b = this.borrador();
    if (!b || this.ocupado()) {
      return;
    }
    const pedido = this.aPedido(b);
    if (typeof pedido === 'string') {
      this.error.set(pedido);
      return;
    }
    this.enviar(b.id === null ? this.api.crear(pedido) : this.api.actualizar(b.id, pedido), () => {
      // Un grupo recién creado queda a la vista.
      if (b.id === null) {
        this.elegido.set(this.grupos().find((g) => g.nombre === pedido.nombre)?.id ?? 'TODAS');
      }
      this.cerrar();
    });
  }

  /** Lo escrito convertido en lo que se guarda, o el problema que hay que corregir. */
  private aPedido(b: Borrador): GrupoRequest | string {
    if (!b.nombre.trim()) {
      return 'Escribe el nombre del grupo, por ejemplo «Extras» o «Tamaño».';
    }
    // Las filas en blanco no cuentan.
    const filas = b.filas.filter((f) => f.nombre.trim() || f.precio.trim());
    if (filas.length === 0) {
      return 'Agrega al menos una opción.';
    }
    const opciones: GrupoRequest['opciones'] = [];
    for (const f of filas) {
      if (!f.nombre.trim()) {
        return 'Hay un precio sin nombre.';
      }
      if (f.precio.trim() !== '' && !PATRON_MONTO.test(f.precio.trim())) {
        return `Revisa el precio de «${f.nombre.trim()}»: un número como 2.50, o vacío si no cuesta más.`;
      }
      const precio = f.precio.trim() === '' ? 0 : aNumero(f.precio);
      opciones.push({ id: f.id, nombre: f.nombre.trim(), precio, activo: f.activo });
    }
    let maximo = 1;
    if (b.varias) {
      maximo = b.hasta.trim() === '' ? Math.min(20, opciones.length) : Number(b.hasta);
      if (!Number.isInteger(maximo) || maximo < 1 || maximo > 20) {
        return 'En «hasta cuántas» escribe un número del 1 al 20, o déjalo vacío.';
      }
    }
    return { nombre: b.nombre.trim(), minimo: b.obligatorio ? 1 : 0, maximo, opciones, productoIds: [...b.productos] };
  }

  // ---------------------------------------------------------------------- eliminar

  protected pedirBorrar(grupo: GrupoOpciones): void {
    this.error.set('');
    this.aBorrar.set(grupo);
    this.dialogoBorrar().nativeElement.showModal();
  }

  protected borrar(): void {
    const g = this.aBorrar();
    if (g && !this.ocupado()) {
      this.enviar(this.api.eliminar(g.id), () => {
        this.elegido.set('TODAS');
        this.cerrarBorrar();
      });
    }
  }

  protected cerrarBorrar(): void {
    this.dialogoBorrar().nativeElement.close();
  }

  private enviar(peticion: Observable<GrupoOpciones[]>, alTerminar: () => void): void {
    this.ocupado.set(true);
    this.error.set('');
    peticion.subscribe({
      next: (grupos) => {
        this.ocupado.set(false);
        this.grupos.set(grupos);
        alTerminar();
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo guardar. Inténtalo de nuevo.');
      },
    });
  }

  private fila(id: number | null, nombre: string, precio: string, activo: boolean): Fila {
    return { clave: this.siguienteClave++, id, nombre, precio, activo };
  }
}
