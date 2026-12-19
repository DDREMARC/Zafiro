# Z4firo

[**Descargar el APK**](https://github.com/DDREMARC/Zafiro/releases/latest/download/Z4firo.apk) · [Todas las versiones](https://github.com/DDREMARC/Zafiro/releases)

App Android nativa (Kotlin, Jetpack Compose, Material 3) de chat inspirada en Grok, impulsada por la **API oficial de Anthropic** (Messages API con streaming SSE).

## Novedades de la versión 1.1

- **Modo conversación (manos libres):** toca el botón de ondas o los auriculares de arriba. Zafiro escucha, responde, lo lee en voz alta y vuelve a escuchar solo.
- **Comandos de voz:** "salir" o "adiós" termina, "para" o "silencio" lo calla, "nuevo chat" empieza de cero y "busca en internet …" pregunta con búsqueda web.
- **Zafiro usa tu teléfono:** Claude puede pedirle a la app que prepare un WhatsApp o un SMS, ponga música, abra una app, ponga una alarma o un temporizador, cree un evento, abra el mapa, encienda la linterna y más. Los mensajes **nunca se envían solos**: la app se abre con el texto listo y tú pulsas enviar.
- **Asistente del teléfono en lugar de Gemini:** al mantener pulsado el botón de inicio (o el de encendido) se abre una ventana rápida de Zafiro que ya te está escuchando.
- **Interfaz nueva:** colores zafiro, un orbe animado que reacciona a tu voz, tarjetas de sugerencias, barra de escritura redondeada y un ícono de gema.
- **Conexión con Claude Code (MCP):** desde tu laptop, Claude Code puede pedirle acciones a Zafiro. Ver [mcp/zafiro-mcp](mcp/zafiro-mcp/README.md).

## Actualizar Zafiro desde la app

En **Ajustes > Actualizaciones > Buscar actualización**, Zafiro mira la última versión publicada en GitHub, descarga el APK y abre el instalador de Android, donde tú confirmas. La primera vez Android pide permitir a Zafiro "instalar apps de esta fuente".

Para que una versión se instale encima de la anterior, todas deben estar firmadas con **la misma clave**. Eso se prepara una sola vez:

1. En Termux, instala Java y crea la clave (te pedirá contraseñas; anótalas):
   ```bash
   pkg install openjdk-17
   keytool -genkeypair -v -keystore zafiro.jks -alias zafiro -keyalg RSA -keysize 2048 -validity 10000
   base64 -w 0 zafiro.jks > zafiro.jks.txt
   ```
2. En GitHub: repositorio > **Settings > Secrets and variables > Actions > New repository secret**. Crea cuatro secretos:
   - `ZAFIRO_KEYSTORE_BASE64`: todo el texto de `zafiro.jks.txt`.
   - `ZAFIRO_KEYSTORE_PASSWORD`: la contraseña del almacén.
   - `ZAFIRO_KEY_ALIAS`: `zafiro`.
   - `ZAFIRO_KEY_PASSWORD`: la contraseña de la clave (si no pusiste otra, la misma).
3. Guarda `zafiro.jks` y las contraseñas en un lugar seguro y **nunca** lo subas al repositorio. Si la pierdes, las versiones nuevas ya no se podrán instalar encima.
4. Publica una versión creando una etiqueta: `git tag v1.2.0 && git push origin v1.2.0`. El flujo **Release APK** toma la versión de la etiqueta, firma el APK con tu clave y lo publica. Si falta algún secreto, el flujo se detiene y dice cuál.

La primera vez que instales una versión firmada con tu clave, Android dirá "App no instalada" porque la versión vieja tenía otra firma: desinstala Zafiro **una sola vez** e instala la nueva. Desde ahí, las actualizaciones se instalan encima sin perder nada.

## Poner a Zafiro como asistente (en lugar de Gemini)

1. Abre Zafiro > menú (☰) > **Ajustes** > **Asistente del teléfono** y pulsa **Abrir ajustes de asistente**.
2. En la pantalla que se abre busca **Asistente digital** (o "App de asistente") y elige **Z4firo**.
   - En Xiaomi / Redmi (HyperOS o MIUI) suele estar en **Ajustes > Aplicaciones > Aplicaciones predeterminadas > Asistente digital**. Si no lo ves, busca "asistente" en el buscador de Ajustes.
3. Mantén pulsado el botón de inicio. Si usas gestos, en Xiaomi revisa **Ajustes > Ajustes adicionales > Atajos de gestos > Iniciar asistente** (ahí eliges si se abre manteniendo el botón de encendido o deslizando desde una esquina).

La primera vez te pedirá permiso de micrófono. También puedes mantener pulsado el ícono de la app y elegir **Hablar**.

## Características

- Chat en streaming con Claude. Modelo por defecto `claude-sonnet-5-5`, configurable en Ajustes.
- Historial de conversaciones guardado con Room: nuevo chat, renombrar y eliminar desde el cajón lateral.
- Adjuntos: imagen de la galería o de la cámara (base64), PDF (bloque `document`) y archivos de texto (en línea).
- Búsqueda web en vivo con la herramienta de servidor `web_search_20250305` (máx. 5 búsquedas), con interruptor en la barra inferior y chips de fuentes citadas.
- Voz: dictado con `SpeechRecognizer` (botón de micrófono), lectura en voz alta con `TextToSpeech` (por partes, sin leer markdown ni enlaces) y modo conversación.
- Acciones del teléfono con *tool use* de la API: la app define herramientas (`DeviceToolSpecs`) y las ejecuta con intents de Android (`AndroidDeviceActions`).
- Generación de imágenes con `/imagine <descripción>` o con el botón de imagen. Se muestra en línea y puedes guardarla.
- Botón de copiar en cada mensaje y botón de parar mientras responde.
- Tema oscuro por defecto. La personalidad (prompt del sistema) es editable.

## Requisitos

- Android Studio (o solo el SDK de línea de comandos).
- JDK 17.
- Android SDK con la plataforma 35 y build-tools.
- Variable de entorno `ANDROID_HOME` apuntando al SDK. No hace falta `local.properties`: el proyecto no lo necesita.
- Una API key de Anthropic (empieza por `sk-ant-`).

## Compilar

El wrapper de Gradle 8.10.2 ya está incluido, así que no hace falta instalar Gradle. La primera compilación descarga Gradle y las dependencias, por lo que necesita conexión.

Windows (desde la raíz del proyecto):

```bat
gradlew.bat assembleDebug
```

Linux / macOS:

```bash
chmod +x gradlew    # solo la primera vez
./gradlew assembleDebug
```

El APK de depuración queda en:

```
app/build/outputs/apk/debug/app-debug.apk
```

Para instalarlo en un dispositivo con depuración USB:

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Configuración de la API key

La app no contiene ninguna clave. Al instalarla:

1. Abre el menú (☰) y entra en **Ajustes**.
2. Pega tu API key de Anthropic. Se guarda cifrada en el dispositivo con `EncryptedSharedPreferences` (AES-256).
3. Opcional: cambia el ID del modelo y el prompt del sistema, y pulsa **Guardar**.

Si la clave no es válida, la app muestra un aviso en un snackbar. Lo mismo ocurre con el límite de peticiones (429) y con errores de red.

## Pruebas

```bash
./gradlew testDebugUnitTest
```

Las pruebas cubren los comandos de voz, el texto que se lee en voz alta, el armado de las llamadas a herramientas en el streaming, los enlaces `zafiro://` y las definiciones de las acciones. En cada pull request, GitHub Actions corre las pruebas, compila el APK y lo deja para descargar en la pestaña **Actions** (artefacto `Z4firo-apk`).

## Uso

- Escribe tu mensaje y pulsa enviar. Mientras responde, el botón cambia a parar.
- Clip: adjuntar imagen (galería o cámara), PDF o archivo de texto.
- Micrófono: dictar el mensaje. El texto se añade al borrador.
- Botón de ondas (con el cuadro vacío) o auriculares arriba: modo conversación.
- Pide acciones con naturalidad: "pon música para estudiar en Spotify", "escríbele a Ana por WhatsApp que llego tarde", "despiértame a las 6:30", "abre TikTok".
- Altavoz bajo cada respuesta: leerla en voz alta.
- `/imagine un gato astronauta` (o el botón de imagen) genera una imagen. Con el icono de descarga eliges dónde guardarla.

## Servicio de terceros para imágenes

La generación de imágenes usa **Pollinations** (`https://image.pollinations.ai/prompt/...`). Es un servicio **independiente** de Anthropic, gratuito y sin clave. Su disponibilidad, calidad y condiciones dependen de ese servicio. Claude no genera imágenes. La implementación es intercambiable porque la app depende de la interfaz `ImageGenerator` (paquete `domain/imagegen`).

## Arquitectura

```
com.dremarc.grokbot
├── assist/   ventana rápida de asistente (ACTION_ASSIST) y puente zafiro:// para el MCP
├── data/     Room, EncryptedSharedPreferences, OkHttp + SSE, Pollinations, adjuntos, voz, acciones del teléfono
├── domain/   modelos, interfaces de repositorio, ImageGenerator, ToolExecutor
└── ui/       Compose: chat, ajustes, tema, navegación y ViewModels con StateFlow
```

Las dependencias se crean a mano en `AppContainer`. Las versiones están centralizadas en `gradle/libs.versions.toml`.

## Límites y notas

- Las peticiones van directamente del dispositivo a `api.anthropic.com`. La clave viaja en la cabecera `x-api-key`.
- Máximo 5 adjuntos por mensaje. PDF de hasta 20 MB, texto de hasta 512 KB. Las imágenes se reducen a 1568 px en el lado largo y se convierten a JPEG.
- Los adjuntos se envían solo en el turno en que se añaden. En turnos posteriores el historial conserva el texto del mensaje.
- La búsqueda web consume búsquedas de tu cuenta de Anthropic y puede tener coste.
- Con las acciones activadas, cada respuesta que usa una acción hace al menos dos peticiones a la API (una para pedir la acción y otra para contestar con el resultado).
- "Leer contactos" es opcional: sin ese permiso, Zafiro pide el número o deja que elijas el chat en WhatsApp.
- Android no deja que una app se ponga sola como asistente: siempre lo eliges tú en Ajustes.
