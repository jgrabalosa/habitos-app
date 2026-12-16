package com.norday.core.service;

import com.norday.core.model.Usuario;

/**
 * Puerto del motor (D-122): lo que pasa con una categoría y que las apps que
 * la usan tienen que saber. El motor no sabe quién la lleva ni para qué:
 * recolecta todas las implementaciones y las avisa, dentro de la
 * misma transacción y con el usuario ya bloqueado.
 *
 * Cada método trae una implementación vacía: una app solo escucha lo que le
 * importa.
 */
public interface OyenteCategorias {

    /** Se ha creado una categoría propia de {@code creador} (ya guardada). */
    default void alCrear(Usuario creador) {}

    /**
     * El usuario ha borrado (archivado) una categoría propia. Quien no deba
     * conservarla, la suelta; quien la guarde para su historial, no hace nada.
     */
    default void alArchivar(int categoriaId) {}

    /**
     * La categoría va a borrarse de verdad (la baja de la cuenta): todo lo que
     * la lleve la suelta, para que la clave ajena deje borrarla.
     */
    default void alBorrar(int categoriaId) {}

    /**
     * Juntar un invitado con una cuenta: la categoría {@code de} del invitado
     * se funde con {@code a} de la cuenta (mismo nombre). Lo que llevaba
     * {@code de} pasa a llevar {@code a}.
     */
    default void alReasignar(int de, int a) {}
}
