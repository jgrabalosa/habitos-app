package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.dto.PeticionRespuestaDTO;
import com.norday.conocimiento.service.BandejaService;
import com.norday.conocimiento.service.RespuestaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conocimiento")
public class BandejaController {

    @Autowired
    private BandejaService bandejaService;

    @Autowired
    private RespuestaService respuestaService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @GetMapping("/bandeja")
    public ResponseEntity<?> bandeja(Authentication authentication) {
        return ResponseEntity.ok(bandejaService.bandeja(usuarioDelToken.usuario(authentication)));
    }

    /** 201 si es nueva; 200 con el mismo premio si la clave ya estaba guardada. */
    @PostMapping("/retos/{id}/respuestas")
    public ResponseEntity<?> responder(@PathVariable int id, @RequestBody PeticionRespuestaDTO peticion,
                                       Authentication authentication) {
        RespuestaService.Resultado resultado =
                respuestaService.responder(usuarioDelToken.usuario(authentication), id, peticion);
        return ResponseEntity.status(resultado.nueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(resultado.respuesta());
    }
}
