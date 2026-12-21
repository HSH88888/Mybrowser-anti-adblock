// 화질 필터 (2.0.61, 사용자 요청 — 시안 승인): 사진 앱 필터처럼 영상 분위기를 통째로 바꾼다.
// VideoFilter.java가 __mybFilter(n, k)로 고른다 (0 = 원본, 1~6 = 80년대 비디오·옛날 필름·빛바랜 폴라로이드·
// 따뜻한 노을·영화 같은 청록·흑백, 7·8·9 = 80년대 미국 영화·80년대 드라마·깨끗한 흑백 (2.0.62)).
// 10 = 영화관 필름(2.0.62 — 극장에서 보는 필름 질감: 깊은 검정·고운 알갱이·은은한 번짐·아주 약한 깜빡임).
// 깨끗한 흑백은 겹친 층이 없다(알갱이·비네트 없음 — 사용자: "그냥 깨끗한 흑백도 좋다"). 끌 때까지 모든 영상에 유지.
// k = 강도 % (0~150, 2.0.62) — 색은 함수마다 '그대로' 값에서 k만큼 옮기고, 겹친 층은 투명도로(100% 넘으면 1).
// - 대상 = 화면에 보이는 가장 큰 영상(확대 data-myb-lift > 재생 중 > 넓은 것). 250ms마다 다시 고름.
// - 색은 영상의 style.filter에 **우리 몫이 없을 때만 뒤에 덧붙인다**(이미 들어 있으면 손대지 않음).
//   화질 개선(video_fx.js)도 style.filter를 쓰는데, 서로 "원래 값"으로 삼아 끝없이 덧붙이지 않게 하려는 것.
//   끄면 우리 몫만 빼낸다.
// - 줄무늬·알갱이·비네트·색 막·▶ PLAY 글씨는 영상 위에 겹친 층(position:fixed, 터치 통과)을 매 프레임 영상 자리에 맞춤.
//   진짜 전체화면이 영상을 품은 칸이면 그 안에 붙임(영상 자체가 전체화면이면 색만).
// - HTML 문자열 대입 없음(Trusted Types) — createElement·textContent·style만.
(function () {
  if (window.__mybFilter) return;
  var Z = '2147483646';
  // 색 (CSS filter) — 시안과 같은 값 (강도 100%). [함수, 값]
  var LOOK = [
    [],
    [['saturate', 1.25], ['contrast', 1.05], ['brightness', 1.03], ['hue-rotate', -6], ['sepia', 0.1], ['blur', 0.8]],
    [['sepia', 0.4], ['contrast', 1.1], ['saturate', 0.85]],
    [['brightness', 1.08], ['contrast', 0.82], ['saturate', 0.65], ['sepia', 0.18]],
    [['sepia', 0.25], ['saturate', 1.45], ['hue-rotate', -14], ['brightness', 1.04]],
    [['contrast', 1.2], ['saturate', 1.1]],
    [['grayscale', 1], ['contrast', 1.25]],
    [['sepia', 0.22], ['saturate', 1.2], ['contrast', 1.06], ['brightness', 1.02], ['blur', 0.3]],
    [['brightness', 1.06], ['contrast', 0.86], ['saturate', 1.15], ['hue-rotate', -6], ['blur', 0.7]],
    [['grayscale', 1], ['contrast', 1.05]],
    [['contrast', 1.12], ['saturate', 1.08], ['sepia', 0.08], ['brightness', 0.98]]
  ];
  // '그대로'인 값 (강도 0%면 이 값) · 단위
  var ID = { sepia: 0, grayscale: 0, 'hue-rotate': 0, blur: 0 };
  var UNIT = { 'hue-rotate': 'deg', blur: 'px' };
  var frame = 0;
  var cur = 0, k = 1, target = null, ours = '', timer = 0, raf = 0, box = null, tile = '';

  function lookText(n, kk) {
    var out = [], L = LOOK[n] || [];
    for (var i = 0; i < L.length; i++) {
      var fn = L[i][0], id = fn in ID ? ID[fn] : 1;
      var v = id + (L[i][1] - id) * kk;
      if (fn === 'sepia' || fn === 'grayscale') v = Math.min(1, v);
      if (fn !== 'hue-rotate') v = Math.max(0, v);
      v = Math.round(v * 1000) / 1000;
      if (v === id) continue;
      out.push(fn + '(' + v + (UNIT[fn] || '') + ')');
    }
    return out.join(' ');
  }

  function visibleArea(v) {
    var r = v.getBoundingClientRect();
    if (r.width < 80 || r.height < 60) return 0;
    var cs = getComputedStyle(v);
    if (cs.visibility === 'hidden' || cs.display === 'none' || +cs.opacity === 0) return 0;
    var w = Math.min(r.right, innerWidth) - Math.max(r.left, 0);
    var h = Math.min(r.bottom, innerHeight) - Math.max(r.top, 0);
    return w > 0 && h > 0 ? w * h : 0;
  }
  function pick() {
    var vs = document.querySelectorAll('video'), best = null, bestScore = 0;
    for (var i = 0; i < vs.length; i++) {
      var v = vs[i], a = visibleArea(v);
      if (!a) continue;
      var score = a + (v.hasAttribute('data-myb-lift') ? 4e8 : 0) + (!v.paused && !v.ended ? 2e8 : 0);
      if (score > bestScore) { bestScore = score; best = v; }
    }
    return best;
  }

  // 브라우저가 정리한 모양으로 (덧붙였는지 찾을 때 같은 글자로 비교하려고)
  function norm(f) {
    if (!f) return '';
    var d = document.createElement('div');
    d.style.filter = f;
    return d.style.filter || f;
  }
  function strip(v) {
    if (!v || !ours) return;
    var f = v.style.filter || '';
    var i = f.lastIndexOf(ours);
    if (i < 0) return;
    v.style.filter = (f.slice(0, i) + f.slice(i + ours.length)).replace(/\s+/g, ' ').trim();
  }
  function applyColor(v) {
    if (v !== target) {
      strip(target);
      target = v;
    }
    if (!v || !ours) return;
    var f = v.style.filter || '';
    if (f.indexOf(ours) < 0) v.style.filter = (f ? f + ' ' : '') + ours;
  }

  // ---------------------------------------------------------------- 겹친 층
  function noiseTile() {
    var c = document.createElement('canvas');
    c.width = c.height = 128;
    var x = c.getContext('2d');
    if (!x) return '';
    var d = x.createImageData(128, 128), p = d.data;
    for (var i = 0; i < p.length; i += 4) {
      var g = 128 + (Math.random() + Math.random() + Math.random() - 1.5) * 110;
      p[i] = p[i + 1] = p[i + 2] = g;
      p[i + 3] = 255;
    }
    x.putImageData(d, 0, 0);
    try { return c.toDataURL('image/png'); } catch (e) { return ''; }
  }
  function sub(css) {
    var e = document.createElement('div');
    e.style.cssText = 'position:absolute;left:0;top:0;right:0;bottom:0;pointer-events:none;' + css;
    return e;
  }
  function grain(op) {
    if (!tile) tile = noiseTile();
    if (!tile) return null;
    // 2.0.62: 매 프레임 자리를 흔들어 '살아 있는' 노이즈로 (멈춘 알갱이는 화면에 붙은 얼룩처럼 보였다)
    var e = sub('opacity:' + op + ';mix-blend-mode:overlay;background-repeat:repeat;background-size:128px 128px;' +
      'background-image:url(' + tile + ')');
    e.className = 'myb-flt-grain';
    return e;
  }
  function vignette(rgba, px) {
    return sub('box-shadow:inset 0 0 ' + px + 'px ' + rgba);
  }
  function stamp() {
    var t = document.createElement('div');
    t.className = 'myb-flt-stamp';
    t.style.cssText = 'position:absolute;left:0;top:0;right:0;bottom:0;pointer-events:none;color:#fff;' +
      'font:bold 14px/1 monospace;text-shadow:0 0 3px rgba(0,0,0,.7);opacity:.7';
    var p = document.createElement('div');
    p.textContent = '▶ PLAY';
    p.style.cssText = 'position:absolute;left:14px;top:12px';
    var m = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'], n = new Date();
    var d = document.createElement('div');
    d.textContent = m[n.getMonth()] + '.' + (n.getDate() < 10 ? '0' : '') + n.getDate() + ' 1986';
    d.style.cssText = 'position:absolute;right:14px;bottom:12px';
    t.appendChild(p);
    t.appendChild(d);
    return t;
  }
  function buildBox(n) {
    var b = document.createElement('div');
    b.id = 'myb-filter-layer';
    b.setAttribute('aria-hidden', 'true');
    b.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;margin:0;padding:0;border:0;overflow:hidden;' +
      'pointer-events:none;display:none;z-index:' + Z;
    var parts = [];
    if (n === 1) {
      // 2.0.62 (사용자: "너무 인위적, 노이즈도 없다") — 진한 줄무늬 대신 아주 옅은 줄 + 움직이는 테이프 노이즈
      // + 천천히 내려가는 흐릿한 트래킹 띠 + 부드러운 비네트
      parts.push(grain(0.3));
      parts.push(sub('background:repeating-linear-gradient(0deg,rgba(0,0,0,.07) 0 1px,transparent 1px 3px)'));
      var band = sub('top:-12%;bottom:auto;height:7%;background:rgba(255,255,255,.07);' +
        'border-top:1px solid rgba(255,255,255,.10);border-bottom:1px solid rgba(0,0,0,.10)');
      band.className = 'myb-flt-band';
      parts.push(band);
      parts.push(vignette('rgba(0,0,0,.4)', 40));
      parts.push(stamp());
    } else if (n === 2) {
      parts.push(grain(0.22));
      parts.push(vignette('rgba(40,20,0,.6)', 60));
    } else if (n === 3) {
      parts.push(sub('background:rgba(255,236,210,.22)'));
    } else if (n === 4) {
      parts.push(sub('background:rgba(255,130,50,.16);mix-blend-mode:multiply'));
      parts.push(sub('background:rgba(255,190,120,.12)'));
    } else if (n === 5) {
      parts.push(sub('background:rgba(0,150,160,.32);mix-blend-mode:overlay'));
      parts.push(vignette('rgba(0,30,40,.5)', 50));
    } else if (n === 6) {
      parts.push(grain(0.22));
    } else if (n === 7) {
      // 80년대 미국 영화 (2.0.62) — 필름 알갱이 + 따뜻하게 번지는 빛 + 살짝 뜬 검정 + 따뜻한 비네트
      parts.push(grain(0.18));
      parts.push(sub('background:rgba(255,170,90,.10);mix-blend-mode:screen'));
      parts.push(sub('background:rgba(40,25,15,.10);mix-blend-mode:lighten'));
      parts.push(vignette('rgba(30,15,0,.45)', 50));
    } else if (n === 10) {
      // 영화관 필름 (2.0.62) — 고운 필름 알갱이(움직임) + 밝은 곳 은은한 번짐 + 부드러운 비네트 + 영사기 깜빡임
      parts.push(grain(0.14));
      parts.push(sub('background:rgba(255,200,150,.06);mix-blend-mode:screen'));
      parts.push(vignette('rgba(0,0,0,.35)', 60));
      var fl = sub('background:#000;opacity:0');
      fl.className = 'myb-flt-flicker';
      parts.push(fl);
    } else if (n === 8) {
      // 80년대 드라마 (2.0.62) — 뽀얀 분홍빛 막 + 아주 옅은 가로줄 + 옅은 비네트
      parts.push(sub('background:rgba(255,225,235,.14)'));
      parts.push(sub('background:repeating-linear-gradient(0deg,rgba(0,0,0,.08) 0 1px,transparent 1px 3px)'));
      parts.push(vignette('rgba(0,0,0,.25)', 40));
    }
    for (var i = 0; i < parts.length; i++) if (parts[i]) b.appendChild(parts[i]);
    return b;
  }
  function removeBox() {
    if (box && box.parentNode) box.parentNode.removeChild(box);
    box = null;
  }
  function contentRect(v) {
    var r = v.getBoundingClientRect();
    var fit = getComputedStyle(v).objectFit;
    var vw = v.videoWidth, vh = v.videoHeight;
    if ((fit === 'contain' || fit === 'scale-down' || !fit) && vw && vh && r.width && r.height) {
      var s = Math.min(r.width / vw, r.height / vh), w = vw * s, h = vh * s;
      return { left: r.left + (r.width - w) / 2, top: r.top + (r.height - h) / 2, width: w, height: h };
    }
    return { left: r.left, top: r.top, width: r.width, height: r.height };
  }
  function place() {
    raf = 0;
    if (!cur || !box) return;
    var v = target;
    var fs = document.fullscreenElement || document.webkitFullscreenElement;
    var ok = v && v.isConnected && fs !== v;
    if (!ok) {
      if (box.style.display !== 'none') box.style.display = 'none';
    } else {
      var par = fs && fs.contains(v) ? fs : document.documentElement;
      if (box.parentNode !== par) par.appendChild(box);
      var r = contentRect(v);
      box.style.left = r.left + 'px';
      box.style.top = r.top + 'px';
      box.style.width = r.width + 'px';
      box.style.height = r.height + 'px';
      box.style.display = k > 0 ? 'block' : 'none';
      box.style.opacity = String(Math.min(1, k));
      // ▶ PLAY 글씨는 큰 화면에서만 (작은 피드 영상에서는 거슬림)
      var st = box.querySelector('.myb-flt-stamp');
      if (st) st.style.display = r.width >= 300 ? 'block' : 'none';
      // 2.0.62: 노이즈는 두 프레임마다 자리를 흔들고, 트래킹 띠는 약 6초에 한 번 위에서 아래로
      frame++;
      if (frame % 2 === 0) {
        var gs = box.getElementsByClassName('myb-flt-grain');
        for (var i = 0; i < gs.length; i++) {
          gs[i].style.backgroundPosition = ((Math.random() * 128) | 0) + 'px ' + ((Math.random() * 128) | 0) + 'px';
        }
      }
      // 영사기 깜빡임 — 네 프레임마다 아주 조금 (0~4% 어둡게)
      var fk = box.getElementsByClassName('myb-flt-flicker')[0];
      if (fk && frame % 4 === 0) fk.style.opacity = String(Math.round(Math.random() * 40) / 1000);
      var bd = box.getElementsByClassName('myb-flt-band')[0];
      if (bd) bd.style.transform = 'translateY(' + ((frame % 360) / 360 * 1700) + '%)';
    }
    raf = requestAnimationFrame(place);
  }

  function tick() {
    applyColor(pick());
  }

  window.__mybFilter = function (n, pct) {
    n = +n || 0;
    if (n < 0 || n >= LOOK.length) n = 0;
    var kk = pct === undefined ? 1 : Math.max(0, Math.min(150, +pct || 0)) / 100;
    if (n === cur && (n === 0 || box)) {
      if (kk !== k) {
        // 강도만 바뀜 — 우리 몫을 빼고 새 강도로 다시 (층은 place가 투명도로)
        strip(target);
        k = kk;
        ours = norm(lookText(n, k));
      }
      tick();
      return;
    }
    // 이전 필터 걷어 내기
    strip(target);
    target = null;
    removeBox();
    if (timer) clearInterval(timer);
    if (raf) cancelAnimationFrame(raf);
    timer = 0;
    raf = 0;
    cur = n;
    k = kk;
    ours = norm(lookText(n, k));
    if (!n) return;
    box = buildBox(n);
    tick();
    timer = setInterval(tick, 250);
    raf = requestAnimationFrame(place);
  };
})();
