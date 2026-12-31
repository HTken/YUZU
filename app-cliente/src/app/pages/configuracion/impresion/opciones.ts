/** Lo que se puede elegir en cada documento: los datos que salen y las secciones que pueden ir grandes o en negrita. */
import { Documento } from '../../../core/impresion.api';

export interface Grupo {
  titulo: string;
  campos: { id: string; nombre: string }[];
}

const NEGOCIO: Grupo = {
  titulo: 'Datos del negocio',
  campos: [
    { id: 'LOGO', nombre: 'Logo' },
    { id: 'NOMBRE_COMERCIAL', nombre: 'Nombre comercial' },
    { id: 'RAZON_SOCIAL', nombre: 'Razón social' },
    { id: 'RUC', nombre: 'RUC' },
    { id: 'DIRECCION', nombre: 'Dirección' },
    { id: 'TELEFONO', nombre: 'Teléfono' },
  ],
};

const CLIENTE: Grupo = {
  titulo: 'Cliente (frecuente, para llevar o delivery)',
  campos: [
    { id: 'CLIENTE', nombre: 'Nombre' },
    { id: 'CLIENTE_DNI', nombre: 'DNI' },
    { id: 'CLIENTE_TELEFONO', nombre: 'Teléfono' },
    { id: 'CLIENTE_DIRECCION', nombre: 'Dirección' },
    { id: 'CLIENTE_REFERENCIA', nombre: 'Referencia' },
  ],
};

const PLATOS: Grupo = {
  titulo: 'Platos y total',
  campos: [
    { id: 'NOTAS', nombre: 'Notas de cada plato' },
    { id: 'OPCIONES', nombre: 'Toppings y opciones' },
    { id: 'PRECIO_OPCIONES', nombre: 'Precio de cada topping' },
    { id: 'PRECIO_UNITARIO', nombre: 'Precio por unidad' },
    { id: 'EN_LETRAS', nombre: 'Total en letras' },
  ],
};

const DISENO: Grupo = { titulo: 'Diseño', campos: [{ id: 'LINEAS', nombre: 'Líneas separadoras' }] };

export const GRUPOS: Record<Documento, Grupo[]> = {
  COMANDA: [
    {
      titulo: 'Cabecera',
      campos: [
        { id: 'NOMBRE_LOCAL', nombre: 'Nombre del local' },
        { id: 'NUMERO', nombre: 'Número de comanda' },
        { id: 'HORA', nombre: 'Fecha y hora' },
        { id: 'SALON', nombre: 'Salón' },
        { id: 'MOZO', nombre: 'Mozo' },
      ],
    },
    {
      titulo: 'Para llevar y delivery',
      campos: [
        { id: 'CLIENTE', nombre: 'Nombre del cliente' },
        { id: 'TELEFONO', nombre: 'Teléfono' },
        { id: 'DIRECCION', nombre: 'Dirección y referencia' },
        { id: 'OBSERVACION', nombre: 'Observación del pedido' },
      ],
    },
    {
      titulo: 'Platos',
      campos: [
        { id: 'CATEGORIAS', nombre: 'Agrupar por categoría' },
        { id: 'NOTAS', nombre: 'Notas de cada plato' },
        { id: 'OPCIONES', nombre: 'Toppings y opciones' },
        { id: 'PRECIO_OPCIONES', nombre: 'Precio de cada topping' },
        { id: 'PRECIO_UNITARIO', nombre: 'Precio unitario' },
        { id: 'TOTAL', nombre: 'Total de lo pedido' },
      ],
    },
    {
      titulo: 'Diseño',
      campos: [
        { id: 'LINEAS_CABECERA', nombre: 'Líneas en la cabecera (═══)' },
        { id: 'LINEAS_FINAL', nombre: 'Líneas al final (___ y ***)' },
      ],
    },
  ],
  PRECUENTA: [
    NEGOCIO,
    {
      titulo: 'Datos de la atención',
      campos: [
        { id: 'ATENCION', nombre: 'Salón y mesa, o tipo de pedido' },
        { id: 'HORA', nombre: 'Fecha y hora' },
        { id: 'MOZO', nombre: 'Quién atiende' },
      ],
    },
    CLIENTE,
    PLATOS,
    DISENO,
  ],
  TICKET: [
    NEGOCIO,
    {
      titulo: 'Datos de la venta',
      campos: [
        { id: 'ATENCION', nombre: 'Salón y mesa, o tipo de pedido' },
        { id: 'HORA', nombre: 'Fecha y hora' },
        { id: 'MOZO', nombre: 'Quién atendió' },
        { id: 'CAJERO', nombre: 'Quién cobró' },
        { id: 'PUNTOS', nombre: 'Puntos ganados' },
      ],
    },
    CLIENTE,
    PLATOS,
    DISENO,
  ],
};

const SECCIONES_VENTA = [
  { id: 'NOMBRE', nombre: 'Nombre del local' },
  { id: 'DATOS', nombre: 'Datos de la venta y del cliente' },
  { id: 'PRODUCTOS', nombre: 'Platos' },
  { id: 'TOTAL', nombre: 'Total' },
];

export const SECCIONES: Record<Documento, { id: string; nombre: string }[]> = {
  COMANDA: [
    { id: 'CABECERA', nombre: 'Área, mesa y número' },
    { id: 'DATOS', nombre: 'Datos del pedido' },
    { id: 'PRODUCTOS', nombre: 'Platos' },
    { id: 'NOTAS', nombre: 'Notas de los platos' },
  ],
  PRECUENTA: SECCIONES_VENTA,
  TICKET: SECCIONES_VENTA,
};
