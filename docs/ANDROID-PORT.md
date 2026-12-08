# Port Android sobre ReXGlue v0.12 (base: repo v2.0)

Base: repo PC v2.0 (ReXGlue SDK v0.12). Ya corre en Linux con Vulkan y su
backend Xenos incluye VK_KHR_android_surface y REX_PLATFORM_ANDROID.

Estado:
- Copiados: app Kotlin (android/), sonda Mali (ewj/src/android/mali_probe.*), JNI y pad táctil.
- Pendiente: CMake para ANDROID (toolchain NDK r27c, ABI arm64-v8a, sin launcher),
  superficie ANativeWindow desde la Surface de Java, sustituir rutas Win32 por rutas de la app.
- No compilado todavía.

## Workflow (.github/workflows/android.yml)
Compila todo en GitHub Actions: SDK ReXGlue para arm64 con NDK r27c, codegen del juego
en el runner Linux, la biblioteca nativa (`EWJ_ANDROID=ON`) y el APK. No corrido aún.
Puntos de fallo esperados: el SDK no tiene preset Android (ajustar flags de CMake),
y el CMake del juego todavía no tiene la rama Android (lib SHARED + `EWJ_ANDROID`).

## Log de la primera ejecución
El job `sdk-android` falló en el configure: "ReXGlue requires Clang 20 or newer (found 18.0.3)"
(CMakeLists.txt:116 del SDK). NDK r27c trae Clang 18. Se sube a r29 en el workflow.
Pendiente de verificar en la próxima ejecución que el NDK r29 trae Clang 20+.
Los avisos "CMake Deprecation Warning" del toolchain de NDK son inofensivos.

## Log de la segunda ejecución
Clang 21 pasa la comprobación con NDK r29. Siguiente fallo: `src/gpu/CMakeLists.txt:21`
exige `x11-xcb` y `wayland-client` en toda plataforma que no sea Windows ni Apple.
Se parchea en el workflow (`sed`) para excluir `ANDROID`. Si quedan más dependencias
de escritorio en el SDK (SDL3 UI, etc.), aparecerán en la siguiente ejecución.

## Log de la tercera ejecución
Fallos en `crash_posix.cpp` (`backtrace`, bionic lo tiene desde API 33) y en
`fiber_posix.cpp` (`getcontext`/`makecontext`/`swapcontext`, sin ucontext en bionic).
- API subido a 33 en el workflow (corrige `backtrace`).
- `fiber_posix.cpp`: resuelto con `patches/rexglue-0.12-android-fibers.patch`. En Android
  cada fiber es un hilo pthread que solo corre mientras tiene el turno (SwitchTo lo pasa).
  Verificado: el parche aplica con `git apply --check` sobre el tag v0.12.0; NO compilado.
  Riesgo conocido: el TLS (`thread_local`) es por hilo y no por fiber. El SDK usa
  `thread_local` en `kernel_thread.cpp` y `shim/threading.cpp`; hay que revisar si algo
  depende de que el TLS sobreviva a un cambio de fiber. Los fibers no destruidos se filtran
  a propósito (su hilo sigue bloqueado).

## Cachés
- SDK de ReXGlue para Android (`sdk-android/`, con el Java de SDL): `actions/cache` con clave por versión de
  ReXGlue, NDK, API, STL, `SDK_CACHE_REV` (manual) y hash de `sdk-overrides/**` y `tools/android/**`.
  **Editar el workflow ya no invalida esta clave.** Solo se guarda si el job tiene éxito.
- ccache (`.ccache/`): objetos de C/C++ compilados entre ejecuciones, clave por id de ejecución y
  prefijo de restauración. Se guarda aunque el job falle, así que una ejecución fallida ya no tira el trabajo.
- Codegen del juego: clave por SHA-1 del `default.xex`, versión de ReXGlue y hash de los archivos que cambian
  el codegen. Si el paquete no cambia, no se repite el extract ni el codegen.
- Pendiente: ccache para la compilación nativa del juego (`ewj/out/android`), que todavía se hace entera en cada ejecución.

## Iteración 3: arranque con SDL y CMake Android (no compilado)

Cambios en esta iteración, basados en el port de NFSMW Android Evolved (`docs/porting-another-game.md`,
`android/app/src/main/java/com/nfsmw/android/GameActivity.java`) y en el código del propio repo:

- **Arranque**: la app pasa de un `SurfaceView` propio (con un `NativeBridge.start` vacío) a
  `GameActivity extends SDLActivity`. SDL crea la superficie Vulkan y el `SDL_main` del SDK ejecuta el
  juego. Se elimina el código propio de `ANativeWindow`.
- **CMake** (`ewj/CMakeLists.txt`): rama `if(ANDROID)`: biblioteca `SHARED` con `OUTPUT_NAME main`
  (SDLActivity busca `libmain.so`), backend Xenos (por defecto del SDK; `GPU_PLUGINS` no existe en v0.12.0, ver ejecución 16), enlaces `log` y `vulkan`,
  páginas de 16 KB, sin lanzador de escritorio, y las fuentes `src/android/*` en el objeto común.
  El prefijo del SDK sale de `REXGLUE_ANDROID_DIR`.
- **JNI** (`ewj/src/android/android_jni.cpp`): `setPad` y `probeGpuNative`. Se quita `start`.
- **Argumentos** del juego: `--app.root`, `--game_data_root`, `--present_letterbox=true`. Son los nombres
  que usa el código (`paths.cpp`, `settings.cpp`, `main.cpp`).
- **Letterbox**: el 16:9 lo hace el propio juego (`present_letterbox`, ya es `true` por defecto). Por eso
  se quita el `AspectFrame` de la app; los controles táctiles viven en las barras.
- **Workflow**:
  - el `.so` que se empaqueta es `libmain.so` (antes copiaba `libearthworm_jim_hd.so`, que SDL no encuentra);
  - el job del SDK exporta el Java de SDL3 (`SDLActivity.java`) junto a la instalación, porque el job del
    APK no tiene el código fuente del SDK; el APK lo recibe con `-Psdl.java.dir`;
  - SDK y juego usan el mismo STL (`c++_shared`) y se copia `libc++_shared.so`;
  - el `sed` sobre el CMake del SDK falla si su patrón no aparece (antes pasaba en silencio);
  - se usa `gradle` con `setup-gradle` en lugar de un `gradlew` que el repo no tiene.
- **Caché**: ver «Cachés» más abajo. (Antes la clave incluía el propio workflow y cada cambio recompilaba el SDK.)

### Qué se ha comprobado y qué no

- Comprobado leyendo código: los nombres de los ajustes, las firmas de `SDLActivity` (copia de SDL3 en
  xendroid; la versión del SDK puede diferir, por eso el workflow usa la del SDK), el YAML del workflow.
- **No comprobado**: ninguna compilación (ni CMake, ni Kotlin, ni NDK), ningún APK, ningún arranque.

### Riesgos conocidos (en orden de probabilidad de fallo)

1. **Codegen dentro del build cruzado**: `rexglue_project` puede intentar generar código con la
   herramienta del host. En Android esa herramienta es ARM. El workflow ya genera el código en el runner
   Linux y lo cachea; hay que comprobar que la build cruzada no vuelve a ejecutarlo.
2. **SDK para Android**: el primer job ya falló en el configure (Clang 18) y en la biblioteca X11/Wayland;
   la siguiente dependencia de escritorio aparecerá en el siguiente log.
3. **Mapeo de memoria**: el port de NFSMW señala que el espacio de direcciones de Android puede no admitir
   las vistas de memoria de 4 GiB del invitado (riesgo 1 de su plan). Es el riesgo de fondo que no se ha tocado.
4. **Fibers y TLS**: `patches/rexglue-0.12-android-fibers.patch` (ver arriba).
5. **Carga de `libmain.so`**: `NativeBridge` la carga antes de que SDL la ejecute, para poder llamar a la
   comprobación de GPU. Los constructores estáticos del juego se ejecutarían entonces antes de SDL.
   Si da problemas, la comprobación se mueve a un hilo después de `onCreate`.
6. **Rendimiento de Xenos** en el Poco X8 Pro Max (Immortalis-G925): desconocido. Es el backend genérico, no
   el renderer nativo de NFSMW; puede ser lento. La medida es el primer objetivo tras arrancar.

### Notas de los otros repos revisados

- **nfsmw-android** (`GameActivity`, `porting-another-game.md`): patrón de arranque y de argumentos.
- **NFS Carbon** y **nfsmw-android**: su `docs/compatibilidad-android-0.5.4.md` documenta que Mali-G52 con
  Vulkan 1.3 puede no tener `runtimeDescriptorArray` ni las flags de descriptor indexing. Por eso
  `probeGpuNative` comprueba eso y no la versión de Vulkan.
- **xendroid-mali**: es un emulador de Xenia (Adreno), no un port de juego. Su `GAME_COMPAT.md` documenta
  workarounds de GPU que pueden servir si Xenos falla en un dispositivo concreto, por ejemplo
  `depth_float24_convert_in_pixel_shader` (ya en el ajuste del SDK). Su parte Mali es solo herramientas
  de análisis (`xd_malioc_hot.py`). Esa parte del ZIP llegó incompleta (falta la `part1`); lo recuperado
  está en el índice de la parte 6.

### Prueba en el Poco X8 Pro Max

1. Instalar el APK y abrir la app: debe mostrar el importador.
2. Importar el ZIP de la carpeta del juego (`default.xex` + `data*.dat`).
3. Pulsar Jugar. En logcat, buscar `MALI_PROBE` (Vulkan, descriptor indexing, 4 sets) y `libmain`.
4. Si el probe falla, la app lo dice; no insistir sin ese dato.

## Log de la cuarta ejecución (SDK, fallo en fiber_posix.cpp)

`fiber_posix.cpp:24-25`: `MakeFiber()` (en un espacio de nombres anónimo) inicializaba `mutex_` y `cond_`,
que son privados de `Fiber`; el compilador lo rechaza. Corregido en `sdk-overrides/src/base/fiber_posix.cpp`:
cada método que crea un fiber (`Create`, `ConvertCurrentThread`) inicializa sus propios miembros.
`patches/rexglue-0.12-android-fibers.patch` contiene la misma función y está obsoleto: el workflow usa
`sdk-overrides/`, no el parche. Retirar o regenerar el parche antes de usarlo como referencia.

## Log de la quinta ejecución (SDK, memory_posix.cpp)

La corrección de fiber_posix.cpp funcionó: el build avanza hasta `memory_posix.cpp` y falla en tres puntos:

- `rex::GetAndroidAPILevel` no está declarada para Android en v0.12.0 (reNut tiene la misma laguna, con
  `GetAndroidApiLevel` en su capa de compatibilidad).
