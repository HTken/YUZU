package com.yuzu.backend.impresion;

import java.time.LocalDate;

import org.springframework.stereotype.Repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Da el número de comanda del día (1, 2, 3...). La fila del día queda bloqueada hasta que termina la transacción,
 * así dos envíos a la vez nunca reciben el mismo número.
 */
@Repository
public class ContadorComandas {

    @PersistenceContext
    private EntityManager em;

    /** Tiene que llamarse dentro de una transacción. */
    public int siguiente(Long restauranteId, LocalDate fecha) {
        em.createNativeQuery("""
                insert into contador_comandas (restaurante_id, fecha, ultimo) values (:restauranteId, :fecha, 1)
                on duplicate key update ultimo = ultimo + 1
                """)
                .setParameter("restauranteId", restauranteId)
                .setParameter("fecha", fecha)
                .executeUpdate();
        Number ultimo = (Number) em.createNativeQuery(
                        "select ultimo from contador_comandas where restaurante_id = :restauranteId and fecha = :fecha")
                .setParameter("restauranteId", restauranteId)
                .setParameter("fecha", fecha)
                .getSingleResult();
        return ultimo.intValue();
    }
}
