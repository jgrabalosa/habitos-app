package com.norday.conocimiento.service;

import com.norday.conocimiento.model.CalculoRacha.Racha;
import com.norday.conocimiento.model.MotivoHoy;
import com.norday.conocimiento.model.NivelRuta;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.UsuarioPildora;
import com.norday.conocimiento.model.dto.BandejaMinimaDTO;
import com.norday.conocimiento.model.dto.HoyConocimientoDTO;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.conocimiento.model.dto.PrimerRetoDTO;
import com.norday.conocimiento.model.dto.RachaDTO;
import com.norday.conocimiento.model.dto.RutaEnCursoDTO;
import com.norday.conocimiento.repository.ILecturaPildoraDAO;
import com.norday.conocimiento.repository.IPildoraDAO;
import com.norday.conocimiento.repository.IRespuestaRetoDAO;
import com.norday.conocimiento.repository.ITemarioDAO;
import com.norday.conocimiento.repository.IUsuarioPildoraDAO;
import com.norday.conocimiento.repository.IUsuarioRetoDAO;
import com.norday.conocimiento.service.PildorasHechasService.Progreso;
import com.norday.core.model.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static com.norday.conocimiento.model.ParametrosConocimiento.RETOS_POR_SESION;

/**
 * La pestaña Hoy en una sola llamada. Solo lee: no bloquea, no reprograma
 * retos y no crea filas, así que se puede pedir cuantas veces haga falta.
 */
@Service
public class HoyConocimientoService {

    @Autowired private ILecturaPildoraDAO lecturaDAO;
    @Autowired private IRespuestaRetoDAO respuestaDAO;
    @Autowired private IUsuarioPildoraDAO usuarioPildoraDAO;
    @Autowired private IUsuarioRetoDAO usuarioRetoDAO;
    @Autowired private IPildoraDAO pildoraDAO;
    @Autowired private ITemarioDAO temarioDAO;
    @Autowired private PildorasHechasService hechasService;
    @Autowired private SubtemasService subtemasService;
    @Autowired private ResumenPildoraService resumenService;
    @Autowired private BandejaService bandejaService;
    @Autowired private RachaService rachaService;
    @Autowired private PildoraService pildoraService;
    @Autowired private RelojConocimiento reloj;
    @Autowired private InterruptorRetos retos;

    @Transactional(readOnly = true)
    public HoyConocimientoDTO hoy(Usuario usuario) {
        int usuarioId = usuario.getUsuarioId();
        Progreso progreso = hechasService.progreso(usuarioId);
        Set<Integer> hechas = progreso.hechas();

        RutaEnCursoDTO rutaEnCurso = null;
        List<Pildora> pildorasRuta = List.of();
        for (int temarioId : lecturaDAO.findRutasPorUltimaLectura(usuarioId)) {
            List<Pildora> pildoras = pildoraDAO.findActivasDeRuta(temarioId);
            int hechasRuta = (int) pildoras.stream().filter(p -> hechas.contains(p.getPildoraId())).count();
            Temario temario = temarioDAO.findById(temarioId);
            if (temario != null && hechasRuta < pildoras.size()) {
                rutaEnCurso = new RutaEnCursoDTO(temarioId, temario.getTitulo(), hechasRuta, pildoras.size());
                pildorasRuta = pildoras;
                break;
            }
        }

        Pildora siguiente = null;
        MotivoHoy motivo = null;
        List<Integer> faltaReto = retos.activos()
                ? lecturaDAO.findPildorasConRetoPendiente(usuarioId) : List.of();
        if (!faltaReto.isEmpty()) {
            siguiente = pildoraDAO.findById(faltaReto.get(0));
            motivo = MotivoHoy.FALTA_RETO;
        }
        // Lo que ha apuntado él va antes que lo que toca en la ruta.
        if (siguiente == null) {
            Set<Integer> cerradas = subtemasService.cerradas(usuarioId, progreso.leidas());
            for (UsuarioPildora fila : usuarioPildoraDAO.findCola(usuarioId)) {
                if (!cerradas.contains(fila.getPildora().getPildoraId())) {
                    siguiente = fila.getPildora();
                    motivo = MotivoHoy.COLA;
                    break;
                }
            }
        }
        if (siguiente == null && rutaEnCurso != null) {
            siguiente = primeraSinLeerDeNivelAbierto(pildorasRuta, progreso);
            motivo = siguiente == null ? null : MotivoHoy.RUTA;
        }
        if (siguiente == null) {
            List<Pildora> nuevas = pildoraDAO.findNuevasDeNivelUno(usuarioId, 1);
            if (!nuevas.isEmpty()) {
                siguiente = nuevas.get(0);
                motivo = MotivoHoy.NUEVA;
            }
        }

        BandejaService.Estado estado = bandejaService.estado(usuario);
        Racha racha = rachaService.de(usuario);
        Set<Integer> primeraVezHoy = respuestaDAO.findPildorasContestadasPorPrimeraVezEl(usuarioId, reloj.hoyDe(usuario));
        int hechasHoy = (int) hechas.stream().filter(primeraVezHoy::contains).count();

        return new HoyConocimientoDTO(
                siguiente == null ? null : resumenService.resumen(usuario, siguiente),
                siguiente == null ? null : pildoraService.portadaSvg(siguiente.getPildoraId()),
                motivo == null ? null : motivo.name(),
                new BandejaMinimaDTO(estado.pendientes(), RETOS_POR_SESION, estado.faltan(),
                        estado.pendientes() > 0 ? primerReto(usuario) : null),
                new RachaDTO(racha.dias(), racha.hoyCuenta(), racha.protectores(), racha.protegidaAyer()),
                rutaEnCurso, hechasHoy);
    }

    /** El vencido más antiguo, el mismo que abrirá la bandeja. Solo lee. */
    private PrimerRetoDTO primerReto(Usuario usuario) {
        int usuarioId = usuario.getUsuarioId();
        List<UsuarioReto> vencidos = usuarioRetoDAO.findVencidos(usuarioId, reloj.ahoraUtc(), 1);
        if (vencidos.isEmpty()) {
            return null;
        }
        Pildora pildora = vencidos.get(0).getReto().getPildora();
        LocalDate leida = lecturaDAO.findUltimoDiaPorPildora(usuarioId).get(pildora.getPildoraId());
        return new PrimerRetoDTO(pildora.getPildoraId(), pildora.getTitulo(), leida == null ? null : leida.toString(),
                resumenService.rama(pildora), pildoraService.portadaSvg(pildora.getPildoraId()));
    }

    /** La ruta va en orden: descartarla en el match no la salta. */
    private static Pildora primeraSinLeerDeNivelAbierto(List<Pildora> pildoras, Progreso progreso) {
        for (NivelRuta nivel : CandadoNiveles.calcular(pildoras, progreso.hechas())) {
            if (!nivel.abierto()) {
                continue;
            }
            for (Pildora pildora : nivel.pildoras()) {
                if (!progreso.leidas().contains(pildora.getPildoraId())) {
                    return pildora;
                }
            }
        }
        return null;
    }
}
