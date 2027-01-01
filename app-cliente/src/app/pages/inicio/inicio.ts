import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable, catchError, forkJoin, of } from 'rxjs';

import { AuthService } from '../../core/auth.service';
import { CajaApi, EstadoCaja } from '../../core/caja.api';
import { Cocina, CocinaApi } from '../../core/cocina.api';
import { ComprasApi, CompraResumen, ListaCompras } from '../../core/compras.api';
import { EnVivo } from '../../core/en-vivo.service';
import { hora, soles, textoTiempo } from '../../core/formato';
import { InformeCuentas, InformeVentas, InformesApi } from '../../core/informes.api';
import { CocinaHoy, InicioApi } from '../../core/inicio.api';
import { CostoInsumo, Insumo, InventarioApi } from '../../core/inventario.api';
import { Mesa, MesasApi } from '../../core/mesas.api';
import { PedidoLlevar, PedidoResumen, PedidosApi } from '../../core/pedidos.api';
import { fechaCorta, hoyLima, sumarDias } from '../../core/periodo';
import { calcularResumen } from '../../core/ventas';

/** Cada cuánto se vuelve a pedir todo, por si se corta la conexión en vivo. */
const REFRESCO_MS = 30000;
const CANALES: { canal: string; nombre: string }[] = [
  { canal: 'MESA', nombre: 'Mesas' },
  { canal: 'PARA_LLEVAR', nombre: 'Para llevar' },
  { canal: 'DELIVERY', nombre: 'Delivery' },
];

/** Algo que está esperando a alguien: una mesa con precuenta, platos listos o un pedido para entregar. */
interface Pendiente {
  clave: string;
  etiqueta: 'Precuenta' | 'Listo';
  titulo: string;
  detalle: string;
  total: number;
  boton: string;
  ruta: (string | number)[];
  cobrar: boolean;
}

interface Datos {
  ventasHoy: InformeVentas | null;
  ventasAyer: InformeVentas | null;
  cuentasHoy: InformeCuentas | null;
  abiertos: PedidoResumen[] | null;
  llevar: PedidoLlevar[] | null;
  mesas: Mesa[] | null;
  caja: EstadoCaja | null;
  insumos: Insumo[] | null;
  costos: CostoInsumo[] | null;
  compras: ListaCompras | null;
  cocina: Cocina | null;
  cocinaHoy: CocinaHoy | null;
}

const VACIO: Datos = {
  ventasHoy: null,
  ventasAyer: null,
  cuentasHoy: null,
  abiertos: null,
  llevar: null,
  mesas: null,
  caja: null,
  insumos: null,
  costos: null,
  compras: null,
  cocina: null,
  cocinaHoy: null,
};

/**
 * Inicio: cómo va el día. Cada rol ve lo suyo (los montos de ventas y compras son del administrador; la caja, también
 * del cajero). Todo se actualiza solo.
 */
