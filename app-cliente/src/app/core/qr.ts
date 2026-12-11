import qrcode from 'qrcode-generator';

/**
 * Códigos QR dibujados en el navegador (librería qrcode-generator, sin servicios de afuera). Nivel de corrección "M":
 * se sigue leyendo aunque el QR impreso tenga un poco de suciedad o una esquina doblada.
 */
export interface CodigoQr {
  /** Cuántos cuadritos mide de lado, contando el margen blanco. */
  tamano: number;
  /** El dibujo de los cuadritos negros, para un <path d="..."> de SVG. */
  ruta: string;
}

/** El margen blanco alrededor (4 cuadritos, como pide el estándar para que el celular lo lea bien). */
const MARGEN = 4;

export function codigoQr(texto: string): CodigoQr {
  const qr = qrcode(0, 'M');
  qr.addData(texto, 'Byte');
  qr.make();
  const n = qr.getModuleCount();
  let ruta = '';
  for (let fila = 0; fila < n; fila++) {
    for (let col = 0; col < n; col++) {
      if (qr.isDark(fila, col)) {
        ruta += `M${col + MARGEN} ${fila + MARGEN}h1v1h-1z`;
      }
    }
  }
  return { tamano: n + 2 * MARGEN, ruta };
}

/** El QR como SVG completo (para imprimirlo en una hoja aparte). */
export function svgQr(texto: string): string {
  const { tamano, ruta } = codigoQr(texto);
  return (
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${tamano} ${tamano}" shape-rendering="crispEdges">` +
    `<rect width="${tamano}" height="${tamano}" fill="#fff"/><path d="${ruta}" fill="#000"/></svg>`
  );
}

/** El enlace de la carta de una mesa: https://<restaurante>.yuzusato.com/carta/<codigo>. */
export function enlaceCarta(codigo: string, origen: string = window.location.origin): string {
  return `${origen}/carta/${codigo}`;
}

export interface TarjetaQr {
  mesa: string;
  salon: string;
  enlace: string;
}

function escapar(texto: string): string {
  return texto.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);
}

/** Una hoja A4 con las tarjetas para recortar y poner en cada mesa (6 por hoja). */
export function construirHojaQr(tarjetas: TarjetaQr[], restaurante: string): string {
  const cuerpo = tarjetas
    .map(
      (t) => `
      <section class="tarjeta">
        <p class="local">${escapar(restaurante)}</p>
        <h2>${escapar(t.mesa)}</h2>
        <div class="qr">${svgQr(t.enlace)}</div>
        <p class="pide">Escanea con la cámara de tu celular</p>
        <p class="que">Mira la carta · Llama al mozo · Pide la cuenta</p>
      </section>`,
    )
    .join('');
  return `<!doctype html>
<html lang="es"><head><meta charset="utf-8"><title>Códigos QR de las mesas</title>
<style>
  @page { size: A4; margin: 10mm; }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: Arial, Helvetica, sans-serif; color: #111; }
  .hoja { display: grid; grid-template-columns: 1fr 1fr; gap: 6mm; }
  .tarjeta { break-inside: avoid; border: 0.4mm dashed #888; border-radius: 4mm; padding: 6mm 5mm;
             text-align: center; height: 88mm; display: flex; flex-direction: column; align-items: center;
             justify-content: center; }
  .local { margin: 0; font-size: 11pt; color: #444; }
  h2 { margin: 1mm 0 2mm; font-size: 20pt; }
  .qr { width: 46mm; height: 46mm; }
  .qr svg { width: 100%; height: 100%; display: block; }
  .pide { margin: 2mm 0 0; font-size: 10pt; font-weight: bold; }
  .que { margin: 1mm 0 0; font-size: 8.5pt; color: #444; }
</style></head>
<body><main class="hoja">${cuerpo}</main></body></html>`;
}

/** Imprime un documento HTML (por ejemplo, la hoja de QR) desde un marco fuera de la pantalla. */
export function imprimirDocumento(html: string): void {
  const marco = document.createElement('iframe');
  marco.setAttribute('aria-hidden', 'true');
  marco.setAttribute('tabindex', '-1');
  marco.style.cssText = 'position:fixed;left:-10000px;top:0;width:210mm;height:297mm;border:0;';
  const quitar = (): void => marco.remove();
  const respaldo = setTimeout(quitar, 5 * 60 * 1000);
  marco.onload = () => {
    const ventana = marco.contentWindow;
    if (!ventana) {
      clearTimeout(respaldo);
      quitar();
      return;
    }
    ventana.addEventListener('afterprint', () => {
      clearTimeout(respaldo);
      quitar();
    });
    ventana.focus();
    ventana.print();
  };
  marco.srcdoc = html;
  document.body.appendChild(marco);
}
