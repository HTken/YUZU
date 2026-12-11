import qrcode from 'qrcode-generator';

/**
 * Códigos QR dibujados en el navegador (librería qrcode-generator, sin servicios de afuera), igual que en app-cliente.
 * Aquí, para activar la verificación en dos pasos.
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

/** Imprime un documento HTML (por ejemplo, la hoja de códigos de respaldo) desde un marco fuera de la pantalla. */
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