@Component({
  selector: 'app-inicio',
  imports: [RouterLink],
  templateUrl: './inicio.html',
  styleUrl: './inicio.css',
})
export class Inicio implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly informes = inject(InformesApi);
  private readonly pedidos = inject(PedidosApi);
  private readonly mesasApi = inject(MesasApi);
  private readonly cajaApi = inject(CajaApi);
  private readonly inventario = inject(InventarioApi);
  private readonly comprasApi = inject(ComprasApi);
  private readonly cocinaApi = inject(CocinaApi);
  private readonly inicioApi = inject(InicioApi);
  private readonly enVivo = inject(EnVivo);
  private readonly destruccion = inject(DestroyRef);

  protected readonly soles = soles;
  protected readonly hora = hora;

  private readonly rol = computed(() => this.auth.sesion()?.rol ?? '');
  protected readonly esAdmin = computed(() => this.rol() === 'ADMIN');
  /** Quien atiende mesas y pedidos. */
  protected readonly atiende = computed(() => ['ADMIN', 'CAJERO', 'MOZO'].includes(this.rol()));
  protected readonly veCaja = computed(() => ['ADMIN', 'CAJERO'].includes(this.rol()));
  protected readonly veInventario = computed(() => ['ADMIN', 'CAJERO', 'COCINA'].includes(this.rol()));
  protected readonly esCocina = computed(() => this.rol() === 'COCINA');

  private readonly datos = signal<Datos>(VACIO);
  protected readonly cargando = signal(true);
  private readonly ahora = signal(Date.now());

  ngOnInit(): void {
    this.cargar();
    this.enVivo.alCambiar(['PEDIDOS', 'CAJA', 'COCINA'], this.destruccion, () => this.cargar());
    const reloj = setInterval(() => this.cargar(), REFRESCO_MS);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  /** Cada parte se pide por separado: si una falla, las demás se ven igual. */
  protected cargar(): void {
    const hoy = hoyLima();
    const ayer = sumarDias(hoy, -1);
    const si = <T>(puede: boolean, pedir: () => Observable<T>): Observable<T | null> =>
      puede ? pedir().pipe(catchError(() => of(null))) : of(null);

    forkJoin({
      ventasHoy: si(this.esAdmin(), () => this.informes.ventas(hoy, hoy)),
      ventasAyer: si(this.esAdmin(), () => this.informes.ventas(ayer, ayer)),
      cuentasHoy: si(this.esAdmin(), () => this.informes.cuentas(hoy, hoy)),
      abiertos: si(this.atiende(), () => this.pedidos.abiertos()),
      llevar: si(this.atiende(), () => this.pedidos.sinMesa()),
      mesas: si(this.atiende(), () => this.mesasApi.mesas()),
      caja: si(this.veCaja(), () => this.cajaApi.estado()),
      insumos: si(this.veInventario(), () => this.inventario.insumos()),
      costos: si(this.esAdmin(), () => this.inventario.costos()),
      compras: si(this.esAdmin(), () => this.comprasApi.compras({ estado: 'CON_SALDO' })),
      cocina: si(this.esCocina(), () => this.cocinaApi.estado()),
      cocinaHoy: si(true, () => this.inicioApi.cocinaHoy()),
    }).subscribe((datos) => {
      this.datos.set(datos);
      this.ahora.set(Date.now());
      this.cargando.set(false);
    });
  }

  // ------------------------------------------------------------------ cabecera

  protected readonly turno = computed(() => this.datos().caja?.resumen?.turno ?? null);
  protected readonly cajaCerrada = computed(() => this.datos().caja?.abierta === false);

  // ------------------------------------------------------------------ tarjetas

  protected readonly ventas = computed(() => {
    const hoy = this.datos().ventasHoy;
    if (!hoy) {
      return null;
    }
    const ayer = this.datos().ventasAyer?.total ?? 0;
    return {
      total: hoy.total,
      tickets: hoy.ventas,
      promedio: hoy.ticketPromedio,
      cambio: ayer > 0 ? Math.round(((hoy.total - ayer) / ayer) * 100) : null,
    };
  });

  private readonly resumen = computed(() => calcularResumen(this.datos().abiertos ?? [], this.datos().llevar ?? [], []));

  protected readonly mesas = computed(() => {
    const { abiertos, mesas } = this.datos();
    if (!abiertos || !mesas) {
      return null;
    }
    const r = this.resumen();
    return {
      ocupadas: r.mesasOcupadas,
      total: mesas.filter((m) => m.activo).length,
      precuentas: abiertos.filter((p) => p.precuentaEn !== null).length,
      enCuentas: r.enCuentasMesa,
    };
  });

  /** Como en el tablero: "Cocina terminó" es todo enviado y preparado, aunque nadie lo marcó listo todavía. */
  private readonly cocinaTermino = (p: PedidoLlevar): boolean =>
    p.entrega.etapa === 'EN_PREPARACION' && p.productos > 0 && p.pendientes === 0 && p.enCocina === 0;

  protected readonly llevar = computed(() => {
    const lista = this.datos().llevar;
    if (!lista) {
      return null;
    }
    const r = this.resumen().llevar;
    const terminados = lista.filter(this.cocinaTermino).length;
    return { activos: r.activos, listos: r.listos + terminados, preparacion: r.preparacion - terminados };
  });
  protected readonly minutosCocina = computed(() => this.datos().cocinaHoy?.minutos ?? null);

  protected readonly caja = computed(() => {
    const r = this.datos().caja?.resumen;
    if (!r) {
      return null;
    }
    const efectivo = r.porMetodo.find((m) => m.metodo === 'EFECTIVO')?.monto ?? 0;
    return { total: r.totalVentas, efectivo, otros: r.porMetodo.reduce((s, m) => s + m.monto, 0) - efectivo };
  });

  /** Para la cocina: lo que falta preparar y lo que ya está listo. */
  protected readonly cocina = computed(() => {
    const c = this.datos().cocina;
    if (!c) {
      return null;
    }
    const porPreparar = c.pendientes.reduce((s, t) => s + t.items.reduce((n, i) => n + i.cantidad, 0), 0);
    return {
      porPreparar,
      tickets: c.pendientes.length,
      listos: c.listos.reduce((s, i) => s + i.cantidad, 0),
    };
  });

  // ------------------------------------------------------------------ por cobrar o entregar

  protected readonly pendientes = computed<Pendiente[]>(() => {
    const { abiertos, llevar, mesas } = this.datos();
    const ahora = this.ahora();
    const nombres = new Map((mesas ?? []).map((m) => [m.id, `${m.nombre} · ${m.salon}`]));
    const platos = (n: number) => (n === 1 ? '1 producto' : `${n} productos`);
    const puedeCobrar = this.veCaja();
    const hace = (iso: string) => {
      const t = textoTiempo(iso, ahora);
      return t === 'recién abierta' ? 'hace un momento' : t;
    };

    const precuentas: Pendiente[] = (abiertos ?? [])
      .filter((p) => p.precuentaEn !== null)
      .sort((a, b) => a.precuentaEn!.localeCompare(b.precuentaEn!))
      .map((p) => ({
        clave: `pre-${p.id}`,
        etiqueta: 'Precuenta',
        titulo: nombres.get(p.mesaId) ?? 'Mesa',
        detalle: `${hace(p.precuentaEn!)} · ${platos(p.productos)}`,
        total: p.total,
        boton: puedeCobrar ? 'Cobrar' : 'Ver',
        ruta: ['/mesas', p.mesaId],
        cobrar: puedeCobrar,
      }));
    const porServir: Pendiente[] = (abiertos ?? [])
      .filter((p) => p.listos > 0 && p.precuentaEn === null)
      .map((p) => ({
        clave: `servir-${p.id}`,
        etiqueta: 'Listo',
        titulo: nombres.get(p.mesaId) ?? 'Mesa',
        detalle: p.listos === 1 ? '1 plato para servir' : `${p.listos} platos para servir`,
        total: p.total,
        boton: 'Servir',
        ruta: ['/mesas', p.mesaId],
        cobrar: false,
      }));
    const paraEntregar: Pendiente[] = (llevar ?? [])
      .filter((p) => p.entrega.etapa === 'LISTO' || this.cocinaTermino(p))
      .map((p) => ({
        clave: `llevar-${p.id}`,
        etiqueta: 'Listo',
        titulo: `${p.etiqueta} · ${p.entrega.contactoNombre}`,
        detalle: `${this.cocinaTermino(p) ? 'Cocina terminó' : platos(p.productos)} · ${p.estado === 'PAGADO' ? 'ya pagado' : 'por cobrar'}`,
        total: p.total,
        boton: 'Ver',
        ruta: ['/llevar'],
        cobrar: false,
      }));
    return [...precuentas, ...porServir, ...paraEntregar].slice(0, 7);
  });

  // ------------------------------------------------------------------ ventas por canal y más vendidos

  protected readonly canales = computed(() => {
    const canales = this.datos().cuentasHoy?.canales ?? [];
    return CANALES.map((c) => {
      const dato = canales.find((x) => x.canal === c.canal);
      return { ...c, total: dato?.total ?? 0, parte: Math.round(dato?.parte ?? 0) };
    });
  });

  protected readonly hayVentas = computed(() => (this.datos().ventasHoy?.total ?? 0) > 0);

  protected readonly masVendidos = computed(() =>
    [...(this.datos().ventasHoy?.productos ?? [])].sort((a, b) => b.cantidad - a.cantidad).slice(0, 5),
  );

  // ------------------------------------------------------------------ inventario y compras

  protected readonly inventarioResumen = computed(() => {
    const { insumos, costos } = this.datos();
    if (!insumos) {
      return null;
    }
    const activos = insumos.filter((i) => i.activo);
    const porInsumo = new Map((costos ?? []).map((c) => [c.insumoId, c.costoUnitario]));
    return {
      agotados: activos.filter((i) => i.estado === 'AGOTADO').length,
      bajos: activos.filter((i) => i.estado === 'BAJO').length,
      sinCosto: costos ? activos.filter((i) => !porInsumo.has(i.id)).length : null,
      valorizado: costos ? activos.reduce((s, i) => s + (porInsumo.get(i.id) ?? 0) * i.stockActual, 0) : null,
    };
  });

  protected readonly compras = computed(() => {
    const lista = this.datos().compras;
    if (!lista) {
      return null;
    }
    const conSaldo = lista.compras.filter((c) => c.saldo > 0);
    const dias = (c: CompraResumen) => c.diasParaVencer ?? Number.MAX_SAFE_INTEGER;
    const semana = conSaldo.filter((c) => dias(c) <= 7);
    return {
      estaSemana: semana.reduce((s, c) => s + c.saldo, 0),
      pendientes: semana.length,
      enTotal: lista.porPagar,
      lista: [...conSaldo].sort((a, b) => dias(a) - dias(b)).slice(0, 3),
    };
  });

  protected vencimiento(c: CompraResumen): string {
    const d = c.diasParaVencer;
    if (d === null || c.venceEn === null) {
      return 'Sin fecha de pago';
    }
    if (d < 0) {
      return d === -1 ? 'Venció ayer' : `Venció hace ${-d} días`;
    }
    return d === 0 ? 'Vence hoy' : d === 1 ? 'Vence mañana' : `Vence el ${fechaCorta(c.venceEn)}`;
  }
}
