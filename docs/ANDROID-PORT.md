# Port Android sobre ReXGlue v0.12 (base: repo v2.0)

Base: repo PC v2.0 (ReXGlue SDK v0.12). Ya corre en Linux con Vulkan y su
backend Xenos incluye VK_KHR_android_surface y REX_PLATFORM_ANDROID.

Estado:
- Copiados: app Kotlin (android/), sonda Mali (ewj/src/android/mali_probe.*), JNI y pad táctil.
- Pendiente: CMake para ANDROID (toolchain NDK r27c, ABI arm64-v8a, sin launcher),
  superficie ANativeWindow desde la Surface de Java, sustituir rutas Win32 por rutas de la app.
- No compilado todavía.
