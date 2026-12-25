import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';

import { comandaDePrueba, construirComandaHtml, construirPrecuentaHtml, precuentaDePrueba } from '../../../core/documentos';
import { achicarFoto } from '../../../core/fotos';
import { Documento, Formato, FormatoRequest, Formatos, ImpresionApi, Letra } from '../../../core/impresion.api';
import { construirTicketHtml, imprimirHtml, ticketDePrueba } from '../../../core/ticket';

const DOCUMENTOS: { id: Documento; nombre: string; ayuda: string }[] = [
  { id: 'COMANDA', nombre: 'Comanda', ayuda: 'El papel que va a cocina (y a las demás áreas).' },
  { id: 'PRECUENTA', nombre: 'Precuenta', ayuda: 'El que se le lleva al cliente antes de pagar.' },
  { id: 'TICKET', nombre: 'Ticket de venta', ayuda: 'El comprobante interno al cobrar (no es boleta ni factura SUNAT).' },
];

/** Los datos que se pueden mostrar u ocultar en cada documento. */
const CAMPOS: Record<Documento, { id: string; nombre: string }[]> = {
  COMANDA: [
    { id: 'NOMBRE_LOCAL', nombre: 'Nombre del local' },
    { id: 'NUMERO', nombre: 'Número de comanda' },
    { id: 'SALON', nombre: 'Salón' },
    { id: 'MOZO', nombre: 'Mozo' },
    { id: 'HORA', nombre: 'Hora' },
  ],
  PRECUENTA: [
    { id: 'LOGO', nombre: 'Logo' },
    { id: 'RUC', nombre: 'RUC y razón social' },
    { id: 'DIRECCION', nombre: 'Dirección' },
    { id: 'TELEFONO', nombre: 'Teléfono' },
    { id: 'MOZO', nombre: 'Mozo' },
    { id: 'HORA', nombre: 'Fecha y hora' },
    { id: 'CLIENTE', nombre: 'Cliente frecuente' },
    { id: 'PRECIO_UNITARIO', nombre: 'Precio por unidad' },
  ],
  TICKET: [
    { id: 'LOGO', nombre: 'Logo' },
    { id: 'RUC', nombre: 'RUC y razón social' },
    { id: 'DIRECCION', nombre: 'Dirección' },
    { id: 'TELEFONO', nombre: 'Teléfono' },
    { id: 'MOZO', nombre: 'Quién atendió' },
    { id: 'CAJERO', nombre: 'Quién cobró' },
    { id: 'CLIENTE', nombre: 'Cliente frecuente' },
    { id: 'PUNTOS', nombre: 'Puntos ganados' },
  ],
};

/** Configuración > Comandas, precuenta y ticket: cómo sale cada documento, con vista previa, y el logo. */
@Component({
  selector: 'app-formatos-impresion',
  imports: [RouterLink],
  templateUrl: './impresion.html',
  styleUrls: ['./impresion.css', './impresion-interruptor.css'],
})
export class FormatosImpresion implements OnInit {
  private readonly api = inject(ImpresionApi);
  private readonly sanitizador = inject(DomSanitizer);
  private readonly vista = viewChild<ElementRef<HTMLIFrameElement>>('vista');

  protected readonly documentos = DOCUMENTOS;
  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly datos = signal<Formatos | null>(null);
  protected readonly elegido = signal<Documento>('COMANDA');
  /** Lo que se está editando de cada documento (todavía sin guardar). */
  private readonly borradores = signal<Partial<Record<Documento, FormatoRequest>>>({});
  protected readonly guardando = signal(false);
  protected readonly subiendoLogo = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');

  protected readonly info = computed(() => DOCUMENTOS.find((d) => d.id === this.elegido())!);
  protected readonly campos = computed(() => CAMPOS[this.elegido()]);

  private readonly guardado = computed<Formato | null>(
    () => this.datos()?.formatos.find((f) => f.documento === this.elegido()) ?? null,
  );

  /** El formato en pantalla: lo que se está editando o, si no, lo guardado. */
  protected readonly actual = computed<FormatoRequest | null>(() => {
    const borrador = this.borradores()[this.elegido()];
    if (borrador) {
      return borrador;
    }
    const f = this.guardado();
    return f
      ? {
          anchoMm: f.anchoMm,
          letra: f.letra,
          copias: f.copias,
          titulo: f.titulo,
          mensaje: f.mensaje,
          ocultos: f.ocultos,
          automatica: f.automatica,
        }
      : null;
  });

  protected readonly sinGuardar = computed(() => !!this.borradores()[this.elegido()]);

  private readonly html = computed(() => {
    const datos = this.datos();
    const formato = this.actual();
    if (!datos || !formato) {
      return '';
    }
    return this.construir({ documento: this.elegido(), ...formato, copias: 1 }, datos);
  });

