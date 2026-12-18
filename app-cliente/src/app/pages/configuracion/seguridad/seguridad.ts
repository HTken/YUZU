import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { AuthService } from '../../../core/auth.service';
import {
  codigoLegible,
  descargarTexto,
  esEnlaceAutenticador,
  hojaCodigosRespaldo,
  textoCodigosRespaldo,
} from '../../../core/codigos-respaldo';
import { DosFactoresApi, TotpEstado, TotpSetup } from '../../../core/dos-factores.api';
import { fechaHora } from '../../../core/formato';
import { imprimirDocumento } from '../../../core/qr';
import { QrCodigo } from '../mesas/qr-codigo';
import { CorreoRecuperacion } from './correo-recuperacion';

/** Qué muestra la ventana: activar (QR + código), los códigos de respaldo, o una confirmación. */
type Ventana = 'activar' | 'codigos' | 'nuevos' | 'desactivar';

/** Con 3 códigos o menos se avisa que conviene generar nuevos. */
const POCOS_CODIGOS = 3;

/** Verificación en dos pasos (2FA) con una app autenticadora. Solo para administradores. */
@Component({
  selector: 'app-seguridad',
  imports: [ReactiveFormsModule, RouterLink, QrCodigo, CorreoRecuperacion],
  templateUrl: './seguridad.html',
  styleUrls: ['./seguridad.css', './seguridad-respaldo.css'],
})
export class Seguridad implements OnInit {
  private readonly api = inject(DosFactoresApi);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly route = inject(ActivatedRoute);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly codigoLegible = codigoLegible;
  protected readonly POCOS_CODIGOS = POCOS_CODIGOS;

  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly estado = signal<TotpEstado | null>(null);
  protected readonly activo = computed(() => this.estado()?.activo ?? false);

  /** Si entró con un código de respaldo (viene del login): cuántos le quedan. */
  protected readonly entroConRespaldo = signal<number | null>(this.leerRespaldo());

  protected readonly ventana = signal<Ventana | null>(null);
  protected readonly generando = signal(false);
  protected readonly confirmando = signal(false);
  protected readonly trabajando = signal(false);
  protected readonly errorVentana = signal('');
  protected readonly setup = signal<TotpSetup | null>(null);
  /** true si la ventana de activar es para pasar la cuenta a otro celular (ya estaba activa). */
  protected readonly cambiandoCelular = signal(false);
  /** Los códigos recién creados: solo se ven aquí, una vez. */
  protected readonly codigos = signal<string[]>([]);
  protected readonly recienActivado = signal(false);
  protected readonly yaGuardo = signal(false);
  protected readonly copiado = signal(false);

  protected readonly secretoFormateado = computed(() => {
    const secreto = this.setup()?.secreto ?? '';
    return secreto.match(/.{1,4}/g)?.join(' ') ?? secreto;
  });

  /** Para abrir la app autenticadora del mismo celular (Angular bloquea "otpauth:" si no se le dice que es nuestro). */
  protected readonly enlaceApp = computed<SafeUrl | null>(() => {
    const url = this.setup()?.otpauthUrl ?? '';
    return esEnlaceAutenticador(url) ? this.sanitizer.bypassSecurityTrustUrl(url) : null;
  });

  protected readonly quitadoTexto = computed(() => {
    const e = this.estado();
    return e && !e.activo && e.quitadoEn ? fechaHora(e.quitadoEn) : '';
  });

  protected readonly formCodigo = this.fb.group({
    codigo: ['', [Validators.required, Validators.pattern(/^\s*\d{6}\s*$/)]],
  });

  ngOnInit(): void {
    this.cargar();
  }

  private cargar(): void {
    this.cargando.set(true);
    this.api.estado().subscribe({
      next: (r) => {
        this.estado.set(r);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudo cargar el estado del 2FA.');
      },
    });
  }

  /** Activar por primera vez o pasar la cuenta a otro celular: un QR nuevo. */
  protected empezar(cambiarCelular = false): void {
    if (this.generando()) {
      return;
    }
    this.generando.set(true);
    this.errorCarga.set('');
    this.errorVentana.set('');
    this.formCodigo.reset({ codigo: '' });

    this.api.iniciar().subscribe({
      next: (setup) => {
        this.generando.set(false);
        this.setup.set(setup);
        this.cambiandoCelular.set(cambiarCelular);
        this.abrir('activar');
      },
      error: () => {
        this.generando.set(false);
        this.errorCarga.set('No se pudo generar el código QR. Inténtalo de nuevo.');
      },
    });
  }

