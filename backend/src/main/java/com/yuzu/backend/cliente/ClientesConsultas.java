package com.yuzu.backend.cliente;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Lo que consumió cada cliente. Siempre filtra por restaurante y solo cuenta las ventas cobradas (PAGADO): las
 * anuladas no suman.
 */
@Repository
public class ClientesConsultas {

    private static final String PAGADO = "PAGADO";
    private static final String ANULADO = "ANULADO";

    @PersistenceContext
    private EntityManager em;

    /** Visitas, gasto total y última visita de cada cliente de la lista. */
    public List<EstadisticaClienteFila> estadisticas(Long restauranteId, Collection<Long> clientes) {
        if (clientes.isEmpty()) {
            return List.of();
        }
        return em.createQuery("""
                select new com.yuzu.backend.cliente.EstadisticaClienteFila(
                    p.clienteId, count(p), sum(p.totalCobrado), max(p.cerradoEn))
                from Pedido p
                where p.restauranteId = :restauranteId
                  and p.clienteId in :clientes
                  and p.estado = :estado
                group by p.clienteId
                """, EstadisticaClienteFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("clientes", clientes)
                .setParameter("estado", PAGADO)
                .getResultList();
    }

    /** Las últimas ventas del cliente, de la más reciente a la más antigua. */
    public List<VisitaClienteFila> visitas(Long restauranteId, Long clienteId, int maximo) {
        return em.createQuery("""
                select new com.yuzu.backend.cliente.VisitaClienteFila(
                    p.id, p.numeroTicket, p.cerradoEn, m.nombre, p.totalCobrado, p.puntosGanados, p.puntosCanjeados,
                    p.tipo, p.numeroOrden)
                from Pedido p
                left join Mesa m on m.id = p.mesaId and m.restauranteId = p.restauranteId
                where p.restauranteId = :restauranteId
                  and p.clienteId = :clienteId
                  and p.estado = :estado
                order by p.cerradoEn desc
                """, VisitaClienteFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("clienteId", clienteId)
                .setParameter("estado", PAGADO)
                .setMaxResults(maximo)
                .getResultList();
    }

    /** Los platos que más pide (unidades en todas sus ventas cobradas, sin los anulados). */
    public List<FavoritoClienteFila> favoritos(Long restauranteId, Long clienteId, int maximo) {
        return em.createQuery("""
                select new com.yuzu.backend.cliente.FavoritoClienteFila(max(i.nombre), sum(i.cantidad))
                from PedidoItem i
                join Pedido p on p.id = i.pedidoId and p.restauranteId = i.restauranteId
                where i.restauranteId = :restauranteId
                  and p.clienteId = :clienteId
                  and p.estado = :estado
                  and i.estado <> :anulado
                group by i.productoId
                order by sum(i.cantidad) desc
                """, FavoritoClienteFila.class)
                .setParameter("restauranteId", restauranteId)
                .setParameter("clienteId", clienteId)
                .setParameter("estado", PAGADO)
                .setParameter("anulado", ANULADO)
                .setMaxResults(maximo)
                .getResultList();
    }
}
