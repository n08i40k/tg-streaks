#!/usr/bin/env node
/**
 * Упаковывает медиа-ресурсы в resources.zip.
 *
 * Архив воспроизводим: файлы идут в отсортированном порядке, у всех одна дата
 * (1980-01-01) и права 0644.
 *
 * Использование: pack-resources.mjs <resources-dir> <output.zip>
 */

import { mkdirSync, readdirSync, readFileSync, statSync, writeFileSync } from "node:fs";
import path from "node:path";
import { crc32, deflateRawSync } from "node:zlib";

const VERSION = 20; // 2.0: deflate
const MADE_BY = (3 << 8) | VERSION; // 3: unix
const DEFLATED = 8;
const UTF8_NAME = 1 << 11;
const PERMISSIONS = 0o644 << 16;

// 1980-01-01 00:00:00 в формате MS-DOS
const DOS_TIME = 0;
const DOS_DATE = (1 << 5) | 1;

const u16 = (value) => {
  const buffer = Buffer.alloc(2);
  buffer.writeUInt16LE(value);
  return buffer;
};

const u32 = (value) => {
  const buffer = Buffer.alloc(4);
  buffer.writeUInt32LE(value >>> 0);
  return buffer;
};

export function listFiles(root) {
  return readdirSync(root, { recursive: true, withFileTypes: true })
    .filter((entry) => entry.isFile())
    .map((entry) => path.join(entry.parentPath, entry.name))
    .sort();
}

function zipEntry(name, data, offset) {
  const compressed = deflateRawSync(data, { level: 9 });
  const flags = name.some((byte) => byte > 0x7f) ? UTF8_NAME : 0;

  // общая часть локального заголовка и записи центрального каталога
  const common = Buffer.concat([
    u16(VERSION),
    u16(flags),
    u16(DEFLATED),
    u16(DOS_TIME),
    u16(DOS_DATE),
    u32(crc32(data)),
    u32(compressed.length),
    u32(data.length),
    u16(name.length),
    u16(0), // extra
  ]);

  const local = Buffer.concat([u32(0x04034b50), common, name, compressed]);
  const central = Buffer.concat([
    u32(0x02014b50),
    u16(MADE_BY),
    common,
    u16(0), // comment
    u16(0), // disk
    u16(0), // internal attributes
    u32(PERMISSIONS),
    u32(offset),
    name,
  ]);

  return { local, central };
}

/** Пакует дерево root в output; возвращает число файлов. */
export function pack(root, output) {
  const files = listFiles(root);
  const prefix = path.basename(path.resolve(root));

  const locals = [];
  const centrals = [];
  let offset = 0;

  for (const file of files) {
    const name = Buffer.from([prefix, ...path.relative(root, file).split(path.sep)].join("/"));
    const { local, central } = zipEntry(name, readFileSync(file), offset);

    locals.push(local);
    centrals.push(central);
    offset += local.length;
  }

  const directory = Buffer.concat(centrals);
  const end = Buffer.concat([
    u32(0x06054b50),
    u16(0), // disk
    u16(0), // disk with the directory
    u16(files.length),
    u16(files.length),
    u32(directory.length),
    u32(offset),
    u16(0), // comment
  ]);

  mkdirSync(path.dirname(output), { recursive: true });
  writeFileSync(output, Buffer.concat([...locals, directory, end]));

  return files.length;
}

function main() {
  const [root, output, ...rest] = process.argv.slice(2);

  if (!output || rest.length) {
    console.error("usage: pack-resources.mjs <resources-dir> <output.zip>");
    return 2;
  }
  if (!statSync(root, { throwIfNoEntry: false })?.isDirectory()) {
    console.error(`error: resources directory not found: ${root}`);
    return 1;
  }

  const count = pack(root, output);
  const kib = (statSync(output).size / 1024).toFixed(1);
  console.log(`packed ${count} files into ${output} (${kib} KiB)`);
  return 0;
}

if (import.meta.main) process.exitCode = main();
