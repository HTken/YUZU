package com.yuzu.backend.impresion;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yuzu.backend.carta.ProcesadorFotos;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.negocio.NegocioDto;
import com.yuzu.backend.negocio.NegocioService;

/**
 * Cómo salen la comanda, la precuenta y el ticket de cada restaurante, y el logo. El ancho y el mensaje del ticket
 * son los de "Datos del negocio" (un solo lugar donde se guardan).
 */
@Service
public class FormatosService {

    /** El lado más largo del logo guardado: en el papel ocupa como mucho unos 4 cm. */
    private static final int LADO_LOGO = 400;

    private final FormatoImpresionRepository formatos;
    private final LogoNegocioRepository logos;
    private final NegocioService negocio;

    public FormatosService(FormatoImpresionRepository formatos, LogoNegocioRepository logos, NegocioService negocio) {
        this.formatos = formatos;
        this.logos = logos;
        this.negocio = negocio;
    }

    @Transactional(readOnly = true)
    public FormatosDto todos() {
        Long restauranteId = SesionActual.restauranteId();
        return new FormatosDto(
                ReglasImpresion.DOCUMENTOS.stream().map(d -> formato(restauranteId, d)).toList(),
                logo(restauranteId),
                negocio.datos(restauranteId),
                ReglasImpresion.DOCUMENTOS.stream().map(FormatosService::porDefecto).toList());
    }

    /** El formato guardado o, si nunca se cambió, el de siempre. */
    @Transactional(readOnly = true)
    public Formato formato(Long restauranteId, String documento) {
        NegocioDto datos = ReglasImpresion.TICKET.equals(documento) ? negocio.datos(restauranteId) : null;
        Formato base = formatos.findByRestauranteIdAndDocumento(restauranteId, documento)
                .map(f -> new Formato(documento, f.getAnchoMm(), f.getLetra(), f.getCopias(),
                        f.getTitulo() == null ? tituloPorDefecto(documento) : f.getTitulo(), f.getMensaje(),
                        separar(f.getOcultos()), f.isAutomatica(),
                        f.getEstilos() == null ? estilosPorDefecto(documento) : separar(f.getEstilos()), f.getIgv()))
                .orElseGet(() -> porDefecto(documento));
        if (datos == null) {
            return base;
        }
        return new Formato(documento, datos.anchoTicketMm(), base.letra(), base.copias(), base.titulo(),
                datos.mensajeTicket(), base.ocultos(), base.automatica(), base.estilos(), base.igv());
    }

    static Formato porDefecto(String documento) {
        List<String> estilos = estilosPorDefecto(documento);
        return switch (documento) {
            case ReglasImpresion.COMANDA -> new Formato(documento, 80, "GRANDE", 1, tituloPorDefecto(documento), null,
                    List.of("NOMBRE_LOCAL", "PRECIO_OPCIONES", "PRECIO_UNITARIO", "TOTAL"), true, estilos, null);
            case ReglasImpresion.PRECUENTA -> new Formato(documento, 80, "NORMAL", 1, tituloPorDefecto(documento),
                    "Gracias por su preferencia", List.of("EN_LETRAS"), true, estilos, null);
            default -> new Formato(documento, 80, "NORMAL", 1, null, null, List.of(), true, estilos, null);
        };
    }

    /** De fábrica: en la comanda, la cabecera y los platos grandes; en los demás, el nombre del local y el total. */
    private static List<String> estilosPorDefecto(String documento) {
        return ReglasImpresion.COMANDA.equals(documento)
                ? List.of("CABECERA_GRANDE", "CABECERA_NEGRITA", "PRODUCTOS_GRANDE", "PRODUCTOS_NEGRITA")
                : List.of("NOMBRE_GRANDE", "NOMBRE_NEGRITA", "TOTAL_GRANDE", "TOTAL_NEGRITA");
    }

    private static String tituloPorDefecto(String documento) {
        return switch (documento) {
            case ReglasImpresion.COMANDA -> "COMANDA";
            case ReglasImpresion.PRECUENTA -> "PRECUENTA";
            default -> null;
        };
    }

    @Transactional
    public FormatosDto guardar(String documento, FormatoRequest request) {
        Long restauranteId = SesionActual.restauranteId();
        ReglasImpresion.documento(documento);

        // Se valida todo antes de tocar nada.
        int ancho = ReglasImpresion.ancho(request.anchoMm());
        String letra = ReglasImpresion.letra(request.letra());
        int copias = ReglasImpresion.copias(request.copias());
        String titulo = ReglasImpresion.texto(request.titulo(), ReglasImpresion.TITULO_MAXIMO, "El título");
        String mensaje = ReglasImpresion.texto(request.mensaje(), ReglasImpresion.MENSAJE_MAXIMO, "El mensaje");
        List<String> ocultos = ReglasImpresion.ocultos(documento, request.ocultos());
        List<String> estilos = request.estilos() == null ? null
                : ReglasImpresion.estilos(documento, request.estilos());
        BigDecimal igv = ReglasImpresion.igv(request.igv());

        FormatoImpresion fila = formatos.findByRestauranteIdAndDocumento(restauranteId, documento).orElseGet(() -> {
            FormatoImpresion nueva = new FormatoImpresion();
            nueva.setRestauranteId(restauranteId);
            nueva.setDocumento(documento);
            return nueva;
        });
        fila.setAnchoMm(ancho);
        fila.setLetra(letra);
        fila.setCopias(copias);
        fila.setTitulo(titulo);
        fila.setMensaje(mensaje);
        fila.setOcultos(String.join(",", ocultos));
        if (estilos != null) {
            fila.setEstilos(String.join(",", estilos));
        }
        fila.setIgv(igv);
        if (request.automatica() != null) {
            fila.setAutomatica(request.automatica());
        }
        formatos.save(fila);

        if (ReglasImpresion.TICKET.equals(documento)) {
            negocio.guardarPapelDelTicket(restauranteId, ancho, mensaje);
        }
        return todos();
    }

    /** El logo como "data:image/jpeg;base64,...", o null. */
    @Transactional(readOnly = true)
    public String logo(Long restauranteId) {
        return logos.findById(restauranteId)
                .map(l -> "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(l.getDatos()))
                .orElse(null);
    }

    @Transactional
    public LogoDto subirLogo(byte[] imagen) {
        Long restauranteId = SesionActual.restauranteId();
        ProcesadorFotos.Foto foto = ProcesadorFotos.procesar(imagen, LADO_LOGO);
        LogoNegocio logo = logos.findById(restauranteId).orElseGet(() -> {
            LogoNegocio nuevo = new LogoNegocio();
            nuevo.setRestauranteId(restauranteId);
            return nuevo;
        });
        logo.setDatos(foto.jpg());
        logo.setActualizadoEn(Tiempo.ahora());
        logos.saveAndFlush(logo);
        return new LogoDto(logo(restauranteId));
    }

    @Transactional
    public LogoDto quitarLogo() {
        logos.findById(SesionActual.restauranteId()).ifPresent(logos::delete);
        return new LogoDto(null);
    }

    private static List<String> separar(String texto) {
        return texto == null || texto.isBlank() ? List.of() : Arrays.asList(texto.split(","));
    }
}
