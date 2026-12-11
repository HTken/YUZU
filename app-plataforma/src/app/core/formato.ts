export function formatearFecha(iso: string): string {
  const fecha = new Date(`${iso}T00:00:00`);
  return new Intl.DateTimeFormat('es-PE', { day: 'numeric', month: 'short', year: 'numeric' }).format(
    fecha,
  );
}

export function textoVencimiento(dias: number): string {
  if (dias < 0) {
    const atras = -dias;
    return `Venció hace ${atras} ${atras === 1 ? 'día' : 'días'}`;
  }
  if (dias === 0) {
    return 'Vence hoy';
  }
  if (dias === 1) {
    return 'Vence mañana';
  }
  return `Vence en ${dias} días`;
}

export function etiquetaEstado(estado: string): string {
  switch (estado) {
    case 'ACTIVO':
      return 'Activo';
    case 'EN_GRACIA':
      return 'En gracia';
    case 'SUSPENDIDO':
      return 'Suspendido';
    default:
      return estado;
  }
}

/** "11/12/2026, 15:05" en hora de Lima (las fechas del backend vienen en UTC). */
export function fechaHoraLima(iso: string): string {
  return new Date(iso).toLocaleString('es-PE', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
    timeZone: 'America/Lima',
  });
}

/** "15:05" en hora de Lima. */
export function horaLima(iso: string): string {
  return new Date(iso).toLocaleTimeString('es-PE', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
    timeZone: 'America/Lima',
  });
}
