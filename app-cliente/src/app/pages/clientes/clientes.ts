import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { Cliente, ClienteDetalle, ClientesApi, ProgramaPuntos } from '../../core/clientes.api';
import { cumpleEsteMes, etiquetaMovimiento, montoCanje, textoCumple } from '../../core/clientes';
import { aNumero, fechaHora, soles, ticketNumero } from '../../core/formato';
import { ClienteForm } from './cliente-form';

/**
 * Clientes frecuentes: buscar por DNI o nombre, registrar y editar, y ver lo que consumió cada uno (visitas, platos
 * favoritos) y sus puntos. Ajustar puntos a mano es solo del administrador (el servidor lo exige).
 */
@Component({
  selector: 'app-clientes',
  imports: [RouterLink, ClienteForm],
  templateUrl: './clientes.html',
  styleUrls: ['../caja/caja.css', './clientes.css'],
})
export class Clientes implements OnInit {
  private readonly api = inject(ClientesApi);
  private readonly auth = inject(AuthService);
  private readonly destruccion = inject(DestroyRef);
  private readonly dialogoForm = viewChild.required<ElementRef<HTMLDialogElement>>('dlgForm');
  private readonly dialogoDetalle = viewChild.required<ElementRef<HTMLDialogElement>>('dlgDetalle');
  private readonly formulario = viewChild.required(ClienteForm);

  protected readonly soles = soles;
  protected readonly fechaHora = fechaHora;
  protected readonly ticketNumero = ticketNumero;
  protected readonly cumpleEsteMes = cumpleEsteMes;
  protected readonly textoCumple = textoCumple;
  protected readonly etiquetaMovimiento = etiquetaMovimiento;
  protected readonly esAdmin = computed(() => this.auth.sesion()?.rol === 'ADMIN');

  protected readonly clientes = signal<Cliente[]>([]);
  protected readonly programa = signal<ProgramaPuntos | null>(null);
  protected readonly busqueda = signal('');
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  protected readonly aviso = signal('');

  /** El cliente que se edita en el formulario; null si se registra uno nuevo. */
  protected readonly editando = signal<Cliente | null>(null);

  protected readonly detalle = signal<ClienteDetalle | null>(null);
  protected readonly cargandoDetalle = signal(false);
  protected readonly errorDetalle = signal('');

  // Ajuste de puntos a mano (administrador)
  protected readonly ajustePuntos = signal('');
  protected readonly ajusteMotivo = signal('');
  protected readonly errorAjuste = signal('');
  protected readonly ajustando = signal(false);

  /** Cuánto valen en soles los puntos del cliente abierto. */
  protected readonly valorDelSaldo = computed(() => {
    const d = this.detalle();
    return d ? montoCanje(Math.max(0, d.cliente.puntos), this.programa()) : 0;
  });

  private temporizador: ReturnType<typeof setTimeout> | undefined;

  ngOnInit(): void {
    this.cargar();
    this.api.programa().subscribe({ next: (p) => this.programa.set(p), error: () => this.programa.set(null) });
    this.destruccion.onDestroy(() => clearTimeout(this.temporizador));
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.error.set('');
    this.api.buscar(this.busqueda()).subscribe({
      next: (lista) => {
        this.clientes.set(lista);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(this.textoError(e, 'No se pudieron cargar los clientes. Revisa tu conexión e inténtalo de nuevo.'));
      },
    });
  }

  /** Busca mientras se escribe, esperando a que se deje de escribir un momento. */
  protected buscar(texto: string): void {
    this.busqueda.set(texto);
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => this.cargar(), 300);
  }

  // ------------------------------------------------------- registrar / editar

  protected nuevo(): void {
    this.abrirFormulario(null);
  }

  protected editar(cliente: Cliente): void {
    this.dialogoDetalle().nativeElement.close();
    this.abrirFormulario(cliente);
  }

  private abrirFormulario(cliente: Cliente | null): void {
    this.aviso.set('');
    this.editando.set(cliente);
    // El DNI escrito en la búsqueda sirve para no escribirlo dos veces al registrar.
    const dni = /^\d{8}$/.test(this.busqueda().trim()) ? this.busqueda().trim() : '';
    this.formulario().preparar(cliente, dni);
    this.dialogoForm().nativeElement.showModal();
  }

  protected alGuardar(cliente: Cliente): void {
    const nuevo = this.editando() === null;
    this.dialogoForm().nativeElement.close();
    this.aviso.set(nuevo ? `Se registró a ${cliente.nombre}.` : `Se guardaron los datos de ${cliente.nombre}.`);
    this.cargar();
  }

  protected cerrarFormulario(): void {
    this.dialogoForm().nativeElement.close();
  }

  // ---------------------------------------------------------------- detalle

  protected ver(cliente: Cliente): void {
    this.detalle.set(null);
    this.errorDetalle.set('');
    this.limpiarAjuste();
    this.cargandoDetalle.set(true);
    this.dialogoDetalle().nativeElement.showModal();
    this.api.obtener(cliente.id).subscribe({
      next: (d) => {
        this.detalle.set(d);
        this.cargandoDetalle.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargandoDetalle.set(false);
        this.errorDetalle.set(this.textoError(e, 'No se pudo cargar el cliente. Inténtalo de nuevo.'));
      },
    });
  }

  protected cerrarDetalle(): void {
    this.dialogoDetalle().nativeElement.close();
  }

  protected escribirAjuste(texto: string): void {
    this.ajustePuntos.set(texto);
  }

  protected escribirMotivo(texto: string): void {
    this.ajusteMotivo.set(texto);
  }

  protected ajustar(): void {
    const d = this.detalle();
    if (!d || this.ajustando()) {
      return;
    }
    const texto = this.ajustePuntos().trim();
    const puntos = aNumero(texto);
    if (!/^-?\d{1,6}$/.test(texto) || puntos === 0) {
      this.errorAjuste.set('Escribe cuántos puntos sumar (por ejemplo 50) o quitar (por ejemplo -50).');
      return;
    }
    if (this.ajusteMotivo().trim().length < 3) {
      this.errorAjuste.set('Escribe el motivo del ajuste (al menos 3 letras).');
      return;
    }
    this.errorAjuste.set('');
    this.ajustando.set(true);
    this.api.ajustar(d.cliente.id, puntos, this.ajusteMotivo().trim()).subscribe({
      next: (nuevo) => {
        this.ajustando.set(false);
        this.detalle.set(nuevo);
        this.limpiarAjuste();
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.ajustando.set(false);
        this.errorAjuste.set(this.textoError(e, 'No se pudo ajustar los puntos. Inténtalo de nuevo.'));
      },
    });
  }

  private limpiarAjuste(): void {
    this.ajustePuntos.set('');
    this.ajusteMotivo.set('');
    this.errorAjuste.set('');
  }

  private textoError(e: HttpErrorResponse, porDefecto: string): string {
    if (e.error?.mensaje) {
      return e.error.mensaje;
    }
    return e.status === 403 ? 'Tu rol no tiene permiso para hacer esto.' : porDefecto;
  }
}
