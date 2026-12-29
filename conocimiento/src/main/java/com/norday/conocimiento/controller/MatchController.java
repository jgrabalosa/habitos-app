package com.norday.conocimiento.controller;

import com.norday.conocimiento.service.MatchService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conocimiento/match")
public class MatchController {

    @Autowired
    private MatchService matchService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    /** Varias de una vez, para que la app no espere entre una y otra. {@code excluir}: ids separados por comas. */
    @GetMapping
    public ResponseEntity<?> siguientes(@RequestParam(required = false) Integer subtemaId,
                                        @RequestParam(required = false) List<Integer> excluir,
                                        Authentication authentication) {
        return ResponseEntity.ok(matchService.siguientes(usuarioDelToken.usuario(authentication), subtemaId, excluir));
    }
}
