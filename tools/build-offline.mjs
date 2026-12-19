// Builds everything the debug APK carries for offline use, on Windows, Linux and macOS, from the backend
// checkout next to this repo: the published KALA dictionary (only when missing), the content database made
// from it with its topic words ranked, and the Survival rules. Run it after the backend's `npm run setup:all`,
// and again when the KALA data or the Survival rules change.
//
// Usage: node tools/build-offline.mjs [--running] [--python <path>]
//   --running   Export the dictionary from the Firebase Emulator that setup:all has open and seeded with KALA.
//               Without it the backend starts its own emulators, so the default ports must be free.
//   --python    Python with numpy. Default: the environment setup:all made, then python on PATH.
import { spawnSync } from "node:child_process";
import { existsSync, mkdirSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { parseArgs } from "node:util";
import { backendRoot } from "./backend-root.mjs";

const mobile = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const windows = process.platform === "win32";

function run(name, command, args, cwd = mobile) {
  console.log(`== ${name}`);
  const result = spawnSync(command, args, { cwd, stdio: "inherit" });
  if (result.error) throw new Error(`${name} could not start: ${result.error.message}`);
  if (result.status !== 0) throw new Error(`${name} failed (exit code ${result.status}).`);
}

function findPython(backend) {
  const inVenv = windows ? "Scripts/python.exe" : "bin/python";
  const venvs = [
    ...(windows && process.env.LOCALAPPDATA ? [join(process.env.LOCALAPPDATA, "fallen-kala/venv312")] : []),
    join(backend, ".local/kala-venv"),
  ];
  return venvs.map((venv) => join(venv, inVenv)).find(existsSync) ?? (windows ? "python" : "python3");
}

try {
  const { values } = parseArgs({ options: { running: { type: "boolean" }, python: { type: "string" } } });
  const backend = backendRoot();
  // A path is resolved here because the steps below run from other folders; a bare name is looked up on PATH.
  const python = /[\\/]/.test(values.python ?? "") ? resolve(values.python) : (values.python ?? findPython(backend));
  const dictionary = join(mobile, ".local/offline/published.sqlite");

  for (const [path, fix] of [
    ["node_modules/esbuild", "npm ci"],
    [".local/kala-topics-v3/meanings.faiss", "npm run setup:all"],
  ]) {
    if (!existsSync(join(backend, path))) throw new Error(`${join(backend, path)} is missing. Run "${fix}" in ${backend} first.`);
  }
  if (spawnSync(python, ["-I", "-c", "import numpy"]).status !== 0) {
    throw new Error(`${python} cannot import numpy. Run "npm run setup:all" in ${backend} first, or pass --python.`);
  }

  mkdirSync(join(mobile, ".local/offline/assets"), { recursive: true });
  if (!existsSync(dictionary)) {
    const script = join(backend, "tools/dictionary/build-published-sqlite.mjs");
    run("Published dictionary", process.execPath, [script, dictionary, ...(values.running ? ["--running"] : [])], backend);
  }
  run("Content database", python, ["-I", "-X", "utf8", "tools/offline/pack-content.py", dictionary, backend]);
  run("Topic words", python, ["-I", "-X", "utf8", "tools/offline/rank-topics.py", backend]);
  run("Survival rules", process.execPath, ["tools/offline/build-endless.cjs", backend]);
  run("Survival rules test", process.execPath, ["tools/offline/test-survival-local.cjs"]);
  run("Endless rules test", process.execPath, ["tools/offline/test-endless.cjs"]);
  console.log("Offline content is ready. Build and install the debug app to use it.");
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
