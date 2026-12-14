package com.norday.habitos.service;

import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.gamificacion.service.ProgresoSeriesPort;
import com.norday.habitos.model.CalculoRitmo;
import com.norday.habitos.model.Habito;
import com.norday.habitos.repository.IHabitoDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Por dónde va el usuario en las series de logros de Norday Habits (T-121c).
 * Las cuentas son las mismas que usan los logros al otorgarse, sacadas a
 * métodos compartidos de LogrosHabitosService y CalculoRitmo:
 *
 * <ul>
 *   <li>DIAS_HABITO: los días hechos del hábito que más lleva (de todos los del
 *       usuario, activos o no, como al otorgar RACHA_n).</li>
 *   <li>REGISTROS: los registros completados en total.</li>
 *   <li>HABITOS_ACTIVOS: los hábitos activos.</li>
 *   <li>CATEGORIAS: las categorías distintas de los hábitos activos.</li>
 *   <li>RITMO: el mejor nivel de ritmo de un hábito activo, en la escala de los
 *       escalones: 0 ninguno, 1 «Buen ritmo», 2 «Gran ritmo», 3 «Imparable». El
 *       ritmo se lee sin escribir: preguntar el progreso no mueve el ancla.</li>
 * </ul>
 */
@Component
public class ProgresoSeriesHabitos implements ProgresoSeriesPort {

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private IHabitoDAO habitoDAO;

    @Autowired
    private LogrosHabitosService logrosHabitosService;

    @Autowired
    private RitmoService ritmoService;

    @Autowired
    private ZonaUsuarioService zonaUsuarioService;

    @Override
    public String app() {
        return AppNorday.HABITOS;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Integer> valores(int usuarioId) {
        Map<String, Integer> valores = new LinkedHashMap<>();
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return valores;

        int diasDelMayor = 0;
        for (Habito habito : habitoDAO.findByPropietario(usuario)) {
            diasDelMayor = Math.max(diasDelMayor, logrosHabitosService.diasHechosDe(habito));
        }
        List<Habito> activos = habitoDAO.findActivos(usuario);

        valores.put("DIAS_HABITO", diasDelMayor);
        valores.put("REGISTROS", logrosHabitosService.totalRegistros(usuarioId));
        valores.put("HABITOS_ACTIVOS", activos.size());
        valores.put("CATEGORIAS", LogrosHabitosService.categoriasDistintas(activos));
        valores.put("RITMO", CalculoRitmo.escalonDeRitmo(
                ritmoService.ritmosLeidosSinEscribir(activos, zonaUsuarioService.hoyDe(usuario)).values()));
        return valores;
    }
}
