# Notas MCP

Bloc de notas Android con el aspecto de las notas del teléfono. La meta del proyecto es que una IA (Claude,
ChatGPT…) pueda **leer y escribir tus notas y tareas** por MCP, igual que Stone, Luma y Calculadora.

> **1.0.2 no se ha probado en un teléfono real.** Todo lo de abajo pasa las pruebas automáticas (Robolectric, con
> capturas) y compila, pero la grabación, las alarmas a pantalla completa, los PDF, las copias y los widgets solo se
> han visto en esas pruebas. Si algo falla en tu teléfono, abre un issue.

## Estado (1.0.2)

- **Pantalla principal:** pestañas Notas | Tareas que se cambian también deslizando, título grande, «+» (pulsación larga:
  nota de imagen, nota con foto, nota de voz o desde plantilla), búsqueda con historial y «Encontrados N resultados»,
  grupos por fecha (Fijadas, Últimos 7 días, Últimos 30 días, meses), orden por edición, creación o recordatorio, e
  iconos en cada tarjeta (bloqueada, recordatorio, voz, imagen, avance de casillas). «Tarjetas de colores» opcional.
- **Cajón:** Todas, Sin categoría, Bloqueadas, Eliminadas recientemente; carpetas con portada (color o imagen),
  «Nuevo» y «Administrar» (cambiar nombre, portada, subir/bajar, eliminar preguntando); Más › Añadir widget y Copias
  locales; Comentarios y Ajustes.
- **Editor a pantalla completa:** ← · ↶ ↷ · compartir · estilo · ⋮ · ✓ arriba; contador de palabras junto a la fecha; barra
  de inserción abajo: ✦, Aa, imagen, dibujo, casillas, voz, tabla y línea. Las fotos, grabaciones, tablas y líneas van
  **dentro del texto**, donde se insertan.
- **Formato:** H1–H4, negrita, cursiva, subrayado, tachado, **tamaño, color de texto, resaltado, alineación, sangría,
  cita y línea divisoria**; listas y casillas. Tablas como cuadrícula editable (añadir o quitar filas y columnas).
- **Notas de voz:** grabar (el micrófono se pide solo al tocar «Grabar», explicando para qué), elegir una grabación del
  teléfono, escuchar con barra de avance y eliminar preguntando. Máximo 30 minutos por grabación. Dictado como antes.
- **Fotos:** visor con pellizco para ampliar, recortar, dibujar encima y «Guardar imagen».
- **Estilo de la nota:** fondos, **papel** (rayas, cuadros, puntos) y **fondo propio** (una foto, con desenfoque —
  Android 12 o más nuevo— y transparencia).
- **Compartir:** como texto, **PDF** o **imagen**, con vista previa, marca de agua opcional y «Guardar» donde elijas.
- **Recordatorios:** con **repetición** (cada día, de lunes a viernes, semanal, cada dos semanas, mensual, anual) y estilo
  **Aviso** o **Alarma** (pantalla completa con sonido, también con el teléfono bloqueado); acciones Ver, Hecho y Posponer
  10 min (deslizar la notificación la descarta). Resumen semanal opcional (lunes 9:00). Las tareas también repiten.
- **Tareas:** secciones Vencidas, Hoy, Más tarde, Sin fecha y Completadas; buscador propio; seleccionar varias (pulsación
  larga) para completarlas o eliminarlas; «Eliminadas recientemente» de tareas (30 días, restaurar o eliminar del todo
  tras confirmar).
- **Dibujo:** acero, lápiz, acuarela, marcador, borrador de píxel y borrador de trazo, con cinco grosores.
- **Versión anterior** (⋮): lo que una IA reemplazó por MCP se puede traer de vuelta.
- **Copias locales:** crear un archivo ZIP donde elijas (sin permiso de almacenamiento), enviarlo a otro teléfono,
  restaurar todo, una carpeta o las notas que elijas (no reemplaza nada) e importar archivos .txt y .md. Las notas
  bloqueadas solo entran si lo activas y el bloqueo del teléfono dice que sí.
- **Mapa mental** de los títulos y líneas de una nota, **acciones sobre enlaces** (abrir, llamar, mensaje, añadir a
  contactos, copiar), **«Guardar como nota»** desde el texto seleccionado en otra app, enlaces `notas://lista`,
  `notas://nueva` y `notas://nota/{id}`, páginas y nota de bienvenida, y **dos paneles** en pantallas grandes.
- Widgets: Nota (4×2, 2×2), Notas (4×2, con «Ver todo»), Tareas (2×3) y **Nota de voz (2×2)**, que abre el panel de voz
  (grabar empieza al tocar «Grabar»).
- **Conexión IPC con Gateway Hub** (Ajustes): tu IA busca y lee tus notas, carpetas y tareas, y crea nuevas (marcadas «Arka»),
  con herramientas `notes_*`, `folders_*` y `tasks_*`; los códigos y claves salen tapados. **Cambiar, mover, eliminar y lo demás solo
  lo propone:** lo lees completo y lo confirmas dentro de Notas; sin notificaciones, no pasa nada. Solo tú enciendes la
  conexión, por 1, 7 o 30 días. Las bloqueadas y la papelera nunca salen, y desde ahí nada se borra para
  siempre: lo borrado va a la papelera 30 días, y si Arka reemplaza el título o el texto de una nota se guardan los
  reemplazados como versión anterior (solo la última; la tuya se conserva aunque Arka reemplace varias veces seguidas).
- ✦ «Generar»: tras un toque, el texto elegido va a Arka en el mismo teléfono; Notas no tiene modelos ni claves de IA.
- Sin permiso de internet, anuncios, cuentas ni nube. Licencia Apache 2.0 ([`LICENSE`](LICENSE)).

APK: [`android/Notas-1.0.2.apk`](android/Notas-1.0.2.apk) (`com.zirakusa.notas`, 16 MB).

## Firma (cambia en 1.0.0)

El APK (1.0.0 y siguientes: 1.0.2 se instala encima de 1.0.0 y 1.0.1) está firmado con la clave de depuración de este entorno, que **no es la misma** que la de 0.11.1 (no se
pudo conservar la anterior). Android no deja actualizar encima: hay que **desinstalar 0.11.1 y luego instalar 1.0.0**, y
al desinstalar **se pierden las notas** que no hayas sacado antes.

Antes de desinstalar, saca tus notas:
- 0.11.1 no tiene copias locales: abre cada nota y usa **⋮ › Compartir** (se comparte como texto) hacia una app que la guarde
  (correo a ti mismo, otra app de notas, un archivo).
- Después, en 1.0.0, «Copias locales › Importar archivos» lee archivos .txt y .md como notas nuevas.
- A partir de 1.0.0, haz copias con **Copias locales › Crear copia** antes de cada cambio de firma o de teléfono.

## Compilar y probar

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## Siguiente

Ver [`ROADMAP.md`](ROADMAP.md).
