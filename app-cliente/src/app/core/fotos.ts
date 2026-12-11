/**
 * Achica una foto en el propio celular o computadora antes de subirla: el lado más largo queda en 1200 px y se guarda
 * como JPG. Así sube rápido aunque se tome con la cámara (que da fotos de varios MB) y la foto sale derecha (el
 * navegador aplica el giro con que la tomó el celular). El servidor igual la vuelve a revisar y achicar.
 */
export const LADO_MAXIMO_SUBIDA = 1200;

export async function achicarFoto(archivo: File, ladoMaximo = LADO_MAXIMO_SUBIDA): Promise<Blob> {
  let imagen: ImageBitmap;
  try {
    imagen = await createImageBitmap(archivo);
  } catch {
    throw new Error('No se pudo abrir esa foto. Prueba con una foto JPG o PNG.');
  }
  const escala = Math.min(1, ladoMaximo / Math.max(imagen.width, imagen.height));
  const ancho = Math.max(1, Math.round(imagen.width * escala));
  const alto = Math.max(1, Math.round(imagen.height * escala));
  const lienzo = document.createElement('canvas');
  lienzo.width = ancho;
  lienzo.height = alto;
  const contexto = lienzo.getContext('2d');
  if (!contexto) {
    throw new Error('Este navegador no puede preparar la foto. Prueba desde otro.');
  }
  // Fondo blanco: un PNG con partes transparentes no queda negro al pasarlo a JPG.
  contexto.fillStyle = '#fff';
  contexto.fillRect(0, 0, ancho, alto);
  contexto.drawImage(imagen, 0, 0, ancho, alto);
  imagen.close();
  return new Promise((resolver, rechazar) =>
    lienzo.toBlob(
      (blob) => (blob ? resolver(blob) : rechazar(new Error('No se pudo preparar la foto.'))),
      'image/jpeg',
      0.85,
    ),
  );
}
