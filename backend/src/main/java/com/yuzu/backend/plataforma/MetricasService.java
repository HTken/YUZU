package com.yuzu.backend.plataforma;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.pago.CulqiSuscripcion;
import com.yuzu.backend.pago.CulqiSuscripcionRepository;
import com.yuzu.backend.pago.Pago;
import com.yuzu.backend.pago.PagoRepository;
import com.yuzu.backend.plan.Plan;
import com.yuzu.backend.plan.PlanRepository;
import com.yuzu.backend.restaurante.EventoRestaurante;
import com.yuzu.backend.restaurante.EventoRestauranteRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;

/** Las métricas del negocio YUZU (ingresos, restaurantes activos, altas y bajas) para la consola. */
@Service
public class MetricasService {

    private static final int DIAS_VENCEN_PRONTO = 7;
    private static final int BAJAS_RECIENTES = 10;

    private final RestauranteRepository restaurantes;
    private final PlanRepository planes;
    private final PagoRepository pagos;
    private final EventoRestauranteRepository eventos;
    private final CulqiSuscripcionRepository cobros;

    public MetricasService(RestauranteRepository restaurantes, PlanRepository planes, PagoRepository pagos,
                           EventoRestauranteRepository eventos, CulqiSuscripcionRepository cobros) {
        this.restaurantes = restaurantes;
        this.planes = planes;
        this.pagos = pagos;
        this.eventos = eventos;
        this.cobros = cobros;
    }

