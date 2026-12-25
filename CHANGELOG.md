# Notas 1.0.2: ✦ Generar dice por qué no pudo

> **No probado en un teléfono real.** Pasa las pruebas en el ordenador, con respuestas de Arka simuladas.

- **Con Arka 2, Notas explica qué falta.** Arka cerrada o sin modelo, el modelo en uso, un texto de más de 6.000 letras,
  otros textos a la vez o un texto a medias tienen cada uno su mensaje. Antes salía «No hay ningún modelo activo» o
  «Actualiza Arka» aunque no fuera eso.
- **«Abrir Arka»** cuando hace falta entrar en Arka, y «Reintentar» al volver.
- Con Arka 1.1.2 sigue igual, salvo el mensaje de «sin modelo»: ahora dice también que el texto puede ser demasiado largo.
- En inglés, las reglas de Arka salen como «Arka's rules».
- Sin permisos nuevos. La nota solo cambia si aceptas.

**MCP e intenciones:** ninguna nueva. Son mensajes y botones de la pantalla; no hay nada que la IA pueda pedir.

# Notas 1.0.1: Arka propone, tú confirmas dentro de Notas

> **No probado en un teléfono real.** Pasa las pruebas en el ordenador, con notas inventadas y ataques simulados.
>
> **Reduce el riesgo, no lo elimina.** Los códigos se reconocen por patrones: una clave que parece una frase normal, sin
> ninguna palabra que la anuncie («clave», «PIN», «contraseña»…), o escrita de una forma no prevista, puede salir. **Lo más
> seguro sigue siendo bloquear la nota:** una nota bloqueada nunca sale. Lo que haya dentro de una foto o una grabación no
> sale. Una app con permiso de **accesibilidad** puede leer la pantalla y tocar por ti: contra eso Notas no puede hacer nada.

**Lo que pide la IA**
- **Cambiar, mover, fijar o eliminar una nota, su recordatorio o su estilo; completar o eliminar una tarea o cambiar su
  recordatorio; y el nombre, la portada o el orden de las carpetas: todo se confirma dentro de Notas.** Antes pasaba solo.
- Ves la nota entera, cómo está y cómo quedará; los caracteres invisibles se ven como «�». Si algo cambia después de verlo
  (la nota, su bloqueo, la petición), no se hace nada.
- La notificación solo abre Notas: no tiene botones que actúen ni dice qué nota es. Como mucho 3 peticiones esperando y 5
  cada diez minutos (`TOO_MANY`); caducan en 15 minutos. Sin notificaciones, la IA no puede pedir nada (`CANNOT_ASK`).
- **Crear una nota, una tarea o una carpeta sigue siendo inmediato,** porque no pisa nada: llevan la palabra «Arka» para que
  se vea quién las creó, y como mucho son 40 cada diez minutos. Una nota o tarea nueva puede traer su recordatorio.

**Lo que puede leer**
- **Notas, tareas y nombres de carpeta pasan por el detector de códigos de SMS:** claves, códigos, tarjetas y cuentas salen
  como `••••`, y la respuesta lo dice (`hidden`). Se miran la carpeta, el título y el texto juntos, y bajo «Contraseñas» o
  «Claves» se tapan también las palabras. Puede tapar algo que no era secreto; en Notas lo sigues viendo entero.
- Buscar mira lo mismo que sale: probar cifras no sirve para adivinar un código.
- La IA no puede reescribir una nota devolviendo los puntos en lugar de tu texto (`HIDDEN_TEXT`): solo añadir.
- Las líneas que se ven en Inicio también salen tapadas.

**Fallos corregidos**
- El recordatorio de una nota **bloqueada** mostraba su título en la notificación y en la alarma, con el teléfono bloqueado.
  Ahora dice «Nota bloqueada».
- «Guardar como nota» (texto que manda otra app) guardaba la nota sin preguntar. Ahora se ve el texto y lo guardas tú.
- Otra app podía cortar una grabación en marcha abriendo Notas, y se perdía. Ya no. Tampoco puede pisar la tarea que escribes.
- El límite de 120 peticiones por minuto de Arka no llegaba a actuar.
- Se comprobó que ninguna app puede empezar a grabar: el widget de voz solo abre el panel, y grabar pide tu toque.

**Conexión con Arka**
- **Solo tú la enciendes, dentro de Notas** (Ajustes › Conexión IPC con Gateway Hub). Arka solo puede pedirlo con una
  notificación que abre esa pantalla.
