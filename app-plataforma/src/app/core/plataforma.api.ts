import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

export interface RestauranteResumen {
  id: number;
  nombre: string;
  subdominio: string;
  estado: string;
  planId: number;
  plan: string;
  /** Fecha en formato 2026-12-14. */
  venceEn: string;
  diasRestantes: number;
  usuariosActivos: number;
  maxUsuarios: number;
  /** Mejora 12: la sucursal principal, si este restaurante es una sucursal. */
  sucursalDe: number | null;
  sucursalDeNombre: string | null;
  /** Cuántas sucursales tiene (si es una principal). */
  sucursales: number;
  /** De sus "Datos del negocio"; pueden faltar. */
  ruc: string | null;
  razonSocial: string | null;
  /** El precio al mes de su plan. */
  precioMensual: number;
  /** El WhatsApp del dueño ("51987654321"), o null. */
  whatsapp: string | null;
}

/** Un pago de suscripción. Las fechas de vencimiento como "2027-01-10"; las horas en UTC. */
export interface PagoConsola {
  id: number;
  creadoEn: string;
  planId: number;
  plan: string;
  meses: number;
  monto: number;
  metodo: string;
  referencia: string | null;
  registradoPor: string;
  venceAntes: string;
  venceDespues: string;
  /** Lo registró alguien de YUZU a mano (no salió de Culqi). */
  manual: boolean;
  /** Es el último pago válido y es manual. */
  corregible: boolean;
  anuladoEn: string | null;
  anuladoPor: string | null;
  motivoAnulacion: string | null;
  corregidoEn: string | null;
  corregidoPor: string | null;
}

export interface CambioConsola {
  creadoEn: string;
  hechoPor: string;
  detalle: string;
}

export interface HistorialPagos {
  pagos: PagoConsola[];
  cambios: CambioConsola[];
}

/** Cómo debió registrarse un pago manual. */
export interface DatosPago {
  planId: number;
  meses: number;
  metodo: string;
  referencia: string | null;
  monto: number;
}

/** Lo que se copió de la carta de la principal al crear una sucursal; aviso: lo que no se copió, o null. */
export interface CopiaCarta {
  desde: string;
  categorias: number;
  productos: number;
  fotos: number;
  insumos: number;
  recetas: number;
  gruposDeOpciones: number;
  aviso: string | null;
}

/** El restaurante o sucursal recién creado y, en una sucursal, la copia de la carta y quiénes ya pueden entrar. */
export interface RestauranteCreado {
  restaurante: RestauranteResumen;
  copia: CopiaCarta | null;
  duenos: string[];
}

export interface PlanInfo {
  id: number;
  codigo: string;
  nombre: string;
  precioMensual: number;
  maxUsuarios: number;
  maxProductos: number;
  maxMesas: number;
  maxInsumos: number;
  /** false = "ya no se vende": no se ofrece a restaurantes nuevos ni al cambiar de plan. */
  activo: boolean;
  /** Cuántos restaurantes lo usan y cuántos de ellos pagan con cobro automático. */
  restaurantes: number;
  cobrosAutomaticos: number;
  /** Cobros automáticos que siguen con un precio que ya no es el del plan (Culqi no los canceló): reintentar. */
  cobrosPorCancelar: number;
  /** El último cambio desde la consola: cuándo (ISO, UTC) y quién. */
  actualizadoEn: string | null;
  actualizadoPor: string | null;
}

/** Lo que se escribe al crear o cambiar un plan. */
export interface PlanDatos {
  nombre: string;
  precioMensual: number;
  maxUsuarios: number;
  maxProductos: number;
  maxMesas: number;
  maxInsumos: number;
  activo: boolean;
}

/** Qué pasaría al guardar los cambios de un plan (para avisar antes). */
export interface ImpactoPlan {
  restaurantes: number;
  cambiaPrecio: boolean;
  precioAnterior: number;
  precioNuevo: number;
  /** Restaurantes a los que se les cancelará el cobro automático. */
  cobrosACancelar: string[];
  /** Restaurantes que ya tienen más de lo que permiten los límites nuevos. */
  excesos: { restauranteId: number; restaurante: string; detalles: string[] }[];
  dejaDeVenderse: boolean;
}

export interface ResultadoPlan {
  plan: PlanInfo;
  cobrosCancelados: number;
  /** Restaurantes a los que Culqi no les canceló el cobro automático (se puede reintentar). */
  cobrosNoCancelados: string[];
}

export interface ResultadoVencimientos {
  aGracia: number;
  suspendidos: number;
  /** A cuántos restaurantes se les avisó por correo que su plan vence pronto (sin cambiar de estado). */
  avisados: number;
}

