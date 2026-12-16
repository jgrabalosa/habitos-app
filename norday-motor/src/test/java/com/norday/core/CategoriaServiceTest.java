package com.norday.core;

import com.norday.core.exception.RecursoNoEncontradoException;
import com.norday.core.model.Categoria;
import com.norday.core.model.Usuario;
import com.norday.core.model.dto.CategoriaEntradaDTO;
import com.norday.core.repository.ICategoriaDAO;
import com.norday.core.repository.IUsuarioDAO;
import com.norday.core.service.CategoriaService;
import com.norday.core.service.OyenteCategorias;
import com.norday.core.service.TextosService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** CategoriaService, ya en el motor (D-122): sin hábitos, con los oyentes. */
@ExtendWith(MockitoExtension.class)
class CategoriaServiceTest {

    @Mock
    private ICategoriaDAO categoriaDAO;

    @Mock
    private IUsuarioDAO usuarioDAO;

    @Mock
    private OyenteCategorias oyente;

    @Mock
    private TextosService textosService;

    @InjectMocks
    private CategoriaService categoriaService;

    private Usuario usuario;

    @BeforeEach
    void preparar() {
        // Mockito no inyecta listas: los oyentes van a mano.
        ReflectionTestUtils.setField(categoriaService, "oyentes", List.of(oyente));
        usuario = new Usuario();
        usuario.setUsuarioId(1);
    }

    @Test
    void unaCategoriaDelUsuarioNuncaSeQuedaConCodigoNiGlobal() {
        when(usuarioDAO.bloquear(1)).thenReturn(true);

        categoriaService.crear(usuario, new CategoriaEntradaDTO("  Mis cosas  ", "🍎"));

        // Lo que se guarda, no el objeto del test: ArgumentCaptor sobre el save.
        ArgumentCaptor<Categoria> guardada = ArgumentCaptor.forClass(Categoria.class);
        verify(categoriaDAO).save(guardada.capture());
        assertNull(guardada.getValue().getCodigo());
        assertFalse(guardada.getValue().isEsGlobal());
        assertFalse(guardada.getValue().isArchivada());
        assertEquals("Mis cosas", guardada.getValue().getNombre());
        assertEquals("🍎", guardada.getValue().getIcono());
        assertSame(usuario, guardada.getValue().getCreador());
    }

    @Test
    void bloqueaAlUsuarioAntesDeEscribirYAvisaAlCrear() {
        when(usuarioDAO.bloquear(1)).thenReturn(true);

        categoriaService.crear(usuario, new CategoriaEntradaDTO("Mis cosas", null));

        InOrder orden = inOrder(usuarioDAO, categoriaDAO, oyente);
        orden.verify(usuarioDAO).bloquear(1);
        orden.verify(categoriaDAO).save(any(Categoria.class));
        orden.verify(oyente).alCrear(usuario);
    }

    @Test
    void sinLaFilaDelUsuarioNoCreaNada() {
        when(usuarioDAO.bloquear(1)).thenReturn(false);

        assertThrows(RecursoNoEncontradoException.class,
                () -> categoriaService.crear(usuario, new CategoriaEntradaDTO("Mis cosas", null)));
        verify(categoriaDAO, never()).save(any());
        verifyNoInteractions(oyente);
    }

    @Test
    void borrarArchivaTrasAvisarYNoBorraLaFila() {
        Categoria categoria = new Categoria(null, "Comer", null, null, null, false, 0, usuario);
        categoria.setCategoriaId(7);
        when(categoriaDAO.findById(7)).thenReturn(categoria);
        when(usuarioDAO.bloquear(1)).thenReturn(true);

        categoriaService.eliminar(7);

        InOrder orden = inOrder(usuarioDAO, oyente, categoriaDAO);
        orden.verify(usuarioDAO).bloquear(1);
        orden.verify(oyente).alArchivar(7);
        ArgumentCaptor<Categoria> guardada = ArgumentCaptor.forClass(Categoria.class);
        orden.verify(categoriaDAO).update(guardada.capture());
        assertTrue(guardada.getValue().isArchivada());
        verify(categoriaDAO, never()).delete(anyInt());
    }

    @Test
    void borrarUnaYaArchivadaNoHaceNada() {
        Categoria categoria = new Categoria(null, "Comer", null, null, null, false, 0, usuario);
        categoria.setCategoriaId(7);
        categoria.setArchivada(true);
        when(categoriaDAO.findById(7)).thenReturn(categoria);

        categoriaService.eliminar(7);

        verifyNoInteractions(oyente, usuarioDAO);
        verify(categoriaDAO, never()).update(any());
    }
}
