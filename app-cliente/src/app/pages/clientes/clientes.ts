import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { Cliente, ClienteDetalle, ClientesApi, ProgramaPuntos } from '../../core/clientes.api';
import { cumpleEsteMes, etiquetaMovimiento, montoCanje, textoCumple } from '../../core/clientes';
import { aNumero, fechaHora, soles, ticketNumero } from '../../core/formato';
import { ClienteForm } from './cliente-form';

/** La lista que devuelve el servidor tiene como mucho estos clientes. */
const MAXIMO_LISTA = 50;

/**
 * Clientes frecuentes: la lista a la izquierda y la ficha del elegido a la derecha (consumo, platos favoritos, puntos e
 * historial). Ajustar puntos a mano es solo del administrador (el servidor lo exige).
 */
@Component({
  selector: 'app-clientes',
  imports: [RouterLink, ClienteForm],
  templateUrl: './clientes.html',
  styleUrls: ['../caja/caja.css', './clientes.css', './clientes-panel.css'],
})
export class Clientes implements OnInit {
  private readonly api = inject(ClientesApi);
  private readonly auth = inject(AuthService);
  private readonly destruccion = inject(DestroyRef);
  private readonly dialogoForm = viewChild.required<ElementRef<HTMLDialogElement>>('dlgForm');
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

  protected readonly maximoLista = MAXIMO_LISTA;

  /** El cliente cuya ficha se ve; null = ninguno. */
  protected readonly elegido = signal<number | null>(null);
  /** En celular solo cabe una cosa: true = la ficha, false = la lista. */
  protected readonly fichaAbierta = signal(false);
  protected readonly pestana = signal<'visitas' | 'puntos'>('visitas');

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
        // Siempre hay una ficha a la vista: la del primero, si la elegida ya no está en la lista.
        const actual = this.elegido();
        if (lista.length === 0) {
          this.elegido.set(null);
          this.detalle.set(null);
        } else if (actual === null || !lista.some((c) => c.id === actual)) {
          this.cargarDetalle(lista[0].id);
        }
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
    // Se muestra la ficha del que se acaba de guardar.
    this.busqueda.set('');
    this.cargarDetalle(cliente.id);
    this.cargar();
  }

  protected cerrarFormulario(): void {
    this.dialogoForm().nativeElement.close();
  }

  // ---------------------------------------------------------------- detalle

  /** Al tocarlo en la lista. */
  protected ver(cliente: Cliente): void {
    this.fichaAbierta.set(true);
    this.cargarDetalle(cliente.id);
  }

  protected volverALaLista(): void {
    this.fichaAbierta.set(false);
  }

  protected cargarDetalle(id: number): void {
    const otro = this.elegido() !== id;
    this.elegido.set(id);
    this.errorDetalle.set('');
    if (otro) {
      this.detalle.set(null);
      this.pestana.set('visitas');
      this.limpiarAjuste();
    }
    this.cargandoDetalle.set(true);
    this.api.obtener(id).subscribe({
      next: (d) => {
        // Si mientras tanto se eligió a otro, esta respuesta ya no corresponde.
        if (this.elegido() === id) {
          this.detalle.set(d);
          this.cargandoDetalle.set(false);
        }
      },
      error: (e: HttpErrorResponse) => {
        if (this.elegido() === id) {
          this.cargandoDetalle.set(false);
          this.errorDetalle.set(this.textoError(e, 'No se pudo cargar el cliente. Inténtalo de nuevo.'));
        }
      },
    });
  }

  /** "Ken Lisandro Huamanyalli" → "KL". */
  protected iniciales(nombre: string): string {
    return nombre
      .trim()
      .split(/\s+/)
      .slice(0, 2)
      .map((p) => p.charAt(0).toUpperCase())
      .join('');
  }

  protected visitasTexto(n: number): string {
    return n === 1 ? '1 visita' : `${n} visitas`;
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
