/**
 * Mapas del delivery. Los enlaces para abrir Google Maps y Apple Maps son los oficiales y no piden clave. Ver el mapa
 * dentro de YUZU usa la clave de Google si está configurada (ver docs/mapas.md); sin ella se intenta la vista sin clave.
 */

/** Las coordenadas de "-12.09, -77.02" o de un enlace de mapas que las traiga; null si no hay. */
export function coordenadas(texto: string): string | null {
  let limpio = texto;
  try {
    limpio = decodeURIComponent(texto);
  } catch {
    // Un "%" suelto: se busca en el texto tal cual.
  }
  // En un enlace de Google, "!3d…!4d…" es el sitio; lo demás ("@…") puede ser solo el centro de lo que se veía.
  const m =
    /!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)/.exec(limpio) ?? /(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})/.exec(limpio);
  if (!m || Math.abs(Number(m[1])) > 90 || Math.abs(Number(m[2])) > 180) {
    return null;
  }
  return `${m[1]},${m[2]}`;
}

/** El primer enlace de un texto pegado ("Mi ubicación https://maps.app.goo.gl/…"), o null. */
export function primerEnlace(texto: string): string | null {
  return /https?:\/\/\S+/.exec(texto)?.[0].replace(/^http:/, 'https:') ?? null;
}

/** Una dirección escrita, con el país para que el mapa no se vaya a otra parte. */
export function conPais(direccion: string): string {
  const limpia = direccion.trim();
  return /per[uú]/i.test(limpia) ? limpia : `${limpia}, Perú`;
}

/** A dónde hay que ir: las coordenadas que mandó el cliente o, si no, la dirección escrita. Null si no hay nada. */
export function destino(direccion: string, ubicacion: string): string | null {
  return coordenadas(ubicacion) ?? (direccion.trim().length >= 5 ? conPais(direccion) : null);
}

export function enlaceGoogle(a: string, desde: string | null = null): string {
  const origen = desde ? `&origin=${encodeURIComponent(desde)}` : '';
  return `https://www.google.com/maps/dir/?api=1${origen}&destination=${encodeURIComponent(a)}&travelmode=driving`;
}

export function enlaceApple(a: string, desde: string | null = null): string {
  const origen = desde ? `saddr=${encodeURIComponent(desde)}&` : '';
  return `https://maps.apple.com/?${origen}daddr=${encodeURIComponent(a)}&dirflg=d`;
}

/** El enlace para el repartidor: el que mandó el cliente o, si no, la ruta hasta allá desde donde esté. */
export function enlaceEntrega(direccion: string, ubicacion: string): string | null {
  if (ubicacion.startsWith('https://')) {
    return ubicacion;
  }
  const a = destino(direccion, ubicacion);
  return a ? enlaceGoogle(a) : null;
}

/** La dirección del marco con el mapa: la ruta desde el local si se conoce, o solo el punto de entrega. */
export function vistaMapa(a: string, desde: string | null, clave: string): string {
  const e = encodeURIComponent;
  if (clave) {
    return desde
      ? `https://www.google.com/maps/embed/v1/directions?key=${e(clave)}&origin=${e(desde)}&destination=${e(a)}&mode=driving`
      : `https://www.google.com/maps/embed/v1/place?key=${e(clave)}&q=${e(a)}`;
  }
  return desde
    ? `https://maps.google.com/maps?saddr=${e(desde)}&daddr=${e(a)}&output=embed`
    : `https://maps.google.com/maps?q=${e(a)}&z=16&output=embed`;
}
