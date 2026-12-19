// Talks to the Zafiro app on the phone through adb (USB or wireless debugging).
// Each request is a zafiro:// link opened with `am start`; the app answers in logcat
// with a line "<id>|OK|text" or "<id>|ERROR|text" under the tag ZafiroBridge.
import { execFile } from "node:child_process";
import { randomUUID } from "node:crypto";
import { promisify } from "node:util";

const run = promisify(execFile);
export const PACKAGE = "com.dremarc.grokbot";

/** Same names as DeviceToolSpecs.kt in the app. */
export const ACTIONS = {
  whatsapp_preparar_mensaje: "Abre WhatsApp con un mensaje listo (args: mensaje, telefono?, contacto?). El usuario pulsa enviar.",
  sms_preparar_mensaje: "Abre los SMS con el texto listo (args: mensaje, telefono?, contacto?).",
  llamar: "Abre el marcador con el número (args: telefono? o contacto?).",
  buscar_contacto: "Busca contactos por nombre (args: nombre). Necesita el permiso de contactos.",
  reproducir_musica: "Pone música (args: consulta, app?: cualquiera|spotify|youtube_music|youtube).",
  abrir_app: "Abre una app por su nombre (args: nombre).",
  poner_alarma: "Crea una alarma (args: hora 0-23, minuto, etiqueta?).",
  poner_temporizador: "Inicia un temporizador (args: segundos, etiqueta?).",
  crear_evento: "Abre el calendario con un evento (args: titulo, inicio AAAA-MM-DDTHH:MM, fin?, lugar?, descripcion?).",
  abrir_mapa: "Abre el mapa o la ruta (args: destino, navegar?).",
  abrir_enlace: "Abre una web http/https (args: url).",
  buscar_en_navegador: "Abre una búsqueda de Google (args: consulta).",
  linterna: "Enciende o apaga la linterna (args: encender true/false).",
  estado_telefono: "Fecha, hora y batería del teléfono (sin args).",
  copiar_texto: "Copia texto al portapapeles del teléfono (args: texto).",
  compartir_texto: "Abre el menú compartir con un texto (args: texto).",
};

/** encodeURIComponent plus the characters it leaves alone that break the adb shell quote. */
export function encode(value) {
  return encodeURIComponent(value).replace(/[!'()*]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());
}

export function buildLink(path, params) {
  const query = Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null)
    .map(([k, v]) => `${encode(k)}=${encode(String(v))}`)
    .join("&");
  return `zafiro://${path}?${query}`;
}

export class ZafiroBridge {
  constructor({ token, serial, adb = "adb", timeoutMs = 10_000 } = {}) {
    this.token = token;
    this.serial = serial;
    this.adb = adb;
    this.timeoutMs = timeoutMs;
  }

  #adbArgs(...args) {
    return this.serial ? ["-s", this.serial, ...args] : args;
  }

  async devices() {
    const { stdout } = await run(this.adb, ["devices", "-l"]);
    return stdout
      .split("\n")
      .slice(1)
      .map((l) => l.trim())
      .filter(Boolean);
  }

  async action(name, args = {}) {
    if (!(name in ACTIONS)) throw new Error(`Acción desconocida: ${name}`);
    return this.#send("accion", { nombre: name, args: JSON.stringify(args ?? {}) });
  }

  async ask(text) {
    return this.#send("preguntar", { texto: text });
  }

  async #send(path, params) {
    if (!this.token) {
      throw new Error("Falta ZAFIRO_TOKEN: cópiala en Zafiro > Ajustes > Conexión con Claude Code.");
    }
    const id = randomUUID().slice(0, 8);
    const link = buildLink(path, { ...params, token: this.token, id });
    // The link only holds %XX escapes, so single quotes keep it intact in the phone's shell.
    const command = `am start -a android.intent.action.VIEW -d '${link}' -p ${PACKAGE}`;
    await run(this.adb, this.#adbArgs("shell", command));
    return this.#waitForResult(id);
  }

  async #waitForResult(id) {
    const deadline = Date.now() + this.timeoutMs;
    while (Date.now() < deadline) {
      const { stdout } = await run(this.adb, this.#adbArgs("logcat", "-d", "-t", "300", "-s", "ZafiroBridge:I"));
      const line = stdout.split("\n").find((l) => l.includes(` ${id}|`) || l.includes(`: ${id}|`));
      if (line) {
        const payload = line.slice(line.indexOf(`${id}|`) + id.length + 1);
        const [status, ...rest] = payload.split("|");
        return { ok: status === "OK", text: rest.join("|").trim() };
      }
      await new Promise((r) => setTimeout(r, 500));
    }
    return {
      ok: false,
      text: "Zafiro no respondió a tiempo. ¿Está el teléfono desbloqueado y la app instalada con la versión nueva?",
    };
  }
}
