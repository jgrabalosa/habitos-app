package com.norday.conocimiento.repository;

import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;

import java.util.List;

/**
 * Lo que necesita el importador de contenido para cargar la carpeta: buscar por
 * {@code codigo}, leer y rehacer lo que cuelga de una píldora, guardar. No hay
 * borrados de píldoras, retos, rutas, fuentes ni ramas: lo que sale se retira.
 * (No confundir con {@link IContenidoPildoraDAO}, que solo lee.)
 */
public interface IContenidoDAO {

    /** Todas las ramas, las de código null también. */
    List<Categoria> findRamas();

    List<Fuente> findFuentes();

    /** Todas las rutas, activas o no, con su rama cargada. */
    List<Temario> findRutas();

    /** Las píldoras con {@code codigo} (activas o no), con su ruta cargada si la tienen. */
    List<Pildora> findPildorasConCodigo();

    /** Las activas sin {@code codigo}: no son del contenido, pero cuentan para saber si una ruta sigue viva. */
    List<Pildora> findPildorasActivasSinCodigo();

    List<PildoraTarjeta> findTarjetas(int pildoraId);

    /** Con la fuente cargada, por orden. */
    List<PildoraFuente> findFuentes(int pildoraId);

    List<PildoraAutor> findAutores(int pildoraId);

    /** Con la categoría cargada. */
    List<PildoraCategoria> findCategorias(int pildoraId);

    /** Todos, activos o no, por id. */
    List<Reto> findRetos(int pildoraId);

    /** Los que tienen alguno de esos códigos, con su píldora cargada. */
    List<Reto> findRetosPorCodigo(java.util.Collection<String> codigos);

    /** Inserta una entidad nueva (la fila sale en el acto). */
    <T> T guardar(T nueva);

    /** Borra las filas de tarjeta, fuente, autor o categoría de una píldora; no vale para nada más. */
    void borrarHijo(Object hijo);

    /** Manda a la base lo pendiente: entre borrar y volver a insertar. */
    void flush();
}
