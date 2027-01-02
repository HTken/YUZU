import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, catchError, forkJoin, map, of, switchMap } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { CajaApi, Comprobante, METODOS, MetodoPago, TicketVenta, etiquetaMetodo } from '../../core/caja.api';
import { MAX_PERSONAS, partesIguales } from '../../core/division';
import { CatalogoApi, Categoria, Producto } from '../../core/catalogo.api';
import { ClienteEnCuenta, ClientesApi, ProgramaPuntos } from '../../core/clientes.api';
import { maximoCanjeable, montoCanje, puntosGanados } from '../../core/clientes';
import { EnVivo, hayVentanaAbierta } from '../../core/en-vivo.service';
import {
  MOTIVOS_DESCUENTO,
  PORCENTAJES_DESCUENTO,
  PORCENTAJES_PROPINA,
  montoDescuento,
  propinaPorcentaje,
  textoDescuento,
} from '../../core/descuentos';
import { PATRON_MONTO, aNumero, centavos, hora, normalizar, soles, textoTiempo, ticketNumero } from '../../core/formato';
import { Mesa, MesasApi } from '../../core/mesas.api';
import { Reserva, ReservasApi } from '../../core/reservas.api';
import { horaReserva, textoMesas, textoPersonas } from '../../core/reservas';
import {
  DescuentoRequest,
  EstadoItem,
  ItemPedido,
  MesaUnida,
  Pedido,
  PedidosApi,
  TipoDescuento,
} from '../../core/pedidos.api';
import { CobroHecho, lluviaDeBilletes } from '../../core/lluvia-billetes';
import { GrupoOpciones, OpcionesApi, gruposDelPlato } from '../../core/opciones.api';
import { imprimirNotaEntrega, imprimirTicket } from '../../core/ticket';
import { ImpresionesCuenta } from './impresiones-cuenta';
import { DatosEntrega } from '../llevar/datos-entrega';
import { CobroSeparado, SeleccionParte } from './cobro-separado';
import { ComprobanteCobro } from './comprobante-cobro';
import { EnviarComprobante } from '../comprobantes/enviar-comprobante';
import { enlaceEntrega } from '../../core/mapas';
import { ElegirCliente } from './elegir-cliente';
import { EleccionOpciones, ElegirOpciones } from './elegir-opciones';
import { CambioDeMesa, MesasCuenta } from './mesas-cuenta';

/** Una parte del pago: cuánto y con qué método. El monto se guarda como texto porque es lo que se escribe. */
interface LineaPago {
  metodo: MetodoPago;
  monto: string;
}

/** Lo que se muestra al terminar de cobrar. */
interface TicketCobrado {
  pedidoId: number;
  ticket: number;
  total: number;
  mesa: string;
  /** Vuelto a entregar si se indicó el efectivo recibido; null si no se indicó. */
  vuelto: number | null;
  /** Va aparte del total. */
  propina: number;
  metodoPropina: MetodoPago | null;
  /** La boleta o factura que salió (null = nota de venta). */
  comprobante: Comprobante | null;
  /** Se cobró solo una parte (cobro por separado): el resto sigue en la mesa. */
  parte: boolean;
  /** El cliente frecuente de la venta, con los puntos que ganó y su saldo (null si no hubo cliente). */
  cliente: string | null;
  puntosGanados: number;
  saldoPuntos: number | null;
}

/** A qué se le da el descuento: a un plato (item) o a toda la cuenta (item null). */
interface ObjetivoDescuento {
  item: ItemPedido | null;
  titulo: string;
  /** Sobre cuánto se calcula: el importe del plato, o lo que queda de la cuenta tras los descuentos de cada plato. */
  base: number;
  tieneDescuento: boolean;
}

/** Sin propina, un porcentaje de los botones, u otro monto escrito a mano. */
type ModoPropina = 'NINGUNA' | 'PORCENTAJE' | 'OTRO';

const MOTIVO_DESCUENTO_MAXIMO = 120;

interface Confirmacion {
  titulo: string;
  mensaje: string;
  boton: string;
  accion: () => void;
}

