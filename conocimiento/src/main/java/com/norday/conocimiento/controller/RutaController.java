package com.norday.conocimiento.controller;

import com.norday.conocimiento.service.RutaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conocimiento/rutas")
public class RutaController {

    @Autowired
    private RutaService rutaService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping
    public ResponseEntity<?> rutas(@RequestParam(required = false) Integer ramaId, Authentication authentication) {
        return ResponseEntity.ok(rutaService.rutas(usuarioDelToken.usuario(authentication), ramaId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> ruta(@PathVariable int id, Authentication authentication) {
        return ResponseEntity.ok(rutaService.ruta(usuarioDelToken.usuario(authentication), id));
    }
}
