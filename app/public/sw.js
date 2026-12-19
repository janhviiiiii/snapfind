// Keeps the app's own files on the device so it opens instantly. Your screenshots are never stored here.
const CACHE = 'snapfind-1';
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (e) =>
  e.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin || url.pathname.startsWith('/api/')) return;
  const keep = async () => {
    const res = await fetch(e.request);
    if (res.ok) (await caches.open(CACHE)).put(e.request, res.clone());
    return res;
  };
  // Built files have unique names, so a saved copy is always right. For the rest, ask the server first.
  e.respondWith(url.pathname.startsWith('/assets/')
    ? caches.match(e.request).then((hit) => hit || keep())
    : keep().catch(async () => (await caches.match(e.request)) || Response.error()));
});
