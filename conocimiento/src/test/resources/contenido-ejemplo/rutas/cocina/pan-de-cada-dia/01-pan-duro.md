---
codigo: cocina-pan-duro
version: 1
estado: aprobada
nivel: 1
tipo: concepto
titulo: El pan no se pone duro por secarse
gancho: Guardas el pan bien cerrado y mañana está duro igual. ¿Quién ha sido?
minutos: 2
licencia: texto-propio
estructura: mito-refutacion
visual: comparacion
mito: El pan se pone duro porque pierde agua.
hecho_por: claude-chat
fuentes:
  - panaderia-tranquila
  - almidon-y-frio
autores:
  - Carla Levadura
retos:
  - codigo: cocina-pan-duro-r1
    inmediato: true
    enunciado: ¿Por qué se endurece un pan guardado en una bolsa bien cerrada?
    opciones:
      - Porque pierde toda el agua
      - Porque su almidón se vuelve a ordenar al enfriarse
      - Porque la levadura sigue trabajando
    correcta: 1
    explicacion: El almidón, blando tras el horno, se reordena y se pone rígido. Pasa aunque el agua siga dentro.
  - codigo: cocina-pan-duro-r2
    inmediato: false
    enunciado: Tienes pan para tres días. ¿Dónde aguanta peor?
    opciones:
      - En la nevera
      - En la encimera, dentro de una bolsa
      - En el congelador
    correcta: 0
    explicacion: El frío de la nevera acelera que el almidón se ordene. El congelador casi lo para.
  - codigo: cocina-pan-duro-r3
    inmediato: false
    enunciado: ¿Qué hace el tostador con un pan de ayer?
    opciones:
      - Le devuelve el agua que había perdido
      - Desordena otra vez el almidón, durante un rato
    correcta: 1
    explicacion: El calor ablanda el almidón de nuevo. Al enfriarse, vuelve a ordenarse.
procedencia:
  - afirmacion: La miga se endurece aunque no pierda agua.
    fuente: almidon-y-frio
    ancla: "apartado 2"
revision:
  aprobada_por: quim
  aprobada_el: 2026-12-21
---
[nori-apertura visual=01-pan-duro-portada.svg]
Le he puesto hasta una pinza a la bolsa. Y el pan, duro. Aquí hay un culpable y no es la pinza.
+++
[pregunta]
Te queda media barra y mañana estará dura. ¿Qué haces con ella?

- Comérmela hoy, aunque no tenga hambre | Ana Miga
- Guardarla y aceptar lo que venga | Bruno Harina
- Convertirla en otra cosa | Carla Levadura
+++
[contenido]
## Duro no es lo mismo que seco

Mete una rebanada en una bolsa sin aire, de la que no pueda escapar ni una gota.

Mañana estará **más dura y pesará lo mismo**. El agua sigue dentro.
+++
[contenido visual=01-pan-duro-hilos.svg]
### Bruno Harina
## El almidón se ordena

En el horno, el almidón se abre y se enreda, como un ovillo suelto. Por eso la miga recién hecha es tierna.

Al enfriarse, los hilos se colocan en filas. **Una caja ordenada es más rígida.**
+++
[contenido visual=01-pan-duro-sitios.svg animacion=01-pan-duro-sitios.json]
### Lo que aguanta tierno
## La nevera es el peor sitio

El frío de la nevera mete prisa a los hilos. En el congelador, en cambio, casi no pueden moverse: se quedan como estaban.
+++
[contenido]
### Ana Miga
## Una tostada es un pan que ha olvidado que era de ayer

El calor vuelve a soltar los hilos, y la miga se ablanda. Dura poco: al enfriarse, las filas se forman otra vez.
+++
[contenido]
### Carla Levadura
## El pan duro es un ingrediente

Ella no lucha contra el reloj: con la barra de ayer hace migas, sopa o pan rallado.
+++
[final]
El pan se endurece porque su almidón se ordena al enfriarse, no porque se seque.

**Cómo aplicarlo hoy:** congela en rebanadas el pan que no vayas a comer mañana. Del congelador, al tostador.
+++
[nori-cierre]
La nevera no es un hotel para el pan. Es una trampa con luz dentro.
