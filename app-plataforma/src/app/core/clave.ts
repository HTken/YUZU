/**
 * Las mismas reglas de la contraseña del SUPERADMIN que revisa el backend (ReglasClaveSuperadmin), para avisar antes
 * de enviar. El backend las vuelve a revisar igual.
 */
export const CLAVE_MINIMA = 12;
export const CLAVE_MAXIMA = 64;

/** Qué tiene de malo lo escrito, o una cadena vacía si se puede enviar. */
export function problemaClaveNueva(usuario: string, actual: string, nueva: string, repetida: string): string {
  if (!actual) {
    return 'Escribe tu contraseña actual.';
  }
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
  if (nueva === actual) {
    return 'La contraseña nueva es igual a la actual. Elige una distinta.';
  }
  if (nueva !== repetida) {
    return 'La contraseña nueva y la repetida no son iguales. Escríbelas otra vez.';
  }
  return '';
}
