const base = new URL(self.registration.scope);
const prefix = 'meu-financeiro:' + base.pathname + ':';
const version = new URL(self.location.href).searchParams.get('v');
const key = prefix + version;
const local = path => new URL(path, base).href;

self.addEventListener('install', event => event.waitUntil((async () => {
  const cache = await caches.open(key);
  const files = ['./', 'manifest.json', 'favicon.svg', 'icon-192.png', 'icon-512.png'];
  if (version === 'dev') {
    files.push('static/js/bundle.js');
  } else {
    const response = await fetch(local('asset-manifest.json'), {cache:'no-store'});
    const manifest = await response.json();
    files.push(...Object.values(manifest.files).filter(file =>
      local(file).startsWith(local('static/')) && !file.endsWith('.map')));
  }
  await cache.addAll(files.map(local));
})()));

self.addEventListener('activate', event => event.waitUntil((async () => {
  for (const name of await caches.keys()) {
    if (name.startsWith(prefix) && name !== key) await caches.delete(name);
  }
  await self.clients.claim();
})()));

self.addEventListener('fetch', event => {
  const request = event.request;
  const url = new URL(request.url);
  if (request.method !== 'GET' || !url.href.startsWith(base.href)) return;
  const path = url.pathname.slice(base.pathname.length);
  if (request.mode === 'navigate' && (path === '' || path === 'index.html')) {
    event.respondWith(fetch(request).catch(async () => (await caches.open(key)).match(local('./'))));
  } else if (version === 'dev' && path === 'static/js/bundle.js') {
    event.respondWith(fetch(request).catch(async () => (await caches.open(key)).match(request)));
  } else if (version !== 'dev' && (path === 'favicon.svg' || path.startsWith('static/') || /^icon-(192|512)\.png$/.test(path))) {
    event.respondWith(caches.open(key).then(async cache => (await cache.match(request)) || fetch(request)));
  }
});
