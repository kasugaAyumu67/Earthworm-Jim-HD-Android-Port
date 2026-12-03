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
- `fiber_posix.cpp` pendiente: hay que decidir si el fallback Android usa hilos o se
  excluye y se implementa aparte. Probablemente se haga con un parche en
  `patches/` aplicado con `git apply`, para que quede versionado y no sea un `sed`.

## Cachés
- SDK de ReXGlue para Android: `actions/cache` con clave por versión de ReXGlue, NDK,
  API y hash del workflow. Solo se compila en un fallo de caché.
- Codegen del juego: clave por SHA-256 del paquete, versión de ReXGlue y hash de los
  archivos que cambian el codegen. Si el paquete no cambia, no se repite el extract ni el codegen.
- Pendiente: ccache para la compilación nativa del juego, y el caché de Gradle ya lo
  cubre `gradle/actions/setup-gradle`.
