// 정도 차량·픽업·결석 앱 설치용 (bus-apply.html 만 맡아요. 출결 앱은 건드리지 않아요)
// 늘 인터넷에서 새로 받고, 인터넷이 끊겼을 때만 저장해 둔 화면을 보여 줘요. 신청 자료는 저장하지 않아요.
const C = 'jd2-busapp-v7';
const SHELL = ['bus-apply.html', 'bus-manifest.json', 'squish.js', 'bus-icon-192.png', 'bus-icon-512.png'];
self.addEventListener('install', e => { e.waitUntil(caches.open(C).then(c => c.addAll(SHELL)).catch(() => {})); self.skipWaiting(); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith('jd2-busapp-') && k !== C).map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  const r = e.request, u = new URL(r.url);
  if (r.method !== 'GET' || u.origin !== location.origin) return;           // Firebase 등 바깥 요청은 그대로
  if (!/\/check\/(bus-apply\.html|busreq-core\.js|squish\.js|bus-manifest\.json|bus-icon-[\w-]+\.png)$/.test(u.pathname)) return;
  e.respondWith(fetch(r).then(res => { if (res.ok){ const cp = res.clone(); caches.open(C).then(c => c.put(u.pathname.endsWith('.html') ? 'bus-apply.html' : r, cp)); } return res; })
    .catch(() => caches.match(u.pathname.endsWith('.html') ? 'bus-apply.html' : r)));
});
