package com.norday.gamificacion.service;

import com.norday.core.model.AppNorday;
import com.norday.core.model.UsoApp;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.UsoAppService;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.model.UsuarioLogro;
import com.norday.gamificacion.model.dto.ProgresoSerieDTO;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.repository.IUsuarioLogroDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Por dónde va un usuario en cada serie de logros de las apps que usa (T-121c).
 * Solo lee: el valor de cada serie lo pide al puerto de la app
 * (ProgresoSeriesPort) en el momento, y nada se guarda.
 *
 * Una serie es el conjunto de logros activos con el mismo {@code logro.serie},
 * ordenados por {@code escalon}. De cada una sale la medalla del escalón más
 * alto que el usuario tiene (puede tener uno aunque su valor de hoy sea menor:
 * los activos bajan) y el primer escalón que no tiene, con lo que le falta.
 */
@Service
public class ProgresoLogrosService {

    /** Serie sin cifras que contar: va por niveles y no tiene «faltan». */
    static final String SERIE_SIN_FALTAN = "RITMO";

    @Autowired
    private List<ProgresoSeriesPort> puertos;

    @Autowired
    private UsoAppService usoAppService;

    @Autowired
    private ILogroDAO logroDAO;

    @Autowired
    private IUsuarioLogroDAO usuarioLogroDAO;

    @Autowired
    private IUsuarioDAO usuarioDAO;

    @Transactional(readOnly = true)
    public List<ProgresoSerieDTO> progresoDe(int usuarioId) {
        List<ProgresoSerieDTO> resultado = new ArrayList<>();
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return resultado;

        Map<String, TreeMap<Integer, Logro>> escalonesPorSerie = escalonesPorSerie();
        Set<Integer> conseguidos = new HashSet<>();
        for (UsuarioLogro ul : usuarioLogroDAO.findByUsuario(usuario)) {
            conseguidos.add(ul.getLogro().getLogroId());
        }

        for (String app : appsDelUsuario(usuarioId)) {
            for (ProgresoSeriesPort puerto : puertos) {
                if (!app.equals(puerto.app())) continue;
                Map<String, String> nombres = puerto.nombres();
                for (Map.Entry<String, Integer> serie : puerto.valores(usuarioId).entrySet()) {
                    TreeMap<Integer, Logro> escalones = escalonesPorSerie.get(serie.getKey());
                    if (escalones == null) continue;
                    resultado.add(progresoDeSerie(serie.getKey(), nombres.get(serie.getKey()), app,
                            serie.getValue(), escalones, conseguidos));
                }
            }
        }
        return resultado;
    }

    private ProgresoSerieDTO progresoDeSerie(String serie, String nombre, String app, int valor,
                                             TreeMap<Integer, Logro> escalones, Set<Integer> conseguidos) {
        String medalla = null;
        ProgresoSerieDTO.Siguiente siguiente = null;
        for (Logro logro : escalones.values()) {
            if (conseguidos.contains(logro.getLogroId())) {
                medalla = logro.getMedalla();
            } else if (siguiente == null) {
                Integer faltan = SERIE_SIN_FALTAN.equals(serie)
                        ? null : Math.max(logro.getEscalon() - valor, 0);
                siguiente = new ProgresoSerieDTO.Siguiente(
                        logro.getCodigo(), logro.getEscalon(), logro.getMedalla(), faltan);
            }
        }
        return new ProgresoSerieDTO(serie, nombre, app, valor, medalla, siguiente);
    }

    /**
     * Los logros activos con serie, agrupados por serie y ordenados por escalón.
     * Si dos escalones de una serie chocaran en número, el segundo pisaría al
     * primero: el catálogo no lo permite (SeriesLogrosTest).
     */
    private Map<String, TreeMap<Integer, Logro>> escalonesPorSerie() {
        Map<String, TreeMap<Integer, Logro>> porSerie = new java.util.HashMap<>();
        for (Logro logro : logroDAO.findActivos()) {
            if (logro.getSerie() == null || logro.getEscalon() == null) continue;
            porSerie.computeIfAbsent(logro.getSerie(), s -> new TreeMap<>())
                    .put(logro.getEscalon(), logro);
        }
        return porSerie;
    }

    /**
     * Las apps de usuario_app, en el orden de AppNorday.ORDEN. Sin ninguna fila
     * (no debería pasar tras la V47) cuenta la de siempre, como en el catálogo.
     */
    private List<String> appsDelUsuario(int usuarioId) {
        List<String> apps = new ArrayList<>(usoAppService.appsDe(usuarioId).stream()
                .map(UsoApp::getApp).distinct().toList());
        if (apps.isEmpty()) apps.add(AppNorday.HABITOS);
        apps.sort(Comparator.comparingInt(app -> {
            int i = AppNorday.ORDEN.indexOf(app);
            return i < 0 ? Integer.MAX_VALUE : i;
        }));
        return apps;
    }
}
