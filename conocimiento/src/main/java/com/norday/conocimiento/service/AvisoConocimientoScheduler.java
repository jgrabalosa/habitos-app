package com.norday.conocimiento.service;

import com.norday.conocimiento.model.AvisoConocimiento;
import com.norday.conocimiento.model.ParametrosConocimiento;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.repository.IAvisoConocimientoDAO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.core.model.AppNorday;
import com.norday.core.model.Usuario;
import com.norday.core.service.DispositivoService;
import com.norday.core.service.NotificacionService;
import com.norday.core.service.TextosService;
import com.norday.core.service.ZonaUsuarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * El aviso diario de Norday Conocimiento: como mucho uno al día, a la hora que
 * el usuario eligió (en su zona), solo si ese día no ha leído nada y ha leído
 * algo en los últimos 14. Habla de lo que tiene por leer o, si no hay, de un
 * subtema del que le quedan por conseguir; sin ninguna de las dos cosas, calla.
 * Solo al token de Conocimiento. Se apunta antes de enviar: mejor perder un
 * aviso que repetirlo. Con los retos encendidos, los pendientes van primero.
 * Reglas en docs/Logicas/03, «Aviso de Conocimiento».
 *
 * El barrido no es transaccional: ninguna transacción abierta mientras se
 * llama a Firebase.
 */
