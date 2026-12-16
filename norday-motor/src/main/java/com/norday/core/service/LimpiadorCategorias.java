package com.norday.core.service;

import com.norday.core.model.Categoria;
import com.norday.core.model.Usuario;
import com.norday.core.repository.ICategoriaDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.List;

/**
 * La baja de la cuenta: borra sus categorías propias, también las archivadas
 * (D-122). Antes de borrar cada una, avisa a las apps
 * ({@link OyenteCategorias#alBorrar}) para que la suelten: lo que aún la
 * lleve impediría el borrado por su clave ajena, y el orden
 * entre limpiadores no está fijado.
 */
@Component
public class LimpiadorCategorias implements LimpiadorDatosUsuario {

    @Autowired
    private ICategoriaDAO categoriaDAO;

    @Autowired
    private List<OyenteCategorias> oyentes;

    @Override
    public void limpiar(Usuario usuario) {
        for (Categoria categoria : categoriaDAO.findByCreadorConArchivadas(usuario)) {
            for (OyenteCategorias oyente : oyentes) {
                oyente.alBorrar(categoria.getCategoriaId());
            }
            categoriaDAO.delete(categoria.getCategoriaId());
        }
    }
}