- **Dura 1, 7 o 30 días** (7 de fábrica). **Al actualizar queda apagada** y la app lo explica una vez.
- **Toda petición va firmada**, siempre. Las versiones de Arka que no firman (0.8.3 y anteriores) dejan de funcionar.
- «Guardar en Notas» desde Arka (solo añade una nota nueva, marcada) no depende de ese permiso: pide la misma firma.

**Lo que pierdes:** un toque más para cada cambio que pida la IA, y encender de nuevo la conexión cada cierto tiempo. Si usas
una app que pinta sobre la pantalla (un filtro de luz azul), esos toques no cuentan mientras esté encima.

# Notas 1.0.0: audio, PDF, copias locales y editor nuevo

> **No probado en un teléfono real**: solo en las pruebas automáticas (Robolectric con capturas) y compilando el APK.
>
> **Firma nueva:** hay que desinstalar 0.11.1 antes de instalar 1.0.0 y las notas se pierden si no las sacas antes
> (⋮ › Compartir de cada nota en 0.11.1; luego «Copias locales › Importar archivos» en 1.0.0). Ver README › Firma.

### Funciones
- **Pantalla principal:** pestañas Notas/Tareas deslizables; «+» con pulsación larga (nota de imagen, con foto, de voz,
  desde plantilla local: lista de compras, reunión, diario, lectura); orden de notas (edición, creación, recordatorio) y
  de tareas (recientes, recordatorio); grupos por fecha; historial de búsqueda (10, se borra) y número de resultados;
  iconos en las tarjetas (bloqueada, recordatorio, voz, imagen, avance de casillas `2/5`); «Tarjetas de colores».
- **Cajón:** las cuatro carpetas del sistema arriba (ahora «Todas», «Bloqueadas», «Eliminadas recientemente»; al abrir la
  app se ve «Todas»), carpetas con portada, «Administrar» (nombre, portada de color o imagen, orden, eliminar preguntando).
  Eliminar una carpeta sigue mandando sus notas a «Sin categoría», como antes (no a la papelera).
- **Editor:** barra de arriba fija (← ↶ ↷ compartir estilo ⋮ ✓), barra de inserción abajo, contador de palabras; fotos,
  grabaciones, tablas y líneas dentro del texto (marcas `[img:archivo]`, `[audio:archivo]`, `---`); las fotos de antes
  siguen debajo del texto.
- **Formato:** `[size=N]…[/size]`, `[color=#RRGGBB]…[/color]`, `[bg=#RRGGBB]…[/bg]`, `[center]…[/center]`,
  `[right]…[/right]`, sangría con tabuladores, `> ` cita, `---` línea. Siguen siendo texto: la búsqueda, compartir y la IA
  las ven sin marcas.
- **Tablas editables** como cuadrícula, con añadir y quitar filas y columnas.
- **Notas de voz:** grabar (AAC .m4a, máx. 30 min), elegir grabación, reproducir con barra, eliminar preguntando.
- **Fotos:** pellizco para ampliar, recortar, dibujar encima, guardar una copia; eliminar ahora pregunta.
- **Estilo:** papel (rayas, cuadros, puntos) y fondo propio con desenfoque (solo Android 12+) y transparencia.
- **Compartir como PDF (A4) o imagen** con vista previa, marca de agua «Notas» opcional (Ajustes guarda la preferencia),
  compartir o guardar con el selector del sistema; si la nota es demasiado larga (más de 200 páginas o 30 000 px) lo dice.
- **Recordatorios:** repetición, estilo Aviso/Alarma (pantalla completa, suena como mucho 1 minuto), acciones de la
  notificación Ver (abre la nota o Tareas) / Hecho / Posponer 10 min (Android muestra tres botones; deslizarla la
  descarta), resumen semanal opcional, repetición también en tareas.
- **Tareas:** secciones Vencidas / Hoy / Más tarde / Sin fecha / Completadas, buscador propio («Buscar en tareas»),
  selección de varias con pulsación larga (completar o eliminar todas), y «Eliminadas recientemente» propia: eliminar una
  tarea la guarda 30 días; desde ahí se restaura o se elimina definitivamente tras confirmar en un diálogo.
- **Dibujo:** plumas acero, lápiz, acuarela y marcador, borrador de píxel y borrador de trazo (quita líneas enteras), cada
  una con cinco grosores; deshacer también deshace lo borrado.
- **Versión anterior (⋮):** si Arka reemplaza el título o el texto de una nota por MCP, el título y el texto reemplazados
  se guardan (solo la última versión; si reemplaza varias veces seguidas, se conserva la tuya, la de antes del primer
  reemplazo); ⋮ ›
  «Versión anterior» lo trae de vuelta (un paso de deshacer) y guarda lo actual en su lugar, así que nada se pierde.
