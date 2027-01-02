package com.yuzu.backend.plataforma;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.negocio.DatosNegocio;
import com.yuzu.backend.negocio.DatosNegocioRepository;
import com.yuzu.backend.negocio.ReglasNegocio;
import com.yuzu.backend.pago.Pago;
import com.yuzu.backend.pago.PagoRepository;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.HistorialRestaurantes;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;

/** Lo que se corrige desde la consola cuando algo se escribió mal. Nada se borra: queda quién y cuándo. */
@Service
public class CorreccionesService {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RestauranteRepository restaurantes;
    private final PlanRepository planes;
    private final PagoRepository pagos;
    private final CambioConsolaRepository cambios;
    private final DatosNegocioRepository datosNegocio;
    private final HistorialRestaurantes historial;
    private final PlataformaService plataforma;
    private final int diasGracia;

    public CorreccionesService(RestauranteRepository restaurantes, PlanRepository planes, PagoRepository pagos,
                               CambioConsolaRepository cambios, DatosNegocioRepository datosNegocio,
                               HistorialRestaurantes historial, PlataformaService plataforma,
                               @Value("${yuzu.suscripcion.dias-gracia:3}") int diasGracia) {
        this.restaurantes = restaurantes;
        this.planes = planes;
        this.pagos = pagos;
        this.cambios = cambios;
        this.datosNegocio = datosNegocio;
        this.historial = historial;
        this.plataforma = plataforma;
        this.diasGracia = diasGracia;
    }

    @Transactional(readOnly = true)
    public HistorialPagosDto historialDe(Long restauranteId) {
        restaurante(restauranteId);
        Map<Long, Plan> porId = planes.findAll().stream().collect(Collectors.toMap(Plan::getId, Function.identity()));
        List<Pago> todos = pagos.findByRestauranteIdOrderByIdDesc(restauranteId);
        Long ultimo = todos.stream().filter(p -> p.getAnuladoEn() == null).map(Pago::getId).findFirst().orElse(null);

        List<PagoConsolaDto> lista = todos.stream()
                .map(p -> new PagoConsolaDto(p.getId(), iso(p.getCreadoEn()), p.getPlanId(),
                        porId.get(p.getPlanId()).getNombre(), p.getMeses(), p.getMonto(), p.getMetodo(),
                        p.getReferencia() != null ? p.getReferencia() : p.getReferenciaAnulada(),
                        p.getRegistradoPor(), p.getVenceAntes().toString(), p.getVenceDespues().toString(),
                        esManual(p), esManual(p) && p.getId().equals(ultimo), iso(p.getAnuladoEn()), p.getAnuladoPor(),
                        p.getMotivoAnulacion(), iso(p.getCorregidoEn()), p.getCorregidoPor()))
                .toList();
        List<CambioConsolaDto> hechos = cambios.findTop30ByRestauranteIdOrderByIdDesc(restauranteId).stream()
                .map(c -> new CambioConsolaDto(iso(c.getCreadoEn()), c.getHechoPor(), c.getDetalle()))
                .toList();
        return new HistorialPagosDto(lista, hechos);
    }

