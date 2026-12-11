package com.yuzu.backend.pago;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.negocio.NegocioDto;
import com.yuzu.backend.negocio.NegocioService;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.suscripcion.SuscripcionService;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * El cobro automático del plan con una tarjeta guardada: Cliente + Tarjeta + Plan recurrente +
 * Suscripción de Culqi. Culqi cobra solo, cada mes, y avisa el resultado por webhook
 * (ver {@link #procesarWebhook}): el webhook es la única forma en que una renovación automática
 * llega a reflejarse en la suscripción del restaurante, también la primera vez.
 *
 * El webhook nunca se confía tal cual: antes de registrar un cobro, siempre se vuelve a consultar
 * la suscripción real en la API de Culqi (con la llave secreta).
 */
@Service
public class CulqiSuscripcionService {

    private static final Logger log = LoggerFactory.getLogger(CulqiSuscripcionService.class);

    /** interval_unit_time de Culqi: 3 = Mensual. */
    private static final int INTERVALO_MENSUAL = 3;

    private final CulqiClient culqi;
    private final CulqiSuscripcionRepository culqiSuscripciones;
    private final PlanRepository planes;
    private final RestauranteRepository restaurantes;
    private final UsuarioRepository usuarios;
    private final SuscripcionService suscripcion;
    private final NegocioService negocio;
    private final ObjectMapper objectMapper;

    public CulqiSuscripcionService(CulqiClient culqi,
                                   CulqiSuscripcionRepository culqiSuscripciones,
                                   PlanRepository planes,
                                   RestauranteRepository restaurantes,
                                   UsuarioRepository usuarios,
                                   SuscripcionService suscripcion,
                                   NegocioService negocio,
                                   ObjectMapper objectMapper) {
        this.culqi = culqi;
        this.culqiSuscripciones = culqiSuscripciones;
        this.planes = planes;
        this.restaurantes = restaurantes;
        this.usuarios = usuarios;
        this.suscripcion = suscripcion;
        this.negocio = negocio;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public SuscripcionCulqiDto estado() {
        Long restauranteId = SesionActual.restauranteId();
        return culqiSuscripciones.findById(restauranteId)
                .map(CulqiSuscripcionService::dto)
                .orElseGet(() -> new SuscripcionCulqiDto(false, null, null, null, null, null));
    }

    /**
     * Guarda la tarjeta y activa el cobro automático. Culqi valida la tarjeta con un cargo mínimo de
     * S/ 3.00 que devuelve de inmediato (no es un cobro real). Si el banco pide 3D Secure, lanza
     * {@link Requiere3DSException} y hay que reintentar con el resultado de Culqi3DS.
     *
     * Ojo: a propósito este método NO es una sola transacción. Lo que se crea en Culqi (el plan, la
     * tarjeta, la suscripción) no se puede deshacer si algo falla después, así que cada cosa se guarda
     * en nuestra base apenas se confirma en Culqi, para no perder esa referencia en un reintento.
     */
    public SuscripcionCulqiDto activar(ActivarSuscripcionRequest request) {
        if (!culqi.estaConfigurado()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "El pago en línea todavía no está disponible.");
        }

        Long restauranteId = SesionActual.restauranteId();
        Restaurante restaurante = restaurantes.findById(restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
        Plan plan = planes.findById(restaurante.getPlanId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan no encontrado"));

        String culqiPlanId = planCulqiId(plan);
        String customerId = clienteCulqiId(restauranteId, request.email());

        Map<String, Object> cuerpoTarjeta = new LinkedHashMap<>();
        cuerpoTarjeta.put("customer_id", customerId);
        cuerpoTarjeta.put("token_id", request.tokenId());
        cuerpoTarjeta.put("validate", true);
        if (request.authentication3DS() != null) {
            cuerpoTarjeta.put("authentication_3DS", mapaAutenticacion3DS(request.authentication3DS()));
        }

        RespuestaCulqi tarjetaResp = culqi.crearTarjeta(cuerpoTarjeta);
        if (tarjetaResp.necesitaAutenticacion3DS()) {
            throw new Requiere3DSException();
        }
        if (!"card".equals(tarjetaResp.texto("object"))) {
            log.warn("Culqi no guardó la tarjeta (http={}): {}", tarjetaResp.estado(), tarjetaResp.cuerpo());
            String motivo = tarjetaResp.mensajeUsuario();
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    motivo != null ? motivo : "No se pudo guardar la tarjeta. Prueba de nuevo o usa otra tarjeta.");
        }
        String cardId = tarjetaResp.texto("id");
        // El objeto se llama "source" en la respuesta de Culqi (no "token", como dice su propia guía).
        Map<?, ?> source = tarjetaResp.mapa("source");
        String ultimosCuatro = campo(source, "last_four");
        String marca = campo(source != null ? comoMapa(source.get("iin")) : null, "card_brand");

        Map<String, Object> cuerpoSuscripcion = new LinkedHashMap<>();
        cuerpoSuscripcion.put("card_id", cardId);
        cuerpoSuscripcion.put("plan_id", culqiPlanId);
        cuerpoSuscripcion.put("tyc", true);
        cuerpoSuscripcion.put("metadata", Map.of("restauranteId", String.valueOf(restauranteId)));

        RespuestaCulqi suscripcionResp = culqi.crearSuscripcion(cuerpoSuscripcion);
        if (!suscripcionResp.esExitosa()) {
            log.warn("Culqi no creó la suscripción (http={}): {}", suscripcionResp.estado(), suscripcionResp.cuerpo());
            String motivo = suscripcionResp.mensajeUsuario();
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    motivo != null ? motivo : "No se pudo activar el cobro automático. Inténtalo de nuevo.");
        }
        String suscripcionId = suscripcionResp.texto("id");
        log.info("Suscripción de Culqi creada: restaurante={} suscripcion={}", restauranteId, suscripcionId);

        CulqiSuscripcion fila = culqiSuscripciones.findById(restauranteId).orElseGet(() -> {
            CulqiSuscripcion nueva = new CulqiSuscripcion();
            nueva.setRestauranteId(restauranteId);
            return nueva;
        });
        fila.setCulqiCustomerId(customerId);
        fila.setCulqiCardId(cardId);
        fila.setMarcaTarjeta(marca);
        fila.setUltimosCuatro(ultimosCuatro);
        fila.setCulqiPlanId(culqiPlanId);
        fila.setCulqiSuscripcionId(suscripcionId);
        fila.setActiva(true);
        fila.setMonto(plan.getPrecioMensual());
        fila.setCanceladaMotivo(null);
        fila.setCanceladaEn(null);
        culqiSuscripciones.save(fila);

        return dto(fila);
    }

    /** Cancela el cobro automático. Culqi no vuelve a cobrar a partir de este momento. */
    @Transactional
    public SuscripcionCulqiDto cancelar() {
        Long restauranteId = SesionActual.restauranteId();
        CulqiSuscripcion fila = culqiSuscripciones.findById(restauranteId)
                .filter(CulqiSuscripcion::isActiva)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No tienes el cobro automático activado"));

        Cancelacion resultado = cancelarEnCulqi(fila.getCulqiSuscripcionId());
        if (resultado.resultado() == ResultadoCancelacion.FALLO) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo cancelar el cobro automático en Culqi"
                            + (resultado.mensajeCulqi() == null ? "" : " (Culqi dice: «" + resultado.mensajeCulqi() + "»)")
                            + ". Inténtalo de nuevo en unos minutos.");
        }
        fila.setActiva(false);
        // Si ya estaba cancelada en Culqi (por ejemplo, la canceló Culqi), se anota eso: el frontend lo explica.
        fila.setCanceladaMotivo(resultado.resultado() == ResultadoCancelacion.YA_ESTABA_CANCELADA
                ? CulqiSuscripcion.MOTIVO_CULQI : CulqiSuscripcion.MOTIVO_RESTAURANTE);
        fila.setCanceladaEn(Tiempo.ahora());
        culqiSuscripciones.save(fila);
        return dto(fila);
    }

    /**
     * Cancela el cobro automático de un restaurante porque cambió el precio de su plan o pasó a otro plan: Culqi
     * seguiría cobrando el monto anterior. En "Mi plan" se le pide activarlo de nuevo (con el precio nuevo).
     * Devuelve false si Culqi no lo canceló (queda activo y se puede reintentar desde la consola).
     */
    public ResultadoCancelacion cancelarPorCambio(Long restauranteId, String motivo) {
        CulqiSuscripcion fila = culqiSuscripciones.findById(restauranteId).filter(CulqiSuscripcion::isActiva).orElse(null);
        if (fila == null) {
            return ResultadoCancelacion.YA_ESTABA_CANCELADA;
        }
        if (!culqi.estaConfigurado()) {
            log.warn("Culqi no está configurado: no se pudo cancelar la suscripción {} (restaurante={})",
                    fila.getCulqiSuscripcionId(), restauranteId);
            return ResultadoCancelacion.FALLO;
        }
        ResultadoCancelacion resultado = cancelarEnCulqi(fila.getCulqiSuscripcionId()).resultado();
        if (resultado == ResultadoCancelacion.FALLO) {
            return resultado;
        }
        fila.setActiva(false);
        // Si Culqi ya la tenía cancelada, no fue por este cambio: se anota que la canceló Culqi.
        fila.setCanceladaMotivo(resultado == ResultadoCancelacion.CANCELADA ? motivo : CulqiSuscripcion.MOTIVO_CULQI);
        fila.setCanceladaEn(Tiempo.ahora());
        culqiSuscripciones.save(fila);
        log.info("Cobro automático {} ({}): restaurante={} suscripcion={}",
                resultado == ResultadoCancelacion.CANCELADA ? "cancelado" : "que ya estaba cancelado en Culqi, marcado",
                motivo, restauranteId, fila.getCulqiSuscripcionId());
        return resultado;
    }

    /** Qué pasó al pedirle a Culqi que cancele una suscripción. */
    public enum ResultadoCancelacion {
        /** Culqi la canceló. */
        CANCELADA,
        /** Culqi no la canceló porque ya no estaba cobrando (Cancelada o Vencida en Culqi). */
        YA_ESTABA_CANCELADA,
        /** No se pudo (Culqi respondió con error o no respondió): sigue cobrando. */
        FALLO
    }

    private record Cancelacion(ResultadoCancelacion resultado, String mensajeCulqi) {
    }

    /**
     * Le pide a Culqi que cancele la suscripción. Si Culqi no la cancela, se consulta cómo está: si Culqi ya la tiene
     * cancelada o vencida (por ejemplo, la canceló él mismo después de cobros rechazados y el aviso no llegó a YUZU,
     * como pasa al probar en tu PC sin un túnel), ya no cobra: eso también cuenta como cancelada.
     */
    private Cancelacion cancelarEnCulqi(String suscripcionId) {
        RespuestaCulqi resp;
        try {
            resp = culqi.cancelarSuscripcion(suscripcionId);
        } catch (RuntimeException e) {
            log.warn("No se pudo llamar a Culqi para cancelar la suscripción {}: {}", suscripcionId, e.toString());
            return new Cancelacion(ResultadoCancelacion.FALLO, null);
        }
        if (resp.esExitosa()) {
            return new Cancelacion(ResultadoCancelacion.CANCELADA, null);
        }
        log.warn("Culqi no canceló la suscripción {} (http={}): {}", suscripcionId, resp.estado(), resp.cuerpo());
        try {
            RespuestaCulqi consulta = culqi.obtenerSuscripcion(suscripcionId);
            Object status = consulta.cuerpo() == null ? null : consulta.cuerpo().get("status");
            if (consulta.esExitosa() && ReglasCulqiSuscripcion.yaNoCobra(status)) {
                log.info("La suscripción {} ya no cobra en Culqi (status={}): se marca cancelada", suscripcionId, status);
                return new Cancelacion(ResultadoCancelacion.YA_ESTABA_CANCELADA, null);
            }
            log.warn("La suscripción {} sigue en Culqi con status={}", suscripcionId, status);
        } catch (RuntimeException e) {
            log.warn("No se pudo consultar la suscripción {} en Culqi: {}", suscripcionId, e.toString());
        }
        String mensaje = resp.texto("merchant_message");
        return new Cancelacion(ResultadoCancelacion.FALLO, mensaje != null ? mensaje : resp.mensajeUsuario());
    }

    /** Los cobros automáticos activos de estos restaurantes. */
    @Transactional(readOnly = true)
    public List<CulqiSuscripcion> activasDe(Collection<Long> restauranteIds) {
        return restauranteIds.isEmpty() ? List.of() : culqiSuscripciones.findByRestauranteIdInAndActivaTrue(restauranteIds);
    }

    private static SuscripcionCulqiDto dto(CulqiSuscripcion f) {
        return new SuscripcionCulqiDto(f.isActiva(), f.getMarcaTarjeta(), f.getUltimosCuatro(),
                f.isActiva() ? null : f.getCanceladaMotivo(), f.getMonto(),
                f.isActiva() || f.getCanceladaEn() == null ? null : Tiempo.iso(f.getCanceladaEn()));
    }

    /**
     * Procesa un aviso del webhook. Nunca lanza una excepción hacia afuera: el webhook siempre debe
     * responder 200 para que Culqi no reintente de más.
     *
     * Ojo: la API de Culqi para "consultar un evento" (GET /v2/events/{id}) no encuentra los eventos
     * que manda el webhook en el entorno de prueba ("No existe el evento que intentas consultar"), así
     * que no se puede usar como verificación. En su lugar, para cualquier cosa que implique dinero
     * (registrar un cobro) siempre se vuelve a consultar la SUSCRIPCIÓN real en la API (eso sí
     * funciona): si alguien falsifica un aviso con un id de suscripción inventado, esa consulta no
     * encuentra nada y no pasa nada; si el id es real pero el aviso miente, lo que se registra sale de
     * la suscripción verdadera, nunca de lo que haya dicho el webhook.
     */
    @Transactional
    public void procesarWebhook(Map<String, Object> cuerpo) {
        try {
            String tipo = cuerpo == null ? null : campo(cuerpo, "type");
            if (tipo == null) {
                log.warn("Webhook de Culqi sin tipo: {}", cuerpo);
                return;
            }
            if (!tipo.startsWith("subscription.")) {
                log.info("Evento de Culqi ({}) no requiere acción", tipo);
                return;
            }

            String suscripcionId = idDeSuscripcion(cuerpo.get("data"));
            if (suscripcionId == null) {
                log.warn("El webhook ({}) no trae el id de la suscripción: {}", tipo, cuerpo);
                return;
            }

            switch (ReglasCulqiSuscripcion.accionParaEvento(tipo)) {
                case REGISTRAR_COBRO -> registrarCobroExitoso(suscripcionId);
                case COBRO_FALLIDO -> log.warn("Falló el cobro automático de la suscripción {}", suscripcionId);
                case CANCELAR -> marcarInactiva(suscripcionId);
                case NINGUNA -> log.info("Evento de suscripción {} ({}) no requiere acción", suscripcionId, tipo);
            }
        } catch (RuntimeException e) {
            log.error("No se pudo procesar el webhook de Culqi {}: {}", cuerpo, e.toString());
        }
    }

    /**
     * El id de la suscripción dentro de "data": a veces viene como el objeto mismo ("id"), y a veces
     * (en las pruebas que hicimos) como texto JSON anidado en "message.object.subsId". Se prueban los
     * dos casos porque Culqi no documenta este formato con claridad.
     */
    private String idDeSuscripcion(Object data) {
        Map<?, ?> mapa = comoMapaDeJson(data);
        if (mapa == null) {
            return null;
        }
        String directo = campo(mapa, "id");
        if (directo != null) {
            return directo;
        }
        Map<?, ?> mensaje = comoMapa(mapa.get("message"));
        Map<?, ?> objeto = mensaje != null ? comoMapa(mensaje.get("object")) : null;
        return campo(objeto, "subsId");
    }

    /** Igual que comoMapa, pero además intenta leer un texto como si fuera JSON. */
    private Map<?, ?> comoMapaDeJson(Object valor) {
        if (valor instanceof Map<?, ?> mapa) {
            return mapa;
        }
        if (valor instanceof String texto && !texto.isBlank()) {
            try {
                return objectMapper.readValue(texto, Map.class);
            } catch (RuntimeException e) {
                log.warn("No se pudo leer como JSON el campo 'data' del webhook: {}", texto);
                return null;
            }
        }
        return null;
    }

    private void registrarCobroExitoso(String suscripcionId) {
        RespuestaCulqi suscripcionResp = culqi.obtenerSuscripcion(suscripcionId);
        if (!suscripcionResp.esExitosa()) {
            log.error("No se pudo consultar la suscripción {} de Culqi", suscripcionId);
            return;
        }

        Map<?, ?> metadata = suscripcionResp.mapa("metadata");
        String restauranteIdTexto = campo(metadata, "restauranteId");
        if (restauranteIdTexto == null) {
            log.error("La suscripción {} no tiene restauranteId en sus metadatos", suscripcionId);
            return;
        }

        Map<?, ?> periodos = suscripcionResp.mapa("periods");
        Map<?, ?> cargo = periodos != null ? comoMapa(periodos.get("charges")) : null;
        String chargeId = campo(cargo, "charge_id");
        if (chargeId == null) {
            log.error("La suscripción {} no trae el id del cargo cobrado", suscripcionId);
            return;
        }

        Long restauranteId = Long.valueOf(restauranteIdTexto);
        // Lo que Culqi cobró de verdad es el monto con que se activó (puede no ser el precio de hoy del plan).
        BigDecimal montoCobrado = culqiSuscripciones.findByCulqiSuscripcionId(suscripcionId)
                .map(CulqiSuscripcion::getMonto).orElse(null);
        suscripcion.registrarPago(restauranteId, 1, "TARJETA", chargeId, "webhook:culqi", montoCobrado);
        log.info("Cobro automático registrado: restaurante={} suscripcion={} cargo={}",
                restauranteId, suscripcionId, chargeId);
    }

    private void marcarInactiva(String suscripcionId) {
        culqiSuscripciones.findByCulqiSuscripcionId(suscripcionId).ifPresent(f -> {
            // Si la cancelamos nosotros (cambio de precio, de plan o el restaurante), se respeta ese motivo.
            if (f.isActiva() || f.getCanceladaMotivo() == null) {
                f.setCanceladaMotivo(CulqiSuscripcion.MOTIVO_CULQI);
                f.setCanceladaEn(Tiempo.ahora());
            }
            f.setActiva(false);
            culqiSuscripciones.save(f);
            log.info("Suscripción de Culqi {} quedó cancelada (restaurante={})", suscripcionId, f.getRestauranteId());
        });
    }

    /** El plan recurrente de Culqi para este plan interno, creándolo la primera vez que hace falta. */
    private String planCulqiId(Plan plan) {
        if (plan.getCulqiPlanId() != null) {
            return plan.getCulqiPlanId();
        }

        String shortName = ReglasCulqiSuscripcion.nombreCortoPlan(plan.getCodigo(), plan.getPrecioMensual());
        long centimos = plan.getPrecioMensual().movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("name", "Yuzu - " + plan.getNombre());
        cuerpo.put("short_name", shortName);
        cuerpo.put("description", "Suscripción mensual al plan " + plan.getNombre() + " de Yuzu");
        cuerpo.put("amount", centimos);
        cuerpo.put("currency", "PEN");
        cuerpo.put("interval_unit_time", INTERVALO_MENSUAL);
        cuerpo.put("interval_count", 1);
        cuerpo.put("initial_cycles", Map.of(
                "count", 0, "has_initial_charge", false, "amount", 0, "interval_unit_time", INTERVALO_MENSUAL));

        RespuestaCulqi resp = culqi.crearPlanRecurrente(cuerpo);
        String id = resp.texto("id");

        // Puede haber quedado creado en Culqi de un intento anterior que no se alcanzó a guardar aquí
        // (por ejemplo, si después falló la tarjeta): en vez de fallar de nuevo, lo recuperamos.
        if (!resp.esExitosa() && mensajeIndicaQueYaExiste(resp)) {
            id = buscarPlanPorShortName(shortName);
        }

        if (id == null) {
            log.warn("Culqi no creó el plan recurrente (http={}): {}", resp.estado(), resp.cuerpo());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo preparar el cobro automático en Culqi. Inténtalo de nuevo.");
        }

        plan.setCulqiPlanId(id);
        planes.save(plan);
        return id;
    }

    private static boolean mensajeIndicaQueYaExiste(RespuestaCulqi resp) {
        String mensaje = resp.texto("merchant_message");
        return mensaje != null && mensaje.toLowerCase().contains("ya existe");
    }

    private String buscarPlanPorShortName(String shortName) {
        RespuestaCulqi resp = culqi.listarPlanesRecurrentes();
        if (!resp.esExitosa()) {
            return null;
        }
        Object datos = resp.cuerpo() == null ? null : resp.cuerpo().get("data");
        List<?> listaPlanes = datos instanceof List<?> lista ? lista : datos instanceof Map<?, ?> uno ? List.of(uno) : List.of();
        for (Object item : listaPlanes) {
            if (item instanceof Map<?, ?> mapa && shortName.equals(campo(mapa, "short_name"))) {
                return campo(mapa, "id");
            }
        }
        return null;
    }

    /** El cliente de Culqi del restaurante: reusa el que ya tenía guardado, o crea uno nuevo. */
    private String clienteCulqiId(Long restauranteId, String email) {
        return culqiSuscripciones.findById(restauranteId)
                .map(CulqiSuscripcion::getCulqiCustomerId)
                .orElseGet(() -> crearClienteCulqi(restauranteId, email));
    }

    private String crearClienteCulqi(Long restauranteId, String email) {
        Usuario admin = usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión no válida"));
        String[] nombre = ReglasCulqiSuscripcion.partirNombre(admin.getNombre());

        // Culqi exige dirección y teléfono para crear el cliente: sin esto no se puede activar el cobro automático.
        NegocioDto datosNegocio = negocio.datos(restauranteId);
        if (datosNegocio.direccion() == null || datosNegocio.telefono() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Para activar el cobro automático, primero completa la dirección y el teléfono en "
                            + "Configuración > Datos del negocio.");
        }

        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("first_name", nombre[0]);
        cuerpo.put("last_name", nombre[1]);
        cuerpo.put("email", email);
        cuerpo.put("address", datosNegocio.direccion());
        cuerpo.put("address_city", "Lima");
        cuerpo.put("country_code", "PE");
        cuerpo.put("phone_number", ReglasCulqiSuscripcion.telefonoCulqi(datosNegocio.telefono()));

        RespuestaCulqi resp = culqi.crearCliente(cuerpo);
        String id = resp.texto("id");
        if (!"customer".equals(resp.texto("object")) || id == null) {
            log.warn("Culqi no creó el cliente (http={}): {}", resp.estado(), resp.cuerpo());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "No se pudo registrar tus datos de pago en Culqi. Inténtalo de nuevo.");
        }
        return id;
    }

    private static Map<String, Object> mapaAutenticacion3DS(Autenticacion3DSRequest a) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("eci", a.eci());
        mapa.put("xid", a.xid());
        mapa.put("cavv", a.cavv());
        mapa.put("protocolVersion", a.protocolVersion());
        mapa.put("directoryServerTransactionId", a.directoryServerTransactionId());
        return mapa;
    }

    private static String campo(Map<?, ?> mapa, String clave) {
        if (mapa == null) {
            return null;
        }
        Object valor = mapa.get(clave);
        return valor == null ? null : valor.toString();
    }

    private static Map<?, ?> comoMapa(Object valor) {
        return valor instanceof Map<?, ?> mapa ? mapa : null;
    }
}
