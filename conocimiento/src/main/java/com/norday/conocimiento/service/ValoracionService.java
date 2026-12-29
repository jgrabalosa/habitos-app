package com.norday.conocimiento.service;

import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.ValoracionPildora;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IValoracionPildoraDAO;
import com.norday.core.model.Usuario;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

@Service
public class ValoracionService {

    @Autowired
    private TextosService textosService;

    @Autowired
    private IPildoraDAO pildoraDAO;

    @Autowired
    private ILecturaPildoraDAO lecturaDAO;

    @Autowired
    private IValoracionPildoraDAO valoracionDAO;

    @Autowired
    private RelojConocimiento reloj;

    /** Una por píldora: valorar otra vez cambia la de antes. */
    public void valorar(Usuario usuario, int pildoraId, int puntuacion, String notaPersonal) {
        if (puntuacion < 1 || puntuacion > 5) {
            throw new IllegalArgumentException("La puntuación debe estar entre 1 y 5");
        }

        if (lecturaDAO.findPrimeraDe(usuario.getUsuarioId(), pildoraId) == null) {
            throw new IllegalArgumentException(textosService.texto("conocimiento.valoracion.sin.leer", usuario));
        }

        LocalDateTime ahora = reloj.ahoraUtc();
        ValoracionPildora valoracion = valoracionDAO.findByUsuarioYPildora(usuario, pildoraId);

        if (valoracion == null) {
            Pildora pildora = pildoraDAO.findById(pildoraId);
            valoracion = new ValoracionPildora(usuario, pildora, puntuacion, notaPersonal, ahora);
            valoracionDAO.save(valoracion);
        } else {
            valoracion.setPuntuacion(puntuacion);
            valoracion.setNotaPersonal(notaPersonal);
            valoracion.setFecha(ahora);
            valoracionDAO.update(valoracion);
        }
    }
}
