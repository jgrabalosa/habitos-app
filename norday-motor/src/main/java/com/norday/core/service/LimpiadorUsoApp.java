package com.norday.core.service;

import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsoAppDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Borra las apps que usa el usuario (usuario_app). La tabla solo cuelga de
 * Usuario, así que no importa en qué orden corra respecto a los demás limpiadores.
 */
@Component
public class LimpiadorUsoApp implements LimpiadorDatosUsuario {

    @Autowired
    private IUsoAppDAO usoAppDAO;

    @Override
    public void limpiar(Usuario usuario) {
        usoAppDAO.deleteByUsuario(usuario.getUsuarioId());
    }
}
