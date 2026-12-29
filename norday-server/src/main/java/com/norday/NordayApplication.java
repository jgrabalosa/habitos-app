package com.norday;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * La JVM ya no fija zona por defecto.
 *
 * Antes había un @PostConstruct que hacía
 * TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid")), y de ahí
 * heredaban su "hoy" todos los cálculos. Con usuarios en varias zonas eso
 * deja de tener sentido: cada cálculo de cara al usuario resuelve la zona
 * desde el propio usuario (ZonaUsuarioService), y los sellos de auditoría
 * van explícitamente en UTC.
 *
 * Los trabajos con hora se activan en {@link Programados}.
 *
 * El contenedor debe fijar TZ=UTC en el despliegue, para que lo que quede
 * sin zona explícita no dependa del host.
 */
@SpringBootApplication
public class NordayApplication {

    public static void main(String[] args) {
        if (ImportarContenido.esPara(args)) {
            // UTF-8 siempre: la consola del servidor puede no tenerlo de serie.
            PrintStream salida = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
            System.exit(ImportarContenido.ejecutar(args, salida));
        }
        SpringApplication.run(NordayApplication.class, args);
    }

}
