# Arquitectura de Notas

> 1.0.2 no se ha probado en un teléfono real (solo pruebas automáticas).

Carpeta = package (`android/app/src/main/java/com/zirakusa/notas/`):

| Carpeta | Qué hay |
|---|---|
| `data/` | `Note`, `Folder`, `Task`, `Attachment`, `Section` y `Layout` (modelos); `TextEdits` (herramientas de texto puras: títulos, marcas, listas, casillas, tablas, Enter que sigue la lista; con pruebas); `NotesRules` (reglas puras: qué muestra cada carpeta, búsqueda sin acentos, título por la primera línea, fechas, papelera de 30 días; con pruebas); `NoteStore`/`SqlNoteStore` (SQLite local `notas.db` versión 5 con `onUpgrade` probado; papelera de tareas y «Versión anterior» de cada nota en `note_versions`, siempre con parámetros; fotos, dibujos, grabaciones, fondos y portadas en `files/attachments`). Desde 1.0.0, todo puro y con pruebas: `Blocks` (el texto partido en trozos y bloques: foto, audio, tabla, línea; `Tables` para la cuadrícula), `Backup` (formato de la copia, plan de restauración sin duplicar, nombres de archivo seguros), `Repeats` (siguiente repetición), `Weekly` (resumen), `Links` (teléfonos, correos, webs), `Pages` (páginas del PDF), `MindMap`, `Crop`, `SearchHistory`, `AudioMath` y `Strokes` (plumas, grosores y borrador de trazo); en `NotesRules` también las secciones de Tareas. |
| `ui/` | `NotesState` (único dueño del estado de notas: carpeta, búsqueda, vista, selección, editor, bloqueo), `TasksState` (tareas), `Editing` (la nota abierta: texto con cursor, leer/escribir, adjuntos), `NoteFormat` (muestra las marcas como formato sin mover el cursor), `EditorPlatform` (lo que el editor pide al teléfono), `UndoHistory` (deshacer/rehacer por palabras), `Recorder` (grabar con un `AudioEngine`; probado con un micrófono falso) y `NotesApp` (cajón, lista o editor —dos paneles desde 840 dp—, carpetas, copias, diálogos). |
| `ui/screens/` | `NotesScreen` (barra de arriba, título grande, barra de búsqueda), `NoteList` (lista, tarjeta, cuadrícula), `SelectionBar` (fijar, bloquear, mover, eliminar), `FolderDrawer`, `EditorScreen`, `TasksScreen`, `InputDialog` y `Chrome` (botones redondos, píldoras). Editor: `EditorScreen`, `EditorBars` (barras y paneles), `FormatPanel` (Aa), `Panels` (cámara, fondo, IA), `NoteMenu` (⋮), `DrawingPanel`, `Attachments` y `ReminderPicker`. Desde 1.0.0: `ListBars` (vista y orden, búsqueda con historial, «+» y plantillas), `BlockEditor` (trozos de texto, fotos, audio, tablas y líneas en su sitio; fondo y papel), `EditorPanels` (estilo, compartir con vista previa, voz, grabación, mapa mental), `FoldersScreen`, `BackupScreen`, `RestoreScreen` y `AlarmScreen`. También `SettingsScreen` (Ajustes, con «Conexión IPC con Gateway Hub») y `WidgetsScreen` («Añadir widget»). Solo pintan y avisan. |
| `ui/theme/` | `Theme` (tema global: `ThemeMode` Sistema/Claro/Oscuro, `Accent` y `NotesColors`, que todas las pantallas leen) y `Skins` (el «Fondo» de cada nota; el 0 sigue el tema). |
| `Platform.kt` | Cámara, galería, reconocimiento de texto, dictado, compartir y acceso directo (implementa `EditorPlatform`). |
| `PlatformShare.kt`, `NoteRender.kt` | Compartir y guardar como PDF (PrintedPdfDocument, A4) o imagen (Canvas), con marca de agua; acciones sobre enlaces. |
| `Audio.kt` | `PhoneAudio` (MediaRecorder, AAC) y `Playback` (un MediaPlayer). |
| `BackupFiles.kt`, `BackupController.kt` | La copia como ZIP (`notas.json` + `files/`), leída con límite de tamaño y solo nombres simples; selector de archivos del sistema, compartir, importar .txt/.md y portada de carpeta. |
| `AlarmActivity.kt` | Estilo «Alarma»: pantalla completa sobre el bloqueo, sonido y vibración (como mucho 1 minuto). |
| `NoteFiles.kt` | Fotos al derecho y a 2048 px, dibujos en PNG, comprimir, y ML Kit para leer texto (en el teléfono). |
| `Reminders.kt` | `AlarmReminders` (una alarma por nota o tarea, inexacta con `setAndAllowWhileIdle`, y el resumen semanal), `ReminderReceiver` (notificación con Hecho, Posponer y Descartar; programa la siguiente repetición) y `BootReceiver` (las repone al reiniciar). |
| `mcp/` | Herramientas para Arka por IPC firmado (`HubLinkProvider` sobre `familia` › hub, `FAMILIA.md` §3; `McpMode` las responde): `Tokens` (el de Arka, cifrados con), `NotesTools` (las herramientas `notes_*`, `folders_*` y `tasks_*`; nunca ven notas bloqueadas ni la papelera, ni su número; nunca borran para siempre: tareas a su papelera, texto reemplazado a `note_versions`, portada con imagen solo en el teléfono), `McpHandler` (JSON-RPC, tokens, límites), `McpMode` (estado e interruptores; `StoreData` avisa de cada cambio) y `HubLinkProvider` (enlace para Gateway Hub con firma). |
| `widget/` | `Widgets`: Nota 4×2 y 2×2, Notas 4×2, Tareas 2×3 y Nota de voz 2×2 (RemoteViews; se redibujan con cada cambio). |
| `LockGate.kt` | Pide el bloqueo del teléfono (BiometricPrompt) antes de abrir «Bloqueado», como la Bóveda de Luma. |
| `Inbox.kt` | `InboxProvider` («add_note»): una app de la familia (los conteos de Lucía, en Gateway Hub) deja una nota **nueva** en la carpeta que diga (`data/Inbox`, puro, con prueba). Solo añade, nunca lee, cambia ni borra; solo apps con la misma firma (permiso `ACT` y comprobación de firma). |
| `ArkaAi.kt` | ✦ «Generar / Regenerar»: el cliente de Arka (`FAMILIA.md` §12). Manda la petición a `<Arka>.text` (`transform_text`, permiso `ACT` + firma) en su propio hilo, nunca en el de la pantalla; `cancel` avisa a Arka y `openArka` la abre. `AiText.cause` lee en `message` por qué no pudo Arka 2 (cerrada, ocupada, texto largo); con Arka 1.1.2 decide solo el estado. Sin modelos, proveedores ni claves en Notas. Las reglas puras (petición, respuesta, selección o nota entera, reemplazar, insertar debajo, idioma, registro sin texto) están en `data/AiText`; el estado (elegir → escribiendo con «Cancelar» → vista previa) en `ui/AiState` y la pantalla en `ui/screens/AiPanel`. La nota solo cambia con «Aceptar y reemplazar» o «Insertar debajo» (un paso de deshacer). |
| `Summary.kt` | `SummaryLines` (pura, con prueba) y `SummaryProvider`: la tarjeta de Notas en «Hoy» de Inicio (tareas pendientes y últimas notas; nunca bloqueadas ni papelera), solo para apps con la misma firma. |
| `MainActivity.kt` | Crea el almacén y el estado, prepara las herramientas para Arka (`McpMode`), abre notas desde accesos directos, recordatorios y widgets; al salir guarda la nota abierta y vuelve a bloquear. |

