import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

export interface Categoria {
  id: number;
  nombre: string;
  orden: number;
  activo: boolean;
  /** false para categorías como las bebidas: no aparecen en la pantalla de cocina. */
  pasaPorCocina: boolean;
  /** El área donde se prepara (0 = Cocina). */
  areaId: number;
  /** Cuántos productos tiene en total. */
  productos: number;
  productosActivos: number;
}

export interface CategoriaRequest {
  nombre: string;
  orden: number;
  activo: boolean;
  pasaPorCocina: boolean;
  /** 0 = Cocina. */
  areaId?: number;
}

export interface Producto {
  id: number;
  categoriaId: number;
  categoria: string;
  nombre: string;
  descripcion: string | null;
  /** Lo que vale HOY (si cambia según el día). */
  precio: number;
  /** De lunes a domingo, o null si vale lo mismo todos los días. */
  preciosDia?: number[] | null;
  activo: boolean;
  /** La ruta de su foto en la API (/api/fotos/...), o null si no tiene (o el servidor es de antes de la carta QR). */
  foto?: string | null;
}

export interface ProductoRequest {
  categoriaId: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  /** De lunes a domingo; null = "precio" todos los días. */
  preciosDia: number[] | null;
  activo: boolean;
}

/** Lo que se copió de la carta de otra sucursal (Mejora 12); aviso: lo que no se copió y por qué, o null. */
export interface CopiaCarta {
  desde: string;
  categorias: number;
  productos: number;
  fotos: number;
  insumos: number;
  recetas: number;
  gruposDeOpciones: number;
  aviso: string | null;
}

/** Carta del restaurante. El restaurante lo decide el servidor según tu sesión, nunca se envía desde aquí. */
@Injectable({ providedIn: 'root' })
export class CatalogoApi {
  private readonly http = inject(HttpClient);
  private readonly urlCategorias = `${API_URL}/api/categorias`;
  private readonly urlProductos = `${API_URL}/api/productos`;

  categorias(): Observable<Categoria[]> {
    return this.http.get<Categoria[]>(this.urlCategorias);
  }

  crearCategoria(datos: CategoriaRequest): Observable<Categoria> {
    return this.http.post<Categoria>(this.urlCategorias, datos);
  }

  actualizarCategoria(id: number, datos: CategoriaRequest): Observable<Categoria> {
    return this.http.put<Categoria>(`${this.urlCategorias}/${id}`, datos);
  }

  productos(): Observable<Producto[]> {
    return this.http.get<Producto[]>(this.urlProductos);
  }

  crearProducto(datos: ProductoRequest): Observable<Producto> {
    return this.http.post<Producto>(this.urlProductos, datos);
  }

  actualizarProducto(id: number, datos: ProductoRequest): Observable<Producto> {
    return this.http.put<Producto>(`${this.urlProductos}/${id}`, datos);
  }

  /** Sube (o cambia) la foto de un plato. Solo el administrador. */
  subirFoto(id: number, foto: Blob): Observable<{ foto: string | null }> {
    const datos = new FormData();
    datos.append('foto', foto, 'foto.jpg');
    return this.http.post<{ foto: string | null }>(`${this.urlProductos}/${id}/foto`, datos);
  }

  quitarFoto(id: number): Observable<{ foto: string | null }> {
    return this.http.delete<{ foto: string | null }>(`${this.urlProductos}/${id}/foto`);
  }

  /** Copia aquí la carta de otra sucursal (solo el dueño de varias sucursales). */
  copiarCarta(desdeRestauranteId: number, insumosYRecetas: boolean): Observable<CopiaCarta> {
    return this.http.post<CopiaCarta>(`${this.urlProductos}/copiar-carta`, { desdeRestauranteId, insumosYRecetas });
  }
}
