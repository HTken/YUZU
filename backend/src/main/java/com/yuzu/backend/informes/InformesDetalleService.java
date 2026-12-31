package com.yuzu.backend.informes;

import com.yuzu.backend.inventario.CostosInsumoService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yuzu.backend.caja.Turno;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.inventario.Insumo;
import com.yuzu.backend.inventario.InsumoRepository;
import com.yuzu.backend.restaurante.Restaurante;

/**
 * Los informes de detalle: canales, mozos, propinas, descuentos, anuladas, margen, kardex y cierres de caja. Solo
 * lectura y solo para el administrador. Con "todas" (el dueño) se junta lo de cada sucursal, con su nombre al lado.
 */
@Service
public class InformesDetalleService {

    /** Cuántos movimientos de inventario se muestran como máximo por sucursal. */
    static final int MAXIMO_KARDEX = 2000;

    private final InformesService informes;
    private final InformesRepositorio consultas;
    private final InsumoRepository insumos;

    private final CostosInsumoService costos;

    public InformesDetalleService(InformesService informes, InformesRepositorio consultas, InsumoRepository insumos,
                                  CostosInsumoService costos) {
        this.costos = costos;
        this.informes = informes;
        this.consultas = consultas;
        this.insumos = insumos;
    }

    @Transactional(readOnly = true)
    public DetalleDtos.Cuentas cuentas(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = InformesService.periodo(desde, hasta);
        List<Restaurante> alcance = informes.alcance(todas);

        List<FilasDetalle.Cuenta> todasLasCuentas = new ArrayList<>();
        List<DetalleDtos.Mozo> mozos = new ArrayList<>();
        List<DetalleDtos.PropinaMozo> propinasMozo = new ArrayList<>();
        List<DetalleDtos.Propina> propinas = new ArrayList<>();
        for (Restaurante r : alcance) {
            List<FilasDetalle.Cuenta> suyas = consultas.cuentasCobradas(r.getId(), periodo.inicioUtc(), periodo.finUtc());
            String sucursal = sucursal(r, alcance);
            todasLasCuentas.addAll(suyas);
            mozos.addAll(CalculosDetalle.mozos(sucursal, suyas));
            propinasMozo.addAll(CalculosDetalle.propinasPorMozo(sucursal, suyas));
            propinas.addAll(CalculosDetalle.detallePropinas(sucursal, suyas, consultas.nombresDeMesas(r.getId())));
        }
        mozos.sort(Comparator.comparing(DetalleDtos.Mozo::total).reversed());
        propinasMozo.sort(Comparator.comparing(DetalleDtos.PropinaMozo::total).reversed());
        propinas.sort(Comparator.comparing(DetalleDtos.Propina::cuando).reversed());

        return new DetalleDtos.Cuentas(periodo.desde().toString(), periodo.hasta().toString(),
                CalculosDetalle.canales(todasLasCuentas), mozos,
                new DetalleDtos.Propinas(CalculosDetalle.sumar(todasLasCuentas, FilasDetalle.Cuenta::propina),
                        propinasMozo,
                        CalculosDetalle.propinasPorMetodo(todasLasCuentas, InformesService.METODOS), propinas));
    }

    @Transactional(readOnly = true)
    public DetalleDtos.Descuentos descuentos(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = InformesService.periodo(desde, hasta);
        List<Restaurante> alcance = informes.alcance(todas);

        List<DetalleDtos.Descuento> lista = new ArrayList<>();
        for (Restaurante r : alcance) {
            lista.addAll(CalculosDetalle.descuentos(sucursal(r, alcance),
                    consultas.cuentasCobradas(r.getId(), periodo.inicioUtc(), periodo.finUtc()),
                    consultas.platosConDescuento(r.getId(), periodo.inicioUtc(), periodo.finUtc()),
                    consultas.nombresDeMesas(r.getId())));
        }
        lista.sort(Comparator.comparing(DetalleDtos.Descuento::cuando).reversed());
        return new DetalleDtos.Descuentos(periodo.desde().toString(), periodo.hasta().toString(),
                CalculosDetalle.sumar(lista, DetalleDtos.Descuento::descuento),
                (int) lista.stream().filter(DetalleDtos.Descuento::cortesia).count(), lista);
    }

