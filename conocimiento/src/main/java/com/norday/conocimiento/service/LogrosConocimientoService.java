package com.norday.conocimiento.service;

import com.norday.conocimiento.config.LogrosConocimientoInitializer;
import com.norday.conocimiento.model.CalculoRacha;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO.ResumenRespuestas;
import com.norday.core.model.Usuario;
import com.norday.gamificacion.service.LogroService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static com.norday.conocimiento.config.LogrosConocimientoInitializer.*;

/**
 * Los logros de Norday Conocimiento. Son logros de estado: se miran cada vez
 * que se lee o se contesta, no solo al cruzar el umbral, así que una lectura
 * que llega tarde también los da. No se retiran nunca.
 *
 * Quien llama tiene la transacción abierta y el usuario bloqueado: dos
 * peticiones a la vez no pueden dar el mismo logro dos veces. Por eso mismo
 * aquí se pregunta lo justo: cada consulta se hace solo si falta algún logro
 * que salga de ella, y a quien ya los tiene todos no se le pregunta nada.
 */
@Service
public class LogrosConocimientoService {

    @Autowired private LogroService logroService;
    @Autowired private RachaService rachaService;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private RelojConocimiento reloj;
    @Autowired private InterruptorRetos retos;

    /** @param yaTiene los códigos de los logros que el usuario ya tenía. */
    public void evaluar(Usuario usuario, Set<String> yaTiene) {
        Faltan faltan = new Faltan(usuario, yaTiene);
        mirarPildoras(faltan);
        mirarRespuestas(faltan);
        mirarDias(faltan);
        if (faltan.alguno(RELECTURA)) {
            faltan.dar(RELECTURA, lecturaDAO.haReleidoOtroDia(usuario.getUsuarioId()));
        }
    }

    private void mirarPildoras(Faltan faltan) {
        boolean niveles = faltan.alguno(NIVEL_COMPLETO) || faltan.algunoDe(RUTAS, LogrosConocimientoInitializer::rutas);
        if (!niveles && !faltan.alguno(PRIMERA_PILDORA, TRES_RAMAS) && !faltan.algunoDe(PILDORAS, LogrosConocimientoInitializer::pildoras)) {
            return;
        }
        PildorasHechasService.Progreso progreso = hechasService.progreso(faltan.usuario.getUsuarioId());
        Set<Integer> hechas = progreso.hechas();
        faltan.dar(PRIMERA_PILDORA, !progreso.leidas().isEmpty());
        faltan.darEscalones(PILDORAS, LogrosConocimientoInitializer::pildoras, hechas.size());
        if (hechas.isEmpty()) return;
        if (faltan.alguno(TRES_RAMAS)) {
            faltan.dar(TRES_RAMAS, ramasDe(hechas) >= 3);
        }
        if (niveles) {
            Collection<List<Pildora>> rutas = pildorasPorRuta();
            faltan.dar(NIVEL_COMPLETO, hayNivelCompleto(rutas, hechas));
            faltan.darEscalones(RUTAS, LogrosConocimientoInitializer::rutas, completas(rutas, hechas));
        }
    }

    private void mirarRespuestas(Faltan faltan) {
        if (!retos.activos()) return;
        if (!faltan.alguno(PRIMER_ACIERTO, PRIMER_REPASO, PRIMERA_A_7_DIAS, DEL_FALLO)
                && !faltan.algunoDe(ACIERTOS, LogrosConocimientoInitializer::aciertos) && !faltan.algunoDe(MEMORIA, LogrosConocimientoInitializer::memoria)) {
            return;
        }
        ResumenRespuestas respuestas = respuestasDe(faltan.usuario.getUsuarioId());
        faltan.dar(PRIMER_ACIERTO, respuestas.aciertos() >= 1);
        faltan.dar(PRIMER_REPASO, respuestas.repasos() >= 1);
        faltan.dar(PRIMERA_A_7_DIAS, respuestas.aLaPrimera() >= 1);
        faltan.dar(DEL_FALLO, respuestas.delFallo() >= 1);
        faltan.darEscalones(ACIERTOS, LogrosConocimientoInitializer::aciertos, respuestas.aciertos());
        faltan.darEscalones(MEMORIA, LogrosConocimientoInitializer::memoria, respuestas.recordados());
    }

