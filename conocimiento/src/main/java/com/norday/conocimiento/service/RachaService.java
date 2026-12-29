package com.norday.conocimiento.service;

import com.norday.conocimiento.model.CalculoRacha;
import com.norday.conocimiento.model.CalculoRacha.Racha;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** Los días en que el usuario ha leído o contestado algo, y su racha (ver CalculoRacha). */
@Service
public class RachaService {

    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private RelojConocimiento reloj;

    public Set<LocalDate> dias(int usuarioId) {
        Set<LocalDate> dias = new HashSet<>(lecturaDAO.findDias(usuarioId));
        dias.addAll(respuestaDAO.findDias(usuarioId));
        return dias;
    }

    /** La racha a día de hoy, en la zona del usuario. */
    public Racha de(Usuario usuario) {
        return CalculoRacha.calcular(dias(usuario.getUsuarioId()), reloj.hoyDe(usuario));
    }
}