- **Copias locales:** ZIP con `notas.json` y los archivos; crear, enviar, restaurar todo/carpeta/notas (sin duplicar las
  que ya están, sin recordatorios pasados) e importar .txt/.md. La papelera nunca va; las bloqueadas, solo si lo activas
  tras el bloqueo del teléfono (aviso: dentro del archivo se pueden leer).
- **Más:** mapa mental (solo ver), acciones sobre teléfonos, correos y webs, «Guardar como nota» (texto de otra app),
  enlaces `notas://`, widget «Nota de voz», páginas de bienvenida (tres, con «Saltar») y nota de bienvenida en el primer
  uso, «Ver todo» en el widget «Lista de notas» (abre «Todas»), dos paneles desde 840 dp de ancho.
- **Grabar nunca empieza solo:** el widget «Nota de voz» y «Nota de voz» del «+» abren el panel de voz; el micrófono solo
  se enciende al tocar «Grabar» (con pruebas automáticas).
- **✦ «Generar / Regenerar»** (ya estaba en 0.11.1, se mantiene): solo cuando la persona toca, el texto elegido va a Arka
  en el mismo teléfono por IPC firmado (`familia` › hub). Notas no tiene modelos ni claves; la nota solo cambia con
  «Aceptar y reemplazar» o «Insertar debajo».
- **«Opiniones y sugerencias» y «Calificarnos»** son pantallas compartidas de la familia que no envían nada por sí solas:
  preparan el texto o abren el navegador, y la persona elige con qué app enviarlo.

### Herramientas MCP nuevas (y su frase en Arka)
| Herramienta | Acceso | Frase en Arka |
|---|---|---|
| `notes_list` y `tasks_list` con `sort` | lectura | «Enséñame mis notas por fecha de recordatorio» |
| `notes_get` con detalles (repetición, estilo, palabras, papel, fondo, casillas, fotos, dibujos, grabaciones) | lectura | «¿Cuántas palabras tiene la nota del viaje?» |
| `notes_audio_list` | lectura | «¿Qué notas de voz tengo?» |
| `notes_backup_info` | lectura | «¿Cuándo hice la última copia de Notas?» |
| `notes_set_reminder` (hora, repetición, aviso/alarma) | escritura | «Recuérdame la nota de la reunión cada lunes a las 9 con alarma» |
| `tasks_set_reminder` | escritura | «Ponle recordatorio diario a la tarea de las pastillas» |
| `notes_set_style` (papel, fondo) | escritura | «Pon la nota de la compra en papel de cuadros» |
| `folders_rename` | escritura | «Cambia la carpeta Obra a Trabajo» |
| `folders_set_cover` | escritura | «Ponle portada azul a la carpeta Casa» |
| `folders_reorder` | escritura | «Pon la carpeta Trabajo la primera» |
| `notes_folders` con posición y portada | lectura | «¿Qué carpetas tengo?» |

Cambios de seguridad en herramientas que ya estaban:
| Herramienta | Qué cambia | Frase en Arka |
|---|---|---|
| `tasks_delete` | ya no borra: manda la tarea a «Eliminadas recientemente» de Tareas (30 días); solo se borra del todo en el teléfono, tras confirmar | «Borra la tarea de comprar cable» |
| `notes_update` | al reemplazar título o texto guarda la «Versión anterior» (responde `previous_version_kept`); si la IA reemplaza varias veces seguidas sin que la persona edite entre medias, se conserva la de antes del primer reemplazo (el texto de la persona); añadir con `append` no la toca | «Cambia el texto de la nota de la compra por…» |
| `folders_set_cover` | si la carpeta tiene una imagen de portada responde `ON_PHONE` y no la toca: la imagen solo se cambia en el teléfono | «Ponle portada verde a la carpeta Obra» |
| `notes_backup_info` | ya no dice cuántas notas bloqueadas hay ni el tamaño de la última copia (podría delatarlas) | «¿Cuándo hice la última copia de Notas?» |

Funciones sin herramienta (motivo):
- Grabar audio, alarma a pantalla completa, compartir como PDF/imagen, guardar archivos, recortar o dibujar fotos, fondo
  propio: necesitan el micrófono, la pantalla o el selector de archivos del teléfono con la persona delante.
- Crear y restaurar copias: el archivo sale del teléfono o reemplaza datos; solo con la persona y su selector de archivos
  (la IA puede consultar la última con `notes_backup_info`).
