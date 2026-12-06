package com.norday.core.service;

import com.norday.core.model.Usuario;
import com.norday.core.repository.IUsoAppDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Aporta a la exportación RGPD las apps que usa el usuario: cuáles, desde qué
 * día y hasta cuál.
 */
@Component
public class ExportadorUsoApp implements ExportadorDatosUsuario {

    @Autowired
    private IUsoAppDAO usoAppDAO;

    @Override
    public String seccion() {
        return "usoApps";
    }

    @Override
    public Map<String, Object> exportar(Usuario usuario) {
        List<Map<String, Object>> apps = usoAppDAO.findByUsuario(usuario.getUsuarioId()).stream()
                .map(uso -> {
                    Map<String, Object> mapa = new LinkedHashMap<>();
                    mapa.put("app", uso.getApp());
                    mapa.put("primerUso", ExportacionDatosService.texto(uso.getPrimerUso()));
                    mapa.put("ultimoUso", ExportacionDatosService.texto(uso.getUltimoUso()));
                    return mapa;
                })
                .collect(Collectors.toList());
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("apps", apps);
        return datos;
    }
}
