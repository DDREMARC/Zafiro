#!/usr/bin/env node
// MCP server "zafiro": lets Claude Code on your laptop use your phone through the Zafiro app.
// Run by Claude Code over stdio:  claude mcp add zafiro -e ZAFIRO_TOKEN=... -- node /ruta/server.mjs
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { z } from "zod";
import { ACTIONS, ZafiroBridge } from "./bridge.mjs";

const bridge = new ZafiroBridge({
  token: process.env.ZAFIRO_TOKEN,
  serial: process.env.ZAFIRO_ADB_SERIAL || undefined,
  adb: process.env.ADB || "adb",
});

const server = new McpServer({ name: "zafiro", version: "0.1.0" });

const text = (t) => ({ content: [{ type: "text", text: t }] });

server.registerTool(
  "zafiro_accion",
  {
    title: "Acción en el teléfono",
    description:
      "Pide a Zafiro (la app del teléfono del usuario) una acción: preparar un WhatsApp o SMS, poner música, " +
      "abrir una app, poner una alarma, abrir el mapa, encender la linterna, etc. Los mensajes nunca se envían " +
      "solos: el usuario pulsa enviar en su teléfono. Acciones disponibles:\n" +
      Object.entries(ACTIONS).map(([k, v]) => `- ${k}: ${v}`).join("\n"),
    inputSchema: {
      accion: z.enum(Object.keys(ACTIONS)).describe("Nombre de la acción."),
      argumentos: z.record(z.any()).optional().describe("Argumentos de la acción como objeto JSON."),
    },
  },
  async ({ accion, argumentos }) => {
    try {
      const result = await bridge.action(accion, argumentos ?? {});
      return { ...text(result.text), isError: !result.ok };
    } catch (e) {
      return { ...text(`No pude hablar con el teléfono: ${e.message}`), isError: true };
    }
  },
);

server.registerTool(
  "zafiro_preguntar",
  {
    title: "Preguntar en el teléfono",
    description:
      "Abre el asistente rápido de Zafiro en el teléfono con una pregunta; Zafiro la responde en voz alta allí. " +
      "Útil para dejarle algo al usuario en su teléfono.",
    inputSchema: { texto: z.string().min(1).describe("Pregunta o encargo para Zafiro.") },
  },
  async ({ texto }) => {
    try {
      const result = await bridge.ask(texto);
      return { ...text(result.text), isError: !result.ok };
    } catch (e) {
      return { ...text(`No pude hablar con el teléfono: ${e.message}`), isError: true };
    }
  },
);

server.registerTool(
  "zafiro_estado",
  {
    title: "Estado de la conexión",
    description: "Muestra los teléfonos conectados por adb y si hay clave configurada.",
    inputSchema: {},
  },
  async () => {
    try {
      const devices = await bridge.devices();
      return text(
        [
          devices.length ? `Teléfonos conectados:\n${devices.join("\n")}` : "No hay teléfonos conectados por adb.",
          process.env.ZAFIRO_TOKEN ? "Clave configurada." : "Falta ZAFIRO_TOKEN.",
        ].join("\n"),
      );
    } catch (e) {
      return { ...text(`adb no está disponible: ${e.message}`), isError: true };
    }
  },
);

await server.connect(new StdioServerTransport());
