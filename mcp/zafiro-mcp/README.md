# zafiro-mcp: conecta Claude Code con Zafiro

Servidor MCP para que **Claude Code en tu laptop** pueda usar tu teléfono a través de la app Zafiro:
preparar un WhatsApp, poner música, poner una alarma, abrir una app o dejarte una pregunta en el teléfono.

```
Claude Code (laptop) ──MCP──> zafiro-mcp ──adb──> Zafiro (teléfono) ──intents──> WhatsApp, Spotify, reloj…
```

## Cómo funciona

1. Claude Code llama a una herramienta del servidor (`zafiro_accion`, `zafiro_preguntar` o `zafiro_estado`).
2. El servidor abre un enlace `zafiro://accion?...` en el teléfono con `adb shell am start`.
3. Zafiro comprueba la **clave** (la ves en Ajustes > Conexión con Claude Code), hace la acción y escribe el resultado en logcat con la etiqueta `ZafiroBridge`.
4. El servidor lee ese resultado y se lo devuelve a Claude Code.

Sin la clave correcta Zafiro rechaza el enlace, así que otra app o una página web no pueden usarlo.

## Requisitos

- Node.js 18 o más.
- `adb` (Android Platform Tools) en tu laptop.
- El teléfono conectado por USB o por **depuración inalámbrica** (Opciones de desarrollador > Depuración inalámbrica > Vincular con código, y luego `adb pair` y `adb connect`).
- Zafiro 1.1 instalado y con "Dejar que Zafiro use el teléfono" activado.

## Instalación

```bash
cd mcp/zafiro-mcp
npm install
claude mcp add zafiro -e ZAFIRO_TOKEN=TU_CLAVE -- node "$(pwd)/server.mjs"
```

Variables opcionales: `ZAFIRO_ADB_SERIAL` si tienes varios dispositivos conectados, y `ADB` con la ruta de adb si no está en el PATH.

Luego, en Claude Code, prueba: "usa zafiro_estado" o "pon lo-fi en mi teléfono".

## Herramientas

| Herramienta | Qué hace |
|---|---|
| `zafiro_accion` | Ejecuta una de las 16 acciones de la app (las mismas que usa Claude dentro de Zafiro). |
| `zafiro_preguntar` | Abre el asistente rápido en el teléfono con una pregunta; Zafiro responde en voz alta. |
| `zafiro_estado` | Lista los teléfonos conectados por adb y dice si hay clave. |

## Pruebas

```bash
npm test
```

Usan un `adb` simulado, así que no hace falta un teléfono.

## Límites y siguientes pasos

- Necesita adb: el teléfono y la laptop deben estar conectados por USB o en la misma red Wi-Fi.
- Las respuestas vuelven por logcat; Zafiro solo escribe ahí un resumen corto de cada acción.
- Idea para más adelante: que Zafiro también pueda llamar a Claude Code (al revés), por ejemplo con un pequeño servidor en la laptop al que la app le mande encargos.
