package com.norday.conocimiento.controller;

import com.norday.conocimiento.service.PildoraService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conocimiento/cola")
public class ColaController {

    @Autowired
    private PildoraService pildoraService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    /** «Para leer», de la que lleva más tiempo a la más nueva. */
    @GetMapping
    public ResponseEntity<?> cola(Authentication authentication) {
        return ResponseEntity.ok(pildoraService.cola(usuarioDelToken.usuario(authentication)));
    }
}