    @Transactional(readOnly = true)
    public DetalleDtos.Anuladas anuladas(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = InformesService.periodo(desde, hasta);
        List<Restaurante> alcance = informes.alcance(todas);

        List<DetalleDtos.Anulada> lista = new ArrayList<>();
        for (Restaurante r : alcance) {
            Map<Long, String> mesas = consultas.nombresDeMesas(r.getId());
            Map<Long, BigDecimal> montos = consultas.montoSinCobrar(r.getId(), periodo.inicioUtc(), periodo.finUtc());
            for (FilasDetalle.Anulada a : consultas.anuladas(r.getId(), periodo.inicioUtc(), periodo.finUtc())) {
                BigDecimal monto = a.cobrada() ? a.totalCobrado() : montos.get(a.id());
                lista.add(new DetalleDtos.Anulada(sucursal(r, alcance), Tiempo.iso(a.cuando()), a.cobrada(), a.ticket(),
                        CalculosDetalle.lugar(a.tipo(), a.mesaId(), a.numeroOrden(), mesas), a.mozo(),
                        CalculosDetalle.dinero(monto), a.anuladaPor(), a.cobrada() ? a.motivo() : null));
            }
        }
        lista.sort(Comparator.comparing(DetalleDtos.Anulada::cuando).reversed());
        List<DetalleDtos.Anulada> cobradas = lista.stream().filter(DetalleDtos.Anulada::cobrada).toList();
        return new DetalleDtos.Anuladas(periodo.desde().toString(), periodo.hasta().toString(),
                lista.size() - cobradas.size(), cobradas.size(),
                CalculosDetalle.sumar(cobradas, DetalleDtos.Anulada::monto), lista);
    }

    @Transactional(readOnly = true)
    public DetalleDtos.Margen margen(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = InformesService.periodo(desde, hasta);
        List<Restaurante> alcance = informes.alcance(todas);

        List<DetalleDtos.MargenProducto> productos = new ArrayList<>();
        for (Restaurante r : alcance) {
            productos.addAll(CalculosDetalle.margen(
                    consultas.productos(r.getId(), periodo.inicioUtc(), periodo.finUtc()),
                    consultas.recetas(r.getId()),
                    costos.realPorUnidad(r.getId())));
        }
        return CalculosDetalle.resumenMargen(periodo.desde().toString(), periodo.hasta().toString(),
                CalculosDetalle.juntarMargen(productos));
    }

    @Transactional(readOnly = true)
    public DetalleDtos.Kardex kardex(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = InformesService.periodo(desde, hasta);
        List<Restaurante> alcance = informes.alcance(todas);

        boolean recortado = false;
        List<DetalleDtos.Movimiento> lista = new ArrayList<>();
        for (Restaurante r : alcance) {
            Map<Long, Insumo> porId = new HashMap<>();
            for (Insumo i : insumos.findByRestauranteIdOrderByNombreAsc(r.getId())) {
                porId.put(i.getId(), i);
            }
            List<FilasDetalle.Movimiento> filas =
                    consultas.kardex(r.getId(), periodo.inicioUtc(), periodo.finUtc(), MAXIMO_KARDEX + 1);
            if (filas.size() > MAXIMO_KARDEX) {
                recortado = true;
                filas = filas.subList(0, MAXIMO_KARDEX);
            }
            for (FilasDetalle.Movimiento m : filas) {
                Insumo i = porId.get(m.insumoId());
                lista.add(new DetalleDtos.Movimiento(sucursal(r, alcance), Tiempo.iso(m.cuando()),
                        i == null ? "Insumo " + m.insumoId() : i.getNombre(), i == null ? "UNIDAD" : i.getUnidad(),
                        m.tipo(), m.cantidad(), m.stockResultante(), m.costo(), m.nota(), m.por()));
            }
        }
        lista.sort(Comparator.comparing(DetalleDtos.Movimiento::cuando).reversed());
        return new DetalleDtos.Kardex(periodo.desde().toString(), periodo.hasta().toString(), recortado, lista);
    }

    @Transactional(readOnly = true)
    public DetalleDtos.Cierres cierres(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = InformesService.periodo(desde, hasta);
        List<Restaurante> alcance = informes.alcance(todas);

        BigDecimal sobrante = BigDecimal.ZERO;
        BigDecimal faltante = BigDecimal.ZERO;
        List<DetalleDtos.Cierre> lista = new ArrayList<>();
        for (Restaurante r : alcance) {
            for (Turno t : consultas.turnosCerrados(r.getId(), periodo.inicioUtc(), periodo.finUtc())) {
                BigDecimal diferencia = CalculosDetalle.dinero(t.getDiferencia());
                if (diferencia.signum() > 0) {
                    sobrante = sobrante.add(diferencia);
                } else {
                    faltante = faltante.add(diferencia.negate());
                }
                lista.add(new DetalleDtos.Cierre(sucursal(r, alcance), Tiempo.iso(t.getAbiertaEn()), t.getAbiertaPor(),
                        Tiempo.iso(t.getCerradaEn()), t.getCerradaPor(), t.getMontoInicial(), t.getTotalVentas(),
                        t.getNumVentas(), t.getTotalPropinas(), t.getEfectivoEsperado(), t.getEfectivoContado(),
                        t.getDiferencia(), t.getNotaCierre()));
            }
        }
        lista.sort(Comparator.comparing(DetalleDtos.Cierre::cerradaEn).reversed());
        return new DetalleDtos.Cierres(periodo.desde().toString(), periodo.hasta().toString(),
                CalculosDetalle.dinero(sobrante), CalculosDetalle.dinero(faltante), lista);
    }

    /** El nombre de la sucursal solo se pone cuando el informe junta varias. */
    private static String sucursal(Restaurante r, List<Restaurante> alcance) {
        return alcance.size() > 1 ? r.getNombre() : null;
    }
}
