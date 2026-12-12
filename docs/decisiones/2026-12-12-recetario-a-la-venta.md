# «Recetario completo» cuenta solo las comidas a la venta (12-dic-2026)

**Decisión** (Quim, en la auditoría de la economía de la 2.0, D-113 del
proyecto): `RECETARIO_COMPLETO` se da cuando lo probado cubre todas las comidas
**a la venta hoy** (activas y sin ofertas, o con una oferta que incluye hoy en
UTC, como el catálogo). Las de temporada fuera de su temporada no cuentan.

**Por qué:** pedía todas las comidas activas, incluidas el turrón (hasta el
7-ene) y el chocolate (hasta el 28-feb). Quien empezara en marzo no podía
completarlo hasta el invierno siguiente, y eso va contra «nada se pierde por no
entrar» (lo de temporada vuelve, sin «ahora o nunca»).

**Descartado:** dejarlo como estaba (el logro esperaría a la temporada) y quitar
las comidas de temporada del recetario (se perdería la colección).

**Lo demás de la auditoría:** los precios y lo que se gana no cambian;
`RACHA_150` a `RACHA_300`, a 250, definitivos. Los datos reales de producción,
en la revisión del 2-ene-2027. Código: `ProductoService.comidasALaVenta`; test:
`RecetarioTest.recetarioCompleto_fueraDeTemporada_noPideLasDeTemporada`.
