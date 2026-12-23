package com.norday.conocimiento.service;

import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.ReglasSubtema;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.ITemarioDAO;
import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.gamificacion.model.Logro;
import com.norday.gamificacion.repository.ILogroDAO;
import com.norday.gamificacion.service.LogroService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Las medallas de los subtemas son logros: hasta cuatro por subtema (bronce,
 * plata, oro y diamante), en una serie propia. Salen del contenido, no de una
 * lista escrita: se crean y se ponen al día al arrancar y al importar, así que un
 * subtema nuevo trae los suyos.
 *
 * El código lleva el id del subtema, que no cambia nunca (el importador actualiza
 * por código). Uno que se retira deja de ofrecer los que faltan; los ganados se
 * quedan en su dueño.
 */
@Service
public class LogrosSubtemas {

    private static final Logger log = LoggerFactory.getLogger(LogrosSubtemas.class);

    private static final String PREFIJO = "CONO_SUBTEMA_";
    private static final int MAX_NOMBRE = 100;

    /** Lo que cambia de un cuarto a otro, del primero al cuarto. */
    private enum Metal {
        BRONCE("Bronce", "Lee un cuarto de la colección.", "Facil"),
        PLATA("Plata", "Lee la mitad de la colección.", "Medio"),
        ORO("Oro", "Lee tres cuartos de la colección.", "Dificil"),
        DIAMANTE("Diamante", "Completa la colección.", "Dificil");

        private final String nombre;
        private final String descripcion;
        private final String nivel;

        Metal(String nombre, String descripcion, String nivel) {
            this.nombre = nombre;
            this.descripcion = descripcion;
            this.nivel = nivel;
        }

        private static Metal de(int cuarto) {
            return values()[cuarto - 1];
        }
    }

    @Autowired private ILogroDAO logroDAO;
    @Autowired private LogroService logroService;
    @Autowired private ITemarioDAO temarioDAO;
    @Autowired private IPildoraDAO pildoraDAO;

    /** La serie de un subtema: {@code CONO_SUBTEMA_12}. */
    public static String serie(int temarioId) {
        return PREFIJO + temarioId;
    }

    /** El logro de un cuarto (1 a 4): {@code CONO_SUBTEMA_12_BRONCE}. */
    public static String codigo(int temarioId, int cuarto) {
        return serie(temarioId) + "_" + Metal.de(cuarto).name();
    }

    /**
     * Deja el catálogo como los subtemas publicados: crea los que falten, pone al
     * día nombre, puntos y escalón (que sube si el subtema crece) y desactiva los
     * de los que ya no están. Repetirlo no cambia nada.
     */
    @Transactional
    public void ponerCatalogoAlDia() {
        Map<Integer, Integer> totales = new HashMap<>();
        for (Pildora pildora : pildoraDAO.findActivasConRuta()) {
            totales.merge(pildora.getTemario().getTemarioId(), 1, Integer::sum);
        }
        Map<String, Logro> existentes = new HashMap<>();
        for (Logro logro : logroDAO.findAll()) {
            if (logro.getCodigo().startsWith(PREFIJO)) existentes.put(logro.getCodigo(), logro);
        }
        Set<String> vigentes = new HashSet<>();
        int cambios = 0;
        for (Temario temario : temarioDAO.findActivos(null)) {
            int total = totales.getOrDefault(temario.getTemarioId(), 0);
            for (int cuarto : ReglasSubtema.cuartos(total)) {
                String codigo = codigo(temario.getTemarioId(), cuarto);
                vigentes.add(codigo);
                if (poner(existentes.get(codigo), temario, cuarto, total)) cambios++;
            }
        }
        for (Logro logro : existentes.values()) {
            if (logro.isActivo() && !vigentes.contains(logro.getCodigo())) {
                logro.setActivo(false);
                logroDAO.update(logro);
                cambios++;
            }
        }
        if (cambios > 0) {
            log.info("Logros de los subtemas de Norday Conocimiento puestos al día: {}", cambios);
        }
    }

    /** Crea el logro o lo corrige; true si ha hecho falta. */
    private boolean poner(Logro logro, Temario temario, int cuarto, int total) {
        Metal metal = Metal.de(cuarto);
        String codigo = codigo(temario.getTemarioId(), cuarto);
        String nombre = nombre(temario.getTitulo(), metal);
        int puntos = ParametrosConocimiento.PUNTOS_MEDALLAS.get(cuarto - 1);
        int escalon = ReglasSubtema.pildorasPara(cuarto, total);
        if (logro == null) {
            Logro nuevo = new Logro(codigo, nombre, metal.descripcion, "Volumen", metal.nivel, puntos, null,
                    AppNorday.CONOCIMIENTO);
            nuevo.setSerie(serie(temario.getTemarioId()));
            nuevo.setEscalon(escalon);
            nuevo.setMedalla(metal.name());
            logroDAO.save(nuevo);
            return true;
        }
        if (logro.isActivo() && logro.getNombre().equals(nombre) && logro.getPuntos() == puntos
                && Objects.equals(logro.getEscalon(), escalon) && logro.getDescripcion().equals(metal.descripcion)) {
            return false;
        }
        logro.setActivo(true);
        logro.setNombre(nombre);
        logro.setDescripcion(metal.descripcion);
        logro.setPuntos(puntos);
        logro.setEscalon(escalon);
        logroDAO.update(logro);
        return true;
    }

    /** «Farolas · Bronce»; un título larguísimo se corta, el metal no. */
    private static String nombre(String titulo, Metal metal) {
        String cola = " · " + metal.nombre;
        int cabe = MAX_NOMBRE - cola.length();
        return (titulo.length() <= cabe ? titulo : titulo.substring(0, cabe - 1).stripTrailing() + "…") + cola;
    }

    /**
     * Da los logros de las medallas que ya tiene y aún no tenga como logro. Quien
     * llama tiene la transacción abierta y el usuario bloqueado: no se dan dos
     * veces.
     *
     * @param medallas de cada subtema, hasta qué cuarto lleva.
     * @return los códigos de los que ha dado, en orden.
     */
    public List<String> conceder(Usuario usuario, Map<Integer, Integer> medallas) {
        if (medallas.values().stream().noneMatch(m -> m > 0)) {
            return List.of();
        }
        Set<String> yaTiene = new HashSet<>(logroService.codigosDeUsuario(usuario.getUsuarioId()));
        List<String> dados = new ArrayList<>();
        medallas.forEach((temarioId, hasta) -> {
            for (int cuarto = 1; cuarto <= hasta; cuarto++) {
                String codigo = codigo(temarioId, cuarto);
                if (!yaTiene.contains(codigo) && logroService.otorgarSiNoTiene(usuario, codigo)) {
                    dados.add(codigo);
                }
            }
        });
        return dados;
    }
}
