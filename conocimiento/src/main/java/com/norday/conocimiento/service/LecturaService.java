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
import com.norday.conocimiento.model.dto.CuentaSubtemaDTO;
import com.norday.conocimiento.model.dto.PeticionLecturaDTO;
import com.norday.conocimiento.model.dto.PremioDTO;
import com.norday.conocimiento.model.dto.RachaDTO;
import com.norday.conocimiento.model.dto.RespuestaLecturaDTO;
import com.norday.conocimiento.model.dto.RetoDTO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRetoDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.PremioConocimientoService.Premio;
import com.norday.conocimiento.service.SubtemasService.Avance;
import com.norday.conocimiento.service.SubtemasService.Subtema;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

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
    @Autowired private InterruptorRetos retos;
    @Autowired private SubtemasService subtemasService;
    @Autowired private RachaService rachaService;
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

        Set<Integer> leidasAntes = lecturaDAO.findPildorasLeidas(usuarioId);
        boolean primera = !leidasAntes.contains(pildoraId);
        LocalDate dia = reloj.diaDe(leida, usuario);
        LocalDateTime leidaEn = LocalDateTime.ofInstant(leida, ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        LecturaPildora lectura = new LecturaPildora(usuario, pildora, clave, dia, leidaEn);
        lecturaDAO.save(lectura);
        marcarLeida(usuario, pildora);
        List<Integer> diasRetos = retos.activos() && pildora.isActiva()
                ? programarRetos(usuario, pildora, leidaEn, dia) : List.of();
        Premio premio = premioService.pagarLectura(usuario, lectura, primera);
        Avance avance = subtemasService.ponerAlDia(usuario, temarioDe(pildora), leidasAntes);
        if (avance != null) {
            lectura.setMedallas(textoDeMedallas(avance.medallas()));
            lectura.setAbrioNivel(avance.hanSalido());
            // Los de las medallas, detrás de los demás: se celebran juntos y una vez.
            premio = premioService.conLogros(lectura, premio, avance.logros());
        }
        return new Resultado(respuesta(usuario, lectura, premio, diasRetos,
                avance == null ? null : avance.subtema()), true);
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
     * vencido desde que terminó de leer; los demás, en su orden, al empezar el
     * día 1, 7 y 21 desde la lectura (ParametrosConocimiento.DIAS_RETOS).
     *
     * @return a cuántos días vence cada uno que ha creado, sin el inmediato.
     */
    private List<Integer> programarRetos(Usuario usuario, Pildora pildora, LocalDateTime leidaEn, LocalDate dia) {
        Set<Integer> yaTiene = usuarioRetoDAO.findRetosProgramados(usuario.getUsuarioId(), pildora.getPildoraId());
        List<Integer> diasRetos = new ArrayList<>();
        int puesto = 0;
        for (Reto reto : retoDAO.findActivosDePildora(pildora.getPildoraId())) {
            // El puesto lo gasta también el que ya tiene: uno nuevo no se cuela en su sitio.
            int dias = reto.isInmediato() ? 0 : diasDelReto(puesto++);
            if (yaTiene.contains(reto.getRetoId())) {
                continue;
            }
            usuarioRetoDAO.save(new UsuarioReto(usuario, reto,
                    reto.isInmediato() ? leidaEn : reloj.inicioDeDiaUtc(dia.plusDays(dias), usuario)));
            if (!reto.isInmediato()) {
                diasRetos.add(dias);
            }
        }
        return diasRetos;
    }

    /** A cuántos días de la lectura vence el reto no inmediato de ese puesto, desde 0. */
    private static int diasDelReto(int puesto) {
        List<Integer> dias = ParametrosConocimiento.DIAS_RETOS;
        return dias.get(Math.min(puesto, dias.size() - 1));
    }

    /**
     * El reintento: el premio, el de la fila; los retos programados, los que
     * creó esa lectura si fue la primera (releer no programa); las medallas y
     * si salieron nuevas, lo de la fila; el reto inmediato, el estado, la
     * cuenta del subtema y la racha, como están ahora. Los días, los que les
     * tocaban por su puesto: vence_en no sirve, cambia al contestarlos.
     */
    private RespuestaLecturaDTO yaGuardada(LecturaPildora lectura) {
        Integer temarioId = temarioDe(lectura.getPildora());
        Subtema subtema = subtemasService.de(lectura.getUsuario()).stream()
                .filter(s -> temarioId != null && s.id() == temarioId).findFirst().orElse(null);
        int usuarioId = lectura.getUsuario().getUsuarioId();
        int pildoraId = lectura.getPildora().getPildoraId();
        boolean primera = lecturaDAO.findPrimeraDe(usuarioId, pildoraId).getId() == lectura.getId();
        int programados = retos.activos() && primera
                ? (int) usuarioRetoDAO.contarNoInmediatos(usuarioId, pildoraId) : 0;
        return respuesta(lectura.getUsuario(), lectura, PremioConocimientoService.guardado(lectura),
                IntStream.range(0, programados).mapToObj(LecturaService::diasDelReto).toList(), subtema);
    }

    private static Integer temarioDe(Pildora pildora) {
        return pildora.getTemario() == null ? null : pildora.getTemario().getTemarioId();
    }

    private static String textoDeMedallas(List<Integer> medallas) {
        return medallas.isEmpty() ? null
                : medallas.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static List<Integer> listaDeMedallas(String texto) {
        return texto == null || texto.isBlank() ? List.of()
                : Arrays.stream(texto.split(",")).map(Integer::valueOf).toList();
    }

    private static List<String> logrosDeMedallas(LecturaPildora lectura) {
        Integer temarioId = temarioDe(lectura.getPildora());
        return temarioId == null ? List.of() : listaDeMedallas(lectura.getMedallas()).stream()
                .map(cuarto -> LogrosSubtemas.codigo(temarioId, cuarto)).toList();
    }

    private RespuestaLecturaDTO respuesta(Usuario usuario, LecturaPildora lectura, Premio premio,
                                          List<Integer> diasRetos, Subtema subtema) {
        int usuarioId = usuario.getUsuarioId();
        int pildoraId = lectura.getPildora().getPildoraId();
        Reto inmediato = !retos.activos()
                || respuestaDAO.findPildorasConInmediatoContestado(usuarioId).contains(pildoraId)
                ? null : retoDAO.findInmediatoActivo(pildoraId);
        EstadoResumen estado = inmediato == null ? EstadoResumen.HECHA : EstadoResumen.FALTA_RETO;
        return new RespuestaLecturaDTO(PremioDTO.de(premio), RetoDTO.de(inmediato), diasRetos.size(), diasRetos,
                estado.name(), subtema == null ? null : CuentaSubtemaDTO.de(subtema),
                listaDeMedallas(lectura.getMedallas()), logrosDeMedallas(lectura), lectura.isAbrioNivel(),
                RachaDTO.de(rachaService.de(usuario)));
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
