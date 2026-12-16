package com.norday.habitos.service;

import com.norday.core.model.Usuario;
import com.norday.core.repository.ICategoriaDAO;
import com.norday.core.service.OyenteCategorias;
import com.norday.habitos.repository.IHabitoDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Lo que hace Norday Habits cuando cambia una categoría del motor (D-122):
 * <ul>
 *   <li>al crear una propia, venga de la app que venga, el logro
 *       {@code PRIMERA_CATEGORIA};</li>
 *   <li>al archivarla o borrarla, sus hábitos pasan a «sin categoría»
 *       (activos o no, pausados o no; nada más cambia);</li>
 *   <li>al juntar un invitado, sus hábitos pasan a la categoría de la cuenta
 *       con el mismo nombre.</li>
 * </ul>
 */
@Component
public class OyenteCategoriasHabitos implements OyenteCategorias {

    @Autowired
    private IHabitoDAO habitoDAO;

    @Autowired
    private ICategoriaDAO categoriaDAO;

    @Autowired
    private LogrosHabitosService logrosHabitosService;

    @Override
    public void alCrear(Usuario creador) {
        logrosHabitosService.evaluarTrasCrearCategoria(creador, categoriaDAO.findByCreador(creador));
    }

    @Override
    public void alArchivar(int categoriaId) {
        habitoDAO.quitarCategoria(categoriaId);
    }

    @Override
    public void alBorrar(int categoriaId) {
        habitoDAO.quitarCategoria(categoriaId);
    }

    @Override
    public void alReasignar(int de, int a) {
        habitoDAO.cambiarCategoria(de, a);
    }
}
