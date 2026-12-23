package com.norday.conocimiento.controller;

import com.norday.conocimiento.service.BibliotecaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conocimiento/biblioteca")
public class BibliotecaController {

    @Autowired
    private BibliotecaService bibliotecaService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping
    public ResponseEntity<?> biblioteca(Authentication authentication) {
        return ResponseEntity.ok(bibliotecaService.biblioteca(usuarioDelToken.usuario(authentication)));
    }
}
