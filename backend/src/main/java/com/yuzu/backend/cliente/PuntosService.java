package com.yuzu.backend.cliente;

import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.restaurante.Sucursales;

/**
 * Los puntos de los clientes al cobrar y al anular una venta. Lo usa la caja, dentro de su propia transacción: o se
 * cobra y se mueven los puntos, o no se hace nada. El cliente se bloquea para que dos cobros no cambien su saldo a la
 * vez (siempre después de la caja y de la cuenta, en ese orden).
 */
@Service
public class PuntosService {

    private final ClienteRepository clientes;
    private final MovimientoPuntosRepository movimientos;
    private final ProgramaPuntosRepository programas;
    private final Sucursales sucursales;

    public PuntosService(ClienteRepository clientes, MovimientoPuntosRepository movimientos,
                         ProgramaPuntosRepository programas, Sucursales sucursales) {
        this.clientes = clientes;
        this.movimientos = movimientos;
        this.programas = programas;
        this.sucursales = sucursales;
    }

    /**
     * El programa de puntos del restaurante, o el de por defecto si nunca se configuró. Con varias sucursales es uno
     * solo para todas (se guarda con la principal).
     */
    public ProgramaPuntosDto programa(Long restauranteId) {
        return programas.findById(sucursales.cuentaClientes(restauranteId))
                .map(p -> new ProgramaPuntosDto(p.isActivo(), p.getSolesPorPunto(), p.getValorPunto()))
                .orElseGet(ProgramaPuntosDto::porDefecto);
    }

    /**
     * El cliente bloqueado. Si es de otro restaurante (que no sea una sucursal del mismo grupo), responde "no
     * encontrado".
     */
    public Cliente bloquear(Long clienteId, Long restauranteId) {
        return clientes.bloquearPorId(clienteId, sucursales.cuentaClientes(restauranteId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado"));
    }

    /** Al cobrar en una sucursal: resta lo canjeado y suma lo ganado, y deja constancia de cada cosa. */
    public void registrarCobro(Cliente cliente, Long sucursalId, Long pedidoId, Integer ticket, int canjeados,
                               int ganados, String operador) {
        LocalDateTime ahora = Tiempo.ahora();
        if (canjeados > 0) {
            mover(cliente, sucursalId, MovimientoPuntos.CANJEADOS, -canjeados, pedidoId, ticket, null, operador, ahora);
        }
        if (ganados > 0) {
            mover(cliente, sucursalId, MovimientoPuntos.GANADOS, ganados, pedidoId, ticket, null, operador, ahora);
        }
    }

    /**
     * Al anular una venta: se le quitan los puntos que ganó con ella y se le devuelven los que canjeó. El saldo puede
     * quedar negativo si ya había usado esos puntos (así queda claro que los debe).
     */
    public void revertirVenta(Long clienteId, Long restauranteId, Long pedidoId, Integer ticket, int ganados,
                              int canjeados, String operador) {
        int cambio = canjeados - ganados;
        if (clienteId == null || (ganados == 0 && canjeados == 0)) {
            return;
        }
        Cliente cliente = bloquear(clienteId, restauranteId);
        mover(cliente, restauranteId, MovimientoPuntos.ANULACION, cambio, pedidoId, ticket,
                "Se anuló la venta" + (ticket == null ? "" : " N.° " + ticket), operador, Tiempo.ahora());
    }

    /** Cambia el saldo y guarda el movimiento con el saldo que quedó (y en qué sucursal pasó). */
    void mover(Cliente cliente, Long sucursalId, String tipo, int puntos, Long pedidoId, Integer ticket, String motivo,
               String operador, LocalDateTime ahora) {
        cliente.setPuntos(cliente.getPuntos() + puntos);
        cliente.setActualizadoEn(ahora);
        clientes.save(cliente);

        MovimientoPuntos m = new MovimientoPuntos();
        m.setRestauranteId(cliente.getRestauranteId());
        m.setClienteId(cliente.getId());
        m.setSucursalId(sucursalId);
        m.setTipo(tipo);
        m.setPuntos(puntos);
        m.setSaldo(cliente.getPuntos());
        m.setPedidoId(pedidoId);
        m.setNumeroTicket(ticket);
        m.setMotivo(motivo);
        m.setRegistradoPor(operador);
        m.setCreadoEn(ahora);
        movimientos.save(m);
    }
}