- Formato, tablas, citas y líneas: ya se escriben con `notes_create`/`notes_update` (las marcas están en las
  instrucciones del servidor).
- Orden de la lista, historial de búsqueda, tarjetas de colores, marca de agua, resumen semanal, dos paneles, mapa
  mental, acciones sobre enlaces, plantillas, «Guardar como nota», enlaces `notas://`, widget de voz y bienvenida: son de
  la pantalla o de otras apps; no cambian datos que la IA necesite.
- Secciones, buscador y selección de Tareas, plumas y grosores, acción «Ver», páginas de bienvenida y «Ver todo» del
  widget: son de la pantalla, la notificación o el escritorio; los datos que tocan ya tienen herramienta (`tasks_list`,
  `tasks_complete`, `tasks_delete`, `notes_list`).
- Restaurar de «Eliminadas recientemente» (notas o tareas) y «Versión anterior»: la papelera y las versiones guardadas no
  salen por MCP (regla de la app), así que se hacen en el teléfono.
- Desde Arka nada se borra para siempre: lo borrado (notas y tareas) va a la papelera 30 días; si Arka reemplaza el
  título o el texto de una nota se guarda una versión anterior (solo la última; la tuya se conserva aunque Arka reemplace
  varias veces seguidas), y una portada con imagen no se toca. Las notas bloqueadas y la papelera siguen sin salir, tampoco su número.

### Permisos
- Nuevos: `RECORD_AUDIO` (solo al tocar «Grabar», tras explicar), `USE_FULL_SCREEN_INTENT` (estilo Alarma; en Android 14+
  la persona puede tener que permitirlo en Ajustes) y `VIBRATE`.
- Siguen: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` y el de biometría. Siguen quitados `INTERNET` y
  `ACCESS_NETWORK_STATE` (también los de ML Kit). Sin `SCHEDULE_EXACT_ALARM`, `MANAGE_EXTERNAL_STORAGE` ni
  `QUERY_ALL_PACKAGES`.
- **Alarmas inexactas a propósito:** se sigue usando `setAndAllowWhileIdle`. Una alarma exacta pide un permiso especial
  que Android 14 ya no da de fábrica a las apps de notas; a cambio, un recordatorio puede llegar unos minutos tarde con
  el teléfono en reposo. La pantalla lo avisa al elegir «Alarma».

### Privacidad y licencias
- Textos propios en `assets/familia/privacy_*.md` y `licenses_*.md`: las copias y lo compartido salen de la app y no se
  borran al desinstalarla; dentro de una copia las notas bloqueadas se pueden leer; se añaden Coil, Biometric,
  ExifInterface y ML Kit (con sus propios términos). `mcp = false` en `FamiliaApp`: las líneas «[mcp]» compartidas hablan
  del relay y OkHttp, que Notas no tiene. PDF e imágenes se hacen con Android (sin bibliotecas nuevas).
- Base de datos versión 4: la 3 trae las columnas nuevas; la 4 añade la papelera de tareas (`tasks.deleted_at`) y la
  tabla `note_versions` (una versión anterior por nota). Las dos con `onUpgrade` probado.
- Restaurar una copia lee `notas.json` como mucho hasta 50 MB y los archivos hasta 2 GB; si se pasa, lo dice («La copia
  es demasiado grande», con cuál de los dos límites) en vez de llenar la memoria o el teléfono.
- Lo que llega de otra app o de un widget (texto para guardar, panel de voz, enlaces `notas://`) guarda la nota abierta tal
  como está; una nota que la persona vació no se borra por eso (conserva su último texto guardado).
- Base de datos versión 5: `note_versions.ai_at` (cuándo cambió la IA la nota por última vez).
- Archivo `LICENSE` (Apache 2.0) en la raíz. En licencias se nombran los componentes de Google Play services y Firebase
  que trae ML Kit, bajo los términos de ML Kit.

# Notas 0.11.1: estados y errores

- **Pantallas vacías que dicen qué hacer:** sin notas (con «Nueva nota»), sin tareas (con «Nueva tarea»), una búsqueda sin resultados (con «Borrar búsqueda») y la papelera vacía, con el diseño común de la familia.
- **Nueva carpeta:** si el nombre está vacío o ya existe otra carpeta igual, lo dice bajo la caja y «Hecho» espera.
- **✦ Generar:** mientras Arka escribe se ve la silueta del texto que viene.
- Sin aviso de «Sin conexión»: Notas no usa internet.

# Notas 0.11.0: conexión IPC con Gateway Hub

