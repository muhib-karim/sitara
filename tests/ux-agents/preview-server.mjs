import fs from "node:fs";
import http from "node:http";
import path from "node:path";

const args = process.argv.slice(2);
const arg = (name, fallback) => {
  const i = args.indexOf(name);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
};

const rootDir = path.resolve(arg("--dir", "_site"));
const host = arg("--host", "127.0.0.1");
const port = Number(arg("--port", "4173"));

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".mjs": "text/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".webmanifest": "application/manifest+json; charset=utf-8",
  ".wasm": "application/wasm",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".webp": "image/webp",
  ".ttf": "font/ttf",
  ".woff2": "font/woff2",
  ".mp3": "audio/mpeg",
  ".ogg": "audio/ogg",
  ".lrc": "text/plain; charset=utf-8",
  ".ttml": "application/ttml+xml; charset=utf-8",
};

function resolveFile(urlPath) {
  const clean = decodeURIComponent((urlPath || "/").split("?")[0]);
  const normalized = path.posix.normalize(clean).replace(/^(\.\.(\/|\\|$))+/, "");
  let candidate = path.join(rootDir, normalized.replace(/^\/+/, ""));
  if (!candidate.startsWith(rootDir)) return null;
  if (fs.existsSync(candidate) && fs.statSync(candidate).isDirectory()) {
    candidate = path.join(candidate, "index.html");
  }
  if (!fs.existsSync(candidate)) return null;
  return candidate;
}

const server = http.createServer((req, res) => {
  const rawUrl = req.url || "/";
  if (/^\/(studio|tv)$/.test(rawUrl.split("?")[0])) {
    res.writeHead(302, { Location: `${rawUrl.split("?")[0]}/` });
    res.end();
    return;
  }
  const filePath = resolveFile(rawUrl);
  if (!filePath) {
    res.writeHead(404, { "Content-Type": "text/plain; charset=utf-8" });
    res.end("Not found");
    return;
  }
  const ext = path.extname(filePath).toLowerCase();
  res.writeHead(200, {
    "Content-Type": MIME[ext] || "application/octet-stream",
    "Cache-Control": "no-cache",
    "Service-Worker-Allowed": "/",
  });
  if (req.method === "HEAD") {
    res.end();
    return;
  }
  fs.createReadStream(filePath).pipe(res);
});

server.listen(port, host, () => {
  console.log(`Sitara preview server listening at http://localhost:${port} (root: ${rootDir})`);
});

for (const sig of ["SIGINT", "SIGTERM"]) {
  process.on(sig, () => {
    server.close(() => process.exit(0));
  });
}
