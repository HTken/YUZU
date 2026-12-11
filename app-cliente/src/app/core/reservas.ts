import { EstadoReserva, Reserva } from './reservas.api';

const ZONA = 'America/Lima';

/** Desde cuánto se espera al cliente después de su hora (lo mismo que usa el servidor). */
export const TOLERANCIA_MINUTOS = 15;

/** El día y la hora que se eligen en pantalla (hora de Lima), como los espera el servidor: con su zona horaria. */
export function isoDeLima(fecha: string, hora: string): string {
  return `${fecha}T${hora}:00-05:00`;
}

/** De la fecha del servidor (UTC) al día y la hora de Lima: { fecha: '2026-12-12', hora: '20:00' }. */
export function partesEnLima(iso: string): { fecha: string; hora: string } {
  const partes = new Intl.DateTimeFormat('en-US', {
    timeZone: ZONA,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(iso));
  const valor = (tipo: string): string => partes.find((p) => p.type === tipo)?.value ?? '';
  return { fecha: `${valor('year')}-${valor('month')}-${valor('day')}`, hora: `${valor('hour')}:${valor('minute')}` };
}

/** "8:00 pm" en hora de Lima. */
export function horaReserva(iso: string): string {
  const [h, m] = partesEnLima(iso).hora.split(':').map(Number);
  const doce = h % 12 === 0 ? 12 : h % 12;
  return `${doce}:${String(m).padStart(2, '0')} ${h < 12 ? 'am' : 'pm'}`;
}

/** "sáb 12/12" en hora de Lima. */
export function diaReserva(iso: string): string {
  const texto = new Date(iso).toLocaleDateString('es-PE', {
    weekday: 'short',
    day: '2-digit',
    month: '2-digit',
    timeZone: ZONA,
  });
  return texto.replace('.', '').replace(',', '');
}

export function textoPersonas(personas: number): string {
  return `${personas} ${personas === 1 ? 'persona' : 'personas'}`;
}

/** "Mesa 3 + Mesa 4", o "Sin mesa (se elige al llegar)". */
export function textoMesas(r: Reserva): string {
  return r.mesas.length === 0 ? 'Sin mesa (se elige al llegar)' : r.mesas.map((m) => m.nombre).join(' + ');
}

export function textoEstado(estado: EstadoReserva): string {
  switch (estado) {
    case 'PENDIENTE':
      return 'Pendiente';
    case 'LLEGO':
      return 'Llegó';
    case 'CANCELADA':
      return 'Cancelada';
    case 'NO_LLEGO':
      return 'No llegó';
  }
}

/** Si todavía no pasó su hora (más la tolerancia): se puede volver a dejar pendiente una cancelada. */
export function aunATiempo(r: Reserva, ahora: number = Date.now()): boolean {
  return ahora <= new Date(r.fechaHora).getTime() + TOLERANCIA_MINUTOS * 60_000;
}

/** El teléfono como lo pide WhatsApp: un celular peruano de 9 números lleva delante el 51. */
export function numeroWhatsApp(telefono: string): string {
  const numeros = telefono.replace(/\D/g, '');
  return /^9\d{8}$/.test(numeros) ? `51${numeros}` : numeros;
}

/** Un enlace de WhatsApp con el mensaje para confirmar la reserva (no hace falta ningún servicio extra). */
export function enlaceWhatsApp(r: Reserva, restaurante: string): string | null {
  if (!r.telefono) {
    return null;
  }
  const nombre = r.nombre.split(' ')[0];
  const mensaje =
    `Hola ${nombre}, te escribimos de ${restaurante} para confirmar tu reserva del ${diaReserva(r.fechaHora)} ` +
    `a las ${horaReserva(r.fechaHora)} para ${textoPersonas(r.personas)}. ¡Te esperamos!`;
  return `https://wa.me/${numeroWhatsApp(r.telefono)}?text=${encodeURIComponent(mensaje)}`;
}

/** "Juan (4)" para el mapa, con el primer nombre. */
export function textoCorto(r: Reserva): string {
  return `${r.nombre.split(' ')[0]} (${r.personas})`;
}
