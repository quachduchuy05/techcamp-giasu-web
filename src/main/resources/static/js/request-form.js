// Tóm tắt trực tiếp cho form yêu cầu; form lộ trình đổi ngày/giờ đã chọn thành lịch, buổi đầu và khung giờ
(() => {
  const f = document.getElementById('req');
  if (!f) return;
  const q = s => document.querySelector(s);
  const money = v => Math.round(v).toLocaleString('vi-VN') + 'đ';
  const now = f.dataset.kind === 'INSTANT';
  const DAYS = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];

  function update() {
    const subject = q('[data-subject]').value, grade = q('[data-grade]').value;
    const name = [subject, grade].filter(Boolean).join(' · ');
    if (now) {
      const rank = q('[data-ranks] input:checked'), dur = +q('[data-dur] input:checked').value;
      const fee = Math.round(+rank.dataset.rate * dur / 60 / 1000) * 1000;
      q('[data-fee]').value = fee;
      q('[data-sum]').textContent = (name || 'Chọn môn và cấp lớp') + ' · ' + (dur === 30 ? '30 phút' : dur / 60 + ' giờ');
      q('[data-total]').textContent = money(fee);
      return;
    }
    const count = q('[data-count]').value, fee = q('[data-fee]').value;
    q('[data-sum]').textContent = name || 'Chưa chọn môn';
    q('[data-per]').textContent = count + ' buổi/tuần';
    q('[data-total]').textContent = fee ? '~' + money(+fee) + '/buổi' : 'Thỏa thuận';
    q('[data-trial]').textContent = f.querySelector('[name=trial]').value === 'true' ? '60 phút' : 'Không';
  }

  // buổi đầu: ngày gần nhất trong các thứ đã chọn, kể từ ngày mai
  function firstLesson(days, time) {
    const d = new Date();
    for (let i = 1; i <= 7; i++) {
      d.setDate(d.getDate() + 1);
      if (days.includes(DAYS[d.getDay()])) {
        const pad = n => String(n).padStart(2, '0');
        return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + 'T' + time;
      }
    }
    return '';
  }

  f.addEventListener('submit', e => {
    if (now) return;
    const boxes = [...f.querySelectorAll('[data-day]')], days = boxes.filter(x => x.checked).map(x => x.value);
    if (!days.length) {
      e.preventDefault();
      boxes[0].setCustomValidity('Chọn ít nhất một ngày học.');
      boxes[0].reportValidity();
      return;
    }
    const time = q('[data-time]').value, hour = +time.slice(0, 2);
    const part = hour < 12 ? 'Sáng' : hour < 18 ? 'Chiều' : 'Tối';
    q('[data-schedule]').value = days.join(', ') + ' ' + time + ' · ' + q('[data-count]').value + ' buổi/tuần';
    q('[data-start]').value = firstLesson(days, time);
    q('[data-slots]').replaceChildren(...days.map(d => {
      const i = document.createElement('input');
      i.type = 'hidden'; i.name = 'slots'; i.value = d + ' ' + part;
      return i;
    }));
  });
  f.addEventListener('input', e => { if (e.target.matches('[data-day]')) f.querySelector('[data-day]').setCustomValidity(''); update(); });
  f.addEventListener('change', update);
  update();
})();
