// Chạy: PLAYWRIGHT_MODULE=<đường dẫn playwright-core> node src/test/ui/screens.cjs
// Chỉ dùng với bản thử có dữ liệu mẫu; ảnh và kết quả nằm trong target/ui-review.
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright-core');
const fs = require('node:fs');
const path = require('node:path');
const base = process.env.UI_BASE_URL || 'http://localhost:18080';
const output = path.resolve('target/ui-review');
fs.mkdirSync(output, { recursive: true });

(async () => {
  const browser = await chromium.launch({ headless: true });
  const results = [], errors = [];
  try {
    for (const [screen, width, height] of [['desktop', 1366, 900], ['mobile', 390, 844]]) {
      const ctx = await browser.newContext({ viewport: { width, height }, geolocation: { latitude: 21.03, longitude: 105.79 }, permissions: ['geolocation'] });
      const page = await ctx.newPage();
      page.on('pageerror', e => errors.push({ screen, url: page.url(), error: e.message }));
      page.on('response', response => { if (response.url().startsWith(base) && response.status() >= 400) errors.push({ screen, url: response.url(), status: response.status() }); });
      async function visit(route, name, capture = false) {
        const response = await page.goto(base + route, { waitUntil: 'networkidle' });
        const details = await page.evaluate(() => ({
          width: document.documentElement.clientWidth,
          contentWidth: document.documentElement.scrollWidth,
          brokenImages: [...document.images].filter(i => i.offsetParent && (!i.complete || !i.naturalWidth)).map(i => i.getAttribute('src')),
          title: document.title,
          main: !!document.querySelector('main'),
          forms: document.forms.length
        }));
        results.push({ screen, route, status: response.status(), ...details });
        if (capture) await page.screenshot({ path: path.join(output, `${screen}-${name}.png`), fullPage: true });
      }
      async function login(username) {
        await page.goto(base + '/login');
        await page.locator('[name=username]').fill(username);
        await page.locator('[name=password]').fill('123456');
        await Promise.all([page.waitForURL(url => !url.pathname.includes('login')), page.locator('form[action$="/login"] button:not([type="button"])').click()]);
      }
      await visit('/', 'home', true);
      await visit('/login?quantri', 'login', true);
      await login('admin');
      const adminRoutes = ['/admin', '/admin/them', '/admin/duyet', '/admin/lich-moi-gap', '/admin/thay-doi-ho-so',
        '/admin/nguoi-dung?role=TUTOR', '/admin/nguoi-dung?students=true', '/admin/yeu-cau-xoa', '/admin/quan-tri-vien',
        '/admin/nhat-ky', '/admin/yeu-cau', '/admin/lop', '/admin/buoi-hoc', '/admin/phieu', '/admin/tranh-chap',
        '/admin/danh-gia', '/admin/thong-bao', '/admin/danh-muc?tab=AREA', '/admin/cau-hinh', '/admin/phap-ly',
        '/admin/cau-hoi', '/admin/cau-hoi?tab=test', '/admin/thong-ke', '/admin/thong-ke?tab=recruitment', '/admin/bao-cao'];
      for (const [i, route] of adminRoutes.entries()) await visit(route, `admin-${i}`, [0, 2, 5, 22].includes(i));
      for (const [list, pattern, suffixes] of [
        ['/admin/duyet', '/admin/duyet/gia-su/', ['', '/bo-sung', '/ket-luan']],
        ['/admin/nguoi-dung?role=TUTOR', '/admin/nguoi-dung/', ['']],
        ['/admin/yeu-cau', '/admin/yeu-cau/', ['']],
        ['/admin/buoi-hoc', '/admin/buoi-hoc/', ['']],
        ['/admin/phieu', '/admin/phieu/', ['']],
        ['/admin/phap-ly', '/admin/phap-ly/', ['']]
      ]) {
        await page.goto(base + list);
        const href = await page.locator(`main a[href*="${pattern}"]`).evaluateAll((links, prefix) => links.map(a => a.getAttribute('href')).find(h => new RegExp(prefix + '\\d+$').test(h)), pattern);
        if (href) for (const suffix of suffixes) await visit(href + suffix, 'detail-' + results.length, true);
      }
      await ctx.clearCookies();
      await login('0900000001');
      for (const [i, route] of ['/ph/quet', '/ph/ho-so', '/ph/ho-so?edit=true', '/gia-su', '/ph/yeu-cau/moi', '/phap-ly/bao-mat'].entries())
        await visit(route, `parent-${i}`, true);
      await page.goto(base + '/gia-su');
      const tutor = await page.locator('main a[href^="/gia-su/"]').first().getAttribute('href');
      if (tutor) await visit(tutor, 'tutor-profile', true);
      // Form nhiều người học phải gửi được bằng trình duyệt, gồm CSRF và validation.
      await page.goto(base + '/ph/ho-so');
      const add = page.locator('details').filter({ has: page.locator('summary', { hasText: 'Thêm người học' }) });
      if (await add.count()) {
        await add.locator('summary').click();
        await add.locator('[name=name]').fill(`Người học thử ${screen}`);
        await add.locator('[name=birthDate]').fill('2016-05-12');
        await add.locator('[name=consent]').check();
        await Promise.all([page.waitForNavigation(), add.locator('button').click()]);
        if (!await page.getByText(`Người học thử ${screen}`, { exact: true }).count()) throw new Error('Không lưu được người học');
      }
      await ctx.close();
    }
  } finally {
    await browser.close();
    fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify({ results, errors }, null, 2));
  }
  const failures = results.filter(r => r.status !== 200 || r.contentWidth > r.width + 1 || r.brokenImages.length || !r.main);
  console.log(JSON.stringify({ pages: results.length, failures, errors }, null, 2));
  if (failures.length || errors.length) process.exitCode = 1;
})().catch(e => { console.error(e); process.exitCode = 1; });
