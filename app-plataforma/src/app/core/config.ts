import { environment } from '../../environments/environment';

// Dirección del backend. En desarrollo es localhost; en producción, la URL real
// (ver src/environments/environment.prod.ts).
export const API_URL = environment.apiUrl;

/** "https://miraflores.yuzusato.com/" (en tu PC, "http://miraflores.localhost:4200/"). */
export function direccionRestaurante(subdominio: string): string {
  return environment.urlRestaurante.replace('{sub}', subdominio);
}