- Dos parámetros no usados (`path`, `access`); con `-Werror` son errores.

No hay copia exacta de `memory_posix.cpp` de v0.12 en el espacio de trabajo, así que no se parchea el archivo.
En su lugar, `sdk-overrides/include/rex/android_compat.h` se fuerza con `-include` en el build del SDK
(solo para Android): declara `rex::GetAndroidAPILevel()` con `android_get_device_api_level()` y desactiva
`-Wunused-parameter` en esa unidad de traducción. El juego no usa esta cabecera.
Si aparecen más símbolos ausentes, añadirlos a este mismo archivo; si aparecen errores que una cabecera no
puede resolver, hará falta una copia exacta del archivo de v0.12 para hacer un parche de verdad.

## Log de la sexta ejecución (SDK, memory_posix.cpp)

Con `android_compat.h`, `memory_posix.cpp` pasa en parte: el error de `GetAndroidAPILevel` y los parámetros
no usados ya no aparecen. Queda `BuildSHMName` (función estática solo usada en la rama de escritorio).
La cabecera desactiva también `-Wunused-function`, `-Wunused-variable`, `-Wunused-const-variable` y
`-Wunused-private-field` para las unidades de traducción del SDK en Android: son avisos de código muerto
por ramas de otras plataformas, no fallos. Sigue siendo solo para el build de Android.

## Log de la séptima ejecución (SDK, threading_posix.cpp)

`memory_posix.cpp` pasa. Falla `threading_posix.cpp:74`: incluye `rex/main_android.h`, que v0.12.0 no distribuye
(el mismo hueco que señaló reNut). En nfsmw, la copia del mismo SDK no incluye esa cabecera y el hilo compila.
Se añade `sdk-overrides/include/rex/main_android.h` vacía: el punto de entrada de Android es `SDL_main`, no esa
cabecera. Si el compilador reporta un símbolo que faltaba en ella, se declara ahí.

## Log de la octava ejecución (SDK, threading_posix.cpp)

Pasan `memory_posix.cpp` y `fiber_posix.cpp`. Fallan cinco puntos de `threading_posix.cpp`:

- `PTHREAD_MUTEX_ROBUST` y `pthread_mutex_consistent`: bionic no tiene mutexes robustos. Se suministran en
  `android_compat.h`; sin mutexes robustos no hay muerte de propietario que reportar, así que
  `pthread_mutex_consistent` no hace nada.
- `-Wshadow` en un bloque de bloqueo anidado: desactivado para el build de Android.
- `rex::copy_truncating`: en v0.12.0 la función está en `rex::string`. Es un error de nombre del SDK.
  Se corrige en el sitio de la llamada (paso del workflow, con comprobación previa del texto).
- `current_thread`: la variable se llama `g_current_thread`. Es un error de código de la rama de Android
  que nunca se compiló. Corregido igual que el anterior.

Las dos correcciones de nombre van en el workflow y no en una cabecera global: un alias en
`rex::` o una macro sobre `current_thread` afectaría a todas las unidades del SDK. Si el texto
exacto cambia, el paso falla con mensaje y no edita la línea equivocada.

## Log de la novena ejecución (SDK, threading_posix.cpp)

Corrección de la ejecución anterior: **v0.12.0 no tiene `rex::string::copy_truncating`**; no hay ninguna
`copy_truncating` declarada en `rex` para Android. El `sed` que cambiaba la llamada a `rex::string::` empeoró
el error y se retira. `android_compat.h` define `rex::copy_truncating` con la firma que usa el SDK
(destino, cadena, tamaño del búfer).

Además, `pthread_mutexattr_setrobust` no existe en bionic. Se suministra una versión que devuelve `ENOTSUP`:
el SDK ya comprueba `== 0` y así usa la ruta de mutex normal, la única que bionic soporta.

El paso del workflow solo corrige `current_thread` → `g_current_thread`, con comprobación previa del texto.

## Log de la décima ejecución (SDK, enlazado)

Todas las unidades de `rexbase` compilan para Android. Falla el enlazado de `librexbase.so`:
`unable to find library -lpthread` y `-lrt`. Bionic incluye pthread y rt dentro de `libc`, no hay
librerías separadas, y el CMake del SDK las añade en Unix.

`tools/android/make_link_stubs.sh` crea `libpthread.a` y `librt.a` vacías (un objeto sin uso, compilado con el
clang del NDK para arm64). Se pasan con `-L` al enlazado del SDK y del juego. Si el enlazado pide otra
librería del sistema, se añade con el mismo mecanismo.

## Log de la undécima ejecución (paso de stubs)

`tools/android/make_link_stubs.sh` falla con `Permission denied` (código 126): en el repositorio de GitHub el
archivo no tiene el bit de ejecución. Los pasos del workflow lo llaman ahora con `bash ...`, así que no depende
del modo del archivo. Para que quede bien en git, también puede marcarse ejecutable:
`git update-index --chmod=+x tools/android/make_link_stubs.sh`.

## Log de la duodécima ejecución (SDK, paso «Export SDL3 Java sources»)

Compila y se instala el SDK (1045 objetos, `Installing:` completo). Falla el último paso, que copia el Java de SDL:
`realpath "$f/../../../.."` con `$f` un **archivo** (`SDLActivity.java/../../../..`) da «Not a directory», la
variable queda vacía y `cp -r "/."` intenta copiar todo el sistema de archivos del runner. El job falla y, como
`actions/cache` solo guarda al terminar con éxito, el SDK **no quedó en caché**: la siguiente ejecución lo compiló otra vez.

Corrección: la raíz Java es `dirname "$f"/../../..` (tres niveles sobre la carpeta de `SDLActivity.java`), con
comprobación de que contiene `org/libsdl/app/SDLActivity.java`.

Además se corrige lo que hacía recompilar el SDK en cada ejecución:
- La clave del caché incluía `.github/workflows/android.yml`: cualquier cambio en el workflow la invalidaba.
  Ahora la clave usa `SDK_CACHE_REV` (a mano) y `sdk-overrides/**`, `tools/android/**`.
- El job del APK restauraba el caché en `tools/rexglue-android` y el del SDK lo guardaba en `sdk-android`. Ahora
  todo usa `sdk-android/`.
- Con caché activo no se descarga el código fuente del SDK ni sus submódulos.
- ccache (`CMAKE_*_COMPILER_LAUNCHER`), guardado aunque falle: un cambio en `sdk-overrides/` solo recompila lo que cambió.

Se valida con la copia: el YAML se parsea y la expresión de la raíz Java se comprueba sobre un árbol simulado.
No se ha ejecutado en GitHub todavía.

## Log de la decimotercera ejecución (APK, codegen)

El SDK ya funciona en CI: el job `sdk-android` compila (835 instalaciones), guarda el caché de SDK y de ccache, y el
job `apk` restaura `sdk-android/` sin recompilar. La clave de caché nueva se comprobó: el SDK se restauró
con `rev2` en el mismo run.

Fallo: `tools/patch_setjmp.cmake:37`, `if(_veneer IN_LIST _longjmp)`, con «Unknown arguments». El codegen
(484 archivos escritos) termina bien; el fallo es el script posterior. `IN_LIST` en `if()` necesita la política
CMP0057 en NEW; con el comportamiento antiguo CMake rechaza la línea. Corrección: `cmake_policy(SET CMP0057 NEW)`
al inicio del script. Reproducido localmente con CMake 3.28.4 (el error exacto), y corregido con el mismo script
(reescribe 2 sitios; una segunda pasada reescribe 0, así que sigue siendo idempotente). CMake 4.x no lo reproduce
porque en 4.x esa política siempre es NEW.

Otra advertencia del codegen, no bloqueante: «Function 0x836B1CE0 is 1766516 bytes, exceeds max_file_size_bytes
(1048576)». Se genera igual; si el compilador tarda o falla con esa función, hay que partirla o subir el límite.

Caché de codegen: se guarda solo al terminar con éxito (como el SDK). Como este run falló, la siguiente ejecución
repetirá el codegen (24 s). La clave cambia porque `tools/patch_setjmp.cmake` forma parte de ella.

## Log de la decimocuarta ejecución (APK, libmain.so: find_package(rexglue))

El SDK se restaura del caché (`rev2`) en el job del APK, con `sdk-android/lib/cmake/rexglue/rexglueConfig.cmake`
dentro (se instaló en la ejecución que lo compiló). El codegen pasa, y `patch_setjmp.cmake` también.

Fallo: `CMakeLists.txt:18 find_package(rexglue 0.12.0)` no encuentra `rexglueConfig.cmake`, aunque
`REXGLUE_ANDROID_DIR` apunta al prefijo y ese prefijo está en `CMAKE_PREFIX_PATH`.

Causa probable (no confirmada contra el `android.toolchain.cmake` del NDK, que no está en este entorno): un toolchain
cruzado puede limitar `find_package` a su propia raíz (`CMAKE_FIND_ROOT_PATH_MODE_PACKAGE`), y entonces el prefijo
absoluto se ignora. Reproducido con un toolchain de prueba que activa esa restricción: falla igual, y pasa cuando
se fija el directorio de configuración con `rexglue_DIR`.

Corrección en `ewj/CMakeLists.txt`: en Android, además de `CMAKE_PREFIX_PATH`, `set(rexglue_DIR
"${REXGLUE_ANDROID_DIR}/lib/cmake/rexglue")`. `<pkg>_DIR` se usa tal cual, sin pasar por la raíz de búsqueda.
Si el build sigue sin encontrarlo, el mensaje de CMake dirá la ruta que probó.

Pendiente de ver en la siguiente ejecución: si `rexglue_project()` vuelve a lanzar el codegen con la herramienta del
host (en Android sería un binario ARM), que es el riesgo 1 de la lista de arriba.

## Log de la decimocuarta ejecución (APK, libmain.so: find_package(rexglue))

El SDK se restaura del caché (`rev2`) en el job del APK, con `sdk-android/lib/cmake/rexglue/rexglueConfig.cmake`
dentro (se instaló en la ejecución que lo compiló). El codegen pasa, y `patch_setjmp.cmake` también.

Fallo: `CMakeLists.txt:18 find_package(rexglue 0.12.0)` no encuentra `rexglueConfig.cmake`, aunque
`REXGLUE_ANDROID_DIR` apunta al prefijo y ese prefijo está en `CMAKE_PREFIX_PATH`.

