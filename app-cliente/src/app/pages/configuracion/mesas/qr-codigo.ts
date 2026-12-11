import { Component, computed, input } from '@angular/core';

import { codigoQr } from '../../../core/qr';

/** Un código QR dibujado como SVG (nítido a cualquier tamaño, también al imprimir). */
@Component({
  selector: 'app-qr-codigo',
  template: `
    <svg
      [attr.viewBox]="'0 0 ' + qr().tamano + ' ' + qr().tamano"
      shape-rendering="crispEdges"
      role="img"
      [attr.aria-label]="etiqueta()"
    >
      <rect [attr.width]="qr().tamano" [attr.height]="qr().tamano" fill="#fff" />
      <path [attr.d]="qr().ruta" fill="#000" />
    </svg>
  `,
  styles: [':host { display: block; } svg { display: block; width: 100%; height: auto; }'],
})
export class QrCodigo {
  readonly texto = input.required<string>();
  readonly etiqueta = input('Código QR');
  protected readonly qr = computed(() => codigoQr(this.texto()));
}
