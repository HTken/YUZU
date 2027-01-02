import { Component, ElementRef, signal, viewChild } from '@angular/core';

import { TicketVenta } from '../../core/caja.api';
import { EnviarComprobante } from './enviar-comprobante';

/** La ventana "Enviar por WhatsApp" de la lista de boletas y facturas. */
@Component({
  selector: 'app-enviar-whatsapp',
  imports: [EnviarComprobante],
  templateUrl: './enviar-whatsapp.html',
  styleUrl: './enviar-whatsapp.css',
})
export class EnviarWhatsapp {
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  protected readonly ticket = signal<TicketVenta | null>(null);

  abrir(ticket: TicketVenta): void {
    this.ticket.set(ticket);
    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }
}
