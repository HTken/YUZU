import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable, tap } from 'rxjs';

import { direccionRestaurante } from '../../core/config';
import { etiquetaEstado, formatearFecha, textoVencimiento } from '../../core/formato';
import {
  PlanInfo,
  PlataformaApi,
  RestauranteCreado,
  RestauranteResumen,
  ResultadoVencimientos,
} from '../../core/plataforma.api';
import { Administradores } from './administradores';
import { SoporteHistorial } from './soporte-historial';

type Modo = 'nuevo' | 'renovar' | 'plan' | 'suspender' | 'reactivar';

@Component({
  selector: 'app-restaurantes',
  imports: [ReactiveFormsModule, Administradores, SoporteHistorial],
  templateUrl: './restaurantes.html',
  styleUrls: ['./restaurantes.css', './restaurantes-celular.css', './restaurantes-sucursales.css', './restaurantes-soporte.css'],
})
export class Restaurantes implements OnInit {
  private readonly api = inject(PlataformaApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly etiquetaEstado = etiquetaEstado;
  protected readonly formatearFecha = formatearFecha;
  protected readonly textoVencimiento = textoVencimiento;

  protected readonly lista = signal<RestauranteResumen[]>([]);
  protected readonly planes = signal<PlanInfo[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorLista = signal('');

  protected readonly busqueda = signal('');
  protected readonly filtroEstado = signal('');

  protected readonly planesActivos = computed(() => this.planes().filter((p) => p.activo));

  protected readonly filtrados = computed(() => {
    const texto = this.busqueda().trim().toLowerCase();
    const estado = this.filtroEstado();
    // Mejora 12: cada sucursal va justo debajo de su principal.
    const grupo = (r: RestauranteResumen) => (r.sucursalDeNombre ?? r.nombre).toLowerCase();
    return this.lista()
      .filter(
        (r) =>
          (!estado || r.estado === estado) &&
          // Por nombre, RUC, razón social, dirección web o la principal de la que es sucursal.
          (!texto ||
            [r.nombre, r.razonSocial, r.ruc, direccionRestaurante(r.subdominio), r.sucursalDeNombre].some((dato) =>
              (dato ?? '').toLowerCase().includes(texto.replace(/\/+$/, '')),
            )),
      )
      .sort(
        (a, b) =>
          grupo(a).localeCompare(grupo(b), 'es') ||
          Number(a.sucursalDe !== null) - Number(b.sucursalDe !== null) ||
          a.nombre.localeCompare(b.nombre, 'es'),
      );
  });

  /** Los restaurantes que pueden tener sucursales (los que no son sucursal de otro). */
  protected readonly principales = computed(() =>
    this.lista()
      .filter((r) => r.sucursalDe === null)
      .sort((a, b) => a.nombre.localeCompare(b.nombre, 'es')),
  );

  /** Lo que pasó al crear el último restaurante o sucursal. */
  protected readonly resultadoCreacion = signal('');

  protected readonly resumen = computed(() => {
    const todos = this.lista();
    return {
      total: todos.length,
      activos: todos.filter((r) => r.estado === 'ACTIVO').length,
      enGracia: todos.filter((r) => r.estado === 'EN_GRACIA').length,
      suspendidos: todos.filter((r) => r.estado === 'SUSPENDIDO').length,
      porVencer: todos.filter(
        (r) => r.estado !== 'SUSPENDIDO' && r.diasRestantes >= 0 && r.diasRestantes <= 7,
      ).length,
    };
  });

  protected readonly modo = signal<Modo | null>(null);
  protected readonly seleccionado = signal<RestauranteResumen | null>(null);
  protected readonly guardando = signal(false);
  protected readonly errorForm = signal('');

  protected readonly formNuevo = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(150)]],
    subdominio: [
      '',
      [Validators.required, Validators.maxLength(63), Validators.pattern(/^[a-z0-9]([a-z0-9-]*[a-z0-9])?$/i)],
    ],
    planId: [0, [Validators.required, Validators.min(1)]],
    diasDePrueba: [14, [Validators.required, Validators.min(0), Validators.max(365)]],
    // El administrador es obligatorio en un restaurante nuevo y opcional en una sucursal (se revisa al confirmar).
    adminUsuario: ['', [Validators.maxLength(60), Validators.pattern(/^[A-Za-z0-9._-]+$/)]],
    adminNombre: ['', [Validators.maxLength(150)]],
    adminClave: ['', [Validators.minLength(8), Validators.maxLength(64)]],
    ruc: ['', Validators.pattern(/^\s*(\d{11})?\s*$/)],
    /** Mejora 12: 0 = restaurante independiente; si no, de cuál es sucursal. */
    sucursalDe: [0],
    copiarCarta: [true],
  });

  /** El nombre de la principal elegida en el formulario (o '' si es un restaurante independiente). */
  protected nombreDe(id: number): string {
    return this.lista().find((r) => r.id === id)?.nombre ?? '';
  }

  protected readonly formRenovar = this.fb.group({
    meses: [1, [Validators.required, Validators.min(1), Validators.max(12)]],
    metodo: ['EFECTIVO', Validators.required],
    referencia: ['', Validators.maxLength(100)],
  });

  protected readonly formPlan = this.fb.group({
    planId: [0, [Validators.required, Validators.min(1)]],
  });

  protected readonly opcionesMeses = [1, 2, 3, 6, 12];

  protected readonly opcionesMetodo = [
    { valor: 'EFECTIVO', etiqueta: 'Efectivo' },
    { valor: 'TRANSFERENCIA', etiqueta: 'Transferencia' },
    { valor: 'YAPE', etiqueta: 'Yape' },
    { valor: 'PLIN', etiqueta: 'Plin' },
    { valor: 'OTRO', etiqueta: 'Otro' },
  ];

  /** La dirección de su sistema y la misma sin "http://", para mostrarla. */
  protected readonly direccion = direccionRestaurante;
  protected direccionVisible(r: RestauranteResumen): string {
    return direccionRestaurante(r.subdominio).replace(/^https?:\/\/|\/$/g, '');
  }

  protected readonly errorSoporte = signal('');

  /** Abre la página del cliente, ya dentro como soporte, en otra pestaña. */
  protected entrarComoSoporte(r: RestauranteResumen): void {
    this.errorSoporte.set('');
    // La pestaña se abre antes de pedir el código: si se abriera después, el navegador la bloquearía.
    const pestana = window.open('', '_blank');
    if (!pestana) {
      this.errorSoporte.set('El navegador bloqueó la pestaña nueva. Permite las ventanas emergentes de esta página.');
      return;
    }
    pestana.opener = null;
    this.api.prepararSoporte(r.id).subscribe({
      next: (s) => pestana.location.replace(`${direccionRestaurante(s.subdominio)}soporte#codigo=${s.codigo}`),
      error: (e: HttpErrorResponse) => {
        pestana.close();
        this.errorSoporte.set(e.error?.mensaje ?? 'No se pudo entrar como soporte. Inténtalo de nuevo.');
      },
    });
  }

  protected readonly revisando = signal(false);
  protected readonly resultadoRevision = signal('');

  ngOnInit(): void {
    this.api.planes().subscribe({ next: (p) => this.planes.set(p) });
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorLista.set('');

    this.api.restaurantes().subscribe({
      next: (datos) => {
        this.lista.set(datos);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorLista.set(
          e.error?.mensaje ?? 'No se pudieron cargar los restaurantes. Inténtalo de nuevo.',
        );
      },
    });
  }

  protected revisar(): void {
    if (this.revisando()) {
      return;
    }
    this.revisando.set(true);
    this.resultadoRevision.set('');

    this.api.revisarVencimientos().subscribe({
      next: (r) => {
        this.revisando.set(false);
        this.resultadoRevision.set(this.mensajeRevision(r));
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.revisando.set(false);
        this.resultadoRevision.set(e.error?.mensaje ?? 'No se pudo revisar los vencimientos.');
      },
    });
  }

  private mensajeRevision(r: ResultadoVencimientos): string {
    if (r.aGracia === 0 && r.suspendidos === 0 && r.avisados === 0) {
      return 'Todo al día: ningún restaurante cambió de estado ni necesitaba un aviso.';
    }

    const partes: string[] = [];
    if (r.aGracia > 0) {
      partes.push(`${r.aGracia} pasaron a gracia`);
    }
    if (r.suspendidos > 0) {
      partes.push(`${r.suspendidos} fueron suspendidos`);
    }
    if (r.avisados > 0) {
      partes.push(`se avisó por correo a ${r.avisados} que su plan vence pronto`);
    }
    return partes.join(', ') + '.';
  }

  /** "Se creó la sucursal «Sur», de «La Mar». Ya pueden entrar con su misma cuenta: Rosa. Se copiaron 12 productos…" */
  private mensajeCreacion(c: RestauranteCreado): string {
    const r = c.restaurante;
    if (r.sucursalDe === null) {
      return `Se creó el restaurante «${r.nombre}».`;
    }
    let texto = `Se creó la sucursal «${r.nombre}», de «${r.sucursalDeNombre}». Paga su propio plan.`;
    if (c.duenos.length > 0) {
      texto += ` Ya pueden entrar con su misma cuenta: ${c.duenos.join(', ')}.`;
    }
    if (c.copia) {
      const k = c.copia;
      const n = (cantidad: number, uno: string, varios: string) => `${cantidad} ${cantidad === 1 ? uno : varios}`;
      const partes = [n(k.productos, 'producto', 'productos'), n(k.categorias, 'categoría', 'categorías')];
      if (k.fotos > 0) {
        partes.push(n(k.fotos, 'foto', 'fotos'));
      }
      if (k.insumos > 0) {
        partes.push(n(k.insumos, 'insumo (sin stock)', 'insumos (sin stock)'));
      }
      if (k.recetas > 0) {
        partes.push(n(k.recetas, 'receta', 'recetas'));
      }
      if (k.gruposDeOpciones > 0) {
        partes.push(n(k.gruposDeOpciones, 'grupo de toppings', 'grupos de toppings'));
      }
      texto += ` Se copió la carta: ${partes.join(', ')}.`;
      if (k.aviso) {
        texto += ` ${k.aviso}`;
      }
    }
    return texto;
  }

  protected claseVencimiento(r: RestauranteResumen): string {
    if (r.estado === 'SUSPENDIDO' || r.diasRestantes < 0) {
      return 'critico';
    }
    return r.diasRestantes <= 7 ? 'aviso' : '';
  }

  protected abrir(modo: Modo, restaurante: RestauranteResumen | null = null): void {
    this.modo.set(modo);
    this.seleccionado.set(restaurante);
    this.errorForm.set('');

    if (modo === 'nuevo') {
      this.formNuevo.reset({
        nombre: '',
        subdominio: '',
        planId: this.planesActivos()[0]?.id ?? 0,
        diasDePrueba: 14,
        adminUsuario: '',
        adminNombre: '',
        adminClave: '',
        ruc: '',
        sucursalDe: restaurante ? (restaurante.sucursalDe ?? restaurante.id) : 0,
        copiarCarta: true,
      });
    } else if (modo === 'renovar') {
      this.formRenovar.reset({ meses: 1, metodo: 'EFECTIVO', referencia: '' });
    } else if (modo === 'plan' && restaurante) {
      this.formPlan.reset({ planId: restaurante.planId });
    }

    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected confirmar(): void {
    if (this.guardando()) {
      return;
    }

    const modo = this.modo();
    const r = this.seleccionado();
    let peticion: Observable<unknown> | null = null;

    switch (modo) {
      case 'nuevo': {
        if (this.formNuevo.invalid) {
          this.formNuevo.markAllAsTouched();
          return;
        }
        const v = this.formNuevo.getRawValue();
        const esSucursal = v.sucursalDe > 0;
        const usuario = v.adminUsuario.trim();
        const nombre = v.adminNombre.trim();
        const algo = usuario !== '' || nombre !== '' || v.adminClave !== '';
        if ((!esSucursal || algo) && (usuario === '' || nombre === '' || v.adminClave.length < 8)) {
          this.formNuevo.markAllAsTouched();
          this.errorForm.set(
            esSucursal
              ? 'Completa el nombre, el usuario y la contraseña del administrador de la sucursal, o deja los tres vacíos.'
              : 'Completa el nombre, el usuario y la contraseña (8 caracteres o más) del administrador.',
          );
          return;
        }
        peticion = this.api
          .crear({
            nombre: v.nombre.trim(),
            subdominio: v.subdominio.trim().toLowerCase(),
            planId: v.planId,
            diasDePrueba: v.diasDePrueba,
            adminUsuario: algo ? usuario : null,
            adminNombre: algo ? nombre : null,
            adminClave: algo ? v.adminClave : null,
            sucursalDe: esSucursal ? v.sucursalDe : null,
            copiarCarta: esSucursal && v.copiarCarta,
            ruc: v.ruc.trim() || null,
          })
          .pipe(tap((c) => this.resultadoCreacion.set(this.mensajeCreacion(c))));
        break;
      }
      case 'renovar':
        if (r) {
          if (this.formRenovar.invalid) {
            this.formRenovar.markAllAsTouched();
            return;
          }
          const v = this.formRenovar.getRawValue();
          peticion = this.api.renovar(r.id, v.meses, v.metodo, v.referencia.trim() || null);
        }
        break;
      case 'plan':
        if (r) {
          if (this.formPlan.invalid) {
            this.formPlan.markAllAsTouched();
            return;
          }
          peticion = this.api.cambiarPlan(r.id, this.formPlan.getRawValue().planId);
        }
        break;
      case 'suspender':
        if (r) {
          peticion = this.api.suspender(r.id);
        }
        break;
      case 'reactivar':
        if (r) {
          peticion = this.api.reactivar(r.id);
        }
        break;
    }

    if (!peticion) {
      return;
    }

    this.guardando.set(true);
    this.errorForm.set('');

    peticion.subscribe({
      next: () => {
        this.guardando.set(false);
        this.cerrar();
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.errorForm.set(
          e.error?.mensaje ?? 'No se pudo completar la acción. Revisa tu conexión e inténtalo de nuevo.',
        );
      },
    });
  }
}
