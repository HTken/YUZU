package com.yuzu.backend.cliente;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Lo que consumió cada cliente. Siempre filtra por los restaurantes del grupo del cliente (los clientes se comparten
 * entre sucursales: ver Mejora 12) y solo cuenta las ventas cobradas (PAGADO): las anuladas no suman.
 */
@Repository
public class ClientesConsultas {

    private static final String PAGADO = "PAGADO";
    private static final String ANULADO = "ANULADO";

    @PersistenceContext
    private EntityManager em;

    /** Visitas, gasto total y última visita de cada cliente de la lista. */
    public List<EstadisticaClienteFila> estadisticas(Collection<Long> restaurantes, Collection<Long> clientes) {
        if (clientes.isEmpty()) {
            return List.of();
        }
        return em.createQuery("""
                select new com.yuzu.backend.cliente.EstadisticaClienteFila(
                    p.clienteId, count(p), sum(p.totalCobrado), max(p.cerradoEn))
                from Pedido p
                where p.restauranteId in :restaurantes
                  and p.clienteId in :clientes
                  and p.estado = :estado
                group by p.clienteId
                """, EstadisticaClienteFila.class)
                .setParameter("restaurantes", restaurantes)
                .setParameter("clientes", clientes)
                .setParameter("estado", PAGADO)
                .getResultList();
    }

    /** Las últimas ventas del cliente, de la más reciente a la más antigua. */
    public List<VisitaClienteFila> visitas(Collection<Long> restaurantes, Long clienteId, int maximo) {
        return em.createQuery("""
                select new com.yuzu.backend.cliente.VisitaClienteFila(
                    p.id, p.numeroTicket, p.cerradoEn, m.nombre, p.totalCobrado, p.puntosGanados, p.puntosCanjeados,
                    p.tipo, p.numeroOrden, p.restauranteId)
                from Pedido p
                left join Mesa m on m.id = p.mesaId and m.restauranteId = p.restauranteId
                where p.restauranteId in :restaurantes
                  and p.clienteId = :clienteId
                  and p.estado = :estado
                order by p.cerradoEn desc
                """, VisitaClienteFila.class)
                .setParameter("restaurantes", restaurantes)
                .setParameter("clienteId", clienteId)
                .setParameter("estado", PAGADO)
                .setMaxResults(maximo)
                .getResultList();
    }

    /**
     * Los platos que más pide (unidades en todas sus ventas cobradas, sin los anulados). En varias sucursales, el mismo
     * plato tiene un id en cada una: se juntan por nombre.
     */
    public List<FavoritoClienteFila> favoritos(Collection<Long> restaurantes, Long clienteId, int maximo) {
        return em.createQuery("""
                select new com.yuzu.backend.cliente.FavoritoClienteFila(max(i.nombre), sum(i.cantidad))
                from PedidoItem i
                join Pedido p on p.id = i.pedidoId and p.restauranteId = i.restauranteId
                where i.restauranteId in :restaurantes
                  and p.clienteId = :clienteId
                  and p.estado = :estado
                  and i.estado <> :anulado
                group by i.nombre
                order by sum(i.cantidad) desc
                """, FavoritoClienteFila.class)
                .setParameter("restaurantes", restaurantes)
                .setParameter("clienteId", clienteId)
                .setParameter("estado", PAGADO)
                .setParameter("anulado", ANULADO)
                .setMaxResults(maximo)
                .getResultList();
    }
}
