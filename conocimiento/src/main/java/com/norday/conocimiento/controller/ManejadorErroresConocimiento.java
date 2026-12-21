package com.norday.conocimiento.controller;

import com.norday.conocimiento.model.MotivosConocimiento;
import com.norday.conocimiento.service.ConflictoConocimientoException;
import com.norday.conocimiento.service.PeticionConocimientoException;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Los errores de /api/conocimiento, siempre {@code {"mensaje", "motivo", …}}.
 * Va antes que GlobalExceptionHandler, que responde 400 a cualquier
 * RuntimeException.
 *
 * Contrato para la app: <b>400, 404 y 409 son definitivos</b> (repetir la
 * misma petición no cambia nada); <b>5xx o sin respuesta, se reintenta</b> con
 * la misma clave. Por eso un fallo de la base de datos es un 503 y un error de
 * programación un 500, nunca un 400: la app tiraría una lectura de su cola.
 */
@RestControllerAdvice(basePackages = "com.norday.conocimiento.controller")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ManejadorErroresConocimiento {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(ManejadorErroresConocimiento.class);

    @Autowired
    private TextosService textosService;

    @Autowired
    private UsuarioDelToken usuarioDelToken;

    @ExceptionHandler(ConflictoConocimientoException.class)
    public ResponseEntity<?> conflicto(ConflictoConocimientoException e) {
        Map<String, Object> cuerpo = cuerpo(e.getMessage(), e.motivo());
        cuerpo.putAll(e.datos());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(cuerpo);
    }

    @ExceptionHandler(PeticionConocimientoException.class)
    public ResponseEntity<?> peticion(PeticionConocimientoException e) {
        return ResponseEntity.badRequest().body(cuerpo(e.getMessage(), e.motivo()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> argumento(IllegalArgumentException e) {
        return ResponseEntity.badRequest()
                .body(cuerpo(e.getMessage(), MotivosConocimiento.PETICION_INVALIDA));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> malFormada(Exception e) {
        log.warn("Petición de Conocimiento mal formada: {}", e.getMessage());
        return ResponseEntity.badRequest().body(cuerpo(
                textoParaQuienPide("conocimiento.peticion.mal_formada"), MotivosConocimiento.PETICION_INVALIDA));
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<?> noEncontrado(RecursoNoEncontradoException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(cuerpo(e.getMessage(), MotivosConocimiento.NO_ENCONTRADO));
    }

    /** Una espera de bloqueo agotada: otra operación de la cuenta estaba en curso. No es un fallo. */
    @ExceptionHandler({PessimisticLockingFailureException.class, jakarta.persistence.LockTimeoutException.class,
            jakarta.persistence.PessimisticLockException.class})
    public ResponseEntity<?> bloqueo(RuntimeException e) {
        log.warn("Conocimiento: espera de bloqueo agotada: {}", e.getMessage());
        return temporal("error.bloqueo.reintentar");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    public ResponseEntity<?> falloTemporal(RuntimeException e) {
        log.error("Fallo técnico en Conocimiento", e);
        return temporal("conocimiento.error.temporal");
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<?> noPrevisto(RuntimeException e) {
        log.error("Error no previsto en Conocimiento", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(cuerpo(
                textoParaQuienPide("conocimiento.error.temporal"), MotivosConocimiento.TEMPORAL));
    }

    private ResponseEntity<?> temporal(String clave) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(cuerpo(textoParaQuienPide(clave), MotivosConocimiento.TEMPORAL));
    }

    private static Map<String, Object> cuerpo(String mensaje, String motivo) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("motivo", motivo);
        return cuerpo;
    }

    /** En el idioma de quien pide; si no se puede leer (la base está caída), en el de por defecto. */
    private String textoParaQuienPide(String clave) {
        Usuario usuario = null;
        try {
            Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
            usuario = autenticacion == null ? null : usuarioDelToken.usuario(autenticacion);
        } catch (RuntimeException ignorada) {
            // Sin idioma: el de por defecto.
        }
        return usuario != null ? textosService.texto(clave, usuario)
                : textosService.texto(clave, textosService.localeDe((String) null));
    }
}
