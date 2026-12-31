import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';

import { comandaDePrueba, construirComandaHtml } from '../../core/documentos';
import { EstacionImpresion } from '../../core/estacion-impresion.service';
import { Area, Formato, ImpresionApi } from '../../core/impresion.api';
import { AuthService } from '../../core/auth.service';
import { imprimirHtml } from '../../core/ticket';

const FORMATO_SI_NO_CARGA: Formato = {
  documento: 'COMANDA',
  anchoMm: 80,
  letra: 'GRANDE',
  copias: 1,
  titulo: 'COMANDA',
  mensaje: null,
  ocultos: ['NOMBRE_LOCAL', 'PRECIO_OPCIONES', 'PRECIO_UNITARIO', 'TOTAL'],
  automatica: true,
  estilos: ['CABECERA_GRANDE', 'CABECERA_NEGRITA', 'PRODUCTOS_GRANDE', 'PRODUCTOS_NEGRITA'],
  igv: null,
};

/** La ventana "Impresora de este equipo": qué sale solo en la computadora que tiene la impresora conectada. */
@Component({
  selector: 'app-impresora-equipo',
  templateUrl: './impresora-equipo.html',
  styleUrl: './impresora-equipo.css',
})
export class ImpresoraEquipo {
  private readonly api = inject(ImpresionApi);
  private readonly auth = inject(AuthService);
  protected readonly estacion = inject(EstacionImpresion);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  protected readonly areas = signal<Area[]>([]);
  protected readonly marcadas = signal<ReadonlySet<number>>(new Set());
  protected readonly precuentas = signal(false);
  /** La impresión automática de comandas está apagada en Configuración: aquí no saldrán solas. */
  protected readonly comandaApagada = signal(false);
  protected readonly error = signal('');
  protected readonly copiado = signal(false);

  /** El comando para que Chrome imprima sin preguntar (en la computadora de la impresora). */
  protected readonly comando =
    `"C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe" --kiosk-printing ` +
    `--user-data-dir="%LOCALAPPDATA%\\YuzuImpresora" ${location.origin}`;

  abrir(): void {
    const config = this.estacion.config();
    this.marcadas.set(new Set(config.areas));
    this.precuentas.set(config.precuentas);
    this.error.set('');
    this.copiado.set(false);
    this.api.areas().subscribe({
      next: (areas) => this.areas.set(areas.filter((a) => a.activo)),
      error: () => this.error.set('No se pudieron cargar las áreas. Revisa tu conexión e inténtalo de nuevo.'),
    });
    this.comandaApagada.set(false);
    this.api.formatos().subscribe({
      next: (f) => this.comandaApagada.set(f.formatos.some((x) => x.documento === 'COMANDA' && x.automatica === false)),
      error: () => this.comandaApagada.set(false),
    });
    this.dialogo().nativeElement.showModal();
  }

  protected marcar(id: number, marcada: boolean): void {
    const nuevas = new Set(this.marcadas());
    if (marcada) {
      nuevas.add(id);
    } else {
      nuevas.delete(id);
    }
    this.marcadas.set(nuevas);
  }

  protected guardar(): void {
    void this.estacion.guardar([...this.marcadas()].sort((a, b) => a - b), this.precuentas());
    this.cerrar();
  }

  protected probar(): void {
    const imprimir = (formato: Formato): void => {
      const html = construirComandaHtml(comandaDePrueba(), formato, {
        nombreLocal: this.auth.sesion()?.restaurante ?? '',
      });
      void imprimirHtml(html, formato.anchoMm);
    };
    this.api.formatos().subscribe({
      next: (f) => imprimir(f.formatos.find((x) => x.documento === 'COMANDA') ?? FORMATO_SI_NO_CARGA),
      error: () => imprimir(FORMATO_SI_NO_CARGA),
    });
  }

  protected copiarComando(): void {
    void navigator.clipboard?.writeText(this.comando).then(() => this.copiado.set(true));
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }
}
