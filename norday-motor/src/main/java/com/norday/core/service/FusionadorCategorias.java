package com.norday.core.service;

import com.norday.core.model.Categoria;
import com.norday.core.model.Usuario;
import com.norday.core.repository.ICategoriaDAO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Juntar (T-213) un invitado con una cuenta: sus categorías propias pasan a la
 * cuenta (D-122), también las archivadas, para que lo que las lleva las
 * conserve.
 *
 * Si la cuenta ya tiene una sin archivar con el mismo nombre (recortado, sin
 * distinguir mayúsculas), las dos se funden: lo que llevaba la del invitado
 * pasa a la de la cuenta ({@link OyenteCategorias#alReasignar}) y la del
 * invitado queda archivada. El tope de propias no se aplica aquí: se
 * comprueba al crear, y juntar nunca quita la categoría a nada. Las dos
 * cuentas ya están bloqueadas (juntarInvitado).
 */
@Component
public class FusionadorCategorias implements FusionadorDatosUsuario {

    @Autowired
    private ICategoriaDAO categoriaDAO;

    @Autowired
    private List<OyenteCategorias> oyentes;

    @Override
    public void fusionar(Usuario invitado, Usuario destino) {
        Map<String, Categoria> deLaCuenta = new HashMap<>();
        for (Categoria c : categoriaDAO.findByCreador(destino)) {
            deLaCuenta.put(clave(c), c);
        }
        for (Categoria suya : categoriaDAO.findByCreadorConArchivadas(invitado)) {
            Categoria igual = suya.isArchivada() ? null : deLaCuenta.get(clave(suya));
            if (igual != null) {
                for (OyenteCategorias oyente : oyentes) {
                    oyente.alReasignar(suya.getCategoriaId(), igual.getCategoriaId());
                }
                suya.setArchivada(true);
            }
            suya.setCreador(destino);
            categoriaDAO.update(suya);
        }
    }

    private static String clave(Categoria c) {
        return c.getNombre().trim().toLowerCase(Locale.ROOT);
    }
}
