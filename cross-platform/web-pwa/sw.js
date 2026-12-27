const CACHE_NAME = "kiradrop-pwa-v16";
const APP_SHELL = [
  "./",
  "./index.html",
  "./app.html",
  "./download/index.html",
  "./404.html",
  "./theme.css",
  "./downloads.js",
  "./manifest.json",
  "./icon.svg",
  "./qr.js",
  "./webrtc-drop.js",
  "./geohash-chat.js",
  "./video-call.js"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) =>
      Promise.allSettled(
        APP_SHELL.map((asset) =>
          fetch(asset, { cache: "no-cache" })
            .then((res) => {
              if (res && res.ok && !res.redirected) {
                return cache.put(asset, res);
              }
              return undefined;
            })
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
  self.clients.claim();
});

self.addEventListener("fetch", (event) => {
  if (event.request.method !== "GET") return;
  const url = new URL(event.request.url);
  if (url.origin !== self.location.origin) return;

  if (event.request.mode === "navigate") {
    const p = url.pathname.replace(/\/+$/, "").toLowerCase();
    if (p.endsWith("/chat") || p.endsWith("/transfer")) {
      event.respondWith(
        fetch(event.request)
          .then((res) => {
            if (res && (res.ok || (res.status >= 300 && res.status < 400))) return res;
            return caches.match("./app.html").then((c) => c || res);
          })
          .catch(() => caches.match("./app.html"))
      );
      return;
    }
    if (
      p.endsWith("/download") ||
      p.endsWith("/donload") ||
      p.endsWith("/donwload") ||
      p.endsWith("/download.html")
    ) {
      event.respondWith(
        fetch(event.request)
          .then((res) => {
            if (res && (res.ok || (res.status >= 300 && res.status < 400))) return res;
            return caches.match("./download/index.html").then((c) => c || res);
          })
          .catch(() => caches.match("./download/index.html"))
      );
      return;
    }
    return;
  }

  event.respondWith(
    caches.match(event.request).then((cached) => {
      if (cached) return cached;
      return fetch(event.request).then((response) => {
        if (!response || response.status !== 200 || response.redirected || response.type !== "basic") {
          return response;
        }
        const clone = response.clone();
        caches.open(CACHE_NAME).then((cache) => cache.put(event.request, clone));
        return response;
      });
    })
  );
});
