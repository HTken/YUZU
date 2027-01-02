import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';

import { ClienteEnCuenta, ClientesApi } from '../../core/clientes.api';
import { PATRON_MONTO, aNumero, soles } from '../../core/formato';
import { conPais, coordenadas, destino, enlaceApple, enlaceEntrega, enlaceGoogle, primerEnlace, vistaMapa } from '../../core/mapas';
import { EntregaRequest, Pedido, PedidosApi, TipoPedido } from '../../core/pedidos.api';
import { ElegirCliente } from '../salon/elegir-cliente';

/**
 * La ventana con los datos de un pedido para llevar o delivery: a nombre de quién, teléfono, dirección y referencia
 * (delivery), costo de envío, "paga con" y una nota. Al crear, también se puede elegir un cliente frecuente. Guarda
 * por su cuenta y avisa con "guardado".
 */
@Component({
  selector: 'app-datos-entrega',
  imports: [ElegirCliente],
  templateUrl: './datos-entrega.html',
  styleUrls: ['../salon/pedido.css', './datos-entrega.css', './datos-entrega-mapa.css'],
})
export class DatosEntrega {
  private readonly api = inject(PedidosApi);
  private readonly clientesApi = inject(ClientesApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly ventanaCliente = viewChild.required(ElegirCliente);

  /** Se creó el pedido o se guardaron sus datos. */
  readonly guardado = output<Pedido>();

  protected readonly tipo = signal<TipoPedido>('PARA_LLEVAR');
  /** El pedido que se edita; null si se crea uno nuevo. */
  protected readonly editando = signal<Pedido | null>(null);
  protected readonly esDelivery = computed(() => this.tipo() === 'DELIVERY');
  /** Ya cobrado: el envío no se puede cambiar. */
  protected readonly envioFijo = computed(() => (this.editando()?.estado ?? 'ABIERTO') !== 'ABIERTO');

  protected readonly cliente = signal<ClienteEnCuenta | null>(null);
  protected readonly nombre = signal('');
  protected readonly telefono = signal('');
  protected readonly direccion = signal('');
  protected readonly referencia = signal('');
  protected readonly envio = signal('');
  protected readonly pagaCon = signal('');
  protected readonly nota = signal('');
  /** El enlace o las coordenadas que mandó el cliente. */
  protected readonly ubicacion = signal('');

  // ---- el mapa (solo delivery)
  private readonly limpiador = inject(DomSanitizer);
  /** La dirección del local y la clave del mapa. */
  private readonly local = signal({ direccion: '', claveMapa: '' });
  /** Lo que muestra el mapa: cambia al salir del campo o con "Ver en el mapa", no con cada tecla. */
  protected readonly enMapa = signal<{ direccion: string; ubicacion: string }>({ direccion: '', ubicacion: '' });
  protected readonly destinoMapa = computed(() => destino(this.enMapa().direccion, this.enMapa().ubicacion));
  private readonly desde = computed(() => (this.local().direccion ? conPais(this.local().direccion) : null));
  protected readonly sinLocal = computed(() => !this.local().direccion);
  protected readonly sinClave = computed(() => !this.local().claveMapa);
  protected readonly marco = computed(() => {
    const a = this.destinoMapa();
    // La dirección del marco siempre es de Google: lo escrito va codificado dentro de la consulta.
    return a ? this.limpiador.bypassSecurityTrustResourceUrl(vistaMapa(a, this.desde(), this.local().claveMapa)) : null;
  });
  protected readonly urlGoogle = computed(() => {
    const u = this.enMapa().ubicacion;
    const a = this.destinoMapa();
    // Un enlace del cliente se abre tal cual (los cortos no traen coordenadas).
    return u.startsWith('https://') && !coordenadas(u) ? u : a ? enlaceGoogle(a, this.desde()) : null;
  });
  protected readonly urlApple = computed(() => {
    const a = this.destinoMapa();
    return a ? enlaceApple(a, this.desde()) : null;
  });
  /** El mensaje para el repartidor, con el enlace del mapa; se elige el contacto en WhatsApp. */
  protected readonly paraRepartidor = computed(() => {
    const enlace = enlaceEntrega(this.enMapa().direccion, this.enMapa().ubicacion);
    if (!enlace) {
      return null;
    }
    const paga = this.pagaCon().trim();
    const texto = [
      '*Delivery*',
      [this.nombre().trim(), this.telefono().trim()].filter(Boolean).join(' · '),
      this.direccion().trim(),
      this.referencia().trim(),
      paga && !Number.isNaN(aNumero(paga)) ? `Paga con ${soles(aNumero(paga))}` : '',
      enlace,
    ]
      .filter(Boolean)
      .join('\n');
    return `https://wa.me/?text=${encodeURIComponent(texto)}`;
  });
  protected readonly copiado = signal(false);

  protected readonly intento = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');

  /** Lo que falta o está mal, campo por campo. Son las mismas reglas que revisa el servidor. */
  protected readonly errores = computed(() => {
    const e: Record<string, string> = {};
    if (this.nombre().trim().length < 2) {
      e['nombre'] = 'Escribe el nombre de quien hace el pedido';
    }
    const tel = this.telefono().replace(/[\s()-]+/g, '').replace(/^\+51/, '');
    if (tel !== '' && !/^\d{7,12}$/.test(tel)) {
      e['telefono'] = 'Solo números (de 7 a 12)';
    } else if (this.esDelivery() && tel === '') {
      e['telefono'] = 'Escribe un teléfono para el delivery';
    }
    if (this.esDelivery() && this.direccion().trim().length < 5) {
      e['direccion'] = 'Escribe la dirección de entrega';
    } else if (this.esDelivery() && this.direccion().trim().length > 200) {
      e['direccion'] = 'La dirección no puede pasar de 200 caracteres';
    }
    if (this.envio().trim() !== '' && !PATRON_MONTO.test(this.envio().trim())) {
      e['envio'] = 'Escribe un monto, por ejemplo 5 o 5.50';
    }
    if (this.pagaCon().trim() !== '' && (!PATRON_MONTO.test(this.pagaCon().trim()) || aNumero(this.pagaCon()) <= 0)) {
      e['pagaCon'] = 'Escribe un monto, por ejemplo 100';
    }
    return e;
  });

  protected readonly hayErrores = computed(() => Object.keys(this.errores()).length > 0);

  /** Para crear un pedido nuevo de ese tipo. */
  abrirNuevo(tipo: TipoPedido): void {
    this.tipo.set(tipo);
    this.editando.set(null);
    this.cliente.set(null);
    this.llenar('', '', '', '', '', '', '');
    this.ubicacion.set('');
    this.abrir();
  }

  /** Para cambiar los datos de un pedido que ya existe. */
  abrirEditar(pedido: Pedido): void {
    const e = pedido.entrega;
    this.tipo.set(pedido.tipo);
    this.editando.set(pedido);
    this.cliente.set(pedido.cliente);
    this.llenar(
      e?.contactoNombre ?? '',
      e?.contactoTelefono ?? '',
      e?.direccion ?? '',
      e?.referencia ?? '',
      e && e.costoEnvio > 0 ? e.costoEnvio.toFixed(2) : '',
      e?.pagaCon ? e.pagaCon.toFixed(2) : '',
      e?.nota ?? '',
    );
    this.ubicacion.set(e?.ubicacion ?? '');
    this.abrir();
  }

  private llenar(nombre: string, tel: string, dir: string, ref: string, envio: string, paga: string, nota: string): void {
    this.nombre.set(nombre);
    this.telefono.set(tel);
    this.direccion.set(dir);
    this.referencia.set(ref);
    this.envio.set(envio);
    this.pagaCon.set(paga);
    this.nota.set(nota);
  }

  private abrir(): void {
    this.intento.set(false);
    this.error.set('');
    this.ocupado.set(false);
    this.copiado.set(false);
    this.verMapa();
    if (this.esDelivery()) {
      this.api.origen().subscribe({ next: (o) => this.local.set(o), error: () => undefined });
    }
    this.dialogo().nativeElement.showModal();
  }

  protected verMapa(): void {
    this.enMapa.set({ direccion: this.direccion(), ubicacion: this.ubicacion().trim() });
    this.copiado.set(false);
  }

  /** En "Dirección" a veces se pega el enlace que mandó el cliente: pasa solo a su casilla. */
  protected escribirDireccion(texto: string): void {
    const enlace = primerEnlace(texto);
    if (!enlace) {
      this.direccion.set(texto);
      return;
    }
    this.direccion.set(texto.replace(/https?:\/\/\S+/, '').trim());
    this.ubicacion.set(enlace);
    this.verMapa();
  }

  protected escribirUbicacion(texto: string): void {
    this.ubicacion.set(primerEnlace(texto) ?? texto);
    this.verMapa();
  }

  protected copiarEnlace(): void {
    const enlace = enlaceEntrega(this.enMapa().direccion, this.enMapa().ubicacion);
    if (enlace) {
      navigator.clipboard.writeText(enlace).then(
        () => this.copiado.set(true),
        () => this.error.set('No se pudo copiar. Usa «Abrir en Google Maps» y copia la dirección de arriba.'),
      );
    }
  }

  protected escribir(campo: 'nombre' | 'telefono' | 'direccion' | 'referencia' | 'envio' | 'pagaCon' | 'nota', texto: string): void {
    this[campo].set(texto);
  }

  protected mostrarError(campo: string): string {
    return this.intento() ? (this.errores()[campo] ?? '') : '';
  }

  // ---- cliente frecuente (al crear)

  protected elegirCliente(): void {
    this.ventanaCliente().abrir('Cliente frecuente');
  }

  /** Con el cliente elegido se llenan el nombre y, si lo tiene, el celular. */
  protected alElegirCliente(cliente: ClienteEnCuenta): void {
    this.cliente.set(cliente);
    this.nombre.set(cliente.nombre);
    this.clientesApi.obtener(cliente.id).subscribe({
      next: (d) => {
        if (d.cliente.celular && this.telefono().trim() === '') {
          this.telefono.set(d.cliente.celular);
        }
      },
    });
  }

  protected quitarCliente(): void {
    this.cliente.set(null);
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
    const datos: EntregaRequest = {
      contactoNombre: this.nombre().trim(),
      contactoTelefono: this.telefono().trim() || null,
      direccion: this.esDelivery() ? this.direccion().trim() || null : null,
      referencia: this.esDelivery() ? this.referencia().trim() || null : null,
      costoEnvio: this.esDelivery() && this.envio().trim() ? aNumero(this.envio()) : 0,
      pagaCon: this.pagaCon().trim() ? aNumero(this.pagaCon()) : null,
      nota: this.nota().trim() || null,
      ubicacion: this.esDelivery() ? this.ubicacion().trim() || null : null,
    };
    const actual = this.editando();
    const peticion = actual
      ? this.api.editarEntrega(actual.id, datos)
      : this.api.crearSinMesa({ ...datos, tipo: this.tipo(), clienteId: this.cliente()?.id ?? null });

    this.error.set('');
    this.ocupado.set(true);
    peticion.subscribe({
      next: (pedido) => {
        this.ocupado.set(false);
        this.dialogo().nativeElement.close();
        this.guardado.emit(pedido);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(
          e.error?.mensaje ??
            (e.status === 403
              ? 'Tu rol no tiene permiso para hacer esto.'
              : 'No se pudo guardar. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }
}
