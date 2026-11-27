#!/usr/bin/env node
/**
 * Заливка плагина на устройство через dev-сервер exteraGram.
 *
 *   device.mjs push <plugin-file> [--no-reload]
 *     Разово заливает готовый .py или .plugin и перезагружает плагин.
 *
 *   device.mjs watch <source.py> <classes.dex> <resources-dir> [--poll SECONDS]
 *     Следит за исходником, DEX и деревом ресурсов; на каждое изменение собирает
 *     плагин со встроенными DEX и resources.zip и заливает его.
 *
 * Общая опция: --serial SERIAL (устройство adb).
 *
 * Сервер слушает порт 42690 на устройстве, порт пробрасывается через adb forward.
 * Протокол: клиент шлёт JSON-объекты {"@": action, "#": id, ...args}, сервер
 * отвечает потоком JSON-объектов с тем же "#".
 */

import { execFileSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync, statSync, writeFileSync } from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { StringDecoder } from "node:string_decoder";
import { setTimeout as sleep } from "node:timers/promises";
import { parseArgs } from "node:util";

import { describeSizes, embedSource } from "./embed-assets.mjs";
import { listFiles, pack } from "./pack-resources.mjs";

const PORT = 42690;
const TIMEOUT = 60_000;
const RETRY_DELAY = 2_000;

const USAGE = `usage:
  device.mjs push <plugin-file> [--no-reload] [--serial SERIAL]
  device.mjs watch <source.py> <classes.dex> <resources-dir> [--poll SECONDS] [--serial SERIAL]`;

// ---------------------------------------------------------------- device

function forwardPort(serial) {
  const adb = (...args) => execFileSync("adb", [...(serial ? ["-s", serial] : []), ...args], { stdio: "pipe" });

  adb("wait-for-device");
  adb("forward", `tcp:${PORT}`, `tcp:${PORT}`);
}

function pluginId(source) {
  return /^__id__\s*=\s*["']([^"']+)["']/m.exec(source)?.[1] ?? null;
}

/** JSON, где всё выше ASCII экранировано, как у json.dumps(ensure_ascii=True). */
function asciiJson(value) {
  return JSON.stringify(value).replace(/[^\x00-\x7f]/g, (c) => "\\u" + c.charCodeAt(0).toString(16).padStart(4, "0"));
}

/** Делит буфер на целые JSON-объекты верхнего уровня и недочитанный хвост. */
function splitObjects(buffer) {
  const objects = [];
  let depth = 0;
  let inString = false;
  let escaped = false;
  let start = 0;
  let consumed = 0;

  for (let i = 0; i < buffer.length; i++) {
    const c = buffer[i];

    if (inString) {
      if (escaped) escaped = false;
      else if (c === "\\") escaped = true;
      else if (c === '"') inString = false;
    } else if (c === '"') {
      inString = true;
    } else if (c === "{") {
      if (depth++ === 0) start = i;
    } else if (c === "}" && depth > 0 && --depth === 0) {
      objects.push(JSON.parse(buffer.slice(start, i + 1)));
      consumed = i + 1;
    }
  }

  return [objects, buffer.slice(consumed)];
}

export class DevClient {
  #socket;
  #pending = new Map();
  #nextId = 1;

  static connect(port = PORT) {
    return new Promise((resolve, reject) => {
      const socket = net.createConnection({ host: "127.0.0.1", port });
      socket.once("error", reject);
      socket.once("connect", () => {
        socket.off("error", reject);
        resolve(new DevClient(socket));
      });
    });
  }

