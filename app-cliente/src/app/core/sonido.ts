import { Injectable, WritableSignal, signal } from '@angular/core';

/** cocina = pedidos nuevos en la pantalla de cocina; avisos = "platos listos" para el mozo. */
export type UsoDeSonido = 'cocina' | 'avisos';

/**
 * nuevo = llegó un pedido a cocina; anulado = se anuló un plato; listo = platos listos para el mozo; llamada = una mesa
 * llama al mozo o pide la cuenta desde la carta QR.
 */
export type TipoDePitido = 'nuevo' | 'anulado' | 'listo' | 'llamada';

const PREFIJO = 'yuzu.sonido.';

/**
 * Pitidos hechos con el propio navegador (sin archivos de audio). El navegador solo deja sonar algo después de que la
 * persona toca la pantalla al menos una vez: por eso se "desbloquea" con el primer toque o tecla, y `bloqueado` avisa
 * si todavía no pasó.
 */
@Injectable({ providedIn: 'root' })
export class Sonido {
  private contexto: AudioContext | null = null;
  private readonly preferencias = new Map<UsoDeSonido, WritableSignal<boolean>>();

  /** true mientras el navegador todavía no deja sonar nada (nadie tocó la pantalla desde que se abrió). */
  readonly bloqueado = signal(true);

  constructor() {
    const desbloquear = (): void => this.desbloquear();
    document.addEventListener('pointerdown', desbloquear, { capture: true, passive: true });
    document.addEventListener('keydown', desbloquear, { capture: true, passive: true });
  }

  /** Si el sonido de ese uso está activado en este equipo. Por defecto, sí. */
  activado(uso: UsoDeSonido): WritableSignal<boolean> {
    let preferencia = this.preferencias.get(uso);
    if (!preferencia) {
      preferencia = signal(leerPreferencia(uso));
      this.preferencias.set(uso, preferencia);
    }
    return preferencia;
  }

  /** Lo recuerda en este equipo (cada celular o computadora elige el suyo). */
  cambiar(uso: UsoDeSonido, activar: boolean): void {
    this.activado(uso).set(activar);
    try {
      localStorage.setItem(PREFIJO + uso, activar ? '1' : '0');
    } catch {
      // Sin almacenamiento (modo privado): vale solo mientras siga abierta la pantalla.
    }
  }

  pitar(tipo: TipoDePitido): void {
    try {
      this.contexto ??= new AudioContext();
      const contexto = this.contexto;
      if (contexto.state === 'suspended') {
        void contexto.resume();
      }
      const volumen = contexto.createGain();
      volumen.gain.value = 0.2;
      volumen.connect(contexto.destination);
      const inicio = contexto.currentTime;
      const tono = (frecuencia: number, desde: number, duracion: number): void => {
        const oscilador = contexto.createOscillator();
        oscilador.type = 'sine';
        oscilador.frequency.value = frecuencia;
        oscilador.connect(volumen);
        oscilador.start(inicio + desde);
        oscilador.stop(inicio + desde + duracion);
      };
      if (tipo === 'anulado') {
        // Dos pitidos graves.
        tono(440, 0, 0.3);
        tono(440, 0.45, 0.3);
      } else if (tipo === 'llamada') {
        // Tres pitidos agudos y cortos: alguien espera en una mesa.
        tono(1046, 0, 0.12);
        tono(1046, 0.18, 0.12);
        tono(1318, 0.36, 0.2);
      } else if (tipo === 'listo') {
        // Dos tonos que suben: distinto del de cocina, para que el mozo lo reconozca.
        tono(660, 0, 0.18);
        tono(990, 0.2, 0.3);
      } else {
        tono(880, 0, 0.3);
      }
    } catch {
      // Sin audio disponible: todo funciona igual, solo que sin aviso sonoro.
    }
  }

  private desbloquear(): void {
    try {
      this.contexto ??= new AudioContext();
      const contexto = this.contexto;
      contexto.onstatechange = () => this.bloqueado.set(contexto.state !== 'running');
      if (contexto.state === 'suspended') {
        void contexto.resume().then(() => this.bloqueado.set(contexto.state !== 'running'));
      }
      this.bloqueado.set(contexto.state !== 'running');
    } catch {
      this.bloqueado.set(true);
    }
  }
}

function leerPreferencia(uso: UsoDeSonido): boolean {
  try {
    return localStorage.getItem(PREFIJO + uso) !== '0';
  } catch {
    return true;
  }
}
