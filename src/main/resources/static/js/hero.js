// Quả cầu tinh vân xanh bóng như thủy tinh, trên nền trắng, dựng bằng WebGL (ray marching)
(() => {
  const canvas = document.getElementById('orb');
  const gl = canvas && canvas.getContext('webgl', { antialias: false, powerPreference: 'high-performance' });
  if (!gl) return; // trình duyệt không hỗ trợ WebGL: giữ nền gradient trong CSS

  const DROPS = 40;
  const vertex = 'attribute vec2 p; void main(){ gl_Position = vec4(p, 0., 1.); }';
  const fragment = `
precision highp float;
uniform vec2 center, look;
uniform float radius, time;
uniform vec4 drops[${DROPS}];
uniform vec3 ringU, ringV, ringN;

float hash(vec3 p){ p = fract(p * .3183099 + .1); p *= 17.; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
float noise(vec3 x){
  vec3 i = floor(x), f = fract(x); f = f * f * (3. - 2. * f);
  return mix(mix(mix(hash(i), hash(i + vec3(1,0,0)), f.x), mix(hash(i + vec3(0,1,0)), hash(i + vec3(1,1,0)), f.x), f.y),
             mix(mix(hash(i + vec3(0,0,1)), hash(i + vec3(1,0,1)), f.x), mix(hash(i + vec3(0,1,1)), hash(i + vec3(1,1,1)), f.x), f.y), f.z);
}
float fbm(vec3 p){ float s = 0., a = .5; for (int i = 0; i < 4; i++) { s += a * noise(p); p = p * 2.03 + 1.7; a *= .5; } return s; }
mat2 rot(float a){ float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }

// khối cầu gợn sóng nhẹ
float map(vec3 p){
  float t = time * .4;
  float d = sin(2.6 * p.x + t) * sin(2.2 * p.y - t * .8) * sin(2.4 * p.z + t * .6);
  d *= .022;
  return length(p) - 1. - d;
}
vec3 normalAt(vec3 p){
  vec2 k = vec2(1., -1.) * .0025;
  return normalize(k.xyy * map(p + k.xyy) + k.yyx * map(p + k.yyx) + k.yxy * map(p + k.yxy) + k.xxx * map(p + k.xxx));
}

// môi trường giả lập: các hộp đèn để tạo vệt phản chiếu bóng
vec3 env(vec3 r){
  vec3 c = mix(vec3(.55, .66, .98), vec3(.93, .96, 1.), smoothstep(-.6, .8, r.y));
  c += vec3(.5) * smoothstep(.90, .985, dot(r, normalize(vec3(-.55, .62, .56))));
  c += vec3(.25, .3, .4) * smoothstep(.86, .99, dot(r, normalize(vec3(.82, .12, .25))));
  return c;
}

vec3 planet(vec3 p, vec3 rd){
  vec3 n = normalAt(p), r = reflect(rd, n);
  float facing = max(dot(n, -rd), 0.), fres = pow(1. - facing, 2.4);
  // nhìn xuyên vào trong: tinh vân xoáy quanh trục nghiêng
  vec3 q = p + refract(rd, n, .76) * .55;
  q.yz *= rot(.5); q.xz *= rot(time * .12);
  float len = length(q.xz);
  q.xz *= rot(3.6 * len - time * .2 + q.y * 1.4);
  float cloud = fbm(q * 2.7);
  float fine = fbm(q * 4.2 + cloud * 1.6);
  float arms = smoothstep(.38, .74, cloud);
  vec3 col = mix(vec3(.13, .24, .70), vec3(.27, .46, .95), smoothstep(.28, .62, cloud));
  col = mix(col, vec3(.50, .69, 1.), arms);
  col = mix(col, vec3(.90, .95, 1.), smoothstep(.56, .80, fine) * arms);
  col = mix(col, vec3(.95, .97, 1.), exp(-len * len * 6.) * .8);        // lõi sáng
  col *= .78 + .28 * facing;
  col = mix(col, env(r), fres * .75);                                   // lớp vỏ bóng
  vec3 l1 = normalize(vec3(-.55, .65, .7)), l2 = normalize(vec3(.75, -.35, .55));
  col += vec3(1.) * pow(max(dot(r, l1), 0.), 140.) * 1.4;
  col += vec3(.7, .85, 1.) * pow(max(dot(r, l2), 0.), 50.) * .5;
  return col;
}


void main(){
  vec2 uv = (gl_FragCoord.xy - center) / radius;
  float px = 1. / radius;
  vec3 ro = vec3(0., 0., 7.), rd = normalize(vec3(uv, 0.) - ro);
  ro.xz *= rot(look.x); rd.xz *= rot(look.x);
  ro.yz *= rot(look.y); rd.yz *= rot(look.y);

  float b = dot(ro, rd);
  float closest = length(ro - rd * b);
  vec3 col = vec3(1.);
  col = mix(col, vec3(.74, .83, 1.), exp(-max(closest - 1., 0.) * 2.6) * .6);        // quầng xanh nhạt
  vec2 sh = (uv - vec2(0., -1.32)) * vec2(.95, 5.2);
  col -= vec3(.20, .16, .05) * exp(-dot(sh, sh) * 1.4);                             // bóng đổ
  vec2 cell = floor(gl_FragCoord.xy / 7.);
  float star = hash(vec3(cell, 1.));
  col = mix(col, vec3(.35, .52, .95), step(.993, star) * smoothstep(1.6, .4, length(mod(gl_FragCoord.xy, 7.) - 3.5)) * .45);

  float tHit = 1e5, h = b * b - (dot(ro, ro) - 1.44);
  if (h > 0.) {
    float t = -b - sqrt(h), end = -b + sqrt(h), near = 1e3, nearT = t;
    for (int i = 0; i < 64; i++) {
      float d = map(ro + rd * t);
      if (d < near) { near = d; nearT = t; }
      if (d < .001 || t > end) break;
      t += d * .75;
    }
    float cover = 1. - smoothstep(0., px * 1.6, near);                 // khử răng cưa mép
    if (cover > 0.) {
      col = mix(col, planet(ro + rd * nearT, rd), cover);
      if (cover > .5) tHit = nearT;
    }
  }

  // vành đai
  float denom = dot(rd, ringN), tRing = -dot(ro, ringN) / denom;
  if (tRing > 0. && tRing < tHit) {
    vec3 p = ro + rd * tRing;
    float rr = length(vec2(dot(p, ringU), dot(p, ringV))), ang = atan(dot(p, ringV), dot(p, ringU));
    float w = px / max(abs(denom), .12), lines = 0.;
    for (int i = 0; i < 11; i++) {
      float k = 1.38 + float(i) * .075 + .012 * sin(float(i) * 7.);
      float flow = .45 + .55 * pow(.5 + .5 * sin(ang * 2. - time * (.6 - float(i) * .03) + float(i) * 2.1), 3.);
      lines += (1. - smoothstep(0., w * 1.1, abs(rr - k))) * flow;
    }
    float dust = step(.965, hash(vec3(floor(vec2(rr * 70., (ang - time * .08) * 130.)), 3.))) * smoothstep(1.35, 1.5, rr) * smoothstep(2.25, 2., rr);
    col = mix(col, tHit < 1e4 ? vec3(.88, .94, 1.) : vec3(.28, .47, .93), clamp(lines * .5 + dust * .55, 0., .85));   // trước quả cầu thì vẽ sáng
  }

  // giọt nước: hình cầu thủy tinh thật, che khuất đúng theo chiều sâu
  float best = tHit; vec4 hit = vec4(0.); float edge = 0.;
  for (int i = 0; i < ${DROPS}; i++) {
    vec3 oc = ro - drops[i].xyz;
    float bb = dot(oc, rd);
    float dist = length(oc - rd * bb), rad = drops[i].w;
    float a = 1. - smoothstep(rad - px, rad + px, dist);
    if (a > 0. && -bb < best) { best = -bb; hit = drops[i]; edge = a; }
  }
  if (edge > 0.) {
    vec3 oc = ro - hit.xyz;
    float bb = dot(oc, rd), hh = max(bb * bb - dot(oc, oc) + hit.w * hit.w, 0.);
    vec3 n = normalize(oc + rd * (-bb - sqrt(hh))), r = reflect(rd, n);
    float facing = max(dot(n, -rd), 0.), fres = pow(1. - facing, 2.);
    vec3 glass = mix(col, vec3(.42, .60, .98), .16 + fres * .7);
    glass = mix(glass, env(r), fres * .25);
    glass += vec3(1.) * pow(max(dot(r, normalize(vec3(-.55, .65, .7))), 0.), 40.) * 1.2;
    glass += vec3(.6) * pow(max(dot(n, normalize(vec3(.55, -.6, .5))), 0.), 14.);
    col = mix(col, glass, edge);
  }

  col += (hash(vec3(gl_FragCoord.xy, 7.)) - .5) / 255.;               // chống sọc màu
  gl_FragColor = vec4(col, 1.);
}`;

  function shader(type, source) {
    const s = gl.createShader(type);
    gl.shaderSource(s, source);
    gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) console.error(gl.getShaderInfoLog(s));
    return s;
  }
  const program = gl.createProgram();
  gl.attachShader(program, shader(gl.VERTEX_SHADER, vertex));
  gl.attachShader(program, shader(gl.FRAGMENT_SHADER, fragment));
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) return;
  gl.useProgram(program);
  gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  gl.enableVertexAttribArray(0);
  gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
  const at = name => gl.getUniformLocation(program, name);
  const U = { center: at('center'), radius: at('radius'), time: at('time'), look: at('look'), drops: at('drops[0]'),
              u: at('ringU'), v: at('ringV'), n: at('ringN') };

  // mặt phẳng vành đai: nhìn hơi từ trên xuống và nghiêng sang phải
  const roll = ([x, y, z]) => [x * Math.cos(.17) - y * Math.sin(.17), x * Math.sin(.17) + y * Math.cos(.17), z];
  const e = .27, ringU = roll([1, 0, 0]), ringV = roll([0, -Math.sin(e), Math.cos(e)]), ringN = roll([0, Math.cos(e), Math.sin(e)]);
  gl.uniform3fv(U.u, ringU); gl.uniform3fv(U.v, ringV); gl.uniform3fv(U.n, ringN);

  const rand = (i, k) => { const x = Math.sin(i * 127.1 + k * 311.7) * 43758.5453; return x - Math.floor(x); };
  const drops = Array.from({ length: DROPS }, (_, i) => ({
    ring: 1.38 + Math.floor(rand(i, 1) * 11) * .075, a: i / DROPS * 6.283 + rand(i, 2) * .5,
    size: .02 + Math.pow(rand(i, 3), 2.2) * .09, lift: (rand(i, 4) - .5) * .05
  }));
  const data = new Float32Array(DROPS * 4);

  const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let visible = true, running = false, mx = 0, my = 0, lx = 0, ly = 0;
  let quality = Math.min(devicePixelRatio || 1, 1.5), last = 0, slow = 0, count = 0;

  function resize() {
    const dpr = quality;
    const w = canvas.clientWidth, h = canvas.clientHeight, narrow = w < 800;
    canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
    gl.viewport(0, 0, canvas.width, canvas.height);
    gl.uniform2f(U.center, canvas.width * .5, canvas.height * (narrow ? .46 : .385));
    gl.uniform1f(U.radius, Math.min(w * (narrow ? .27 : .175), h * .25) * dpr);
  }

  function frame(ms) {
    running = false;
    const t = still ? 9 : ms / 1000;
    if (ms - last < 200) { slow += ms - last; count++; }
    last = ms;
    if (count === 45) {
      if (slow / count > 22 && quality > .7) { quality = Math.max(.7, quality * .8); resize(); }
      slow = count = 0;
    }
    lx += (mx - lx) * .04; ly += (my - ly) * .04;
    drops.forEach((d, i) => {
      const a = d.a + t * .16 / d.ring, c = Math.cos(a) * d.ring, s = Math.sin(a) * d.ring;
      for (let k = 0; k < 3; k++) data[i * 4 + k] = ringU[k] * c + ringV[k] * s + ringN[k] * d.lift;
      data[i * 4 + 3] = d.size;
    });
    gl.uniform4fv(U.drops, data);
    gl.uniform1f(U.time, t);
    gl.uniform2f(U.look, lx, ly);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    if (!still) next();
  }
  // chỉ vẽ khi trang chủ còn nằm trong màn hình
  function next() { if (visible && !running) { running = true; requestAnimationFrame(frame); } }

  addEventListener('resize', () => { resize(); next(); });
  addEventListener('pointermove', ev => { mx = (ev.clientX / innerWidth - .5) * .22; my = (ev.clientY / innerHeight - .5) * -.12; });
  new IntersectionObserver(([en]) => { visible = en.isIntersecting; next(); }).observe(canvas);
  resize();
  next();
})();