Causa probable (no confirmada contra el `android.toolchain.cmake` del NDK, que no está en este entorno): un toolchain
cruzado puede limitar `find_package` a su propia raíz (`CMAKE_FIND_ROOT_PATH_MODE_PACKAGE`), y entonces el prefijo
absoluto se ignora. Reproducido con un toolchain de prueba que activa esa restricción: falla igual, y pasa cuando
se fija el directorio de configuración con `rexglue_DIR`.

Corrección en `ewj/CMakeLists.txt`: en Android, además de `CMAKE_PREFIX_PATH`, `set(rexglue_DIR
"${REXGLUE_ANDROID_DIR}/lib/cmake/rexglue")`. `<pkg>_DIR` se usa tal cual, sin pasar por la raíz de búsqueda.
Si el build sigue sin encontrarlo, el mensaje de CMake dirá la ruta que probó.

Pendiente de ver en la siguiente ejecución: si `rexglue_project()` vuelve a lanzar el codegen con la herramienta del
host (en Android sería un binario ARM), que es el riesgo 1 de la lista de arriba.

## Log de la decimoquinta ejecución (APK, libmain.so: SDL3 desde rexglueConfig.cmake)

`find_package(rexglue)` ya encuentra el paquete (la corrección de la ejecución anterior funciona). Fallo siguiente:
`rexglueConfig.cmake:56` hace `find_dependency(SDL3)` y no encuentra `SDL3Config.cmake`, aunque está en
`sdk-android/lib/cmake/SDL3/`. Es el mismo problema: el toolchain limita la búsqueda a su raíz y el prefijo
del SDK no es una raíz.

Corrección en `ewj/CMakeLists.txt`: el prefijo del SDK se añade también a `CMAKE_FIND_ROOT_PATH`, así todas las
dependencias instaladas bajo él se encuentran (SDL3 incluido). Reproducido con un toolchain de prueba: sin la
corrección falla con el mismo error de `CMakeFindDependencyMacro`; con ella pasa, también sin la línea `rexglue_DIR`.
Se mantienen las dos (`rexglue_DIR` es una ubicación explícita).

Pendiente: si las dependencias del SDK necesitan otros paquetes que no estén en ese prefijo, aparecerán en el
siguiente log con el mismo mensaje de `find_dependency`.

## Log de la decimosexta ejecución (APK, libmain.so: GPU_PLUGINS)

`find_package(rexglue)` y `find_dependency(SDL3)` ya pasan. El SDK se encuentra («Found ReXGlue SDK 0.12.0»).
Fallo: `rexglue_setup_target(earthworm_jim_hd GPU_PLUGINS xenos)` en `ewj/CMakeLists.txt:98`: el SDK de Android
dice «'GPU_PLUGINS' is not accepted; the keywords are NO_COPY and EXCLUDE <name>...». `GPU_PLUGINS` vino del
port de NFSMW, y no existe en v0.12.0.

Corrección: en Android se usa la misma llamada que en las demás plataformas, `rexglue_setup_target(earthworm_jim_hd)`.
El backend Xenos es el valor por defecto del SDK (los builds de escritorio lo usan así y `tools/build_appimage.sh`
empaqueta `librexgpu-xenos.so`).

Pendiente de comprobar en la siguiente ejecución: que `librexgpu-xenos.so` (o el nombre que tenga en Android) acaba en
`jniLibs` del APK. El paso que copia `lib*.so` del SDK lo incluiría si el SDK lo compila para Android.

## Log de la decimoséptima ejecución (APK, libmain.so: codegen del build cruzado)

`find_package`, `find_dependency(SDL3)` y `GPU_PLUGINS` pasan. El codegen del APK (paso aparte, con la herramienta
del host) también pasa. Fallo en el build nativo: el paso de codegen de CMake
(`codegen.build.stamp`) ejecuta `sdk-android/bin/rexglue`, que es el binario **de Android** (ARM64). Corre en el
runner x86-64: `Exec format error` (`/bin/sh: ... rexglue: Exec format error`).

Causa, comprobada en el código del SDK v0.12.0 (descargado de su tag): `rexglue_project()` llama a
`rexglue_add_codegen(... TOOL $<TARGET_FILE:rex::rexglue>)`, y `rex::rexglue` es el ejecutable del propio SDK. En un
build cruzado eso es el binario del destino. Es el riesgo 1 de la lista de arriba.

Corrección:
- `ewj/CMakeLists.txt`: si se pasa `REXGLUE_HOST_CODEGEN`, se reemplaza la ubicación del target importado
  `rex::rexglue` por esa ruta antes de `rexglue_project()`. Comprobado con un paquete de prueba: sin la corrección
  la ruta es la del binario de Android; con ella, la del host.
- El workflow pasa `REXGLUE_HOST_CODEGEN` (la herramienta 0.12.0 del host, la misma versión que el SDK) y
  comprueba que sea ejecutable.
- El paso que descarga la herramienta del host ya no depende del caché de codegen: el build nativo vuelve a
  ejecutar el codegen (su sello no está en caché), así que la herramienta siempre hace falta.

Coste: el codegen se repite en el build nativo (unos 24 s) aunque el caché del codegen acierte. Si molesta, se
puede cachear `ewj/generated/default/codegen.build.stamp` y el `.d` del build.

## ccache para el juego (build nativo)

El build nativo del juego (`ewj/out/android`) usa ccache igual que el SDK: caché por id de ejecución con prefijo de
restauración, guardado aunque falle, límite de 3 GB. Solo acelera las ejecuciones siguientes: la primera compila
todo, y en la ejecución 18 el paso tardó más de 15 minutos en los últimos objetos de `earthworm_jim_hd_recomp.*.cpp`
(de 260). Si ese tiempo sigue siendo el cuello de botella, el siguiente paso es revisar las unidades de traducción
más grandes (el codegen avisó de una función de 1,7 MB que supera el límite por archivo) o bajar la optimización de
los archivos generados.

## Log de la decimoctava ejecución (APK, build nativo del juego: cancelada)

El build nativo llegó al objeto 257 de 260 a las 03:56:29 y luego no avanzó hasta que se canceló a las 04:24:38.
Los 238 archivos `earthworm_jim_hd_recomp.N.cpp` (N = 0 a 237) terminaron todos. Quedan tres unidades sin terminar, y
el log no dice cuáles: `earthworm_jim_hd_init.cpp` y `earthworm_jim_hd_register.cpp` son las candidatas más probables,
porque son generadas y grandes. El codegen avisó de una función de 1,7 MB que supera el límite por archivo.

Corrección: en Android el código generado se compila con `REXGLUE_RECOMP_OPTIMIZATION=O1` (variable
`EWJ_ANDROID_RECOMP_OPTIMIZATION` en `ewj/CMakeLists.txt`). Se comprobó con la función real de la SDK que, en Release,
las opciones resuelven a `-O1`. Compila mucho más rápido y el juego corre más lento. Para volver a `O2`, cambiar esa
variable.

Pendiente: confirmar en la siguiente ejecución el tiempo del paso y de cada unidad; si sigue siendo lento, mirar
primero `earthworm_jim_hd_register.cpp`.

## Log de la ejecución del 4 de diciembre (APK, build nativo: se queda colgado)

El job `sdk-android` restauró el SDK de caché y terminó bien. El job `apk` llegó al build nativo a las 16:44 y compiló
257 de 260 objetos hasta las 16:49:52. Después no salió ninguna línea más hasta que se canceló a las 17:46 (57 minutos).
Gradle nunca llegó a arrancar.

Qué se sabe del log: los 238 `earthworm_jim_hd_recomp.N.cpp` (N = 0 a 237) terminaron, `init.cpp` también. Ni `register.cpp`
ni el enlace del `.so` aparecen como terminados. El candidato más probable a la unidad colgada es
`earthworm_jim_hd_register.cpp`, aunque el log no lo confirma directamente. Ninja imprime cada línea `[n/260]` al terminar
el objeto, así que la última línea útil marca lo que faltaba.

Cambios de esta iteración:

- **`register.cpp` en `-O0`** (solo Android, `ewj/CMakeLists.txt`). Es un archivo de registro; el coste en ejecución es mínimo y
  la compilación debería tardar minutos. Si el juego va lento al arrancar, es la primera cosa que mirar.
- **Límite de 90 minutos en el paso de build** (antes, el job esperaba hasta 180 minutos sin avisar). El job APK pasa a 120.
- **Caché de ccache con paso propio de guardado** (`if: always()`), en lugar de `save-always`, que el log marca como deprecado.
  Así una ejecución que agota el tiempo deja sus objetos para la siguiente.
- **Pad táctil conectado al juego.** Antes el hook de XInput de Android estaba en `input_remap.cpp`, que no está en el CMake:
  no se compilaba y el táctil no llegaba al juego. Ahora `hooks_input.cpp` llama a `ewj::android::MergePad`: los botones
  táctiles se suman al mando real, el stick táctil sustituye al real cuando se toca, y el remapeo y la zona muerta se
  aplican también al táctil. En Android el pad 0 siempre cuenta como conectado.
- Comprobado en host: `android_pad.cpp` compila con g++ 13 (`-std=c++23 -Wall -Wextra`) y las cuatro pruebas de
  `MergePad` pasan (ver `/tmp/pad_test.cpp` en la sesión). El resto no se ha compilado.

Pendiente, en orden: (1) confirmar que el build nativo termina y el tiempo por objeto; (2) que Gradle empaqueta
`libmain.so` y las librerías del SDK; (3) arranque hasta el título en el dispositivo; (4) mapear qué botones usa el juego
(`B` y `Start` siguen sin confirmar); (5) rendimiento de Xenos; (6) `ReturnToLauncherTick` en Android (con
`from_launcher` desactivado no hace nada, hay que verificarlo).

## Cambio posterior: código generado en -O0 para Android (prueba)

La corrida con `register.cpp` en -O0 seguía sin avanzar (en el log, el build nativo llevaba más de 30 minutos
parado tras el objeto 257). Para separar la causa del optimizador de otra cosa, el código generado de Android
se compila en **-O0** por defecto (`EWJ_ANDROID_RECOMP_OPTIMIZATION`).

- Si el build termina en minutos: el optimizador era el problema. Después se sube a O1 archivo a archivo.
- Si sigue sin avanzar en -O0: no es el optimizador. Hace falta el log con `-v` (cada comando se imprime al empezar)
  para ver qué objeto se queda sin terminar.

## Ejecución del 5 de diciembre (APK, -O1, cancelada tras 34 minutos)

Esta corrida se lanzó con el zip anterior: las banderas del log siguen siendo `-O1` (el último `-O` de cada objeto),
así que **no probó** el cambio a `-O0`. Lo que muestra el log:

- 257 de 260 objetos arrancaron entre 19:48 y 19:53. Casi todos terminan en segundos, algunos por caché de ccache (que
  reproduce los avisos sin compilar de nuevo y no imprime nada más).
