#!/usr/bin/env node
/**
 * Срез simpleperf-профиля по коду плагина.
 *
 * Оставляет только сэмплы, в стеке которых есть фреймы плагина, и обрезает каждый стек
 * до внешнего фрейма плагина (плюс один фрейм вызывающего кода для контекста). Результат:
 *
 * - таблица методов плагина со временем inclusive / plugin-self в миллисекундах;
 * - folded-стеки (формат flamegraph.pl) для speedscope, где корнем служит поток.
 *
 * Время оценивается как число сэмплов * период сэмплирования (из -f в команде записи).
 * Сэмплы читаются из текстового вывода simpleperf report-sample.
 *
 * Использование: profile-focus.mjs <record-file> --simpleperf-dir DIR --folded OUT [--limit N]
 */

import { execFileSync, spawn } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import path from "node:path";
import readline from "node:readline";
import { parseArgs } from "node:util";

const PLUGIN_FRAME = /^ru\.n08i40k\./;

// фреймы хук-фреймворка между кодом клиента и колбэком хука ничего не говорят о вызывающем
const BRIDGE_FRAME = /de\.robv\.|lsplant|LSPHooker|java\.lang\.reflect\.|^art_|^Nterp|^ExecuteNterp/;

const SHORT_NAMES = [
  ["ru.n08i40k.streaks_shaded.ru.n08i40k.badges.", "badges."],
  ["ru.n08i40k.streaks_shaded.", "shaded."],
  ["ru.n08i40k.streaks.", "streaks."],
];

const DEFAULT_FREQUENCY = 4000;

function shorten(name) {
  for (const [prefix, short] of SHORT_NAMES) {
    if (name.startsWith(prefix)) return short + name.slice(prefix.length);
  }
  return name;
}

/** Счётчик с порядком most_common() из Python: по убыванию, при равенстве — в порядке появления. */
class Counter extends Map {
  add(key, n = 1) {
    this.set(key, (this.get(key) ?? 0) + n);
  }
  count(key) {
    return this.get(key) ?? 0;
  }
  mostCommon(limit = Infinity) {
    return [...this].sort((a, b) => b[1] - a[1]).slice(0, limit);
  }
}

function samplingFrequency(simpleperf, recordFile) {
  const dump = execFileSync(simpleperf, ["dump", "--dump-feature", "cmdline", "-i", recordFile], {
    encoding: "utf8",
    stdio: ["ignore", "pipe", "ignore"],
    maxBuffer: 16 << 20,
  });
  const match = /(?:^|\s)-f\s+(\d+)/.exec(dump);
  return match ? Number(match[1]) : DEFAULT_FREQUENCY;
}

/** Выдаёт сэмплы { thread, frames }, frames — от листа к корню. */
async function* readSamples(simpleperf, recordFile) {
  const child = spawn(
    simpleperf,
    ["report-sample", "-i", recordFile, "--show-callchain", "--remove-gaps", "0"],
    { stdio: ["ignore", "pipe", "inherit"] },
  );
  const exited = new Promise((resolve) => child.once("close", resolve));

  let sample = null;
  for await (const line of readline.createInterface({ input: child.stdout, crlfDelay: Infinity })) {
    if (line === "sample:") {
      if (sample) yield sample;
      sample = { thread: "", frames: [] };
      continue;
    }
    if (!sample) continue;

    const trimmed = line.trimStart();
    const sep = trimmed.indexOf(": ");
    const key = sep < 0 ? trimmed.replace(/:$/, "") : trimmed.slice(0, sep);
    const value = sep < 0 ? "" : trimmed.slice(sep + 2);

    if (key === "thread_name") sample.thread = value;
    else if (key === "symbol") sample.frames.push(value);
  }
  if (sample) yield sample;

  const code = await exited;
  if (code !== 0) throw new Error("simpleperf report-sample exited with code " + code);
}

const pct = (value) => (value * 100).toFixed(2) + "%";

async function main() {
  const { values, positionals } = parseArgs({
    allowPositionals: true,
    options: {
      "simpleperf-dir": { type: "string" },
      folded: { type: "string" },
      limit: { type: "string", default: "40" },
    },
  });

  const [recordFile] = positionals;
  if (!recordFile || !values["simpleperf-dir"] || !values.folded) {
    console.error("usage: profile-focus.mjs <record-file> --simpleperf-dir DIR --folded OUT [--limit N]");
    return 2;
  }

  const simpleperf = path.join(values["simpleperf-dir"], "bin", "linux", "x86_64", "simpleperf");
  const sampleMs = 1000 / samplingFrequency(simpleperf, recordFile);

  const threadSamples = new Counter();
  const pluginSamples = new Counter();
  const inclusive = new Counter();
  const pluginSelf = new Counter();
  const methodThreads = new Map();
  const folded = new Counter();

  for await (const { thread, frames } of readSamples(simpleperf, recordFile)) {
    threadSamples.add(thread);

    const pluginIndices = frames.flatMap((frame, i) => (PLUGIN_FRAME.test(frame) ? [i] : []));
    if (!pluginIndices.length) continue;

    pluginSamples.add(thread);

    const innermost = pluginIndices[0];
    const outermost = pluginIndices.at(-1);
    const caller = frames.slice(outermost + 1).find((frame) => !BRIDGE_FRAME.test(frame));

    for (const name of new Set(pluginIndices.map((i) => shorten(frames[i])))) {
      inclusive.add(name);
      if (!methodThreads.has(name)) methodThreads.set(name, new Counter());
      methodThreads.get(name).add(thread);
    }
    pluginSelf.add(shorten(frames[innermost]));

    const stack = [thread];
    if (caller !== undefined) stack.push(shorten(caller));
    stack.push(...frames.slice(0, outermost + 1).reverse().map(shorten));
    folded.add(stack.map((frame) => frame.replaceAll(";", ":")).join(";"));
  }

  mkdirSync(path.dirname(values.folded), { recursive: true });
  writeFileSync(values.folded, folded.mostCommon().map(([stack, count]) => `${stack} ${count}\n`).join(""));

  const ms = (samples) => (samples * sampleMs).toFixed(1);

  console.log(`~${sampleMs.toFixed(2)} ms CPU на сэмпл\n`);
  console.log(`${"поток".padEnd(32)} ${"всего ms".padStart(10)} ${"плагин ms".padStart(10)} ${"доля".padStart(7)}`);
  for (const [thread, total] of threadSamples.mostCommon()) {
    const ours = pluginSamples.count(thread);
    if (ours === 0) continue;
    console.log(`${thread.slice(0, 32).padEnd(32)} ${ms(total).padStart(10)} ${ms(ours).padStart(10)} ${pct(ours / total).padStart(7)}`);
  }

  console.log(`\n${"incl ms".padStart(9)} ${"self ms".padStart(9)}  метод (self = метод — самый глубокий фрейм плагина)`);
  for (const [name, count] of inclusive.mostCommon(Number(values.limit))) {
    const threads = methodThreads.get(name).mostCommon(2).map(([t]) => t).join(", ");
    console.log(`${ms(count).padStart(9)} ${ms(pluginSelf.count(name)).padStart(9)}  ${name}  [${threads}]`);
  }

  console.log("\nfolded-стеки: " + values.folded);
  return 0;
}

main().then(
  (code) => (process.exitCode = code),
  (e) => {
    console.error("error: " + e.message);
    process.exitCode = 1;
  },
);