  protected confirmar(): void {
    const setup = this.setup();
    if (!setup || this.confirmando()) {
      return;
    }
    if (this.formCodigo.invalid) {
      this.errorVentana.set('Escribe los 6 números que muestra la app (sin espacios).');
      return;
    }

    this.confirmando.set(true);
    this.errorVentana.set('');

    this.api.activar(setup.secreto, this.formCodigo.getRawValue().codigo.trim()).subscribe({
      next: (r) => {
        this.confirmando.set(false);
        this.setup.set(null);
        this.entroConRespaldo.set(null);
        this.recienActivado.set(true);
        this.mostrarCodigos(r.codigos);
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.confirmando.set(false);
        this.errorVentana.set(e.error?.mensaje ?? 'El código no coincide. Inténtalo de nuevo.');
      },
    });
  }

  protected pedirNuevosCodigos(): void {
    this.errorVentana.set('');
    this.abrir('nuevos');
  }

  protected generarNuevosCodigos(): void {
    if (this.trabajando()) {
      return;
    }
    this.trabajando.set(true);
    this.errorVentana.set('');
    this.api.nuevosCodigos().subscribe({
      next: (r) => {
        this.trabajando.set(false);
        this.recienActivado.set(false);
        this.mostrarCodigos(r.codigos);
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.trabajando.set(false);
        this.errorVentana.set(e.error?.mensaje ?? 'No se pudieron generar los códigos. Inténtalo de nuevo.');
      },
    });
  }

  protected pedirDesactivar(): void {
    this.errorVentana.set('');
    this.abrir('desactivar');
  }

  protected desactivar(): void {
    if (this.trabajando()) {
      return;
    }
    this.trabajando.set(true);
    this.errorVentana.set('');
    this.api.desactivar().subscribe({
      next: (r) => {
        this.trabajando.set(false);
        this.estado.set(r);
        this.entroConRespaldo.set(null);
        this.cerrar();
      },
      error: () => {
        this.trabajando.set(false);
        this.errorVentana.set('No se pudo desactivar. Inténtalo de nuevo.');
      },
    });
  }

  // ---------- Guardar los códigos ----------

  private cuenta(): string {
    const s = this.auth.sesion();
    return s ? `${s.usuario} · ${s.restaurante}` : 'YUZU';
  }

  protected imprimir(): void {
    imprimirDocumento(hojaCodigosRespaldo(this.codigos(), this.cuenta()));
  }

  protected descargar(): void {
    descargarTexto('yuzu-codigos-de-respaldo.txt', textoCodigosRespaldo(this.codigos(), this.cuenta()));
  }

  protected copiar(): void {
    const texto = textoCodigosRespaldo(this.codigos(), this.cuenta());
    navigator.clipboard?.writeText(texto).then(
      () => {
        this.copiado.set(true);
        setTimeout(() => this.copiado.set(false), 2500);
      },
      () => this.errorVentana.set('Tu navegador no dejó copiar: usa «Imprimir» o «Descargar», o anótalos a mano.'),
    );
  }

  // ---------- La ventana ----------

  private mostrarCodigos(codigos: string[]): void {
    this.codigos.set(codigos);
    this.yaGuardo.set(false);
    this.copiado.set(false);
    this.errorVentana.set('');
    this.ventana.set('codigos');
    const d = this.dialogo().nativeElement;
    if (!d.open) {
      d.showModal();
    }
  }

  private abrir(ventana: Ventana): void {
    this.ventana.set(ventana);
    const d = this.dialogo().nativeElement;
    if (!d.open) {
      d.showModal();
    }
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  /** Con Esc no se cierra la lista de códigos sin haber marcado que ya se guardaron (no se vuelven a ver). */
  protected alCancelar(evento: Event): void {
    if (this.ventana() === 'codigos' && !this.yaGuardo()) {
      evento.preventDefault();
    }
  }

  protected alCerrar(): void {
    this.ventana.set(null);
    this.setup.set(null);
    this.codigos.set([]);
    this.errorVentana.set('');
  }

  private leerRespaldo(): number | null {
    const valor = this.route.snapshot.queryParamMap.get('respaldo');
    const n = valor === null ? NaN : Number(valor);
    return Number.isInteger(n) && n >= 0 ? n : null;
  }
}
