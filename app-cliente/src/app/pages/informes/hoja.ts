/** Lo que muestra un informe: cifras de resumen, una o más tablas y notas. La pantalla y el CSV salen de lo mismo. */

export interface Dato {
  etiqueta: string;
  valor: string;
  alerta?: boolean;
  destacado?: boolean;
}

export interface Columna {
  titulo: string;
  num?: boolean;
  /** Título que lleva en el CSV la segunda línea de sus celdas (por ejemplo "Categoría"). */
  detalle?: string;
}

export interface Celda {
  texto: string;
  /** Segunda línea, más suave. */
  detalle?: string;
  /** Valor para el CSV, si no es el mismo texto (por ejemplo, el monto sin "S/"). */
  csv?: string | number;
  alerta?: boolean;
}

export interface Fila {
  celdas: Celda[];
  /** Largo de su barra (0 a 100), en las tablas con barras. */
  barra?: number;
  /** Fila sin movimiento, por ejemplo un día sin ventas. */
  apagada?: boolean;
}

export interface Tabla {
  titulo: string;
  columnas: Columna[];
  filas: Fila[];
  /** Qué decir si no hay filas. */
  vacio: string;
  barras?: boolean;
}

export interface Hoja {
  datos: Dato[];
  tablas: Tabla[];
  notas?: string[];
  enlaces?: { texto: string; ruta: string }[];
}

function celdaCsv(valor: string | number): string {
  const texto = String(valor);
  return /[",\n]/.test(texto) ? `"${texto.replace(/"/g, '""')}"` : texto;
}

/** El informe como CSV: resumen y después cada tabla, con todas sus filas. */
export function csvHoja(titulo: string, periodo: string, hoja: Hoja): string {
  const fila = (valores: (string | number)[]): string => valores.map(celdaCsv).join(',') + '\r\n';
  let csv = fila([titulo, periodo]);
  for (const d of hoja.datos) {
    csv += fila([d.etiqueta, d.valor]);
  }
  for (const t of hoja.tablas) {
    csv += fila([]) + fila([t.titulo]);
    csv += fila(t.columnas.flatMap((c) => (c.detalle ? [c.titulo, c.detalle] : [c.titulo])));
    for (const f of t.filas) {
      csv += fila(
        t.columnas.flatMap((c, i) => {
          const celda = f.celdas[i];
          const valor = celda.csv ?? celda.texto;
          return c.detalle ? [valor, celda.detalle ?? ''] : [valor];
        }),
      );
    }
  }
  return csv;
}
