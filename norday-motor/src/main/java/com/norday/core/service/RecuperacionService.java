package com.norday.core.service;

import com.norday.core.exception.PeticionInvalidaException;
import com.norday.core.model.CodigoRecuperacion;
import com.norday.core.model.Usuario;
import com.norday.core.repository.ICodigoRecuperacionDAO;
import com.norday.core.repository.IUsuarioDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
public class RecuperacionService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RecuperacionService.class);

    private static final int MINUTOS_EXPIRACION = 15;

    /** Con seis cifras, cinco intentos por código no dan para adivinarlo. */
    private static final int MAX_INTENTOS = 5;

    /** Entre un correo y el siguiente a la misma cuenta, y cuántos como mucho en un día. */
    private static final int MINUTOS_ENTRE_CORREOS = 1;
    private static final int MAX_CORREOS_AL_DIA = 10;

    private static final String CODIGO_MAL = "El código no es válido o ha caducado";
    private static final SecureRandom random = new SecureRandom();

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private ICodigoRecuperacionDAO codigoRecuperacionDAO;

    @Autowired
    private EmailService emailService;

    @Autowired
    private TextosService textosService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SesionService sesionService;

    @Autowired
    private DispositivoService dispositivoService;

    /**
     * Genera y envía un código de recuperación.
     * Si el email no existe o es una cuenta Google, no hace nada
     * (el controller responderá igual en todos los casos para no
     * revelar qué emails están registrados). Tampoco si acaba de mandar uno,
     * que sigue valiendo, o si ya van muchos en el día: así nadie llena de
     * correos el buzón de otro.
     */
    public void solicitarCodigo(String email) {
        if (email == null || email.isBlank()) {
            return;
        }

        Usuario usuario = usuarioDAO.findByEmail(email.trim());
        if (usuario == null || "GOOGLE".equals(usuario.getProveedorAuth())
                || Usuario.PROVEEDOR_INVITADO.equals(usuario.getProveedorAuth())) {
            return;
        }

        if (demasiadosCorreos(usuario.getEmail())) {
            log.info("Código de recuperación no enviado, demasiados seguidos (usuario {})",
                    usuario.getUsuarioId());
            return;
        }

        // Invalidar códigos anteriores: solo hay uno vigente por email
        codigoRecuperacionDAO.invalidarCodigosDeEmail(usuario.getEmail());

        String codigo = String.format("%06d", random.nextInt(1000000));
        CodigoRecuperacion registro = new CodigoRecuperacion(
                usuario.getEmail(),
                codigo,
                LocalDateTime.now().plusMinutes(MINUTOS_EXPIRACION)
        );
        codigoRecuperacionDAO.save(registro);

        enviarCodigoSilencioso(usuario, codigo);
    }

    /** Un código dice cuándo se pidió por cuándo caduca: siempre {@link #MINUTOS_EXPIRACION} después. */
    private boolean demasiadosCorreos(String email) {
        LocalDateTime siFueraAhora = LocalDateTime.now().plusMinutes(MINUTOS_EXPIRACION);
        return codigoRecuperacionDAO.contarQueCaducanDespuesDe(email,
                        siFueraAhora.minusMinutes(MINUTOS_ENTRE_CORREOS)) > 0
                || codigoRecuperacionDAO.contarQueCaducanDespuesDe(email,
                        siFueraAhora.minusDays(1)) >= MAX_CORREOS_AL_DIA;
    }

    // Envía el email de recuperación sin bloquear el flujo si falla (SMTP caído,
    // credenciales mal configuradas, etc.). El fallo queda registrado como
    // advertencia para poder detectar problemas sistemáticos de envío.
    private void enviarCodigoSilencioso(Usuario usuario, String codigo) {
        try {
            emailService.enviarEmail(
                    usuario.getEmail(),
                    "email.recuperacion.asunto",
                    "email.recuperacion.cuerpo",
                    textosService.localeDe(usuario),
                    codigo, MINUTOS_EXPIRACION);
        } catch (Exception e) {
            log.warn("Error al enviar email de recuperación a {}: {}", usuario.getEmail(), e.getMessage());
        }
    }

    /**
     * Valida el código y establece la nueva contraseña. Cierra todas las
     * sesiones de la cuenta.
     *
     * Sin @Transactional a propósito: el intento se apunta (y se confirma)
     * antes de comparar, y tiene que quedar apuntado aunque el código esté mal.
     */
    public void restablecerContrasena(String email, String codigo, String contrasenaNueva) {
        if (email == null || codigo == null) {
            throw new PeticionInvalidaException(CODIGO_MAL);
        }

        if (contrasenaNueva == null || contrasenaNueva.length() < 6) {
            throw new PeticionInvalidaException("La nueva contraseña debe tener al menos 6 caracteres");
        }

        String emailNormalizado = email.trim();

        CodigoRecuperacion registro = codigoRecuperacionDAO.findVigenteByEmail(emailNormalizado);
        if (registro == null
                || !codigoRecuperacionDAO.gastarIntento(registro.getCodigoId(), MAX_INTENTOS)
                || !registro.getCodigo().equals(codigo.trim())) {
            throw new PeticionInvalidaException(CODIGO_MAL);
        }

        Usuario usuario = usuarioDAO.findByEmail(emailNormalizado);
        if (usuario == null || "GOOGLE".equals(usuario.getProveedorAuth())) {
            throw new PeticionInvalidaException(CODIGO_MAL);
        }

        // Marcar el código como usado (un solo uso)
        registro.setUsado(true);
        codigoRecuperacionDAO.update(registro);

        usuario.setContrasena(passwordEncoder.encode(contrasenaNueva));
        dispositivoService.olvidarAlCerrarSesiones(usuario, null);
        usuarioDAO.update(usuario);
        sesionService.cerrarTodas(usuario.getUsuarioId());
    }
}