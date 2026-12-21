// 원장 차량 명단 앱 설치용. 명단은 늘 인터넷에서 새로 받아요(저장해 두지 않음).
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', () => {});
