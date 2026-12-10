import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, inject, output, signal, viewChild } from '@angular/core';

import { Cliente, ClienteEnCuenta, ClientesApi } from '../../core/clientes.api';
import { ClienteForm } from '../clientes/cliente-form';

/**
 * La ventana para elegir el cliente frecuente de una cuenta (o de lo que se cobra por separado): se busca por DNI o
 * nombre, y si no está, se registra ahí mismo. Avisa con "elegido"; quien la usa decide qué hacer con él.
 */
@Component({
  selector: 'app-elegir-cliente',
  imports: [ClienteForm],
  templateUrl: './elegir-cliente.html',
  styleUrls: ['./pedido.css', './elegir-cliente.css'],
})
export class ElegirCliente {
  private readonly api = inject(ClientesApi);
  private readonly destruccion = inject(DestroyRef);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly formulario = viewChild.required(ClienteForm);

  readonly elegido = output<ClienteEnCuenta>();

  protected readonly titulo = signal('Cliente de la cuenta');
  protected readonly busqueda = signal('');
  protected readonly resultados = signal<Cliente[]>([]);
  protected readonly buscando = signal(false);
  protected readonly error = signal('');
  /** Se está registrando un cliente nuevo (se ve el formulario en vez de la búsqueda). */
  protected readonly registrando = signal(false);

  private temporizador: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    this.destruccion.onDestroy(() => clearTimeout(this.temporizador));
  }

  abrir(titulo: string): void {
    this.titulo.set(titulo);
    this.busqueda.set('');
    this.resultados.set([]);
    this.error.set('');
    this.registrando.set(false);
    this.dialogo().nativeElement.showModal();
    this.cargar();
  }

  protected buscar(texto: string): void {
    this.busqueda.set(texto);
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => this.cargar(), 300);
  }

  private cargar(): void {
    this.buscando.set(true);
    this.error.set('');
    this.api.buscar(this.busqueda()).subscribe({
      next: (lista) => {
        this.resultados.set(lista.slice(0, 10));
        this.buscando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.buscando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo buscar. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  protected elegir(cliente: Cliente): void {
    this.dialogo().nativeElement.close();
    this.elegido.emit({ id: cliente.id, dni: cliente.dni, nombre: cliente.nombre, puntos: cliente.puntos });
  }

  /** Registrar uno nuevo: si se escribió un DNI en la búsqueda, ya va puesto. */
  protected registrar(): void {
    const texto = this.busqueda().replace(/\s+/g, '');
    this.formulario().preparar(null, /^\d{8}$/.test(texto) ? texto : '');
    this.registrando.set(true);
  }

  protected alRegistrar(cliente: Cliente): void {
    this.elegir(cliente);
  }

  protected volverABuscar(): void {
    this.registrando.set(false);
  }

  protected cancelar(): void {
    this.dialogo().nativeElement.close();
  }
}
