const path = require("node:path")
const fs = require("node:fs")
const backend = path.resolve(process.argv[2])
const esbuild = require(path.join(backend, "node_modules/esbuild"))

esbuild.build({
  stdin: {
    contents: fs.readFileSync(path.join(__dirname, "endless-entry.js"), "utf8"),
    resolveDir: path.join(backend, "functions/src/domain")
  },
  outfile: ".local/offline/assets/endless.js",
  globalName: "Endless",
  bundle: true,
  minify: true,
  target: "es2019",
  plugins: [{
    name: "local-seed",
    setup(build) {
      build.onResolve({ filter: /shared\/(values|errors)\.js$/ }, args => ({ path: args.path, namespace: "local" }))
      build.onLoad({ filter: /.*/, namespace: "local" }, () => ({
        contents: `
          export function fail(code) { throw Error(code) }
          export function hash(value) {
            let a = 2166136261, b = 5381
            for (const ch of JSON.stringify(value)) {
              a = Math.imul(a ^ ch.charCodeAt(0), 16777619)
              b = Math.imul(b, 33) ^ ch.charCodeAt(0)
            }
            return [a,b].map(n => (n >>> 0).toString(16).padStart(8, "0")).join("")
          }
        `
      }))
    }
  }]
}).catch(() => process.exitCode = 1)
