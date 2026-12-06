package com.norday.gamificacion.controller;

import com.norday.core.model.Usuario;
import com.norday.core.security.ControladorAutorizado;
import com.norday.core.service.UsuarioService;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.model.Producto;
import com.norday.gamificacion.model.dto.ProductoCatalogoDTO;
import com.norday.gamificacion.model.UsuarioLogro;
import com.norday.gamificacion.model.UsuarioProducto;
import com.norday.gamificacion.service.LogroService;
import com.norday.gamificacion.service.ProductoService;
import com.norday.gamificacion.service.ProgresoLogrosService;
import com.norday.gamificacion.service.UsuarioMonedaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/gamificacion")
public class GamificacionController extends ControladorAutorizado {

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private UsuarioMonedaService usuarioMonedaService;

    @Autowired
    private LogroService logroService;

    @Autowired
    private ProgresoLogrosService progresoLogrosService;

    @Autowired
    private ProductoService productoService;

    @GetMapping("/saldo/{usuarioId}")
    public ResponseEntity<?> consultarSaldo(@PathVariable int usuarioId, Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        int saldo = usuarioMonedaService.consultarSaldo(usuarioId);
        return ResponseEntity.ok(Map.of("saldo", saldo));
    }

    /**
     * La cabecera es opcional a propósito: si falta, catálogo completo. La app
     * que está en test cerrado todavía no la manda y no puede quedarse sin
     * logros por eso.
     *
     * {@code ?todos=true} devuelve el catálogo entero de logros activos, de
     * cualquier app (cada uno con su {@code origenApp}), e ignora la cabecera.
     * Sin él, lo de siempre.
     */
    @GetMapping("/logros/catalogo")
    public ResponseEntity<List<Logro>> catalogoLogros(
            @RequestHeader(value = "X-Norday-App", required = false) String appId,
            @RequestParam(value = "todos", required = false, defaultValue = "false") boolean todos) {
        return ResponseEntity.ok(logroService.catalogoActivo(appId, todos));
    }

    /** Los logros compartidos y los de las apps que usa el usuario (usuario_app). */
    @GetMapping("/logros/catalogo/usuario/{usuarioId}")
    public ResponseEntity<?> catalogoLogrosDeUsuario(@PathVariable int usuarioId, Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        return ResponseEntity.ok(logroService.catalogoActivoDeUsuario(usuarioId));
    }

    /** Por dónde va el usuario en cada serie de logros de las apps que usa (T-121c). */
    @GetMapping("/logros/progreso/{usuarioId}")
    public ResponseEntity<?> progresoDeLogros(@PathVariable int usuarioId, Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        return ResponseEntity.ok(progresoLogrosService.progresoDe(usuarioId));
    }

    @GetMapping("/logros/usuario/{usuarioId}")
    public ResponseEntity<?> logrosDeUsuario(@PathVariable int usuarioId, Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        List<UsuarioLogro> logros = logroService.logrosDeUsuario(usuario);
        return ResponseEntity.ok(logros);
    }

    /** Misma cabecera opcional que en el catálogo de logros. */
    @GetMapping("/productos/catalogo")
    public ResponseEntity<List<ProductoCatalogoDTO>> catalogoProductos(
            @RequestHeader(value = "X-Norday-App", required = false) String appId,
            @RequestHeader(value = "X-Norday-Core", required = false) String versionCore) {
        return ResponseEntity.ok(productoService.catalogoConOfertas(appId, versionCore));
    }

    @GetMapping("/productos/usuario/{usuarioId}")
    public ResponseEntity<?> inventarioDeUsuario(@PathVariable int usuarioId, Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        List<UsuarioProducto> inventario = productoService.inventarioDeUsuario(usuario);
        return ResponseEntity.ok(inventario);
    }

