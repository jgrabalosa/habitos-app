package com.norday.conocimiento.service;

import com.norday.conocimiento.model.MotivosConocimiento;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.model.dto.PeticionRespuestaDTO;
import com.norday.conocimiento.model.dto.PremioDTO;
import com.norday.conocimiento.model.dto.ResultadoRespuestaDTO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRetoDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.PremioConocimientoService.Premio;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.EstadoRepaso;
import com.norday.core.model.NotaRepaso;
import com.norday.core.model.ResultadoRepaso;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.ProgramadorRepaso;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Contestar un reto: la corrección, el repaso siguiente y el premio, todo en una transacción. */
@Service
public class RespuestaService {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IRetoDAO retoDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private ProgramadorRepaso programador;
    @Autowired private PremioConocimientoService premioService;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private BandejaService bandejaService;
    @Autowired private InterruptorRetos retos;
    @Autowired private RelojConocimiento reloj;
    @Autowired private TextosService textosService;

    /** {@code nueva}: 201; si no, la clave ya estaba guardada (200). */
    public record Resultado(ResultadoRespuestaDTO respuesta, boolean nueva) {}

    @Transactional
    public Resultado responder(Usuario usuario, int retoId, PeticionRespuestaDTO peticion) {
        UUID clave = peticion == null ? null : ClavesConocimiento.leer(peticion.clave());
        if (clave == null) {
            throw new PeticionConocimientoException(MotivosConocimiento.PETICION_INVALIDA,
                    textosService.texto("conocimiento.peticion.clave", usuario));
        }
        int usuarioId = usuario.getUsuarioId();
        if (!usuarioDAO.bloquear(usuarioId)) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.usuario.no.encontrado", usuario));
        }
        RespuestaReto guardada = respuestaDAO.findByClave(clave);
        if (guardada != null) {
            if (guardada.getUsuario().getUsuarioId() != usuarioId || guardada.getReto().getRetoId() != retoId
                    || peticion.opcion() == null || guardada.getOpcion() != peticion.opcion()) {
                throw new ConflictoConocimientoException(MotivosConocimiento.CLAVE_REUTILIZADA,
                        textosService.texto("conocimiento.clave.otra", usuario));
            }
            return new Resultado(yaGuardada(usuario, guardada), false);
        }
        if (!retos.activos()) {
            throw noPendiente(usuario);
        }
        Reto reto = retoDAO.findById(retoId);
        if (reto == null || !reto.isActivo()) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.reto.no.encontrado", usuario));
        }
        Integer opcion = peticion.opcion();
        if (opcion == null || opcion < 0 || opcion >= reto.getOpciones().size()) {
            throw new PeticionConocimientoException(MotivosConocimiento.OPCION_INVALIDA,
                    textosService.texto("conocimiento.opcion.invalida", usuario));
        }
        LocalDateTime ahora = reloj.ahoraUtc();
        LocalDate hoy = reloj.hoyDe(usuario);
        UsuarioReto repaso = repasoPendiente(usuario, reto, ahora);

        boolean acierto = reto.esCorrecta(opcion);
        Integer dias = repasar(usuario, repaso, acierto, ahora, hoy);
        RespuestaReto respuesta = new RespuestaReto(usuario, reto, clave, opcion, acierto, hoy, ahora);
        respuestaDAO.save(respuesta);
        Premio premio = premioService.pagarRespuesta(usuario, respuesta);
        return new Resultado(resultado(usuario, respuesta, premio, dias), true);
    }

    /** El repaso de ese reto si ya toca; 409 si no. */
    private UsuarioReto repasoPendiente(Usuario usuario, Reto reto, LocalDateTime ahora) {
        int usuarioId = usuario.getUsuarioId();
        int pildoraId = reto.getPildora().getPildoraId();
        // El inmediato se contesta una vez: si no, pagaría cada vez que se repitiera.
        if (reto.isInmediato() && respuestaDAO.findPildorasConInmediatoContestado(usuarioId).contains(pildoraId)) {
            throw noPendiente(usuario);
        }
        UsuarioReto repaso = usuarioRetoDAO.findByUsuarioYReto(usuarioId, reto.getRetoId());
        if (repaso == null && reto.isInmediato() && lecturaDAO.findPrimeraDe(usuarioId, pildoraId) != null) {
            // La leyó antes de que la píldora tuviera este reto inmediato: sin
            // esto se quedaría para siempre en «falta el reto».
            repaso = new UsuarioReto(usuario, reto, ahora);
            usuarioRetoDAO.save(repaso);
        }
        if (repaso == null || repaso.getVenceEn().isAfter(ahora)) {
            throw noPendiente(usuario);
        }
        return repaso;
    }

    private ConflictoConocimientoException noPendiente(Usuario usuario) {
        return new ConflictoConocimientoException(MotivosConocimiento.RETO_NO_PENDIENTE,
                textosService.texto("conocimiento.reto.no.pendiente", usuario));
    }

    /**
     * Apunta el repaso y cuándo vuelve: al empezar ese día del usuario.
     *
     * @return en cuántos días, o null si es el inmediato, que no vuelve.
     */
    private Integer repasar(Usuario usuario, UsuarioReto repaso, boolean acierto, LocalDateTime ahora, LocalDate hoy) {
        LocalDateTime ultimo = repaso.getUltimoRepaso();
        repaso.setRepasos(repaso.getRepasos() + 1);
        if (!acierto) {
            repaso.setFallos(repaso.getFallos() + 1);
        }
        repaso.setUltimoRepaso(ahora);
        if (repaso.getReto().isInmediato()) {
            return null;
        }
        EstadoRepaso anterior;
        long diasDesde = 0;
        // Por la estabilidad y no por los repasos: uno que fue el inmediato y
        // ya no lo es tiene repasos, pero FSRS aún no sabe nada de él.
        if (repaso.getEstabilidad() > 0) {
            anterior = new EstadoRepaso(repaso.getEstabilidad(), repaso.getDificultad());
            // Días del usuario, no horas: de anoche a esta mañana es un día.
            diasDesde = ChronoUnit.DAYS.between(reloj.diaDe(ultimo, usuario), hoy);
        } else {
            // Leer la píldora fue el primer repaso: acertar a los siete días de
            // leerla no puede traerlo de vuelta a los dos.
            LocalDate leida = lecturaDAO.findUltimoDiaPorPildora(usuario.getUsuarioId())
                    .get(repaso.getReto().getPildora().getPildoraId());
            anterior = leida == null ? null : programador.repasar(null, NotaRepaso.BIEN, 0).estado();
            diasDesde = leida == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(leida, hoy));
        }
        ResultadoRepaso resultado =
                programador.repasar(anterior, acierto ? NotaRepaso.BIEN : NotaRepaso.OTRA_VEZ, diasDesde);
        repaso.setEstabilidad(resultado.estado().estabilidad());
        repaso.setDificultad(resultado.estado().dificultad());
        repaso.setVenceEn(reloj.inicioDeDiaUtc(hoy.plusDays(resultado.dias()), usuario));
        return resultado.dias();
    }

    /** El reintento: el acierto y el premio, los guardados; lo demás, como está ahora. */
    private ResultadoRespuestaDTO yaGuardada(Usuario usuario, RespuestaReto respuesta) {
        Integer dias = null;
        if (!respuesta.getReto().isInmediato()) {
            UsuarioReto repaso = usuarioRetoDAO.findByUsuarioYReto(usuario.getUsuarioId(),
                    respuesta.getReto().getRetoId());
            dias = repaso == null ? 1 : (int) Math.max(1,
                    ChronoUnit.DAYS.between(respuesta.getDia(), reloj.diaDe(repaso.getVenceEn(), usuario)));
        }
        return resultado(usuario, respuesta, PremioConocimientoService.guardado(respuesta), dias);
    }

    private ResultadoRespuestaDTO resultado(Usuario usuario, RespuestaReto respuesta, Premio premio, Integer dias) {
        Reto reto = respuesta.getReto();
        BandejaService.Estado bandeja = bandejaService.estado(usuario);
        return new ResultadoRespuestaDTO(respuesta.isAcierto(), reto.getIndiceCorrecta(), reto.getExplicacion(),
                PremioDTO.de(premio), dias, bandeja.pendientes(), bandeja.faltan(),
                hechasService.estaHecha(usuario.getUsuarioId(), reto.getPildora().getPildoraId()));
    }
}
