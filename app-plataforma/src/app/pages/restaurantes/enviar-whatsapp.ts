import { Component, computed, effect, input, signal, untracked } from '@angular/core';

import { enlaceWhatsapp, numeroWhatsapp } from '../../core/whatsapp';

/** El número (ya escrito si se conoce), el mensaje que se va a mandar y el botón que abre WhatsApp. */
@Component({
  selector: 'app-enviar-whatsapp',
  templateUrl: './enviar-whatsapp.html',
  styleUrls: ['./ventana.css', './enviar-whatsapp.css'],
})
export class EnviarWhatsapp {
  readonly numero = input<string | null>(null);
  readonly mensaje = input.required<string>();

  protected readonly texto = signal('');
  private readonly destino = computed(() => numeroWhatsapp(this.texto()));
  protected readonly enlace = computed(() => {
    const destino = this.destino();
    return destino ? enlaceWhatsapp(destino, this.mensaje()) : null;
  });

  constructor() {
    effect(() => {
      const numero = this.numero() ?? '';
      untracked(() => this.texto.set(numero));
    });
  }
}