    @PostMapping("/productos/comprar/{usuarioId}/{productoId}")
    public ResponseEntity<?> comprarProducto(@PathVariable int usuarioId, @PathVariable int productoId,
                                             @RequestHeader(value = "X-Norday-Core", required = false) String versionCore,
                                             Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        List<String> logrosOtorgados = productoService.comprarProducto(usuario, productoId, versionCore);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Producto comprado correctamente",
                "logrosOtorgados", logrosOtorgados
        ));
    }

    @PostMapping("/productos/otorgar/{usuarioId}/{productoId}")
    public ResponseEntity<?> otorgarProducto(@PathVariable int usuarioId, @PathVariable int productoId,
                                             Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        // "Otorgar" es un regalo: a diferencia de comprarProducto, nunca cobra
        // monedas. El único uso real hoy es SelectorAvatarGratis (elegir un
        // avatar gratis en el onboarding), así que se restringe a esa
        // categoría; si no, cualquiera podría autorregalarse cualquier
        // producto de pago, temas incluidos, sin gastar nada.
        Producto producto = productoService.buscarPorId(productoId);
        if (producto == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Producto no encontrado");
        }
        if (!"Avatar".equals(producto.getCategoria())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Solo los avatares pueden otorgarse gratis por esta vía");
        }
        productoService.otorgarProducto(usuario, productoId);
        return ResponseEntity.ok("Producto otorgado correctamente");
    }

    /**
     * Elección de identidad en el onboarding. Endpoint aparte del de otorgar
     * porque la regla es distinta: una sola vez por cuenta, y solo de la
     * categoría Tema.
     */
    @PostMapping("/identidad/elegir/{usuarioId}/{productoId}")
    public ResponseEntity<?> elegirIdentidad(@PathVariable int usuarioId,
                                             @PathVariable int productoId,
                                             @RequestHeader(value = "X-Norday-Core", required = false) String versionCore,
                                             Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        List<String> logrosOtorgados = productoService.otorgarIdentidadElegida(usuario, productoId, versionCore);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Identidad otorgada correctamente",
                "logrosOtorgados", logrosOtorgados
        ));
    }

    @PostMapping("/productos/equipar/{usuarioId}/{productoId}")
    public ResponseEntity<?> equiparProducto(@PathVariable int usuarioId, @PathVariable int productoId,
                                             Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        List<String> logrosOtorgados = productoService.equiparProducto(usuario, productoId);
        return ResponseEntity.ok(Map.of(
                "mensaje", "Producto equipado correctamente",
                "logrosOtorgados", logrosOtorgados
        ));
    }

    @PostMapping("/productos/desequipar/{usuarioId}/{productoId}")
    public ResponseEntity<?> desequiparProducto(@PathVariable int usuarioId, @PathVariable int productoId,
                                                Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        productoService.desequiparProducto(usuario, productoId);
        return ResponseEntity.ok("Producto desequipado correctamente");
    }

    @PostMapping("/productos/usar/{usuarioId}/{productoId}")
    public ResponseEntity<?> usarProducto(@PathVariable int usuarioId, @PathVariable int productoId,
                                          Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        Usuario usuario = usuarioService.buscarPorId(usuarioId);
        if (usuario == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
        }
        Map<String, Object> resultado = productoService.usarProducto(usuario, productoId);
        return ResponseEntity.ok(resultado);
    }

    /**
     * El recetario de Nori: las comidas que este cliente puede ver y las que ya
     * probó, con la primera vez y cuántas veces. Solo de lectura.
     */
    @GetMapping("/recetario/{usuarioId}")
    public ResponseEntity<?> recetario(@PathVariable int usuarioId,
                                       @RequestHeader(value = "X-Norday-App", required = false) String appId,
                                       @RequestHeader(value = "X-Norday-Core", required = false) String versionCore,
                                       Authentication authentication) {
        if (!esElUsuarioAutenticado(usuarioId, authentication)) {
            return prohibido();
        }
        return ResponseEntity.ok(productoService.recetario(usuarioId, appId, versionCore));
    }

    @Override
    protected String mensajeProhibido() {
        return "Solo puedes operar sobre tu propia cuenta";
    }
}
