#!/usr/bin/env node
/**
 * Встраивает classes.dex и resources.zip в плагин в виде комментария
 * с кодировкой base64.
 *
 * classes.dex сжимается LZMA (xz). resources.zip встраивается без сжатия: его читает
 * DEX, а в Android нет декодера LZMA. Архив с медиа LZMA всё равно не сжимает.
 *
 * Использование: embed-assets.mjs [--dex classes.dex] [--resources resources.zip]
 *                                 <source.py> [output.py]
 *
 * Если output.py не указан, скрипт перезаписывает source.py.
 */

import { execFileSync } from "node:child_process";
import { readFileSync, writeFileSync } from "node:fs";
import { parseArgs } from "node:util";

const BLOCKS = {
  dex: { marker: "DEX", compress: true },
  resources: { marker: "RESOURCES", compress: false },
};

const LINE_WIDTH = 120;

// разделители строк str.splitlines() из Python
const LINE_BREAK = /\r\n|[\n\r\v\f\x1c\x1d\x1e\x85\u{2028}\u{2029}]/u;

function xz(data) {
  // -T1: многопоточный xz режет поток на блоки, и вывод зависит от числа ядер
  return execFileSync("xz", ["--format=xz", "--check=crc64", "-9e", "-T1", "-c"], {
    input: data,
    maxBuffer: 1 << 30,
  });
}

function splitLines(text) {
  const lines = text.split(LINE_BREAK);
  if (lines.at(-1) === "") lines.pop();
  return lines;
}

/** Заменяет строки между маркерами блока на payload. */
function replaceBlock(source, marker, payload) {
  const begin = `# === EMBEDDED ${marker} BEGIN ===`;
  const end = `# === EMBEDDED ${marker} END ===`;

  const lines = splitLines(source);
  const beginIdx = lines.findIndex((line) => line.trim() === begin);
  const endIdx = lines.findIndex((line) => line.trim() === end);

  if (beginIdx < 0 || endIdx < 0) throw new Error(`markers not found in source: ${begin}`);
  if (endIdx <= beginIdx) throw new Error(`END marker precedes BEGIN marker: ${begin}`);

  return [...lines.slice(0, beginIdx + 1), ...payload, ...lines.slice(endIdx)].join("\n") + "\n";
}

function commentLines(data) {
  const encoded = data.toString("base64");
  const lines = [];
  for (let i = 0; i < encoded.length; i += LINE_WIDTH) {
    lines.push("# " + encoded.slice(i, i + LINE_WIDTH));
  }
  return lines;
}

/** Встраивает переданные части ({ dex, resources }) в исходник плагина. */
export function embedSource(source, parts) {
  for (const [name, { marker, compress }] of Object.entries(BLOCKS)) {
    const data = parts[name];
    if (data != null) source = replaceBlock(source, marker, commentLines(compress ? xz(data) : data));
  }
  return source;
}

export function describeSizes(parts) {
  return Object.entries(parts)
    .filter(([, data]) => data != null)
    .map(([name, data]) => `${(data.length / 1024).toFixed(1)} KiB of ${name}`)
    .join(", ");
}

function main() {
  const { values, positionals } = parseArgs({
    allowPositionals: true,
    options: {
      dex: { type: "string" },
      resources: { type: "string" },
    },
  });

  const [source, output = source, ...rest] = positionals;
  if (!source || rest.length) {
    console.error("usage: embed-assets.mjs [--dex classes.dex] [--resources resources.zip] <source.py> [output.py]");
    return 2;
  }

  const parts = Object.fromEntries(
    Object.keys(BLOCKS)
      .filter((name) => values[name] != null)
      .map((name) => [name, readFileSync(values[name])]),
  );
  if (!Object.keys(parts).length) {
    console.error("error: nothing to embed, pass --dex and/or --resources");
    return 2;
  }

  try {
    writeFileSync(output, embedSource(readFileSync(source, "utf8"), parts));
  } catch (e) {
    console.error(`error: ${e.message} (${source})`);
    return 1;
  }

  console.log(`embedded ${describeSizes(parts)} into ${output}`);
  return 0;
}

if (import.meta.main) process.exitCode = main();