- `earthworm_jim_hd_register.cpp` **nunca arrancó**. La hipótesis anterior sobre ese archivo no se sostiene para esta corrida.
- Los últimos arranques (`recomp.230` a `recomp.237`, entre 19:53:31 y 19:53:40) son los que no terminaron: con `-v` no
  se puede saber cuál de ellos se quedó, porque los que terminan en silencio no imprimen línea.

Cambio para la siguiente corrida: `tools/android/timed_cc.sh` envuelve al compilador (con ccache dentro). Registra inicio
y fin de cada objeto con su duración y falla con el nombre del objeto si pasa de `EWJ_CC_LIMIT` segundos (25 minutos por
defecto). El log dirá qué objeto se queda y cuánto tardan los demás.

## Ejecución del 5 de diciembre, 21:05 (con temporizador por objeto, código generado en -O0)

Primera corrida con `tools/…/timed_cc.sh` y con `-O0` activo (242 objetos con `-O0` en el log):

- Terminaron 257 objetos. El build completo, sin `register.cpp`, tarda unos 4 minutos (el objeto más lento de
  `recomp.N` tardó 15 s; `main.cpp` 11 s).
- **`earthworm_jim_hd_register.cpp` superó el límite de 1501 s (25 minutos) incluso en `-O0`.** Es el único objeto
  bloqueado. Así que el optimizador no es la causa: el tiempo está en el front end (análisis sintáctico y semántico) o
  en la generación de código de ese archivo concreto.
- Por eso el límite de 25 minutos por objeto ya ha cumplido su función: el build falla con el nombre del objeto en
  lugar de quedarse colgado.

Siguientes pasos:

1. `tools/ci/diagnose_register.sh` (job `diagnose-register`): mide el archivo sin generar código (`-fsyntax-only`), luego
   compila con `-ftime-report`. Sube a un artefacto **solo métricas y tiempos**, nunca el código generado (es derivado del
   juego del jugador).
2. Según el resultado: si el tiempo está en el front end, el archivo tiene un patrón concreto que partir o reescribir en
   el codegen. Si está en el back end, la función gigante (el aviso de 1.766.516 bytes) es el candidato.
3. Mover `timed_cc.sh` a `tools/ci/` (fuera de `tools/android/`), porque el hash de la caché del SDK incluye esa carpeta.

## Arreglo de register.cpp (partir la función de registro)

Causa, según el código del SDK v0.12.0 (`resources/templates/codegen/register_cpp.inja`): `<proyecto>_register.cpp`
es **una sola función**, `<proyecto>_RegisterFunctions`, con una línea `registrar->SetFunction(dirección, nombre)` por cada
función del juego. Con clang 18 en `-O0` (medido en esta sesión, un archivo sintético con el mismo formato):

| llamadas en una función | tiempo |
|---|---|
| 58.000 | 4,5 s |
| 117.000 | 18 s |
| 234.000 | 72 s |

Cada duplicación multiplica el tiempo por unos 4. Partido en trozos de 2.000 llamadas, 117.000 llamadas tardan 2,3 s.
Por eso el archivo real, que no terminó en 25 minutos, es la causa del bloqueo.

Arreglo: `tools/ci/split_register.py`, ejecutado en `ewj/CMakeLists.txt` después de cada codegen (igual que el parche de
setjmp), solo para Android. Reparte las llamadas en funciones `static` de 2.000 y deja la función pública como una lista
de llamadas a ellas. Comprobaciones:

- Mismas llamadas `SetFunction`, en el mismo orden (comparado con `diff` sobre un archivo de muestra).
- El resultado compila con clang 18.
- Es idempotente: si el archivo ya está partido, no hace nada. Si la estructura no es la que genera ReXGlue, el script
  falla con un mensaje en lugar de adivinar.

Lo que **no** está comprobado: el archivo real del juego (no está en el sandbox). Si el build sigue sin terminar, el
temporizador por objeto dirá cuál es el siguiente cuello de botella.

El job `diagnose-register` se ha eliminado: su pregunta ya la responde el arreglo.

## Icono, firma y registro de errores

**Icono.** `android/app/src/main/res/mipmap-*/ic_launcher.png` y `ic_launcher_round.png` (48 a 192 px) salen de
`jim.jpeg` (512×512). El redondo lleva máscara circular. El manifiesto usa `@mipmap/ic_launcher` y `roundIcon`.
La imagen lleva logotipos de Xbox Live Arcade: conviene confirmar que puedes distribuirla así.

**Firma.** El APK sale siempre firmado (`assembleRelease` con las variables `EWJ_KEYSTORE*`, `EWJ_KEY_*`), y el
workflow comprueba la firma con `apksigner verify`.

- Con los secretos `EWJ_KEYSTORE_B64`, `EWJ_KEYSTORE_PASSWORD`, `EWJ_KEY_ALIAS`, `EWJ_KEY_PASSWORD`, firma con tu
  keystore. Es lo que necesitas para que cada versión se instale encima de la anterior.
- Sin ellos, crea una clave temporal en cada ejecución. El APK se instala, pero una versión firmada con otra clave
  temporal no se instala encima. Lo avisa un `::warning::` en el log.

Para crear el keystore una vez (en tu PC, con JDK 17):

```
keytool -genkeypair -keystore ewj-release.jks -alias ewj -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 ewj-release.jks    # el resultado va en el secreto EWJ_KEYSTORE_B64
```

Guarda `ewj-release.jks` y las contraseñas en un sitio seguro: si pierdes la clave, no podrás actualizar la app.

**Registro de errores.** `EwjApplication` guarda en `files/last-crash.txt` cualquier excepción de Java no capturada.
`LauncherActivity` muestra su inicio al abrirse. Los crashes nativos (SIGSEGV dentro de `libmain.so`) no pasan por ahí:
solo aparecen en logcat, con las etiquetas `AndroidRuntime`, `EWJ`, `SDL` y `rex`.

**Crash al pulsar Jugar tras importar.** No se ha podido identificar sin el log. Sospechas, por orden:
1. Mapeo de memoria del invitado (4 GiB virtuales más 4 GiB físicos). Es el riesgo 3 de la lista de arriba, sin tocar.
2. Inicialización de Xenos/Vulkan en el dispositivo (no hay probe de GPU: se quitó porque crasheaba).
3. Arranque de `SDL_main` en `libmain.so`.

## Crash al pulsar Jugar: no era un crash, SDL no encontraba SDL_main (logcat del 5 de diciembre)

El logcat (`ewj-logcat.txt`, UTF-16, pid 14498) muestra la secuencia exacta:

```
SDL : Running main function SDL_main from library .../lib/arm64/libmain.so
SDL : nativeRunMain(): Couldn't find function SDL_main in library .../lib/arm64/libmain.so
SDL : Finished main function
SDL : activity finished
com.ewj.hd: System.exit called, status: 0
```

La app no llegó a ejecutar el juego: `SDLActivity` busca la función `SDL_main` en `libmain.so`, no la encuentra,
termina la actividad y el proceso sale con código 0. Para el usuario parece un crash al pulsar Jugar.

Causa: `REX_TITLE_APP` (SDK v0.12.0, `include/rex/app/title_app.h`) define `main`, no `SDL_main`. La documentación de
este port decía que `SDL_main` lo aportaba `windowed_app_main_sdl.cpp` del SDK; **ese archivo no existe en el tag v0.12.0**.

Arreglo:

- `ewj/src/main.cpp` define `SDL_main` (solo en Android), que reenvía a `main`.
- El workflow comprueba con `llvm-nm -D --defined-only` que `libmain.so` exporta `SDL_main`, y falla el build si no.

Otras líneas del logcat que **no** son el crash: `NullPointerException` en `deliverResultsIfNeeded` (resultado del
selector de archivos de MIUI; la importación funcionó porque el botón Jugar se habilitó), y los avisos de `libc`/`avc`
de Xiaomi.

## Cierre al pulsar Jugar tras importar: corrección incorrecta (retirada)

Se creyó que `--game_data_root` no lo leía el SDK y que `title.game_root` salía de `app.root`. Ambas cosas eran falsas:

- `src/app/command_line.cpp` (SDK v0.12.0) mapea `--game_data_root` a `title.game_root`.
- `title.game_root` no tiene valor por defecto (`include/rex/kernel/title_paths.h`): no se deriva de `app.root`.

Por eso el argumento es obligatorio en Android. Se restaura, apuntando a `EwjPaths.gameDir()` (`files/ewj/game`).
La causa del cierre sigue sin confirmarse: hace falta el logcat del fallo (ver la siguiente sección del registro).

## Diagnóstico de corrupción de heap: GWP-ASan (no HWASan)

El crash de arranque es corrupción de heap antes de `main` (un puntero liberado con un byte extra en la parte alta,
en `CLIArgList::Parse`). HWASan no sirve en este dispositivo: el runtime de HWASan, cargado desde el APK, falla en
su propio `__hwasan_init` (SIGSEGV en scudo, `fault addr 0x280`, ejecución del 5 de diciembre). Además, con
`-fsanitize=hwaddress` el SDK no enlaza (su FFmpeg NEON).

Se usa **GWP-ASan**, el detector de heap de Android que funciona en builds de producción: `android:gwpAsanMode="always"`
en el manifiesto (solo en la variante de diagnóstico, `EWJ_GWP_ASAN=1`). Detecta desbordamientos y usos tras liberar
en las asignaciones que muestrea. Es el mismo APK que la build normal, así que reutiliza su caché del SDK.

1. En GitHub, Actions → **Android APK (GWP-ASan diagnosis)** → Run workflow (solo manual).
2. Descarga `ewj-android-apk-gwpasan` e instálalo.
3. Importa el ZIP del juego, pulsa Jugar, cuando se cierre ejecuta:
   ```
   adb logcat -c
   adb logcat -d > gwpasan-logcat.txt
   ```
4. Busca `GWP-ASan` en el log (en PowerShell: `Select-String -Path gwpasan-logcat.txt -Pattern "GWP-ASan" -Context 0,40`).

GWP-ASan muestrea, así que puede que haga falta repetir el arranque varias veces hasta que lo detecte.

## Revisión estática del 6 de diciembre (sin ejecutar)

Qué build corre: el workflow compila `ewj/android_v010` (ReXGlue v0.10, manifiesto `earthworm_jim_hd_v010_manifest.toml`).
No compila `ewj/CMakeLists.txt` ni `ewj/src/main.cpp`. Por eso las correcciones del log de v0.12 (SDL_main, GPU_PLUGINS,
`rexglue_DIR`, trazas de heap de `main.cpp`, el crash de `CLIArgList::Parse`) no aplican a este build.

