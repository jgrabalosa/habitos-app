package com.norday.conocimiento.service;

import com.norday.conocimiento.model.EstadoPildora;
import com.norday.conocimiento.model.EstadoResumen;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.MotivosConocimiento;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.model.dto.PeticionLecturaDTO;
import com.norday.conocimiento.model.dto.PremioDTO;
import com.norday.conocimiento.model.dto.RespuestaLecturaDTO;
import com.norday.conocimiento.model.dto.RetoDTO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRetoDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.PremioConocimientoService.Premio;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

/** Terminar una píldora: la lectura, su premio y sus retos, todo en una transacción. */
@Service
public class LecturaService {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private IRetoDAO retoDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private PremioConocimientoService premioService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private TextosService textosService;

    /** {@code nueva}: 201; si no, la clave ya estaba guardada (200). */
    public record Resultado(RespuestaLecturaDTO respuesta, boolean nueva) {}

    @Transactional
    public Resultado registrar(Usuario usuario, PeticionLecturaDTO peticion) {
        UUID clave = peticion == null ? null : ClavesConocimiento.leer(peticion.clave());
        if (clave == null) {
            throw invalida(MotivosConocimiento.PETICION_INVALIDA, "conocimiento.peticion.clave", usuario);
        }
        if (peticion.pildoraId() == null) {
            throw invalida(MotivosConocimiento.PETICION_INVALIDA, "conocimiento.peticion.mal_formada", usuario);
        }
        Instant leida = fecha(peticion.leidaUtc(), usuario);

        int usuarioId = usuario.getUsuarioId();
        int pildoraId = peticion.pildoraId();
        // Primero el bloqueo y después leer: dos envíos a la vez de la misma
        // clave van de uno en uno, y el segundo encuentra la fila.
        if (!usuarioDAO.bloquear(usuarioId)) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.usuario.no.encontrado", usuario));
        }
        LecturaPildora guardada = lecturaDAO.findByClave(clave);
        if (guardada != null) {
            if (guardada.getUsuario().getUsuarioId() != usuarioId
                    || guardada.getPildora().getPildoraId() != pildoraId) {
                throw new ConflictoConocimientoException(MotivosConocimiento.CLAVE_REUTILIZADA,
                        textosService.texto("conocimiento.clave.otra", usuario));
            }
            return new Resultado(yaGuardada(guardada), false);
        }

        // Retirada también vale: la leyó cuando estaba, quizá sin conexión.
        Pildora pildora = pildoraDAO.findById(pildoraId);
        if (pildora == null) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.pildora.no.encontrada", usuario));
        }
        Instant ahora = reloj.ahora();
        if (leida.isBefore(ahora.minus(ParametrosConocimiento.ANTIGUEDAD_MAXIMA_LECTURA))) {
            throw invalida(MotivosConocimiento.LECTURA_ANTIGUA, "conocimiento.lectura.antigua", usuario,
                    ParametrosConocimiento.ANTIGUEDAD_MAXIMA_LECTURA.toDays());
        }
        if (leida.isAfter(ahora)) {
            leida = ahora; // el reloj del móvil va adelantado
        }

        boolean primera = lecturaDAO.findPrimeraDe(usuarioId, pildoraId) == null;
        LocalDate dia = reloj.diaDe(leida, usuario);
        LocalDateTime leidaEn = LocalDateTime.ofInstant(leida, ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        LecturaPildora lectura = new LecturaPildora(usuario, pildora, clave, dia, leidaEn);
        lecturaDAO.save(lectura);
        marcarLeida(usuario, pildora);
        int programados = pildora.isActiva() ? programarRetos(usuario, pildora, leidaEn, dia) : 0;
        Premio premio = premioService.pagarLectura(usuario, lectura, primera);
        return new Resultado(respuesta(usuarioId, pildora, premio, programados), true);
    }

    private void marcarLeida(Usuario usuario, Pildora pildora) {
        LocalDateTime ahora = reloj.ahoraUtc();
        UsuarioPildora fila = usuarioPildoraDAO.findByUsuarioYPildora(usuario, pildora.getPildoraId());
        if (fila == null) {
            usuarioPildoraDAO.save(new UsuarioPildora(usuario, pildora, EstadoPildora.LEIDA, 0, ahora));
            return;
        }
        // Guardada y los descartes se quedan como estaban.
        fila.setEstado(EstadoPildora.LEIDA);
        fila.setFechaUltimaInteraccion(ahora);
        usuarioPildoraDAO.update(fila);
    }

    /**
     * Un repaso por cada reto activo que el usuario no tenga ya: el inmediato,
     * vencido desde que terminó de leer; los demás, al empezar su día
     * siguiente (así el freno no puede saltar el primer día).
     *
     * @return cuántos ha creado sin contar el inmediato.
     */
    private int programarRetos(Usuario usuario, Pildora pildora, LocalDateTime leidaEn, LocalDate dia) {
        Set<Integer> yaTiene = usuarioRetoDAO.findRetosProgramados(usuario.getUsuarioId(), pildora.getPildoraId());
        LocalDateTime manana = reloj.inicioDeDiaUtc(dia.plusDays(1), usuario);
        int programados = 0;
        for (Reto reto : retoDAO.findActivosDePildora(pildora.getPildoraId())) {
            if (yaTiene.contains(reto.getRetoId())) {
                continue;
            }
            usuarioRetoDAO.save(new UsuarioReto(usuario, reto, reto.isInmediato() ? leidaEn : manana));
            if (!reto.isInmediato()) {
                programados++;
            }
        }
        return programados;
    }

    /**
     * El reintento: el premio, el de la fila; los retos programados, los que
     * creó esa lectura si fue la primera (releer no programa); el reto
     * inmediato y el estado, como están ahora.
     */
    private RespuestaLecturaDTO yaGuardada(LecturaPildora lectura) {
        int usuarioId = lectura.getUsuario().getUsuarioId();
        int pildoraId = lectura.getPildora().getPildoraId();
        boolean primera = lecturaDAO.findPrimeraDe(usuarioId, pildoraId).getId() == lectura.getId();
        int programados = primera ? (int) usuarioRetoDAO.contarNoInmediatos(usuarioId, pildoraId) : 0;
        return respuesta(usuarioId, lectura.getPildora(), PremioConocimientoService.guardado(lectura), programados);
    }

    private RespuestaLecturaDTO respuesta(int usuarioId, Pildora pildora, Premio premio, int programados) {
        int pildoraId = pildora.getPildoraId();
        Reto inmediato = respuestaDAO.findPildorasConInmediatoContestado(usuarioId).contains(pildoraId)
                ? null : retoDAO.findInmediatoActivo(pildoraId);
        EstadoResumen estado = inmediato == null ? EstadoResumen.HECHA : EstadoResumen.FALTA_RETO;
        return new RespuestaLecturaDTO(PremioDTO.de(premio), RetoDTO.de(inmediato), programados, estado.name());
    }

    private Instant fecha(String texto, Usuario usuario) {
        try {
            if (texto != null) {
                return Instant.parse(texto.trim());
            }
        } catch (DateTimeParseException e) {
            // Cae abajo: 400.
        }
        throw invalida(MotivosConocimiento.PETICION_INVALIDA, "conocimiento.peticion.fecha", usuario);
    }

    private PeticionConocimientoException invalida(String motivo, String clave, Usuario usuario, Object... args) {
        return new PeticionConocimientoException(motivo, textosService.texto(clave, usuario, args));
    }
}
