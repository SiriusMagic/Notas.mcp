# Hoja de ruta

## Pendiente de 1.0.0
- **Probar en un teléfono real** la grabación, la alarma a pantalla completa, los PDF, las copias y los widgets (hoy solo
  hay pruebas automáticas).
- Casillas de una nota enlazadas con la lista de Tareas (hoy el avance `2/5` se ve en la tarjeta, pero no se crean tareas).
- Recortar a mano el fondo propio (hoy se centra y recorta solo).
- Desenfoque del fondo propio en Android 8–11 (hoy la imagen se ve nítida; `Modifier.blur` necesita Android 12).
- Portadas de carpeta con colecciones de ilustraciones (hoy colores, degradados o una imagen propia).
- Elegir qué nota muestra el widget «Nota» (hoy la fijada o la más reciente).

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

## Fuera de alcance (nube, cuentas, IA en la nube o telemetría)
- Sincronizar o recuperar notas de una nube, y datos móviles para sincronizar: necesitan servidor y cuenta.
- Versión web para editar en el ordenador: servidor.
- Resumen inteligente, reescritura, preguntas a un asistente y su historial, búsqueda con IA: IA en la nube (lo que
  haya de IA va por Arka con ✦, en el teléfono o con la API que la persona configure allí).
- Nota desde un enlace de vídeo con resumen y capítulos, y detectar esos enlaces en el portapapeles: servidor.
- Transcribir grabaciones y llamadas con hablantes y resumen, y la parte en red de las notas de reunión: servidor.
- Plantillas y textos generados por IA, fondos generados por IA, boceto a imagen con IA: IA en la nube (hay plantillas
  locales fijas).
- Cuenta del fabricante e identificadores: cuentas.
- Telemetría, registros de uso, subida de logs, cuestionarios: telemetría.
- Identificador de publicidad, actualizador propio, valoración en la tienda, grupo de aficionados: anuncios y red.