Reglas:
- Texto visible en `res/values/strings.xml` (español) y `values-en`.
- Colores siempre de `NotesColors` (nunca fijos en una pantalla), para que el tema global llegue a todo. Encima del
  acento se usa `NotesColors.OnAccent`.
- Archivos de pantalla de unas 150 líneas como mucho; si crece, se divide.
- Los diálogos con campo de texto usan `InputDialog` (ancho completo): el `AlertDialog` estándar con un campo no llega a
  quedar quieto en las pruebas de Robolectric.
- Cada cambio de tablas sube la versión de `notas.db` y añade su paso en `onUpgrade` con prueba (`MigrationTest`).
- Las notas son texto con marcas sencillas (`# `, `**`, `☐ `, `| |`, `> `, `---`, `[size=N]`, `[color=#…]`, `[bg=#…]`, `[center]`, `[right]`, tabuladores, `[img:archivo]`, `[audio:archivo]`…): así se buscan, se comparten y una IA las lee tal
  cual. El formato solo se dibuja (`NoteFormat`).
- Sin permiso de internet (se quita también el que añade ML Kit); las herramientas llegan a Arka por IPC. ML Kit no envía estadísticas (backend «cct» quitado).

## Lo que pide y lo que ve la IA (1.0.1)
- `mcp/NotesTools.kt`: las lecturas y lo nuevo (`notes_create`, `tasks_create`, `folders_create`: columna `by_arka`, 40 cada
  diez minutos) son inmediatos. Lo que cambia algo que ya existe está en `NotesTools.ASKING` y solo pregunta.
- `mcp/Asks.kt` (`Confirm`, `PendingAsks`: 3 a la vez, 5 cada diez minutos, 15 minutos, un solo uso), `mcp/AskNotes.kt` (la
  notificación, que solo abre `MainActivity` con `EXTRA_ASK`), `mcp/Change.kt` (qué haría, antes y después, y hacerlo),
  `ui/AskDesk.kt` (recalcula al aceptar: si no es lo que se vio, nada) y `ui/screens/AskScreen.kt` (lo que se lee).
- `data/Veil.kt`: única puerta de los textos que salen a Arka (`NotesTools`) y a Inicio (`SummaryLines`), con el detector
  `data/Secrets.kt` de SMS. La búsqueda de la IA mira el texto ya tapado. ✦ «Generar» no pasa por ahí: manda lo que la
  persona elige con un toque.
- `MainActivity.handle`: cualquier app puede mandar esos intents, así que solo abren pantallas; `AsksTest` lo ataca.
  `InboxProvider` («Guardar en Notas» de la familia) solo añade, con firma, y no depende del permiso con caducidad.

## Ajustes compartidos (módulo `familia/`)
Notas pone sus propios textos de privacidad y licencias en `app/src/main/assets/familia/` (tapan los compartidos) y pasa `mcp = false`.
`android/familia` trae los Ajustes que toda la familia copia de Stone: Temas y personalización (`LookPage`: vista previa,
tema, acento con «Mío», tamaño de letra, icono), Pantalla inmersiva, Idioma, Conexión IPC con Gateway Hub, Opiniones y sugerencias (con
«Agitar para reportar» y captura) y «Sobre Notas». El tema de la app lo envuelve con `FamiliaHost` y le pasa sus colores;
Ajustes pinta `FamiliaSettingsRows` y abre `FamiliaPageScreen`. **No se edita aquí**: el original vive en Inicio
(`laucher-mcp/android/familia`) y se copia con `python3 tools/sync_familia.py`. Sus pruebas corren con
`:app:testDebugUnitTest`.