Cambios de esta revisión:

- **Stubs de `pthread` y `rt`**: se generaban con `|| true` y su salida no llegaba al enlace. Ahora se crean antes de
  compilar el SDK y se pasan con `-L` a ambos builds (`CMAKE_SHARED_LINKER_FLAGS` y `CMAKE_EXE_LINKER_FLAGS`). Si fallan,
  el paso falla con su error. Si el NDK ya trae esas librerías, los stubs no molestan: bionic pone pthread y rt dentro de libc.

Comprobado sin compilar:

- Las 24 pruebas del importador (`android/host-tests/run.sh`) pasan.
- `dp()` (usado en `GameActivity.kt` y `LauncherActivity.kt`) es una extensión de `Context` definida en `TouchControls.kt`:
  compila con `this` como receptor.
- Versiones: AGP 8.5.2, Kotlin 2.0.20, Gradle 8.9 (workflow), compileSdk 35, minSdk 29 = `ANDROID_API`.

Pendiente (en orden):

1. Primera ejecución del workflow en GitHub. Lo primero que puede fallar: el codegen con `REXGLUE_HOST_TOOL`, `git am` de
   los parches sobre v0.10.0, y `SDL_main` exportado por `libmain.so` (el workflow lo comprueba).
2. Precompilación de shaders antes de jugar: el build v0.10 no tiene ninguna. El camino de v0.12 (`shader_prepare.cpp`)
   depende de ventanas Win32/SDL de escritorio y del argumento `prepare_shaders`, y no se ha portado.
3. Botones B y Start: sin confirmar en partida (`TouchControls.kt`, `LayoutStore.defaults()`).
4. Si la primera ejecución llega al arranque, el log de `logcat` (etiquetas `EWJ`, `SDL`, `rex`) dirá el siguiente paso.

## Ejecución del 6 de diciembre (run de GitHub, log descargado)

El workflow arrancó por fin. Pasan: el secreto `EWJ_XEX_URL` y la comprobación SHA-1 de `default.xex`, la descarga de
ReXGlue host, el checkout del SDK v0.10.0 y los 7 parches de Rayman (`git am`), y la instalación de herramientas.

Falla el paso `nttld/setup-ndk`: `Attempting to download 28.2.13676358...` → `Unexpected HTTP response: 404`.
Corrección: `NDK_VERSION: "r28c"` (el mismo NDK 28.2, con el nombre que la action construye). Pendiente de confirmar en
la siguiente ejecución.

## Ejecución del 6 de diciembre (segunda, log descargado): SDL estática

Pasa el NDK (`r28c`) y el SDK compila e instala (829 objetos). Falla la comprobación «libSDL3.so no está en la
instalación del SDK»: el SDK instala `lib/libSDL3.a` (SDL3-static), no `libSDL3.so`. `librexruntime.so`, `librexgpu-xenos.so`
y `librexgpu-null.so` sí se generan.

Por qué importa: el `SDLActivity` de Java carga la biblioteca compartida de SDL y sus funciones JNI (`SDL_android.c`)
están dentro de ella. Con SDL estática, la app no arranca aunque el build termine.

Cambio: el configure del SDK pasa `-DSDL_SHARED=ON -DSDL_STATIC=OFF`, y la comprobación lista las bibliotecas `libSDL3*`
antes de fallar. No he podido ver el CMake del SDK para confirmar que la opción se respeta: el próximo log lo dirá.
Si sigue saliendo `SDL3-static`, hay que forzar la compilación compartida en el propio SDK (un parche en `sdk-patches/`).

## Ejecución del 6 de diciembre (tercera): SDL compartida y tiempos

El configure del SDK ignora `-DSDL_SHARED=ON` (el log de esa ejecución sigue mostrando `libSDL3.a`). El workflow ahora
compila SDL3 aparte, desde `rexglue-sdk/thirdparty/sdl3` como proyecto propio con `SDL_SHARED=ON`, y la instala sobre el
mismo prefijo `sdk-android`. Riesgo a vigilar: el SDK sigue enlazando su copia estática de SDL dentro de
`librexruntime.so`; si la app se cuelga al arrancar por dos copias de SDL, hay que mirar esto primero.

Tiempos: el workflow tenía un solo job, así que cada fallo (incluido un secreto mal puesto) recompilaba el SDK (~5 min)
porque el caché solo se guarda al terminar bien. Ahora:

- `input` comprueba secretos y descarga `default.xex` (sube como artefacto de un día): falla en un minuto.
- `sdk` compila el SDK y SDL, y guarda `sdk-android` en caché al terminar. Cualquier fallo posterior ya no obliga a repetirlo.
- `apk` restaura el SDK (`fail-on-cache-miss`), reutiliza el ccache del juego aunque el build falle, y el NDK se guarda
  con `local-cache`.
- `concurrency` cancela la ejecución anterior de la misma rama al empujar de nuevo.

Si cambias la forma de construir el SDK, sube `SDK_CACHE_REV` para invalidar el caché.

## Ejecución del 6 de diciembre (cuarta): SDK en caché, falla el job apk

Funciona: el job `input` (secretos y default.xex), el job `sdk` (SDK, SDL3 compartida, comprobación de bibliotecas) y el
guardado del caché. Falla el job `apk` al crear los stubs: `make_link_stubs.sh` no encuentra `clang` en
`/home/runner/.setup-ndk/r28c/toolchains/...` (exit 127). Causa: `nttld/setup-ndk` con `local-cache: true` restauró el
NDK desde su propia caché, con otro diseño de directorios; la descarga normal queda en `/opt/hostedtoolcache/ndk/r28c/x64`,
que sí funcionó en el job del SDK. Corrección: quitar `local-cache` en los dos jobs que usan el NDK.

## Ejecución del 6 de diciembre (quinta): el codegen se queda en «phase default.xex: Register»

El log (captura del paso «Translate the game») llega hasta `phase default.xex: Register` y sin avance después de 2 min 12 s.
No se sabe si está colgado o solo es lento; el paso no tenía límite de tiempo. Cambios: el codegen tiene un límite de 30
min (`timeout 1500` dentro), y su log (`codegen.log`) se sube como artefacto `codegen-log` cuando falla.

## Ejecución del 6 de diciembre (sexta): el codegen termina, con código de salida 3

Logs revisados (`logs_129022115914` y `codegen-log`). El codegen **no se colgó**: terminó en 1221 s (unos 20 min) con
«499 written». El paso falló después, con código 3, por `set -o pipefail` y `set -e`.

Qué sale en el log:

- 15 destinos sin resolver, todos en `0x83250E74`–`0x83250EAC`, y 12.925 avisos de «Unresolved b target». Es la segunda
  copia de los helpers `__restgprlr_N`, que el README de `android_v010` marca como pendiente. En v0.12 están en
  `ewj/src/abi_helpers.cpp` (registrados con `REX_HOOK_RAW`), que el proyecto v010 no compila.
- «Unable to decode instruction» en `0x82819874` y `0x836BFE48`: datos dentro de código, probablemente sin efecto.
- «Function 0x836B1CE0 is 1383452 bytes, exceeds max_file_size_bytes» (ya conocido).

Cambios de esta revisión:

- Se quita el artefacto `default-xex`: el job `input` solo comprueba el archivo, y el job `apk` lo vuelve a descargar con
  el mismo secreto y las mismas comprobaciones.
- El límite del paso de codegen sube de 30 a 45 min (1221 s no cabía en los 25 min anteriores).

Pendiente: portar `abi_helpers.cpp` a `android_v010` (o declarar esas 15 direcciones en `overrides_v010.toml`), para que el
codegen deje de devolver 3.

## Arreglo del código 3 (después de la sexta ejecución)

`overrides_v010.toml` declara las 18 entradas del segundo bloque de helpers (`0x83250E68`..`0x83250EAC`, de restgpr_14 a
restgpr_31) como funciones de 4 bytes. Las 15 que el codegen no resolvía (`0x83250E74`..`0x83250EAC`) quedan cubiertas.
La posición sale de la imagen: el bloque empieza en `0x83250E20` y las 18 entradas de restgpr encajan con los destinos
sin resolver. No he podido ejecutarlo.

Pendiente, en este orden:

1. Confirmar que el codegen termina con código 0. Si no, el log dirá qué queda.
2. Ver en el paso de codegen cómo se nombraron las funciones (la línea «grep» al final del paso). Si aparecen como
   `__restgprlr_N_b`, el `abi_helpers.cpp` de v0.12 se puede portar tal cual; si aparecen como `sub_83250E..`, hay que
   engancharlas por dirección.
3. Sin el `abi_helpers.cpp`, las funciones de 4 bytes ejecutan el comportamiento que genera el codegen, y el juego
   puede fallar al salir de una función con varios registros guardados.

## Ejecución del 7 de diciembre: las 18 entradas de restgpr hacen que el codegen no termine

Con `0x83250E68`..`0x83250EAC` declaradas como `{ size = 4 }`, el codegen llegó a la fase `Validate` y se quedó ahí hasta
el límite de 45 min (el paso se cancela; sin la declaración, la ejecución anterior terminó en unos 21 min). Por eso se
quitan: `overrides_v010.toml` vuelve a la versión original.

Consecuencia: el codegen vuelve a devolver código 3 por los 15 destinos sin resolver (`0x83250E74`..`0x83250EAC`). Ese
problema sigue abierto y no se arregla declarando esas funciones de 4 bytes.

Caché: el guardado de `.ccache-game` avisa «Path Validation Error» porque el juego nunca llegó a compilarse. No es un error
del build.

Lo que hace que cada build dure lo mismo es el codegen: se repite entero en cada ejecución. Opciones, pendientes de decisión:

1. Cachear la salida del codegen (`generated/v010`) con clave basada en el SHA-1 del XEX, el manifiesto, los `.toml` de
   análisis, los scripts de parche y la versión del host. Ahorra unos 21 min en cada build sin cambios. Problema: el código
   generado está prohibido como artefacto en las notas del proyecto, y un caché de Actions lo guarda igual.
2. Generar el código en el PC del usuario y no en CI. Requiere que el paso siga siendo reproducible y el resultado no vuelva
   al repo.

## Caché del código generado (decisión del usuario, 7 de diciembre)

El codegen se guarda en caché (`ewj/generated/v010` y `ewj/generated/rexglue.cmake`). La clave cubre todo lo que
determina su salida: versión de ReXGlue, `CODEGEN_CACHE_REV`, SHA-1 del XEX, y los hashes del manifiesto, `overrides_v010.toml`,
`missing_funcs.toml`, `switch_tables.toml`, `veneer_funcs.toml`, `thunk_funcs.toml`, `tailcall_funcs.toml`,
`tools/patch_setjmp.cmake` y `tools/ci/split_register.py`. Si nada de eso cambia, el paso «Translate the game» no se ejecuta.

