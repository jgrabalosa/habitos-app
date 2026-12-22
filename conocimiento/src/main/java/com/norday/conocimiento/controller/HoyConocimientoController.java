package com.norday.conocimiento.controller;

import com.norday.conocimiento.service.HoyConocimientoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conocimiento/hoy")
public class HoyConocimientoController {

    @Autowired
    private HoyConocimientoService hoyService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping
    public ResponseEntity<?> hoy(Authentication authentication) {
        return ResponseEntity.ok(hoyService.hoy(usuarioDelToken.usuario(authentication)));
    }
}
