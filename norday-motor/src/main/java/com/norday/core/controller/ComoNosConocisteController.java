package com.norday.core.controller;

import com.norday.core.model.dto.ComoNosConocisteDTO;
import com.norday.core.security.ControladorAutorizado;
import com.norday.core.security.UsuarioAutenticado;
import com.norday.core.service.ComoNosConocisteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * «¿Cómo nos conociste?» (D-132). Pide token (como el resto de /api: el
 * invitado también tiene uno), pero no guarda quién contesta.
 */
@RestController
@RequestMapping("/api/como-nos-conociste")
public class ComoNosConocisteController extends ControladorAutorizado {

    @Autowired
    private ComoNosConocisteService servicio;

    @PostMapping
    public ResponseEntity<?> responder(@RequestBody(required = false) ComoNosConocisteDTO entrada,
                                       @RequestHeader(value = "X-Norday-App", required = false) String cabeceraApp,
                                       Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UsuarioAutenticado)) {
            return prohibido();
        }
        servicio.registrar(entrada == null ? null : entrada.opcion(), cabeceraApp);
        return ResponseEntity.noContent().build();
    }

    @Override
    protected String mensajeProhibido() {
        return "Hace falta iniciar sesión";
    }
}
