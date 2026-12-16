package com.norday.core.repository;

import com.norday.core.model.Usuario;
import com.norday.core.model.Categoria;
import java.util.List;

public interface ICategoriaDAO {

    void save(Categoria categoria);
    Categoria findById(int id);
    Categoria findByCodigo(String codigo);
    /** Las propias del usuario sin archivar, por nombre. */
    List<Categoria> findByCreador(Usuario creador);
    /** Todas las propias del usuario, también las archivadas (exportar, la baja). */
    List<Categoria> findByCreadorConArchivadas(Usuario creador);
    /** Las globales y las propias del usuario sin archivar: la lista que se elige. */
    List<Categoria> findAll(Usuario creador);
    /** Cuántas categorías propias (no globales) sin archivar tiene el usuario. */
    long contarPropias(Usuario creador);
    /**
     * ¿Hay una categoría global o propia del usuario sin archivar con ese
     * nombre, sin distinguir mayúsculas ni espacios a los lados?
     * {@code excluirId} es la que se está editando (no cuenta contra sí misma);
     * 0 si se está creando. Un nombre archivado se puede volver a usar.
     */
    boolean existeNombre(Usuario creador, String nombre, int excluirId);
    void update(Categoria categoria);
    void delete(int id);
}