package com.norday.gamificacion.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.LimpiadorDatosUsuario;
import com.norday.gamificacion.repository.IComidaProbadaDAO;
import com.norday.gamificacion.repository.IMascotaDAO;
import com.norday.gamificacion.repository.IUsuarioEquipadoDAO;
import com.norday.gamificacion.repository.IUsuarioLogroDAO;
import com.norday.gamificacion.repository.IUsuarioMonedaDAO;
import com.norday.gamificacion.repository.IUsuarioProductoDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Borra los datos de gamificación de un usuario: logros conseguidos,
 * movimientos de monedas, lo puesto, productos poseídos y su mascota.
 */
@Component
public class LimpiadorGamificacion implements LimpiadorDatosUsuario {

    @Autowired
    private IComidaProbadaDAO comidaProbadaDAO;

    @Autowired
    private IUsuarioLogroDAO usuarioLogroDAO;

    @Autowired
    private IUsuarioMonedaDAO usuarioMonedaDAO;

    @Autowired
    private IUsuarioProductoDAO usuarioProductoDAO;

    @Autowired
    private IUsuarioEquipadoDAO usuarioEquipadoDAO;

    @Autowired
    private IMascotaDAO mascotaDAO;

    @Override
    public void limpiar(Usuario usuario) {
        int id = usuario.getUsuarioId();
        // El recetario apunta a usuario y a producto: va antes.
        comidaProbadaDAO.deleteByUsuario(id);
        usuarioLogroDAO.deleteByUsuario(id);
        usuarioMonedaDAO.deleteByUsuario(id);
        // Lo puesto apunta a usuario_producto: va antes.
        usuarioEquipadoDAO.deleteByUsuario(id);
        usuarioProductoDAO.deleteByUsuario(id);
        mascotaDAO.deleteByUsuario(id);
    }
}