- El codegen con código 3 y «Codegen summary: N written» se trata como aviso (`::warning::`) y continúa. Las funciones sin
  resolver siguen ahí; si importan, aparecerán al compilar o enlazar. Sin esto, el caché nunca se guardaría.
- Cada 21 min se ahorran cuando nada cambia. Para forzar una nueva traducción, sube `CODEGEN_CACHE_REV`.
- El CMake de `android_v010` incluye `rexglue.cmake` desde `generated/v010/` o desde `generated/`, según cuál exista.
- El código generado queda en el caché del repo, como se decidió. No se sube como artefacto.

## Corrección del diagnóstico: el código 3 venía de split_register.py, no del codegen

Log de la séptima ejecución (`logs_129051041051`): el codegen terminó bien (`Codegen summary: 477 written`,
`Done in 1221.0s`). El fallo llegó después, en `tools/ci/split_register.py`:

    split_register: expected one *_RegisterFunctions function in .../generated/v010/default/earthworm_jim_hd_register.cpp, found 0

Por tanto, las 15 funciones sin resolver (`0x83250E74`..`0x83250EAC`) **no eran la causa del código 3**. Esa atribución
fue un error mío. Esas funciones siguen sin resolver, pero el codegen no se detiene por ellas.

Causa: el script esperaba la firma `void X_RegisterFunctions(rex::kernel::IFunctionRegistrar* registrar) {` de la plantilla
de v0.12. El archivo que genera v0.10 tiene otra firma, y no está en el repo. Cambios en `tools/ci/split_register.py`:

- Acepta cualquier `void *_RegisterFunctions(<un parámetro>) {`, con cualquier nombre de tipo y de parámetro. El cuerpo
  sigue validándose: solo puede tener llamadas `SetFunction` sobre ese parámetro.
- Si no encuentra la función, imprime las líneas que mencionan `RegisterFunctions`. El próximo log mostrará la firma real.
- Probado con cuatro variantes sintéticas (la de v0.12, nombre de tipo distinto, espacios distintos y un caso sin
  coincidencia). Los trozos conservan las 5.000 llamadas y compilan con `g++ -fsyntax-only`. Reejecutarlo no hace nada.

No se ha probado contra el archivo real de v0.10, que no está en el sandbox.

## Octava ejecución (7 de diciembre): el codegen de CMake, no el nuestro

- Caché del codegen: guardada (`codegen-v010-...`). Nuestro codegen tardó **1878 s (31 min)**.
- El fallo ocurre en el build de CMake. `rexglue_setup_target(earthworm_jim_hd GPU_PLUGINS xenos)` añade un paso propio de
  codegen (`codegen.build.stamp`) que ejecuta `rexglue codegen earthworm_jim_hd_manifest.toml` dentro de
  `ewj/android_v010/`. Ese manifiesto no existe en el zip; en el repo sí hay un archivo de configuración antiguo con ese
  nombre, que el codegen rechaza: «is not a manifest: no [project] section».
- Si ese paso se arregla sin más, CMake volvería a traducir el juego en cada build (20-30 min), y la caché de arriba no
  serviría. Hay que impedir que el build llame al codegen, o que use la salida de nuestro paso.
- Diagnóstico añadido: antes de compilar, el workflow imprime las líneas del glue del SDK (`sdk-android/lib/cmake/rexglue`)
  que mencionan `codegen` o `manifest`, y si existe `ewj/android_v010/earthworm_jim_hd_manifest.toml`.

## Novena ejecución (7 de diciembre, tarde): la caché del codegen acierta; el build de CMake sigue llamando al codegen

- **Caché del código generado: acierta** (`Cache hit ... restored successfully`). La traducción ya no se repite.
- Falla el paso `libmain.so` con código 126: CMake intenta ejecutar `$PWD` (un directorio) como `rexglue`. Causa: el paso
  «Host ReXGlue» tenía `if: cache-hit != 'true'`, así que con la caché del codegen no se descargaba el binario. Corregido:
  el host se descarga siempre.
- La regla del codegen de CMake no está en el SDK instalado (`sdk-android/lib/cmake/rexglue` solo tiene targets). Está en el
  `rexglue.cmake` que genera el propio codegen (`ewj/generated/rexglue.cmake`), que `CMakeLists.txt` incluye. Por eso CMake
  vuelve a traducir el juego en cada build aunque la caché acierte. Diagnóstico añadido: imprime solo las líneas de reglas
  (`COMMAND`, `DEPENDS`, `OUTPUT`), no código del juego.

## Décima ejecución (7 de diciembre): la regla del codegen de CMake choca con nuestro diseño

Del log de la novena ejecución: el `rexglue.cmake` generado define `rexglue_setup_target` y añade el target
`earthworm_jim_hd_codegen`, que ejecuta `rex::rexglue codegen ${CMAKE_CURRENT_SOURCE_DIR}/earthworm_jim_hd_manifest.toml`
con salida en `android_v010/generated/v010/default/codegen.build.stamp`. Esa regla se usa como dependencia del target del
juego, así que CMake vuelve a traducir el juego en cada build, aunque la caché del codegen acierte. Además espera el
manifiesto y la salida dentro de `android_v010/`, no en `ewj/`.

Diagnóstico añadido: imprime el cuerpo de `rexglue_setup_target` (solo código CMake del glue) y las líneas de los targets
y librerías que crea. Con eso se puede sustituir por un target propio que compile el código traducido y use la caché.

## Undécima corrección (7 de diciembre): el build de `android_v010` ya no llama al codegen

Causa (log de la décima ejecución): `rexglue_setup_target()` del glue añade la regla `codegen.build.stamp` con
`${CMAKE_CURRENT_SOURCE_DIR}`, es decir `ewj/android_v010/`. Ahí no están el manifiesto ni la salida, así que cada build
volvía a traducir el juego (20-30 min) aunque la caché acertara, y el paso fallaba.

Cambio en `ewj/android_v010/CMakeLists.txt`:

- Ya no se llama a `rexglue_setup_target()`. El objeto `earthworm_jim_hd_recomp` se crea con las fuentes de
  `generated/v010/default/sources.cmake` (o `REXGLUE_ENTRYPOINT_GENERATED_SOURCES` si ya viene definido), con los mismos
  ajustes que hacía la macro (`rexglue_apply_target_settings`, `rexglue_apply_recomp_settings` con el PCH).
- `rexglue_configure_target(earthworm_jim_hd GPU_PLUGINS xenos)` se mantiene, así que el punto de entrada SDL y el plugin
  Xenos siguen igual.
- Si no hay fuentes generadas, CMake falla con un mensaje claro en vez de intentar traducir.

Comprobado: nada. No hay SDK, NDK ni `default.xex` en el sandbox. Hay que mirar en CI:

- Que `generated/v010/default/sources.cmake` existe y define `GENERATED_SOURCES`. Si no, el build para con el mensaje de error
  y el siguiente paso es ajustar la ruta a lo que escriba el codegen de v0.10.
- Que el glue de v0.10 define `rexglue_apply_target_settings`, `rexglue_apply_recomp_settings` y `rexglue_configure_target`
  (el log de la décima ejecución muestra las dos últimas y `rexglue_setup_target` llamando a las tres).
- Que el `.so` resultante exporta `SDL_main` (ya lo comprueba el workflow).

Si el codegen de CI produjo código, la caché (`codegen-v010-…`) se reutiliza y el build de CMake solo compila.

## Duodécima corrección (7 de diciembre): el plugin Xenos no estaba en el APK

Log del juego (`rayman.log`, el archivo de log del runtime): `GPU plugin 'xenos' not found at …base.apk!/lib/arm64-v8a/librexgpu-xenos.so`.
Tras eso, `SDL_main` vuelve en unos 8 ms. Es la causa del «se abre y se cierra» al pulsar Jugar, no un crash.

Causa: `rexglue_configure_target(... GPU_PLUGINS xenos)` no dejó `librexgpu-xenos.so` en el APK. El paso que copia `lib*.so` del
SDK no lo encontró, porque el SDK no lo instala en `sdk-android/lib`.

Cambios en `.github/workflows/android.yml`:

- Tras `cmake --install sdk-build`, busca `*rexgpu*xenos*.so` en `sdk-build` y `sdk-android`, lo copia a
  `sdk-android/lib/librexgpu-xenos.so` y falla con la lista de `.so` si no aparece.
- `SDK_CACHE_REV` pasa a `sdl-standalone-2`, para no reutilizar un SDK en caché sin el plugin.
- Antes de Gradle, comprueba que `jniLibs/arm64-v8a/librexgpu-xenos.so` existe.

Pendiente de comprobar en CI: el nombre y la ruta reales del plugin en el build de Android. Si la búsqueda no lo encuentra,
el paso muestra la lista de `.so` y esa lista dice dónde está o si el SDK no lo compila para Android.

Resultado de la ejecución siguiente (7 de diciembre, 11:27): el SDK compila y el plugin ya está en
`sdk-android/lib/librexgpu-xenos.so` tras `cmake --install`. El paso falló solo porque `cp` copiaba el archivo sobre
sí mismo («are the same file»). Ahora copia solo si la ruta es distinta (`-ef`).
Pendiente: confirmar que la siguiente ejecución llega al APK con el plugin dentro.

## Decimotercera corrección (7 de diciembre): el plugin está en el APK, pero el runtime no lo encuentra

El APK instalado (captura del 11:50) trae `lib/arm64-v8a/librexgpu-xenos.so` (48 MB). El empaquetado funciona. El runtime busca
el plugin en `base.apk!/lib/arm64-v8a/`, una ruta dentro del APK. Las librerías empaquetadas sin extraer no son archivos normales
en esa ruta. `libmain.so` y `librexruntime.so` cargan porque Android los abre con su cargador.

Cambio en `android/app/build.gradle.kts`: `packaging { jniLibs { useLegacyPackaging = true } }`, para extraer las librerías nativas a
la carpeta de la app como archivos reales.

Pendiente de comprobar: que el plugin se encuentre al pulsar Jugar. Hipótesis, no verificada en el dispositivo.

## Mali sin vertexPipelineStoresAndAtomics (parche 0008 del SDK, 7 de diciembre)

Log del Poco X8 Pro Max (`raman.log`): «Vulkan device 'Mali-G925-Immortalis MC11' doesn't support
vertexPipelineStoresAndAtomics» → «Unable to create graphics provider» → «Graphics presentation setup failed: C0000001».
El juego abortaba al pulsar Jugar, antes de dibujar nada.

