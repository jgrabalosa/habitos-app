package com.norday.enfoque.service;

import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.gamificacion.service.ProgresoSeriesPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Por dónde va el usuario en las series de logros de Norday Focus (T-121c). Las
 * cuentas son las de LogrosEnfoqueService, las mismas que al otorgar:
 *
 * <ul>
 *   <li>ENFOQUE_DIAS: los días distintos con alguna sesión que cuenta.</li>
 *   <li>ENFOQUE_HORAS: las horas enteras de todas ellas.</li>
 *   <li>ENFOQUE_SEGUIDOS: los días seguidos con sesión que terminan hoy, el de
 *       su zona. Es la misma cuenta que al otorgar, que termina en el día de la
 *       sesión nueva: quien hoy no ha hecho ninguna ve 0.</li>
 *   <li>ENFOQUE_SESION: la duración objetivo más alta entre sus sesiones
 *       completadas, en minutos; 0 si ninguna.</li>
 * </ul>
 */
@Component
public class ProgresoSeriesEnfoque implements ProgresoSeriesPort {

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Autowired
    private LogrosEnfoqueService logrosEnfoqueService;

    @Autowired
    private ZonaUsuarioService zonaUsuarioService;

    @Autowired
    private RelojEnfoque reloj;

    @Override
    public String app() {
        return AppNorday.ENFOQUE;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Integer> valores(int usuarioId) {
        Map<String, Integer> valores = new LinkedHashMap<>();
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return valores;

        LocalDate hoy = LocalDate.ofInstant(reloj.ahora(), zonaUsuarioService.zonaDe(usuario));
        valores.put("ENFOQUE_DIAS", logrosEnfoqueService.diasConSesion(usuarioId));
        valores.put("ENFOQUE_HORAS", (int) logrosEnfoqueService.horasTotales(usuarioId));
        valores.put("ENFOQUE_SEGUIDOS", logrosEnfoqueService.rachaHasta(usuarioId, hoy));
        valores.put("ENFOQUE_SESION", logrosEnfoqueService.sesionMasLarga(usuarioId));
        return valores;
    }
}
