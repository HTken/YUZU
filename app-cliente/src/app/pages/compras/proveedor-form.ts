import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';

import { ComprasApi, Proveedor, ProveedorRequest } from '../../core/compras.api';

/** La ventana para crear o cambiar un proveedor. Guarda por su cuenta y avisa con "guardado". */
@Component({
  selector: 'app-proveedor-form',
  templateUrl: './proveedor-form.html',
  styleUrls: ['../caja/caja.css', './compras-formularios.css'],
})
export class ProveedorForm {
  private readonly api = inject(ComprasApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  readonly guardado = output<Proveedor>();

  protected readonly editando = signal<Proveedor | null>(null);
  protected readonly nombre = signal('');
  protected readonly ruc = signal('');
  protected readonly rubro = signal('');
  protected readonly contacto = signal('');
  protected readonly telefono = signal('');
  protected readonly correo = signal('');
  protected readonly direccion = signal('');
  protected readonly diasCredito = signal('');
  protected readonly notas = signal('');
  protected readonly activo = signal(true);

  protected readonly intento = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');

  protected readonly errores = computed(() => {
    const e: Record<string, string> = {};
    if (this.nombre().trim().length < 2) {
      e['nombre'] = 'Escribe el nombre del proveedor';
    }
    const ruc = this.ruc().replace(/[\s-]/g, '');
    if (ruc && !/^(10|15|16|17|20)\d{9}$/.test(ruc)) {
      e['ruc'] = '11 números, empieza con 10, 15, 16, 17 o 20';
    }
    if (this.correo().trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(this.correo().trim())) {
      e['correo'] = 'Por ejemplo: ventas@proveedor.com';
    }
    const dias = this.diasCredito().trim();
    if (dias && (!/^\d{1,3}$/.test(dias) || Number(dias) > 365)) {
      e['diasCredito'] = 'De 0 a 365 días';
    }
    return e;
  });

  protected readonly hayErrores = computed(() => Object.keys(this.errores()).length > 0);

  abrirNuevo(nombre = ''): void {
    this.editando.set(null);
    this.llenar({ nombre, ruc: null, contacto: null, telefono: null, correo: null, direccion: null,
      diasCredito: null, notas: null, activo: true, rubro: null });
    this.abrir();
  }

  abrirEditar(p: Proveedor): void {
    this.editando.set(p);
    this.llenar(p);
    this.abrir();
  }

  private llenar(p: ProveedorRequest): void {
    this.nombre.set(p.nombre);
    this.ruc.set(p.ruc ?? '');
    this.rubro.set(p.rubro ?? '');
    this.contacto.set(p.contacto ?? '');
    this.telefono.set(p.telefono ?? '');
    this.correo.set(p.correo ?? '');
    this.direccion.set(p.direccion ?? '');
    this.diasCredito.set(p.diasCredito === null ? '' : String(p.diasCredito));
    this.notas.set(p.notas ?? '');
    this.activo.set(p.activo);
  }

  private abrir(): void {
    this.intento.set(false);
    this.error.set('');
    this.ocupado.set(false);
    this.dialogo().nativeElement.showModal();
  }

  protected escribir(
    campo: 'nombre' | 'ruc' | 'rubro' | 'contacto' | 'telefono' | 'correo' | 'direccion' | 'diasCredito' | 'notas',
    texto: string,
  ): void {
    this[campo].set(texto);
  }

  protected mostrarError(campo: string): string {
    return this.intento() ? (this.errores()[campo] ?? '') : '';
  }

  protected cancelar(): void {
    this.dialogo().nativeElement.close();
  }

  protected guardar(evento: Event): void {
    evento.preventDefault();
    this.intento.set(true);
    if (this.hayErrores() || this.ocupado()) {
      return;
    }
    const texto = (s: string): string | null => s.trim() || null;
    const datos: ProveedorRequest = {
      nombre: this.nombre().trim(),
      ruc: texto(this.ruc()),
      rubro: texto(this.rubro()),
      contacto: texto(this.contacto()),
      telefono: texto(this.telefono()),
      correo: texto(this.correo()),
      direccion: texto(this.direccion()),
      diasCredito: this.diasCredito().trim() ? Number(this.diasCredito()) : null,
      notas: texto(this.notas()),
      activo: this.activo(),
    };
    const actual = this.editando();
    const peticion = actual ? this.api.actualizarProveedor(actual.id, datos) : this.api.crearProveedor(datos);
    this.error.set('');
    this.ocupado.set(true);
    peticion.subscribe({
      next: (p) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.guardado.emit(p);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo guardar el proveedor. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }
}
