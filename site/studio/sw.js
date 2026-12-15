/* Sitara Web Studio v3.0 APEX Service Worker (Offline App Shell Cache) */
const CACHE_NAME = "sitara-studio-v5";
const SHELL_ASSETS = [
  "./", "./index.html", "../glass.css", "./studio.css", "../shared.js",
  "./pkg/sitara_core.js", "./pkg/sitara_core_bg.wasm", "./sitara-core-bridge.js",
  "./shader.js", "./poster.js", "./studio.js", "./manifest.webmanifest", "../assets/icon.svg",
];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(CACHE_NAME).then((c) => c.addAll(SHELL_ASSETS)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (e) => {
  e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))).then(() => self.clients.claim()));
});

self.addEventListener("fetch", (e) => {
  const { request } = e;
  if (request.method !== "GET" || new URL(request.url).origin !== self.location.origin) return;
  e.respondWith(caches.match(request).then((cached) => {
    const fresh = fetch(request).then((res) => {
      if (res && res.ok && res.type === "basic") caches.open(CACHE_NAME).then((c) => c.put(request, res.clone()));
      return res;
    }).catch(() => cached);
    return cached || fresh;
  }));
});
