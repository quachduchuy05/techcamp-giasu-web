// Lấy vị trí hiện tại của thiết bị
function locate(done, fail) {
  if (!navigator.geolocation) return alert('Trình duyệt không hỗ trợ định vị.');
  navigator.geolocation.getCurrentPosition(
    p => {
      const m = Math.round(p.coords.accuracy);
      if (m > 500 && !confirm(`Thiết bị chỉ xác định được vị trí trong khoảng ${m < 1000 ? m + ' m' : (m / 1000).toFixed(1) + ' km'} nên có thể sai. Vẫn dùng vị trí này?`)) return;
      done(p.coords.latitude, p.coords.longitude);
    },
    () => fail ? fail() : alert('Không lấy được vị trí. Hãy cho phép quyền định vị (trên điện thoại cần truy cập bằng HTTPS).'),
    { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 });
}
const fill = (form, lat, lng) => { form.querySelector('[name=lat]').value = lat; form.querySelector('[name=lng]').value = lng; };

document.querySelectorAll('[data-geo]').forEach(b => b.addEventListener('click', e => locate((a, o) => {
  fill(b.closest('form'), a, o);
  b.textContent = 'Đã lấy vị trí ✓';
}, e.isTrusted ? null : () => b.textContent = '📍 Chưa lấy được vị trí, bấm để thử lại')));
document.querySelectorAll('form[data-geo-submit]').forEach(f => f.addEventListener('submit', e => {
  e.preventDefault();
  locate((a, o) => { fill(f, a, o); f.submit(); });
}));
document.querySelectorAll('form[data-confirm]').forEach(f => f.addEventListener('submit', e => {
  if (!confirm(f.dataset.confirm)) e.preventDefault();
}));
document.querySelectorAll('[data-copy]').forEach(b => b.addEventListener('click', async () => {
  const url = b.dataset.copy;
  if (navigator.share) return navigator.share({ url }).catch(() => {});
  try { await navigator.clipboard.writeText(url); b.textContent = 'Đã sao chép ✓'; }
  catch { prompt('Sao chép đường dẫn:', url); }
}));

// Cuộc trò chuyện tự làm mới
const chat = document.getElementById('chat');
if (chat) {
  chat.scrollTop = chat.scrollHeight;
  setInterval(async () => {
    const res = await fetch(location.href);
    if (!res.ok) return;
    const next = new DOMParser().parseFromString(await res.text(), 'text/html').getElementById('chat');
    if (next && next.children.length !== chat.children.length) {
      chat.innerHTML = next.innerHTML;
      chat.scrollTop = chat.scrollHeight;
    }
  }, 5000);
}

// Chờ điện thoại xác nhận đăng nhập QR
const qr = document.getElementById('qr-state');
if (qr) {
  const timer = setInterval(async () => {
    const { state } = await (await fetch(qr.dataset.url)).json();
    if (state === 'ok') { clearInterval(timer); location.href = qr.dataset.home; }
    if (state === 'expired') { clearInterval(timer); qr.textContent = 'Mã đã hết hạn, hãy tải lại trang.'; }
  }, 2000);
}

// Lọc nhanh danh sách lớp theo từ khóa và thẻ chọn
const search = document.querySelector('[data-search]');
if (search) {
  let chip = '';
  const apply = () => {
    const q = search.value.trim().toLowerCase();
    let shown = 0;
    document.querySelectorAll('[data-item]').forEach(el => {
      const text = el.dataset.item.toLowerCase();
      const ok = text.includes(q) && text.includes(chip);
      el.hidden = !ok;
      if (ok) shown++;
    });
    document.getElementById('no-match').hidden = shown > 0 || (!q && !chip);
  };
  search.addEventListener('input', apply);
  document.querySelectorAll('[data-chip]').forEach(b => b.addEventListener('click', () => {
    chip = b.classList.contains('on') ? '' : b.dataset.chip.toLowerCase();
    document.querySelectorAll('[data-chip]').forEach(x => x.classList.toggle('on', x === b && chip !== ''));
    apply();
  }));
}

