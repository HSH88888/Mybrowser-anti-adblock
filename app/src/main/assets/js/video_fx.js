// 화질 색감 조절 (2.0.63 — 예전 '화질 개선'을 바꿈, 사용자 요청·시안 승인). 분위기 세트는 video_filter.js(필터) 몫,
// 여기는 숫자로 직접 만지는 보정만: 밝기·대비·감마·채도·색온도·틴트·빨강·초록·파랑·노이즈·선명도.
// VideoFx.java가 __mybFx({on:1,br,ct,gm,sa,tp,tn,r,g,b,nz,sp}) 로 설정 (0 = 그대로, 양쪽 칸 −50~+50·채도 −100~+100, 노이즈·선명도 0~100).
// - 대상 = 화면에 보이는 가장 큰 영상(재생 중 우선, 확대한 영상 data-myb-lift 최우선). 250ms마다 다시 고름.
// - 색은 영상의 style.filter만 건드림: CSS brightness·contrast·saturate + SVG 필터 하나(#myb-fx-grade —
//   feComponentTransfer 감마(지수)·빨강초록파랑 양(진폭), 색온도·틴트는 세 색 양에 섞음) + 선명도(#myb-fx-sharp 언샤프).
//   끄면 원래 filter 복원. 페이지(또는 화질 필터)가 filter를 바꾸면 그 값을 새 '원래 값'으로 삼는다.
// - 노이즈는 영상 위에 겹친 층(position:fixed, 터치 통과, 80ms마다 자리 흔들기)을 매 프레임 영상 자리에 맞춤.
// - 예전 가로줄·격자줄·720p 제한(2.0.25)은 2.0.63에 뺐다(질감 = 필터 몫, 720p는 색감 조절엔 필요 없음 — 사용자).
// - __mybFxCompare(true) = 잠시 원본 보기, false = 다시 효과. 두 번 넣어도 하나만 돎.
// - HTML 문자열 대입 없음(Trusted Types) — SVG도 createElementNS.
(function () {
  if (window.__mybFx) return;
  var Z = '2147483647';
  var KEYS = ['br', 'ct', 'gm', 'sa', 'tp', 'tn', 'r', 'g', 'b', 'nz', 'sp'];
  var cfg = { on: 0 };
  var compare = false;
  var target = null; // 지금 효과를 건 영상
  var mine = ''; // 그 영상에 넣은 filter 문자열 (페이지가 filter를 바꿨는지 알아보기용)
  var orig = ''; // 그 영상의 원래 style.filter
  var built = ''; // 마지막으로 넣으려 한 filter 글 (정리 전)
  var layers = null; // {grain}
  var svg = null;
  var timer = 0, raf = 0, lastGrain = 0;

  function num(v, lo, hi) {
    v = +v;
    return isNaN(v) ? 0 : Math.max(lo, Math.min(hi, v));
  }

  // ---------------------------------------------------------------- 대상 영상 고르기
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
      // 확대한 영상 > 재생 중 > 멈춤, 같은 종류끼리는 넓은 것
      var score = a + (v.hasAttribute('data-myb-lift') ? 4e8 : 0) + (!v.paused && !v.ended ? 2e8 : 0);
      if (score > bestScore) { bestScore = score; best = v; }
    }
    return best;
  }

  // ---------------------------------------------------------------- 선명하게·색감 (filter)
  var NS = 'http://www.w3.org/2000/svg';
  function svgEl(tag, attrs) {
    var e = document.createElementNS(NS, tag);
    for (var k in attrs) e.setAttribute(k, attrs[k]);
    return e;
  }
  function ensureSvg() {
    if (!svg) {
      svg = svgEl('svg', { width: '0', height: '0', 'aria-hidden': 'true' });
      svg.style.cssText = 'position:absolute;width:0;height:0;overflow:hidden;pointer-events:none';
      // 감마·빨강초록파랑 양 (2.0.63)
      var grade = svgEl('filter', { id: 'myb-fx-grade', 'color-interpolation-filters': 'sRGB' });
      var ct = svgEl('feComponentTransfer', {});
      ['feFuncR', 'feFuncG', 'feFuncB'].forEach(function (t) {
        ct.appendChild(svgEl(t, { type: 'gamma', amplitude: '1', exponent: '1', offset: '0' }));
      });
      grade.appendChild(ct);
      svg.appendChild(grade);
      // 선명도 — 언샤프(가운데 1+4k, 상하좌우 -k): 합이 1이라 밝기는 그대로, 경계만 또렷하게
      var sharp = svgEl('filter', { id: 'myb-fx-sharp', 'color-interpolation-filters': 'sRGB' });
      sharp.appendChild(svgEl('feConvolveMatrix', { order: '3', preserveAlpha: 'true', kernelMatrix: '0 0 0 0 1 0 0 0 0' }));
      svg.appendChild(sharp);
    }
    if (!svg.isConnected) (document.body || document.documentElement).appendChild(svg);
    return svg;
  }
  function gradeNeeded() {
    return cfg.gm || cfg.tp || cfg.tn || cfg.r || cfg.g || cfg.b;
  }
  function setGrade() {
    var t = cfg.tp / 100, n = cfg.tn / 100;
    // 색온도: 빨강↑파랑↓(따뜻함) · 틴트: 초록↓(분홍) / 초록↑ — 세 색 양에 섞는다
    var amp = [1 + cfg.r / 100 + t * 0.6 + n * 0.25, 1 + cfg.g / 100 - n * 0.5, 1 + cfg.b / 100 - t * 0.6 + n * 0.25];
    var ex = Math.pow(2, -cfg.gm / 50);   // 감마 +50 → 지수 0.5 (중간 밝기 올림)
    var fs = svg.querySelectorAll('#myb-fx-grade feFuncR, #myb-fx-grade feFuncG, #myb-fx-grade feFuncB');
    for (var i = 0; i < fs.length; i++) {
      fs[i].setAttribute('amplitude', Math.max(0, amp[i]).toFixed(3));
      fs[i].setAttribute('exponent', ex.toFixed(3));
    }
  }
  function setSharp(k) {
    var m = svg.querySelector('#myb-fx-sharp feConvolveMatrix');
    var s = k.toFixed(3), c = (1 + 4 * k).toFixed(3);
    m.setAttribute('kernelMatrix', '0 -' + s + ' 0 -' + s + ' ' + c + ' -' + s + ' 0 -' + s + ' 0');
  }
  function filterText() {
    if (!cfg.on || compare) return '';
    var f = [];
    if (cfg.br) f.push('brightness(' + (1 + cfg.br / 100).toFixed(3) + ')');
    if (cfg.ct) f.push('contrast(' + (1 + cfg.ct / 100).toFixed(3) + ')');
    if (cfg.sa) f.push('saturate(' + Math.max(0, 1 + cfg.sa / 100).toFixed(3) + ')');
    if (gradeNeeded()) {
      ensureSvg();
      setGrade();
      f.push('url(#myb-fx-grade)');
    }
    if (cfg.sp > 0) {
      ensureSvg();
      setSharp(cfg.sp / 100 * 0.55);
      f.push('url(#myb-fx-sharp)');
    }
    return f.join(' ');
  }
  function release(v) {
    if (!v) return;
    if (v.style.filter === mine) v.style.filter = orig; // 페이지가 그사이 바꿨으면 그 값 그대로 둠
    mine = '';
    orig = '';
    built = '';
  }
  function applyFilter(v) {
    var ours = filterText();
    if (v !== target) {
      release(target);
      target = v;
      if (v) {
        orig = v.style.filter || '';
        built = '';
      }
    }
    if (!v) return;
    // 페이지가 filter를 바꿨으면 그 값을 새 '원래 값'으로 삼음
    if (mine && v.style.filter !== mine) {
      orig = v.style.filter || '';
      built = '';
    }
    var want = ours ? (orig ? orig + ' ' : '') + ours : orig;
    if (want !== built) {
      v.style.filter = want;
      built = want;
    }
    // 브라우저가 글을 정리해서 돌려주므로(따옴표·숫자 모양) 다시 읽은 값을 기억
    mine = v.style.filter;
  }

  // ---------------------------------------------------------------- 겹친 층 (그레인·가로줄·격자)
  function noiseTile() {
    var c = document.createElement('canvas');
    c.width = c.height = 128;
    var x = c.getContext('2d');
    if (!x) return '';
    var d = x.createImageData(128, 128), p = d.data;
    for (var i = 0; i < p.length; i += 4) {
      // 가운데 회색(128) 둘레로 흔들리는 노이즈 → overlay로 섞으면 밝기는 거의 그대로, 질감만
      var g = 128 + (Math.random() + Math.random() + Math.random() - 1.5) * 110;
      p[i] = p[i + 1] = p[i + 2] = g;
      p[i + 3] = 255;
    }
    x.putImageData(d, 0, 0);
    try { return c.toDataURL('image/png'); } catch (e) { return ''; }
  }
  function layer(id, css) {
    var e = document.createElement('div');
    e.id = id;
    e.setAttribute('aria-hidden', 'true');
    e.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;margin:0;padding:0;border:0;' +
      'pointer-events:none;display:none;z-index:' + Z + ';' + css;
    return e;
  }
  function ensureLayers() {
    if (layers) return;
    var tile = noiseTile();
    layers = {
      grain: layer('myb-fx-grain', 'mix-blend-mode:overlay;background-repeat:repeat;background-size:128px 128px;' +
        (tile ? 'background-image:url(' + tile + ');' : ''))
    };
  }
  function removeLayers() {
    if (!layers) return;
    for (var k in layers) if (layers[k].parentNode) layers[k].parentNode.removeChild(layers[k]);
    layers = null;
  }
  // 영상 그림이 실제로 그려지는 칸 (object-fit: contain이면 위아래/옆 검은 띠 제외)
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
  function layerParent(v) {
    var fs = document.fullscreenElement || document.webkitFullscreenElement;
    if (fs && fs !== v && fs.contains(v)) return fs;
    return document.documentElement;
  }
  function placeLayers(now) {
    raf = 0;
    if (!layers) return;
    var v = target;
    var show = { grain: cfg.nz };
    var fs = document.fullscreenElement || document.webkitFullscreenElement;
    var ok = cfg.on && !compare && v && v.isConnected && fs !== v;
    var r = ok ? contentRect(v) : null;
    var par = ok ? layerParent(v) : null;
    for (var k in layers) {
      var e = layers[k];
      if (!ok || !show[k]) {
        if (e.style.display !== 'none') e.style.display = 'none';
        continue;
      }
      // html 끝에 붙임 → 같은 z-index(최대)인 확대 영상(body 안)보다 위
      if (e.parentNode !== par) par.appendChild(e);
      e.style.left = r.left + 'px';
      e.style.top = r.top + 'px';
      e.style.width = r.width + 'px';
      e.style.height = r.height + 'px';
      e.style.display = 'block';
    }
    // 그레인은 80ms마다 자리를 흔들어 '살아 있는' 필름 입자처럼
    if (ok && show.grain && (now || 0) - lastGrain > 80) {
      lastGrain = now || 0;
      layers.grain.style.backgroundPosition = Math.floor(Math.random() * 128) + 'px ' + Math.floor(Math.random() * 128) + 'px';
    }
    if (ok && show.grain) raf = requestAnimationFrame(placeLayers);
  }
  function styleLayers() {
    if (!layers) return;
    layers.grain.style.opacity = (cfg.nz / 100 * 0.45).toFixed(3);
  }

  // ---------------------------------------------------------------- 한 번 맞추기
  /** 걸어 둔 것을 깨끗이 벗긴다 — 필터 복원 + 층 숨김 + 그리기 예약 취소 (화질이 올라갔을 때) */
  function clearAll() {
    applyFilter(null);                       // 원래 filter 복원 (release)
    if (layers) {
      if (raf) cancelAnimationFrame(raf);
      raf = 0;
      placeLayers(0);                        // 층을 바로 숨긴다 (display:none)
    }
  }
  function tick() {
    var v = pick();
    if (!v) {
      clearAll();
      return;
    }
    applyFilter(v);
    if (cfg.nz) {
      ensureLayers();
      styleLayers();
      if (!raf) placeLayers(performance.now());
    } else {
      removeLayers();
    }
  }
  function stopAll() {
    if (timer) clearInterval(timer);
    timer = 0;
    if (raf) cancelAnimationFrame(raf);
    raf = 0;
    release(target);
    target = null;
    removeLayers();
    if (svg && svg.parentNode) svg.parentNode.removeChild(svg);
  }

  window.__mybFx = function (c) {
    c = c || {};
    cfg = { on: c.on ? 1 : 0 };
    var any = 0;
    for (var i = 0; i < KEYS.length; i++) {
      var k = KEYS[i], lo = k === 'nz' || k === 'sp' ? 0 : (k === 'sa' ? -100 : -50), hi = k === 'nz' || k === 'sp' || k === 'sa' ? 100 : 50;
      cfg[k] = num(c[k], lo, hi);
      if (cfg[k]) any = 1;
    }
    if (!cfg.on || !any) {
      stopAll();
      return;
    }
    tick();
    if (!timer) timer = setInterval(tick, 250);
  };
  window.__mybFxCompare = function (b) {
    compare = !!b;
    if (!timer) return;
    if (raf) cancelAnimationFrame(raf);
    raf = 0;
    tick();
    if (compare) placeLayers(0); // 층 숨기기
  };
})();