    /** Las métricas de los últimos {@code meses} meses (contando el actual): 6, 12 o 24; por defecto 12. */
    @Transactional(readOnly = true)
    public MetricasDto metricas(Integer meses) {
        int n = meses == null ? 12 : Math.max(1, Math.min(36, meses));
        YearMonth hasta = YearMonth.now(CalculosMetricas.LIMA);
        YearMonth desde = hasta.minusMonths(n - 1L);
        LocalDateTime inicioPeriodo = CalculosMetricas.finUtc(desde.minusMonths(1));
        LocalDate hoy = LocalDate.now(CalculosMetricas.LIMA);

        List<Restaurante> todos = restaurantes.findAll();
        Map<Long, Restaurante> porId = todos.stream().collect(Collectors.toMap(Restaurante::getId, Function.identity()));
        Map<Long, Plan> planesPorId = planes.findAll().stream().collect(Collectors.toMap(Plan::getId, Function.identity()));
        // Un pago anulado desde la consola no es ingreso ni cuenta como haber pagado.
        List<Pago> todosLosPagos = pagos.findAll().stream().filter(p -> p.getAnuladoEn() == null).toList();
        Set<Long> quePagaron = todosLosPagos.stream().map(Pago::getRestauranteId).collect(Collectors.toSet());
        List<EventoRestaurante> todosLosEventos = eventos.findAll();
        Set<Long> conCobroAutomatico = cobros.findAll().stream().filter(CulqiSuscripcion::isActiva)
                .map(CulqiSuscripcion::getRestauranteId).collect(Collectors.toSet());

        List<CalculosMetricas.Pago> pagosCalc = todosLosPagos.stream().filter(p -> p.getCreadoEn() != null)
                .map(p -> new CalculosMetricas.Pago(p.getCreadoEn(), p.getMonto(), p.getMetodo(), p.getRegistradoPor(),
                        p.getPlanId()))
                .toList();
        List<CalculosMetricas.Alta> altas = todos.stream().filter(r -> r.getCreadoEn() != null)
                .map(r -> new CalculosMetricas.Alta(r.getId(), r.getCreadoEn())).toList();
        List<CalculosMetricas.Evento> eventosCalc = todosLosEventos.stream()
                .map(e -> new CalculosMetricas.Evento(e.getRestauranteId(), e.getTipo(), e.getOcurridoEn())).toList();

        List<CalculosMetricas.Mes> serie = CalculosMetricas.serie(desde, hasta, altas, eventosCalc, pagosCalc);
        CalculosMetricas.Mes actual = serie.get(serie.size() - 1);
        BigDecimal ingresosMesAnterior = pagosCalc.stream()
                .filter(p -> CalculosMetricas.mesLima(p.creadoEn()).equals(hasta.minusMonths(1)))
                .map(CalculosMetricas.Pago::monto).reduce(BigDecimal.ZERO, BigDecimal::add);

        // Hoy: activos, en gracia, suspendidos, en prueba y lo que se cobra al mes.
        int activos = 0;
        int enGracia = 0;
        int suspendidos = 0;
        int enPrueba = 0;
        int clientesQuePagan = 0;
        BigDecimal mrr = BigDecimal.ZERO;
        Map<Long, int[]> conteoPorPlan = new HashMap<>();
        Map<Long, BigDecimal> mrrPorPlan = new HashMap<>();
        for (Restaurante r : todos) {
            boolean vigente = "ACTIVO".equals(r.getEstado()) || "EN_GRACIA".equals(r.getEstado());
            switch (r.getEstado()) {
                case "ACTIVO" -> activos++;
                case "EN_GRACIA" -> enGracia++;
                case "SUSPENDIDO" -> suspendidos++;
                default -> { }
            }
            if (!vigente) {
                continue;
            }
            int[] conteo = conteoPorPlan.computeIfAbsent(r.getPlanId(), k -> new int[2]);
            conteo[0]++;
            if (quePagaron.contains(r.getId())) {
                Plan plan = planesPorId.get(r.getPlanId());
                BigDecimal precio = plan == null ? BigDecimal.ZERO : plan.getPrecioMensual();
                clientesQuePagan++;
                conteo[1]++;
                mrr = mrr.add(precio);
                mrrPorPlan.merge(r.getPlanId(), precio, BigDecimal::add);
            } else {
                enPrueba++;
            }
        }

        // Lo que entró en el periodo, por plan y por canal.
        Map<Long, BigDecimal> ingresosPorPlan = new HashMap<>();
        Map<String, BigDecimal> montoPorCanal = new LinkedHashMap<>();
        Map<String, Integer> pagosPorCanal = new HashMap<>();
        for (CalculosMetricas.Pago p : pagosCalc) {
            if (p.creadoEn().isBefore(inicioPeriodo)) {
                continue;
            }
            ingresosPorPlan.merge(p.planId(), p.monto(), BigDecimal::add);
            String canal = CalculosMetricas.canal(p.metodo(), p.registradoPor());
            montoPorCanal.merge(canal, p.monto(), BigDecimal::add);
            pagosPorCanal.merge(canal, 1, Integer::sum);
        }
        List<MetricasDto.PorPlan> porPlan = planesPorId.values().stream()
                .sorted(Comparator.comparing(Plan::getPrecioMensual).thenComparing(Plan::getId))
                .map(p -> {
                    int[] c = conteoPorPlan.getOrDefault(p.getId(), new int[2]);
                    return new MetricasDto.PorPlan(p.getId(), p.getNombre(), p.getPrecioMensual(), p.isActivo(), c[0],
                            c[1], mrrPorPlan.getOrDefault(p.getId(), BigDecimal.ZERO),
                            ingresosPorPlan.getOrDefault(p.getId(), BigDecimal.ZERO));
                })
                .filter(p -> p.aLaVenta() || p.restaurantesActivos() > 0 || p.ingresosPeriodo().signum() > 0)
                .toList();
        List<MetricasDto.PorCanal> porCanal = montoPorCanal.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .map(e -> new MetricasDto.PorCanal(e.getKey(), e.getValue(), pagosPorCanal.get(e.getKey())))
                .toList();

        // Las últimas bajas y si ya se recuperaron.
        List<EventoRestaurante> ordenados = new ArrayList<>(todosLosEventos);
        ordenados.sort(Comparator.comparing(EventoRestaurante::getOcurridoEn).reversed());
        List<MetricasDto.Baja> bajasRecientes = new ArrayList<>();
        for (EventoRestaurante e : ordenados) {
            if (bajasRecientes.size() >= BAJAS_RECIENTES) {
                break;
            }
            if (!EventoRestaurante.SUSPENDIDO.equals(e.getTipo())) {
                continue;
            }
            Restaurante r = porId.get(e.getRestauranteId());
            if (r == null) {
                continue;
            }
            boolean recuperado = todosLosEventos.stream().anyMatch(o -> o.getRestauranteId().equals(r.getId())
                    && EventoRestaurante.REACTIVADO.equals(o.getTipo()) && o.getOcurridoEn().isAfter(e.getOcurridoEn()));
            Plan plan = planesPorId.get(r.getPlanId());
            bajasRecientes.add(new MetricasDto.Baja(r.getId(), r.getNombre(), plan == null ? "" : plan.getNombre(),
                    Tiempo.iso(e.getOcurridoEn()), e.getDetalle(), e.isAproximado(), recuperado, r.getEstado()));
        }

        // Los que vencen pronto (o ya están en gracia): lo que hay que cobrar a mano.
        List<MetricasDto.Vencimiento> vencenPronto = new ArrayList<>();
        BigDecimal porCobrar = BigDecimal.ZERO;
        for (Restaurante r : todos) {
            boolean enGraciaHoy = "EN_GRACIA".equals(r.getEstado());
            boolean vencePronto = "ACTIVO".equals(r.getEstado()) && !r.getVenceEn().isBefore(hoy)
                    && !r.getVenceEn().isAfter(hoy.plusDays(DIAS_VENCEN_PRONTO));
            if (!enGraciaHoy && !vencePronto) {
                continue;
            }
            Plan plan = planesPorId.get(r.getPlanId());
            BigDecimal precio = plan == null ? BigDecimal.ZERO : plan.getPrecioMensual();
            boolean automatico = conCobroAutomatico.contains(r.getId());
            if (!automatico) {
                porCobrar = porCobrar.add(precio);
            }
            vencenPronto.add(new MetricasDto.Vencimiento(r.getId(), r.getNombre(), plan == null ? "" : plan.getNombre(),
                    r.getVenceEn().toString(), (int) ChronoUnit.DAYS.between(hoy, r.getVenceEn()), r.getEstado(),
                    automatico, precio));
        }
        vencenPronto.sort(Comparator.comparing(MetricasDto.Vencimiento::venceEn));

        MetricasDto.Resumen resumen = new MetricasDto.Resumen(todos.size(), activos, enGracia, suspendidos, enPrueba,
                clientesQuePagan, mrr, conCobroAutomatico.size(), actual.ingresos(), ingresosMesAnterior,
                CalculosMetricas.variacion(actual.ingresos(), ingresosMesAnterior), actual.altas(), actual.bajas(),
                actual.recuperados(), actual.tasaBajas(), vencenPronto.size(), porCobrar);
        List<MetricasDto.Mes> mesesDto = serie.stream()
                .map(m -> new MetricasDto.Mes(m.mes().toString(), m.ingresos(), m.pagos(), m.altas(), m.bajas(),
                        m.recuperados(), m.activosAlCierre(), m.tasaBajas()))
                .toList();
        return new MetricasDto(Tiempo.iso(Tiempo.ahora()), resumen, mesesDto, porPlan, porCanal, bajasRecientes,
                vencenPronto);
    }
}
