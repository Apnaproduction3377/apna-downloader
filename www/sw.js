/* APNA Downloader service worker — caches the app shell so the installed app opens fast and works offline.
   Pages (HTML) are network-first so fixes reach users immediately; icons/manifest are cache-first. */
const CACHE = 'apna-downloader-v2';
const ASSETS = [
  './',
  './index.html',
  './video-downloader.html',
  './manifest.json',
  './icon-192.png',
  './icon-512.png'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE).then((cache) => cache.addAll(ASSETS)).then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET') return;
  var url = new URL(event.request.url);
  var isPage = event.request.mode === 'navigate' ||
    url.pathname === '/' || url.pathname.endsWith('/') ||
    url.pathname.endsWith('.html');
  if (isPage) {
    // Network-first for pages: a fix pushed to the site must reach the
    // user on the next visit, not sit behind a stale cache. Fall back to
    // the cached copy when offline.
    event.respondWith(
      fetch(event.request).then(function (res) {
        var copy = res.clone();
        caches.open(CACHE).then(function (cache) { cache.put(event.request, copy); });
        return res;
      }).catch(function () { return caches.match(event.request); })
    );
    return;
  }
  event.respondWith(
    caches.match(event.request).then((cached) => cached || fetch(event.request))
  );
});
