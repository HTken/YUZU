package com.yuzu.backend.informes;

import com.yuzu.backend.usuario.UsuarioRepository;

import com.yuzu.backend.usuario.Usuario;

import com.yuzu.backend.restaurante.Sucursales;

import com.yuzu.backend.restaurante.RestauranteRepository;

import com.yuzu.backend.restaurante.Restaurante;

import java.util.ArrayList;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.caja.PagoPedido;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.inventario.Insumo;
import com.yuzu.backend.inventario.InsumoRepository;

/**
 * Informes de ventas e insumos. Solo lectura. El restaurante sale siempre del token, nunca de lo que
 * envía el navegador; el acceso es solo del administrador (ver SecurityConfig).
 */
@Service
public class InformesService {

    /** El orden en que se muestran los métodos de pago. */
    private static final List<String> METODOS = List.of(
            PagoPedido.EFECTIVO, PagoPedido.YAPE, PagoPedido.PLIN, PagoPedido.TARJETA);

    private final InformesRepositorio consultas;
    private final InsumoRepository insumos;
    private final RestauranteRepository restaurantes;
    private final UsuarioRepository usuarios;
    private final Sucursales sucursales;

    public InformesService(InformesRepositorio consultas, InsumoRepository insumos, RestauranteRepository restaurantes,
                           UsuarioRepository usuarios, Sucursales sucursales) {
        this.consultas = consultas;
        this.insumos = insumos;
        this.restaurantes = restaurantes;
        this.usuarios = usuarios;
        this.sucursales = sucursales;
    }

    @Transactional(readOnly = true)
    public InformeVentasDto ventas(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = periodo(desde, hasta);
        List<Restaurante> alcance = alcance(todas);

        List<VentaFila> filas = new ArrayList<>();
        BigDecimal descuentos = BigDecimal.ZERO;
        BigDecimal propinas = BigDecimal.ZERO;
        int cuentasAnuladas = 0;
        int ventasAnuladas = 0;
        List<MetodoFila> metodos = new ArrayList<>();
        List<ProductoFila> productos = new ArrayList<>();
        List<VentasSucursalDto> porSucursal = new ArrayList<>();
        for (Restaurante r : alcance) {
            Long id = r.getId();
            List<VentaFila> deEsta = consultas.ventas(id, periodo.inicioUtc(), periodo.finUtc());
            ExtrasFila extras = consultas.extras(id, periodo.inicioUtc(), periodo.finUtc());
            filas.addAll(deEsta);
            descuentos = descuentos.add(extras.descuentos());
            propinas = propinas.add(extras.propinas());
            cuentasAnuladas += (int) consultas.cuentasAnuladas(id, periodo.inicioUtc(), periodo.finUtc());
            ventasAnuladas += (int) consultas.ventasAnuladas(id, periodo.inicioUtc(), periodo.finUtc());
            metodos.addAll(consultas.metodos(id, periodo.inicioUtc(), periodo.finUtc()));
            productos.addAll(consultas.productos(id, periodo.inicioUtc(), periodo.finUtc()));
            BigDecimal totalEsta = CalculosInforme.total(deEsta);
            porSucursal.add(new VentasSucursalDto(id, r.getNombre(), deEsta.size(), totalEsta,
                    CalculosInforme.ticketPromedio(totalEsta, deEsta.size()),
                    extras.descuentos().setScale(2, RoundingMode.HALF_UP),
                    extras.propinas().setScale(2, RoundingMode.HALF_UP), null));
        }

        BigDecimal total = CalculosInforme.total(filas);
        int ventas = filas.size();
        if (alcance.size() > 1) {
            metodos = CalculosSucursales.juntarMetodos(metodos);
            productos = CalculosSucursales.juntarProductos(productos);
            porSucursal = porSucursal.stream()
                    .map(v -> new VentasSucursalDto(v.restauranteId(), v.nombre(), v.ventas(), v.total(),
                            v.ticketPromedio(), v.descuentos(), v.propinas(), CalculosSucursales.parte(v.total(), total)))
                    .toList();
        } else {
            porSucursal = List.of();
        }

        return new InformeVentasDto(
                periodo.desde().toString(),
                periodo.hasta().toString(),
                periodo.dias(),
                ventas,
                total,
                CalculosInforme.ticketPromedio(total, ventas),
                descuentos.setScale(2, RoundingMode.HALF_UP),
                propinas.setScale(2, RoundingMode.HALF_UP),
                cuentasAnuladas,
                ventasAnuladas,
                CalculosInforme.porDia(filas, periodo),
                CalculosInforme.porMetodo(metodos, METODOS),
                CalculosInforme.productos(productos),
                porSucursal);
    }

    @Transactional(readOnly = true)
    public InformeInsumosDto insumos(String desde, String hasta, boolean todas) {
        PeriodoInforme periodo = periodo(desde, hasta);
        List<Restaurante> alcance = alcance(todas);

        List<InsumoPeriodoDto> lista = new ArrayList<>();
        for (Restaurante r : alcance) {
            List<MovimientoFila> movimientos = consultas.movimientos(r.getId(), periodo.inicioUtc(), periodo.finUtc());
            Map<Long, InsumoInfo> info = new HashMap<>();
            for (Insumo i : insumos.findByRestauranteIdOrderByNombreAsc(r.getId())) {
                info.put(i.getId(), new InsumoInfo(i.getNombre(), i.getUnidad()));
            }
            lista.addAll(CalculosInforme.insumos(movimientos, info));
        }
        if (alcance.size() > 1) {
            lista = CalculosSucursales.juntarInsumos(lista);
        }
        return new InformeInsumosDto(
                periodo.desde().toString(),
                periodo.hasta().toString(),
                CalculosInforme.compras(lista),
                CalculosInforme.conFaltante(lista),
                lista,
                alcance.size() > 1 ? alcance.stream().map(Restaurante::getNombre).toList() : List.of());
    }

    /**
     * De qué sucursales es el informe: la de la sesión o, con "todas", todas las del grupo. Eso último solo lo ve el
     * dueño (un administrador que entra a todas las sucursales); para otro es un error.
     */
    private List<Restaurante> alcance(boolean todas) {
        Long restauranteId = SesionActual.restauranteId();
        if (!todas) {
            return List.of(restaurantes.findById(restauranteId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado")));
        }
        Usuario usuario = usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vuelve a iniciar sesión."));
        List<Restaurante> accesibles = sucursales.accesibles(usuario);
        if (accesibles.size() < 2) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "El informe de todas las sucursales es solo para quien entra a todas ellas (el dueño).");
        }
        return accesibles;
    }

    private static PeriodoInforme periodo(String desde, String hasta) {
        try {
            return PeriodoInforme.de(desde, hasta);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}