// Báo vị trí so với vùng điểm danh của buổi sắp dạy
const zones = document.querySelectorAll('[data-zone]');
if (zones.length && navigator.geolocation) {
  navigator.geolocation.watchPosition(p => zones.forEach(z => {
    const rad = d => d * Math.PI / 180;
    const lat = +z.dataset.lat, lng = +z.dataset.lng, radius = +z.dataset.zone;
    const a = Math.sin(rad(lat - p.coords.latitude) / 2) ** 2
      + Math.cos(rad(lat)) * Math.cos(rad(p.coords.latitude)) * Math.sin(rad(lng - p.coords.longitude) / 2) ** 2;
    const m = Math.round(12742000 * Math.asin(Math.sqrt(a)));
    z.hidden = false;
    z.classList.toggle('out', m > radius);
    z.textContent = m > radius
      ? `● Ngoài vùng điểm danh: cách ${m < 1000 ? m + 'm' : (m / 1000).toFixed(1) + ' km'} (bán kính ${radius}m), chưa điểm danh được`
      : `● Đã vào vùng GPS điểm danh (bán kính ${radius}m)`;
  }), () => {}, { enableHighAccuracy: true });
}

// Xem trước ảnh đã chọn
document.querySelectorAll('input[type=file][data-preview]').forEach(i => i.addEventListener('change', () => {
  const file = i.files[0], target = document.getElementById(i.dataset.preview);
  if (!file) return;
  if (target.tagName === 'IMG') {
    target.src = URL.createObjectURL(file);
    target.hidden = false;
    if (target.nextElementSibling?.classList.contains('avatar')) target.nextElementSibling.hidden = true;
  } else target.textContent = '📷 ' + file.name;
}));

