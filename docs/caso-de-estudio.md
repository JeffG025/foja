# Caso de estudio: un lector de facturas que avisa cuando duda

**Foja** · aplicación web local
**Rol:** único desarrollador (producto, backend, frontend, lectura con IA)
**Tecnologías:** Java · Spring Boot · PostgreSQL · React · TypeScript · Gemini

*English version: [case-study.md](case-study.md)*

---

## En corto

Un modelo de IA puede leer una factura. También puede leerla mal, y un total equivocado se ve igual que uno correcto. Foja lee facturas en PDF, foto o XML, comprueba cada dato con código y le señala a una persona solo lo que no cuadra.

Lo difícil no fue conectar la IA. Fue decidir **cuándo no creerle**.

En 40 documentos inventados acertó el 98.9 % de los datos. De sus 9 errores, 5 llevaron aviso y 4 pasaron, ninguno en un importe, una fecha o un RFC.

## El problema

- Muchos negocios pequeños todavía capturan sus facturas a mano.
- Las herramientas con IA presumen su acierto, pero no dicen cuántos errores pasan sin aviso.
- En México la factura oficial es un XML, y leerlo con IA solo agrega errores.

## Lo que hice

### 1. Usar IA solo donde hace falta

El XML de un CFDI ya trae cada dato en su lugar: se lee directo y es exacto. La IA se usa solo con PDF y fotos, detrás de una interfaz. Un simulador ocupa su lugar en las pruebas y en los ejemplos, así que todo funciona sin clave.

### 2. No preguntarle al modelo qué tan seguro está

La "confianza" que declara un modelo no es una medida. Foja marca un campo como dudoso cuando falla algo que se puede comprobar:

- Los renglones suman el subtotal, y subtotal, descuentos e impuestos dan el total.
- Lo que dijo la IA aparece en el texto interno del PDF. Ese texto sirve de testigo y no cuesta ninguna petición.
- El RFC tiene forma de RFC, la fecha es posible y la factura no está repetida.

Al modelo se le pide copiar, no arreglar. Si el papel trae el total mal sumado, se guarda así y se avisa por cuánto.

### 3. Tratar cada factura como algo que podría mentir

Un PDF puede llevar texto invisible con instrucciones para la IA. Por eso el modelo recibe la imagen de la página, lo mismo que ve la persona, y solo puede llenar un esquema fijo. Un proveedor llamado `=HYPERLINK(...)` llega a Excel como texto. El XML no puede abrir otros archivos.

### 4. Diseñar para quien revisa cincuenta

La hoja a un lado y los datos al otro. Al elegir un campo, se marca en la página. Con una tecla se salta a la siguiente duda y con otra se aprueba. Aprobar algo que no cuadra pide un motivo, y todo cambio queda en el historial.

### 5. Usarla, y encontrar mis errores

Las pruebas pasaban. Estos errores salieron al usar la aplicación y el modelo real:

| Lo que pasaba | Por qué | Ahora |
|---|---|---|
| Las pruebas pasaban y el programa no abría | Las pruebas usaban una ruta completa y el programa una que empieza con `..` | GitHub también abrirá el programa como lo haría una persona |
| Tras corregir un total, la tecla para aprobar escribía encima | El campo seguía activo al no quedar más dudas | El campo se suelta |
| La marca en la página fallaba en todos los PDF | El servidor contaba las páginas desde 0 y la pantalla desde 1 | Corregido, y revisado en un documento de dos páginas |
| Al subir varias facturas de un proveedor, cada una pedía su categoría | Solo se recordaba para las que llegaran después | Las que esperan también la toman |
| Un cierre brusco dejaba la base de datos encendida | Windows no cierra los programas hijos | Al abrir, se detecta y se apaga bien |
| Gemini rechazó la primera petición | Un límite al largo de las listas hacía el esquema demasiado complejo para él. Mi servidor falso aceptaba todo | El límite se revisa al llegar la respuesta, y una prueba cuida el esquema |
| En los tickets, la IA inventaba precios unitarios | Dividía el importe entre la cantidad | Las instrucciones piden dejar vacío lo que no está impreso |
| Un documento que siempre fallara habría detenido a los demás y gastado el cupo del día | La fila volvía siempre al primero. Lo vi cuando Gemini contestó seis veces que estaba saturado | El que falla pasa al final y, tras 10 intentos, queda con error |

### 6. Medir sin engañarme

Aparté dos grupos de documentos: 12 para ajustar las instrucciones y 40 para el examen, que no entraron en los ajustes. Esto salió:

- **Publico la primera corrida.** Enseñó un error: a veces el modelo escribe `&iacute;` en vez de `í`. Con el arreglo, las mismas respuestas dan 799 datos en vez de 796. Eso es una reparación hecha después de ver el examen, no una mejor calificación.
- **Enderezar las fotos chuecas no valió la pena,** y mandar el PDF en vez de la imagen tampoco. Las tres maneras se diferencian más o menos lo mismo que el modelo consigo mismo: de 18 fotos mandadas dos veces exactamente igual, 2 volvieron con errores distintos.
- **Mi precaución contra el texto invisible no está probada.** El modelo también lo ignoró en el PDF. Sigo mandando la imagen porque cuesta casi lo mismo y es lo que ve la persona.

## Resultado

- **796 de 805 datos correctos (98.9 %)** y 34 de 40 documentos sin ningún error.
- **4 errores sin aviso,** en 3 documentos. Todos son nombres, como "IVA 16%" en vez de "IVA".
- Detectó los 5 totales equivocados, ignoró las 3 instrucciones escondidas y no dio avisos falsos.
- 2.6 segundos por documento, y US$1.39 por cada 1,000 al precio de pago.
- 202 pruebas del servidor con una base de datos real, sin clave.
- La demo corre en el navegador con las mismas reglas: las dos versiones se comparan contra el mismo archivo de casos.
- Las respuestas del modelo están guardadas: cualquiera puede volver a calificarlas sin clave.

## Lo que todavía no sé

**Cómo le va con facturas reales.** Los 40 documentos son inventados, y lo borroso y las sombras de las fotos se agregaron con código. Con un cliente, el primer paso sería correr el mismo examen con sus propias facturas.

## Lo que llevaría a un proyecto de cliente

Medir los errores que pasan sin aviso, no solo el acierto. Comprobar con reglas lo que se pueda comprobar. Y dejar a la persona la última palabra, con el menor trabajo posible.
