/** Desarrollo local (lo que usa `ng serve`). Para producción ver environment.prod.ts. */
export const environment = {
  apiUrl: 'http://localhost:8080',
  /** La dirección de cada restaurante: {sub} es su subdominio. */
  urlRestaurante: 'http://{sub}.localhost:4200/',
};
