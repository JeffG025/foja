# Examen de precisión

Mide cuánto acierta la lectura con IA sobre los 40 documentos inventados de `documentos/examen`, que no se usaron para ajustar las instrucciones.

| Carpeta | Qué guarda |
|---|---|
| `respuestas/<variante>/` | Lo que contestó Gemini para cada documento, sin tocar |
| `corridas/` | El resultado de cada medición |

Desde la carpeta `servidor`:

```
.\examen.cmd leer
.\examen.cmd repetir
```

`leer` pregunta a Gemini (40 peticiones, unos 3 minutos) y necesita la clave en `.env`. `repetir` vuelve a calificar las respuestas guardadas, sin clave ni red. En Linux y Mac es `./examen`.

## Primera medición

24 de diciembre de 2026, `gemini-3.5-flash-lite`, instrucciones v1.

| Variante | Qué recibe el modelo | Datos correctos | Documentos sin ningún error | Errores sin aviso | Costo de 1,000 |
|---|---|---|---|---|---|
| **`imagen`**, la que usa Foja | La imagen de la página | 796 de 805 | 34 de 40 | 4 | US$1.39 |
| `enderezada` | La imagen, enderezada antes | 801 de 805 | 37 de 40 | 3 | US$1.38 |
| `pdf` | El PDF tal cual; las fotos, igual que en `imagen` | 796 de 805 | 33 de 40 | 5 | US$1.29 |

En las tres: los 5 totales equivocados se detectaron, las 3 instrucciones escondidas se ignoraron y no hubo avisos falsos.

- **La diferencia entre las tres es ruido, o casi.** Las 18 fotos se mandan igual en `imagen` y en `pdf`, y 2 volvieron con errores distintos.
- **Hoy `repetir imagen` da 799, no 796.** Después de la medición se arregló un error que salió en ella: el modelo a veces escribe `&iacute;` en vez de `í`. La cifra que se publica es la primera.
- Los documentos son inventados y pocos. Con facturas reales el resultado puede ser distinto.
