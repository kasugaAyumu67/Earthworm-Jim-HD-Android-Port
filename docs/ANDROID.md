# Earthworm Jim HD en Android

Estado y plan del port: ver **[ANDROID-PORT.md](ANDROID-PORT.md)**. Este archivo describe la app
Android tal como está ahora.

## Arquitectura

- **Juego**: el mismo código traducido por ReXGlue (`ewj/`), compilado como `libmain.so`
  (`EWJ_ANDROID` no existe: la rama Android es `if(ANDROID)` en `ewj/CMakeLists.txt`).
- **Arranque**: `GameActivity` extiende `SDLActivity`. SDL crea la ventana y la superficie Vulkan;
  el `SDL_main` del SDK (`windowed_app_main_sdl.cpp`) ejecuta el juego. No hay código propio de
  `ANativeWindow`.
- **Argumentos** (`GameActivity.getArguments`): `--app.root` (ajustes, guardados y caché),
  `--game_data_root` (los archivos del juego) y `--present_letterbox=true` (16:9 dentro de la pantalla).
- **Controles**: `TouchControls` (joystick analógico izquierdo, A, X, B y Start, y el engranaje para editar) encima
  de la vista de SDL. Posiciones y tamaños medidos de `layout.jpeg` (1386 × 640): el joystick con 88 px de radio, los
  botones con 56 px, el engranaje con 22 px; los tamaños son fracciones de la altura de la pantalla. Las imágenes de
  los botones están en `res/drawable-nodpi/pad_*.png`. Modo edición: arrastrar, tamaño 50–200 %, opacidad 10–100 %,
  guardado en preferencias (`layout_v2`; el diseño anterior, `layout_v1`, ya no se lee).
- **Lanzador** (`LauncherActivity`): inicio con el estado («Listo para jugar» / «Faltan archivos del juego»), JUGAR,
  importar el ZIP, Diagnóstico y Discord; y **Ajustes** con las opciones de Jim del lanzador de PC (`JimOptions.kt`):
  Pantalla (contador de FPS), Gráficos (multimuestreo 2x), Idioma, Trucos y restablecer el diseño de controles.
  Se guardan en `earthworm_jim_hd.toml` en la carpeta de la app, con los nombres que escribe el lanzador de PC.
  Las filas marcadas «pendiente» se guardan, pero el juego de Android aún no las aplica (ver abajo).
  Los valores llegan a `ewj/src/input_remap.cpp` como un XINPUT_STATE, así que el remapeo existente se aplica.
- **Importación**: `LauncherActivity` abre el selector de archivos de Android (sin permisos de
  almacenamiento) e instala el ZIP en `files/ewj/game` (`<app.root>/game`) con `GameImporter`, que valida `default.xex`
  (tamaño y SHA-1 de la versión 1.0.0.11) y los `data*.dat`.
- **GPU**: `NativeBridge.probeGpu()` (`ewj/src/android/mali_probe.cpp`) comprueba Vulkan 1.1,
  descriptor indexing y 4 descriptor sets. Sin eso, la app avisa y no arranca el juego.

## Controles por defecto

Joystick izquierdo: movimiento. A: salto. X: disparo. B y Start: **por confirmar en partida**;
si el juego no los usa, quítalos de `LayoutStore.defaults()` en `TouchControls.kt`.

## Opciones de Jim que aún no funcionan en Android

El contador de FPS (F2), el multimuestreo y los seis trucos están en `ewj/src` (`hotkeys.cpp`, `cheats.cpp`,
`settings.cpp`), que es código de ReXGlue v0.12. La build de Android es ReXGlue v0.10 (`ewj/android_v010`) y no
compila esos archivos, así que las filas de Ajustes se guardan pero no tienen efecto. Para que funcionen hay que
portar cada hook a la API de v0.10 (ver «Hooks de escritorio» en ANDROID-PORT.md) y comprobarlo en el dispositivo.
El idioma (`user_language`) se escribe con el nombre que usa el lanzador de PC; si el juego de v0.10 lo lee, no se
ha comprobado todavía.

## Pruebas

- Importador (Java, sin Android): `android/host-tests/run.sh` (24 pruebas).
- Lo demás (CMake Android, APK, juego) se prueba en CI y en el dispositivo; ver ANDROID-PORT.md.
