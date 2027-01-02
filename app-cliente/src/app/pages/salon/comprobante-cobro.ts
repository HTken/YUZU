import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';

import { DatosComprobante, TipoComprobante } from '../../core/caja.api';
import { ClienteEnCuenta } from '../../core/clientes.api';
import { ComprobantesApi } from '../../core/comprobantes.api';

const TIPOS: { valor: TipoComprobante; etiqueta: string }[] = [
  { valor: 'NOTA_VENTA', etiqueta: 'Nota de venta' },
  { valor: 'BOLETA', etiqueta: 'Boleta' },
  { valor: 'FACTURA', etiqueta: 'Factura' },
];

/** "Tipo de comprobante" en la ventana de cobro, con los datos de quien compra si es boleta o factura. */
@Component({
  selector: 'app-comprobante-cobro',
  templateUrl: './comprobante-cobro.html',
  styleUrl: './comprobante-cobro.css',
})
export class ComprobanteCobro {
  private readonly api = inject(ComprobantesApi);

  /** Lo que se va a cobrar: una boleta de más de S/ 700 pide DNI y nombre. */
  readonly total = input(0);

  /** El cliente frecuente de lo que se cobra: su DNI y su nombre se escriben solos en la boleta. */
  readonly cliente = input<ClienteEnCuenta | null>(null);

  protected readonly tipos = TIPOS;
  protected readonly tipo = signal<TipoComprobante>('NOTA_VENTA');
  protected readonly documento = signal('');
  protected readonly nombre = signal('');
  protected readonly direccion = signal('');
  protected readonly error = signal('');
  /** null mientras no se sabe; "" si el negocio no tiene RUC. */
  private readonly ruc = signal<string | null>(null);
  protected readonly faltaRuc = computed(() => this.tipo() !== 'NOTA_VENTA' && this.ruc() === '');
  protected readonly pideDni = computed(() => this.tipo() === 'BOLETA' && this.total() > 700);

  /** El nombre lo puso el sistema (no la persona): si cambia el documento, se borra. */
  private autollenado = false;

  constructor() {
    // Si se elige o se cambia el cliente con la boleta ya marcada, sus datos pasan a la boleta.
    effect(() => {
      const cliente = this.cliente();
      untracked(() => {
        if (cliente && this.tipo() === 'BOLETA') {
          this.ponerFrecuente(cliente);
        }
      });
    });
  }

  /** Se llama al abrir la ventana de cobro. */
  abrir(): void {
    this.tipo.set('NOTA_VENTA');
    this.documento.set('');
    this.nombre.set('');
    this.direccion.set('');
    this.error.set('');
    this.autollenado = false;
    this.api.emisor().subscribe({
      next: (e) => this.ruc.set(e.ruc),
      error: () => this.ruc.set(null),
    });
  }

  /** Lo que se manda al cobrar; null si falta algo (ya se muestra el mensaje). */
  paraEnviar(): DatosComprobante | null {
    const tipo = this.tipo();
    const documento = this.documento().trim();
    const nombre = this.nombre().trim();
    if (tipo === 'NOTA_VENTA') {
      return { tipo, documento: null, nombre: null, direccion: null };
    }
    let falta = '';
    if (this.faltaRuc()) {
      falta = 'Falta el RUC de tu negocio (Configuración > Datos del negocio).';
    } else if (tipo === 'FACTURA' && documento.length !== 11) {
      falta = 'El RUC del cliente tiene 11 números.';
    } else if (tipo === 'FACTURA' && !nombre) {
      falta = 'Escribe la razón social del cliente.';
    } else if (tipo === 'BOLETA' && documento !== '' && documento.length !== 8) {
      falta = 'El DNI tiene 8 números.';
    } else if (this.pideDni() && (!documento || !nombre)) {
      falta = 'Una boleta de más de S/ 700 necesita el DNI y el nombre del cliente.';
    }
    this.error.set(falta);
    if (falta) {
      return null;
    }
    return {
      tipo,
      documento: documento || null,
      nombre: nombre || null,
      direccion: tipo === 'FACTURA' ? this.direccion().trim() || null : null,
    };
  }

  protected elegir(tipo: TipoComprobante): void {
    if (tipo === this.tipo()) {
      return;
    }
    // Un DNI no sirve para factura ni un RUC para boleta.
    const largo = this.documento().length;
    if ((tipo === 'FACTURA' && largo !== 11) || (tipo === 'BOLETA' && largo !== 8)) {
      this.documento.set('');
      this.nombre.set('');
      this.direccion.set('');
    }
    this.tipo.set(tipo);
    this.error.set('');
    const frecuente = this.cliente();
    if (tipo === 'BOLETA' && frecuente && !this.documento()) {
      this.ponerFrecuente(frecuente);
    }
  }

  protected escribirDocumento(campo: HTMLInputElement): void {
    const numeros = campo.value.replace(/\D/g, '').slice(0, this.tipo() === 'FACTURA' ? 11 : 8);
    campo.value = numeros;
    this.documento.set(numeros);
    this.error.set('');
    if (this.autollenado) {
      this.nombre.set('');
      this.direccion.set('');
      this.autollenado = false;
    }
    if (numeros.length === (this.tipo() === 'FACTURA' ? 11 : 8)) {
      this.buscar(numeros);
    }
  }

  protected escribirNombre(texto: string): void {
    this.nombre.set(texto);
    this.autollenado = false;
    this.error.set('');
  }

  protected escribirDireccion(texto: string): void {
    this.direccion.set(texto);
  }

  /** Si ese DNI o RUC ya se usó, vuelven su nombre y dirección. */
  private buscar(documento: string): void {
    this.api.cliente(documento).subscribe({
      next: (c) => {
        if (c && this.documento() === documento) {
          this.nombre.set(c.nombre);
          this.direccion.set(c.direccion ?? '');
          this.autollenado = true;
        }
      },
      error: () => {},
    });
  }

  private ponerFrecuente(cliente: ClienteEnCuenta): void {
    this.documento.set(cliente.dni);
    this.nombre.set(cliente.nombre);
    this.autollenado = true;
  }
}
