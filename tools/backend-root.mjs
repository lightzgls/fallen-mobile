// Finds the backend checkout next to this repo, like resolve-fallen-backend.ps1:
// FALLEN_LOCAL_BACKEND_ROOT if set, otherwise ../fallen-backend or the older ../fallEN.
import { existsSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const mobileRoot = resolve(dirname(fileURLToPath(import.meta.url)), "..");

export function backendRoot() {
  const candidates = process.env.FALLEN_LOCAL_BACKEND_ROOT
    ? [process.env.FALLEN_LOCAL_BACKEND_ROOT]
    : [resolve(mobileRoot, "../fallen-backend"), resolve(mobileRoot, "../fallEN")];
  const found = candidates.find(
    (dir) => existsSync(join(dir, "package.json")) && existsSync(join(dir, "firebase.json")),
  );
  if (!found) {
    throw new Error(`Backend not found at ${candidates.join(", ")}. Clone fallen-backend next to fallen-mobile.`);
  }
  return found;
}
