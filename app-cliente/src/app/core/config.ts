import { environment } from '../../environments/environment';

// Dirección del backend. En desarrollo es localhost; en producción, la URL real
// (ver src/environments/environment.prod.ts).
export const API_URL = environment.apiUrl;

// Dominio base donde viven los restaurantes: demo.localhost -> restaurante "demo".
// En producción es el dominio real (ver src/environments/environment.prod.ts).
export const DOMINIO_BASE = environment.dominioBase;
