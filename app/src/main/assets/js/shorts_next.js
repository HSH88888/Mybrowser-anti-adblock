// 유튜브 쇼츠가 끝나면 다음 쇼츠로 (window.__mybSN=true일 때). 다음 버튼 → 스크롤 → ↓키 → 쓸어올리기 순서로 시도
(function () {
  if (window.__mybSNi) return;
  window.__mybSNi = 1;
  var last = 0;
  function isS() {
    return location.pathname.indexOf('/shorts/') === 0;
  }
  function vis(e) {
    var r = e.getBoundingClientRect();
    return r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < innerHeight;
  }
  function btn() {
    var q = [
      '#navigation-button-down button',
      'button[aria-label="다음 동영상"]',
      'button[aria-label="Next video"]',
      '[aria-label*="다음 동영상"]',
      '[aria-label*="Next video"]',
    ];
    for (var i = 0; i < q.length; i++) {
      var b = document.querySelector(q[i]);
      if (b && vis(b)) return b;
    }
    return null;
  }
  function scroller(v) {
    for (var e = v.parentElement; e && e !== document.documentElement; e = e.parentElement) {
      var s = getComputedStyle(e).overflowY;
      if ((s === 'auto' || s === 'scroll') && e.scrollHeight > e.clientHeight + 20) return e;
    }
    var d = document.scrollingElement;
    return d && d.scrollHeight > innerHeight + 20 ? d : null;
  }
  function swipe() {
    var x = innerWidth / 2,
      y0 = innerHeight * 0.7,
      y1 = innerHeight * 0.2,
      el = document.elementFromPoint(x, y0) || document.body;
    try {
      var mk = function (y) {
        return new Touch({
          identifier: 7,
          target: el,
          clientX: x,
          clientY: y,
          screenX: x,
          screenY: y,
          pageX: x,
          pageY: y,
        });
      };
      var ev = function (t, y, end) {
        var tc = mk(y);
        el.dispatchEvent(
          new TouchEvent(t, {
            bubbles: true,
            cancelable: true,
            composed: true,
            touches: end ? [] : [tc],
            targetTouches: end ? [] : [tc],
            changedTouches: [tc],
          }),
        );
      };
      ev('touchstart', y0);
      for (var i = 1; i <= 5; i++) ev('touchmove', y0 + ((y1 - y0) * i) / 5);
      ev('touchend', y1, true);
    } catch (e) {}
  }
  function go(v) {
    var p = location.pathname;
    last = Date.now();
    var b = btn();
    if (b) b.click();
    else {
      var s = scroller(v);
      if (s) s.scrollBy({ top: s.clientHeight, behavior: 'smooth' });
      else swipe();
    }
    setTimeout(function () {
      if (location.pathname !== p || !window.__mybSN) return;
      var k = {
        key: 'ArrowDown',
        code: 'ArrowDown',
        keyCode: 40,
        which: 40,
        bubbles: true,
        cancelable: true,
      };
      (document.activeElement || document.body).dispatchEvent(new KeyboardEvent('keydown', k));
      setTimeout(function () {
        if (location.pathname === p && window.__mybSN) swipe();
      }, 1200);
    }, 1200);
  }
  window.__mybNext = function () {
    var vs = document.querySelectorAll('video'),
      v = null;
    for (var i = 0; i < vs.length; i++) {
      if (!vs[i].paused) {
        v = vs[i];
        break;
      }
    }
    if (!v && vs.length) v = vs[0];
    if (v) go(v);
  };
  function hit(v) {
    if (!window.__mybSN || !isS() || !v || v.tagName !== 'VIDEO') return false;
    return Date.now() - last > 3000;
  }
  document.addEventListener(
    'timeupdate',
    function (e) {
      var v = e.target;
      if (!v || v.tagName !== 'VIDEO') return;
      var d = v.duration,
        t = v.currentTime,
        L = v.__mybL || 0;
      v.__mybL = t;
      if (!d || !isFinite(d) || d < 2 || v.paused || !hit(v)) return;
      if (t >= d - 0.3 || (L > d - 1.5 && t < 1)) go(v);
    },
    true,
  );
  document.addEventListener(
    'ended',
    function (e) {
      if (hit(e.target)) go(e.target);
    },
    true,
  );
})();
