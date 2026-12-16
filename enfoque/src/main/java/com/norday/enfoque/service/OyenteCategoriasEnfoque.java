package com.norday.enfoque.service;

import com.norday.core.service.OyenteCategorias;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * Lo que hace Norday Focus cuando cambia una categoría del motor (D-122):
 * <ul>
 *   <li>al archivarla, nada: las sesiones la conservan para el historial y
 *       las estadísticas;</li>
 *   <li>al borrarla de verdad (la baja), las sesiones que aún la lleven la
 *       sueltan, para que la clave ajena deje borrarla;</li>
 *   <li>al juntar un invitado, sus sesiones pasan a la categoría de la cuenta
 *       con el mismo nombre.</li>
 * </ul>
 */
@Component
public class OyenteCategoriasEnfoque implements OyenteCategorias {

    @PersistenceContext
    private EntityManager em;

    @Override
    public void alBorrar(int categoriaId) {
        em.createNativeQuery("UPDATE sesion_enfoque SET categoria_ref = NULL WHERE categoria_ref = :c")
                .setParameter("c", categoriaId)
                .executeUpdate();
    }

    @Override
    public void alReasignar(int de, int a) {
        em.createNativeQuery("UPDATE sesion_enfoque SET categoria_ref = :a WHERE categoria_ref = :de")
                .setParameter("de", de)
                .setParameter("a", a)
                .executeUpdate();
    }
}
