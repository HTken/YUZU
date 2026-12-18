/**
 * Las mismas reglas que revisa el backend (ReglasCodigosCorreo) para el código del correo y la contraseña nueva, para
 * avisar antes de enviar. El backend las vuelve a revisar igual.
 */
export const CLAVE_MINIMA = 8;
export const CLAVE_MAXIMA = 64;

/** Lo escrito sin espacios ni guiones, o una cadena vacía si no son 6 números. */
export function codigoLimpio(escrito: string): string {
  const limpio = escrito.replace(/[\s-]/g, '');
  return /^\d{6}$/.test(limpio) ? limpio : '';
}

/** Qué tiene de malo lo escrito, o una cadena vacía si se puede enviar. */
export function problemaClaveNueva(usuario: string, nueva: string, repetida: string): string {
  if (!nueva) {
    return 'Escribe la contraseña nueva.';
  }
  if (nueva.length < CLAVE_MINIMA || nueva.length > CLAVE_MAXIMA) {
    return `La contraseña nueva debe tener entre ${CLAVE_MINIMA} y ${CLAVE_MAXIMA} caracteres (ahora tiene ${nueva.length}).`;
  }
  if (nueva.trim() !== nueva) {
    return 'La contraseña nueva no puede empezar ni terminar con un espacio.';
  }
  if (usuario.trim() && nueva.toLowerCase().includes(usuario.trim().toLowerCase())) {
    return 'La contraseña nueva no puede contener tu usuario.';
  }
  if (nueva !== repetida) {
    return 'La contraseña nueva y la repetida no son iguales. Escríbelas otra vez.';
  }
  return '';
}

/** Que parezca un correo (el backend lo vuelve a revisar). */
export function pareceCorreo(texto: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(texto.trim()) && texto.trim().length <= 150;
}
