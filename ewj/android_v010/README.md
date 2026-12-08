# Earthworm Jim HD en Android sobre ReXGlue v0.10.0

Base del build de Android. Es el mismo SDK en el que corren Sonic 4, NFSMW y Rayman Origins en el POCO.
El build de escritorio (v0.12, `ewj/CMakeLists.txt`) no cambia.

## Qué es cada cosa

| Archivo | Qué hace |
|---|---|
| `CMakeLists.txt` | Target `libmain.so` (OUTPUT_NAME `main`) con `rexglue_setup_target`, como Rayman. |
| `main_android_v010.cpp` | La app (`ReXApp`): rutas desde `REX_APP_FOLDER` y los valores por defecto del port. |
| `android_v010_glue.cpp` | Táctil (JNI `setPad` → gamepad virtual de SDL) y el hook del swap (`sub_82C211F8`). |
| `../src/profile_fix.cpp` | Arreglo de «Can't Read Gamer Profile». Compartido con v0.12; solo cambian los includes (`../src/rex_compat.h`). |
| `../earthworm_jim_hd_v010_manifest.toml` | Manifiesto del codegen v0.10 (salida en `generated/v010/default`). |
| `../overrides_v010.toml` | setjmp/longjmp y lo que falta (ver «Pendiente»). |
| `sdk-patches/` | Los 7 parches de Android de Rayman Origins, para `git am` sobre v0.10.0. |

## Cómo se construye

El workflow `.github/workflows/android.yml`:

1. Descarga `default.xex` (secreto `EWJ_XEX_URL`) a `ewj/assets/`.
2. Usa la herramienta `rexglue` de v0.10.0 para Linux (del release) como codegen.
3. Clona `rexglue-sdk` v0.10.0 y aplica `sdk-patches/`.
4. Compila el SDK para Android (NDK 28.2.13676358, API 29), igual que la guía de Rayman.
5. Genera el código del juego con el manifiesto v0.10 y `tools/patch_setjmp.cmake`.
6. Compila `libmain.so` con `ewj/android_v010/CMakeLists.txt` y empaqueta el APK con Gradle.

## Qué quedó de la base anterior

- **Argumentos:** no hacen falta para rutas (van por `REX_APP_FOLDER`). Queda `--present_letterbox=true`.
  Rayman en v0.10 sí usa argumentos por SDL, así que el parser de v0.10 no es el problema del crash de v0.12.
- **Touch:** en v0.12 iba por un hook de XInput con toda la configuración del escritorio. En v0.10 va por un gamepad
  virtual de SDL, como Rayman. Sin hook de XInput, sin ajustes de remapeo ni zona muerta por ahora.
- **Frame rate:** el propio juego limita su bucle a ~62 FPS (`main()` en `0x82BEEA48`, notas del port). No hay limitador
  propio en v0.10.
- **Lo que no está:** logros, cheats, el launcher de escritorio, las opciones guardadas (`ajustes`), las
  rutas de depuración del v0.12 (`ewj/src/main.cpp`, `hooks_input.cpp`, `hooks_frame.cpp`, `cheats.cpp`, `live_fix.cpp`).

## Pendiente (en orden)

0. **Hecho (7 dic.):** CMake ya no usa la regla de codegen de `rexglue_setup_target()` (la ruta era la de esta carpeta y
   retraducía el juego en cada build). El código traducido se compila desde `generated/v010/default`. Falta comprobarlo en CI.
1. **Segunda copia de los helpers de registros (`0x83250E20..`).** v0.10 registra solo la primera. En v0.9 se
   declaraban 18 entradas y se reemplazaban en `abi_helpers.cpp`. Esa lista ya no está en el repo. Hay que
   recuperarla antes de que el codegen llegue a una llamada de cola a esa copia (el log de codegen lo dirá).
2. **Juego completo (hecho).** El cvar es `license_mask` (categoría Kernel, `src/kernel/xam/xam_content.cpp` de v0.10.0;
   la lectura es `REXCVAR_GET(license_mask)` en `XamContentGetLicenseMask`). Su valor por defecto es 0, que el juego
   toma como prueba. `main_android_v010.cpp` lo fuerza a `kEwjLicenseMask = "1"` en cada arranque, sin opción de prueba.
3. **Primera compilación en CI.** Nada de esto se ha compilado. Las cabeceras de v0.10 se verificaron contra
   el fork de NFSMW; el SDK upstream con los parches de Rayman debería ser equivalente, pero hay que comprobarlo.
4. **Hooks de escritorio** (`hooks_input`, `achievements`, `cheats`): portar uno a uno cuando el build arranque.

## Sin verificar

Nada de esta carpeta ha sido compilado con el NDK ni ejecutado en un dispositivo. Lo comprobado es la sintaxis de
los tres archivos C++ contra cabeceras de prueba con las mismas firmas de v0.10.