export interface RestauranteCrear {
  nombre: string;
  subdominio: string;
  planId: number;
  diasDePrueba: number;
  /** Obligatorios en un restaurante nuevo; en una sucursal, opcionales (los tres o ninguno). */
  adminUsuario: string | null;
  adminNombre: string | null;
  adminClave: string | null;
  /** Mejora 12: de qué restaurante es sucursal (null = restaurante independiente). */
  sucursalDe: number | null;
  /** Copiar la carta de la principal (categorías, productos, fotos, insumos sin stock y recetas). */
  copiarCarta: boolean;
  /** Opcional: sirve para buscarlo en la consola. */
  ruc: string | null;
  /** Opcional: el WhatsApp del dueño. */
  whatsapp: string | null;
}

/** Con esto se abre la página del cliente con una sesión de soporte (el código sirve una sola vez). */
export interface CodigoSoporte {
  subdominio: string;
  codigo: string;
}

/** Una línea del historial de soporte. */
export interface AccesoSoporte {
  id: number;
  restaurante: string;
  subdominio: string;
  administrador: string;
  /** Fecha y hora en UTC. */
  entradoEn: string;
}

/** Un administrador de un restaurante, para ayudarlo si perdió el celular con la verificación en dos pasos. */
export interface AdministradorRestaurante {
  id: number;
  usuario: string;
  nombre: string;
  email: string | null;
  activo: boolean;
  dosFactores: boolean;
  codigosRestantes: number;
  /** Si está bloqueado por intentos fallidos: hasta cuándo (ISO, UTC). */
  bloqueadoHasta: string | null;
  /** Si ya se le quitó el 2FA desde la consola: cuándo (ISO, UTC) y quién. */
  dosFactoresQuitadoEn: string | null;
  dosFactoresQuitadoPor: string | null;
  /** Si confirmó su correo con el código: solo así puede recuperar su contraseña solo ("¿Olvidaste tu contraseña?"). */
  emailConfirmado: boolean;
}

/** Métricas del negocio YUZU (Mejora 11). Los montos en soles; los meses como "2026-12" (hora de Lima). */
export interface Metricas {
  generadoEn: string;
  resumen: ResumenMetricas;
  meses: MetricaMes[];
  porPlan: MetricaPlan[];
  porCanal: MetricaCanal[];
  bajasRecientes: BajaReciente[];
  vencenPronto: VencimientoProximo[];
}

export interface ResumenMetricas {
  restaurantes: number;
  activos: number;
  enGracia: number;
  suspendidos: number;
  /** Activos o en gracia que todavía no pagaron nunca. */
  enPrueba: number;
  clientesQuePagan: number;
  /** Lo que suman al mes los planes de los restaurantes activos o en gracia que ya pagaron alguna vez. */
  ingresoMensualRecurrente: number;
  cobrosAutomaticos: number;
  ingresosMes: number;
  ingresosMesAnterior: number;
  /** % contra el mes anterior; null si el mes anterior no hubo ingresos. */
  variacionIngresos: number | null;
  altasMes: number;
  bajasMes: number;
  recuperadosMes: number;
  tasaBajasMes: number | null;
  vencenPronto: number;
  porCobrarPronto: number;
}

export interface MetricaMes {
  mes: string;
  ingresos: number;
  pagos: number;
  altas: number;
  bajas: number;
  recuperados: number;
  activosAlCierre: number;
  /** Bajas del mes entre los activos al empezarlo (%); null si no había activos. */
  tasaBajas: number | null;
}

export interface MetricaPlan {
  id: number;
  nombre: string;
  precioMensual: number;
  aLaVenta: boolean;
  restaurantesActivos: number;
  clientesQuePagan: number;
  ingresoMensualRecurrente: number;
  ingresosPeriodo: number;
}

export interface MetricaCanal {
  /** AUTOMATICO (cobro automático de Culqi), TARJETA, YAPE, EFECTIVO, TRANSFERENCIA, PLIN u OTRO. */
  canal: string;
  monto: number;
  pagos: number;
}

export interface BajaReciente {
  restauranteId: number;
  restaurante: string;
  plan: string;
  fecha: string;
  detalle: string | null;
  /** De antes de que se guardara el historial: la fecha es aproximada. */
  aproximada: boolean;
  recuperado: boolean;
  estadoActual: string;
}

export interface VencimientoProximo {
  restauranteId: number;
  restaurante: string;
  plan: string;
  venceEn: string;
  dias: number;
  estado: string;
  cobroAutomatico: boolean;
  monto: number;
}

