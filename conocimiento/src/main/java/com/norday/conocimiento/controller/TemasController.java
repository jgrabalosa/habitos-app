package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.dto.PeticionTemasDTO;
import com.norday.conocimiento.service.TemasService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conocimiento/temas")
public class TemasController {

    @Autowired
    private TemasService temasService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping
    public ResponseEntity<?> temas(Authentication authentication) {
        return ResponseEntity.ok(temasService.temas(usuarioDelToken.usuario(authentication)));
    }

    /** Repetirlo deja lo mismo. 400 FALTA_UN_TEMA si los apaga todos. */
    @PutMapping
    public ResponseEntity<?> guardar(@RequestBody PeticionTemasDTO peticion, Authentication authentication) {
        return ResponseEntity.ok(temasService.guardar(usuarioDelToken.usuario(authentication), peticion));
    }
}
