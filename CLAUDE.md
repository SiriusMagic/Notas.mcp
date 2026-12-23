# Notas MCP: reglas para agentes

- Lee `ARQUITECTURA.md` y abre solo los archivos que necesites.
- Pruebas: `cd android && ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease` (debe pasar todo).
  Nunca desactives ni saltes una prueba. Lint sin avisos nuevos.
- Cada versión: sube `versionCode` y `versionName`, copia el APK a `android/Notas-<versión>.apk` (borra el anterior)
  y anótalo en `CHANGELOG.md`.
- Privacidad: las notas viven solo en el teléfono (`notas.db`, fuera de copias). Nada sale solo: sale a Arka por IPC firmado
  (`familia` › hub, con el permiso con caducidad que la persona da dentro de Notas, y por `Veil`, que tapa códigos y claves) y por ✦ «Generar» (solo el texto elegido, tras un toque, sin tapar), o cuando la persona comparte, guarda o crea una copia local con el selector del sistema;
  sin permiso de internet (también se quita el que añade ML Kit). Las notas bloqueadas y la papelera nunca salen por MCP. Notas no tiene modelos, proveedores ni claves.
- Cada herramienta MCP nueva lleva su prueba en `McpTest` o en sus compañeras `McpNewToolsTest` (herramientas de 1.0.0)
  y `McpSafetyTest` (nada se borra para siempre, nada de notas bloqueadas): lista de herramientas, llamada correcta,
  argumentos malos y «no encontrado».
- Una herramienta que cambie algo que ya existe va en `NotesTools.ASKING`: la persona lo confirma dentro de Notas (`AsksTest`).
- Prohibido: SQL concatenado (siempre `?`), `eval` o motores de scripts.
- Firma: la de depuración del entorno, igual que el resto de la familia.
- Cada función nueva llega con **su herramienta MCP y su intención en Arka** (o el motivo de no tenerla), y se anota en el mapa: `laucher-mcp/MCP-MAPA.md` (`FAMILIA.md` §13; `python3 tools/mcp_map.py`).
