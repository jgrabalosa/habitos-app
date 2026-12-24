package com.norday.core.service;

import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Las sesiones de una cuenta. El token no se guarda en ningún sitio: lleva la
 * tanda de la cuenta (usuario.version_sesion) cuando se creó, y solo vale
 * mientras la cuenta no haya pasado a otra. Subirla las cierra todas de golpe,
 * en todos los móviles y en todas las apps.
 *
 * Solo depende del DAO y de JwtUtil: lo usa JwtFilter, y SecurityConfig, que
 * crea el PasswordEncoder, usa JwtFilter (con UsuarioService, un círculo).
 */
@Service
public class SesionService {

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private JwtUtil jwtUtil;

    /** Un token nuevo, de la tanda que vale ahora. */
    public String tokenPara(Usuario usuario) {
        Integer version = usuarioDAO.versionSesion(usuario.getUsuarioId());
        return jwtUtil.generateToken(usuario.getUsuarioId(), usuario.getEmail(),
                version == null ? 0 : version);
    }

    /**
     * ¿Sigue valiendo un token de esa tanda? Si la cuenta ya no existe, sí: el
     * token no da nada (404 o 403 en cada sitio) y así era antes.
     */
    public boolean sigueValiendo(int usuarioId, int versionDelToken) {
        Integer version = usuarioDAO.versionSesion(usuarioId);
        return version == null || versionDelToken >= version;
    }

    /** Todos los tokens que hay de esa cuenta dejan de valer. */
    public void cerrarTodas(int usuarioId) {
        usuarioDAO.subirVersionSesion(usuarioId);
    }
}