@Component
public class AvisoConocimientoScheduler {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AvisoConocimientoScheduler.class);

    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IAvisoConocimientoDAO avisoDAO;
    @Autowired private AvisoConocimientoService avisoService;
    @Autowired private RachaService rachaService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private InterruptorRetos retos;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private MatchService matchService;
    @Autowired private DispositivoService dispositivoService;
    @Autowired private NotificacionService notificacionService;
    @Autowired private ZonaUsuarioService zonaUsuarioService;
    @Autowired private TextosService textosService;

    @Scheduled(cron = "0 0/5 * * * *")
    public void enviarAvisos() {
        enviarAvisos(reloj.ahora());
    }

    /** El barrido tal como lo vería el reloj en ese instante; los tests fijan la hora. */
    public void enviarAvisos(Instant ahora) {
        LocalDateTime ahoraUtc = LocalDateTime.ofInstant(ahora, ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        // Los de retos y los que han hecho algo en los días que valen (y uno más por
        // las zonas): sin repetir por id. Cada uno se criba después en la suya.
        Map<Integer, Usuario> candidatos = new LinkedHashMap<>();
        if (retos.activos()) {
            for (Usuario u : usuarioRetoDAO.findUsuariosConRetosEnBandeja(ahoraUtc)) {
                candidatos.putIfAbsent(u.getUsuarioId(), u);
            }
        }
        LocalDate desde = LocalDateTime.ofInstant(ahora, ZoneOffset.UTC).toLocalDate()
                .minusDays(ParametrosConocimiento.DIAS_CON_AVISO + 1);
        for (Usuario u : lecturaDAO.findUsuariosConActividadDesde(desde)) {
            candidatos.putIfAbsent(u.getUsuarioId(), u);
        }
        if (candidatos.isEmpty()) {
            return;
        }

        Map<Integer, AvisoConocimiento> avisos = avisoDAO.findByUsuarios(candidatos.keySet());
        Map<Integer, LocalDate> hoyDe = new LinkedHashMap<>();
        Map<Integer, Usuario> enSuHora = new LinkedHashMap<>();
        for (Usuario usuario : candidatos.values()) {
            try {
                AvisoConocimiento aviso = avisos.get(usuario.getUsuarioId());
                boolean activo = aviso == null || aviso.isActivo();
                LocalTime hora = aviso == null ? ParametrosConocimiento.HORA_AVISO : aviso.getHora();
                ZoneId zona = zonaUsuarioService.zonaDe(usuario);
                ZonedDateTime local = ahora.atZone(zona);
                LocalDate hoy = local.toLocalDate();
                if (!activo || (aviso != null && hoy.equals(aviso.getUltimoAviso()))) {
                    continue;
                }
                int minutos = local.getHour() * 60 + local.getMinute();
                int inicio = hora.getHour() * 60 + hora.getMinute();
                // La ventana no pasa de medianoche.
                int fin = Math.min(inicio + ParametrosConocimiento.MINUTOS_MARGEN_AVISO, 24 * 60);
                if (minutos >= inicio && minutos < fin) {
                    enSuHora.put(usuario.getUsuarioId(), usuario);
                    hoyDe.put(usuario.getUsuarioId(), hoy);
                }
            } catch (RuntimeException e) {
                log.warn("No se pudo evaluar el aviso de Conocimiento del usuario {}", usuario.getUsuarioId(), e);
            }
        }
        if (enSuHora.isEmpty()) {
            return;
        }

        // El token de Conocimiento, no el de otra app. Una consulta para todos.
        Map<Integer, String> tokens = dispositivoService.tokensDe(enSuHora.keySet(), AppNorday.CONOCIMIENTO);
        int enviados = 0;
        for (Usuario usuario : enSuHora.values()) {
            int id = usuario.getUsuarioId();
            String token = tokens.get(id);
            if (token == null || token.isBlank()) {
                continue;
            }
            try {
                if (avisar(usuario, hoyDe.get(id), token, ahoraUtc)) {
                    enviados++;
                }
            } catch (RuntimeException e) {
                // Un usuario con un dato malo (o un envío que falla) no deja sin aviso a los demás.
                log.warn("No se pudo mandar el aviso de Conocimiento al usuario {}", id, e);
            }
        }
        if (enviados > 0) {
            log.info("Avisos de Conocimiento enviados: {}", enviados);
        }
    }

    private boolean avisar(Usuario usuario, LocalDate hoy, String token, LocalDateTime ahoraUtc) {
        int id = usuario.getUsuarioId();
        Set<LocalDate> dias = rachaService.dias(id);
        if (dias.contains(hoy)) {
            return false;
        }
        Texto texto = texto(usuario, dias, hoy, ahoraUtc);
        if (texto == null) {
            return false;
        }

        // Primero se apunta, después se envía.
        if (!avisoService.apuntar(id, hoy)) {
            return false;
        }
        boolean tokenInvalido = notificacionService.enviarNotificacion(token, texto.titulo(), texto.cuerpo());
        if (tokenInvalido) {
            dispositivoService.olvidarToken(id, AppNorday.CONOCIMIENTO, token);
            return false;
        }
        return true;
    }

    private record Texto(String titulo, String cuerpo) {}

    /** Qué se le dice; null si no hay nada que decirle. */
    private Texto texto(Usuario usuario, Set<LocalDate> dias, LocalDate hoy, LocalDateTime ahoraUtc) {
        int id = usuario.getUsuarioId();
        long vencidos = retos.activos() ? usuarioRetoDAO.contarVencidos(id, ahoraUtc) : 0;
        if (vencidos > 0) {
            return new Texto(textosService.texto("push.conocimiento.aviso.titulo", usuario), vencidos == 1
                    ? textosService.texto("push.conocimiento.aviso.uno", usuario)
                    : textosService.texto("push.conocimiento.aviso.varios", usuario,
                            (int) Math.min(vencidos, ParametrosConocimiento.RETOS_POR_SESION)));
        }
        LocalDate desde = hoy.minusDays(ParametrosConocimiento.DIAS_CON_AVISO);
        if (dias.stream().noneMatch(d -> !d.isBefore(desde))) {
            return null;
        }
        // De la que lleva más tiempo a la más nueva: la última que dijo que sí.
        List<UsuarioPildora> porLeer = usuarioPildoraDAO.findCola(id);
        if (!porLeer.isEmpty()) {
            return new Texto(textosService.texto("push.conocimiento.aviso.porleer.titulo", usuario,
                    porLeer.get(porLeer.size() - 1).getPildora().getTitulo()),
                    textosService.texto("push.conocimiento.aviso.porleer", usuario));
        }
        // Las que le pueden salir vienen barajadas: cada día, un subtema u otro.
        List<Pildora> elegibles = matchService.elegibles(usuario);
        if (elegibles.isEmpty()) {
            return null;
        }
        return new Texto(textosService.texto("push.conocimiento.aviso.subtema.titulo", usuario,
                elegibles.get(0).getTemario().getTitulo()),
                textosService.texto("push.conocimiento.aviso.subtema", usuario));
    }
}
