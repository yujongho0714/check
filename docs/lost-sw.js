// 분실물 주인 찾기 앱 설치용. 아이들 사진은 폰에 저장해 두지 않고 늘 인터넷에서 새로 받아요.
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', () => {});
