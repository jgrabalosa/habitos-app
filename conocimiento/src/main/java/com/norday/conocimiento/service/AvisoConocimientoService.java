package com.norday.conocimiento.service;

import com.norday.conocimiento.model.AvisoConocimiento;
import com.norday.conocimiento.model.MotivosConocimiento;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.dto.AvisoDTO;
import com.norday.conocimiento.model.dto.PeticionAvisoDTO;
import com.norday.conocimiento.repository.IAvisoConocimientoDAO;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/** El aviso diario de Conocimiento: leerlo, cambiarlo y apuntarlo antes de enviarlo. */
@Service
public class AvisoConocimientoService {

    /** Exactamente HH:mm en 24 horas. */
    private static final Pattern HORA = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired private IAvisoConocimientoDAO avisoDAO;
    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private TextosService textosService;

    /** Lo que vale para el usuario; sin fila, lo de salida. No crea la fila. */
    @Transactional(readOnly = true)
    public AvisoDTO obtener(Usuario usuario) {
        AvisoConocimiento aviso = avisoDAO.findByUsuario(usuario.getUsuarioId());
        return aviso == null
                ? new AvisoDTO(true, ParametrosConocimiento.HORA_AVISO.format(FORMATO))
                : dto(aviso);
    }

    /** Guarda lo que llega; no toca {@code ultimoAviso}. */
    @Transactional
    public AvisoDTO guardar(Usuario usuario, PeticionAvisoDTO peticion) {
        LocalTime hora = null;
        if (peticion != null && peticion.hora() != null) {
            if (!HORA.matcher(peticion.hora()).matches()) {
                throw new PeticionConocimientoException(MotivosConocimiento.PETICION_INVALIDA,
                        textosService.texto("conocimiento.peticion.hora", usuario));
            }
            hora = LocalTime.parse(peticion.hora(), FORMATO);
        }
        // El usuario primero: dos PUT a la vez no chocan al crear la fila.
        Usuario bloqueado = usuarioDAO.bloquearYReleer(usuario.getUsuarioId());
        if (bloqueado == null) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.usuario.no.encontrado", usuario));
        }
        AvisoConocimiento aviso = avisoDAO.findByUsuario(usuario.getUsuarioId());
        if (aviso == null) {
            aviso = new AvisoConocimiento(bloqueado);
            avisoDAO.save(aviso);
        }
        if (peticion != null && peticion.activo() != null) {
            aviso.setActivo(peticion.activo());
        }
        if (hora != null) {
            aviso.setHora(hora);
        }
        avisoDAO.update(aviso);
        return dto(aviso);
    }

    /**
     * Apunta el aviso de hoy antes de enviarlo. Devuelve false (y no se envía)
     * si la cuenta ya no existe, si se apagó entretanto o si ya hay uno hoy.
     * Su propia transacción, con el usuario bloqueado; tiene que llamarse desde
     * otro bean para que {@code @Transactional} se aplique.
     */
    @Transactional
    public boolean apuntar(int usuarioId, LocalDate hoy) {
        Usuario usuario = usuarioDAO.bloquearYReleer(usuarioId);
        if (usuario == null) {
            return false;
        }
        AvisoConocimiento aviso = avisoDAO.findByUsuario(usuarioId);
        if (aviso == null) {
            aviso = new AvisoConocimiento(usuario);
            avisoDAO.save(aviso);
        }
        if (!aviso.isActivo() || hoy.equals(aviso.getUltimoAviso())) {
            return false;
        }
        aviso.setUltimoAviso(hoy);
        avisoDAO.update(aviso);
        return true;
    }

    private static AvisoDTO dto(AvisoConocimiento aviso) {
        return new AvisoDTO(aviso.isActivo(), aviso.getHora().format(FORMATO));
    }
}
