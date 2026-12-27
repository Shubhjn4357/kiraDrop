const CACHE_NAME = "kiradrop-pwa-v23";
const STATIC_ASSETS = [
  "./theme.css",
  "./downloads.js",
  "./manifest.json",
  "./icon.svg",
  "./qr.js",
  "./jsqr.min.js",
  "./webrtc-drop.js",
  "./geohash-chat.js",
  "./video-call.js"
];

self.addEventListener("install", (event) => {
  // Immediately replace older broken service workers (v13-v16) that intercepted redirects.
  self.skipWaiting();
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) =>
      Promise.allSettled(
        STATIC_ASSETS.map((asset) =>
          fetch(asset, { cache: "no-cache" })
            .then((res) => (res && res.ok && !res.redirected ? cache.put(asset, res) : undefined))
            .catch(() => undefined)
        )
      )
    )
  );
});

self.addEventListener("message", (event) => {
  if (event.data && event.data.type === "SKIP_WAITING") {
    self.skipWaiting();
  }
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(
        keys
          .filter((key) => key !== CACHE_NAME)
          .map((key) => caches.delete(key))
      )
    )
  );
});

self.addEventListener("fetch", (event) => {
  if (event.request.method !== "GET") return;
  const url = new URL(event.request.url);
  if (url.origin !== self.location.origin) return;

  // NEVER intercept HTML navigations: let the browser natively handle redirects (301/308),
  // reloads, and directory indexes without opaqueredirect errors or reload loops.
  if (event.request.mode === "navigate") return;

  // Never intercept sw.js itself.
  if (url.pathname.endsWith("/sw.js")) return;

  event.respondWith(
    fetch(event.request)
      .then((response) => {
        if (response && response.status === 200 && !response.redirected && response.type === "basic") {
          const clone = response.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(event.request, clone));
        }
        return response;
      })
      .catch(() => caches.match(event.request))
  );
});
