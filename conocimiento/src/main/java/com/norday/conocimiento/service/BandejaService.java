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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.norday.conocimiento.model.ParametrosConocimiento.DIAS_SIN_FRENO;
import static com.norday.conocimiento.model.ParametrosConocimiento.LIMITE_ATRASADOS;
import static com.norday.conocimiento.model.ParametrosConocimiento.RETOS_POR_SESION;

/** Los retos que ya toca contestar, el freno y la regla de la ausencia. */
@Service
public class BandejaService {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private RachaService rachaService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private InterruptorRetos retos;
    @Autowired private TextosService textosService;

    /** Con los retos apagados, vacía. */
    @Transactional
    public BandejaDTO bandeja(Usuario usuario) {
        if (!retos.activos()) {
            return new BandejaDTO(RETOS_POR_SESION, 0, 0, 0, List.of());
        }
        int usuarioId = usuario.getUsuarioId();
        LocalDateTime ahora = reloj.ahoraUtc();
        // Casi nunca hay más de ocho: solo entonces se bloquea.
        if (usuarioRetoDAO.contarVencidos(usuarioId, ahora) > RETOS_POR_SESION) {
            repartirAtrasados(usuario, ahora);
        }
        List<UsuarioReto> vencidos = usuarioRetoDAO.findVencidos(usuarioId, ahora, RETOS_POR_SESION);
        Map<Integer, LocalDate> leidas = lecturaDAO.findUltimoDiaPorPildora(usuarioId);
        List<RetoBandejaDTO> aLaVista = new ArrayList<>();
        for (UsuarioReto vencido : vencidos) {
            Reto reto = vencido.getReto();
            Pildora pildora = reto.getPildora();
            LocalDate leida = leidas.get(pildora.getPildoraId());
            aLaVista.add(new RetoBandejaDTO(reto.getRetoId(), reto.getEnunciado(), List.copyOf(reto.getOpciones()),
                    new PildoraMinimaDTO(pildora.getPildoraId(), pildora.getTitulo()),
                    leida == null ? null : leida.toString()));
        }
        Estado estado = estado(usuario);
        return new BandejaDTO(RETOS_POR_SESION, estado.pendientes(), estado.atrasados(), estado.faltan(), aLaVista);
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
     * hay que contestar para abrir otra píldora nueva; 0 si no frena.
     */
    public record Estado(int pendientes, int atrasados, int faltan) {}

    /**
     * Solo lee: es lo que miran el freno y Hoy. El freno cuenta los atrasados y
     * no los de hoy: quien va al día puede seguir leyendo. La primera píldora
     * nueva del día se abre siempre, y los primeros días de uso, todas. Con los
     * retos apagados, todo a cero: nunca frena.
     */
    public Estado estado(Usuario usuario) {
        if (!retos.activos()) {
            return new Estado(0, 0, 0);
        }
        int usuarioId = usuario.getUsuarioId();
        int pendientes = (int) Math.min(usuarioRetoDAO.contarVencidos(usuarioId, reloj.ahoraUtc()), RETOS_POR_SESION);
        LocalDate hoy = reloj.hoyDe(usuario);
        LocalDateTime inicioDeHoy = reloj.inicioDeDiaUtc(hoy, usuario);
        int atrasados = (int) Math.min(usuarioRetoDAO.contarAtrasados(usuarioId, inicioDeHoy), RETOS_POR_SESION);
        int faltan = atrasados >= LIMITE_ATRASADOS && puedeFrenar(usuarioId, hoy)
                ? atrasados - LIMITE_ATRASADOS + 1 : 0;
        return new Estado(pendientes, atrasados, faltan);
    }

    /** Ya ha estrenado una píldora hoy y lleva más de DIAS_SIN_FRENO días de uso, contando hoy. */
    private boolean puedeFrenar(int usuarioId, LocalDate hoy) {
        if (!lecturaDAO.haEstrenadoPildoraEl(usuarioId, hoy)) {
            return false;
        }
        Set<LocalDate> dias = new HashSet<>(rachaService.dias(usuarioId));
        dias.add(hoy);
        return dias.size() > DIAS_SIN_FRENO;
    }
}
