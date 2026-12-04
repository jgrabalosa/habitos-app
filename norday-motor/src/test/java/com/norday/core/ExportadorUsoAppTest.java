package com.norday.core;

import com.norday.core.model.Usuario;
import com.norday.core.model.UsoApp;
import com.norday.core.repository.IUsoAppDAO;
import com.norday.core.service.ExportadorUsoApp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExportadorUsoAppTest {

    @Mock
    private IUsoAppDAO usoAppDAO;

    @InjectMocks
    private ExportadorUsoApp exportador;

    @Test
    @SuppressWarnings("unchecked")
    void exportaAppPrimerUsoYUltimoUso() {
        Usuario usuario = new Usuario("Ana", "ana", "ana@norday.local", "secreto");
        usuario.setUsuarioId(1);
        when(usoAppDAO.findByUsuario(1)).thenReturn(List.of(
                new UsoApp(1, "habitos", LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 4)),
                new UsoApp(1, "enfoque", LocalDate.of(2026, 10, 2), LocalDate.of(2026, 11, 20))));

        Map<String, Object> datos = exportador.exportar(usuario);
        List<Map<String, Object>> apps = (List<Map<String, Object>>) datos.get("apps");

        assertEquals("usoApps", exportador.seccion());
        assertEquals(2, apps.size());
        assertEquals(Map.of("app", "habitos", "primerUso", "2026-08-01", "ultimoUso", "2026-12-04"), apps.get(0));
        assertEquals(Map.of("app", "enfoque", "primerUso", "2026-10-02", "ultimoUso", "2026-11-20"), apps.get(1));
    }
}