Fix: `ewj/android_v010/sdk-patches/0008-…patch` (sobre v0.10.0, después de los 7 de Rayman). Solo cambia código
dentro de `#if REX_PLATFORM_ANDROID`; escritorio no cambia:
- `src/ui/vulkan/vulkan_device.cpp`: en Android no descarta la GPU por falta de la feature.
- `src/graphics/vulkan/command_processor.cpp`: no falla la inicialización por esa feature, y los draws con
  memexport desde el vertex shader se saltan en vez de fallar.
- `src/ui/vulkan/vulkan_device.cpp` (cvar `vulkan_require_fill_mode_non_solid`): en Android vale `false` por defecto.
  Es el siguiente chequeo que falla en el Mali-G925 (lo vimos en el port de Sonic 4, log del 30 de noviembre).

Referencias: el port de Sonic 4 en este mismo Poco (sdk/ de su repo, fork de ReXGlue v0.10.0, que ya corre con
esta GPU), pinyon-shift issue #718 (Mali-G710, mismo enfoque), Liberty360 (Mali-G710) y LASRecompAndroid #22.

Verificado: el parche aplica con `git am` tras los 7 de Rayman sobre el tag v0.10.0. NO compilado (faltan
submódulos fmt, Vulkan headers y glslang en el sandbox). Pendiente: probar en el Poco.
Posible siguiente fallo en Mali: texturas BC1–BC5 (Mali no las soporta); Liberty360 y NFSMW las convierten en CPU.

## Diagnóstico: memexport de vértices omitido en Mali (parche 0009, sin compilar)

Los logs de `files.zip` muestran que tras arrancar la GPU (con el parche 0008) el hilo del juego entra en un bucle de
«Unhandled guest access violation: read of guest 0x000000FC», una lectura de puntero nulo. Hipótesis: el juego depende
de datos que solo escribe el memexport de vértices, que en Mali se omite.

`0009-Android-log-skipped-vertex-memexport-draws.patch` registra los primeros 16 draws omitidos. Pendiente: compilar,
ejecutar y comprobar si esos avisos aparecen justo antes de los `0xFC`. Si es así, el arreglo de fondo es emular el
memexport de vértices en un pase de fragment shader (`fragmentStoresAndAtomics` sí está disponible en este Mali).

## Revisión del 8 de diciembre: memexport de vértices en Mali (sin compilar)

Verificado contra un clon limpio de ReXGlue v0.10.0:

- Los 10 parches de `ewj/android_v010/sdk-patches/` aplican en orden con `git am` (el mismo glob que usa el workflow).
- La hipótesis del parche 0008 se confirma en el código: `IsMemoryExportSupported()`
  (`include/rex/graphics/pipeline/shader/spirv_translator.h:668`) devuelve falso para vértices sin
  `vertexPipelineStoresAndAtomics`, así que el traductor descarta el memexport de vértice.
- El SDK ya tiene la ruta que lo resuelve, pero **no está conectada**:
  - `Shader::HostVertexShaderType::kMemExportCompute` (`include/rex/graphics/pipeline/shader/shader.h:655`) y su
    traducción a compute (`spirv_translator.cpp`, alrededor de las líneas 1926-1960, constante
    `kSystemConstantComputeMemExportVertexCount`, flags `kSysFlag_ComputeMemExport*`).
  - Nadie asigna `kMemExportCompute`: `primitive_processor.cpp` solo elige `kVertex`, los dominios de tesela y
    las dos variantes de strip. `IssueDraw` (`src/graphics/vulkan/command_processor.cpp`, alrededor de la línea 3635)
    no despacha ningún compute para memexport de vértice.
- Por eso el skip del 0008 es un parche de síntoma: el juego escribe datos por memexport de vértice y Mali no los recibe.

Arreglo de fondo (pendiente de implementar, no compilado):

1. `primitive_processor.cpp`: elegir `kMemExportCompute` cuando la VS escribe memexport y el dispositivo no tiene
   `vertexPipelineStoresAndAtomics`.
2. Pipeline cache: crear el módulo compute de la VS (a verificar: que el camino de creación de pipelines de Vulkan
   acepte esa variante en v0.10).
3. `IssueDraw`: `vkCmdDispatch` del paso de memexport con `compute_memexport_vertex_count` y la barrera hacia los
   accesos del host.
4. El skip del 0008 deja de aplicarse a ese caso; el 0009 queda como diagnóstico.

Textura BC (Mali no expone BC en general): el SDK no depende de `textureCompressionBC`. Si el formato no tiene filtrado
lineal, carga DXT1 a RGBA8 (`src/graphics/vulkan/texture_cache.cpp`, alrededor de la línea 2466). Cubierto en
principio para DXT1; DXT2/3 y DXT4/5 usan el mismo patrón, pero no lo he comprobado uno a uno.

Qué falta para confirmar la causa: el log del Poco (`files.zip`) no estaba en el zip. Con el 0009 y el 0010 instalados,
la prueba es ver «Vertex memexport draw skipped» justo antes de la lectura de guest 0x000000FC. Si aparece, la
hipótesis queda confirmada y se implementa el arreglo de fondo; si no aparece, la causa está en otro sitio.

## Análisis de los logs del Poco (files.zip, 8 de diciembre)

Contenido: `rayman.18.log`, `rayman.19.log`, `rayman.20.log`, unos 5 MB cada uno, solo de la cola de la sesión. El nombre
`rayman.N.log` es el valor por defecto del SDK en Android (`src/ui/windowed_app_main_sdl.cpp`), no indica otro juego.

Lo que muestran:

- Un solo hilo (`t24586`, `thread 0xF8000028`) repite «Unhandled guest access violation: read of guest 0x000000FC»
  unas 101.000 veces. En el mismo hilo, el log de `core` apunta siempre al mismo punto: `__imp__sub_82DA84B0+0x180`.
- El contador de fallos llega a #873000 al final de los archivos (17:42:42). El ritmo es de unos 13.500 fallos por
  segundo, sin progreso visible: el hilo se queda girando en la misma instrucción. El fallo no se resuelve, así que la
  instrucción se vuelve a ejecutar y vuelve a fallar.
- **El principio de la sesión no está en el zip.** El primer fallo de estos archivos ya es el #773000. Los fallos anteriores
  están en otros archivos rotados. Las líneas de «Vertex memexport draw skipped» (0009) y las de arranque (0008) no aparecen
  aquí, pero tampoco se esperan en la cola, así que no sirven para descartar la hipótesis del memexport.

Por qué se perdió el inicio: `src/system/xmemory.cpp` escribía una línea de error por cada fallo sin límite. El
`mmio_handler` ya limitaba su línea a una de cada 1000, pero esta no. Esa avalancha rota los archivos de log.

Cambio en esta revisión: **parche 0011** (`sdk-patches/0011-Android-rate-limit-unhandled-guest-access-violation-log.patch`).
Solo en Android: las 64 primeras líneas y después una cada 4096, con el contador `(#N)`. Verificado: la serie completa
de 11 parches aplica con `git am` sobre v0.10.0, y `xmemory.cpp` compila con `-fsyntax-only` tanto en host como con
`REX_PLATFORM_ANDROID=1` (fmt, spdlog y simde a las revisiones fijadas por el SDK). Cambiar `sdk-patches/**` invalida la
caché del SDK, así que la siguiente ejecución recompila el SDK (unos 5 minutos).

Pendiente, en este orden:

1. Los logs completos de esa sesión: todos los `rayman.*.log`, sobre todo el que contiene el primer «Unhandled» y cualquier
   línea `[warn]` anterior (ahí estarían las de 0008 y 0009).
2. `last-fault.txt` de la carpeta de la app (lo escribe el 0010 en `REX_APP_FOLDER`), que da el nombre y el desplazamiento.
3. Con el log que no se pierda: si las primeras líneas dicen «Vertex memexport draw skipped» justo antes del primer fallo,
   el memexport de vértice es la causa y se implementa el camino de compute (`kMemExportCompute`) descrito arriba. Si no,
   hay que identificar qué escribe la estructura de la que se lee 0xFC en `sub_82DA84B0`.

Mejora pendiente (no hecha): que un fallo no resuelto pare el juego con un mensaje claro, en vez de reintentar sin fin.
Con eso el juego no se quedaría girando en silencio.

## Análisis del binario sin stripear y del código generado (8 de diciembre)

Entradas: `libmain.so` (arm64, con símbolos, build del 8 de diciembre, 00:19) y `ewj-generated-v010.zip`
(codegen v0.10 de ese mismo build). Comprobado que el código generado y el binario corresponden.

**Instrucción que falla.** En el binario, `__imp__sub_82DA84B0+0x180` es `ldr w10, [x20, w10, uxtw]`, con la dirección
`[x19+0xe0] + 0x24`. El registro en `[x19+0xe0]` es `r28` (`PPCContext`, offset 0xE0 = 224 = 32 + 8·24, r28), y en el
código generado es `lwz r11,36(r28)`, que está justo después del prólogo. Como `membase` es 0x1_00000000, el fallo en
host `0x1_000000FC` significa `r28 = 0xD8` (216). Es decir: la función recibe `this` = 0xD8.

**De dónde sale 0xD8.** `sub_82DA84B0` recibe ese `r4` de `sub_82D95EC0`, que lo pasa sin tocarlo al veneer
`sub_827A7E20` (único `bl` a ese veneer). `sub_82D95EC0` lo recibe de `sub_82D96098` (`mr r4,r30`, donde `r30` es el
`r3` de entrada). `sub_82D96098` reserva 216 bytes (`li r3,216`; la reserva devuelve 0 → no se llama al constructor) y
después llama a `sub_8274ABF0` (thunk a `sub_82D95EC0`). Así que el `this` de `sub_82D96098` vale 0xD8 en el caso que falla.

**Quién llama a `sub_82D96098`.** Los dos únicos `bl` directos al veneer `sub_8279A6B0` son `main` (`sub_82BEEA48+0xA4`)
y `sub_82D80FE0`. Los dos pasan `r3 = r1+80`, una dirección de pila, no 0xD8. Por tanto la llamada que falla es
**indirecta** (puntero a función o tabla de vtable) y no se puede seguir solo con el código generado: el sitio está en
datos del XEX, que no tenemos. El veneer de la copia `.embsec` (`sub_837AF430`) tampoco tiene `bl` en el código generado.

