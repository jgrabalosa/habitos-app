package com.norday.conocimiento.service;

import com.norday.conocimiento.model.MotivosConocimiento;
import com.norday.conocimiento.model.UsuarioTemario;
import com.norday.conocimiento.model.dto.PeticionTemasDTO;
import com.norday.conocimiento.model.dto.SubtemaDTO;
import com.norday.conocimiento.model.dto.TemaDTO;
import com.norday.conocimiento.model.dto.TemasDTO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioTemarioDAO;
import com.norday.conocimiento.service.SubtemasService.Subtema;
import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.TextosService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** «Tus temas»: los temas con sus subtemas, y cuáles quiere cada uno. */
@Service
public class TemasService {

    @Autowired private IUsuarioDAO usuarioDAO;
    @Autowired private IUsuarioTemarioDAO usuarioTemarioDAO;
    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private SubtemasService subtemasService;
    @Autowired private InterruptorRetos retos;
    @Autowired private TextosService textosService;

    @Transactional(readOnly = true)
    public TemasDTO temas(Usuario usuario) {
        Set<Integer> leidas = lecturaDAO.findPildorasLeidas(usuario.getUsuarioId());
        // Una cuenta puede llegar de otra app de Norday: «nuevo» es que aquí no ha hecho nada.
        boolean nuevo = leidas.isEmpty() && usuarioTemarioDAO.findByUsuario(usuario.getUsuarioId()).isEmpty();
        return dto(nuevo, subtemasService.de(usuario.getUsuarioId(), leidas));
    }

    /**
     * Deja apagados esos subtemas y encendidos los demás. Llega lo apagado, no
     * lo encendido: un subtema que la app aún no conocía se queda encendido. Un
     * id que ya no está no cuenta. Al menos uno encendido.
     */
    @Transactional
    public TemasDTO guardar(Usuario usuario, PeticionTemasDTO peticion) {
        if (peticion == null || peticion.apagados() == null || peticion.apagados().contains(null)) {
            throw invalida(MotivosConocimiento.PETICION_INVALIDA, "conocimiento.peticion.mal_formada", usuario);
        }
        int usuarioId = usuario.getUsuarioId();
        // El usuario primero: dos cambios a la vez no chocan al crear las filas.
        if (!usuarioDAO.bloquear(usuarioId)) {
            throw new RecursoNoEncontradoException(textosService.texto("conocimiento.usuario.no.encontrado", usuario));
        }
        List<Subtema> subtemas = subtemasService.de(usuario);
        if (!subtemas.isEmpty() && subtemas.stream().allMatch(s -> peticion.apagados().contains(s.id()))) {
            throw invalida(MotivosConocimiento.FALTA_UN_TEMA, "conocimiento.temas.falta_uno", usuario);
        }
        Map<Integer, UsuarioTemario> filas = subtemasService.filasDe(usuarioId);
        for (Subtema subtema : subtemas) {
            boolean apagado = peticion.apagados().contains(subtema.id());
            UsuarioTemario fila = filas.get(subtema.id());
            // Se crea la fila también de los encendidos: dice que ya ha elegido.
            if (fila == null) {
                fila = new UsuarioTemario(usuario, subtema.temario());
                fila.setApagado(apagado);
                usuarioTemarioDAO.save(fila);
            } else if (fila.isApagado() != apagado) {
                fila.setApagado(apagado);
                usuarioTemarioDAO.update(fila);
            }
        }
        return dto(false, subtemasService.de(usuario));
    }

    private TemasDTO dto(boolean nuevo, List<Subtema> subtemas) {
        Map<Integer, TemaDTO> temas = new LinkedHashMap<>();
        for (Subtema s : subtemas) {
            TemaDTO tema = temas.computeIfAbsent(s.temario().getCategoria().getCategoriaId(),
                    id -> TemaDTO.de(s.temario().getCategoria(), new ArrayList<>()));
            tema.subtemas().add(new SubtemaDTO(s.id(), s.temario().getCodigo(), s.temario().getTitulo(),
                    s.temario().getDescripcion(), s.elegido(), s.leidas(), s.total()));
        }
        return new TemasDTO(nuevo, retos.activos(), List.copyOf(temas.values()));
    }

    private PeticionConocimientoException invalida(String motivo, String clave, Usuario usuario) {
        return new PeticionConocimientoException(motivo, textosService.texto(clave, usuario));
    }
}
