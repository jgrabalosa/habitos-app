package com.norday;

import com.norday.conocimiento.contenido.ContenidoInvalidoException;
import com.norday.conocimiento.contenido.ImportadorContenido;
import com.norday.conocimiento.contenido.ResumenImportacion;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code java -jar norday-server.jar importar-contenido <carpeta> [--simular]}: carga el
 * contenido de Conocimiento y termina. Se puede lanzar con el servidor en marcha.
 *
 * Arranca la aplicación entera pero sin puerto, sin Flyway y sin trabajos con
 * hora. Esas propiedades van como argumentos, que ganan a cualquier
 * {@code application.properties}, también al de fuera del jar. Con la base por
 * detrás del jar no migra: {@code validate} falla y no se importa nada.
 */
final class ImportarContenido {

    static final String PERFIL = "importar-contenido";

    static final int BIEN = 0;
    /** Mal llamado, o la aplicación o la base han fallado. */
    static final int ERROR = 1;
    /** El contenido tiene errores: no se ha cargado nada. */
    static final int CONTENIDO_INVALIDO = 2;

    private static final String SIMULAR = "--simular";
    private static final List<String> FIJOS = List.of(
            "--server.port=-1",
            "--spring.flyway.enabled=false",
            "--spring.jpa.hibernate.ddl-auto=validate",
            "--spring.jpa.show-sql=false");

    private ImportarContenido() {
    }

    static boolean esPara(String[] args) {
        return args.length > 0 && PERFIL.equals(args[0]);
    }

    /** @return el código de salida del proceso */
    static int ejecutar(String[] args, PrintStream salida) {
        boolean simular = false;
        List<String> carpetas = new ArrayList<>();
        List<String> paraSpring = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            if (SIMULAR.equals(args[i])) {
                simular = true;
            } else if (args[i].startsWith("--") && args[i].contains("=")) {
                paraSpring.add(args[i]);
            } else {
                carpetas.add(args[i]);
            }
        }
        // Un «--simulr» mal escrito cae en carpetas: nunca se importa de verdad por una errata.
        if (carpetas.size() != 1 || carpetas.get(0).startsWith("-")) {
            salida.println("Uso: importar-contenido <carpeta> [--simular] [--spring.profiles.active=staging]");
            return ERROR;
        }
        Path carpeta = Path.of(carpetas.get(0)).toAbsolutePath().normalize();
        if (!Files.isDirectory(carpeta)) {
            salida.println("No es una carpeta: " + carpeta);
            return ERROR;
        }
        // Los últimos: con una propiedad repetida, manda lo de aquí (FIJOS filtra las de fuera).
        paraSpring.removeIf(a -> FIJOS.stream().anyMatch(f -> mismaPropiedad(f, a)));
        paraSpring.addAll(FIJOS);

        SpringApplication app = new SpringApplication(NordayApplication.class);
        app.setAdditionalProfiles(PERFIL);
        try (ConfigurableApplicationContext contexto = app.run(paraSpring.toArray(String[]::new))) {
            return importar(contexto, carpeta, simular, salida);
        } catch (RuntimeException e) {
            salida.println("No se ha importado nada. Ha fallado: " + e);
            return ERROR;
        }
    }

    private static int importar(ConfigurableApplicationContext contexto, Path carpeta, boolean simular,
                                PrintStream salida) {
        ImportadorContenido importador = contexto.getBean(ImportadorContenido.class);
        TransactionTemplate transaccion = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        try {
            ResumenImportacion resumen = transaccion.execute(estado -> {
                if (simular) {
                    estado.setRollbackOnly();
                }
                return importador.importar(carpeta);
            });
            salida.println(resumen.texto());
            salida.println(simular ? "ENSAYO: no se ha guardado nada." : "IMPORTADO.");
            return BIEN;
        } catch (ContenidoInvalidoException e) {
            salida.println(e.getMessage());
            salida.println("CON ERRORES: no se ha cargado nada.");
            return CONTENIDO_INVALIDO;
        }
    }

    private static boolean mismaPropiedad(String a, String b) {
        return a.substring(0, a.indexOf('=')).equals(b.substring(0, b.indexOf('=')));
    }
}