    /** Corrige el último pago manual. Devuelve el restaurante si cambió de plan (para revisar su cobro automático). */
    @Transactional
    public Long corregir(Long pagoId, CorregirPagoRequest datos) {
        Pago pago = corregible(pagoId);
        Restaurante restaurante = restaurante(pago.getRestauranteId());

        String referencia = datos.referencia() == null || datos.referencia().isBlank() ? null : datos.referencia().trim();
        if (referencia != null && (!referencia.equals(pago.getReferencia()) || !datos.metodo().equals(pago.getMetodo()))
                && pagos.existsByMetodoAndReferencia(datos.metodo(), referencia)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese pago ya fue registrado");
        }

        List<String> que = new ArrayList<>();
        boolean cambiaPlan = !Objects.equals(datos.planId(), restaurante.getPlanId());
        if (cambiaPlan) {
            // Revisa los límites del plan nuevo y lo deja anotado.
            plataforma.cambiarPlan(restaurante.getId(), datos.planId());
        }
        if (!Objects.equals(datos.planId(), pago.getPlanId())) {
            que.add("plan " + nombrePlan(pago.getPlanId()) + " → " + nombrePlan(datos.planId()));
        }
        if (datos.meses() != pago.getMeses()) {
            que.add("meses " + pago.getMeses() + " → " + datos.meses());
        }
        BigDecimal monto = datos.monto().setScale(2, RoundingMode.HALF_UP);
        if (monto.compareTo(pago.getMonto()) != 0) {
            que.add("monto S/ " + pago.getMonto() + " → S/ " + monto);
        }
        if (!datos.metodo().equals(pago.getMetodo())) {
            que.add("método " + pago.getMetodo().toLowerCase() + " → " + datos.metodo().toLowerCase());
        }
        if (!Objects.equals(referencia, pago.getReferencia())) {
            que.add("número de operación");
        }
        if (que.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No cambiaste nada del pago");
        }

        LocalDate nuevo = ReglasCorrecciones.vencimiento(pago.getVenceAntes(), diaDe(pago), datos.meses());
        mover(restaurante, pago.getVenceDespues(), nuevo);

        pago.setPlanId(datos.planId());
        pago.setMeses(datos.meses());
        pago.setMonto(monto);
        pago.setMetodo(datos.metodo());
        pago.setReferencia(referencia);
        pago.setVenceDespues(nuevo);
        pago.setCorregidoEn(Tiempo.ahora());
        pago.setCorregidoPor(SesionActual.usuario());
        pagos.save(pago);
        anotar(restaurante.getId(), "Corrigió un pago: " + String.join(", ", que));
        return cambiaPlan ? restaurante.getId() : null;
    }

    /** Anula el último pago manual: el vencimiento vuelve a como estaba antes de registrarlo. */
    @Transactional
    public void anular(Long pagoId, String motivo) {
        Pago pago = corregible(pagoId);
        Restaurante restaurante = restaurante(pago.getRestauranteId());
        mover(restaurante, pago.getVenceDespues(), pago.getVenceAntes());

        pago.setAnuladoEn(Tiempo.ahora());
        pago.setAnuladoPor(SesionActual.usuario());
        pago.setMotivoAnulacion(motivo.trim());
        pago.setReferenciaAnulada(pago.getReferencia());
        pago.setReferencia(null);
        pagos.save(pago);
        anotar(restaurante.getId(), "Anuló un pago de S/ " + pago.getMonto() + ": " + motivo.trim());
    }

    @Transactional
    public void ajustarVencimiento(Long restauranteId, AjustarVencimientoRequest datos) {
        Restaurante restaurante = restaurante(restauranteId);
        LocalDate hoy = LocalDate.now(LIMA);
        if (datos.fecha().isBefore(hoy.minusYears(1)) || datos.fecha().isAfter(hoy.plusYears(3))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Revisa la fecha de vencimiento");
        }
        LocalDate antes = restaurante.getVenceEn();
        if (antes.equals(datos.fecha())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ya vence ese día");
        }
        mover(restaurante, antes, datos.fecha());
        anotar(restauranteId, "Cambió el vencimiento del " + antes.format(FECHA) + " al " + datos.fecha().format(FECHA)
                + ": " + datos.motivo().trim());
    }

