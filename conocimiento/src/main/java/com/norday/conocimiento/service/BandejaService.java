package com.norday.conocimiento.service;

import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.model.dto.BandejaDTO;
import com.norday.conocimiento.model.dto.PildoraMinimaDTO;
import com.norday.conocimiento.model.dto.RetoBandejaDTO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.norday.conocimiento.model.ParametrosConocimiento.LIMITE_ATRASADOS;
import static com.norday.conocimiento.model.ParametrosConocimiento.RETOS_POR_SESION;

/** Los retos que ya toca contestar, el freno y la regla de la ausencia. */
@Service
public class BandejaService {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private RelojConocimiento reloj;
    @Autowired private TextosService textosService;

    @Transactional
    public BandejaDTO bandeja(Usuario usuario) {
        int usuarioId = usuario.getUsuarioId();
        LocalDateTime ahora = reloj.ahoraUtc();
        // Casi nunca hay más de ocho: solo entonces se bloquea.
        if (usuarioRetoDAO.contarVencidos(usuarioId, ahora) > RETOS_POR_SESION) {
            repartirAtrasados(usuario, ahora);
        }
        List<UsuarioReto> vencidos = usuarioRetoDAO.findVencidos(usuarioId, ahora, RETOS_POR_SESION);
        Map<Integer, LocalDate> leidas = lecturaDAO.findUltimoDiaPorPildora(usuarioId);
        List<RetoBandejaDTO> retos = new ArrayList<>();
        for (UsuarioReto vencido : vencidos) {
            Reto reto = vencido.getReto();
            Pildora pildora = reto.getPildora();
            LocalDate leida = leidas.get(pildora.getPildoraId());
            retos.add(new RetoBandejaDTO(reto.getRetoId(), reto.getEnunciado(), List.copyOf(reto.getOpciones()),
                    new PildoraMinimaDTO(pildora.getPildoraId(), pildora.getTitulo()),
                    leida == null ? null : leida.toString()));
        }
        Estado estado = estado(usuario);
        return new BandejaDTO(RETOS_POR_SESION, estado.pendientes(), estado.atrasados(), estado.faltan(), retos);
    }

    /**
     * La regla de la ausencia: los ocho más antiguos se quedan y los demás se
     * reparten de ocho en ocho, desde mañana. Quien vuelve tras dos semanas
     * encuentra ocho retos, no treinta. Solo cambia cuándo vuelven: ni la
     * estabilidad ni la dificultad.
     */
    private void repartirAtrasados(Usuario usuario, LocalDateTime ahora) {
        if (!usuarioDAO.bloquear(usuario.getUsuarioId())) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.usuario.no.encontrado", usuario));
        }
        // Se leen después de bloquear: otra petición puede haberlos repartido ya.
        List<UsuarioReto> vencidos =
                usuarioRetoDAO.findVencidos(usuario.getUsuarioId(), ahora, Integer.MAX_VALUE);
        LocalDate manana = reloj.hoyDe(usuario).plusDays(1);
        for (int i = RETOS_POR_SESION; i < vencidos.size(); i++) {
            int dias = (i - RETOS_POR_SESION) / RETOS_POR_SESION;
            vencidos.get(i).setVenceEn(reloj.inicioDeDiaUtc(manana.plusDays(dias), usuario));
        }
    }

    /**
     * Cómo está la bandeja. {@code pendientes}: vencidos; {@code atrasados}:
     * vencidos antes de hoy; los dos, ocho como mucho. {@code faltan}: cuántos
     * hay que contestar para que se quite el freno; 0 si no frena.
     */
    public record Estado(int pendientes, int atrasados, int faltan) {}

    /**
     * Solo lee: es lo que miran el freno y Hoy. El freno cuenta los atrasados y
     * no los de hoy: quien va al día puede seguir leyendo.
     */
    public Estado estado(Usuario usuario) {
        int usuarioId = usuario.getUsuarioId();
        int pendientes = (int) Math.min(usuarioRetoDAO.contarVencidos(usuarioId, reloj.ahoraUtc()), RETOS_POR_SESION);
        LocalDateTime inicioDeHoy = reloj.inicioDeDiaUtc(reloj.hoyDe(usuario), usuario);
        int atrasados = (int) Math.min(usuarioRetoDAO.contarAtrasados(usuarioId, inicioDeHoy), RETOS_POR_SESION);
        return new Estado(pendientes, atrasados, Math.max(0, atrasados - LIMITE_ATRASADOS + 1));
    }
}
