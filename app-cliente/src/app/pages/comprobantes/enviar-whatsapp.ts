import { Component, ElementRef, computed, signal, viewChild } from '@angular/core';

import { TicketVenta } from '../../core/caja.api';
import { enlaceWhatsapp, mensajeVenta, numeroWhatsapp } from '../../core/whatsapp';

/** La ventana "Enviar por WhatsApp": a qué número, qué se manda y el botón que abre WhatsApp. */
@Component({
  selector: 'app-enviar-whatsapp',
  templateUrl: './enviar-whatsapp.html',
  styleUrl: './enviar-whatsapp.css',
})
export class EnviarWhatsapp {
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  protected readonly numero = signal('');
  protected readonly mensaje = signal('');
  protected readonly enlace = computed(() => {
    const destino = numeroWhatsapp(this.numero());
    return destino ? enlaceWhatsapp(destino, this.mensaje()) : null;
  });

  /** El número sale del pedido (para llevar o delivery) o del cliente frecuente, si se conoce. */
  abrir(ticket: TicketVenta): void {
    this.numero.set(ticket.telefono ?? ticket.clienteCelular ?? '');
    this.mensaje.set(mensajeVenta(ticket));
    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }
}
