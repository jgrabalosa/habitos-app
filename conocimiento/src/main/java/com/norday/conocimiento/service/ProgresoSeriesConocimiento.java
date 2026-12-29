package com.norday.conocimiento.service;

import com.norday.conocimiento.model.CalculoRacha;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.repository.IRespuestaRetoDAO.ResumenRespuestas;
import com.norday.conocimiento.repository.ITemarioDAO;
import com.norday.conocimiento.service.SubtemasService.Subtema;
import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.gamificacion.service.ProgresoSeriesPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static com.norday.conocimiento.config.LogrosConocimientoInitializer.*;

/**
 * Por dónde va el usuario en las series de logros de Norday Conocimiento. Las
 * cuentas son las de LogrosConocimientoService, las mismas que al otorgar:
 *
 * <ul>
 *   <li>CONO_MEMORIA: los retos distintos recordados tras una semana o más sin verlos.</li>
 *   <li>CONO_ACIERTOS: los aciertos en total.</li>
 *   <li>CONO_RACHA: la racha de hoy, la que enseña la app. El logro se da con la
 *       mejor, que nunca es menor.</li>
 *   <li>CONO_DIAS: los días distintos en que ha leído o contestado algo.</li>
 *   <li>CONO_PILDORAS: las píldoras hechas.</li>
 *   <li>CONO_RUTAS: las rutas enteras. Puede bajar si a una ruta le llegan
 *       píldoras nuevas; la medalla no se pierde.</li>
 * </ul>
 *
 * Y una por subtema (LogrosSubtemas): cuántas de las suyas ha leído.
 *
 * Con los retos apagados, las dos primeras no salen.
 */
@Component
public class ProgresoSeriesConocimiento implements ProgresoSeriesPort {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private LogrosConocimientoService logrosService;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private RachaService rachaService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private InterruptorRetos retos;
    @Autowired private SubtemasService subtemasService;
    @Autowired private ITemarioDAO temarioDAO;

    @Override
    public String app() {
        return AppNorday.CONOCIMIENTO;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Integer> valores(int usuarioId) {
        Map<String, Integer> valores = new LinkedHashMap<>();
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return valores;

        LocalDate hoy = reloj.hoyDe(usuario);
        Set<LocalDate> dias = rachaService.dias(usuarioId);
        Set<Integer> hechas = hechasService.progreso(usuarioId).hechas();
        if (retos.activos()) {
            ResumenRespuestas respuestas = logrosService.respuestasDe(usuarioId);
            valores.put(SERIE_MEMORIA, (int) respuestas.recordados());
            valores.put(SERIE_ACIERTOS, (int) respuestas.aciertos());
        }
        valores.put(SERIE_RACHA, CalculoRacha.calcular(dias, hoy).dias());
        valores.put(SERIE_DIAS, LogrosConocimientoService.hasta(dias, hoy));
        valores.put(SERIE_PILDORAS, hechas.size());
        valores.put(SERIE_RUTAS, logrosService.rutasCompletas(hechas));
        for (Subtema subtema : subtemasService.de(usuario)) {
            valores.put(LogrosSubtemas.serie(subtema.id()), subtema.leidas());
        }
        return valores;
    }

    /** Las de los subtemas se llaman como ellos: la app no puede saberlo. */
    @Override
    @Transactional(readOnly = true)
    public Map<String, String> nombres() {
        Map<String, String> nombres = new HashMap<>();
        for (Temario temario : temarioDAO.findActivos(null)) {
            nombres.put(LogrosSubtemas.serie(temario.getTemarioId()), temario.getTitulo());
        }
        return nombres;
    }
}
