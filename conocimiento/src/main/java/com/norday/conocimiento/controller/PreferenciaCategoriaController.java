package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.dto.PreferenciaCategoriaDTO;
import com.norday.conocimiento.service.PreferenciaCategoriaService;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/conocimiento/preferencias")
public class PreferenciaCategoriaController {

    @Autowired
    private PreferenciaCategoriaService preferenciaService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping
    public ResponseEntity<?> obtener(Authentication authentication) {
        Usuario usuario = usuarioDelToken.usuario(authentication);
        return ResponseEntity.ok(preferenciaService.obtenerPreferencias(usuario));
    }

    /**
     * El body es la lista completa de categorías, no un parche. Un argumento
     * inválido lo contesta ManejadorErroresConocimiento (400 con motivo).
     */
    @PutMapping
    public ResponseEntity<?> actualizar(@RequestBody List<PreferenciaCategoriaDTO> preferencias,
                                        Authentication authentication) {
        Usuario usuario = usuarioDelToken.usuario(authentication);
        preferenciaService.actualizarPreferencias(usuario, preferencias);
        return ResponseEntity.ok(preferenciaService.obtenerPreferencias(usuario));
    }
}