    @Transactional
    public void editar(Long restauranteId, EditarRestauranteRequest datos) {
        Restaurante restaurante = restaurante(restauranteId);
        String nombre = datos.nombre().trim();
        String whatsapp = ReglasCorrecciones.whatsapp(datos.whatsapp());
        String ruc = ReglasNegocio.ruc(datos.ruc());
        DatosNegocio negocio = datosNegocio.findById(restauranteId).orElse(null);
        String rucAntes = negocio == null ? null : negocio.getRuc();

        List<String> que = new ArrayList<>();
        if (!nombre.equals(restaurante.getNombre())) {
            que.add("nombre «" + restaurante.getNombre() + "» → «" + nombre + "»");
        }
        if (!Objects.equals(ruc, rucAntes)) {
            que.add("RUC " + (rucAntes == null ? "(vacío)" : rucAntes) + " → " + (ruc == null ? "(vacío)" : ruc));
        }
        if (!Objects.equals(whatsapp, restaurante.getWhatsapp())) {
            que.add("WhatsApp");
        }

        restaurante.setNombre(nombre);
        restaurante.setWhatsapp(whatsapp);
        restaurantes.save(restaurante);
        if (negocio == null && ruc != null) {
            negocio = new DatosNegocio();
            negocio.setRestauranteId(restauranteId);
        }
        if (negocio != null) {
            negocio.setRuc(ruc);
            negocio.setActualizadoEn(Tiempo.ahora());
            datosNegocio.save(negocio);
        }
        if (!que.isEmpty()) {
            anotar(restauranteId, "Editó: " + String.join(", ", que));
        }
    }

    // ------------------------------------------------------------------ ayudas

    /** Cambia el vencimiento (si todavía es el que dejó el pago) y el estado que le toca. */
    private void mover(Restaurante restaurante, LocalDate esperado, LocalDate nuevo) {
        LocalDate antes = restaurante.getVenceEn();
        if (!antes.equals(esperado) || antes.equals(nuevo)) {
            // Si alguien cambió la fecha a mano después del pago, se respeta.
            return;
        }
        String estado = ReglasCorrecciones.estadoTras(restaurante.getEstado(), antes, nuevo, LocalDate.now(LIMA),
                diasGracia);
        if (!estado.equals(restaurante.getEstado())) {
            if ("SUSPENDIDO".equals(estado)) {
                historial.suspendido(restaurante.getId(), "Corrección de " + SesionActual.usuario());
            } else if ("SUSPENDIDO".equals(restaurante.getEstado())) {
                historial.reactivado(restaurante.getId(), "Corrección de " + SesionActual.usuario());
            }
        }
        restaurante.setVenceEn(nuevo);
        restaurante.setEstado(estado);
        restaurantes.save(restaurante);
    }

    private Pago corregible(Long pagoId) {
        Pago pago = pagos.findById(pagoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pago no encontrado"));
        if (!esManual(pago)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ese pago lo cobró Culqi: no se corrige desde aquí (la devolución se hace en el CulqiPanel)");
        }
        if (pago.getAnuladoEn() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese pago ya está anulado");
        }
        boolean hayMasNuevo = pagos.findByRestauranteIdOrderByIdDesc(pago.getRestauranteId()).stream()
                .anyMatch(p -> p.getAnuladoEn() == null && p.getId() > pago.getId());
        if (hayMasNuevo) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Solo se puede corregir el último pago. Anula primero los que están después.");
        }
        return pago;
    }

    private static boolean esManual(Pago p) {
        return !p.getRegistradoPor().startsWith("cliente:") && !p.getRegistradoPor().startsWith("webhook:");
    }

    private void anotar(Long restauranteId, String detalle) {
        cambios.save(new CambioConsola(restauranteId, detalle, SesionActual.usuario(), Tiempo.ahora()));
    }

    private static LocalDate diaDe(Pago pago) {
        return pago.getCreadoEn().atOffset(ZoneOffset.UTC).atZoneSameInstant(LIMA).toLocalDate();
    }

    private static String iso(java.time.LocalDateTime momento) {
        return momento == null ? null : Tiempo.iso(momento);
    }

    private String nombrePlan(Long id) {
        return planes.findById(id).map(Plan::getNombre).orElse("?");
    }

    private Restaurante restaurante(Long id) {
        return restaurantes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
    }
}