    private void mirarDias(Faltan faltan) {
        if (!faltan.alguno(DE_VUELTA) && !faltan.algunoDe(RACHAS, LogrosConocimientoInitializer::racha)
                && !faltan.algunoDe(DIAS, LogrosConocimientoInitializer::dias)) {
            return;
        }
        LocalDate hoy = reloj.hoyDe(faltan.usuario);
        Set<LocalDate> dias = rachaService.dias(faltan.usuario.getUsuarioId());
        // La mejor y no la de hoy: cuenta la lectura que llega tarde y rellena un hueco.
        faltan.darEscalones(RACHAS, LogrosConocimientoInitializer::racha, CalculoRacha.calcular(dias, hoy).mejor());
        faltan.darEscalones(DIAS, LogrosConocimientoInitializer::dias, hasta(dias, hoy));
        faltan.dar(DE_VUELTA,
                CalculoRacha.haVuelto(dias, hoy, ParametrosConocimiento.DIAS_SIN_ACTIVIDAD_PARA_AUSENTE));
    }

    // Las cuentas de abajo las usa también el progreso de las series
    // (ProgresoSeriesConocimiento): una sola cuenta para los dos.

    public ResumenRespuestas respuestasDe(int usuarioId) {
        return respuestaDAO.resumenParaLogros(usuarioId, ParametrosConocimiento.DIAS_PARA_RECORDAR);
    }

    /** Los días distintos con actividad, sin los posteriores a hoy (pasa al cambiar de zona horaria). */
    public static int hasta(Set<LocalDate> dias, LocalDate hoy) {
        return (int) dias.stream().filter(d -> !d.isAfter(hoy)).count();
    }

    /** Cuántas rutas activas, con el mínimo de píldoras, tiene enteras. */
    public int rutasCompletas(Set<Integer> hechas) {
        return hechas.isEmpty() ? 0 : completas(pildorasPorRuta(), hechas);
    }

    private static int completas(Collection<List<Pildora>> rutas, Set<Integer> hechas) {
        return (int) rutas.stream()
                .filter(ruta -> ruta.size() >= ParametrosConocimiento.MINIMO_RUTA_PARA_LOGRO)
                .filter(ruta -> ruta.stream().allMatch(p -> hechas.contains(p.getPildoraId())))
                .count();
    }

    /** Cuántas ramas principales distintas hay entre las píldoras hechas. */
    private int ramasDe(Set<Integer> hechas) {
        Set<Integer> ramas = new HashSet<>();
        for (PildoraCategoria principal : pildoraDAO.findPrincipales(hechas)) {
            ramas.add(principal.getCategoria().getCategoriaId());
        }
        return ramas.size();
    }

    private Collection<List<Pildora>> pildorasPorRuta() {
        Map<Integer, List<Pildora>> porRuta = new LinkedHashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            porRuta.computeIfAbsent(pildora.getTemario().getTemarioId(), t -> new ArrayList<>()).add(pildora);
        }
        return porRuta.values();
    }

    /** Alguna ruta con un nivel, con el mínimo de píldoras, donde todas están hechas. */
    private static boolean hayNivelCompleto(Collection<List<Pildora>> rutas, Set<Integer> hechas) {
        for (List<Pildora> ruta : rutas) {
            Map<Integer, List<Pildora>> porNivel = ruta.stream().collect(Collectors.groupingBy(Pildora::getNivel));
            for (List<Pildora> nivel : porNivel.values()) {
                if (nivel.size() >= ParametrosConocimiento.MINIMO_NIVEL_PARA_LOGRO
                        && nivel.stream().allMatch(p -> hechas.contains(p.getPildoraId()))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Los logros que aún no tiene ese usuario: solo esos se preguntan y se dan. */
    private final class Faltan {

        private final Usuario usuario;
        private final Set<String> yaTiene;

        private Faltan(Usuario usuario, Set<String> yaTiene) {
            this.usuario = usuario;
            this.yaTiene = yaTiene;
        }

        private boolean alguno(String... codigos) {
            for (String codigo : codigos) {
                if (!yaTiene.contains(codigo)) return true;
            }
            return false;
        }

        private boolean algunoDe(int[] escalones, IntFunction<String> codigo) {
            for (int escalon : escalones) {
                if (alguno(codigo.apply(escalon))) return true;
            }
            return false;
        }

        private void dar(String codigo, boolean merece) {
            if (merece && alguno(codigo)) {
                logroService.otorgarSiNoTiene(usuario, codigo);
            }
        }

        private void darEscalones(int[] escalones, IntFunction<String> codigo, long valor) {
            for (int escalon : escalones) {
                dar(codigo.apply(escalon), valor >= escalon);
            }
        }
    }
}