**Lo que ya hay en el build.** `ewj/android_v010/android_v010_glue.cpp` ya tiene hooks de diagnóstico para esta cadena:
- `sub_82DA84B0`: registra las 16 primeras llamadas (lr, r3, r4) y la pila cuando `r4 < 0x10000`, y **salta la llamada**
  si `r4 < 0x10000` (guard de compatibilidad, para que el juego no gire; debe quitarse al corregir la causa). Eso deja el
  objeto a medio construir, así que puede aparecer otro fallo más adelante.
- `sub_82D95EC0`: registra las 16 primeras llamadas.
- `sub_82D96098`: registra las 16 primeras y cada llamada con `r3 < 0x10000` (con pila).
Todo va a `bogus-calls.txt` en `REX_APP_FOLDER`, que no llegó en esta subida.

**Herramienta.** `tools/ci/guest_lr_lookup.py <directorio generado> <direcciones...>` convierte cada `lr` en la función guest
que lo contiene (`sub_XXXXXXXX+0xN`). Probada con la llamada desde `main` (`0x82BEEAEC` → `sub_82BEEA48+0xA4`).

**Lo que falta para cerrar la causa, en orden:**

1. `bogus-calls.txt` del teléfono. Su campo `lr` es la dirección de retorno de quien llama a `sub_82D96098`. Con la
   herramienta se obtiene la función, y se repite con su caller hasta llegar a la estructura cuyo `this` vale 0xD8.
2. Las líneas `stack: ...` de ese archivo, que dan la cadena completa de retornos.
3. `last-fault.txt`, para confirmar que el fallo sigue siendo `sub_82DA84B0+0x180` con el build nuevo.

Sobre la hipótesis del memexport: esto es un `this` nulo más un desplazamiento (0 + 216), que es lo que dejaría un
puntero que nunca se inicializó. Encaja con el memexport de vértice omitido, pero también con cualquier otra causa.
Sin el caller no se puede decidir.

## Análisis de default.xex (8 de diciembre): el camino de 0xD8 no sale de la imagen

Entrada: `defaul3t.xex` (26.726.400 bytes, CRC32 `D6366187`, la versión soportada). Es XEX2 con cifrado AES y compresión
básica; con la clave de devkit (16 bytes a cero, como en el loader del SDK, `src/system/xex_module.cpp`) la imagen
descifrada tiene cabecera PE y coincide con el código generado (`sub_82DA84B0` y `sub_82D96098` empiezan por `mflr r12`).
El descifrado se hizo fuera del repo; la imagen descifrada no se guarda aquí, es material del juego.

Hallazgos del rastreo sobre la imagen completa:

- **Llamadores directos.** `sub_82DA84B0` solo lo llama `sub_82D95EC0` (vía el veneer `sub_827A7E20`). `sub_82D95EC0` solo
  lo llama `sub_82D96098` (vía el thunk `sub_8274ABF0`). `sub_82D96098` lo llaman `sub_82BEEA48` (`main`) y
  `sub_82D80FE0`, vía el veneer `sub_8279A6B0`. Los dos pasan `r3 = r1+80` (dirección de pila), así que el `this` que llega
  a `sub_82D96098` es un puntero de pila, no 0xD8. Ninguno de los tres sitios de llamada vuelve a escribir `r3` después.
- **Llamadas indirectas.** Ninguna referencia absoluta en datos apunta a `sub_82D96098`, `sub_82D95EC0`, `sub_82DA84B0`,
  `sub_82D80FE0` ni `sub_82BEEA48`; la única coincidencia es la tabla `.pdata`. Tampoco hay ningún `lis`/`addi` (ni
  `addis`/`ori`) que construya esas direcciones, salvo los veneers de la primera tabla.
- **Copia `.embsec`.** Los veneers de la segunda tabla (`0x8375F970`, `0x837BCBA0`, `0x837AF430`, `0x82780940`,
  `0x837956C0`) no tienen ningún `bl` ni referencia en datos: nunca se llaman.
- **Rastreo hacia atrás** desde `sub_82DA84B0`: 5 niveles de llamadores, hasta `sub_82BF1D20`, que no tiene llamador en la
  imagen (entrada del arranque).
- **Dentro de `sub_82DA84B0`** `r28` solo se escribe al entrar (`mr r28,r4`). El `lwz r11,36(r28)` que falla va justo después
  de `bl sub_827C2200`, un veneer a `sub_82DA8760`, que no toca `r28`.

Conclusión: en la imagen que tenemos, ningún camino hace que `r4` valga 0xD8 al entrar en `sub_82DA84B0`. Las opciones son:

1. El `r1` de esa ejecución no es el de `main`: haría falta `r1 = 0x88` para que `r1+80 = 0xD8`, lo cual no es plausible.
2. Los logs de Dec 7 (y el fallo de 0xFC) vienen de un build distinto del `libmain.so` de hoy. Hay que comprobarlo.
3. Un camino que el rastreo estático no ve: cambio de contexto o `longjmp` que deje `r28` con un valor ajeno.

El 0xD8 que figuraba en la sección anterior era una suposición (que venía de `sub_82D96098`), no un hecho: la imagen no lo
demuestra. Lo que sí resuelve la duda es el hook de `sub_82D96098` en `android_v010_glue.cpp`, que registra `r3` y el `lr`
de sus primeras 16 llamadas y de las que tienen `r3` pequeño, junto con la pila. Esos datos están en `bogus-calls.txt`
(pendientes, ver la sección anterior).

## Botón «Exportar diagnóstico» en el lanzador (8 de diciembre, sin compilar)

- `DiagnosticExport.kt` copia `last-fault.txt` y `bogus-calls.txt` de `files/ewj/` a `Descargas/EWJ-diagnostics/`
  con `MediaStore.Downloads` (sin permisos desde API 29, que es el `minSdk`). No añade dependencias ni toca el manifiesto.
- El botón está en `LauncherActivity`: se activa solo cuando hay algún archivo de diagnóstico y muestra el resultado en un Toast.
- Para leerlos: instalar el APK, jugar hasta el fallo, volver al lanzador y pulsar «Exportar diagnóstico». Los archivos
  quedan en Descargas. Ojo: el juego borra estos archivos al arrancar de nuevo, así que exportar antes de volver a jugar.
- Sin compilar: no hay Android SDK ni kotlinc en el entorno. Lo verifica la siguiente build de CI.

## Ejecución de CI del 8 de diciembre (logs_129657924565): botón de diagnóstico

- El `libmain.so` compila (203 MB, con `librexgpu-xenos.so` y `librexruntime.so`). El codegen y el SDK vienen de caché.
- Falla el APK en `compileReleaseKotlin`: `Unresolved reference 'DiagnosticExport'` en `LauncherActivity.kt`. La causa
  fue un fallo mío en la sesión: el `DiagnosticExport.kt` no se creó (un `grep` previo falló y el `&&` cortó la orden).
  Está creado ahora y dentro del zip. El otro error (`show`) era consecuencia de ese mismo símbolo.
- Para no repetirlo: comprobar en el zip que todos los archivos nuevos están antes de dar un cambio por hecho.

## Lanzador sin scroll (8 de diciembre)
El contenido del lanzador (estado con el diagnóstico, barra, Importar, Jugar, Exportar) no cabía en horizontal y los
botones de abajo quedaban fuera de la pantalla. Ahora el `LinearLayout` va dentro de un `ScrollView` con
`isFillViewport`: sigue centrado si cabe y se desliza si no. Sin compilar.

## Causa de la corrupción de registros: helpers de guardado/restauración en v0.10 (8 de diciembre)

La segunda copia de los helpers de registros (`0x83250E20..0x83250EC0`) tiene 8.168 `bl` y 9.680 `b` que entran en ella.
El codegen de v0.10 parte el bloque en cada dirección de destino y da a cada trozo su propia función, que ejecuta solo
su instrucción y retorna. Consecuencias:

- Un `bl 0x83250E54` (guardar r27..r31) solo guarda r27: no guarda r28..r31 ni r12.
- Un `b 0x83250EA4` (restaurar desde r27) solo restaura r27 y devuelve con el `lr` y `r28..r31` sin restaurar.

Eso explica valores de registro que no corresponden a la llamada (por ejemplo `r30 = 0xD8`, que es la talla de 216 bytes
que el asignador tenía en `r3` en ese momento) y direcciones de retorno raras en los logs.

Arreglo: `ewj/android_v010/abi_helpers_v010.cpp` define hooks (`REX_HOOK_RAW`) en las 32 entradas usadas (N = 14..29):
cada uno ejecuta el helper completo desde su entrada, igual que `ewj/src/abi_helpers.cpp` en v0.12. Se añade a
`EWJ_V010_SOURCES`. Comprobado en host: ida y vuelta de guardar/restaurar con `sub_83250E54`/`sub_83250EA4` y con
`sub_83250E24`/`sub_83250E74` (los registros y `lr` vuelven con los valores guardados), y el archivo compila con
`-fsyntax-only` contra las cabeceras de v0.10. No se ha probado en el dispositivo ni con CI.

`overrides_v010.toml` no se cambió: sus entradas de 4 bytes siguen dando nombre a las funciones, y los hooks las
reemplazan. Cambiarlo invalidaría la caché del codegen (unos 21 minutos).

Qué se espera: menos corrupción de registros en todo el juego, no solo en la asignación de la que venía el 0xD8. Si el
fallo de 0xFC desaparece, el origen era este; si no, `bogus-calls.txt` sigue siendo el siguiente dato.

## Juego completo en el build y el lanzador (sin opción de prueba)

- **Causa:** el cvar `license_mask` de ReXGlue v0.10 vale 0 por defecto, y el juego lo lee como licencia de prueba
  (bit 0 = comprado). El port de PC v2.0 ya lo fijaba en `ApplyPortDefaults`, pero el build de Android (v0.10) no
  compila `ewj/src/settings.cpp`, así que no lo tenía.
- **Build:** `ewj/android_v010/main_android_v010.cpp` fuerza `license_mask = 1` en `OnPostInitLogging` (`ForceFlag`).
  Se fuerza y no se pone solo por defecto porque ya no hay ajuste que lo cambie, y un valor guardado en
  `earthworm_jim_hd.toml` no debe poder devolver la prueba.
- **Lanzador Kotlin:** no tenía ninguna opción de prueba. Ahora muestra «Juego completo» bajo el título.
- **Código muerto:** `ewj/src/launcher.cpp` (la fila «Edición: Juego completo / Prueba» de la v0.9) no está en el repo
  de PC ni lo compila ningún CMake. Se puede borrar sin efecto en el build.
- **Sin compilar.** La comprobación del cvar y de la lectura se hizo contra el código fuente de v0.10.0. Hay que
  confirmar en CI y en el dispositivo que el juego no pide la licencia de prueba.
