package com.yuzu.backend.carta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** Con imágenes de verdad (creadas en la prueba): que se achiquen bien y que lo que no es foto se rechace. */
class ProcesadorFotosTest {

    @Test
    void unaFotoGrandeQuedaEnJpgDe900() throws IOException {
        BufferedImage imagen = new BufferedImage(2000, 1000, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = imagen.createGraphics();
        g.setColor(new Color(200, 30, 30));
        g.fillRect(0, 0, 1000, 1000);
        g.dispose(); // la mitad derecha queda transparente
        ProcesadorFotos.Foto foto = ProcesadorFotos.procesar(png(imagen));

        assertEquals(900, foto.ancho());
        assertEquals(450, foto.alto());
        BufferedImage leida = ImageIO.read(new ByteArrayInputStream(foto.jpg()));
        assertEquals(900, leida.getWidth());
        assertEquals(450, leida.getHeight());
        // JPG de verdad (empieza con FF D8) y lo transparente quedó blanco.
        assertEquals((byte) 0xFF, foto.jpg()[0]);
        assertEquals((byte) 0xD8, foto.jpg()[1]);
        Color derecha = new Color(leida.getRGB(800, 200));
        assertTrue(derecha.getRed() > 240 && derecha.getGreen() > 240 && derecha.getBlue() > 240);
        Color izquierda = new Color(leida.getRGB(100, 200));
        assertTrue(izquierda.getRed() > 150 && izquierda.getGreen() < 80);
    }

    @Test
    void unaFotoChicaNoSeAgranda() throws IOException {
        ProcesadorFotos.Foto foto = ProcesadorFotos.procesar(png(new BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB)));
        assertEquals(120, foto.ancho());
        assertEquals(80, foto.alto());
    }

    @Test
    void loQueNoEsFotoSeRechaza() {
        byte[] texto = "esto no es una foto".getBytes(StandardCharsets.UTF_8);
        assertTrue(assertThrows(ResponseStatusException.class, () -> ProcesadorFotos.procesar(texto)).getReason()
                .contains("no es una foto"));
        assertTrue(assertThrows(ResponseStatusException.class, () -> ProcesadorFotos.procesar(new byte[0])).getReason()
                .contains("Elige una foto"));
    }

    /** Un PNG que dice medir 20 000 × 20 000: se rechaza leyendo solo su cabecera, sin intentar abrirlo entero. */
    @Test
    void unaImagenGiganteSeRechazaSinAbrirla() throws IOException {
        byte[] trampa = cabeceraPng(20000, 20000);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> ProcesadorFotos.procesar(trampa));
        assertTrue(e.getReason().contains("50 megapíxeles"));
    }

    private static byte[] png(BufferedImage imagen) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);
        return salida.toByteArray();
    }

    private static byte[] cabeceraPng(int ancho, int alto) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        DataOutputStream datos = new DataOutputStream(salida);
        datos.write(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        ByteArrayOutputStream ihdr = new ByteArrayOutputStream();
        DataOutputStream cuerpo = new DataOutputStream(ihdr);
        cuerpo.writeBytes("IHDR");
        cuerpo.writeInt(ancho);
        cuerpo.writeInt(alto);
        cuerpo.write(new byte[] {8, 2, 0, 0, 0});
        byte[] bloque = ihdr.toByteArray();
        datos.writeInt(bloque.length - 4);
        datos.write(bloque);
        CRC32 crc = new CRC32();
        crc.update(bloque);
        datos.writeInt((int) crc.getValue());
        return salida.toByteArray();
    }
}