- **Sin Modo MCP, relay ni tokens:** las herramientas de Notas solo llegan a **Arka (Gateway Hub)** por IPC nativo de
  Android firmado (`FAMILIA.md` §3): solo el paquete oficial de Arka con la misma firma, cada petición firmada con
  HMAC-SHA256 por sesión y sin puertos ni enlace público.
- **Ajustes › «Conexión IPC con Gateway Hub»:** un interruptor (apagado de fábrica), «Ir al Hub» y las últimas llamadas
  (cuándo, qué herramienta, resultado; nunca argumentos ni respuestas). Si Arka deja de llegar a Notas, enciéndelo.
- Se borran del teléfono el token y la clave del relay que guardaba la versión anterior.
- **Sin permiso de internet:** Notas ya no lo necesita.

# Notas 0.10.0

- **✦ en la lista ya funciona:** «Escribir una nota nueva» (dices la idea, Arka la desarrolla y la ves antes de aceptar)
  o eliges una de tus últimas notas, que se abre con «Generar» listo. Las bloqueadas y la papelera no aparecen.
- **Nuevo: ✦ Generar / Regenerar con Arka.** Sobre el texto seleccionado o la nota entera: **Mejorar redacción**,
  **Hacer técnico**, **Hacer coloquial**, **Organizar**, **Resumir**, **Ampliar**, **Corregir** y **Personalizado**
  (tus instrucciones). Arka elige cómo escribirlo (sus reglas, el modelo descargado o la API configurada en Arka);
  Notas no tiene modelos ni proveedores propios.
- **Vista previa antes de tocar la nota:** **Aceptar y reemplazar**, **Insertar debajo**, **Copiar**, **Regenerar**
  (otra versión con la misma operación y estilo) o **Cancelar**. Con «Escribiendo…» se puede cancelar en todo momento;
  nada espera más de 130 s.
- **Fiel al original:** Arka descarta cualquier respuesta que cambie cantidades, unidades o marcadores, o que añada
  números. «3 Papas» + «1 papa más» pasa a «4 unidades de papa», pero «1 pavo» y «1 libra de pavo» no se mezclan.
- **Errores claros:** sin modelo activo («Activa un modelo en Arka»), sin Arka, firma distinta, tiempo agotado o saldo
  de la API agotado; la nota no cambia.
- El ✦ también está mientras lees una nota; en la lista explica cómo usarlo.
- **Historial de accesos del Modo MCP:** cada petición que llega por el enlace público, o desde otra app del
  teléfono, queda anotada: cuándo, desde qué dirección, la respuesta (401 token equivocado, 429 demasiadas…) y qué
  herramienta se pidió; nunca el token ni los argumentos. Las últimas 200, solo en el teléfono y fuera de copias.
  Solo Arka (misma firma) lo lee y lo muestra en MCP › Puertos, con aviso si alguien insiste. Esta app no abre
  ningún puerto: solo el hub, con su token, llega a ella por el relay.

# Notas 0.9.0

- **Ajustes de Stone, compartidos por toda la familia** (módulo `familia`, el mismo código en todas las apps): Ajustes
  suma **Personalización** (Temas y personalización, **Pantalla inmersiva**, Idioma), **Sistema** (Modo MCP, que abre Arka) y **Ayuda y
  acerca de Notas** (**Opiniones y sugerencias**, **Sobre Notas**).
- **Temas y personalización** en su propia página, como en Stone: vista previa en vivo, tema, color de acento con la
  paleta y el mezclador **«Mío»** (cualquier color), **tamaño de letra**, icono de la app y «Restablecer personalización».
- **Nueva: Pantalla inmersiva**: oculta las barras del sistema en toda la app (apagada de fábrica). Android las muestra
  un instante al deslizar desde el borde.
- **Nuevo: Idioma** dentro de la app (Español o English); se abre de nuevo en el elegido.
- **Nueva: Opiniones y sugerencias** (de Stone): reportar error (con categoría), sugerir función o enviar opinión, hasta
  4 capturas y, si quieres, versión, Android y pantalla. Nada se envía solo: eliges la app para compartirlo.
- **Nuevo: Agitar para reportar** (encendido de fábrica, se apaga en Opiniones y sugerencias): una sacudida deliberada
  abre «Reportar error» con la captura de lo que estabas viendo ya adjunta (queda en la memoria temporal de la app).
- **Nueva: Sobre Notas**: icono, versión, Calificarnos (GitHub), Política de privacidad, Términos de servicio y Licencias
  de código abierto.

