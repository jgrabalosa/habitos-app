package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.dto.PeticionAvisoDTO;
import com.norday.conocimiento.service.AvisoConocimientoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** El aviso diario de Conocimiento, desde el Perfil. */
@RestController
@RequestMapping("/api/conocimiento")
public class AvisoController {

    @Autowired
    private AvisoConocimientoService avisoService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping("/aviso")
    public ResponseEntity<?> obtener(Authentication authentication) {
        return ResponseEntity.ok(avisoService.obtener(usuarioDelToken.usuario(authentication)));
    }

    @PutMapping("/aviso")
    public ResponseEntity<?> guardar(@RequestBody PeticionAvisoDTO peticion, Authentication authentication) {
        return ResponseEntity.ok(avisoService.guardar(usuarioDelToken.usuario(authentication), peticion));
    }
}
