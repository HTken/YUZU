import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';

import { TicketVenta } from '../../core/caja.api';
import { ComprobantesApi, FilaComprobante, TipoDocumento } from '../../core/comprobantes.api';
import { normalizar, soles } from '../../core/formato';
import { hoyLima } from '../../core/periodo';
import { construirTicketHtml, fechaTicket, imprimirTicket } from '../../core/ticket';
import { EnviarWhatsapp } from './enviar-whatsapp';

type Pestana = 'TODOS' | TipoDocumento;

const PESTANAS: { valor: Pestana; etiqueta: string }[] = [
  { valor: 'TODOS', etiqueta: 'Todos' },
  { valor: 'BOLETA', etiqueta: 'Boletas' },
  { valor: 'FACTURA', etiqueta: 'Facturas' },
  { valor: 'NOTA_CREDITO', etiqueta: 'Notas de crédito' },
  { valor: 'NOTA_VENTA', etiqueta: 'Notas de venta' },
];

const NOMBRES: Record<TipoDocumento, string> = {
  BOLETA: 'Boleta',
  FACTURA: 'Factura',
  NOTA_CREDITO: 'Nota de crédito',
  NOTA_VENTA: 'Nota de venta',
};

const DE_UNA_VEZ = 50;

/** "Boletas y facturas": los documentos de las ventas, para verlos e imprimirlos. */
@Component({
  selector: 'app-comprobantes',
  imports: [EnviarWhatsapp],
  templateUrl: './comprobantes.html',
  styleUrl: './comprobantes.css',
})
export class Comprobantes implements OnInit {
  private readonly api = inject(ComprobantesApi);
  private readonly ventana = viewChild.required<ElementRef<HTMLDialogElement>>('dlgDocumento');
  private readonly vista = viewChild.required<ElementRef<HTMLIFrameElement>>('vista');
  private readonly whatsapp = viewChild.required(EnviarWhatsapp);

  protected readonly pestanas = PESTANAS;
  protected readonly nombres = NOMBRES;
  protected readonly soles = soles;
  /** "02/01/2027 19:54" en hora de Lima. */
  protected readonly fecha = fechaTicket;

  protected readonly hasta = signal(hoyLima());
  protected readonly desde = signal(haceDias(29));
  protected readonly pestana = signal<Pestana>('TODOS');
  protected readonly busqueda = signal('');
  protected readonly filas = signal<FilaComprobante[]>([]);
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly mostradas = signal(DE_UNA_VEZ);
  /** El documento abierto en la ventana. */
  protected readonly abierto = signal<TicketVenta | null>(null);
  protected readonly titulo = signal('');
  protected readonly errorDocumento = signal('');

  protected readonly filtradas = computed(() => {
    const pestana = this.pestana();
    const texto = normalizar(this.busqueda());
    return this.filas().filter(
      (f) =>
        (pestana === 'TODOS' || f.tipo === pestana) &&
        (texto === '' || normalizar(`${f.numero} ${f.documento ?? ''} ${f.nombre ?? ''}`).includes(texto)),
    );
  });

  protected readonly visibles = computed(() => this.filtradas().slice(0, this.mostradas()));

  /** Las tarjetas de arriba: lo del periodo, sin contar lo anulado en los montos. */
  protected readonly resumen = computed(() => {
    const suma = (tipo: TipoDocumento): { cuantos: number; total: number } => {
      const vivos = this.filas().filter((f) => f.tipo === tipo && !f.anulado);
      return { cuantos: vivos.length, total: vivos.reduce((s, f) => s + Math.round(f.total * 100), 0) / 100 };
    };
    return {
      boletas: suma('BOLETA'),
      facturas: suma('FACTURA'),
      notasVenta: suma('NOTA_VENTA'),
      anulados: this.filas().filter((f) => f.anulado).length,
    };
  });

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    const desde = this.desde();
    const hasta = this.hasta();
    if (!desde || !hasta) {
      return;
    }
    if (desde > hasta) {
      this.error.set('La fecha "Desde" no puede ser después de "Hasta".');
      return;
    }
    this.cargando.set(true);
    this.error.set('');
    this.api.listar(desde, hasta).subscribe({
      next: (filas) => {
        this.filas.set(filas);
        this.mostradas.set(DE_UNA_VEZ);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo cargar la lista. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  protected cambiarFecha(cual: 'desde' | 'hasta', valor: string): void {
    (cual === 'desde' ? this.desde : this.hasta).set(valor);
    this.cargar();
  }

  protected elegirPestana(p: Pestana): void {
    this.pestana.set(p);
    this.mostradas.set(DE_UNA_VEZ);
  }

  protected verMas(): void {
    this.mostradas.update((n) => n + DE_UNA_VEZ);
  }

  protected estado(f: FilaComprobante): 'Anulado' | 'No enviado' | 'Interno' {
    if (f.anulado) {
      return 'Anulado';
    }
    return f.tipo === 'NOTA_VENTA' ? 'Interno' : 'No enviado';
  }

  protected ver(f: FilaComprobante): void {
    this.titulo.set(`${NOMBRES[f.tipo]} ${f.numero}`);
    this.abierto.set(null);
    this.errorDocumento.set('');
    const marco = this.vista().nativeElement;
    marco.srcdoc = '';
    this.ventana().nativeElement.showModal();
    this.api.documento(f).subscribe({
      next: (datos) => {
        this.abierto.set(datos);
        // El marco no ejecuta nada (sandbox) y todo el texto escrito por personas ya va escapado.
        marco.srcdoc = construirTicketHtml(datos);
      },
      error: (e: HttpErrorResponse) => this.errorDocumento.set(e.error?.mensaje ?? 'No se pudo abrir el documento.'),
    });
  }

  protected imprimirAbierto(): void {
    const datos = this.abierto();
    if (datos) {
      imprimirTicket(datos, { copia: true });
    }
  }

  protected imprimir(f: FilaComprobante): void {
    this.error.set('');
    this.api.documento(f).subscribe({
      next: (datos) => imprimirTicket(datos, { copia: true }),
      error: (e: HttpErrorResponse) => this.error.set(e.error?.mensaje ?? 'No se pudo preparar la impresión.'),
    });
  }

  protected enviar(f: FilaComprobante): void {
    this.error.set('');
    this.api.documento(f).subscribe({
      next: (datos) => this.whatsapp().abrir(datos),
      error: (e: HttpErrorResponse) => this.error.set(e.error?.mensaje ?? 'No se pudo preparar el mensaje.'),
    });
  }

  protected cerrar(): void {
    this.ventana().nativeElement.close();
  }
}

/** El día de Lima de hace tantos días, "AAAA-MM-DD". */
function haceDias(dias: number): string {
  const [anio, mes, dia] = hoyLima().split('-').map(Number);
  return new Date(Date.UTC(anio, mes - 1, dia - dias)).toISOString().slice(0, 10);
}
