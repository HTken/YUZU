/** El total escrito en letras, como en los comprobantes: "SON: OCHENTA Y DOS CON 00/100 SOLES". */

const UNIDADES = ['', 'UNO', 'DOS', 'TRES', 'CUATRO', 'CINCO', 'SEIS', 'SIETE', 'OCHO', 'NUEVE'];
/** Del 10 al 29, que se escriben en una sola palabra. */
const DEL_10_AL_29 = [
  'DIEZ', 'ONCE', 'DOCE', 'TRECE', 'CATORCE', 'QUINCE', 'DIECISÉIS', 'DIECISIETE', 'DIECIOCHO', 'DIECINUEVE',
  'VEINTE', 'VEINTIUNO', 'VEINTIDÓS', 'VEINTITRÉS', 'VEINTICUATRO', 'VEINTICINCO', 'VEINTISÉIS', 'VEINTISIETE',
  'VEINTIOCHO', 'VEINTINUEVE',
];
const DECENAS = ['', '', '', 'TREINTA', 'CUARENTA', 'CINCUENTA', 'SESENTA', 'SETENTA', 'OCHENTA', 'NOVENTA'];
const CENTENAS = [
  '', 'CIENTO', 'DOSCIENTOS', 'TRESCIENTOS', 'CUATROCIENTOS', 'QUINIENTOS', 'SEISCIENTOS', 'SETECIENTOS',
  'OCHOCIENTOS', 'NOVECIENTOS',
];

function hasta999(n: number): string {
  if (n === 100) {
    return 'CIEN';
  }
  const partes: string[] = [];
  const resto = n % 100;
  if (n >= 100) {
    partes.push(CENTENAS[Math.floor(n / 100)]);
  }
  if (resto >= 30) {
    const unidad = resto % 10;
    partes.push(DECENAS[Math.floor(resto / 10)] + (unidad ? ` Y ${UNIDADES[unidad]}` : ''));
  } else if (resto >= 10) {
    partes.push(DEL_10_AL_29[resto - 10]);
  } else if (resto > 0) {
    partes.push(UNIDADES[resto]);
  }
  return partes.join(' ');
}

/** Delante de MIL o MILLONES, "uno" se acorta: VEINTIÚN MIL, CIENTO UN MIL. */
function acortado(texto: string): string {
  return texto.replace(/VEINTIUNO$/, 'VEINTIÚN').replace(/UNO$/, 'UN');
}

function entero(n: number): string {
  if (n === 0) {
    return 'CERO';
  }
  const millones = Math.floor(n / 1_000_000);
  const miles = Math.floor((n % 1_000_000) / 1000);
  const resto = n % 1000;
  const partes: string[] = [];
  if (millones > 0) {
    partes.push(millones === 1 ? 'UN MILLÓN' : `${acortado(entero(millones))} MILLONES`);
  }
  if (miles > 0) {
    partes.push(miles === 1 ? 'MIL' : `${acortado(hasta999(miles))} MIL`);
  }
  if (resto > 0) {
    partes.push(hasta999(resto));
  }
  return partes.join(' ');
}

export function montoEnLetras(monto: number): string {
  const centavos = Math.round(Math.abs(monto) * 100);
  return `SON: ${entero(Math.floor(centavos / 100))} CON ${String(centavos % 100).padStart(2, '0')}/100 SOLES`;
}
