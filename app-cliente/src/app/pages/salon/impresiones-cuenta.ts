import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';

import { imprimirDocumentoDe } from '../../core/documentos';
import { EstacionImpresion } from '../../core/estacion-impresion.service';
import { hora, soles } from '../../core/formato';
import { DocumentoImpresion, ImpresionApi, ImpresionResumen } from '../../core/impresion.api';

/** Las ventanas de una cuenta para imprimir: la precuenta recién sacada y las comandas (para reimprimirlas). */
@Component({
  selector: 'app-impresiones-cuenta',
  templateUrl: './impresiones-cuenta.html',
  styleUrl: './impresiones-cuenta.css',
})
export class ImpresionesCuenta {
  private readonly api = inject(ImpresionApi);
  protected readonly estacion = inject(EstacionImpresion);
  private readonly dialogoPrecuenta = viewChild.required<ElementRef<HTMLDialogElement>>('dlgPrecuenta');
  private readonly dialogoComandas = viewChild.required<ElementRef<HTMLDialogElement>>('dlgComandas');

  protected readonly soles = soles;
  protected readonly hora = hora;

  protected readonly precuenta = signal<DocumentoImpresion | null>(null);
  protected readonly titulo = signal('');
  protected readonly comandas = signal<ImpresionResumen[]>([]);
  protected readonly cargando = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');

  mostrarPrecuenta(documento: DocumentoImpresion): void {
    this.precuenta.set(documento);
    this.dialogoPrecuenta().nativeElement.showModal();
  }

  verComandas(pedidoId: number, etiqueta: string): void {
    this.titulo.set(etiqueta);
    this.comandas.set([]);
    this.error.set('');
    this.aviso.set('');
    this.cargando.set(true);
    this.dialogoComandas().nativeElement.showModal();
    this.api.deLaCuenta(pedidoId).subscribe({
      next: (lista) => {
        this.comandas.set(lista);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudieron cargar las comandas. Inténtalo de nuevo.');
      },
    });
  }

  protected imprimirPrecuentaAqui(): void {
    const documento = this.precuenta();
    if (documento) {
      void imprimirDocumentoDe(documento);
    }
  }

  /** Vuelve a la cola: la saca el equipo que tenga la impresora de esa área. */
  protected reimprimir(c: ImpresionResumen): void {
    if (this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.error.set('');
    this.aviso.set('');
    this.api.reimprimir(c.id).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.aviso.set(`Se mandó a la impresora de ${c.area}.`);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo mandar a imprimir. Inténtalo de nuevo.');
      },
    });
  }

  protected imprimirAqui(c: ImpresionResumen): void {
    this.error.set('');
    this.aviso.set('');
    this.api.documento(c.id).subscribe({
      next: (documento) => void imprimirDocumentoDe({ ...documento, copia: true }),
      error: (e: HttpErrorResponse) => this.error.set(e.error?.mensaje ?? 'No se pudo preparar. Inténtalo de nuevo.'),
    });
  }

  protected cerrarPrecuenta(): void {
    this.dialogoPrecuenta().nativeElement.close();
  }

  protected cerrarComandas(): void {
    this.dialogoComandas().nativeElement.close();
  }
}
