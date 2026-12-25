package com.yuzu.backend.carta;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/**
 * Deja la foto de un plato lista para la carta: la abre (JPG o PNG), la achica a 900 px por el lado más largo y la
 * guarda como JPG. Así también se le quitan los datos ocultos de la foto original (por ejemplo, dónde se tomó).
 * Solo usa lo que trae Java: no hace falta ninguna librería aparte.
 */
public final class ProcesadorFotos {

    static final float CALIDAD = 0.82f;

    public record Foto(byte[] jpg, int ancho, int alto) {
    }

    private ProcesadorFotos() {
    }

    static Foto procesar(byte[] datos) {
        return procesar(datos, ReglasFotos.LADO_MAXIMO);
    }

    /** Igual, pero con otro tamaño máximo (por ejemplo, el logo del ticket es más chico que la foto de un plato). */
    public static Foto procesar(byte[] datos, int ladoMaximo) {
        ReglasFotos.exigirPeso(datos == null ? 0 : datos.length);
        BufferedImage original = leer(datos, ladoMaximo);
        int[] medidas = ReglasFotos.medidas(original.getWidth(), original.getHeight(), ladoMaximo);
        // Las medidas finales se calculan con la imagen ya leída (si se leyó 1 de cada N píxeles, ya viene más chica).
        BufferedImage achicada = new BufferedImage(medidas[0], medidas[1], BufferedImage.TYPE_INT_RGB);
        Graphics2D g = achicada.createGraphics();
        try {
            // Un PNG con fondo transparente queda sobre blanco (el JPG no tiene transparencia).
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, medidas[0], medidas[1]);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(original, 0, 0, medidas[0], medidas[1], null);
        } finally {
            g.dispose();
        }
        return new Foto(comoJpg(achicada), medidas[0], medidas[1]);
    }

    /** Abre la imagen revisando antes su tamaño en píxeles (sin abrirla entera). */
    private static BufferedImage leer(byte[] datos, int ladoMaximo) {
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(datos))) {
            if (entrada == null) {
                throw ReglasFotos.noEsFoto();
            }
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);
            if (!lectores.hasNext()) {
                throw ReglasFotos.noEsFoto();
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(entrada, true, true);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                ReglasFotos.exigirPixeles(ancho, alto);
                ImageReadParam parametros = lector.getDefaultReadParam();
                int cada = ReglasFotos.submuestreo(ancho, alto, ladoMaximo);
                if (cada > 1) {
                    parametros.setSourceSubsampling(cada, cada, 0, 0);
                }
                BufferedImage imagen = lector.read(0, parametros);
                if (imagen == null) {
                    throw ReglasFotos.noEsFoto();
                }
                return imagen;
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof org.springframework.web.server.ResponseStatusException conocido) {
                throw conocido;
            }
            throw ReglasFotos.noEsFoto();
        }
    }

    private static byte[] comoJpg(BufferedImage imagen) {
        ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ImageOutputStream destino = ImageIO.createImageOutputStream(salida)) {
            ImageWriteParam parametros = escritor.getDefaultWriteParam();
            parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parametros.setCompressionQuality(CALIDAD);
            escritor.setOutput(destino);
            escritor.write(null, new IIOImage(imagen, null, null), parametros);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar la foto como JPG", e);
        } finally {
            escritor.dispose();
        }
        return salida.toByteArray();
    }
}