  protected readonly vistaPrevia = computed<SafeHtml>(() =>
    // El HTML lo arma la propia app escapando todo lo escrito; el marco además no permite ejecutar nada.
    this.sanitizador.bypassSecurityTrustHtml(this.html()),
  );

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set('');
    this.api.formatos().subscribe({
      next: (datos) => {
        this.datos.set(datos);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudieron cargar los formatos. Inténtalo de nuevo.');
      },
    });
  }

  protected elegir(documento: Documento): void {
    this.elegido.set(documento);
    this.error.set('');
    this.aviso.set('');
  }

  protected cambiar(cambio: Partial<FormatoRequest>): void {
    const actual = this.actual();
    if (actual) {
      this.borradores.update((b) => ({ ...b, [this.elegido()]: { ...actual, ...cambio } }));
      this.aviso.set('');
    }
  }

  protected cambiarLetra(valor: string): void {
    this.cambiar({ letra: valor as Letra });
  }

  protected mostrar(campo: string, visible: boolean): void {
    const actual = this.actual();
    if (!actual) {
      return;
    }
    const ocultos = actual.ocultos.filter((c) => c !== campo);
    this.cambiar({ ocultos: visible ? ocultos : [...ocultos, campo] });
  }

  protected guardar(): void {
    const formato = this.actual();
    const documento = this.elegido();
    if (!formato || this.guardando()) {
      return;
    }
    this.guardando.set(true);
    this.error.set('');
    this.api.guardarFormato(documento, formato).subscribe({
      next: (datos) => {
        this.guardando.set(false);
        this.datos.set(datos);
        this.borradores.update((b) => {
          const resto = { ...b };
          delete resto[documento];
          return resto;
        });
        this.aviso.set('Guardado. Lo próximo que imprimas saldrá así.');
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo guardar. Inténtalo de nuevo.');
      },
    });
  }

  /** Imprime el ejemplo con lo que está en pantalla, aunque todavía no se haya guardado. */
  protected imprimirPrueba(): void {
    const datos = this.datos();
    const formato = this.actual();
    if (datos && formato) {
      void imprimirHtml(this.construir({ documento: this.elegido(), ...formato }, datos), formato.anchoMm);
    }
  }

  /** La vista previa crece hasta el alto del documento, sin barras de desplazamiento. */
  protected ajustarAlto(): void {
    const marco = this.vista()?.nativeElement;
    const alto = marco?.contentDocument?.body?.scrollHeight;
    if (marco && alto) {
      marco.style.height = `${alto}px`;
    }
  }

  private construir(formato: Formato, datos: Formatos): string {
    switch (formato.documento) {
      case 'COMANDA':
        return construirComandaHtml(comandaDePrueba(), formato, { nombreLocal: datos.negocio.nombre });
      case 'PRECUENTA':
        return construirPrecuentaHtml(precuentaDePrueba(), formato, datos.negocio, datos.logo, { prueba: true });
      default:
        return construirTicketHtml(ticketDePrueba(datos.negocio, formato, datos.logo), { prueba: true });
    }
  }

  // ---------------------------------------------------------------------- logo

  protected async elegirLogo(evento: Event): Promise<void> {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    entrada.value = '';
    if (!archivo || this.subiendoLogo()) {
      return;
    }
    this.error.set('');
    this.aviso.set('');
    this.subiendoLogo.set(true);
    let imagen: Blob;
    try {
      imagen = await achicarFoto(archivo, 600);
    } catch (e) {
      this.subiendoLogo.set(false);
      this.error.set(e instanceof Error ? e.message : 'No se pudo abrir esa imagen.');
      return;
    }
    this.api.subirLogo(imagen).subscribe({
      next: ({ logo }) => this.logoListo(logo, 'Logo guardado. Sale en la precuenta y el ticket.'),
      error: (e: HttpErrorResponse) => this.logoFallo(e),
    });
  }

  protected quitarLogo(): void {
    if (this.subiendoLogo()) {
      return;
    }
    this.subiendoLogo.set(true);
    this.api.quitarLogo().subscribe({
      next: ({ logo }) => this.logoListo(logo, 'Se quitó el logo.'),
      error: (e: HttpErrorResponse) => this.logoFallo(e),
    });
  }

  private logoListo(logo: string | null, mensaje: string): void {
    this.subiendoLogo.set(false);
    this.datos.update((d) => (d ? { ...d, logo } : d));
    this.aviso.set(mensaje);
  }

  private logoFallo(e: HttpErrorResponse): void {
    this.subiendoLogo.set(false);
    this.error.set(e.error?.mensaje ?? 'No se pudo guardar el logo. Inténtalo de nuevo.');
  }
}
