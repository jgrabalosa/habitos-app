package com.norday.conocimiento.service;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/** El azar de Match, en un sitio para que los tests lo quiten ({@code @MockitoSpyBean}), como el reloj. */
@Component
public class SorteoConocimiento {

    /** Desordena la lista en el sitio. */
    public void barajar(List<?> lista) {
        Collections.shuffle(lista);
    }
}
