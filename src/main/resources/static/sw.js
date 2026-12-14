// Chạy nền để nhận thông báo đẩy kể cả khi đã đóng trang
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));

self.addEventListener('push', e => {
  let data = {};
  try { data = e.data.json(); } catch { data = { body: e.data ? e.data.text() : '' }; }
  e.waitUntil(self.registration.showNotification(data.title || 'CoreLink', {
    body: data.body, icon: '/css/icon-192.png', badge: '/css/icon-192.png',
    vibrate: [200, 100, 200], data: { url: data.url || '/thong-bao' }
  }));
});

self.addEventListener('notificationclick', e => {
  e.notification.close();
  // chỉ mở trang của chính app
  const url = new URL(e.notification.data.url, self.location.origin);
  if (url.origin !== self.location.origin) return;
  e.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(windows => {
    const open = windows.find(w => 'focus' in w);
    return open ? open.navigate(url.href).then(w => (w || open).focus()) : self.clients.openWindow(url.href);
  }));
});