@Injectable({ providedIn: 'root' })
export class PlataformaApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/plataforma`;

  /** Métricas de los últimos `meses` meses (contando el actual). */
  metricas(meses: number): Observable<Metricas> {
    return this.http.get<Metricas>(`${this.url}/metricas`, { params: { meses } });
  }

  planes(): Observable<PlanInfo[]> {
    return this.http.get<PlanInfo[]>(`${this.url}/planes`);
  }

  prepararSoporte(restauranteId: number): Observable<CodigoSoporte> {
    return this.http.post<CodigoSoporte>(`${this.url}/restaurantes/${restauranteId}/soporte`, {});
  }

  accesosSoporte(): Observable<AccesoSoporte[]> {
    return this.http.get<AccesoSoporte[]>(`${this.url}/soporte/accesos`);
  }

  restaurantes(): Observable<RestauranteResumen[]> {
    return this.http.get<RestauranteResumen[]>(`${this.url}/restaurantes`);
  }

  crear(datos: RestauranteCrear): Observable<RestauranteCreado> {
    return this.http.post<RestauranteCreado>(`${this.url}/restaurantes`, datos);
  }

  cambiarPlan(id: number, planId: number): Observable<RestauranteResumen> {
    return this.http.put<RestauranteResumen>(`${this.url}/restaurantes/${id}/plan`, { planId });
  }

  suspender(id: number): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes/${id}/suspender`, {});
  }

  reactivar(id: number): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes/${id}/reactivar`, {});
  }

  /** Registra un pago hecho fuera del sistema; si paga otro plan, se le cambia en el mismo paso. */
  renovar(id: number, datos: DatosPago): Observable<RestauranteResumen> {
    return this.http.post<RestauranteResumen>(`${this.url}/restaurantes/${id}/renovar`, datos);
  }

  pagos(restauranteId: number): Observable<HistorialPagos> {
    return this.http.get<HistorialPagos>(`${this.url}/restaurantes/${restauranteId}/pagos`);
  }

  corregirPago(pagoId: number, datos: DatosPago): Observable<void> {
    return this.http.put<void>(`${this.url}/pagos/${pagoId}`, datos);
  }

  anularPago(pagoId: number, motivo: string): Observable<void> {
    return this.http.post<void>(`${this.url}/pagos/${pagoId}/anular`, { motivo });
  }

  editarRestaurante(id: number, datos: { nombre: string; ruc: string | null; whatsapp: string | null }): Observable<void> {
    return this.http.put<void>(`${this.url}/restaurantes/${id}`, datos);
  }

  ajustarVencimiento(id: number, fecha: string, motivo: string): Observable<void> {
    return this.http.put<void>(`${this.url}/restaurantes/${id}/vencimiento`, { fecha, motivo });
  }

  crearPlan(datos: PlanDatos): Observable<PlanInfo> {
    return this.http.post<PlanInfo>(`${this.url}/planes`, datos);
  }

  /** No cambia nada: dice qué pasaría al guardar. */
  impactoPlan(id: number, datos: PlanDatos): Observable<ImpactoPlan> {
    return this.http.post<ImpactoPlan>(`${this.url}/planes/${id}/impacto`, datos);
  }

  actualizarPlan(id: number, datos: PlanDatos): Observable<ResultadoPlan> {
    return this.http.put<ResultadoPlan>(`${this.url}/planes/${id}`, datos);
  }

  /** Reintenta cancelar en Culqi los cobros automáticos que quedaron con el precio anterior. */
  cancelarCobrosPlan(id: number): Observable<ResultadoPlan> {
    return this.http.post<ResultadoPlan>(`${this.url}/planes/${id}/cancelar-cobros`, {});
  }

  administradores(restauranteId: number): Observable<AdministradorRestaurante[]> {
    return this.http.get<AdministradorRestaurante[]>(`${this.url}/restaurantes/${restauranteId}/administradores`);
  }

  /** Le quita la verificación en dos pasos (y lo desbloquea si estaba bloqueado por intentos fallidos). */
  quitarDosFactores(restauranteId: number, usuarioId: number): Observable<AdministradorRestaurante> {
    return this.http.post<AdministradorRestaurante>(
      `${this.url}/restaurantes/${restauranteId}/administradores/${usuarioId}/quitar-2fa`,
      {},
    );
  }

  revisarVencimientos(): Observable<ResultadoVencimientos> {
    return this.http.post<ResultadoVencimientos>(`${this.url}/vencimientos/procesar`, {});
  }
}
