package com.norday.enfoque.service;

import com.norday.core.model.Usuario;
import com.norday.core.service.ExportacionDatosService;
import com.norday.core.service.ExportadorDatosUsuario;
import com.norday.enfoque.model.EtiquetaEnfoque;
import com.norday.enfoque.model.SesionEnfoque;
import com.norday.enfoque.repository.IEtiquetaEnfoqueDAO;
import com.norday.enfoque.repository.ISesionEnfoqueDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Aporta a la exportación RGPD las sesiones de Norday Focus del usuario, de la
 * más antigua a la más reciente, cada una con el nombre de su etiqueta, y sus
 * etiquetas propias, también las archivadas (T-216a).
 *
 * Sin la clave: es un detalle del protocolo entre la app y el servidor, no un
 * dato del usuario (la misma regla que registro.clave_cliente).
 */
@Component
public class ExportadorEnfoque implements ExportadorDatosUsuario {

    @Autowired
    private ISesionEnfoqueDAO sesionDAO;

    @Autowired
    private IEtiquetaEnfoqueDAO etiquetaDAO;

    @Override
    public String seccion() {
        return "enfoque";
    }

    @Override
    public Map<String, Object> exportar(Usuario usuario) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("sesiones", sesionDAO.findByUsuario(usuario.getUsuarioId()).stream()
                .map(this::datosSesion)
                .collect(Collectors.toList()));
        datos.put("etiquetas", etiquetaDAO.todas(usuario.getUsuarioId()).stream()
                .map(this::datosEtiqueta)
                .collect(Collectors.toList()));
        return datos;
    }

    private Map<String, Object> datosEtiqueta(EtiquetaEnfoque etiqueta) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("nombre", etiqueta.getNombre());
        mapa.put("color", etiqueta.getColor());
        mapa.put("orden", etiqueta.getOrden());
        mapa.put("archivada", etiqueta.isArchivada());
        mapa.put("creadaEn", ExportacionDatosService.texto(etiqueta.getCreadaEn()));
        return mapa;
    }

    private Map<String, Object> datosSesion(SesionEnfoque sesion) {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put("inicioUtc", ExportacionDatosService.texto(sesion.getInicioUtc()));
        mapa.put("duracionSeg", sesion.getDuracionSeg());
        mapa.put("duracionObjetivoMin", sesion.getDuracionObjetivoMin());
        mapa.put("estado", sesion.getEstado().name());
        mapa.put("dia", ExportacionDatosService.texto(sesion.getDia()));
        mapa.put("minutos", sesion.minutos());
        mapa.put("destinoTipo", sesion.getDestinoTipo());
        mapa.put("destinoId", sesion.getDestinoRef());
        mapa.put("etiqueta", sesion.getEtiqueta() == null ? null : sesion.getEtiqueta().getNombre());
        mapa.put("aporteEstado", sesion.getAporteEstado().name());
        mapa.put("aporteMotivo", sesion.getAporteMotivo());
        mapa.put("minutosAportados", sesion.getMinutosAportados());
        mapa.put("monedasAportadas", sesion.getMonedasAportadas());
        mapa.put("xpAportada", sesion.getXpAportada());
        mapa.put("logrosAportados", sesion.logros());
        mapa.put("premioMonedas", sesion.getPremioMonedas());
        mapa.put("premioXp", sesion.getPremioXp());
        mapa.put("premioLogros", sesion.logrosDelPremio());
        mapa.put("creadoEn", ExportacionDatosService.texto(sesion.getCreadoEn()));
        return mapa;
    }
}
