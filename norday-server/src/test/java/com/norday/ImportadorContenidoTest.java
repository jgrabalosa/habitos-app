package com.norday;

import com.norday.conocimiento.contenido.ContenidoInvalidoException;
import com.norday.conocimiento.contenido.Gravedad;
import com.norday.conocimiento.contenido.ImportadorContenido;
import com.norday.conocimiento.contenido.Problema;
import com.norday.conocimiento.contenido.ResumenImportacion;
import com.norday.conocimiento.model.Categoria;
import com.norday.conocimiento.model.Fuente;
import com.norday.conocimiento.model.LecturaPildora;
import com.norday.conocimiento.model.Pildora;
import com.norday.conocimiento.model.PildoraAutor;
import com.norday.conocimiento.model.PildoraCategoria;
import com.norday.conocimiento.model.PildoraFuente;
import com.norday.conocimiento.model.PildoraTarjeta;
import com.norday.conocimiento.model.RespuestaReto;
import com.norday.conocimiento.model.Reto;
import com.norday.conocimiento.model.Temario;
import com.norday.conocimiento.model.TipoFuente;
import com.norday.conocimiento.model.TipoPildora;
import com.norday.conocimiento.model.TipoTarjeta;
import com.norday.conocimiento.model.UsuarioReto;
import com.norday.core.model.Usuario;
import com.norday.core.security.JwtUtil;
import com.norday.gamificacion.service.MascotaService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La carga del contenido (T-325) contra Postgres de verdad, con el ejemplo de T-324 copiado a un directorio
 * temporal y estropeado a medida. El {@code @Transactional} del test y el del importador son la misma
 * transacción: en los tests que esperan una excepción, la comprobación va sin {@code em.clear()} (la sesión
 * tiene que seguir limpia, así que una escritura a medias se vería) y la excepción es la última importación.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ImportadorContenidoTest {

    private static final Path EJEMPLO = Path.of("..", "conocimiento", "src", "test", "resources", "contenido-ejemplo");
    private static final String RUTA = "rutas/cocina/pan-de-cada-dia/";
    private static final String MD = RUTA + "01-pan-duro.md";
    private static final String MD2 = RUTA + "02-otra.md";
    private static final String JSON = RUTA + "01-pan-duro-sitios.json";
    private static final String A = "cocina-pan-duro";
    private static final String B = "cocina-otra";

    @Autowired private ImportadorContenido importador;
    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private MascotaService mascotaService;

    @PersistenceContext
    private EntityManager em;

    @TempDir
    Path tmp;
    private Path carpeta;

    @BeforeEach
    void copiarElEjemplo() throws IOException {
        carpeta = tmp.resolve("contenido");
        try (Stream<Path> todo = Files.walk(EJEMPLO)) {
            for (Path origen : todo.toList()) {
                Path destino = carpeta.resolve(EJEMPLO.relativize(origen).toString());
                if (Files.isDirectory(origen)) {
                    Files.createDirectories(destino);
                } else {
                    Files.copy(origen, destino);
                }
            }
        }
    }

    // ------------------------------------------------------------- ayudas de la carpeta

    private String leer(String rel) throws IOException {
        return Files.readString(carpeta.resolve(rel));
    }

    private void escribir(String rel, String texto) throws IOException {
        Files.createDirectories(carpeta.resolve(rel).getParent());
        Files.writeString(carpeta.resolve(rel), texto);
    }

    private static String sust(String texto, String de, String a) {
        assertTrue(texto.contains(de), "no está: " + de);
        return texto.replace(de, a);
    }

    private void cambiar(String rel, String de, String a) throws IOException {
        escribir(rel, sust(leer(rel), de, a));
    }

    private void version(String rel, int n) throws IOException {
        String texto = leer(rel);
        assertTrue(texto.contains("\nversion: "));
        escribir(rel, texto.replaceFirst("(?m)^version: \\d+$", "version: " + n));
    }

    /** La segunda píldora: copia de la primera con otros códigos. */
    private void escribirSegunda() throws IOException {
        escribir(MD2, sust(sust(leer(MD), "codigo: cocina-pan-duro\n", "codigo: cocina-otra\n"),
                "cocina-pan-duro-r", "cocina-otra-r"));
    }

    /** Los retos 2 y 3 fuera: queda solo el primero. */
    private static String conUnReto(String md, String prefijo) {
        int desde = md.indexOf("  - codigo: " + prefijo + "-r2\n");
        int hasta = md.indexOf("procedencia:\n");
        assertTrue(desde > 0 && hasta > desde);
        return md.substring(0, desde) + md.substring(hasta);
    }

    private ResumenImportacion importar() {
        ResumenImportacion r = importador.importar(carpeta);
        em.flush();
        em.clear();
        return r;
    }

    // ------------------------------------------------------------- ayudas de la base

    private Pildora pildora(String codigo) {
        return em.createQuery("SELECT p FROM Pildora p WHERE p.codigo = :c", Pildora.class)
                .setParameter("c", codigo).getSingleResult();
    }

    private long cuantasPildoras(String codigo) {
        return em.createQuery("SELECT COUNT(p) FROM Pildora p WHERE p.codigo = :c", Long.class)
                .setParameter("c", codigo).getSingleResult();
    }

    private Reto reto(String codigo) {
        return em.createQuery("SELECT r FROM Reto r WHERE r.codigo = :c", Reto.class)
                .setParameter("c", codigo).getSingleResult();
    }

    private Temario ruta(String codigo) {
        return em.createQuery("SELECT t FROM Temario t WHERE t.codigo = :c", Temario.class)
                .setParameter("c", codigo).getSingleResult();
    }

    private long cuantasRutas(String codigo) {
        return em.createQuery("SELECT COUNT(t) FROM Temario t WHERE t.codigo = :c", Long.class)
                .setParameter("c", codigo).getSingleResult();
    }

    private List<PildoraTarjeta> tarjetas(String codigo) {
        return em.createQuery("SELECT t FROM PildoraTarjeta t WHERE t.pildora.codigo = :c ORDER BY t.orden",
                PildoraTarjeta.class).setParameter("c", codigo).getResultList();
    }

    private List<Integer> idsTarjetas(String codigo) {
        return tarjetas(codigo).stream().map(PildoraTarjeta::getId).toList();
    }

    private List<Reto> retos(String codigo) {
        return em.createQuery("SELECT r FROM Reto r WHERE r.pildora.codigo = :c ORDER BY r.retoId", Reto.class)
                .setParameter("c", codigo).getResultList();
    }

    @SuppressWarnings("unchecked")
    private List<String> filasDeOpciones(String codigoReto) {
        return em.createNativeQuery("SELECT CAST(o.ctid AS text) FROM reto_opcion o JOIN reto r "
                        + "ON r.reto_id = o.reto_id WHERE r.codigo = :c ORDER BY o.orden")
                .setParameter("c", codigoReto).getResultList();
    }

    private Usuario nuevoUsuario() {
        Usuario u = new Usuario();
        u.setNombre("Test Importador");
        u.setUsername("test-imp-" + System.nanoTime());
        u.setEmail("test-imp-" + System.nanoTime() + "@example.com");
        u.setContrasena("contrasenaDePrueba");
        u.setProveedorAuth("LOCAL");
        u.setFechaRegistro(LocalDateTime.now());
        u.setIdioma("es");
        u.setZonaHoraria("Europe/Madrid");
        em.persist(u);
        return u;
    }

    private record Repaso(int usuarioRetoId, int usuarioId, int lecturaId) {}

    /** Un usuario que ha leído la píldora y ha repasado su reto: lo que el importador no puede tocar. */
    private Repaso repasoDe(String codigoPildora, String codigoReto) {
        Usuario u = nuevoUsuario();
        Pildora p = pildora(codigoPildora);
        Reto r = reto(codigoReto);
        UsuarioReto ur = new UsuarioReto(u, r, LocalDateTime.of(2026, 12, 30, 8, 0));
        ur.setEstabilidad(3.5);
        ur.setDificultad(4.25);
        ur.setRepasos(2);
        ur.setFallos(1);
        em.persist(ur);
        em.persist(new RespuestaReto(u, r, UUID.randomUUID(), 1, true, LocalDate.of(2026, 12, 21),
                LocalDateTime.of(2026, 12, 21, 9, 0)));
        LecturaPildora l = new LecturaPildora(u, p, UUID.randomUUID(), LocalDate.of(2026, 12, 21),
                LocalDateTime.of(2026, 12, 21, 9, 0));
        em.persist(l);
        em.flush();
        em.clear();
        return new Repaso(ur.getId(), u.getUsuarioId(), l.getId());
    }

    private void compruebaElRepasoIntacto(Repaso repaso, String codigoReto) {
        UsuarioReto ur = em.find(UsuarioReto.class, repaso.usuarioRetoId());
        assertNotNull(ur);
        assertEquals(codigoReto, ur.getReto().getCodigo());
        assertEquals(3.5, ur.getEstabilidad());
        assertEquals(4.25, ur.getDificultad());
        assertEquals(2, ur.getRepasos());
        assertEquals(1, ur.getFallos());
        assertEquals(LocalDateTime.of(2026, 12, 30, 8, 0), ur.getVenceEn());
        assertEquals(1L, em.createQuery("SELECT COUNT(x) FROM RespuestaReto x WHERE x.usuario.usuarioId = :u "
                        + "AND x.reto.codigo = :r", Long.class)
                .setParameter("u", repaso.usuarioId()).setParameter("r", codigoReto).getSingleResult());
        assertNotNull(em.find(LecturaPildora.class, repaso.lecturaId()));
    }

    // ------------------------------------------------------------- 1. la primera vez

    @Test
    void laPrimeraVezCreaTodoConCadaColumna() {
        ResumenImportacion r = importar();
        System.out.println("PRIMERA IMPORTACION:\n" + r.texto());

        assertEquals(1, r.ramas().creadas());
        assertEquals(2, r.fuentes().creadas());
        assertEquals(1, r.rutas().creadas());
        assertEquals(1, r.pildoras().creadas());
        assertEquals(3, r.retos().creadas());
        assertEquals(0, r.pildoras().actualizadas());
        assertFalse(r.sinCambios());
        assertEquals(List.of(), r.avisos());
        assertTrue(r.texto().contains("Píldoras: 1 creada, 0 actualizadas, "), r.texto());

        Categoria rama = em.createQuery("SELECT c FROM CategoriaConocimiento c WHERE c.codigo = 'cocina'",
                Categoria.class).getSingleResult();
        assertEquals("Cocina", rama.getNombre());
        assertEquals("Lo que pasa dentro de la olla y por qué.", rama.getDescripcion());
        assertEquals("#E07A5F", rama.getColor());
        assertEquals("🍳", rama.getIcono());
        assertEquals(1, rama.getOrden());

        Fuente panaderia = em.createQuery("SELECT f FROM Fuente f WHERE f.codigo = 'panaderia-tranquila'",
                Fuente.class).getSingleResult();
        assertEquals(TipoFuente.LIBRO, panaderia.getTipo());
        assertEquals("La panadería tranquila", panaderia.getTitulo());
        assertEquals("Ana Miga", panaderia.getAutor());
        assertEquals(2019, panaderia.getAnio());
        assertEquals("https://example.com/la-panaderia-tranquila", panaderia.getUrl());
        assertEquals("todos-los-derechos", panaderia.getLicencia());
        Fuente almidon = em.createQuery("SELECT f FROM Fuente f WHERE f.codigo = 'almidon-y-frio'", Fuente.class)
                .getSingleResult();
        assertEquals(TipoFuente.PAPER, almidon.getTipo());
        assertNull(almidon.getUrl());

        Temario ruta = ruta("pan-de-cada-dia");
        assertTrue(ruta.isActivo());
        assertEquals("El pan de cada día", ruta.getTitulo());
        assertEquals("De la masa a la tostada, sin misterios.", ruta.getDescripcion());
        assertEquals(1, ruta.getOrden());
        assertEquals("cocina", ruta.getCategoria().getCodigo());

        Pildora p = pildora(A);
        assertTrue(p.isActiva());
        assertNotNull(p.getFechaCreacion());
        assertEquals("El pan no se pone duro por secarse", p.getTitulo());
        assertEquals("Guardas el pan bien cerrado y mañana está duro igual. ¿Quién ha sido?", p.getPreviewCorto());
        assertEquals("Ana Miga, La panadería tranquila", p.getLibroOrigen());
        assertNull(p.getImagenUrl());
        assertEquals("pan-de-cada-dia", p.getTemario().getCodigo());
        assertEquals(1, p.getOrdenTemario());
        assertEquals(1, p.getNivel());
        assertEquals(1, p.getVersion());
        assertEquals("texto-propio", p.getLicencia());
        assertEquals(TipoPildora.CONCEPTO, p.getTipo());
        assertNull(p.getHilo());
        assertEquals("mito-refutacion", p.getEstructura());
        assertEquals("comparacion", p.getVisual());
        assertTrue(p.isAplicarHoy());
        assertTrue(p.isRefutaMito());
        assertEquals("El pan se pone duro porque pierde agua.", p.getMito());
        assertEquals(2, p.getMinutos());
        assertEquals("claude-chat", p.getHechoPor());
        assertNull(p.getJuicio());
        assertEquals("ninguno", p.getAudio());
        assertNull(p.getAudioUrl());
        assertNull(p.getAudioSegundos());

        // Su contenido completo: solo contenido y final, sin # y sin lo de Nori ni la pregunta.
        String completo = p.getContenidoCompleto();
        assertTrue(completo.startsWith("Duro no es lo mismo que seco\n\nMete una rebanada"), completo);
        assertTrue(completo.contains("Bruno Harina\nEl almidón se ordena\n\nEn el horno"), completo);
        assertTrue(completo.endsWith("Del congelador, al tostador."), completo);
        assertFalse(completo.contains("#"));
        assertFalse(completo.contains("Le he puesto hasta una pinza"));
        assertFalse(completo.contains("Te queda media barra"));
        assertFalse(completo.contains("La nevera no es un hotel"));

        List<PildoraTarjeta> t = tarjetas(A);
        assertEquals(List.of(TipoTarjeta.NORI_APERTURA, TipoTarjeta.PREGUNTA, TipoTarjeta.CONTENIDO,
                        TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO, TipoTarjeta.CONTENIDO,
                        TipoTarjeta.FINAL, TipoTarjeta.NORI_CIERRE),
                t.stream().map(PildoraTarjeta::getTipo).toList());
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9), t.stream().map(PildoraTarjeta::getOrden).toList());
        assertTrue(t.get(0).getVisualSvg().startsWith("<svg"));
        assertTrue(t.get(1).getTexto().contains("- Comérmela hoy, aunque no tenga hambre | Ana Miga\n"
                + "- Guardarla y aceptar lo que venga | Bruno Harina\n- Convertirla en otra cosa | Carla Levadura"));
        assertTrue(t.get(2).getTexto().startsWith("## Duro no es lo mismo que seco\n\nMete una rebanada"));
        assertNull(t.get(2).getVisualSvg());
        assertTrue(t.get(3).getTexto().startsWith("### Bruno Harina\n## El almidón se ordena\n"));
        assertTrue(t.get(3).getVisualSvg().contains("Recién hecho"));
        assertNull(t.get(3).getVisualAnimado());
        assertTrue(t.get(4).getVisualSvg().contains("Congelador"));
        assertTrue(t.get(4).getVisualAnimado().startsWith("{\"v\": \"5.7.0\""));
        assertNull(t.get(7).getVisualSvg());

        List<PildoraFuente> fuentes = em.createQuery("SELECT f FROM PildoraFuente f JOIN FETCH f.fuente "
                + "WHERE f.pildora.codigo = :c ORDER BY f.orden", PildoraFuente.class)
                .setParameter("c", A).getResultList();
        assertEquals(List.of("panaderia-tranquila", "almidon-y-frio"),
                fuentes.stream().map(f -> f.getFuente().getCodigo()).toList());
        assertEquals(List.of(1, 2), fuentes.stream().map(PildoraFuente::getOrden).toList());
        List<PildoraAutor> autores = em.createQuery("SELECT a FROM PildoraAutor a WHERE a.pildora.codigo = :c "
                + "ORDER BY a.orden", PildoraAutor.class).setParameter("c", A).getResultList();
        assertEquals(List.of("Carla Levadura"), autores.stream().map(PildoraAutor::getNombre).toList());
        assertEquals(1, autores.get(0).getOrden());

        List<PildoraCategoria> categorias = em.createQuery("SELECT pc FROM PildoraCategoria pc "
                + "JOIN FETCH pc.categoria WHERE pc.pildora.codigo = :c", PildoraCategoria.class)
                .setParameter("c", A).getResultList();
        assertEquals(1, categorias.size());
        assertTrue(categorias.get(0).isEsPrincipal());
        assertEquals("cocina", categorias.get(0).getCategoria().getCodigo());

        List<Reto> retos = retos(A);
        assertEquals(List.of("cocina-pan-duro-r1", "cocina-pan-duro-r2", "cocina-pan-duro-r3"),
                retos.stream().map(Reto::getCodigo).toList());
        assertEquals(List.of(true, false, false), retos.stream().map(Reto::isInmediato).toList());
        assertEquals(List.of(1, 0, 1), retos.stream().map(Reto::getIndiceCorrecta).toList());
        assertTrue(retos.stream().allMatch(Reto::isActivo));
        assertEquals("¿Por qué se endurece un pan guardado en una bolsa bien cerrada?", retos.get(0).getEnunciado());
        assertEquals(List.of("Porque pierde toda el agua", "Porque su almidón se vuelve a ordenar al enfriarse",
                "Porque la levadura sigue trabajando"), retos.get(0).getOpciones());
        assertEquals(List.of("Le devuelve el agua que había perdido", "Desordena otra vez el almidón, durante un rato"),
                retos.get(2).getOpciones());
        assertEquals("El almidón, blando tras el horno, se reordena y se pone rígido. Pasa aunque el agua siga dentro.",
                retos.get(0).getExplicacion());
    }

    // ------------------------------------------------------------- 2. la segunda vez

    @Test
    void laSegundaVezNoCambiaNadaNiReescribeNingunaFila() {
        importar();
        List<Integer> tarjetasAntes = idsTarjetas(A);
        List<String> opcionesAntes = filasDeOpciones("cocina-pan-duro-r1");
        List<Integer> retosAntes = retos(A).stream().map(Reto::getRetoId).toList();
        int pildoraId = pildora(A).getPildoraId();
        em.clear();

        ResumenImportacion r = importar();
        System.out.println("SEGUNDA IMPORTACION:\n" + r.texto());

        assertTrue(r.sinCambios(), r.texto());
        assertEquals(1, r.pildoras().sinCambios());
        assertEquals(3, r.retos().sinCambios());
        assertEquals(2, r.fuentes().sinCambios());
        assertEquals(1, r.rutas().sinCambios());
        assertEquals(1, r.ramas().sinCambios());
        assertEquals(pildoraId, pildora(A).getPildoraId());
        assertEquals(tarjetasAntes, idsTarjetas(A));
        assertEquals(retosAntes, retos(A).stream().map(Reto::getRetoId).toList());
        assertEquals(3, opcionesAntes.size());
        assertEquals(opcionesAntes, filasDeOpciones("cocina-pan-duro-r1"));
    }

    // ------------------------------------------------------------- 3. un reto que cambia

    @Test
    void unRetoQueCambiaSubiendoVersionEsLaMismaFilaYElRepasoSigue() throws IOException {
        importar();
        int retoId = reto("cocina-pan-duro-r1").getRetoId();
        Repaso repaso = repasoDe(A, "cocina-pan-duro-r1");

        version(MD, 2);
        cambiar(MD, "¿Por qué se endurece un pan guardado en una bolsa bien cerrada?", "¿Qué le pasa al almidón del pan?");
        cambiar(MD, "      - Porque la levadura sigue trabajando\n", "      - Porque la bolsa retiene el calor\n");
        ResumenImportacion r = importar();

        assertEquals(1, r.pildoras().actualizadas());
        assertEquals(1, r.retos().actualizadas());
        assertEquals(2, r.retos().sinCambios());
        Reto reto = reto("cocina-pan-duro-r1");
        assertEquals(retoId, reto.getRetoId());
        assertEquals("¿Qué le pasa al almidón del pan?", reto.getEnunciado());
        assertEquals(List.of("Porque pierde toda el agua", "Porque su almidón se vuelve a ordenar al enfriarse",
                "Porque la bolsa retiene el calor"), reto.getOpciones());
        assertEquals(2, pildora(A).getVersion());
        compruebaElRepasoIntacto(repaso, "cocina-pan-duro-r1");
    }

    @Test
    void unRetoPuedePasarDeTresOpcionesADosYACuatro() throws IOException {
        importar();
        int retoId = reto("cocina-pan-duro-r1").getRetoId();
        Repaso repaso = repasoDe(A, "cocina-pan-duro-r1");

        version(MD, 2);
        cambiar(MD, "      - Porque la levadura sigue trabajando\n", "");
        importar();
        assertEquals(retoId, reto("cocina-pan-duro-r1").getRetoId());
        assertEquals(List.of("Porque pierde toda el agua", "Porque su almidón se vuelve a ordenar al enfriarse"),
                reto("cocina-pan-duro-r1").getOpciones());
        assertEquals(2, filasDeOpciones("cocina-pan-duro-r1").size());

        version(MD, 3);
        cambiar(MD, "      - Porque su almidón se vuelve a ordenar al enfriarse\n",
                "      - Porque su almidón se vuelve a ordenar al enfriarse\n      - Porque el horno la seca\n"
                        + "      - Porque la levadura sigue trabajando\n");
        importar();
        assertEquals(retoId, reto("cocina-pan-duro-r1").getRetoId());
        assertEquals(List.of("Porque pierde toda el agua", "Porque su almidón se vuelve a ordenar al enfriarse",
                "Porque el horno la seca", "Porque la levadura sigue trabajando"),
                reto("cocina-pan-duro-r1").getOpciones());
        assertEquals(4, filasDeOpciones("cocina-pan-duro-r1").size());
        compruebaElRepasoIntacto(repaso, "cocina-pan-duro-r1");
    }

    // ------------------------------------------------------------- 4. sin subir version

    @Test
    void elTextoCambiadoSinSubirVersionEsUnErrorQueNombraElFicheroYNoEscribeNada() throws IOException {
        escribirSegunda();
        importar();

        // La primera cambia el texto sin subir version; la segunda va bien (version 2): tampoco esa se escribe.
        cambiar(MD, "El pan no se pone duro por secarse", "El pan se pone duro por otra cosa");
        version(MD2, 2);
        cambiar(MD2, "El pan no se pone duro por secarse", "Otro título bueno");
        Pildora a = pildora(A);
        Pildora b = pildora(B);

        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class,
                () -> importador.importar(carpeta));

        assertTrue(e.getMessage().contains(MD), e.getMessage());
        assertFalse(e.getMessage().contains(MD2), e.getMessage());
        // Sin clear: si el importador hubiera escrito algo, la sesión lo enseñaría.
        assertEquals("El pan no se pone duro por secarse", a.getTitulo());
        assertEquals("El pan no se pone duro por secarse", b.getTitulo());
        assertEquals(1, b.getVersion());
        assertEquals("El pan no se pone duro por secarse", pildora(B).getTitulo());
        assertEquals(1, pildora(B).getVersion());
    }

    @Test
    void conDosPildorasConElTextoCambiadoSinVersionSalenLasDos() throws IOException {
        escribirSegunda();
        importar();

        cambiar(MD, "Duro no es lo mismo que seco", "Duro no es seco");
        cambiar(MD2, "La nevera es el peor sitio", "La nevera es un mal sitio");

        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class,
                () -> importador.importar(carpeta));

        List<String> ficheros = e.problemas().stream().filter(p -> p.gravedad() == Gravedad.ERROR)
                .map(Problema::fichero).toList();
        assertTrue(ficheros.contains(MD), ficheros.toString());
        assertTrue(ficheros.contains(MD2), ficheros.toString());
    }

    @Test
    void unaVersionMenorQueLaGuardadaEsUnErrorAunqueElTextoSeaIgual() throws IOException {
        importar();
        version(MD, 3);
        importar();

        version(MD, 2);
        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class,
                () -> importador.importar(carpeta));
        assertTrue(e.getMessage().contains(MD), e.getMessage());
        assertEquals(3, pildora(A).getVersion());
    }

    @Test
    void cambiarSoloLaAnimacionSinSubirVersionTambienEsError() throws IOException {
        importar();
        escribir(JSON, leer(JSON) + "\n");

        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class,
                () -> importador.importar(carpeta));

        assertTrue(e.getMessage().contains(MD), e.getMessage());
        assertNotEquals(leer(JSON), tarjetas(A).get(4).getVisualAnimado());
    }

    @Test
    void cambiarLaAnimacionSubiendoVersionGuardaLaNueva() throws IOException {
        importar();
        escribir(JSON, leer(JSON) + "\n");
        version(MD, 2);

        importar();

        assertEquals(leer(JSON), tarjetas(A).get(4).getVisualAnimado());
        assertEquals(2, pildora(A).getVersion());
    }

    // ------------------------------------------------------------- 5. lo que no es texto

    @Test
    void cambiarSoloElNivelElOrdenOElAudioActualizaSinSubirVersionYConservaLasTarjetas() throws IOException {
        importar();
        List<Integer> ids = idsTarjetas(A);

        cambiar(MD, "nivel: 1\n", "nivel: 2\n");
        ResumenImportacion r = importar();
        assertEquals(1, r.pildoras().actualizadas());
        assertEquals(2, pildora(A).getNivel());
        assertEquals(ids, idsTarjetas(A));

        Files.move(carpeta.resolve(MD), carpeta.resolve(RUTA + "05-pan-duro.md"));
        r = importar();
        assertEquals(1, r.pildoras().actualizadas());
        assertEquals(5, pildora(A).getOrdenTemario());
        assertEquals(ids, idsTarjetas(A));

        cambiar(RUTA + "05-pan-duro.md", "version: 1\n",
                "version: 1\naudio:\n  tipo: voz-quim\n  url: https://example.com/a.mp3\n  segundos: 95\n");
        r = importar();
        assertEquals(1, r.pildoras().actualizadas());
        Pildora p = pildora(A);
        assertEquals("voz-quim", p.getAudio());
        assertEquals("https://example.com/a.mp3", p.getAudioUrl());
        assertEquals(95, p.getAudioSegundos());
        assertEquals(ids, idsTarjetas(A));
        assertEquals(1, p.getVersion());
    }

    // ------------------------------------------------------------- 6. retirar y volver

    @Test
    void sinSuFicheroLaPildoraSeRetiraConSusRetosYLosUsuariosSiguen() throws IOException {
        escribirSegunda();
        importar();
        int id = pildora(B).getPildoraId();
        Repaso repaso = repasoDe(B, "cocina-otra-r1");

        Files.delete(carpeta.resolve(MD2));
        ResumenImportacion r = importar();

        assertEquals(1, r.pildoras().retiradas());
        assertEquals(3, r.retos().retiradas());
        assertFalse(pildora(B).isActiva());
        assertTrue(retos(B).stream().noneMatch(Reto::isActivo));
        assertEquals(3, retos(B).size());
        assertTrue(pildora(A).isActiva());
        compruebaElRepasoIntacto(repaso, "cocina-otra-r1");

        // Vuelve con la misma version: la misma píldora, activa, con sus retos.
        escribirSegunda();
        r = importar();
        assertEquals(1, r.pildoras().actualizadas());
        assertEquals(id, pildora(B).getPildoraId());
        assertTrue(pildora(B).isActiva());
        assertTrue(retos(B).stream().allMatch(Reto::isActivo));
        compruebaElRepasoIntacto(repaso, "cocina-otra-r1");
    }

    @Test
    void conEstadoRetiradaTambienSeRetiraYNoSeToucaNadaMas() throws IOException {
        escribirSegunda();
        importar();
        Repaso repaso = repasoDe(B, "cocina-otra-r1");
        List<Integer> tarjetasAntes = idsTarjetas(B);

        // El texto cambia a la vez: una retirada no mira la version ni lo reescribe.
        escribir(MD2, sust(sust(leer(MD2), "estado: aprobada", "estado: retirada"), "Duro no es lo mismo que seco",
                "Otro titular"));
        ResumenImportacion r = importar();

        assertEquals(1, r.pildoras().retiradas());
        assertFalse(pildora(B).isActiva());
        assertTrue(retos(B).stream().noneMatch(Reto::isActivo));
        assertEquals(tarjetasAntes, idsTarjetas(B));
        assertTrue(tarjetas(B).get(2).getTexto().contains("Duro no es lo mismo que seco"));
        compruebaElRepasoIntacto(repaso, "cocina-otra-r1");

        // Y una retirada que no existe en la base no crea nada.
        escribir(RUTA + "03-nunca.md", sust(sust(sust(leer(MD2), "codigo: cocina-otra\n", "codigo: cocina-nunca\n"),
                "cocina-otra-r", "cocina-nunca-r"), "retirada", "retirada"));
        importar();
        assertEquals(0, cuantasPildoras("cocina-nunca"));
    }

    // ------------------------------------------------------------- 7. borrador

    @Test
    void unBorradorAMedias_noTocaLaPildoraCargada() throws IOException {
        escribirSegunda();
        importar();
        Repaso repaso = repasoDe(B, "cocina-otra-r1");

        // Borrador con un solo reto (el lector lo deja fuera de pildoras) y otro título.
        escribir(MD2, sust(sust(conUnReto(leer(MD2), "cocina-otra"), "estado: aprobada", "estado: borrador"),
                "El pan no se pone duro por secarse", "Un título a medias"));
        ResumenImportacion r = importar();

        assertEquals(0, r.pildoras().retiradas());
        Pildora b = pildora(B);
        assertTrue(b.isActiva());
        assertEquals("El pan no se pone duro por secarse", b.getTitulo());
        assertEquals(3, retos(B).size());
        assertTrue(retos(B).stream().allMatch(Reto::isActivo));
        assertTrue(ruta("pan-de-cada-dia").isActivo());
        compruebaElRepasoIntacto(repaso, "cocina-otra-r1");
    }

    @Test
    void unBorradorCorrectoTampocoSeCargaNiSeRetira() throws IOException {
        escribirSegunda();
        importar();

        escribir(MD2, sust(leer(MD2), "estado: aprobada", "estado: borrador"));
        importar();
        assertTrue(pildora(B).isActiva());

        // Y uno que nunca se cargó, no se crea.
        escribir(RUTA + "03-nueva.md", sust(sust(sust(leer(MD2), "codigo: cocina-otra\n", "codigo: cocina-nueva\n"),
                "cocina-otra-r", "cocina-nueva-r"), "estado: borrador", "estado: borrador"));
        importar();
        assertEquals(0, cuantasPildoras("cocina-nueva"));
    }

    // ------------------------------------------------------------- 8. rutas

    private void nuevaRuta(String rama, String codigoRuta, int orden, boolean conPildora) throws IOException {
        String dir = "rutas/" + rama + "/" + codigoRuta + "/";
        escribir(dir + "ruta.yaml", "codigo: " + codigoRuta + "\ntitulo: Ruta " + codigoRuta + "\norden: " + orden + "\n");
        if (conPildora) {
            try (Stream<Path> recursos = Files.list(carpeta.resolve(RUTA))) {
                for (Path p : recursos.filter(f -> !f.toString().endsWith(".md") && !f.toString().endsWith(".yaml")).toList()) {
                    Files.copy(p, carpeta.resolve(dir).resolve(p.getFileName().toString()));
                }
            }
            escribir(dir + "01-otra.md", sust(sust(leer(MD), "codigo: cocina-pan-duro\n", "codigo: " + codigoRuta + "-p\n"),
                    "cocina-pan-duro-r", codigoRuta + "-r"));
        }
    }

    @Test
    void sinSuUnicaPildoraLaRutaSeDesactivaYUnaNuevaSinPildorasNoSeCrea() throws IOException {
        nuevaRuta("cocina", "otra-ruta", 2, true);
        nuevaRuta("cocina", "ruta-vacia", 3, false);
        ResumenImportacion r = importar();

        assertEquals(2, r.rutas().creadas());
        assertTrue(ruta("otra-ruta").isActivo());
        assertEquals(0, cuantasRutas("ruta-vacia"));

        Files.delete(carpeta.resolve("rutas/cocina/otra-ruta/01-otra.md"));
        r = importar();

        assertEquals(1, r.rutas().retiradas());
        assertFalse(ruta("otra-ruta").isActivo());
        assertTrue(ruta("pan-de-cada-dia").isActivo());
        assertFalse(pildora("otra-ruta-p").isActiva());
        assertEquals(0, cuantasRutas("ruta-vacia"));
    }

    @Test
    void unaRutaQueYaNoEstaEnLaCarpetaSeDesactiva() throws IOException {
        nuevaRuta("cocina", "otra-ruta", 2, true);
        importar();

        try (Stream<Path> todo = Files.walk(carpeta.resolve("rutas/cocina/otra-ruta"))) {
            for (Path p : todo.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
        ResumenImportacion r = importar();

        assertEquals(1, r.rutas().retiradas());
        assertFalse(ruta("otra-ruta").isActivo());
        assertFalse(pildora("otra-ruta-p").isActiva());
    }

    // ------------------------------------------------------------- 9. retos

    @Test
    void retosQueSalenVuelvenOCambianDeCodigo() throws IOException {
        importar();
        int r3 = reto("cocina-pan-duro-r3").getRetoId();
        Repaso repaso = repasoDe(A, "cocina-pan-duro-r3");
        String completo = leer(MD);

        // De 3 retos a 2.
        version(MD, 2);
        int desde = completo.indexOf("  - codigo: cocina-pan-duro-r3\n");
        int hasta = completo.indexOf("procedencia:\n");
        escribir(MD, leer(MD).substring(0, leer(MD).indexOf("  - codigo: cocina-pan-duro-r3\n"))
                + completo.substring(hasta));
        assertTrue(desde > 0);
        ResumenImportacion r = importar();
        assertEquals(1, r.retos().retiradas());
        assertFalse(reto("cocina-pan-duro-r3").isActivo());
        assertTrue(reto("cocina-pan-duro-r2").isActivo());
        compruebaElRepasoIntacto(repaso, "cocina-pan-duro-r3");

        // Vuelve a 3: la misma fila, activa.
        escribir(MD, completo);
        version(MD, 3);
        r = importar();
        assertEquals(r3, reto("cocina-pan-duro-r3").getRetoId());
        assertTrue(reto("cocina-pan-duro-r3").isActivo());
        assertEquals(1, r.retos().actualizadas());

        // Un reto por otro con código nuevo: el viejo se retira, el nuevo nace activo.
        escribir(MD, sust(completo, "cocina-pan-duro-r3", "cocina-pan-duro-r4"));
        version(MD, 4);
        r = importar();
        assertEquals(1, r.retos().creadas());
        assertEquals(1, r.retos().retiradas());
        assertFalse(reto("cocina-pan-duro-r3").isActivo());
        assertTrue(reto("cocina-pan-duro-r4").isActivo());
        assertNotEquals(r3, reto("cocina-pan-duro-r4").getRetoId());
        assertEquals(List.of("cocina-pan-duro-r1", "cocina-pan-duro-r2", "cocina-pan-duro-r3", "cocina-pan-duro-r4"),
                retos(A).stream().map(Reto::getCodigo).toList());
        assertEquals(List.of(true, true, false, true), retos(A).stream().map(Reto::isActivo).toList());
    }

    @Test
    void unRetoConElCodigoDeOtraPildoraEsUnError() throws IOException {
        escribirSegunda();
        importar();
        // La segunda sale de la carpeta: sus retos quedan en la base, retirados, con su código.
        Files.delete(carpeta.resolve(MD2));
        importar();

        version(MD, 2);
        cambiar(MD, "cocina-pan-duro-r3", "cocina-otra-r1");
        ContenidoInvalidoException e = assertThrows(ContenidoInvalidoException.class,
                () -> importador.importar(carpeta));

        assertTrue(e.getMessage().contains(MD), e.getMessage());
        assertTrue(e.getMessage().contains("cocina-otra-r1"), e.getMessage());
        assertEquals("cocina-otra", reto("cocina-otra-r1").getPildora().getCodigo());
        assertEquals(1, pildora(A).getVersion());
    }

    // ------------------------------------------------------------- 10. cambiar de ruta

    @Test
    void unaPildoraQueSeMueveAOtraRutaDeOtraRamaSigueSiendoLaMisma() throws IOException {
        escribirSegunda();
        escribir("ramas.yaml", leer("ramas.yaml") + "  - codigo: huerto\n    nombre: Huerto\n    orden: 2\n");
        importar();
        int id = pildora(A).getPildoraId();

        // La primera píldora pasa a rutas/huerto/siembra/ (con sus dibujos copiados: la segunda los sigue usando).
        String destino = "rutas/huerto/siembra/";
        escribir(destino + "ruta.yaml", "codigo: siembra\ntitulo: Siembra\norden: 1\n");
        try (Stream<Path> recursos = Files.list(carpeta.resolve(RUTA))) {
            for (Path p : recursos.filter(f -> !f.toString().endsWith(".md") && !f.toString().endsWith(".yaml")).toList()) {
                Files.copy(p, carpeta.resolve(destino).resolve(p.getFileName().toString()));
            }
        }
        Files.move(carpeta.resolve(MD), carpeta.resolve(destino + "01-pan-duro.md"));
        ResumenImportacion r = importar();

        assertEquals(1, r.pildoras().actualizadas());
        Pildora p = pildora(A);
        assertEquals(id, p.getPildoraId());
        assertEquals("siembra", p.getTemario().getCodigo());
        assertTrue(ruta("siembra").isActivo());
        List<PildoraCategoria> categorias = em.createQuery("SELECT pc FROM PildoraCategoria pc "
                + "JOIN FETCH pc.categoria WHERE pc.pildora.codigo = :c", PildoraCategoria.class)
                .setParameter("c", A).getResultList();
        assertEquals(1, categorias.size());
        assertEquals("huerto", categorias.get(0).getCategoria().getCodigo());
        assertTrue(categorias.get(0).isEsPrincipal());
        assertEquals(9, tarjetas(A).size());
    }

    // ------------------------------------------------------------- 11. carpeta que no vale, rama que sale

    @Test
    void unaCarpetaQueNoValeNoEscribeNada() throws IOException {
        Files.delete(carpeta.resolve("ramas.yaml"));

        assertThrows(ContenidoInvalidoException.class, () -> importador.importar(carpeta));

        assertEquals(0, cuantasPildoras(A));
        assertEquals(0, cuantasRutas("pan-de-cada-dia"));
        assertEquals(0L, em.createQuery("SELECT COUNT(f) FROM Fuente f WHERE f.codigo = 'panaderia-tranquila'",
                Long.class).getSingleResult());
    }

    @Test
    void unaRamaQueYaNoEstaSeQuedaConSuAviso() throws IOException {
        String original = leer("ramas.yaml");
        escribir("ramas.yaml", original + "  - codigo: huerto\n    nombre: Huerto\n    orden: 2\n");
        importar();
        assertEquals(1L, em.createQuery("SELECT COUNT(c) FROM CategoriaConocimiento c WHERE c.codigo = 'huerto'",
                Long.class).getSingleResult());

        escribir("ramas.yaml", original);
        ResumenImportacion r = importar();

        assertEquals(1L, em.createQuery("SELECT COUNT(c) FROM CategoriaConocimiento c WHERE c.codigo = 'huerto'",
                Long.class).getSingleResult());
        assertEquals(0, r.ramas().retiradas());
        assertTrue(r.avisos().stream().anyMatch(p -> p.gravedad() == Gravedad.AVISO && p.mensaje().contains("huerto")),
                r.avisos().toString());
        assertTrue(r.texto().contains("huerto"));
    }

    // ------------------------------------------------------------- 12. punta a punta

    @Test
    void trasImportarLaRutaDelEjemploSaleEnLaApp() throws Exception {
        importar();
        Usuario u = nuevoUsuario();
        mascotaService.obtenerOCrear(u.getUsuarioId());
        int rutaId = ruta("pan-de-cada-dia").getTemarioId();
        em.flush();
        em.clear();

        mockMvc.perform(get("/api/conocimiento/temas")
                        .header("Authorization", "Bearer " + jwtUtil.generateToken(u.getUsuarioId(), u.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temas[*].subtemas[?(@.id==" + rutaId + ")].total").value(1))
                .andExpect(jsonPath("$.temas[*].subtemas[?(@.id==" + rutaId + ")].titulo").value("El pan de cada día"));
    }
}
