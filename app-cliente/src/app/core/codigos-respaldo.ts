/**
 * Los códigos de respaldo de la verificación en dos pasos: textos para guardarlos (imprimir, descargar o copiar) y el
 * enlace "otpauth://" para abrir la app autenticadora del mismo celular. Funciones puras, sin Angular.
 */

/** Solo se abre la app si de verdad es una dirección de app autenticadora (la manda nuestro backend). */
export function esEnlaceAutenticador(url: string): boolean {
  return /^otpauth:\/\/totp\/[^\s<>"']+$/.test(url);
}

/** "K7MPX9QR" → "K7MP-X9QR": el código como lo ve la persona, por si llega sin guion. */
export function codigoLegible(codigo: string): string {
  const limpio = codigo.replace(/[\s-]/g, '').toUpperCase();
  return limpio.length === 8 ? `${limpio.slice(0, 4)}-${limpio.slice(4)}` : codigo;
}

function fechaCorta(fecha: Date): string {
  return fecha.toLocaleDateString('es-PE', { timeZone: 'America/Lima', day: '2-digit', month: '2-digit', year: 'numeric' });
}

/** El archivo de texto para descargar o copiar. */
export function textoCodigosRespaldo(codigos: string[], cuenta: string, fecha: Date = new Date()): string {
  const lineas = [
    'YUZU · Códigos de respaldo de la verificación en dos pasos',
    `Cuenta: ${cuenta}`,
    `Creados el ${fechaCorta(fecha)}`,
    '',
    'Si pierdes o cambias tu celular, escribe uno de estos códigos en lugar del código de la app.',
    'Cada código sirve una sola vez. Guárdalos en un lugar seguro, fuera de tu celular.',
    '',
    ...codigos.map((c, i) => `${String(i + 1).padStart(2, ' ')}. ${codigoLegible(c)}`),
    '',
  ];
  return lineas.join('\r\n');
}

function escapar(texto: string): string {
  return texto.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);
}

/** Una hoja para imprimir los códigos (con casillas para tachar los que ya se usaron). */
export function hojaCodigosRespaldo(codigos: string[], cuenta: string, fecha: Date = new Date()): string {
  const filas = codigos
    .map((c, i) => `<li><span class="caja"></span><span class="n">${i + 1}.</span> <code>${escapar(codigoLegible(c))}</code></li>`)
    .join('');
  return `<!doctype html>
<html lang="es"><head><meta charset="utf-8"><title>Códigos de respaldo de YUZU</title>
<style>
  @page { size: A4; margin: 18mm; }
  body { margin: 0; font-family: Arial, Helvetica, sans-serif; color: #111; }
  h1 { margin: 0 0 2mm; font-size: 18pt; }
  .dato { margin: 0 0 1mm; font-size: 11pt; color: #333; }
  .aviso { margin: 5mm 0; padding: 4mm; border: 0.4mm solid #999; border-radius: 3mm; font-size: 10.5pt; }
  ol { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 4mm 10mm; }
  li { display: flex; align-items: center; gap: 3mm; font-size: 14pt; }
  .caja { width: 4mm; height: 4mm; border: 0.4mm solid #333; }
  .n { width: 8mm; color: #666; font-size: 11pt; }
  code { font-family: 'Courier New', monospace; font-weight: bold; letter-spacing: 0.08em; }
</style></head>
<body>
  <h1>YUZU · Códigos de respaldo</h1>
  <p class="dato">Cuenta: <strong>${escapar(cuenta)}</strong></p>
  <p class="dato">Creados el ${fechaCorta(fecha)}</p>
  <p class="aviso">Si pierdes o cambias tu celular, escribe uno de estos códigos en lugar del código de la app
    autenticadora. <strong>Cada código sirve una sola vez</strong>: táchalo cuando lo uses. Guarda esta hoja en un lugar
    seguro y no se la muestres a nadie.</p>
  <ol>${filas}</ol>
</body></html>`;
}

/** Descarga un archivo de texto (por ejemplo, los códigos de respaldo). */
export function descargarTexto(nombreArchivo: string, texto: string): void {
  const url = URL.createObjectURL(new Blob([texto], { type: 'text/plain;charset=utf-8' }));
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = nombreArchivo;
  document.body.appendChild(enlace);
  enlace.click();
  enlace.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
