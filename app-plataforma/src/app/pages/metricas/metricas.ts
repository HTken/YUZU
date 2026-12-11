import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';

import { etiquetaEstado, fechaHoraLima, textoVencimiento } from '../../core/formato';
import {
  csvMetricas,
  descargarCsv,
  mesConAnio,
  mesLargo,
  numero,
  porcentaje,
  soles,
  solesRedondo,
  textoCanal,
} from '../../core/metricas';
import { Metricas as DatosMetricas, PlataformaApi } from '../../core/plataforma.api';
import { GraficoColumnas, SerieMeses } from './grafico-columnas';
import { GraficoLinea } from './grafico-linea';

/** Colores de los gráficos (paleta revisada para daltonismo y contraste): ingresos, altas y activos, bajas. */
const VERDE = '#008a17';
const AZUL = '#257de0';
const ROJO = '#ec4647';

/** "2026-12" → "2026-11". */
function mesAnterior(mes: string): string {
  const [a, m] = mes.split('-').map(Number);
  return m === 1 ? `${a - 1}-12` : `${a}-${String(m - 1).padStart(2, '0')}`;
}

/** "11/12/2026" en hora de Lima (sin la hora). */
function fechaLima(iso: string): string {
  return new Date(iso).toLocaleDateString('es-PE', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'America/Lima',
  });
}

/** "11/12/2026" a partir de "2026-12-11". */
function fechaCorta(iso: string): string {
  const [a, m, d] = iso.split('-');
  return `${d}/${m}/${a}`;
}

/** Métricas del negocio YUZU: ingresos, restaurantes activos, altas y bajas (Mejora 11). */
@Component({
  selector: 'app-metricas',
  imports: [GraficoColumnas, GraficoLinea],
  templateUrl: './metricas.html',
  styleUrls: ['../restaurantes/restaurantes.css', './metricas.css', './metricas-celular.css'],
})
export class Metricas implements OnInit {
  private readonly api = inject(PlataformaApi);

  protected readonly periodos = [6, 12, 24];
  protected readonly colores = { verde: VERDE, azul: AZUL, rojo: ROJO };
  protected readonly soles = soles;
  protected readonly solesRedondo = solesRedondo;
  protected readonly numero = numero;
  protected readonly porcentaje = porcentaje;
  protected readonly textoCanal = textoCanal;
  protected readonly etiquetaEstado = etiquetaEstado;
  protected readonly textoVencimiento = textoVencimiento;
  protected readonly fechaHoraLima = fechaHoraLima;
  protected readonly fechaLima = fechaLima;
  protected readonly fechaCorta = fechaCorta;
  protected readonly mesConAnio = mesConAnio;

  protected readonly meses = signal(12);
  protected readonly datos = signal<DatosMetricas | null>(null);
  protected readonly cargando = signal(true);
  protected readonly error = signal('');
  private pedido = 0;

  /** Los nombres de este mes y del anterior ("diciembre", "noviembre"). */
  protected readonly nombres = computed(() => {
    const m = this.datos();
    const actual = m && m.meses.length > 0 ? m.meses[m.meses.length - 1].mes : null;
    return {
      actual: actual ? mesLargo(actual) : '',
      anterior: actual ? mesLargo(mesAnterior(actual)) : '',
    };
  });

  protected readonly series = computed(() => {
    const m = this.datos();
    const lista = m?.meses ?? [];
    const meses = lista.map((x) => x.mes);
    const ingresos: SerieMeses = { nombre: 'ingresos', valores: lista.map((x) => x.ingresos), color: VERDE };
    const altas: SerieMeses = { nombre: 'altas', nombreUno: 'alta', valores: lista.map((x) => x.altas), color: AZUL };
    const bajas: SerieMeses = { nombre: 'bajas', nombreUno: 'baja', valores: lista.map((x) => x.bajas), color: ROJO };
    const activos: SerieMeses = {
      nombre: 'con servicio al cierre',
      valores: lista.map((x) => x.activosAlCierre),
      color: AZUL,
    };
    const detalleIngresos = (i: number) => [lista[i].pagos === 1 ? '1 pago' : `${lista[i].pagos} pagos`];
    const detalleAltas = (i: number) => {
      const x = lista[i];
      const extra: string[] = [];
      if (x.recuperados > 0) {
        extra.push(x.recuperados === 1 ? '1 recuperado' : `${x.recuperados} recuperados`);
      }
      if (x.tasaBajas !== null) {
        extra.push(`Tasa de bajas: ${porcentaje(x.tasaBajas)}`);
      }
      return extra;
    };
    const detalleActivos = (i: number) => {
      const x = lista[i];
      const n = (k: number, uno: string, varios: string) => `${k} ${k === 1 ? uno : varios}`;
      const partes = [n(x.altas, 'alta', 'altas'), n(x.bajas, 'baja', 'bajas')];
      if (x.recuperados > 0) {
        partes.push(n(x.recuperados, 'recuperado', 'recuperados'));
      }
      return [partes.join(' · ')];
    };
    return { meses, ingresos, altas, bajas, activos, detalleIngresos, detalleAltas, detalleActivos };
  });

  /** Formas de pago de mayor a menor, con el ancho de su barra (la mayor llena el espacio). */
  protected readonly canales = computed(() => {
    const lista = this.datos()?.porCanal ?? [];
    const mayor = Math.max(0, ...lista.map((c) => c.monto));
    const total = lista.reduce((s, c) => s + c.monto, 0);
    return lista.map((c) => ({
      ...c,
      ancho: mayor > 0 ? Math.max(1, (c.monto / mayor) * 100) : 0,
      parte: total > 0 ? (c.monto / total) * 100 : 0,
    }));
  });

  protected readonly delta = computed(() => {
    const r = this.datos()?.resumen;
    if (!r || r.variacionIngresos === null) {
      return null;
    }
    const v = r.variacionIngresos;
    return { valor: v, sube: v > 0, baja: v < 0 };
  });

  ngOnInit(): void {
    this.cargar();
  }

  protected elegir(meses: number): void {
    if (meses !== this.meses()) {
      this.meses.set(meses);
      this.cargar();
    }
  }

  protected cargar(): void {
    const numeroPedido = ++this.pedido;
    this.cargando.set(true);
    this.error.set('');
    this.api.metricas(this.meses()).subscribe({
      next: (m) => {
        if (numeroPedido !== this.pedido) {
          return;
        }
        this.datos.set(m);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (numeroPedido !== this.pedido) {
          return;
        }
        this.cargando.set(false);
        this.error.set(
          e.status === 0
            ? 'No se pudo conectar con el servidor. Revisa tu conexión y vuelve a intentarlo.'
            : (e.error?.mensaje ?? 'No se pudieron cargar las métricas. Vuelve a intentarlo.'),
        );
      },
    });
  }

  protected exportar(): void {
    const m = this.datos();
    if (m) {
      const hoy = new Date().toLocaleDateString('en-CA', { timeZone: 'America/Lima' });
      descargarCsv(`metricas-yuzu-${hoy}.csv`, csvMetricas(m));
    }
  }
}
