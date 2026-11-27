#!/usr/bin/env node
/**
 * Проставляет версию релиза в плагин и pyproject.toml и выключает DEBUG_MODE.
 *
 * Использование: prepare-release.mjs --version X.Y.Z --plugin-file <plugin.py> --pyproject-file <pyproject.toml>
 */

import { readFileSync, writeFileSync } from "node:fs";
import { parseArgs } from "node:util";

/** Заменяет ровно одно совпадение каждого шаблона, иначе падает. */
function rewrite(file, replacements) {
  let text = readFileSync(file, "utf8");

  for (const [pattern, replacement] of replacements) {
    if (!pattern.test(text)) throw new Error(`${file}: no match for ${pattern}`);
    text = text.replace(pattern, () => replacement);
  }

  writeFileSync(file, text);
}

function main() {
  const { values } = parseArgs({
    options: {
      version: { type: "string" },
      "plugin-file": { type: "string" },
      "pyproject-file": { type: "string" },
    },
  });

  const { version, "plugin-file": pluginFile, "pyproject-file": pyprojectFile } = values;

  if (!version || !pluginFile || !pyprojectFile) {
    console.error("usage: prepare-release.mjs --version X.Y.Z --plugin-file <plugin.py> --pyproject-file <pyproject.toml>");
    return 2;
  }
  if (!/^\d+\.\d+\.\d+$/.test(version)) {
    console.error("error: version must match x.x.x");
    return 1;
  }

  rewrite(pluginFile, [
    [/^__version__ = ".*"$/m, `__version__ = "${version}"`],
    [/^DEBUG_MODE = (True|False)$/m, "DEBUG_MODE = False"],
  ]);
  rewrite(pyprojectFile, [[/^version = ".*"$/m, `version = "${version}"`]]);

  console.log(`version=${version}`);
  return 0;
}

try {
  process.exitCode = main();
} catch (e) {
  console.error("error: " + e.message);
  process.exitCode = 1;
}
