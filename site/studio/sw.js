/* Sitara Web Studio v7.0.0 Service Worker */
const CACHE_NAME = "sitara-studio-v11";
const ASSETS = [
  "./", "./index.html", "../glass.css", "./studio.css", "../shared.js",
  "./pkg/sitara_core.js", "./pkg/sitara_core_bg.wasm", "./sitara-core-bridge.js",
  "./shader.js", "./poster.js", "./studio.js", "./manifest.webmanifest",
  "../assets/icon.svg", "../assets/icon-512.png",
  ...Array.from({ length: 10 }, (_, i) => `../assets/covers/cover_${String(i + 1).padStart(2, "0")}.jpg`),
  "../assets/fonts/inter_regular.ttf", "../assets/fonts/inter_medium.ttf", "../assets/fonts/inter_semibold.ttf",
  "../assets/fonts/inter_bold.ttf", "../assets/fonts/inter_display_bold.ttf", "../assets/fonts/inter_display_extrabold.ttf",
];
self.addEventListener("install", (e) => e.waitUntil(caches.open(CACHE_NAME).then((c) => c.addAll(ASSETS)).then(() => self.skipWaiting())));
self.addEventListener("activate", (e) => e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener("fetch", (e) => {
  if (e.request.method !== "GET" || new URL(e.request.url).origin !== self.location.origin) return;
  e.respondWith(caches.match(e.request).then((c) => c || fetch(e.request).then((res) => {
    if (res?.ok && res.type === "basic") caches.open(CACHE_NAME).then((cache) => cache.put(e.request, res.clone()));
    return res;
  })));
});
