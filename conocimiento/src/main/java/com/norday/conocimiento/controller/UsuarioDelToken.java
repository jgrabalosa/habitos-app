package com.norday.conocimiento.controller;

import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.security.UsuarioAutenticado;
import com.norday.core.service.UsuarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Quién hace la petición. Lo dice el token y solo el token: ningún endpoint de
 * este módulo acepta un usuarioId de fuera.
 */
@Component
public class UsuarioDelToken {

    @Autowired
    private UsuarioService usuarioService;

    /** 404 si la cuenta ya no existe (un token de una cuenta borrada). */
    public Usuario usuario(Authentication authentication) {
        UsuarioAutenticado autenticado = (UsuarioAutenticado) authentication.getPrincipal();
        Usuario usuario = usuarioService.buscarPorId(autenticado.usuarioId());
        if (usuario == null) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
        return usuario;
    }
}
