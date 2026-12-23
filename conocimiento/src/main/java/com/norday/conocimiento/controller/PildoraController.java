package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.dto.PildoraResumenDTO;
import com.norday.conocimiento.service.BucleService;
import com.norday.conocimiento.service.PildoraService;
import com.norday.conocimiento.service.ValoracionService;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/conocimiento/pildoras")
public class PildoraController {

    @Autowired
    private BucleService bucleService;

    @Autowired
    private PildoraService pildoraService;

    @Autowired
    private ValoracionService valoracionService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    /**
     * `hayContenido` viaja aparte porque el cliente necesita distinguir "aún
     * no ha llegado" de "no queda nada": la pantalla vacía se pinta distinto.
     * La portada va fuera del resumen, que es el de todas las listas.
     */
    @GetMapping("/siguiente")
    public ResponseEntity<?> siguiente(Authentication authentication) {
        Usuario usuario = usuarioDelToken.usuario(authentication);
        PildoraResumenDTO pildora = bucleService.obtenerSiguientePildora(usuario);

        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("pildora", pildora);
        respuesta.put("portadaSvg", pildora == null ? null : pildoraService.portadaSvg(pildora.id()));
        respuesta.put("hayContenido", pildora != null);
        return ResponseEntity.ok(respuesta);
    }

    /**
     * Las portadas entre las que elegir la primera píldora. Solo lee. Es una
     * ruta literal: Spring la prefiere a {@code /{id}}.
     */
    @GetMapping("/primeras")
    public ResponseEntity<?> primeras(Authentication authentication) {
        return ResponseEntity.ok(pildoraService.primeras(usuarioDelToken.usuario(authentication)));
    }

    /** 409 BANDEJA_LLENA o NIVEL_CERRADO si es nueva y no toca. */
    @GetMapping("/{id}")
    public ResponseEntity<?> abrir(@PathVariable int id, Authentication authentication) {
        return ResponseEntity.ok(pildoraService.abrir(usuarioDelToken.usuario(authentication), id));
    }

    @PostMapping("/{id}/cola")
    public ResponseEntity<?> ponerEnCola(@PathVariable int id, Authentication authentication) {
        pildoraService.ponerEnCola(usuarioDelToken.usuario(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/cola")
    public ResponseEntity<?> quitarDeCola(@PathVariable int id, Authentication authentication) {
        pildoraService.quitarDeCola(usuarioDelToken.usuario(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/descartar")
    public ResponseEntity<?> descartar(@PathVariable int id, Authentication authentication) {
        Usuario usuario = usuarioDelToken.usuario(authentication);
        pildoraService.descartar(usuario, id);
        return ResponseEntity.ok().build();
    }

    /** «Deshacer» el «No» de Match. */
    @DeleteMapping("/{id}/descartar")
    public ResponseEntity<?> deshacerDescarte(@PathVariable int id, Authentication authentication) {
        pildoraService.deshacerDescarte(usuarioDelToken.usuario(authentication), id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/guardar")
    public ResponseEntity<?> guardar(@PathVariable int id,
                                     @RequestBody Map<String, Boolean> body,
                                     Authentication authentication) {
        Usuario usuario = usuarioDelToken.usuario(authentication);
        Boolean guardar = body.get("guardar");
        if (guardar == null) {
            throw new IllegalArgumentException("Falta el campo 'guardar'");
        }
        pildoraService.guardar(usuario, id, guardar);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/valoracion")
    public ResponseEntity<?> valorar(@PathVariable int id,
                                     @RequestBody Map<String, Object> body,
                                     Authentication authentication) {
        Usuario usuario = usuarioDelToken.usuario(authentication);

        Object puntuacion = body.get("puntuacion");
        if (!(puntuacion instanceof Integer)) {
            throw new IllegalArgumentException("La puntuación debe estar entre 1 y 5");
        }
        Object nota = body.get("notaPersonal");

        valoracionService.valorar(usuario, id, (Integer) puntuacion,
                nota != null ? nota.toString() : null);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/coleccion")
    public ResponseEntity<?> coleccion(@RequestParam(required = false) Integer categoriaId,
                                       @RequestParam(required = false) String estado,
                                       Authentication authentication) {
        return ResponseEntity.ok(pildoraService.obtenerColeccion(
                usuarioDelToken.usuario(authentication), categoriaId, estado));
    }
}
