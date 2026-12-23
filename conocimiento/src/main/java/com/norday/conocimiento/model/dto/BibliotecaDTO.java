package com.norday.conocimiento.model.dto;

import com.norday.conocimiento.model.Categoria;

import java.util.List;

/**
 * La Biblioteca entera en una respuesta. {@code porLeer}: los ids de las que
 * tiene por leer, la más reciente primero; lo demás de cada una, en su subtema.
 */
public record BibliotecaDTO(List<Integer> porLeer, List<Tema> temas) {

    public record Tema(int id, String codigo, String nombre, String icono, String color, List<Subtema> subtemas) {

        public static Tema de(Categoria tema, List<Subtema> subtemas) {
            return new Tema(tema.getCategoriaId(), tema.getCodigo(), tema.getNombre(), tema.getIcono(),
                    tema.getColor(), subtemas);
        }
    }

    /**
     * @param elegido  si le sale en Match.
     * @param retirado ya no se publica: solo queda lo que leyó, y {@code leidas}
     *                 y {@code total} son eso.
     * @param pildoras leídas, por leer y tapadas, en ese orden.
     */
    public record Subtema(int id, String codigo, String titulo, boolean elegido, boolean retirado, int leidas,
                          int total, List<Medalla> medallas, List<Celda> pildoras) {}

    /** {@code cuarto}: de 1 a 4. {@code pildoras}: cuántas hay que leer para ella. {@code logro}: su código. */
    public record Medalla(int cuarto, int pildoras, boolean conseguida, String logro) {}

    /**
     * Una píldora en la rejilla. De una TAPADA solo viajan el id, el estado y si
     * está {@code abierta} (si le puede salir ya en Match): ni el título ni el
     * dibujo, para que no se puedan ver ni mirando la respuesta.
     */
    public record Celda(int id, String estado, boolean abierta, String titulo, Integer minutos, boolean guardada,
                        Integer version, String portadaSvg) {}
}