// Hiện/ẩn mật khẩu
document.querySelectorAll('[data-eye]').forEach(b => b.addEventListener('click', () => {
  const input = b.parentElement.querySelector('input');
  const show = input.type === 'password';
  input.type = show ? 'text' : 'password';
  b.textContent = show ? '🙈' : '👁';
  b.setAttribute('aria-label', show ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
}));

// Yêu cầu học ngay: tự gắn vị trí như ứng dụng gọi xe
if (window.isSecureContext) document.querySelectorAll('[data-geo-auto]').forEach(b => b.click());

// Thu nhỏ ảnh trước khi gửi: nhanh hơn trên điện thoại và nằm trong giới hạn dung lượng của máy chủ
document.querySelectorAll('input[type=file][accept^="image/"]').forEach(input => input.addEventListener('change', async () => {
  const file = input.files[0];
  if (!file || file.size < 400 * 1024 || !window.createImageBitmap || !window.DataTransfer) return;
  const buttons = input.form?.querySelectorAll('button:not([type=button])') || [];
  buttons.forEach(b => b.disabled = true);
  try {
    const image = await createImageBitmap(file, { imageOrientation: 'from-image' });
    const scale = Math.min(1, 1600 / Math.max(image.width, image.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(image.width * scale);
    canvas.height = Math.round(image.height * scale);
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
    const blob = await new Promise(done => canvas.toBlob(done, 'image/jpeg', .85));
    if (blob && blob.size < file.size) {
      const box = new DataTransfer();
      box.items.add(new File([blob], file.name.replace(/\.\w+$/, '') + '.jpg', { type: 'image/jpeg' }));
      input.files = box.files;
    }
  } catch { /* không đọc được thì giữ tệp gốc */ }
  buttons.forEach(b => b.disabled = false);
}));

// Trang quản trị: số liệu đếm tăng dần khi mở trang
if (document.body.classList.contains('admin-app') && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
  document.querySelectorAll('.stat b').forEach(el => {
    const match = el.textContent.trim().match(/^(\d+)(.*)$/);
    if (!match || match[1] === '0') return;
    const target = +match[1], suffix = match[2], start = performance.now();
    const step = now => {
      const t = Math.min(1, (now - start) / 900);
      el.textContent = Math.round(target * (1 - (1 - t) ** 3)) + suffix;
      if (t < 1) requestAnimationFrame(step);
    };
    requestAnimationFrame(step);
  });
}

// Soạn nhanh báo cáo buổi học theo mẫu từ vài từ khóa
document.querySelectorAll('[data-composer]').forEach(box => {
  box.querySelectorAll('[data-word]').forEach(b => b.addEventListener('click', () => b.classList.toggle('on')));
  box.querySelector('[data-compose]').addEventListener('click', e => {
    const form = box.closest('form'), words = [...box.querySelectorAll('[data-word].on')].map(b => b.dataset.word.toLowerCase());
    const topic = box.querySelector('[data-topic]').value.trim(), homework = box.querySelector('[data-homework]').value.trim();
    const { student, subject } = e.target.dataset;
    const good = words.filter(w => w === 'tiếp thu tốt' || w === 'chăm chỉ'), more = words.filter(w => !good.includes(w));
    form.content.value = `Hôm nay con ${student} học ${subject}${topic ? ', chủ đề ' + topic : ''}.`
      + (good.length ? ` Con ${good.join(' và ')}.` : '') + (more.length ? ` Con ${more.join(', ')}.` : '');
    if (homework) form.homework.value = 'Bài tập về nhà: ' + homework + '.';
    form.nextPlan.value = more.length ? `Buổi sau ôn lại phần con chưa vững${topic ? ' về ' + topic : ''} rồi mới học tiếp.`
      : 'Buổi sau tiếp tục phần kế tiếp và nâng dần độ khó.';
  });
});

// Nút khẩn cấp: hỏi lại một lần, lấy được vị trí thì kèm, không lấy được vẫn gửi ngay
document.querySelectorAll('form[data-sos]').forEach(f => f.addEventListener('submit', e => {
  e.preventDefault();
  if (!confirm('Gửi báo động khẩn cấp đến trung tâm?')) return;
  let sent = false;
  const send = () => { if (!sent) { sent = true; f.submit(); } };
  setTimeout(send, 5000);
  if (!navigator.geolocation) return send();
  navigator.geolocation.getCurrentPosition(p => { fill(f, p.coords.latitude, p.coords.longitude); send(); }, send, { enableHighAccuracy: true, timeout: 4000 });
}));

// Xuất danh thiếp thành ảnh để gửi qua mạng xã hội
document.querySelectorAll('[data-card-image]').forEach(b => b.addEventListener('click', async () => {
  const d = b.dataset, qr = new Image();
  qr.src = d.qr;
  try { await qr.decode(); } catch { return alert('Chưa tải được mã QR, hãy thử lại.'); }
  const c = document.createElement('canvas'), x = c.getContext('2d');
  c.width = 1080; c.height = 1350;
  const bg = x.createLinearGradient(0, 0, 1080, 1350);
  bg.addColorStop(0, '#eaf1ff'); bg.addColorStop(1, '#ffffff');
  x.fillStyle = bg; x.fillRect(0, 0, c.width, c.height);
  x.textAlign = 'center';
  const line = (text, y, size, color, weight = 400) => {
    if (!text) return;
    x.fillStyle = color;
    do { x.font = weight + ' ' + size + 'px "Be Vietnam Pro", system-ui, sans-serif'; size -= 2; } while (x.measureText(text).width > 980 && size > 22);
    x.fillText(text, 540, y);
  };
  line('CoreLink · Danh thiếp gia sư', 110, 36, '#4f7cf3', 700);
  line(d.name, 250, 76, '#14224a', 800);
  line(d.badge, 320, 38, '#1d8a5b', 600);
  line(d.subjects, 420, 44, '#14224a', 600);
  line(d.detail, 490, 36, '#56618a');
  line(d.fee, 590, 58, '#4f7cf3', 800);
  x.drawImage(qr, 290, 680, 500, 500);
  line('Quét mã để xem hồ sơ đầy đủ', 1260, 34, '#56618a');
  c.toBlob(async blob => {
    const file = new File([blob], 'danh-thiep-gia-su.png', { type: 'image/png' });
    if (navigator.canShare?.({ files: [file] })) return navigator.share({ files: [file] }).catch(() => {});
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob); a.download = file.name; a.click();
  }, 'image/png');
}));
