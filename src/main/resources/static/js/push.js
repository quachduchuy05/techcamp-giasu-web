// Bật, tắt thông báo đẩy cho thiết bị này
(() => {
  const token = document.querySelector('meta[name="_csrf"]');
  const supported = 'serviceWorker' in navigator && 'PushManager' in window && window.isSecureContext;
  const cards = document.querySelectorAll('[data-push]');

  // Chưa đăng nhập (đã đăng xuất): gỡ đăng ký để người sau dùng máy không nhận thông báo của người trước
  if (!token) {
    if (supported) navigator.serviceWorker.getRegistration().then(r => r?.pushManager.getSubscription()).then(s => s?.unsubscribe()).catch(() => {});
    return;
  }

  const post = async (url, data) => {
    const res = await fetch(url, { method: 'POST', headers: { 'X-CSRF-TOKEN': token.content }, body: new URLSearchParams(data) });
    if (!res.ok) throw new Error('Máy chủ từ chối đăng ký (' + res.status + ')');
  };
  const bytes = text => Uint8Array.from(atob(text.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((text.length + 3) % 4)), c => c.charCodeAt(0));
  const code = buffer => btoa(String.fromCharCode(...new Uint8Array(buffer))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=/g, '');
  const off = () => localStorage.getItem('push-off') === '1';

  async function subscribe() {
    const registration = await navigator.serviceWorker.register('/sw.js');
    await navigator.serviceWorker.ready;
    const { key } = await (await fetch('/push/khoa')).json();
    const sub = await registration.pushManager.getSubscription()
      || await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: bytes(key) });
    await post('/push/dang-ky', { endpoint: sub.endpoint, p256dh: code(sub.getKey('p256dh')), auth: code(sub.getKey('auth')) });
  }

  function show(state, message) {
    cards.forEach(card => {
      card.hidden = false;
      const on = state === 'on';
      card.querySelector('[data-push-text]').textContent = message || (on ? 'Thiết bị này đang nhận thông báo.' : 'Bật để không lỡ lớp và tin nhắn, kể cả khi đã đóng trang.');
      card.querySelector('[data-push-on]').hidden = on || state === 'blocked';
      card.querySelector('[data-push-test]').hidden = !on;
      card.querySelector('[data-push-off]').hidden = !on;
    });
  }

  if (!supported) {
    const ios = /iPhone|iPad/.test(navigator.userAgent);
    show('blocked', ios ? 'Trên iPhone: bấm Chia sẻ → Thêm vào MH chính, rồi mở app từ biểu tượng để bật thông báo.'
      : 'Trình duyệt này chưa bật được thông báo (cần HTTPS với chứng chỉ hợp lệ).');
    return;
  }

  if (Notification.permission === 'denied') show('blocked', 'Bạn đã chặn thông báo. Hãy cho phép lại trong cài đặt của trình duyệt.');
  else if (Notification.permission === 'granted' && !off()) subscribe().then(() => show('on')).catch(e => show('off', 'Chưa đăng ký được: ' + e.message));
  else show('off');

  cards.forEach(card => {
    card.querySelector('[data-push-on]').addEventListener('click', async () => {
      if (await Notification.requestPermission() !== 'granted') return show('blocked', 'Bạn chưa cho phép thông báo.');
      localStorage.removeItem('push-off');
      try { await subscribe(); show('on'); }
      catch (e) { show('off', 'Chưa đăng ký được: ' + e.message + '. Nếu dùng Brave, hãy bật "Use Google services for push messaging".'); }
    });
    card.querySelector('[data-push-test]').addEventListener('click', () => post('/push/thu', {}).then(() => show('on', 'Đã gửi thông báo thử, chờ vài giây.')));
    card.querySelector('[data-push-off]').addEventListener('click', async () => {
      const registration = await navigator.serviceWorker.getRegistration();
      const sub = await registration?.pushManager.getSubscription();
      if (sub) { await post('/push/huy', { endpoint: sub.endpoint }); await sub.unsubscribe(); }
      localStorage.setItem('push-off', '1');
      show('off');
    });
  });
})();
