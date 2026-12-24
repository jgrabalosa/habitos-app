package com.norday.core.service;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Lo que no tiene que esperar quien hace la petición: hoy, los correos de
 * seguridad de la cuenta. Un correo tarda, y esa espera decía si la cuenta
 * existía.
 *
 * Un solo hilo (en orden, de uno en uno) y una cola con tope: si se llena, se
 * descarta y queda en el log. Dentro de una transacción espera a que confirme:
 * si se deshace, no se hace nada.
 */
@Service
public class SegundoPlano {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SegundoPlano.class);

    private static final int COLA = 200;

    private final ThreadPoolExecutor hilo = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(COLA), tarea -> new Thread(tarea, "segundo-plano"));

    public void lanzar(String que, Runnable tarea) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            encolar(que, tarea);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                encolar(que, tarea);
            }
        });
    }

    private void encolar(String que, Runnable tarea) {
        try {
            hilo.execute(() -> {
                try {
                    tarea.run();
                } catch (Exception e) {
                    log.warn("Ha fallado en segundo plano ({}): {}", que, e.getMessage());
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("Descartado, la cola del segundo plano está llena: {}", que);
        }
    }

    /** Al parar el servidor, lo que hay en la cola tiene un momento para salir. */
    @PreDestroy
    void cerrar() throws InterruptedException {
        hilo.shutdown();
        if (!hilo.awaitTermination(5, TimeUnit.SECONDS)) {
            hilo.shutdownNow();
        }
    }
}
