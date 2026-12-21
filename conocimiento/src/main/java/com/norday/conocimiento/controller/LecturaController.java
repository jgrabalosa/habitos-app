package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.dto.PeticionLecturaDTO;
import com.norday.conocimiento.service.LecturaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conocimiento/lecturas")
public class LecturaController {

    @Autowired
    private LecturaService lecturaService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    /** 201 si es nueva; 200 con el mismo premio si la clave ya estaba guardada. */
    @PostMapping
    public ResponseEntity<?> registrar(@RequestBody PeticionLecturaDTO peticion, Authentication authentication) {
        LecturaService.Resultado resultado =
                lecturaService.registrar(usuarioDelToken.usuario(authentication), peticion);
        return ResponseEntity.status(resultado.nueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(resultado.respuesta());
    }
}