/** Toma de pedido de una mesa: la carta a la izquierda y la cuenta a la derecha. */
@Component({
  selector: 'app-pedido-mesa',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MesasCuenta,
    CobroSeparado,
    ComprobanteCobro,
    EnviarComprobante,
    ElegirCliente,
    DatosEntrega,
    ImpresionesCuenta,
    ElegirOpciones,
  ],
  templateUrl: './pedido.html',
  styleUrls: [
    './pedido.css',
    './pedido-descuentos.css',
    './pedido-division.css',
    './pedido-clientes.css',
    './pedido-cobro.css',
    './pedido-reservas.css',
    './pedido-impresion.css',
    './pedido-acciones.css',
    './pedido-opciones.css',
  ],
})
export class PedidoMesa implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly enVivo = inject(EnVivo);
  private readonly destruccion = inject(DestroyRef);
  private readonly router = inject(Router);
  private readonly mesasApi = inject(MesasApi);
  private readonly catalogo = inject(CatalogoApi);
  private readonly api = inject(PedidosApi);
  private readonly cajaApi = inject(CajaApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly dialogoNota = viewChild.required<ElementRef<HTMLDialogElement>>('dlgNota');
  private readonly dialogoConfirmar = viewChild.required<ElementRef<HTMLDialogElement>>('dlgConfirmar');
  private readonly dialogoCobro = viewChild.required<ElementRef<HTMLDialogElement>>('dlgCobro');
  private readonly dialogoTicket = viewChild.required<ElementRef<HTMLDialogElement>>('dlgTicket');
  private readonly dialogoDescuento = viewChild.required<ElementRef<HTMLDialogElement>>('dlgDescuento');
  private readonly ventanaMesas = viewChild.required(MesasCuenta);
  private readonly ventanaSeparado = viewChild.required(CobroSeparado);
  private readonly ventanaComprobante = viewChild.required(ComprobanteCobro);
  /** La venta recién cobrada, para mandarle su PDF por WhatsApp. */
  protected readonly ventaCobrada = signal<TicketVenta | null>(null);
  private readonly ventanaCliente = viewChild.required(ElegirCliente);
  private readonly ventanaImpresiones = viewChild.required(ImpresionesCuenta);
  private readonly clientesApi = inject(ClientesApi);
  private readonly reservasApi = inject(ReservasApi);
  private readonly opcionesApi = inject(OpcionesApi);
  private readonly ventanaOpciones = viewChild.required(ElegirOpciones);
  /** Los grupos de toppings de la carta. */
  private readonly grupos = signal<GrupoOpciones[]>([]);
  private cobroDelMapaAbierto = false;

  private readonly mesaId = Number(this.route.snapshot.paramMap.get('mesaId'));
  /** En /llevar/:pedidoId la pantalla es de un pedido para llevar o delivery (sin mesa). */
  private readonly pedidoIdRuta = Number(this.route.snapshot.paramMap.get('pedidoId'));
  protected readonly sinMesa = this.route.snapshot.paramMap.has('pedidoId');
  /** A dónde se vuelve: el mapa de mesas o el tablero de para llevar. */
  protected readonly volverA = this.sinMesa ? '/llevar' : '/mesas';
  private readonly ventanaEntrega = viewChild.required(DatosEntrega);

  protected readonly soles = soles;
  protected readonly hora = hora;
  protected readonly ticketNumero = ticketNumero;
  protected readonly enlaceEntrega = enlaceEntrega;
  protected readonly metodos = METODOS;
  protected readonly etiquetaMetodo = etiquetaMetodo;
  protected readonly textoDescuento = textoDescuento;
  protected readonly porcentajesDescuento = PORCENTAJES_DESCUENTO;
  protected readonly motivosDescuento = MOTIVOS_DESCUENTO;
  protected readonly porcentajesPropina = PORCENTAJES_PROPINA;
  protected readonly maxPersonas = MAX_PERSONAS;
  protected readonly esAdmin = computed(() => this.auth.sesion()?.rol === 'ADMIN');
  /** Cobrar es del administrador y del cajero; el mozo solo toma el pedido. */
  protected readonly puedeCobrar = computed(() => {
    const rol = this.auth.sesion()?.rol;
    return rol === 'ADMIN' || rol === 'CAJERO';
  });

  protected readonly mesa = signal<Mesa | null>(null);
  protected readonly categorias = signal<Categoria[]>([]);
  protected readonly productos = signal<Producto[]>([]);
  protected readonly pedido = signal<Pedido | null>(null);

  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');

  /** La reserva que tiene esta mesa ahora (desde 1 hora antes hasta 15 minutos después de su hora), o null. */
  protected readonly reserva = signal<Reserva | null>(null);
  protected readonly horaReserva = horaReserva;
  protected readonly textoPersonas = textoPersonas;
  protected readonly textoMesas = textoMesas;
  /** Ya confirmó que sienta a otro cliente en la mesa reservada: no se vuelve a preguntar. */
  private ocuparIgual = false;

  protected readonly categoriaElegida = signal<number | null>(null);
  protected readonly busqueda = signal('');

  protected readonly lineas = computed(() => this.pedido()?.items ?? []);
  protected readonly total = computed(() => this.pedido()?.total ?? 0);
  /** Lo pedido sin descuentos. */
  protected readonly subtotal = computed(() => this.pedido()?.subtotal ?? 0);
  protected readonly descuentoItems = computed(() => this.pedido()?.descuentoItems ?? 0);
  protected readonly descuentoCuenta = computed(() => this.pedido()?.descuentoCuenta ?? 0);
  /** Todo lo descontado (platos + cuenta). */
  protected readonly descuentos = computed(() => (centavos(this.descuentoItems()) + centavos(this.descuentoCuenta())) / 100);
  protected readonly hayDescuentos = computed(() => this.descuentos() > 0 || !!this.pedido()?.descuentoTipo);
  /** El envío del delivery (0 si no hay). */
  protected readonly envio = computed(() => this.pedido()?.entrega?.costoEnvio ?? 0);
  /** Un pedido para llevar ya cobrado: se ve, pero ya no se agrega ni se cobra nada (su avance va en el tablero). */
  protected readonly soloLectura = computed(() => this.sinMesa && !!this.pedido() && this.pedido()?.estado !== 'ABIERTO');
  /** El nombre de la pantalla: la mesa, o "Delivery N.° 12". */
  protected readonly titulo = computed(() =>
    this.sinMesa ? (this.pedido()?.etiqueta ?? 'Pedido') : (this.mesa()?.nombre ?? 'Mesa'),
  );
  /** La cuenta quedó en 0 por un descuento del 100 % (una cortesía): se cierra sin pagos. */
  protected readonly cuentaEsCortesia = computed(() => this.subtotal() > 0 && centavos(this.total()) === 0);
  /** Esta pantalla es de una mesa unida a la cuenta de otra (la principal). */
  protected readonly esMesaUnida = computed(() => {
    const p = this.pedido();
    return !this.sinMesa && !!p && p.mesaId !== this.mesaId;
  });
  /**
   * Cobrar por separado tiene sentido si hay algo ya enviado a cocina para cobrar y no es todo lo de la cuenta (para
   * eso está "Cobrar"): al menos 2 unidades, o 1 y algo más sin enviar.
   */
  protected readonly puedeCobrarPorSeparado = computed(() => {
    const vivos = this.lineas().filter((i) => i.estado !== 'ANULADO');
    const unidades = vivos.reduce((s, i) => s + i.cantidad, 0);
    const cobrables = vivos.filter((i) => i.estado !== 'PENDIENTE').reduce((s, i) => s + i.cantidad, 0);
    // Los pedidos para llevar y delivery se cobran completos.
    return !this.sinMesa && this.puedeCobrar() && cobrables > 0 && unidades > 1;
  });
  protected readonly pendientes = computed(() => this.pedido()?.pendientes ?? 0);
  /** Si ya se envió alguna comanda (para reimprimirla). */
  protected readonly hayComandas = computed(() => this.lineas().some((i) => i.estado !== 'PENDIENTE'));
  /** La precuenta sale de lo enviado y sin nada pendiente (solo en mesas). */
  protected readonly puedePrecuenta = computed(
    () => !this.sinMesa && this.pendientes() === 0 && this.lineas().some((i) => i.estado !== 'PENDIENTE' && i.estado !== 'ANULADO'),
  );

  /** Platos que cocina ya dejó listos y que el mozo tiene que llevar a la mesa. */
  protected readonly listos = computed(() => this.lineas().filter((i) => i.estado === 'LISTO').length);

  /** Solo se ofrece lo que se puede vender: productos activos de categorías activas. */
  private readonly disponibles = computed(() => {
    const activas = new Set(this.categorias().filter((c) => c.activo).map((c) => c.id));
    return this.productos().filter((p) => p.activo && activas.has(p.categoriaId));
  });

  /** Los productos que piden elegir algo (tamaño, extras…) al agregarlos. */
  protected readonly conOpciones = computed(
    () => new Set(this.disponibles().filter((p) => gruposDelPlato(this.grupos(), p.id).length > 0).map((p) => p.id)),
  );

  protected readonly categoriasConProductos = computed(() => {
    const conProductos = new Set(this.disponibles().map((p) => p.categoriaId));
    return this.categorias().filter((c) => c.activo && conProductos.has(c.id));
  });

  protected readonly productosVisibles = computed(() => {
    const categoria = this.categoriaElegida();
    const texto = normalizar(this.busqueda());
    return this.disponibles().filter(
      (p) =>
        (categoria === null || p.categoriaId === categoria) &&
        (texto === '' || normalizar(p.nombre).includes(texto)),
    );
  });

  // Nota de un producto
  protected readonly itemConNota = signal<ItemPedido | null>(null);
  protected readonly formNota = this.fb.group({
    nota: ['', Validators.maxLength(150)],
  });

  // Confirmación antes de anular algo
  protected readonly confirmacion = signal<Confirmacion | null>(null);

  // ------------------------------------------------------------ cobro
  /** Se muestra cuando se intenta cobrar con la caja cerrada. */
  protected readonly cajaCerrada = signal(false);
  protected readonly lineasPago = signal<LineaPago[]>([]);
  protected readonly efectivoRecibido = signal('');
  protected readonly errorCobro = signal('');
  protected readonly cobrando = signal(false);
  protected readonly ticket = signal<TicketCobrado | null>(null);
  protected readonly imprimiendo = signal(false);
  protected readonly errorImpresion = signal('');

  /** Cobro por separado en curso: lo que paga una persona. Null si se cobra toda la cuenta. */
  protected readonly parte = signal<SeleccionParte | null>(null);
  /** Lo que se cobra en la ventana de cobro: toda la cuenta, o la parte elegida. */
  /** Lo que cuesta lo que se cobra (toda la cuenta o la parte), antes de canjear puntos. */
  protected readonly totalAntesDePuntos = computed(() => this.parte()?.total ?? this.total());
  protected readonly subtotalCobro = computed(() => this.parte()?.subtotal ?? this.subtotal());
  protected readonly descuentosCobro = computed(() => this.parte()?.descuentos ?? this.descuentos());

  // ---- Cliente frecuente y puntos en el cobro
  /** El programa de puntos del restaurante (null si no se pudo cargar: el cobro sigue funcionando sin puntos). */
  protected readonly programa = signal<ProgramaPuntos | null>(null);
  /** Al cobrar por separado, el cliente que paga esa parte (el de la cuenta no cuenta: puede pagar otra persona). */
  protected readonly clienteParte = signal<ClienteEnCuenta | null>(null);
  /** El cliente de lo que se cobra: el de la cuenta, o el elegido para la parte. */
  protected readonly clienteCobro = computed(() => (this.parte() ? this.clienteParte() : (this.pedido()?.cliente ?? null)));
  /** Para qué se abrió la ventana de elegir cliente: la cuenta, o la parte que se cobra. */
  private readonly eligiendoPara = signal<'CUENTA' | 'PARTE'>('CUENTA');
  protected readonly usarPuntos = signal(false);
  protected readonly puntosTexto = signal('');

  /** Lo más que puede canjear el cliente en este cobro. */
  protected readonly maxPuntos = computed(() => {
    const c = this.clienteCobro();
    return c ? maximoCanjeable(c.puntos, this.totalAntesDePuntos(), this.programa()) : 0;
  });

  /** Los puntos que se canjean (0 si no se usan); NaN si se escribió algo que no vale. */
  protected readonly puntosCanje = computed(() => {
    if (!this.usarPuntos()) {
      return 0;
    }
    const texto = this.puntosTexto().trim();
    return /^\d{1,7}$/.test(texto) ? Number(texto) : NaN;
  });

  protected readonly errorPuntos = computed(() => {
    const puntos = this.puntosCanje();
    if (Number.isNaN(puntos)) {
      return 'Escribe cuántos puntos canjear (solo números).';
    }
    if (puntos > this.maxPuntos()) {
      return `Puede canjear como máximo ${this.maxPuntos()} puntos.`;
    }
    return '';
  });

  /** Lo que descuentan los puntos canjeados. */
  protected readonly descuentoPuntos = computed(() => {
    const puntos = this.puntosCanje();
    return Number.isNaN(puntos) || this.errorPuntos() ? 0 : montoCanje(puntos, this.programa());
  });

  /** Lo que se cobra en la ventana de cobro, ya con el canje de puntos. */
  protected readonly totalCobro = computed(
    () => (centavos(this.totalAntesDePuntos()) - centavos(this.descuentoPuntos())) / 100,
  );

  /** Cuánto descontarían todos los puntos que puede canjear. */
  protected readonly valorMaxPuntos = computed(() => montoCanje(this.maxPuntos(), this.programa()));

  /** Los puntos que ganará el cliente con este cobro. */
  protected readonly puntosQueGana = computed(() =>
    // El envío no da puntos (en una parte no hay envío).
    this.clienteCobro()
      ? puntosGanados(
          Math.max(0, (centavos(this.totalCobro()) - centavos(this.parte() ? 0 : this.envio())) / 100),
          this.programa(),
        )
      : 0,
  );

  /** Las líneas que se ven en la ventana de cobro: toda la cuenta, o la parte elegida. */
  protected readonly lineasCobro = computed(() => {
    const items = this.pedido()?.items ?? [];
    const parte = this.parte();
    const elegidos = parte
      ? parte.items.flatMap((p) => {
          const item = items.find((i) => i.id === p.itemId);
          return item ? [{ item, cantidad: p.cantidad }] : [];
        })
      : items.filter((i) => i.estado !== 'ANULADO').map((item) => ({ item, cantidad: item.cantidad }));
    return elegidos.map(({ item, cantidad }) => ({
      id: item.id,
      cantidad,
      nombre: item.nombre,
      opciones: item.opciones ?? [],
      nota: item.nota,
      importe: (centavos(item.precioUnitario) * cantidad) / 100,
    }));
  });

  /** Partes iguales: entre cuántas personas se divide (0 = no se divide). Cada persona es un pago. */
  protected readonly personas = signal(0);
  /** "S/ 30.00", o "S/ 33.34 o S/ 33.33" si no sale exacto. */
  protected readonly textoPorPersona = computed(() => {
    const partes = partesIguales(this.totalCobro(), this.personas());
    const mayor = partes[0] ?? 0;
    const menor = partes[partes.length - 1] ?? 0;
    return mayor === menor ? soles(mayor) : `${soles(mayor)} o ${soles(menor)}`;
  });

  private readonly centavosPagados = computed(() =>
    this.lineasPago().reduce((suma, l) => {
      const monto = aNumero(l.monto);
      return suma + (Number.isNaN(monto) ? 0 : centavos(monto));
    }, 0),
  );

  /** Lo que falta para completar el total (positivo), o lo que sobra (negativo). */
  protected readonly faltante = computed(() => (centavos(this.totalCobro()) - this.centavosPagados()) / 100);

  /** Lo que se cobra quedó en 0 por un descuento del 100 % (una cortesía): no hay nada que pagar. */
  protected readonly esCortesia = computed(() => this.subtotalCobro() > 0 && centavos(this.totalCobro()) === 0);

  /**
   * Todos los montos son válidos y suman exactamente el total de la cuenta. En una cortesía no va ningún pago.
   */
  protected readonly pagosValidos = computed(() => {
    if (this.esCortesia()) {
      return this.lineasPago().length === 0;
    }
    return (
      this.lineasPago().length > 0 &&
      this.lineasPago().every((l) => PATRON_MONTO.test(l.monto.trim()) && aNumero(l.monto) > 0) &&
      this.faltante() === 0
    );
  });

  // Propina: va aparte del total de la cuenta, con su propio método de pago.
  protected readonly modoPropina = signal<ModoPropina>('NINGUNA');
  protected readonly porcentajePropina = signal(0);
  protected readonly propinaTexto = signal('');
  protected readonly metodoPropina = signal<MetodoPago>('EFECTIVO');

  /** La propina en soles; NaN si se escribió un monto que no vale. */
  protected readonly propina = computed(() => {
    switch (this.modoPropina()) {
      case 'PORCENTAJE':
        return propinaPorcentaje(this.totalCobro(), this.porcentajePropina());
      case 'OTRO': {
        const texto = this.propinaTexto().trim();
        if (texto === '') {
          return 0;
        }
        return PATRON_MONTO.test(texto) ? aNumero(texto) : NaN;
      }
      default:
        return 0;
    }
  });

  /** Por qué la propina no vale, o vacío si está bien. Una propina mayor que el consumo es casi seguro un error. */
  protected readonly errorPropina = computed(() => {
    const propina = this.propina();
    if (Number.isNaN(propina)) {
      return 'Escribe un monto válido, por ejemplo 5 o 5.50';
    }
    if (centavos(propina) > centavos(this.subtotalCobro())) {
      return `La propina no puede pasar del consumo (${soles(this.subtotalCobro())}).`;
    }
    return '';
  });

  protected readonly totalConPropina = computed(() => {
    const propina = this.propina();
    return (centavos(this.totalCobro()) + (Number.isNaN(propina) ? 0 : centavos(propina))) / 100;
  });

  /** Se puede confirmar el cobro: los pagos cuadran y la propina (si hay) está bien. */
  protected readonly cobroValido = computed(
    () => this.pagosValidos() && this.errorPropina() === '' && this.errorPuntos() === '',
  );

  /** La parte de la propina que se paga en efectivo (en centavos). */
  private readonly centavosPropinaEfectivo = computed(() => {
    const propina = this.propina();
    return this.metodoPropina() === 'EFECTIVO' && !Number.isNaN(propina) ? centavos(propina) : 0;
  });

  protected readonly hayEfectivo = computed(
    () => this.lineasPago().some((l) => l.metodo === 'EFECTIVO') || this.centavosPropinaEfectivo() > 0,
  );

  /** Todo lo que el cliente paga en efectivo: su parte de la cuenta más la propina si la deja en efectivo. */
  private readonly centavosEfectivo = computed(
    () =>
      this.lineasPago()
        .filter((l) => l.metodo === 'EFECTIVO')
        .reduce((suma, l) => {
          const monto = aNumero(l.monto);
          return suma + (Number.isNaN(monto) ? 0 : centavos(monto));
        }, 0) + this.centavosPropinaEfectivo(),
  );

  /** Vuelto a entregar, si se escribió el efectivo recibido y alcanza. */
  protected readonly vuelto = computed<number | null>(() => {
    const recibido = aNumero(this.efectivoRecibido());
    if (!this.hayEfectivo() || Number.isNaN(recibido)) {
      return null;
    }
    const diferencia = centavos(recibido) - this.centavosEfectivo();
    return diferencia >= 0 ? diferencia / 100 : null;
  });

  protected readonly recibidoInsuficiente = computed(() => {
    const recibido = aNumero(this.efectivoRecibido());
    return this.hayEfectivo() && !Number.isNaN(recibido) && this.vuelto() === null;
  });

  // ---------------------------------------------------------------- descuento
  // Solo el administrador ve los botones (y el servidor lo exige).

  protected readonly objetivoDescuento = signal<ObjetivoDescuento | null>(null);
  protected readonly tipoDescuento = signal<TipoDescuento>('PORCENTAJE');
  protected readonly valorDescuento = signal('');
  protected readonly motivoDescuento = signal('');
  /** Se intentó aplicar: desde ahí se muestran los errores aunque el campo esté vacío. */
  private readonly intentoDescuento = signal(false);

  /** Por qué el descuento no vale, o vacío si está bien. Son las mismas reglas que revisa el servidor. */
  protected readonly errorDescuento = computed(() => {
    const objetivo = this.objetivoDescuento();
    if (!objetivo) {
      return '';
    }
    if (objetivo.base <= 0) {
      return 'No queda nada que descontar.';
    }
    const texto = this.valorDescuento().trim();
    if (texto === '') {
      return 'Escribe el descuento.';
    }
    if (!PATRON_MONTO.test(texto)) {
      return 'Escribe un número válido, por ejemplo 10 o 5.50';
    }
    const valor = aNumero(texto);
    if (valor <= 0) {
      return 'El descuento tiene que ser mayor a 0.';
    }
    if (this.tipoDescuento() === 'PORCENTAJE' && valor > 100) {
      return 'El porcentaje no puede pasar de 100 %.';
    }
    if (this.tipoDescuento() === 'MONTO' && centavos(valor) > centavos(objetivo.base)) {
      return `El descuento no puede ser mayor que ${soles(objetivo.base)}.`;
    }
    return '';
  });

  protected readonly mostrarErrorDescuento = computed(
    () => this.errorDescuento() !== '' && (this.intentoDescuento() || this.valorDescuento().trim() !== ''),
  );

  protected readonly errorMotivoDescuento = computed(() =>
    this.motivoDescuento().trim().length > MOTIVO_DESCUENTO_MAXIMO
      ? `El motivo no puede pasar de ${MOTIVO_DESCUENTO_MAXIMO} caracteres.`
      : '',
  );

  /** Cuánto se descuenta y cuánto queda, para verlo antes de aplicar. */
  protected readonly vistaDescuento = computed<{ descuento: number; queda: number } | null>(() => {
    const objetivo = this.objetivoDescuento();
    if (!objetivo || this.errorDescuento()) {
      return null;
    }
    const descuento = montoDescuento(objetivo.base, this.tipoDescuento(), aNumero(this.valorDescuento()));
    return { descuento, queda: (centavos(objetivo.base) - centavos(descuento)) / 100 };
  });

  ngOnInit(): void {
    const id = this.sinMesa ? this.pedidoIdRuta : this.mesaId;
    if (!Number.isInteger(id) || id <= 0) {
      this.cargando.set(false);
      this.errorCarga.set(this.sinMesa ? 'Ese pedido no existe.' : 'Esa mesa no existe.');
      return;
    }
    this.cargar();
    // En vivo: si otro mozo agrega algo a esta cuenta, cocina deja platos listos o la cobran en caja, se ve al instante.
    // Nunca mientras se está guardando algo, cobrando o con una ventana abierta: espera a que termine.
    this.enVivo.alCambiar(
      ['PEDIDOS', 'COCINA'],
      this.destruccion,
      () => this.recargarEnVivo(),
      () => !this.ocupado() && !this.cobrando() && !hayVentanaAbierta(),
    );
    // El programa de puntos: si no se puede cargar, se cobra igual, solo que sin canjear puntos.
    this.clientesApi.programa().subscribe({ next: (p) => this.programa.set(p), error: () => this.programa.set(null) });
    // Si se llegó aquí al mover la cuenta, se muestra el aviso.
    const aviso = (history.state as { aviso?: unknown } | null)?.aviso;
    if (typeof aviso === 'string') {
      this.aviso.set(aviso);
    }
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set('');

    forkJoin({
      mesas: this.sinMesa ? of([]) : this.mesasApi.mesas(),
      categorias: this.catalogo.categorias(),
      productos: this.catalogo.productos(),
      pedido: this.pedidoDeLaPantalla(),
      reservas: this.reservasDeLaPantalla(),
      grupos: this.opcionesApi.listar().pipe(catchError(() => of([] as GrupoOpciones[]))),
    }).subscribe({
      next: ({ mesas, categorias, productos, pedido, reservas, grupos }) => {
        this.grupos.set(grupos);
        this.reserva.set(this.reservaDeEstaMesa(reservas));
        const mesa = mesas.find((m) => m.id === this.mesaId && m.activo) ?? null;
        this.mesa.set(mesa);
        this.categorias.set(categorias);
        this.productos.set(productos);
        this.pedido.set(pedido);
        this.cargando.set(false);
        if (this.sinMesa ? !pedido || pedido.tipo === 'MESA' : !mesa) {
          this.errorCarga.set(
            this.sinMesa
              ? 'No encontramos ese pedido.'
              : 'No encontramos esa mesa. Puede que se haya desactivado.',
          );
        }
        this.abrirCobroSiLoPidieron();
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(
          this.textoError(
            e,
            this.sinMesa
              ? 'No se pudo cargar el pedido. Revisa tu conexión e inténtalo de nuevo.'
              : 'No se pudo cargar la mesa. Revisa tu conexión e inténtalo de nuevo.',
          ),
        );
      },
    });
  }

  /** El pedido de esta pantalla: el pedido para llevar de la ruta, o la cuenta abierta de la mesa. */
  private pedidoDeLaPantalla(): Observable<Pedido | null> {
    return this.sinMesa ? this.api.obtener(this.pedidoIdRuta) : this.pedidoDeLaMesa();
  }

  /** La cuenta abierta de esta mesa, o null si está libre. */
  private pedidoDeLaMesa(): Observable<Pedido | null> {
    return this.api.abiertos().pipe(
      switchMap((abiertos) => {
        // La cuenta de esta mesa: la suya propia, o la cuenta a la que está unida.
        const resumen =
          abiertos.find((p) => p.mesaId === this.mesaId) ?? abiertos.find((p) => p.mesasUnidas.includes(this.mesaId));
        const pedido$: Observable<Pedido | null> = resumen ? this.api.obtener(resumen.id) : of(null);
        return pedido$;
      }),
    );
  }

  /** Las reservas que ahora se ven en el mapa. Si no cargan (un servidor sin esta mejora), la mesa funciona igual. */
  private reservasDeLaPantalla(): Observable<Reserva[]> {
    return this.sinMesa ? of([]) : this.reservasApi.enElMapa().pipe(catchError(() => of([] as Reserva[])));
  }

  /** La reserva de esta mesa (si tiene dos cerca, la más temprana: vienen ordenadas por hora). */
  private reservaDeEstaMesa(reservas: Reserva[]): Reserva | null {
    return reservas.find((r) => r.estado === 'PENDIENTE' && r.mesas.some((m) => m.id === this.mesaId)) ?? null;
  }

  /** Llegó el cliente de la reserva: se abre su cuenta aquí y se le juntan las otras mesas de su reserva. */
  protected llegoReserva(): void {
    const r = this.reserva();
    if (!r || this.ocupado() || this.sinMesa) {
      return;
    }
    const mesas = [this.mesaId, ...r.mesas.map((m) => m.id).filter((id) => id !== this.mesaId)];
    this.limpiarMensajes();
    this.ocupado.set(true);
    this.reservasApi
      .llego(r.id, mesas)
      .pipe(switchMap((llegada) => this.pedidoDeLaPantalla().pipe(map((pedido) => ({ llegada, pedido })))))
      .subscribe({
        next: ({ llegada, pedido }) => {
          this.ocupado.set(false);
          this.reserva.set(null);
          this.pedido.set(pedido);
          this.aviso.set(`${r.nombre} llegó: se abrió su cuenta en ${textoMesas(llegada.reserva)}.`);
        },
        error: (e: HttpErrorResponse) => this.fallo(e),
      });
  }

  /** Vuelve a pedir la cuenta sin mostrar "Cargando…" (otro equipo cambió algo). Si falla, se queda lo que había. */
  private recargarEnVivo(): void {
    if (this.cargando() || this.errorCarga()) {
      return;
    }
    this.reservasDeLaPantalla().subscribe((reservas) => this.reserva.set(this.reservaDeEstaMesa(reservas)));
    const antes = this.pedido();
    this.pedidoDeLaPantalla().subscribe({
      next: (pedido) => {
        // Si mientras tanto empezó otra acción en esta pantalla, gana lo que traiga esa acción.
        if (this.ocupado() || this.cobrando() || this.pedido() !== antes) {
          return;
        }
        this.pedido.set(pedido);
        if (antes && !pedido && !this.sinMesa) {
          this.aviso.set('Esta cuenta se cobró, se movió o se cerró desde otro equipo: la mesa quedó libre.');
        }
      },
      error: () => {
        // Se conserva lo que había; la próxima actualización lo corrige.
      },
    });
  }

  /** Por si otro mozo agregó algo a la misma cuenta. */
  protected actualizar(): void {
    this.limpiarMensajes();
    this.ocupado.set(true);
    this.pedidoDeLaPantalla().subscribe({
      next: (pedido) => {
        this.pedido.set(pedido);
        this.ocupado.set(false);
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  protected tiempo(p: Pedido): string {
    return textoTiempo(p.abiertoEn);
  }

  protected etiquetaEstado(estado: EstadoItem): string {
    switch (estado) {
      case 'PENDIENTE':
        return 'Sin enviar';
      case 'ENVIADO':
        return 'En cocina';
      case 'LISTO':
        return 'Listo para servir';
      case 'SERVIDO':
        return 'Servido';
      default:
        return 'Anulado';
    }
  }

  protected elegirCategoria(id: number | null): void {
    this.categoriaElegida.set(id);
  }

  protected buscar(texto: string): void {
    this.busqueda.set(texto);
  }

  // ----------------------------------------------------------------- la cuenta

  /** Toca un producto de la carta: se agrega 1 a la cuenta (y se abre la cuenta si la mesa estaba libre). */
  protected agregar(producto: Producto): void {
    if (this.ocupado()) {
      return;
    }
    this.limpiarMensajes();

    // Mesa libre pero reservada para dentro de poco: se pide confirmar antes de sentar a otro cliente.
    const reserva = this.reserva();
    if (!this.pedido() && !this.sinMesa && reserva && !this.ocuparIgual) {
      this.confirmar({
        titulo: 'Esta mesa está reservada',
        mensaje:
          `Está reservada a las ${horaReserva(reserva.fechaHora)} para ${reserva.nombre} ` +
          `(${textoPersonas(reserva.personas)}). ¿Sentar aquí a otro cliente igual? Si es el cliente de la reserva, ` +
          `mejor usa «Llegó» arriba de la cuenta.`,
        boton: 'Sí, ocupar igual',
        accion: () => {
          this.ocuparIgual = true;
          this.agregar(producto);
        },
      });
      return;
    }
    // Con tamaño o extras: primero se eligen en una ventana.
    const grupos = gruposDelPlato(this.grupos(), producto.id);
    if (grupos.length > 0) {
      this.ventanaOpciones().abrir(producto, grupos);
      return;
    }
    this.agregarALaCuenta(producto, { cantidad: 1, nota: null });
  }

  private agregarALaCuenta(producto: Producto, datos: { cantidad: number; nota: string | null; opciones?: number[] }): void {
    this.ocupado.set(true);

    const actual = this.pedido();
    if (!actual && this.sinMesa) {
      this.ocupado.set(false);
      return;
    }
    const idPedido$: Observable<number> = actual
      ? of(actual.id)
      : this.api.abrir(this.mesaId).pipe(map((p) => p.id));

    idPedido$
      .pipe(switchMap((id) => this.api.agregar(id, { productoId: producto.id, ...datos })))
      .subscribe({
        next: (p) => this.listo(p),
        error: (e: HttpErrorResponse) => {
          this.fallo(e);
          this.recargarOpciones();
        },
      });
  }

  /** Lo que se marcó en la ventana: un plato nuevo, o el cambio de uno que aún no se envió. */
  protected alElegirOpciones(e: EleccionOpciones): void {
    this.limpiarMensajes();
    const item = e.item;
    if (item) {
      this.modificar((id) =>
        this.api.actualizar(id, item.id, { cantidad: item.cantidad, nota: item.nota, opciones: e.opciones }),
      );
    } else if (!this.ocupado()) {
      this.agregarALaCuenta(e.producto, { cantidad: e.cantidad, nota: e.nota, opciones: e.opciones });
    }
  }

  /** Si el plato de la cuenta se puede volver a configurar (todavía se vende y tiene opciones). */
  protected puedeCambiarOpciones(item: ItemPedido): boolean {
    return this.conOpciones().has(item.productoId);
  }

  protected cambiarOpciones(item: ItemPedido): void {
    const producto = this.productos().find((p) => p.id === item.productoId);
    if (producto && !this.ocupado()) {
      this.ventanaOpciones().abrir(producto, gruposDelPlato(this.grupos(), producto.id), item);
    }
  }

  protected nombresDeOpciones(item: ItemPedido): string {
    return item.opciones.map((o) => `+ ${o.nombre}`).join('  ');
  }

  /** Si algo se agotó o cambió mientras esta pantalla estaba abierta. */
  private recargarOpciones(): void {
    this.opcionesApi.listar().subscribe({ next: (g) => this.grupos.set(g), error: () => {} });
  }

  protected cambiarCantidad(item: ItemPedido, cambio: number): void {
    const nueva = item.cantidad + cambio;
    if (nueva < 1) {
      this.quitar(item);
      return;
    }
    this.modificar((id) => this.api.actualizar(id, item.id, { cantidad: nueva, nota: item.nota }));
  }

  protected quitar(item: ItemPedido): void {
    this.modificar((id) => this.api.quitar(id, item.id));
  }

  /** El mozo lleva un plato a la mesa. */
  protected servir(item: ItemPedido): void {
    this.modificar((id) => this.api.servir(id, item.id));
  }

  /** El mozo lleva todo lo que está listo de una vez. */
  protected servirListos(): void {
    this.modificar((id) => this.api.servirListos(id), 'Marcado como servido.');
  }

  protected enviar(): void {
    this.modificar((id) => this.api.enviar(id), 'Los productos nuevos se enviaron a cocina.');
  }

  /** Saca (o vuelve a sacar) la precuenta: la mesa queda "Por cobrar". */
  protected sacarPrecuenta(): void {
    const actual = this.pedido();
    if (!actual || this.ocupado()) {
      return;
    }
    this.limpiarMensajes();
    this.ocupado.set(true);
    this.api.precuenta(actual.id).subscribe({
      next: ({ pedido, documento }) => {
        this.listo(pedido);
        this.ventanaImpresiones().mostrarPrecuenta(documento);
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  protected verComandas(): void {
    const p = this.pedido();
    if (p) {
      this.ventanaImpresiones().verComandas(p.id, p.etiqueta);
    }
  }

  private modificar(peticion: (pedidoId: number) => Observable<Pedido>, mensajeOk = ''): void {
    const actual = this.pedido();
    if (!actual || this.ocupado()) {
      return;
    }
    this.limpiarMensajes();
    this.ocupado.set(true);

    peticion(actual.id).subscribe({
      next: (p) => this.listo(p, mensajeOk),
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  private listo(pedido: Pedido, mensajeOk = ''): void {
    this.pedido.set(pedido);
    this.aviso.set(mensajeOk);
    this.ocupado.set(false);
  }

  private fallo(e: HttpErrorResponse): void {
    this.ocupado.set(false);
    this.error.set(this.textoError(e, 'No se pudo completar la acción. Revisa tu conexión e inténtalo de nuevo.'));
  }

  private limpiarMensajes(): void {
    this.error.set('');
    this.aviso.set('');
  }

  private textoError(e: HttpErrorResponse, porDefecto: string): string {
    if (e.error?.mensaje) {
      return e.error.mensaje;
    }
    return e.status === 403 ? 'Tu rol no tiene permiso para hacer esto.' : porDefecto;
  }

  // ---------------------------------------------------------------------- notas

  protected abrirNota(item: ItemPedido): void {
    this.itemConNota.set(item);
    this.formNota.reset({ nota: item.nota ?? '' });
    this.dialogoNota().nativeElement.showModal();
  }

  protected guardarNota(): void {
    const item = this.itemConNota();
    if (!item) {
      return;
    }
    if (this.formNota.invalid) {
      this.formNota.markAllAsTouched();
      return;
    }

    const nota = this.formNota.getRawValue().nota.trim() || null;
    this.dialogoNota().nativeElement.close();
    this.modificar((id) => this.api.actualizar(id, item.id, { cantidad: item.cantidad, nota }));
  }

  protected cerrarNota(): void {
    this.dialogoNota().nativeElement.close();
  }

  // --------------------------------------------------------------------- cobro

  /** Botón "Cobrar": primero se confirma que la caja esté abierta y luego se abre la ventana de pago. */
  /** Si se llegó con el botón "Cobrar" del mapa (?cobrar=1), abre el cobro una sola vez. */
  private abrirCobroSiLoPidieron(): void {
    if (this.route.snapshot.queryParamMap.get('cobrar') !== '1' || this.cobroDelMapaAbierto) {
      return;
    }
    this.cobroDelMapaAbierto = true;
    // Se quita de la dirección: al recargar la página no vuelve a abrirse.
    void this.router.navigate([], { relativeTo: this.route, queryParams: {}, replaceUrl: true });
    setTimeout(() => this.cobrar());
  }

  protected cobrar(): void {
    if (!this.puedeCobrar() || this.ocupado() || this.pendientes() > 0 || this.subtotal() <= 0) {
      return;
    }
    this.limpiarMensajes();
    this.ocupado.set(true);

    this.cajaApi.estado().subscribe({
      next: (estado) => {
        this.ocupado.set(false);
        this.cajaCerrada.set(!estado.abierta);
        if (estado.abierta) {
          this.parte.set(null);
          this.prepararCobro();
        }
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  /** Botón "Cobrar por separado": con la caja abierta, se elige lo que paga una persona y luego se cobra eso. */
  protected cobrarPorSeparado(): void {
    const actual = this.pedido();
    if (!actual || !this.puedeCobrarPorSeparado() || this.ocupado()) {
      return;
    }
    this.limpiarMensajes();
    this.ocupado.set(true);

    this.cajaApi.estado().subscribe({
      next: (estado) => {
        this.ocupado.set(false);
        this.cajaCerrada.set(!estado.abierta);
        if (estado.abierta) {
          this.ventanaSeparado().abrir(actual);
        }
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  /** Ya se eligió lo que paga esta persona: se abre la ventana de cobro de siempre, con ese total. */
  protected alElegirParte(seleccion: SeleccionParte): void {
    this.parte.set(seleccion);
    this.prepararCobro();
  }

  /** Divide lo que se cobra en partes iguales: un pago por persona (cada una elige con qué paga). */
  protected dividirEnPartes(n: number): void {
    const maximo = Math.min(MAX_PERSONAS, centavos(this.totalCobro()));
    const personas = Math.min(Math.max(2, n), maximo);
    if (personas < 2) {
      return;
    }
    this.personas.set(personas);
    this.lineasPago.set(
      partesIguales(this.totalCobro(), personas).map((monto) => ({ metodo: 'EFECTIVO', monto: monto.toFixed(2) })),
    );
  }

  /** Vuelve a un solo pago por todo. */
  protected noDividir(): void {
    this.personas.set(0);
    this.lineasPago.set([{ metodo: 'EFECTIVO', monto: this.totalCobro().toFixed(2) }]);
  }

  /** Al cerrarse la ventana de cobro (se cobró o se canceló), se olvida la parte, la división y el canje. */
  protected alCerrarCobro(): void {
    this.parte.set(null);
    this.personas.set(0);
    this.clienteParte.set(null);
    this.usarPuntos.set(false);
    this.puntosTexto.set('');
  }

  // ------------------------------------------------------- cliente frecuente

  /** Poner (o cambiar) el cliente de la cuenta. */
  protected elegirClienteCuenta(): void {
    this.eligiendoPara.set('CUENTA');
    this.ventanaCliente().abrir('Cliente de la cuenta');
  }

  /** Desde la ventana de cobro: al cobrar toda la cuenta se cambia el de la cuenta; al cobrar una parte, el de la parte. */
  protected elegirClienteCobro(): void {
    this.eligiendoPara.set(this.parte() ? 'PARTE' : 'CUENTA');
    this.ventanaCliente().abrir(this.parte() ? 'Cliente que paga esta parte' : 'Cliente de la cuenta');
  }

  protected alElegirCliente(cliente: ClienteEnCuenta): void {
    this.reiniciarCanje();
    if (this.eligiendoPara() === 'PARTE') {
      this.clienteParte.set(cliente);
      return;
    }
    this.modificar((id) => this.api.asignarCliente(id, cliente.id), `Cliente: ${cliente.nombre}.`);
  }

  protected quitarClienteCuenta(): void {
    this.modificar((id) => this.api.quitarCliente(id), 'Se quitó el cliente de la cuenta.');
  }

  protected quitarClienteParte(): void {
    this.clienteParte.set(null);
    this.reiniciarCanje();
  }

  /** Usar puntos: por defecto, lo más que puede canjear. */
  protected alternarPuntos(): void {
    const usar = !this.usarPuntos();
    this.usarPuntos.set(usar);
    this.puntosTexto.set(usar ? String(this.maxPuntos()) : '');
    this.reiniciarPagos();
  }

  protected escribirPuntos(texto: string): void {
    this.puntosTexto.set(texto);
    this.reiniciarPagos();
  }

  private reiniciarCanje(): void {
    this.usarPuntos.set(false);
    this.puntosTexto.set('');
    this.reiniciarPagos();
  }

  /** Cambió lo que hay que pagar: los pagos vuelven a armarse con el total nuevo. */
  private reiniciarPagos(): void {
    if (this.personas() > 0) {
      this.dividirEnPartes(this.personas());
    } else {
      this.lineasPago.set(this.esCortesia() ? [] : [{ metodo: 'EFECTIVO', monto: this.totalCobro().toFixed(2) }]);
    }
  }

  private prepararCobro(): void {
    // Por defecto, toda la cuenta en efectivo; se puede cambiar el método o repartirla en varios. Una cortesía
    // (cuenta en 0) no lleva ningún pago. Sin canje de puntos al empezar.
    this.usarPuntos.set(false);
    this.puntosTexto.set('');
    this.lineasPago.set(this.esCortesia() ? [] : [{ metodo: 'EFECTIVO', monto: this.totalCobro().toFixed(2) }]);
    this.personas.set(0);
    // Si el cliente avisó con cuánto paga (delivery), ya va escrito para calcular el vuelto.
    this.efectivoRecibido.set(this.parte() ? '' : (this.pedido()?.entrega?.pagaCon?.toFixed(2) ?? ''));
    this.errorCobro.set('');
    this.modoPropina.set('NINGUNA');
    this.porcentajePropina.set(0);
    this.propinaTexto.set('');
    this.metodoPropina.set('EFECTIVO');
    this.ventanaComprobante().abrir();
    this.dialogoCobro().nativeElement.showModal();
  }

  /** Botones de propina: sin propina, un porcentaje del total u otro monto. */
  protected elegirPropina(modo: ModoPropina, porcentaje = 0): void {
    if (this.modoPropina() === 'NINGUNA' && modo !== 'NINGUNA') {
      // Lo normal es que la propina se pague con lo mismo que la cuenta.
      this.metodoPropina.set(this.lineasPago()[0]?.metodo ?? 'EFECTIVO');
    }
    this.modoPropina.set(modo);
    this.porcentajePropina.set(porcentaje);
  }

  protected escribirPropina(texto: string): void {
    this.propinaTexto.set(texto);
  }

  protected cambiarMetodoPropina(valor: string): void {
    const metodo = METODOS.find((m) => m.valor === valor)?.valor;
    if (metodo) {
      this.metodoPropina.set(metodo);
    }
  }

  protected cambiarMetodo(indice: number, valor: string): void {
    const metodo = METODOS.find((m) => m.valor === valor)?.valor;
    if (!metodo) {
      return;
    }
    this.lineasPago.update((lineas) => lineas.map((l, i) => (i === indice ? { ...l, metodo } : l)));
  }

  protected cambiarMonto(indice: number, texto: string): void {
    this.lineasPago.update((lineas) => lineas.map((l, i) => (i === indice ? { ...l, monto: texto } : l)));
  }

  /** El pago hecho con ese método: su posición y su monto, o null si no se usa. */
  protected pagoCon(metodo: MetodoPago): { indice: number; monto: string } | null {
    const indice = this.lineasPago().findIndex((l) => l.metodo === metodo);
    return indice < 0 ? null : { indice, monto: this.lineasPago()[indice].monto };
  }

  /**
   * Tocar una forma de pago. Si la cuenta ya está completa, se paga todo con esa; si falta algo (se bajó un monto),
   * esa completa la diferencia. Tocar una ya elegida, cuando hay varias, la quita.
   */
  protected tocarMetodo(metodo: MetodoPago): void {
    const lineas = this.lineasPago();
    const todo = this.totalCobro().toFixed(2);
    if (lineas.some((l) => l.metodo === metodo)) {
      const quedan = lineas.filter((l) => l.metodo !== metodo);
      if (quedan.length === 1) {
        this.lineasPago.set([{ metodo: quedan[0].metodo, monto: todo }]);
      } else if (quedan.length > 1) {
        this.lineasPago.set(quedan);
      }
      return;
    }
    const falta = this.faltante();
    const conMonto = lineas.filter((l) => aNumero(l.monto) > 0);
    this.lineasPago.set(
      falta > 0 && conMonto.length > 0 ? [...conMonto, { metodo, monto: falta.toFixed(2) }] : [{ metodo, monto: todo }],
    );
  }

  protected escribirRecibido(texto: string): void {
    this.efectivoRecibido.set(texto);
  }

  protected cancelarCobro(): void {
    this.dialogoCobro().nativeElement.close();
  }

  protected enviarCobro(evento: Event): void {
    evento.preventDefault();
    this.confirmarCobro();
  }

  private confirmarCobro(): void {
    const actual = this.pedido();
    if (!actual || this.cobrando() || !this.cobroValido()) {
      return;
    }

    // Si es boleta o factura y falta un dato, el mensaje sale junto al campo.
    const comprobante = this.ventanaComprobante().paraEnviar();
    if (!comprobante) {
      return;
    }
    const pagos = this.lineasPago().map((l) => ({ metodo: l.metodo, monto: aNumero(l.monto) }));
    const vuelto = this.vuelto();
    const propina = this.propina();
    const metodoPropina = propina > 0 ? this.metodoPropina() : null;
    const parte = this.parte();
    const extras = {
      propina,
      metodoPropina,
      clienteId: this.clienteCobro()?.id ?? null,
      puntosCanjear: this.puntosCanje() || 0,
      comprobante,
    };
    this.errorCobro.set('');
    this.cobrando.set(true);

    const cobro$ = parte
      ? this.cajaApi.cobrarParte(actual.id, parte.items, pagos, extras)
      : this.cajaApi.cobrar(actual.id, pagos, extras);
    cobro$.subscribe({
      next: (cobro) => {
        this.cobrando.set(false);
        this.dialogoCobro().nativeElement.close();
        this.errorImpresion.set('');
        this.ticket.set({
          pedidoId: cobro.pedidoId,
          ticket: cobro.ticket,
          total: cobro.total,
          mesa: this.titulo(), // La mesa, o "Delivery N.° 4".
          vuelto,
          propina: cobro.propina,
          metodoPropina,
          parte: parte !== null,
          comprobante: cobro.comprobante ?? null,
          cliente: cobro.cliente ?? null,
          puntosGanados: cobro.puntosGanados ?? 0,
          saldoPuntos: cobro.saldoPuntos ?? null,
        });
        this.ventaCobrada.set(null);
        this.dialogoTicket().nativeElement.showModal();
        this.cajaApi.ticket(cobro.pedidoId).subscribe({
          next: (datos) => this.ventaCobrada.set(datos),
          error: () => this.errorImpresion.set('No se pudo preparar el PDF. Lo encuentras en «Boletas y facturas».'),
        });
      },
      error: (e: HttpErrorResponse) => {
        this.cobrando.set(false);
        this.errorCobro.set(
          this.textoError(e, 'No se pudo cobrar la cuenta. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }

  /**
   * Botón "Imprimir ticket". Trae del servidor el ticket de la venta (con los datos del negocio) y abre la
   * impresión. El vuelto solo se conoce ahora, al cobrar, por eso se agrega aquí.
   */
  protected imprimir(): void {
    const t = this.ticket();
    if (!t || this.imprimiendo()) {
      return;
    }
    this.errorImpresion.set('');
    this.imprimiendo.set(true);

    this.cajaApi.ticket(t.pedidoId).subscribe({
      next: (datos) => {
        this.imprimiendo.set(false);
        imprimirTicket(datos, { vuelto: t.vuelto });
      },
      error: (e: HttpErrorResponse) => {
        this.imprimiendo.set(false);
        this.errorImpresion.set(
          this.textoError(e, 'No se pudo preparar el ticket. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }

  /** Botón "Listo" del ticket. Al cerrarse la ventana se vuelve al mapa de mesas. */
  protected cerrarTicket(): void {
    this.dialogoTicket().nativeElement.close();
  }

  protected terminarTicket(): void {
    const t = this.ticket();
    if (!t) {
      return;
    }
    this.ticket.set(null);
    // Al cobrar de verdad (no una cortesía), lluvia de billetes: aquí si queda algo en la mesa; si no, en el mapa.
    const cobro: CobroHecho | null =
      t.total > 0
        ? {
            mesaId: this.sinMesa ? null : this.mesaId,
            pedidoId: t.pedidoId,
            titulo: this.sinMesa ? `¡Cobrado! ${t.mesa}` : `¡Cobro en ${t.mesa}!`,
            detalle: `${soles(t.total)} recibido`,
          }
        : null;
    if (t.parte) {
      // Se cobró una parte: el resto sigue en la mesa.
      this.actualizar();
      this.aviso.set(`Se cobró la parte (ticket ${ticketNumero(t.ticket)}). El resto sigue en la cuenta.`);
      if (cobro) {
        lluviaDeBilletes(document.querySelector('section.cuenta'), cobro.titulo, cobro.detalle);
      }
    } else {
      void this.router.navigateByUrl(this.volverA, { state: { cobro } });
    }
  }

  // ------------------------------------------------- para llevar y delivery

  protected editarEntrega(): void {
    const p = this.pedido();
    if (p) {
      this.limpiarMensajes();
      this.ventanaEntrega().abrirEditar(p);
    }
  }

  protected alGuardarEntrega(pedido: Pedido): void {
    this.pedido.set(pedido);
    this.aviso.set('Se guardaron los datos de entrega.');
  }

  /** La nota que viaja con el pedido (sobre todo con el repartidor), aunque todavía no se haya cobrado. */
  protected imprimirNota(): void {
    const p = this.pedido();
    if (p) {
      imprimirNotaEntrega(p, this.auth.sesion()?.restaurante ?? '');
    }
  }

  // ---------------------------------------------------- mover y juntar mesas

  protected abrirMover(): void {
    const p = this.pedido();
    if (p) {
      this.limpiarMensajes();
      this.ventanaMesas().abrir('MOVER', p);
    }
  }

  protected abrirJuntar(): void {
    const p = this.pedido();
    if (p) {
      this.limpiarMensajes();
      this.ventanaMesas().abrir('JUNTAR', p);
    }
  }

  /** Se movió la cuenta o se juntaron mesas. Si la cuenta se fue a otra mesa, se pasa a la pantalla de esa mesa. */
  protected alCambiarMesa(cambio: CambioDeMesa): void {
    if (cambio.pedido.mesaId !== this.mesaId && !cambio.pedido.mesasUnidas.some((u) => u.id === this.mesaId)) {
      // Angular reutiliza esta pantalla si solo cambia el número de mesa: se pasa por el mapa para recargarla.
      void this.router
        .navigateByUrl('/mesas', { skipLocationChange: true })
        .then(() => this.router.navigate(['/mesas', cambio.pedido.mesaId], { state: { aviso: cambio.mensaje } }));
      return;
    }
    this.pedido.set(cambio.pedido);
    this.aviso.set(cambio.mensaje);
  }

  /** Separa una mesa unida: vuelve a quedar libre y lo pedido se queda en esta cuenta. */
  protected separarMesa(mesa: MesaUnida): void {
    const actual = this.pedido();
    if (!actual || this.ocupado()) {
      return;
    }
    this.limpiarMensajes();
    this.ocupado.set(true);
    this.api.separarMesa(actual.id, mesa.id).subscribe({
      next: (p) => {
        // Si esta pantalla era de la mesa que se separó, ahora esa mesa está libre.
        this.pedido.set(mesa.id === this.mesaId ? null : p);
        this.aviso.set(`La ${mesa.nombre} quedó libre. Lo pedido sigue en la cuenta de la ${p.mesa}.`);
        this.ocupado.set(false);
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  // ---------------------------------------------------------------- descuento

  protected abrirDescuentoItem(item: ItemPedido): void {
    this.prepararDescuento(
      {
        item,
        titulo: `Descuento a ${item.nombre}`,
        base: item.subtotal,
        tieneDescuento: item.descuentoTipo !== null,
      },
      item.descuentoTipo,
      item.descuentoValor,
      item.descuentoMotivo,
    );
  }

  protected abrirDescuentoCuenta(): void {
    const p = this.pedido();
    if (!p) {
      return;
    }
    this.prepararDescuento(
      {
        item: null,
        titulo: 'Descuento a toda la cuenta',
        base: (centavos(p.subtotal) - centavos(p.descuentoItems)) / 100,
        tieneDescuento: p.descuentoTipo !== null,
      },
      p.descuentoTipo,
      p.descuentoValor,
      p.descuentoMotivo,
    );
  }

  private prepararDescuento(
    objetivo: ObjetivoDescuento,
    tipo: TipoDescuento | null,
    valor: number | null,
    motivo: string | null,
  ): void {
    this.limpiarMensajes();
    this.objetivoDescuento.set(objetivo);
    this.tipoDescuento.set(tipo ?? 'PORCENTAJE');
    this.valorDescuento.set(valor !== null ? String(Number(valor.toFixed(2))) : '');
    this.motivoDescuento.set(motivo ?? '');
    this.intentoDescuento.set(false);
    this.dialogoDescuento().nativeElement.showModal();
  }

  protected elegirTipoDescuento(tipo: TipoDescuento): void {
    if (this.tipoDescuento() !== tipo) {
      this.tipoDescuento.set(tipo);
      this.valorDescuento.set('');
    }
  }

  protected usarPorcentaje(porcentaje: number): void {
    this.tipoDescuento.set('PORCENTAJE');
    this.valorDescuento.set(String(porcentaje));
  }

  protected escribirValorDescuento(texto: string): void {
    this.valorDescuento.set(texto);
  }

  protected escribirMotivoDescuento(texto: string): void {
    this.motivoDescuento.set(texto);
  }

  protected usarMotivoDescuento(texto: string): void {
    this.motivoDescuento.set(texto);
  }

  protected aplicarDescuento(evento: Event): void {
    evento.preventDefault();
    const objetivo = this.objetivoDescuento();
    this.intentoDescuento.set(true);
    if (!objetivo || this.errorDescuento() || this.errorMotivoDescuento()) {
      return;
    }

    const datos: DescuentoRequest = {
      tipo: this.tipoDescuento(),
      valor: aNumero(this.valorDescuento()),
      motivo: this.motivoDescuento().trim() || null,
    };
    const item = objetivo.item;
    this.dialogoDescuento().nativeElement.close();
    this.modificar(
      (id) => (item ? this.api.descuentoItem(id, item.id, datos) : this.api.descuentoCuenta(id, datos)),
      'Descuento aplicado.',
    );
  }

  protected quitarDescuento(): void {
    const objetivo = this.objetivoDescuento();
    if (!objetivo) {
      return;
    }
    const item = objetivo.item;
    this.dialogoDescuento().nativeElement.close();
    this.modificar(
      (id) => (item ? this.api.quitarDescuentoItem(id, item.id) : this.api.quitarDescuentoCuenta(id)),
      'Se quitó el descuento.',
    );
  }

  protected cerrarDescuento(): void {
    this.dialogoDescuento().nativeElement.close();
  }

  // ------------------------------------------------------------------- anular

  protected pedirAnularPedido(): void {
    this.confirmar({
      titulo: 'Anular la cuenta',
      mensaje: `Se anulará toda la cuenta de ${this.mesa()?.nombre ?? 'la mesa'} y la mesa quedará libre. Esto no se puede deshacer.`,
      boton: 'Sí, anular la cuenta',
      accion: () => {
        const actual = this.pedido();
        if (!actual) {
          return;
        }
        this.ocupado.set(true);
        this.api.anular(actual.id).subscribe({
          next: () => void this.router.navigateByUrl(this.volverA),
          error: (e: HttpErrorResponse) => this.fallo(e),
        });
      },
    });
  }

  protected pedirAnularItem(item: ItemPedido): void {
    this.confirmar({
      titulo: 'Anular producto',
      mensaje: `"${item.nombre}" ya estaba en cocina. Se quitará de la cuenta y no se cobrará.`,
      boton: 'Sí, anular el producto',
      accion: () => this.modificar((id) => this.api.anularItem(id, item.id), 'El producto se anuló.'),
    });
  }

  private confirmar(confirmacion: Confirmacion): void {
    this.confirmacion.set(confirmacion);
    this.dialogoConfirmar().nativeElement.showModal();
  }

  protected cancelarConfirmacion(): void {
    this.dialogoConfirmar().nativeElement.close();
  }

  protected aceptarConfirmacion(): void {
    const confirmacion = this.confirmacion();
    this.dialogoConfirmar().nativeElement.close();
    this.limpiarMensajes();
    confirmacion?.accion();
  }
}
