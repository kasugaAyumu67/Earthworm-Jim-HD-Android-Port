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
