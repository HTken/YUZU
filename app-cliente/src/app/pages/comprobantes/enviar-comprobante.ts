import { Component, DestroyRef, ElementRef, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';

import { TicketVenta } from '../../core/caja.api';
import { ticketPdf } from '../../core/ticket-pdf';
import { enlaceWhatsapp, mensajePdf, numeroWhatsapp } from '../../core/whatsapp';

/**
 * Enviar el PDF de una venta por WhatsApp. WhatsApp no deja que una página adjunte archivos a un chat, así que hay dos
 * caminos: descargar el PDF y abrir el chat de ese número (se adjunta a mano), o "Compartir" (en el celular, y en
 * Windows con la app de WhatsApp), que lleva el archivo pero hace elegir el contacto.
 */
@Component({
  selector: 'app-enviar-comprobante',
  templateUrl: './enviar-comprobante.html',
  styleUrl: './enviar-comprobante.css',
})
export class EnviarComprobante {
  readonly ticket = input.required<TicketVenta>();

  private readonly abrirChat = viewChild<ElementRef<HTMLAnchorElement>>('chat');

  protected readonly numero = signal('');
  protected readonly archivo = signal<File | null>(null);
  protected readonly error = signal('');
  /** Ya se descargó y se abrió el chat: falta adjuntar. */
  protected readonly hecho = signal(false);

  protected readonly puedeCompartir = computed(() => {
    const archivo = this.archivo();
    return !!archivo && typeof navigator.canShare === 'function' && navigator.canShare({ files: [archivo] });
  });

  protected readonly enlace = computed(() => {
    const destino = numeroWhatsapp(this.numero());
    return destino && this.archivo() ? enlaceWhatsapp(destino, mensajePdf(this.ticket())) : null;
  });

  constructor() {
    effect(() => {
      const ticket = this.ticket();
      untracked(() => void this.preparar(ticket));
    });
    inject(DestroyRef).onDestroy(() => this.liberar());
  }

  private url = '';

  /** El PDF se arma apenas se conoce la venta, para que al tocar el botón todo sea inmediato. */
  private async preparar(ticket: TicketVenta): Promise<void> {
    this.numero.set(ticket.telefono ?? ticket.clienteCelular ?? '');
    this.archivo.set(null);
    this.error.set('');
    this.hecho.set(false);
    this.liberar();
    try {
      const archivo = await ticketPdf(ticket);
      if (this.ticket() === ticket) {
        this.url = URL.createObjectURL(archivo);
        this.archivo.set(archivo);
      }
    } catch {
      this.error.set('No se pudo preparar el PDF. Usa «Imprimir» y elige «Guardar como PDF».');
    }
  }

  private liberar(): void {
    if (this.url) {
      URL.revokeObjectURL(this.url);
      this.url = '';
    }
  }

  protected descargar(): void {
    const archivo = this.archivo();
    if (!archivo) {
      return;
    }
    const enlace = document.createElement('a');
    enlace.href = this.url;
    enlace.download = archivo.name;
    enlace.click();
  }

  protected alEnviar(): void {
    this.descargar();
    this.hecho.set(true);
  }

  /** Enter en el número hace lo mismo que el botón. */
  protected alPulsarEnter(evento: Event): void {
    evento.preventDefault();
    this.abrirChat()?.nativeElement.click();
  }

  protected compartir(): void {
    const archivo = this.archivo();
    if (archivo) {
      // Si la persona cierra la hoja de compartir, no es un error.
      navigator.share({ files: [archivo], text: mensajePdf(this.ticket()) }).catch(() => undefined);
    }
  }
}
