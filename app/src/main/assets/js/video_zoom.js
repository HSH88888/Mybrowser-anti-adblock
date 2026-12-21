// SNS(인스타그램 등) 피드: 영상 옆 반투명 회색 동그라미 '영상 확대' 버튼.
// 튀지 않게 반투명 회색이고, 3초 동안 안 누르면 스르르 사라짐 → 화면을 만지거나 다른 영상으로 넘어가면 다시 나타남.
// 누르면 그 영상을 화면 가득(검은 바탕) 띄우고 앱에 알림(MyBrowser.videoZoom) → 앱이 주소창·메뉴를 숨김.
// 브라우저 자체 전체화면(requestFullscreen)은 쓰지 않음: 인스타그램이 그 순간 피드를 다시 그리며
// 첫 게시물 영상으로 바뀌어 보였음. 대신 영상을 제자리에서 '들어 올림'(조상들의 transform·z-index 등을 잠시 풂).
// 여러 장 게시물(사진→영상)에서는 들어 올릴 때 넘김 칸의 transform이 풀려 영상 칸이 화면 밖으로 밀리고,
// 인스타그램이 '안 보인다'며 영상을 멈춤 → 확대 중에는 사용자가 직접 멈춘 게 아니면 다시 재생.
// window.__mybLift(false): 원래대로 (앱이 확대를 끝낼 때 부름)
(function () {
  if (window.__mybZoomBtn) return;
  window.__mybZoomBtn = 1;
  var Z = '2147483647';
  var lifted = null,
    saved = [],
    backdrop = null,
    st = null;

  // ---------------------------------------------------------------- 버튼
  var host = document.createElement('div');
  host.id = 'myb-zoom-btn';
  host.style.cssText = 'position:fixed;left:0;top:0;z-index:' + Z + ';display:none;' +
    'transition:opacity .35s,visibility .35s;';
  var root = host.attachShadow ? host.attachShadow({ mode: 'open' }) : host;
  // 2.0.48 — innerHTML을 쓰지 않는다: 인스타그램(메타)이 `require-trusted-types-for 'script'` CSP를 걸면 문자열
  //   innerHTML 대입이 TypeError로 스크립트 전체가 멈춰 **버튼이 아예 안 떴다**(유튜브 2.0.28과 같은 함정).
  //   createElement·createElementNS + textContent·setAttribute로만 그린다 (HTML 대입 싱크 0건).
  var css = document.createElement('style');
  css.textContent =
    'button{width:46px;height:46px;border-radius:23px;padding:0;background:rgba(40,40,40,.42);' +
    'border:1px solid rgba(255,255,255,.28);-webkit-backdrop-filter:blur(6px);backdrop-filter:blur(6px);' +
    'display:flex;align-items:center;justify-content:center;box-shadow:0 1px 6px rgba(0,0,0,.18)}' +
    'svg{width:22px;height:22px;opacity:.92}';
  root.appendChild(css);
  var zbtn = document.createElement('button');
  zbtn.type = 'button';
  zbtn.setAttribute('aria-label', '영상 확대');
  var SVG_NS = 'http://www.w3.org/2000/svg';
  var zsvg = document.createElementNS(SVG_NS, 'svg');
  var zattrs = { viewBox: '0 0 24 24', fill: 'none', stroke: '#fff', 'stroke-width': '2.2',
    'stroke-linecap': 'round', 'stroke-linejoin': 'round' };
  for (var zk in zattrs) zsvg.setAttribute(zk, zattrs[zk]);
  var zpath = document.createElementNS(SVG_NS, 'path');
  zpath.setAttribute('d', 'M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7');
  zsvg.appendChild(zpath);
  zbtn.appendChild(zsvg);
  root.appendChild(zbtn);

  function shown(v) {
    var r = v.getBoundingClientRect();
    if (r.width < 80 || r.height < 80) return 0;
    var w = Math.max(0, Math.min(r.right, innerWidth) - Math.max(r.left, 0));
    var h = Math.max(0, Math.min(r.bottom, innerHeight) - Math.max(r.top, 0));
    return (w * h) / (r.width * r.height);
  }
  // 지금 보고 있는 영상: 절반 가까이 보이는 영상 중 화면 가운데에 가장 가까운 것
  function target() {
    var vs = document.querySelectorAll('video'),
      best = null,
      bd = 1e9,
      cy = innerHeight / 2;
    for (var i = 0; i < vs.length; i++) {
      if (shown(vs[i]) < 0.4) continue;
      var r = vs[i].getBoundingClientRect();
      var d = Math.abs((r.top + r.bottom) / 2 - cy);
      if (d < bd) {
        bd = d;
        best = vs[i];
      }
    }
    return best;
  }
  var cur = null,
    lastCur = null,
    awake = true,
    hideT = 0;
  var HIDE_MS = 3000;
  // 3초 동안 안 누르면 숨김. 숨은 동안엔 눌리지 않게(pointer-events) 해서 아래 페이지가 그대로 터치됨
  function setAwake(on) {
    awake = on;
    host.style.opacity = on ? '1' : '0';
    host.style.visibility = on ? 'visible' : 'hidden';
    host.style.pointerEvents = on ? 'auto' : 'none';
  }
  function wake() {
    setAwake(true);
    clearTimeout(hideT);
    hideT = setTimeout(function () {
      setAwake(false);
    }, HIDE_MS);
  }
  // 버튼 자리: 영상 오른쪽 바깥(공간이 있으면, 아래쪽) / 없으면 영상 안 오른쪽 위
  // (인스타그램 소리 버튼이 영상 안 오른쪽 아래에 있어서 피함)
  function place() {
    cur = lifted ? null : target();
    // 다른 영상으로 넘어가면 다시 보여 줌
    if (cur !== lastCur) {
      lastCur = cur;
      if (cur) wake();
    }
    if (!cur) {
      host.style.display = 'none';
      return;
    }
    var r = cur.getBoundingClientRect(),
      s = 46,
      x,
      y;
    if (r.right + 14 + s <= innerWidth - 4) {
      x = r.right + 14;
      y = Math.min(r.bottom, innerHeight) - s - 70;
    } else {
      x = r.right - s - 12;
      y = Math.max(r.top, 0) + 12;
    }
    y = Math.max(8, Math.min(innerHeight - s - 8, y));
    host.style.left = x + 'px';
    host.style.top = y + 'px';
    host.style.display = 'block';
  }

  // ---------------------------------------------------------------- 들어 올리기
  // 확대 중 인스타그램이 멋대로 멈추면 다시 재생 (사용자가 화면을 만진 직후 멈춘 건 그대로 둠)
  var lastTouch = 0;
  function guard() {
    var v = this;
    if (v !== lifted || v.ended) return;
    if (Date.now() - lastTouch < 700) return;
    setTimeout(function () {
      if (v === lifted && v.paused && !v.ended && Date.now() - lastTouch >= 700) {
        try {
          var p = v.play();
          if (p && p.catch) p.catch(function () {});
        } catch (x) {}
      }
    }, 0);
  }

  var KEYS = ['transform', 'filter', 'backdrop-filter', 'perspective', 'contain', 'will-change',
    'clip-path', 'mask', 'content-visibility', 'isolation', 'z-index'];
  var VALS = ['none', 'none', 'none', 'none', 'none', 'auto', 'none', 'none', 'visible', 'auto', Z];
  function keep(el) {
    saved.push([el, el.getAttribute('style')]);
  }
  // transform이 옆/위아래로 밀기만 하면 그 거리를 left/top으로 옮길 값, 아니면 null
  function moveOf(e) {
    var cs = getComputedStyle(e),
      t = cs.transform;
    if (!t || t === 'none') return null;
    var m = /^matrix\(([^)]+)\)$/.exec(t);
    if (!m) return null;
    var n = m[1].split(',').map(parseFloat);
    if (n.length !== 6 || n[0] !== 1 || n[1] !== 0 || n[2] !== 0 || n[3] !== 1) return null;
    var tx = n[4],
      ty = n[5];
    if (!tx && !ty) return null;
    var pos = cs.position;
    if (pos === 'sticky') return null;
    if (pos === 'static') pos = 'relative';
    var l = parseFloat(cs.left),
      tp = parseFloat(cs.top);
    if (pos === 'relative') {
      l = isNaN(l) ? 0 : l;
      tp = isNaN(tp) ? 0 : tp;
    } else {
      // absolute·fixed: 지금 자리(left/top)가 숫자가 아니면 옮기지 않음
      if (isNaN(l) || isNaN(tp)) return null;
    }
    return { pos: pos, left: l + tx, top: tp + ty };
  }
  function lift(v) {
    if (lifted) unlift();
    lifted = v;
    v.setAttribute('data-myb-lift', '1');
    v.addEventListener('pause', guard);
    // 영상을 품은 조상들이 transform·z-index 등으로 영상을 가두거나 덮지 못하게 잠시 풂
    // 단, 옆으로 '밀기만' 한 transform(여러 장 게시물의 넘김 칸)은 풀면 영상 칸이 화면 밖으로 밀려
    // 인스타그램이 '안 보임'으로 보고 계속 멈춤 → 멈춤·재생 반복으로 0.5배속처럼 느려졌음.
    // 그래서 같은 거리만큼 left/top으로 옮겨 제자리를 지킴 (left/top은 영상 위치 기준을 바꾸지 않음)
    var els = [], shift = [];
    for (var e = v.parentElement; e && e !== document.documentElement; e = e.parentElement) {
      els.push(e);
      shift.push(moveOf(e));
    }
    for (var i = 0; i < els.length; i++) {
      e = els[i];
      keep(e);
      for (var k = 0; k < KEYS.length; k++) e.style.setProperty(KEYS[k], VALS[k], 'important');
      if (shift[i]) {
        var m = shift[i];
        e.style.setProperty('position', m.pos, 'important');
        e.style.setProperty('left', m.left + 'px', 'important');
        e.style.setProperty('top', m.top + 'px', 'important');
        e.style.setProperty('right', 'auto', 'important');
        e.style.setProperty('bottom', 'auto', 'important');
      }
    }
    keep(document.documentElement);
    document.documentElement.style.setProperty('overflow', 'hidden', 'important');
    if (!st) {
      st = document.createElement('style');
      st.textContent =
        'video[data-myb-lift]{position:fixed!important;left:0!important;top:0!important;right:auto!important;' +
        'bottom:auto!important;width:100vw!important;height:100vh!important;max-width:none!important;' +
        'max-height:none!important;margin:0!important;transform:none!important;object-fit:contain!important;' +
        'background:#000!important;z-index:' + Z + '!important}';
    }
    (document.head || document.documentElement).appendChild(st);
    backdrop = document.createElement('div');
    backdrop.style.cssText = 'position:fixed;left:0;top:0;width:100vw;height:100vh;background:#000;z-index:2147483646;';
    document.documentElement.appendChild(backdrop);
    try {
      if (v.paused) {
        var p = v.play();
        if (p && p.catch) p.catch(function () {});
      }
    } catch (x) {}
    host.style.display = 'none';
  }
  function unlift() {
    for (var i = saved.length - 1; i >= 0; i--) {
      if (saved[i][1] === null) saved[i][0].removeAttribute('style');
      else saved[i][0].setAttribute('style', saved[i][1]);
    }
    saved = [];
    if (lifted) {
      lifted.removeAttribute('data-myb-lift');
      lifted.removeEventListener('pause', guard);
    }
    lifted = null;
    if (backdrop && backdrop.parentNode) backdrop.parentNode.removeChild(backdrop);
    backdrop = null;
    if (st && st.parentNode) st.parentNode.removeChild(st);
    place();
  }
  window.__mybLift = function (on) {
    if (on === false) unlift();
    return !!lifted;
  };

  root.querySelector('button').addEventListener(
    'click',
    function (e) {
      e.preventDefault();
      e.stopPropagation();
      var v = cur || target();
      if (!v) return;
      lift(v);
      try {
        if (window.MyBrowser && MyBrowser.videoZoom) MyBrowser.videoZoom(true);
      } catch (x) {}
    },
    true,
  );

  var raf = 0;
  function soon() {
    if (raf) return;
    raf = requestAnimationFrame(function () {
      raf = 0;
      place();
    });
  }
  function tick() {
    if (!host.isConnected && document.body) document.body.appendChild(host);
    // 들어 올린 영상이 페이지에서 사라지면(인스타그램이 다시 그림) 원래대로
    if (lifted && !lifted.isConnected) {
      unlift();
      try {
        if (window.MyBrowser && MyBrowser.videoZoom) MyBrowser.videoZoom(false);
      } catch (x) {}
    }
    place();
  }
  tick();
  setInterval(tick, 500);
  // 화면을 만지면 다시 보여 줌 (3초 뒤 다시 숨김)
  function touched(e) {
    // 확대 버튼을 누른 것은 '사용자가 멈춤'으로 치지 않음 (누른 순간 인스타그램이 멈추므로)
    if (e && e.target !== host) lastTouch = Date.now();
    if (!lifted && cur) wake();
  }
  document.addEventListener('touchstart', touched, { capture: true, passive: true });
  document.addEventListener('pointerdown', touched, { capture: true, passive: true });
  document.addEventListener('scroll', soon, true);
  window.addEventListener('resize', soon);
})();
