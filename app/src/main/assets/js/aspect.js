// 전체화면 비율·위치·확대 (window.__mybAR(mode), window.__mybPos(x,y,zoom)). mode 0 맞춤 1 꽉 채우기 2 4:3 3 16:9 4 늘리기
(function () {
  if (window.__mybAR) return;
  var st = null,
    mode = 0,
    ox = 50,
    oy = 50,
    zm = 1,
    fails = 0,
    exp = null;
  function on() {
    return mode !== 0 || zm !== 1 || ox !== 50 || oy !== 50;
  }
  function live(v) {
    return v && v.isConnected && !v.paused && !v.ended && v.readyState >= 2;
  }
  function fsEl() {
    return document.fullscreenElement || document.webkitFullscreenElement;
  }
  function score(v) {
    var r = v.getBoundingClientRect();
    var w = Math.max(0, Math.min(r.right, innerWidth) - Math.max(r.left, 0));
    var h = Math.max(0, Math.min(r.bottom, innerHeight) - Math.max(r.top, 0));
    var s = w * h;
    if (!v.paused && !v.ended) s += 1e9;
    if (v.readyState >= 2) s += 1e8;
    return s;
  }
  function best(list) {
    var b = null,
      bs = -1;
    for (var i = 0; i < list.length; i++) {
      var s = score(list[i]);
      if (s > bs) {
        bs = s;
        b = list[i];
      }
    }
    return b;
  }
  // 진짜 전체화면 중이면 그 영상만 대상 (다른 영상이 재생돼도 옮겨 가지 않음:
  // 인스타그램에서 전체화면 순간 피드 첫 게시물 영상이 재생되며 그쪽으로 넘어가던 문제)
  function fsVideo() {
    // 영상 확대(video_zoom.js)로 들어 올린 영상도 전체화면 영상처럼 고정
    var lv = document.querySelector('video[data-myb-lift]');
    if (lv) return lv;
    var fe = fsEl();
    if (!fe) return null;
    if (fe.tagName === 'VIDEO') return fe;
    return best(fe.querySelectorAll('video'));
  }
  function pick() {
    var fe = fsEl();
    if (fe) {
      if (fe.tagName === 'VIDEO') return fe;
      var f = best(fe.querySelectorAll('video'));
      if (f) return f;
    }
    return best(document.querySelectorAll('video'));
  }
  function apply(prefer) {
    if (!st) {
      st = document.createElement('style');
      (document.head || document.documentElement).appendChild(st);
    }
    st.textContent = '';
    exp = null;
    document.querySelectorAll('video[data-myb-ar]').forEach(function (x) {
      x.removeAttribute('data-myb-ar');
    });
    if (!on()) return;
    var v = fsVideo() || (live(prefer) ? prefer : pick());
    if (!v) return;
    v.setAttribute('data-myb-ar', '1');
    var W = innerWidth,
      H = innerHeight;
    var r = mode === 2 ? 4 / 3 : mode === 3 ? 16 / 9 : 0,
      px = 0,
      py = 0;
    if (r) {
      var w = W,
        h = H;
      if (W / H > r) {
        w = H * r;
      } else {
        h = W / r;
      }
      px = (W - w) / 2;
      py = (H - h) / 2;
    }
    var Wz = W * zm,
      Hz = H * zm,
      ex = (-(Wz - W) * ox) / 100,
      ey = (-(Hz - H) * oy) / 100;
    var base =
      'object-fit:' +
      (mode === 4 ? 'fill' : mode === 0 ? 'contain' : 'cover') +
      '!important;box-sizing:border-box!important;object-position:' +
      ox +
      '% ' +
      oy +
      '%!important;padding:' +
      py * zm +
      'px ' +
      px * zm +
      'px!important;' +
      (px || py || zm < 1 ? 'background:#000!important;' : '') +
      (zm < 1 ? 'box-shadow:0 0 0 200vmax #000!important;' : '');
    if (v === fsEl()) {
      var tx = (0.5 - ox / 100) * (zm - 1) * W,
        ty = (0.5 - oy / 100) * (zm - 1) * H;
      st.textContent =
        'html video[data-myb-ar]{' +
        base +
        (zm > 1 ? 'scale:' + zm + '!important;translate:' + tx + 'px ' + ty + 'px!important;' : '') +
        '}';
      return;
    }
    function css(l, t) {
      return (
        'html video[data-myb-ar]{' +
        base +
        'position:fixed!important;left:' +
        l +
        'px!important;top:' +
        t +
        'px!important;right:auto!important;bottom:auto!important;margin:0!important;max-width:none!important;max-height:none!important;transform:none!important;width:' +
        Wz +
        'px!important;height:' +
        Hz +
        'px!important}'
      );
    }
    var l = 0,
      t = 0;
    for (var k = 0; k < 3; k++) {
      st.textContent = css(l + ex, t + ey);
      var b = v.getBoundingClientRect();
      var dl = b.left - ex,
        dt = b.top - ey;
      if (Math.abs(dl) <= 1 && Math.abs(dt) <= 1) break;
      l -= dl;
      t -= dt;
    }
    exp = { x: ex, y: ey, w: Wz, h: Hz };
  }
  function offScreen(v) {
    if (!exp) return false;
    var b = v.getBoundingClientRect();
    return (
      Math.abs(b.left - exp.x) > 2 ||
      Math.abs(b.top - exp.y) > 2 ||
      Math.abs(b.width - exp.w) > 2 ||
      Math.abs(b.height - exp.h) > 2 ||
      Math.abs(innerWidth * zm - exp.w) > 2
    );
  }
  function check() {
    if (!on()) return;
    var cur = document.querySelector('video[data-myb-ar]');
    var fv = fsVideo();
    if (fv) {
      if (cur !== fv) apply();
      return;
    }
    if (!live(cur)) {
      var vs = document.querySelectorAll('video');
      for (var i = 0; i < vs.length; i++) {
        if (live(vs[i])) {
          fails = 0;
          apply(vs[i]);
          return;
        }
      }
      if (cur && !cur.isConnected) apply();
      return;
    }
    if (cur === fsEl()) return;
    if (offScreen(cur)) {
      if (fails < 5) {
        fails++;
        apply(cur);
      }
    } else {
      fails = 0;
    }
  }
  // 500ms 감시(쇼츠 검은 화면 보정)는 비율·위치를 쓰는 동안만 돎 — 맞춤·가운데·1배(on() 아님)면 할 일이 없어서 쉼.
  // 다시 깨우는 건 __mybAR·__mybPos (앱이 비율·위치를 바꿀 때만 부름). 주기 500ms는 그대로.
  var timer = 0;
  function syncTimer() {
    if (on() && !timer) timer = setInterval(check, 500);
    else if (!on() && timer) {
      clearInterval(timer);
      timer = 0;
    }
  }
  window.__mybAR = function (m) {
    mode = m;
    fails = 0;
    apply();
    syncTimer();
  };
  window.__mybPos = function (x, y, z) {
    ox = x;
    oy = y;
    if (z) zm = z;
    apply();
    syncTimer();
  };
  window.__mybAspectInfo = function () { return { on: on(), timer: !!timer }; }; // 확인용
  window.addEventListener('resize', function () {
    if (on()) {
      fails = 0;
      setTimeout(apply, 300);
    }
  });
  document.addEventListener(
    'playing',
    function (e) {
      var t = e.target;
      if (on() && t && t.tagName === 'VIDEO' && !t.hasAttribute('data-myb-ar') && !fsVideo()) {
        fails = 0;
        setTimeout(function () {
          apply(t);
        }, 60);
      }
    },
    true,
  );
  var sc = 0;
  document.addEventListener(
    'scroll',
    function () {
      if (!on()) return;
      clearTimeout(sc);
      sc = setTimeout(function () {
        fails = 0;
        check();
      }, 150);
    },
    true,
  );
  document.addEventListener(
    'transitionend',
    function () {
      if (on()) {
        fails = 0;
        check();
      }
    },
    true,
  );
})();
