// Quét gia sư quanh nhà: tâm radar là GPS (hoặc nơi học đã lưu), vòng ngoài 2 km
(() => {
  const root = document.getElementById('scan');
  if (!root) return;
  const q = s => root.querySelector(s);
  const list = q('[data-list]'), dots = q('[data-dots]'), status = q('[data-status]'), title = q('[data-title]');
  let radius = +root.dataset.radius || 1000, here = root.dataset.lat ? [+root.dataset.lat, +root.dataset.lng] : null;
  const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text) e.textContent = text; return e; };
  const initials = name => { const w = name.trim().split(/\s+/); return ((w[0]?.[0] || '') + (w.length > 1 ? w[w.length - 1][0] : '')).toUpperCase(); };
  const label = m => m < 1000 ? m + ' m' : m / 1000 + ' km';

  function draw(items) {
    dots.replaceChildren(); list.replaceChildren();
    items.forEach((t, i) => {
      const url = root.dataset.detail + t.id;
      if (t.lat != null) {
        const dy = (t.lat - here[0]) * 111320, dx = (t.lng - here[1]) * 111320 * Math.cos(here[0] * Math.PI / 180);
        const d = Math.hypot(dx, dy), k = d ? Math.min(1, d / 2000) * 46 / d : 0;
        const dot = el('a', 'mdot c' + (i % 3), initials(t.name));
        dot.href = url; dot.title = t.name;
        dot.style.left = (50 + dx * k) + '%'; dot.style.top = (50 - dy * k) + '%';
        dots.append(dot);
      }
      const row = el('div', 'near' + (i === 0 ? ' first' : ''));
      const who = el('a', 'who'); who.href = url;
      const text = el('span');
      text.append(el('b', null, t.name), el('small', null, [t.distance != null ? t.distance.toFixed(1) + ' km' : '', t.fee.toLocaleString('vi-VN') + 'đ'].filter(Boolean).join(' · ')));
      who.append(el('i', 'tav c' + (i % 3), initials(t.name)), text);
      const invite = el('a', 'btn soft', 'Mời dạy'); invite.href = url + '#moi';
      row.append(who, invite); list.append(row);
    });
    if (!items.length) list.append(el('p', 'muted', 'Chưa có gia sư đang sẵn sàng trong phạm vi này.'));
  }

  async function scan() {
    title.textContent = 'Gia sư trong bán kính ' + label(radius);
    if (!here) { dots.replaceChildren(); list.replaceChildren(); status.textContent = 'Chưa có vị trí. Cho phép GPS hoặc lưu nơi học trong Hồ sơ.'; return; }
    status.textContent = 'Đang quét…';
    try {
      const r = await fetch(root.dataset.url + '?lat=' + here[0] + '&lng=' + here[1] + '&r=' + radius);
      if (!r.ok || r.redirected) throw new Error();
      const items = await r.json();
      draw(items);
      status.textContent = 'Tìm thấy ' + items.length + ' gia sư đã xác minh trong bán kính ' + label(radius);
    } catch { status.textContent = 'Không tải được dữ liệu, hãy thử lại.'; }
  }

  function gps() {
    if (!navigator.geolocation || !window.isSecureContext) return scan();
    navigator.geolocation.getCurrentPosition(p => { here = [p.coords.latitude, p.coords.longitude]; scan(); }, scan,
      { enableHighAccuracy: true, timeout: 10000 });
  }

  root.querySelectorAll('[data-r]').forEach(b => b.addEventListener('click', () => {
    radius = +b.dataset.r;
    root.querySelectorAll('[data-r]').forEach(x => x.classList.toggle('on', x === b));
    scan();
  }));
  q('[data-gps]').addEventListener('click', gps);
  scan();
  gps();
})();
