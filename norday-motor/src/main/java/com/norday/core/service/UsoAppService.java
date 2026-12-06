package com.norday.core.service;

import com.norday.core.model.UsoApp;
import com.norday.core.repository.IUsoAppDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Qué apps del ecosistema usa cada usuario, y desde cuándo. Se anota como mucho
 * UNA vez al día (UTC) por usuario y app, en la primera petición autenticada
 * del día: el resto del día no toca la base de datos.
 *
 * El mapa vive en memoria, igual que en UltimoAccesoService: si el servidor se
 * reinicia se vacía y cada par provoca como mucho una escritura más ese día.
 *
 * Nunca rompe una petición: cualquier fallo se captura y deja una línea de log.
 * Sin esperas ni reintentos.
 *
 * Motor: no conoce ningún concepto de dominio.
 */
@Service
public class UsoAppService {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(UsoAppService.class);

    @Autowired
    private IUsoAppDAO usoAppDAO;

    /** Último día (UTC) anotado por usuario y app. */
    private final ConcurrentHashMap<String, LocalDate> ultimoDiaAnotado = new ConcurrentHashMap<>();

    public void anotar(int usuarioId, String appId) {
        anotar(usuarioId, appId, LocalDate.now(ZoneOffset.UTC));
    }

    /** Público solo para poder probar el cambio de día sin tocar el reloj. */
    public void anotar(int usuarioId, String appId, LocalDate hoy) {
        if (appId == null) {
            return;
        }
        try {
            String clave = usuarioId + ":" + appId;
            if (hoy.equals(ultimoDiaAnotado.get(clave))) {
                return;
            }
            usoAppDAO.anotar(usuarioId, appId, hoy);
            // Solo se apunta el día si la escritura no falló: si falla, la
            // siguiente petición lo reintenta.
            ultimoDiaAnotado.put(clave, hoy);
        } catch (Exception e) {
            log.warn("No se pudo anotar el uso de la app {} del usuario {}: {}",
                    appId, usuarioId, e.getMessage());
        }
    }

    /** Las apps del usuario, ordenadas por primer uso. */
    public List<UsoApp> appsDe(int usuarioId) {
        return usoAppDAO.findByUsuario(usuarioId);
    }
}
