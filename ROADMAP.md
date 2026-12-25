# Hoja de ruta

## Pendiente
- Probar en un teléfono real ✦ «Generar» con Arka 2: cerrada, en segundo plano, ocupada y sin modelo (1.0.2).
- Probar en un teléfono real lo de 1.0.1: las notificaciones de lo que pide Arka, su confirmación con notas largas y la conexión que caduca.
- **Probar en un teléfono real** la grabación, la alarma a pantalla completa, los PDF, las copias y los widgets (hoy solo
  hay pruebas automáticas).
- Casillas de una nota enlazadas con la lista de Tareas (hoy el avance `2/5` se ve en la tarjeta, pero no se crean tareas).
- Recortar a mano el fondo propio (hoy se centra y recorta solo).
- Desenfoque del fondo propio en Android 8–11 (hoy la imagen se ve nítida; `Modifier.blur` necesita Android 12).
- Portadas de carpeta con colecciones de ilustraciones (hoy colores, degradados o una imagen propia).
- Elegir qué nota muestra el widget «Nota» (hoy la fijada o la más reciente).
- Widget «Lista de notas» desplazable: hoy muestra las más recientes en filas fijas y «Ver todo» abre la app en «Todas».
- **Mapa mental editable (F34):** hoy es solo para ver (árbol de títulos y líneas que se mueve y amplía). Editar nodos
  pide un editor propio dentro de la app (sin página web), que todavía no está.
- **Recuperación de emergencia (F61):** la especificación solo sabe que existe, no qué hace, así que no se inventa. Hoy
  se recupera con «Eliminadas recientemente» (notas y tareas, 30 días), «Versión anterior» y las copias locales.

## Sin alternativa local (no se hará por ahora)
- Lápiz óptico que pasa lo escrito a texto, y escribir una fórmula para que se calcule: necesitan un reconocedor de
  escritura en el teléfono que no tenemos; Android da trazos, no texto.
- Migración directa entre teléfonos: se usa la copia local (crear, enviar, restaurar); un clonado del sistema depende del
  fabricante.
- Nota rápida con la pantalla bloqueada desde un botón lateral: el botón es del fabricante. Hay acceso directo y widget.
- Animación en la isla de la pantalla durante la grabación: es del sistema del fabricante. La grabación se ve en la
  propia nota.
- Guardar llamadas o notas de voz de apps de mensajería como notas: no hay API pública para leerlas.
- Pregunta de seguridad para notas bloqueadas: se usa el bloqueo del teléfono, que ya tiene espera tras fallos.

## Fuera de alcance (nube, cuentas, IA en la nube dentro de Notas o telemetría)
Notas no lleva modelos de IA ni claves. Lo único de IA es ✦ «Generar / Regenerar»: tras un toque, el texto elegido va a
Arka en el mismo teléfono por IPC firmado, y Arka decide con qué lo hace según lo que la persona configure allí.

- Sincronizar o recuperar notas de una nube, y datos móviles para sincronizar: necesitan servidor y cuenta.
- Versión web para editar en el ordenador: servidor.
- Resumen inteligente, preguntas a un asistente con su historial y búsqueda con IA hechos dentro de Notas: IA en la nube
  dentro de la app (reescribir o generar un texto ya se hace con ✦, por Arka).
- Nota desde un enlace de vídeo con resumen y capítulos, y detectar esos enlaces en el portapapeles: servidor.
- Transcribir grabaciones y llamadas con hablantes y resumen, y la parte en red de las notas de reunión: servidor.
- Plantillas y textos generados por IA, fondos generados por IA, boceto a imagen con IA: IA en la nube (hay plantillas
  locales fijas).
- Cuenta del fabricante e identificadores: cuentas.
- Telemetría, registros de uso, subida de logs, cuestionarios: telemetría.
- Identificador de publicidad, actualizador propio, valoración en la tienda, grupo de aficionados: anuncios y red.
