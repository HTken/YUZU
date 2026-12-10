package com.yuzu.backend.pedido;

import java.time.LocalDate;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Da el siguiente número de orden del día (1, 2, 3...) para los pedidos para llevar y delivery. La fila del día
 * queda bloqueada hasta que termina la transacción, así dos pedidos a la vez nunca reciben el mismo número.
 */
@Repository
public class ContadorOrdenes {

    @PersistenceContext
    private EntityManager em;

    /** Tiene que llamarse dentro de una transacción. */
    public int siguiente(Long restauranteId, LocalDate fecha) {
        em.createNativeQuery("""
                insert into contador_ordenes (restaurante_id, fecha, ultimo) values (:restauranteId, :fecha, 1)
                on duplicate key update ultimo = ultimo + 1
                """)
                .setParameter("restauranteId", restauranteId)
                .setParameter("fecha", fecha)
                .executeUpdate();
        Number ultimo = (Number) em.createNativeQuery(
                        "select ultimo from contador_ordenes where restaurante_id = :restauranteId and fecha = :fecha")
                .setParameter("restauranteId", restauranteId)
                .setParameter("fecha", fecha)
                .getSingleResult();
        return ultimo.intValue();
    }
}
