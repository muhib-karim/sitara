import fs from "node:fs";
import http from "node:http";
import path from "node:path";
import { parseArgs } from "./lib/ux-inspector.mjs";

const a = parseArgs(process.argv.slice(2));
const rootDir = path.resolve(a.dir || "_site"), host = a.host || "127.0.0.1", port = Number(a.port || "4173");
const MIME = { ".html": "text/html; charset=utf-8", ".css": "text/css; charset=utf-8", ".js": "text/javascript; charset=utf-8", ".mjs": "text/javascript; charset=utf-8", ".json": "application/json; charset=utf-8", ".webmanifest": "application/manifest+json; charset=utf-8", ".wasm": "application/wasm", ".svg": "image/svg+xml", ".png": "image/png", ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".webp": "image/webp", ".ttf": "font/ttf", ".woff2": "font/woff2", ".mp3": "audio/mpeg", ".ogg": "audio/ogg", ".lrc": "text/plain; charset=utf-8", ".ttml": "application/ttml+xml; charset=utf-8" };

function resolveFile(urlPath) {
  const clean = path.posix.normalize(decodeURIComponent((urlPath || "/").split("?")[0])).replace(/^(\.\.(\/|\\|$))+/, "");
  let c = path.join(rootDir, clean.replace(/^\/+/, ""));
  if (!c.startsWith(rootDir)) return null;
  if (fs.existsSync(c) && fs.statSync(c).isDirectory()) c = path.join(c, "index.html");
  return fs.existsSync(c) ? c : null;
}

const server = http.createServer((req, res) => {
  const raw = (req.url || "/").split("?")[0];
  if (/^\/(studio|tv)$/.test(raw)) { res.writeHead(302, { Location: `${raw}/` }); res.end(); return; }
  const fp = resolveFile(req.url);
  if (!fp) { res.writeHead(404, { "Content-Type": "text/plain; charset=utf-8" }); res.end("Not found"); return; }
  res.writeHead(200, { "Content-Type": MIME[path.extname(fp).toLowerCase()] || "application/octet-stream", "Cache-Control": "no-cache", "Service-Worker-Allowed": "/" });
  if (req.method === "HEAD") { res.end(); return; }
  fs.createReadStream(fp).pipe(res);
});

server.listen(port, host, () => console.log(`Sitara preview server listening at http://localhost:${port} (root: ${rootDir})`));
for (const sig of ["SIGINT", "SIGTERM"]) process.on(sig, () => server.close(() => process.exit(0)));
