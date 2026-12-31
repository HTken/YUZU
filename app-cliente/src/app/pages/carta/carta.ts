import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute } from '@angular/router';

import { CartaApi, CartaMesa, CategoriaCarta, ProductoCarta, TipoLlamada, urlFoto } from '../../core/carta.api';
import { normalizar, soles } from '../../core/formato';

/** Después de tocar un botón, cuánto queda deshabilitado (el servidor igual evita los avisos repetidos). */
const ESPERA_BOTON_MS = 20000;

/**
 * La carta digital que ve el comensal al escanear el QR de su mesa, en su celular y sin iniciar sesión: los platos por
 * categoría (con foto, si tienen), un buscador y los botones "Llamar al mozo" y "Pedir la cuenta".
 */
@Component({
  selector: 'app-carta-publica',
  templateUrl: './carta.html',
  styleUrls: ['./carta.css', './carta-foto.css', './carta-opciones.css'],
})
export class CartaPublica implements OnInit {
  private readonly api = inject(CartaApi);
  private readonly ruta = inject(ActivatedRoute);
  private readonly titulo = inject(Title);
  private readonly destruccion = inject(DestroyRef);
  private readonly dialogoFoto = viewChild<ElementRef<HTMLDialogElement>>('dlgFoto');

  protected readonly soles = soles;

  /** "Personal · Fuente +S/ 18.00" */
  protected textoOpciones(opciones: { nombre: string; precio: number }[]): string {
    return opciones.map((o) => (o.precio > 0 ? `${o.nombre} +${soles(o.precio)}` : o.nombre)).join(' · ');
  }
  protected readonly urlFoto = urlFoto;

  private readonly codigo = this.ruta.snapshot.paramMap.get('codigo') ?? '';

  protected readonly carta = signal<CartaMesa | null>(null);
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly busqueda = signal('');

  /** El plato que se está viendo en grande. */
  protected readonly enGrande = signal<ProductoCarta | null>(null);

  protected readonly enviando = signal<TipoLlamada | null>(null);
  protected readonly esperando = signal<ReadonlySet<TipoLlamada>>(new Set());
  protected readonly mensaje = signal('');
  protected readonly mensajeError = signal(false);
  private relojMensaje: ReturnType<typeof setTimeout> | null = null;

  /** Las categorías con los platos que coinciden con la búsqueda (sin tildes ni mayúsculas). */
  protected readonly categorias = computed<CategoriaCarta[]>(() => {
    const carta = this.carta();
    if (!carta) {
      return [];
    }
    const texto = normalizar(this.busqueda().trim());
    if (!texto) {
      return carta.categorias;
    }
    return carta.categorias
      .map((c) => ({
        ...c,
        productos: c.productos.filter(
          (p) => normalizar(p.nombre).includes(texto) || normalizar(p.descripcion ?? '').includes(texto),
        ),
      }))
      .filter((c) => c.productos.length > 0);
  });

  ngOnInit(): void {
    this.titulo.setTitle('Carta');
    this.api.carta(this.codigo).subscribe({
      next: (carta) => {
        this.carta.set(carta);
        this.cargando.set(false);
        this.titulo.setTitle(`${carta.restaurante} · Carta`);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(
          e.error?.mensaje ??
            'No se pudo cargar la carta. Revisa tu conexión a internet y vuelve a escanear el código QR.',
        );
      },
    });
    this.destruccion.onDestroy(() => {
      if (this.relojMensaje) {
        clearTimeout(this.relojMensaje);
      }
    });
  }

  protected buscar(texto: string): void {
    this.busqueda.set(texto);
  }

  protected irA(categoria: CategoriaCarta): void {
    document.getElementById(`cat-${categoria.id}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  protected verEnGrande(p: ProductoCarta): void {
    if (!p.foto) {
      return;
    }
    this.enGrande.set(p);
    this.dialogoFoto()?.nativeElement.showModal();
  }

  protected cerrarFoto(): void {
    this.dialogoFoto()?.nativeElement.close();
  }

  protected llamar(tipo: TipoLlamada): void {
    if (this.enviando() || this.esperando().has(tipo)) {
      return;
    }
    this.enviando.set(tipo);
    this.api.llamar(this.codigo, tipo).subscribe({
      next: (r) => {
        this.enviando.set(null);
        this.mostrar(r.mensaje, false);
        this.esperando.update((s) => new Set([...s, tipo]));
        setTimeout(() => this.esperando.update((s) => new Set([...s].filter((t) => t !== tipo))), ESPERA_BOTON_MS);
      },
      error: (e: HttpErrorResponse) => {
        this.enviando.set(null);
        this.mostrar(
          e.error?.mensaje ?? 'No se pudo avisar. Revisa tu conexión a internet o haz una seña al personal.',
          true,
        );
      },
    });
  }

  private mostrar(texto: string, esError: boolean): void {
    this.mensaje.set(texto);
    this.mensajeError.set(esError);
    if (this.relojMensaje) {
      clearTimeout(this.relojMensaje);
    }
    this.relojMensaje = setTimeout(() => this.mensaje.set(''), 8000);
  }
}
