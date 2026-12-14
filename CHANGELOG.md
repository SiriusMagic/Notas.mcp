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