  constructor(socket) {
    this.#socket = socket;

    const decoder = new StringDecoder("utf8");
    let buffer = "";

    socket.on("data", (chunk) => {
      let objects;
      [objects, buffer] = splitObjects(buffer + decoder.write(chunk));

      for (const response of objects) {
        this.#pending.get(response["#"])?.resolve(response);
      }
    });

    const failAll = (error) => {
      for (const { reject } of this.#pending.values()) reject(error);
    };
    socket.on("error", failAll);
    socket.on("close", () => failAll(new Error("connection closed by device")));
  }

  async request(action, args = {}) {
    const id = this.#nextId++;
    const { promise, resolve, reject } = Promise.withResolvers();
    const timer = setTimeout(() => reject(new Error(`${action} timed out after ${TIMEOUT / 1000}s`)), TIMEOUT);

    this.#pending.set(id, { resolve, reject });
    this.#socket.write(asciiJson({ "@": action, "#": id, ...args }));

    try {
      return await promise;
    } finally {
      clearTimeout(timer);
      this.#pending.delete(id);
    }
  }

  /** Заливает плагин и, если reload, перезагружает его. */
  async push(id, content, { reload = true } = {}) {
    await this.request("write_plugin", { plugin_id: id, content });
    if (!reload) return;

    // сервер отвечает на write_plugin до того, как файл записан
    await sleep(Math.max(1_000, (content.length / (4 << 20)) * 1_000));
    await this.request("reload_plugin", { plugin_id: id });
  }

  close() {
    this.#socket.destroy();
  }
}

// ---------------------------------------------------------------- push

async function push(file, { reload, serial }) {
  const content = readFileSync(file, "utf8");
  const id = pluginId(content);
  if (!id) throw new Error(`${file}: no __id__ found`);

  forwardPort(serial);

  const client = await DevClient.connect().catch((e) => {
    throw new Error(`cannot connect to dev server: ${e.message} (is it enabled in the client?)`);
  });

  try {
    const started = performance.now();
    await client.push(id, content, { reload });

    const seconds = ((performance.now() - started) / 1000).toFixed(1);
    console.log(`${reload ? "pushed and reloaded" : "pushed"} '${id}' (${Math.round(content.length / 1024)} KiB) in ${seconds}s`);
  } finally {
    client.close();
  }
}

// ---------------------------------------------------------------- watch

function log(message) {
  console.log(`${new Date().toLocaleTimeString("sv")} ${message}`);
}

function mtime(file) {
  return statSync(file, { throwIfNoEntry: false })?.mtimeMs ?? null;
}

/** Отпечаток входов сборки: меняется при изменении любого из них; null — DEX ещё не собран. */
function snapshot(source, dex, resources) {
  const dexMtime = mtime(dex);
  if (dexMtime === null) return null;

  const resourceMtimes = listFiles(resources).map(mtime);
  return [mtime(source), dexMtime, Math.max(0, ...resourceMtimes)].join();
}

function build(source, dex, resources, workDir) {
  const zipPath = path.join(workDir, "resources.zip");
  pack(resources, zipPath);

  const parts = { dex: readFileSync(dex), resources: readFileSync(zipPath) };
  const content = embedSource(readFileSync(source, "utf8"), parts);

  writeFileSync(path.join(workDir, path.basename(source)), content);
  log(`built: ${describeSizes(parts)}`);

  return content;
}

async function connectWithRetry() {
  for (;;) {
    try {
      return await DevClient.connect();
    } catch (e) {
      log(`cannot connect to dev server (${e.message}), retrying...`);
      await sleep(RETRY_DELAY);
    }
  }
}

async function watch(source, dex, resources, { poll, serial }) {
  const id = pluginId(readFileSync(source, "utf8"));
  if (!id) throw new Error(`${source}: no __id__ found`);
  if (!statSync(resources, { throwIfNoEntry: false })?.isDirectory()) {
    throw new Error(`resources directory not found: ${resources}`);
  }

  forwardPort(serial);

  const workDir = mkdtempSync(path.join(os.tmpdir(), `${id}-`));
  process.once("SIGINT", () => {
    rmSync(workDir, { recursive: true, force: true });
    process.exit(0);
  });

  log(`watching ${source}, ${dex} and ${resources} for '${id}'`);

  let last;
  for (; ; await sleep(poll * 1000)) {
    const current = snapshot(source, dex, resources);
    if (current === last) continue;

    last = current;
    if (current === null) {
      log(`waiting for ${dex}...`);
      continue;
    }

    let client;
    try {
      const content = build(source, dex, resources, workDir);

      client = await connectWithRetry();
      await client.push(id, content);
      log(`reloaded '${id}'`);
    } catch (e) {
      log(`push failed: ${e.message}`);
    } finally {
      client?.close();
    }
  }
}

// ---------------------------------------------------------------- cli

async function main() {
  const { values, positionals } = parseArgs({
    allowPositionals: true,
    options: {
      serial: { type: "string", short: "s" },
      "no-reload": { type: "boolean", default: false },
      poll: { type: "string", default: "1" },
    },
  });

  const [command, ...args] = positionals;

  if (command === "push" && args.length === 1) {
    return push(args[0], { reload: !values["no-reload"], serial: values.serial });
  }
  if (command === "watch" && args.length === 3) {
    return watch(...args, { poll: Number(values.poll), serial: values.serial });
  }

  console.error(USAGE);
  process.exitCode = 2;
}

if (import.meta.main) {
  main().catch((e) => {
    console.error("error: " + (e.stderr?.toString().trim() || e.message));
    process.exitCode = 1;
  });
}
