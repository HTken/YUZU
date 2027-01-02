/**
 * Un PDF de una sola página, con texto (Helvetica, que mide igual que Arial), líneas e imágenes JPG. Medidas en puntos
 * (1/72 de pulgada) desde arriba a la izquierda, como en la pantalla.
 */
export interface TextoPdf {
  x: number;
  /** La línea base del texto. */
  y: number;
  texto: string;
  tamano: number;
  negrita: boolean;
  /** Lo que ocupaba en la pantalla: la letra se estira o encoge un poco para ocupar lo mismo. */
  ancho?: number;
}

export interface LineaPdf {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  grosor: number;
  guiones: boolean;
}

export interface ImagenPdf {
  x: number;
  y: number;
  ancho: number;
  alto: number;
  jpeg: Uint8Array;
  pixelesAncho: number;
  pixelesAlto: number;
}

/** Los signos que en un PDF llevan un número distinto del de Unicode. */
const ESPECIALES: Record<string, number> = {
  '€': 0x80, '…': 0x85, '‘': 0x91, '’': 0x92, '“': 0x93, '”': 0x94, '•': 0x95, '–': 0x96, '—': 0x97, '™': 0x99,
};

/** Anchos de Helvetica (en milésimos del tamaño), del espacio (32) al "~" (126). */
const NORMAL = [
  278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556,
  556, 556, 556, 278, 278, 584, 584, 584, 556, 1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833,
  722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556, 333, 556, 556, 500, 556,
  556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334,
  260, 334, 584,
];
const NEGRITA = [
  278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556,
  556, 556, 556, 333, 333, 584, 584, 584, 611, 975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833,
  722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556, 333, 556, 611, 556, 611,
  556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611, 611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389,
  280, 389, 584,
];

export function anchoTexto(texto: string, tamano: number, negrita: boolean): number {
  const tabla = negrita ? NEGRITA : NORMAL;
  let suma = 0;
  for (const letra of texto) {
    // Una letra con tilde mide como sin ella.
    const base = letra.normalize('NFD').charCodeAt(0);
    suma += tabla[base - 32] ?? 556;
  }
  return (suma * tamano) / 1000;
}

function codigo(letra: string): number {
  const n = letra.codePointAt(0) ?? 63;
  if (letra === '−') {
    return 45;
  }
  if (n === 0xa0) {
    return 32;
  }
  if ((n >= 32 && n <= 126) || (n >= 161 && n <= 255)) {
    return n;
  }
  return ESPECIALES[letra] ?? 63; // "?"
}

/** "(texto)" como lo pide el PDF: un byte por letra y los paréntesis escapados. */
function cadena(texto: string): string {
  let salida = '';
  for (const letra of texto) {
    const n = codigo(letra);
    salida += (n === 40 || n === 41 || n === 92 ? '\\' : '') + String.fromCharCode(n);
  }
  return `(${salida})`;
}

/** Cada letra de estas cadenas es un byte. */
function bytes(texto: string): Uint8Array {
  return Uint8Array.from(texto, (c) => c.charCodeAt(0) & 0xff);
}

const n = (valor: number): string => (Math.round(valor * 100) / 100).toString();

export function crearPdf(
  ancho: number,
  alto: number,
  textos: readonly TextoPdf[],
  lineas: readonly LineaPdf[],
  imagenes: readonly ImagenPdf[],
  titulo: string,
): Uint8Array<ArrayBuffer> {
  const pagina: string[] = [];
  imagenes.forEach((img, i) => {
    pagina.push(`q ${n(img.ancho)} 0 0 ${n(img.alto)} ${n(img.x)} ${n(alto - img.y - img.alto)} cm /Im${i} Do Q`);
  });
  for (const l of lineas) {
    const guiones = l.guiones ? '[2.5 2] 0 d ' : '';
    pagina.push(`q ${n(l.grosor)} w ${guiones}${n(l.x1)} ${n(alto - l.y1)} m ${n(l.x2)} ${n(alto - l.y2)} l S Q`);
  }
  for (const t of textos) {
    const natural = anchoTexto(t.texto, t.tamano, t.negrita);
    const estirar = t.ancho && natural > 0 ? Math.min(125, Math.max(75, (t.ancho / natural) * 100)) : 100;
    pagina.push(
      `BT /F${t.negrita ? 2 : 1} ${n(t.tamano)} Tf ${n(estirar)} Tz 1 0 0 1 ${n(t.x)} ${n(alto - t.y)} Tm ${cadena(t.texto)} Tj ET`,
    );
  }
  const contenido = pagina.join('\n');

  const xobjetos = imagenes.map((_, i) => `/Im${i} ${7 + i} 0 R`).join(' ');
  const fuente = (base: string) => `<< /Type /Font /Subtype /Type1 /BaseFont /${base} /Encoding /WinAnsiEncoding >>`;
  // El número de cada objeto es su posición en esta lista, empezando en 1.
  const objetos: { texto: string; datos?: Uint8Array }[] = [
    { texto: '<< /Type /Catalog /Pages 2 0 R >>' },
    { texto: '<< /Type /Pages /Kids [3 0 R] /Count 1 >>' },
    {
      texto:
        `<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${n(ancho)} ${n(alto)}] ` +
        `/Resources << /Font << /F1 5 0 R /F2 6 0 R >> /XObject << ${xobjetos} >> >> /Contents 4 0 R >>`,
    },
    { texto: `<< /Length ${contenido.length} >>`, datos: bytes(contenido) },
    { texto: fuente('Helvetica') },
    { texto: fuente('Helvetica-Bold') },
    ...imagenes.map((img) => ({
      texto:
        `<< /Type /XObject /Subtype /Image /Width ${img.pixelesAncho} /Height ${img.pixelesAlto} ` +
        `/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${img.jpeg.length} >>`,
      datos: img.jpeg,
    })),
    { texto: `<< /Title ${cadena(titulo)} >>` },
  ];

  const partes: Uint8Array[] = [];
  const posiciones: number[] = [];
  let largo = 0;
  const agregar = (parte: Uint8Array): void => {
    partes.push(parte);
    largo += parte.length;
  };
  agregar(bytes('%PDF-1.4\n%\xe2\xe3\xcf\xd3\n'));
  objetos.forEach((objeto, i) => {
    posiciones.push(largo);
    agregar(bytes(`${i + 1} 0 obj\n${objeto.texto}\n`));
    if (objeto.datos) {
      agregar(bytes('stream\n'));
      agregar(objeto.datos);
      agregar(bytes('\nendstream\n'));
    }
    agregar(bytes('endobj\n'));
  });
  const inicioIndice = largo;
  const indice = posiciones.map((p) => `${String(p).padStart(10, '0')} 00000 n \n`).join('');
  agregar(
    bytes(
      `xref\n0 ${objetos.length + 1}\n0000000000 65535 f \n${indice}` +
        `trailer\n<< /Size ${objetos.length + 1} /Root 1 0 R /Info ${objetos.length} 0 R >>\n` +
        `startxref\n${inicioIndice}\n%%EOF`,
    ),
  );

  const archivo = new Uint8Array(largo);
  let donde = 0;
  for (const parte of partes) {
    archivo.set(parte, donde);
    donde += parte.length;
  }
  return archivo;
}
