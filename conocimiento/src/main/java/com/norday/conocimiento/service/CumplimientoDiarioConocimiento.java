package com.norday.conocimiento.service;

import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.ZonaUsuarioService;
import com.norday.gamificacion.model.AvanceDeHoy;
import com.norday.gamificacion.service.CumplimientoDiarioPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static com.norday.conocimiento.model.ParametrosConocimiento.DIAS_CON_ACTIVIDAD_PARA_EN_USO;
import static com.norday.conocimiento.model.ParametrosConocimiento.DIAS_EN_USO;
import static com.norday.conocimiento.model.ParametrosConocimiento.DIAS_SIN_ACTIVIDAD_PARA_AUSENTE;

/**
 * Cómo va hoy el usuario en Norday Conocimiento, para el ánimo de Nori. El
 * motor junta esta respuesta con la de las otras apps (CumplimientoCombinado).
 * «Actividad» es un día con alguna lectura o respuesta.
 *
 * <ul>
 *   <li>En uso: actividad en 3 días distintos de los últimos 14, contando hoy.</li>
 *   <li>Uso reciente: alguna actividad en esos 14 días.</li>
 *   <li>COMPLETO: actividad hoy y la bandeja de retos vacía (o los retos apagados).</li>
 *   <li>EMPEZADO: actividad hoy, con retos aún en la bandeja.</li>
 *   <li>AUSENTE: 3 días enteros o más sin actividad antes de hoy, contando desde
 *       el último día con actividad o desde el alta si es posterior o no hay
 *       ninguno.</li>
 *   <li>SIN_EMPEZAR: lo demás.</li>
 * </ul>
 *
 * «Hoy» es el del usuario. Solo depende de DAOs, RachaService y los relojes:
 * MascotaService depende de este puerto, y con PremioConocimientoService,
 * BandejaService o RespuestaService aquí se cerraría un ciclo.
 */
@Component
public class CumplimientoDiarioConocimiento implements CumplimientoDiarioPort {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private RachaService rachaService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private ZonaUsuarioService zonaUsuarioService;
    @Autowired private InterruptorRetos retos;

    @Override
    public boolean enUso(int usuarioId) {
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return false;
        LocalDate hoy = reloj.hoyDe(usuario);
        LocalDate desde = hoy.minusDays(DIAS_EN_USO - 1);
        return rachaService.dias(usuarioId).stream()
                .filter(d -> !d.isBefore(desde) && !d.isAfter(hoy))
                .count() >= DIAS_CON_ACTIVIDAD_PARA_EN_USO;
    }

    @Override
    public boolean usoReciente(int usuarioId) {
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return false;
        LocalDate hoy = reloj.hoyDe(usuario);
        LocalDate desde = hoy.minusDays(DIAS_EN_USO - 1);
        return rachaService.dias(usuarioId).stream().anyMatch(d -> !d.isBefore(desde) && !d.isAfter(hoy));
    }

    @Override
    public boolean hoyCumplido(int usuarioId) {
        return comoVaHoy(usuarioId) == AvanceDeHoy.COMPLETO;
    }

    @Override
    public AvanceDeHoy comoVaHoy(int usuarioId) {
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return AvanceDeHoy.SIN_EMPEZAR;
        LocalDate hoy = reloj.hoyDe(usuario);
        Set<LocalDate> dias = rachaService.dias(usuarioId);
        if (dias.contains(hoy)) {
            return !retos.activos() || usuarioRetoDAO.contarVencidos(usuarioId, reloj.ahoraUtc()) == 0
                    ? AvanceDeHoy.COMPLETO : AvanceDeHoy.EMPEZADO;
        }
        return sinActividadEl(hoy, referencia(usuario, ultimoAntesDe(dias, hoy)));
    }

    /** Cada día siguiente, sin más actividad: la misma cuenta de ausencia que la de hoy. */
    @Override
    public List<AvanceDeHoy> comoVaLosProximosDias(int usuarioId, int dias) {
        if (dias <= 0) return List.of();
        Usuario usuario = usuarioDAO.findById(usuarioId);
        if (usuario == null) return Collections.nCopies(dias, AvanceDeHoy.SIN_EMPEZAR);
        LocalDate hoy = reloj.hoyDe(usuario);
        LocalDate referencia = referencia(usuario,
                ultimoAntesDe(rachaService.dias(usuarioId), hoy.plusDays(1)));
        List<AvanceDeHoy> avances = new ArrayList<>();
        for (int i = 1; i <= dias; i++) {
            avances.add(sinActividadEl(hoy.plusDays(i), referencia));
        }
        return avances;
    }

    private static LocalDate ultimoAntesDe(Set<LocalDate> dias, LocalDate limite) {
        return dias.stream().filter(d -> d.isBefore(limite)).max(LocalDate::compareTo).orElse(null);
    }

    /** Desde cuándo se cuentan los días sin actividad: la última o, si el alta es posterior o no hay, el alta. */
    private LocalDate referencia(Usuario usuario, LocalDate ultima) {
        LocalDate referencia = ultima;
        if (usuario.getFechaRegistro() != null) {
            ZoneId zona = zonaUsuarioService.zonaDe(usuario);
            // fechaRegistro se guarda en UTC; el día es el del usuario.
            LocalDate alta = usuario.getFechaRegistro().atZone(ZoneOffset.UTC).withZoneSameInstant(zona).toLocalDate();
            if (referencia == null || alta.isAfter(referencia)) referencia = alta;
        }
        return referencia;
    }

    private static AvanceDeHoy sinActividadEl(LocalDate dia, LocalDate referencia) {
        if (referencia == null) return AvanceDeHoy.SIN_EMPEZAR;
        long diasSin = ChronoUnit.DAYS.between(referencia, dia) - 1;
        return diasSin >= DIAS_SIN_ACTIVIDAD_PARA_AUSENTE ? AvanceDeHoy.AUSENTE : AvanceDeHoy.SIN_EMPEZAR;
    }
}
