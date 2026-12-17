// Bản đồ radar kiểu gọi xe: chấm vị trí trực tiếp, tia quét xoay, kết quả hiện dần
(() => {
  const root = document.getElementById('radar');
  if (!root) return;
  const mode = root.dataset.mode;                  // tutor | parent | waiting
  const status = document.getElementById('radar-status');
  const list = document.getElementById('radar-list');
  const fixed = mode === 'waiting';                // tâm là địa chỉ học, không theo thiết bị
  let radius = +root.dataset.radius || 0, here = null, accuracy = null, picked = false, busy = false, first = true, pending = false, generation = 0;
  if (root.dataset.lat) here = [+root.dataset.lat, +root.dataset.lng];

  const map = window.L ? L.map('radar-map', { zoomControl: false }).setView(here || [21.0285, 105.8542], 14) : null;
  if (map) L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '© OpenStreetMap', maxZoom: 19 }).addTo(map);
  const el = (tag, className, text) => {
    const e = document.createElement(tag);
    if (className) e.className = className;
    if (text) e.textContent = text;
    return e;
  };
  const icon = (className, size, html) => L.divIcon({ className, iconSize: size, html });
  const sweep = map && L.marker(here || [0, 0], { icon: icon('radar-icon', [300, 300], '<i class="sweep"></i><i class="ring"></i><i class="ring"></i><i class="ring"></i>'), interactive: false, zIndexOffset: -500 });
  const me = map && L.marker(here || [0, 0], { icon: icon('me-icon', [22, 22], '<i></i>'), zIndexOffset: 500 });
  const halo = map && L.circle(here || [0, 0], { radius: 0, weight: 0, fillColor: '#4f7cf3', fillOpacity: .1 });
  const range = map && L.circle(here || [0, 0], { radius: 0, color: '#4f7cf3', weight: 1.5, fillOpacity: .04 });
  const pins = map ? L.layerGroup().addTo(map) : { clearLayers() {} };
  const filters = document.getElementById('radar-filters');

  function place() {
    if (!here || !map) return;
    [sweep, me].forEach(m => m.setLatLng(here).addTo(map));
    halo.setLatLng(here).setRadius(accuracy || 0).addTo(map);
    if (radius) range.setLatLng(here).setRadius(radius).addTo(map); else range.remove();
  }
  function frame() {
    if (!here || !map) return;
    if (radius) map.flyToBounds(L.latLng(here).toBounds(radius * 2.2), { duration: .8 });
    else map.flyTo(here, 13, { duration: .8 });
  }

  const money = v => v > 0 ? v.toLocaleString('vi-VN') + 'đ/buổi' : '';
  const distance = km => km == null ? '' : km < 0.1 ? 'dưới 100m' : km < 1 ? Math.round(km * 10) * 100 + 'm' : km.toFixed(1) + ' km';

  function describe(item) {
    if (mode === 'tutor') return {
      title: `${item.subject} ${item.grade}${item.instant ? ' · Học ngay' : item.school ? ' · ' + item.school : ''}`,
      meta: [item.area, distance(item.distance) && 'Cách ' + distance(item.distance), item.schedule].filter(Boolean).join(' · '),
      pin: `${item.subject} ${item.grade}${item.fee > 0 ? ' · ' + Math.round(item.fee / 1000) + 'k' : ''}`,
      url: root.dataset.detail + item.id, action: item.instant ? 'Nhận ngay' : 'Ứng tuyển'
    };
    return {
      title: item.name + (item.verified ? ' ✔' : ''),
      meta: [item.subjects, item.grades, item.programs, distance(item.distance) && 'Cách khoảng ' + distance(item.distance),
        item.reviewCount > 0 && `★ ${item.rating.toFixed(1)} (${item.reviewCount} đánh giá)`].filter(Boolean).join(' · '),
      pin: '🎓 ' + item.name, url: root.dataset.detail + item.id, action: 'Xem hồ sơ'
    };
  }

  const dots = document.getElementById('rd2-dots');
  function drawRadar(items) {
    if (!dots) return;
    dots.replaceChildren();
    const R = radius || 2000;
    const l1 = document.getElementById('rd2-l1'), l2 = document.getElementById('rd2-l2');
    const fmt = m => m < 1000 ? m + ' m' : (m / 1000) + ' km';
    if (l1) l1.textContent = fmt(Math.round(R / 2)); if (l2) l2.textContent = fmt(R);
    if (!here) return;
    items.forEach(item => {
      if (item.lat == null) return;
      const dy = (item.lat - here[0]) * 111320, dx = (item.lng - here[1]) * 111320 * Math.cos(here[0] * Math.PI / 180);
      const dist = Math.hypot(dx, dy);
      if (dist > R) return;
      const k = dist ? Math.min(1, dist / R) * 40 / dist : 0;
      const d = describe(item);
      const a = el('a', 'rdot', mode === 'tutor' ? (item.subject || '?').slice(0, 2) : (item.name || '?').split(' ').slice(-2).map(w => w[0]).join('').toUpperCase());
      a.href = d.url; a.title = d.title;
      a.style.left = (50 + dx * k) + '%'; a.style.top = (50 - dy * k) + '%';
      dots.append(a);
    });
  }

  function draw(items) {
    const current = ++generation;
    drawRadar(items);
    pins.clearLayers();
    if (list) list.replaceChildren();
    items.forEach((item, i) => {
      const d = describe(item);
      if (map && item.lat != null && item.lng != null) setTimeout(() => {
        if (current !== generation) return;
        const label = el('div', null, d.pin);
        const marker = L.marker([item.lat, item.lng], { icon: icon('pin drop', null, label) }).addTo(pins);
        if (mode !== 'waiting') marker.on('click', () => location.href = d.url);
      }, first ? i * 220 : 0);
      if (!list || mode === 'waiting') return;
      const card = el('a', 'card radar-card');
      card.href = d.url;
      const top = el('div', 'top');
      top.append(el('h3', null, d.title), el('span', 'price', money(item.fee)));
      const foot = el('div', 'foot');
      foot.append(el('span', 'tag', mode === 'tutor' ? item.type : 'Đang sẵn sàng'), el('span', 'btn', d.action));
      if (mode === 'parent') {
        const invite = el('span', 'btn', 'Mời dạy');
        invite.addEventListener('click', e => { e.preventDefault(); location.href = d.url + '#moi'; });
        foot.append(invite);
      }
      card.append(top, el('p', 'meta', d.meta), foot);
      list.append(card);
    });
    first = false;
  }

  async function load() {
    if (mode === 'tutor') {
      const form = new FormData(document.getElementById('radar-csrf'));
      if (here) { form.set('lat', here[0]); form.set('lng', here[1]); }
      form.set('r', radius);
      form.set('save', !!here && (picked || (accuracy != null && accuracy <= 500)));
      const response = await fetch(root.dataset.url, { method: 'POST', body: form });
      if (!response.ok || response.redirected) throw new Error('Không tải được dữ liệu');
      return response.json();
    }
    const query = new URLSearchParams(filters ? new FormData(filters) : undefined);
    query.set('r', radius);
    if (here) { query.set('lat', here[0]); query.set('lng', here[1]); }
    const response = await fetch(root.dataset.url + '?' + query);
    if (!response.ok || response.redirected) throw new Error('Không tải được dữ liệu');
    return response.json();
  }

  async function scan() {
    if (busy) { pending = true; return; }
    if (mode === 'parent' && radius > 0 && !here) {
      draw([]); status.textContent = 'Cần vị trí để tìm theo bán kính. Cho phép GPS, chọn điểm trên bản đồ hoặc chọn Tất cả.'; return;
    }
    busy = true;
    root.classList.add('scanning');
    status.textContent = mode === 'tutor' ? 'Đang quét lớp quanh bạn…' : 'Đang tìm gia sư quanh bạn…';
    generation++;
    pins.clearLayers();
    first = true;
    place(); frame();
    try {
      const items = await load();
      draw(items);
      status.textContent = items.length
        ? `✨ Tìm thấy ${items.length} ${mode === 'tutor' ? 'lớp' : 'gia sư'}`
        : 'Chưa thấy ai trong phạm vi này, thử mở rộng bán kính';
    } catch { draw([]); status.textContent = 'Không tải được dữ liệu. Kiểm tra kết nối hoặc đăng nhập lại, rồi bấm Quét lại.'; }
    root.classList.remove('scanning');
    busy = false;
    if (pending) { pending = false; scan(); }
  }

  // Phụ huynh chờ gia sư nhận yêu cầu học ngay
  function waiting() {
    const started = +root.dataset.started;
    root.classList.add('scanning');
    place(); frame();
    const tick = async () => {
      try {
        const data = await (await fetch(root.dataset.url)).json();
        if (data.status === 'MATCHED') {
          root.classList.remove('scanning');
          status.textContent = `🎉 Đã tìm được gia sư ${data.tutor}!`;
          clearInterval(timer); clearInterval(clock);
          setTimeout(() => location.reload(), 2500);
        } else if (data.status !== 'OPEN') location.reload();
        else draw(data.tutors);
        count = data.tutors.length;
      } catch { /* mất mạng tạm thời: thử lại lượt sau */ }
    };
    let count = 0;
    const clock = setInterval(() => {
      if (!root.classList.contains('scanning')) return;
      const s = Math.max(0, Math.floor((Date.now() - started) / 1000));
      status.textContent = `Đang tìm gia sư… ${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}${count ? ' · ' + count + ' gia sư gần đây' : ''}`;
    }, 1000);
    const timer = setInterval(tick, 4000);
    tick();
  }

  if (fixed) return waiting();

  // theo dõi vị trí như ứng dụng gọi xe
  let started = false;
  const begin = () => { if (!started) { started = true; scan(); } };
  if (navigator.geolocation && window.isSecureContext) {
    navigator.geolocation.watchPosition(p => {
      if (picked) return;
      const next = [p.coords.latitude, p.coords.longitude];
      const moved = here ? Math.hypot(next[0] - here[0], (next[1] - here[1]) * Math.cos(next[0] * Math.PI / 180)) * 111320 : Infinity;
      accuracy = Math.round(p.coords.accuracy);
      // vị trí quá thô (đoán theo mạng) thì không đè lên vị trí đã lưu
      if (accuracy > 2000 && here) { status.textContent = 'Định vị chưa chính xác, hãy chọn vị trí trên bản đồ.'; return begin(); }
      here = next;
      place();
      if (!started) begin();
      else if (moved > 300) scan();
    }, () => begin(), { enableHighAccuracy: true, maximumAge: 5000, timeout: 15000 });
    setTimeout(begin, 6000);
  } else begin();

  document.querySelectorAll('[data-view]').forEach(b => b.addEventListener('click', () => {
    document.querySelectorAll('[data-view]').forEach(x => x.classList.toggle('on', x === b));
    const showMap = b.dataset.view === 'map';
    document.getElementById('rd2').style.display = showMap ? 'none' : '';
    document.getElementById('mapbox').style.display = showMap ? '' : 'none';
    if (showMap && map) { map.invalidateSize(); frame(); }
    if (showMap && !map) document.getElementById('radar-map').textContent = 'Bản đồ chưa tải được. Bạn vẫn có thể dùng GPS và radar để tìm kiếm.';
  }));
  document.getElementById('rescan').addEventListener('click', scan);
  document.querySelectorAll('[data-rescan]').forEach(b => b.addEventListener('click', scan));
  if (filters) {
    filters.addEventListener('submit', e => { e.preventDefault(); scan(); });
    filters.querySelectorAll('select').forEach(s => s.addEventListener('change', scan));
  }
  const locate = () => {
    if (!navigator.geolocation || !window.isSecureContext) {
      status.textContent = 'Trình duyệt cần HTTPS hoặc localhost để lấy GPS. Bạn có thể chọn vị trí trên bản đồ.'; return;
    }
    status.textContent = 'Đang lấy vị trí GPS…';
    navigator.geolocation.getCurrentPosition(p => {
      picked = false; here = [p.coords.latitude, p.coords.longitude]; accuracy = Math.round(p.coords.accuracy);
      scan();
    }, () => { status.textContent = 'Chưa lấy được GPS. Hãy cấp quyền vị trí hoặc chọn điểm trên bản đồ.'; },
    { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 });
  };
  document.getElementById('locate').addEventListener('click', locate);
  document.querySelectorAll('[data-locate]').forEach(b => b.addEventListener('click', locate));
  document.querySelectorAll('[data-radius-chip]').forEach(b => b.addEventListener('click', () => {
    radius = +b.dataset.radiusChip;
    document.querySelectorAll('[data-radius-chip]').forEach(x => x.classList.toggle('on', x === b));
    scan();
  }));
  const pick = document.getElementById('pick');
  pick.addEventListener('click', () => {
    if (!map) { status.textContent = 'Chưa tải được bản đồ để chọn vị trí. Hãy dùng GPS hoặc thử lại khi có mạng.'; return; }
    pick.classList.add('on');
    status.textContent = 'Bấm vào chỗ của bạn trên bản đồ…';
    map.getContainer().style.cursor = 'crosshair';
    map.once('click', e => {
      const at = e.latlng.wrap();
      here = [at.lat, at.lng]; accuracy = null; picked = true;
      pick.classList.remove('on');
      map.getContainer().style.cursor = '';
      scan();
    });
  });
})();
