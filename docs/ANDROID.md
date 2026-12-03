# Earthworm Jim HD en Android: estado y plan

## Estado (leer primero)

Esto es una **base de trabajo sin probar**. Lo que hay:

| Parte | Estado |
| --- | --- |
| Encuadre 16:9 sin estirar (barras negras en pantallas ultrawide y de otras proporciones) | Escrito, sin compilar |
| Joystick analógico izquierdo (zona muerta y forma se aplican en el código nativo existente) | Escrito, sin compilar |
| Botones A, X, B y Start | Escrito, sin compilar |
| Modo edición: mover, tamaño (50 %-200 %) y opacidad (10 %-100 %), guardado en preferencias | Escrito, sin compilar |
| Puente táctil hacia el hook XInput (`ewj/src/input_remap.cpp`) | Escrito; la parte portable compila en el host |
| Workflow de GitHub Actions (`.github/workflows/android.yml`) | Escrito, **nunca ejecutado** |
| Runtime ReXGlue para Android (ventana Vulkan, sistema de archivos, hilos) | **Pendiente. Es el trabajo grande.** |
| Entrada del juego (`NativeBridge.start`) | **Pendiente**: devuelve `false` y registra un aviso |

No he podido compilar nada aquí: no tengo acceso a red ni al SDK de Android, y el
código de ReXGlue no está en este repositorio. Hay que probar cada parte antes de
darla por buena.

## Base elegida: NFS Carbon Android / NFSMW Android Evolved

Después de revisar otros ports, la base más útil es la de **NFS Carbon Android**
(https://github.com/codepdbh/NFS-CARBON-360-ANDROID-RECOMP), que usa el mismo SDK
ReXGlue (0.10.0) que este proyecto y viene de **NFSMW Android Evolved**
(https://github.com/codepdbh/nfsmw-android). Ya resuelve lo difícil:

- ReXGlue corriendo en Android (SDL3, lifecycle, ventana Vulkan).
- Controles táctiles con editor (mover, tamaño, ocultar, opacidad) y gamepads
  Bluetooth/USB como jugador 1.
- Importación de la copia del juego desde la app (carpeta o copia interna).
- Compatibilidad Mali con cuatro descriptor sets, y reportes de logs para pruebas.
- Build reproducible con NDK y `build_android.ps1` / `.sh`.

Limitaciones que hay que tener en cuenta:

- **El renderer nativo es específico de cada juego.** NFSMW y Carbon adaptan el
  renderer de Most Wanted. Para Earthworm Jim no existe; la opción realista es el
  backend **Xenos** (el emulador de GPU de ReXGlue), que es más compatible pero
  mucho más lento. Hay que medir si da una velocidad jugable en el Poco X8 Pro Max.
- Su proyecto de Carbon está marcado como prototipo y el de NFSMW indica pocas
  actualizaciones. Es código GPL-3.0: cualquier fork debe seguir GPL-3.0.
- **Licencia:** este repositorio no tiene LICENSE propio en la raíz; hay que
  decidir la licencia antes de mezclar código GPL-3.0.

El importador de ZIP ya escrito (`GameImporter.java` + `LauncherActivity.kt`) se
puede portar a esa base sin cambios de lógica.

## Dispositivo de prueba: Poco X8 Pro Max

MediaTek Dimensity 9500s, GPU Immortalis-G925 (Mali de Valhall), Android 16,
pantalla 1280x2772 (19.5:9). Es una GPU Mali moderna; hay que confirmar Vulkan 1.3
y las extensiones de descriptor indexing con el diagnóstico de la app.

## Por qué el runtime es el riesgo principal

El juego se recompila a C++ nativo y ReXGlue aporta el runtime (GPU, audio,
sistema de archivos, entrada). El SDK publicado se prueba en Windows y Linux. Hasta
donde sé, no hay un runtime oficial para Android, y no lo he podido verificar.
Portarlo implica, como mínimo:

1. Compilar `rexruntime` y el plugin de GPU `xenos` para `arm64-v8a` con el NDK.
2. Hacer que la presentación use una `ANativeWindow` recibida de Java (la
   `Surface` del `SurfaceView`) en lugar de crear una ventana propia.
3. Sustituir las rutas de Windows y los `.bat` por rutas de la app.
4. Comprobar que `launcher.cpp`, `updater.cpp`, `stfs.cpp` y `toast.cpp` no
   dependen de Win32 ni de ImGui fuera del launcher. El launcher ya queda fuera del
   build de Android en `CMakeLists.txt`, pero el resto no está auditado.

## Mali y Vulkan

ReXGlue usa Vulkan. Eso determina qué GPU Mali sirve:

- **Sirven**: Mali-G52 y posteriores (Valhall, Immortalis). Vulkan 1.1 o superior.
- **No sirven**: Mali-T (Midgard) y muchos Mali-G51 o anteriores, porque no tienen
  Vulkan. La app lo comprueba al arrancar y muestra un aviso.

Probar en al menos un dispositivo Mali-G52 o G57 y en uno Mali-G710 o G77.

## Controles

- Joystick izquierdo: movimiento analógico. Se envía como `lx`, `ly` (XInput, +Y arriba).
- A, X: los dos botones que el juego usa seguro.
- B y Start: **por confirmar en partida**. Si el juego no los usa, quítalos de
  `LayoutStore.defaults()` en `TouchControls.kt`.
- No se incluyen LB, RB, LT, RT ni los stick derecho y el D-pad, porque el mapa de
  controles del juego se debe verificar antes de añadirlos.

Los valores pasan por el remapeo que ya existe (`ewj_map_*`), así que se pueden
reasignar desde el código nativo sin tocar la app.

## Pantalla y ultrawide

`AspectFrame` centra la superficie del juego en la mayor caja 16:9 posible. Los
controles táctiles cubren toda la pantalla, así que pueden colocarse en las barras
laterales. El juego no se estira en ninguna proporción.

## Disposición del repositorio

```
android/                       app Gradle (Kotlin)
  app/src/main/java/com/ewj/hd/
    MainActivity.kt            pantalla completa, encuadre, avisos de GPU
    AspectFrame.kt             caja 16:9 centrada
    TouchControls.kt           joystick, botones, modo edición y guardado
    EditorPanel.kt             panel del modo edición
    NativeBridge.kt            JNI (setPad, start)
  app/src/main/jniLibs/        .so generados por el workflow (no en git)
ewj/src/android/
  android_pad.{h,cpp}          estado táctil compartido (portable)
  android_jni.cpp              funciones JNI (solo __ANDROID__)
.github/workflows/android.yml  build en GitHub Actions
```

## Pasos siguientes

1. Hacer que `libearthworm_jim_hd.so` compile con el NDK. Hasta aquí, no hay
   ninguna prueba de compilación.
2. Implementar `Java_com_ewj_hd_NativeBridge_start`: recibir la `Surface`, crear la
   `ANativeWindow` y arrancar el bucle principal del juego en su hilo.
3. Decidir cómo llega el paquete al dispositivo. El juego no puede ir en el APK ni
   en el repositorio. Opciones: que el usuario copie los archivos extraídos a
   `files/game` (lo más simple para empezar), o un importador dentro de la app
   que lea su paquete con el mismo extractor STFS.
4. Probar en un Mali-G52 o superior y medir fotogramas y entrada.

## Legal

El paquete del juego sigue siendo tuyo y no se distribuye con el código. Si el
workflow se ejecuta en un repositorio público, las rutas de `EWJ_PACKAGE_URL` deben
ser privadas. Los APK generados contienen código traducido del juego; no los
publiques.
