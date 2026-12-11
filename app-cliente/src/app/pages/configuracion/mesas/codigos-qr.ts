import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { AuthService } from '../../../core/auth.service';
import { Mesa, MesasApi, Salon } from '../../../core/mesas.api';
import { TarjetaQr, construirHojaQr, enlaceCarta, imprimirDocumento } from '../../../core/qr';
import { QrCodigo } from './qr-codigo';

interface GrupoQr {
  salon: Salon;
  mesas: Mesa[];
}

/**
 * Los códigos QR de las mesas para imprimirlos y ponerlos en cada una: el comensal los escanea y ve la carta, llama al
 * mozo o pide la cuenta. Solo el administrador (ver app.routes).
 */
@Component({
  selector: 'app-codigos-qr',
  imports: [RouterLink, QrCodigo],
  templateUrl: './codigos-qr.html',
  styleUrls: ['./mesas.css', './codigos-qr.css'],
})
export class CodigosQrMesas implements OnInit {
  private readonly api = inject(MesasApi);
  private readonly auth = inject(AuthService);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlgCambiar');

  protected readonly enlaceCarta = enlaceCarta;

  protected readonly salones = signal<Salon[]>([]);
  protected readonly mesas = signal<Mesa[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly error = signal('');
  protected readonly aviso = signal('');
  protected readonly cambiando = signal<Mesa | null>(null);
  protected readonly ocupado = signal(false);

  /** En la PC de pruebas el enlace usa localhost: un celular de verdad no puede abrirlo. */
  protected readonly enLocal = window.location.hostname.endsWith('localhost');

  protected readonly grupos = computed<GrupoQr[]>(() =>
    this.salones()
      .filter((s) => s.activo)
      .map((salon) => ({ salon, mesas: this.mesas().filter((m) => m.activo && m.salonId === salon.id) }))
      .filter((g) => g.mesas.length > 0),
  );

  protected readonly conCodigo = computed(() => this.grupos().flatMap((g) => g.mesas).filter((m) => !!m.codigoQr));
  protected readonly sinCodigo = computed(() => this.grupos().flatMap((g) => g.mesas).some((m) => !m.codigoQr));

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set('');
    forkJoin({ salones: this.api.salones(), mesas: this.api.mesas() }).subscribe({
      next: ({ salones, mesas }) => {
        this.salones.set(salones);
        this.mesas.set(mesas);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudieron cargar las mesas. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  protected imprimirTodas(): void {
    this.imprimir(this.conCodigo());
  }

  protected imprimirUna(mesa: Mesa): void {
    this.imprimir([mesa]);
  }

  private imprimir(mesas: Mesa[]): void {
    const tarjetas: TarjetaQr[] = mesas.map((m) => ({ mesa: m.nombre, salon: m.salon, enlace: enlaceCarta(m.codigoQr!) }));
    if (tarjetas.length > 0) {
      imprimirDocumento(construirHojaQr(tarjetas, this.auth.sesion()?.restaurante ?? ''));
    }
  }

  protected pedirCambio(mesa: Mesa): void {
    this.error.set('');
    this.aviso.set('');
    this.cambiando.set(mesa);
    this.dialogo().nativeElement.showModal();
  }

  protected cancelarCambio(): void {
    this.dialogo().nativeElement.close();
  }

  protected confirmarCambio(): void {
    const mesa = this.cambiando();
    if (!mesa || this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.api.cambiarCodigoQr(mesa.id).subscribe({
      next: (nueva) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.mesas.update((lista) => lista.map((m) => (m.id === nueva.id ? nueva : m)));
        this.aviso.set(`La ${nueva.nombre} tiene un QR nuevo. Imprímelo y cambia el que está en la mesa: el anterior ya no sirve.`);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.error.set(e.error?.mensaje ?? 'No se pudo cambiar el QR. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }
}
