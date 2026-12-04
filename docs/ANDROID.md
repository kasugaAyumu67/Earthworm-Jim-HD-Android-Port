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
- **Controles**: `TouchControls` (joystick analógico izquierdo, A, X, B y Start) encima de la vista de SDL.
  Modo edición: arrastrar, tamaño 50–200 %, opacidad 10–100 %, guardado en preferencias.
  Los valores llegan a `ewj/src/input_remap.cpp` como un XINPUT_STATE, así que el remapeo existente se aplica.
- **Importación**: `LauncherActivity` abre el selector de archivos de Android (sin permisos de
  almacenamiento) e instala el ZIP en `files/game` con `GameImporter`, que valida `default.xex`
  (tamaño y SHA-1 de la versión 1.0.0.11) y los `data*.dat`.
- **GPU**: `NativeBridge.probeGpu()` (`ewj/src/android/mali_probe.cpp`) comprueba Vulkan 1.1,
  descriptor indexing y 4 descriptor sets. Sin eso, la app avisa y no arranca el juego.

## Controles por defecto

Joystick izquierdo: movimiento. A: salto. X: disparo. B y Start: **por confirmar en partida**;
si el juego no los usa, quítalos de `LayoutStore.defaults()` en `TouchControls.kt`.

## Pruebas

- Importador (Java, sin Android): `android/host-tests/run.sh` (24 pruebas).
- Lo demás (CMake Android, APK, juego) se prueba en CI y en el dispositivo; ver ANDROID-PORT.md.
