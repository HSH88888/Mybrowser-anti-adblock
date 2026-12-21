// 10초 앞뒤 넘기기 (VideoControls 제어창의 −10초 / +10초): __mybSeek(-10) / __mybSeek(10).
// __mybSeek(초, 영상) = 그 영상을 넘김 (영상이 아니면 아래 순서로 고름).
// 대상 = 진짜 전체화면·확대(data-myb-lift) 영상 > 화면에 보이는 재생 중 영상 중 가장 큰 것 > 화면에 보이는 가장 큰 영상.
// 새 위치는 0~길이 안으로 (생방송처럼 길이가 무한이면 seekable 범위 안으로). 돌려주는 값 = 새 위치(초), 영상이 없으면 -1.
(function () {
  if (window.__mybSeek) return;
  function area(v) {
    var r = v.getBoundingClientRect();
    if (r.width < 80 || r.height < 60) return 0;
    var cs = getComputedStyle(v);
    if (cs.visibility === 'hidden' || cs.display === 'none') return 0;
    var w = Math.min(r.right, innerWidth) - Math.max(r.left, 0);
    var h = Math.min(r.bottom, innerHeight) - Math.max(r.top, 0);
    return w > 0 && h > 0 ? w * h : 0;
  }
  function pick() {
    var fs = document.fullscreenElement || document.webkitFullscreenElement;
    if (fs) {
      if (fs.tagName === 'VIDEO') return fs;
      var inner = fs.querySelector('video');
      if (inner) return inner;
    }
    var lift = document.querySelector('video[data-myb-lift]');
    if (lift) return lift;
    var vs = document.querySelectorAll('video'), best = null, bestA = 0, play = null, playA = 0;
    for (var i = 0; i < vs.length; i++) {
      var a = area(vs[i]);
      if (!a) continue;
      if (a > bestA) { best = vs[i]; bestA = a; }
      if (!vs[i].paused && !vs[i].ended && a > playA) { play = vs[i]; playA = a; }
    }
    return play || best;
  }
  window.__mybSeek = function (d, target) {
    var v = target && target.tagName === 'VIDEO' ? target : pick();
    if (!v) return -1;
    var t = (v.currentTime || 0) + (+d || 0), lo = 0, hi = v.duration;
    if (!isFinite(hi)) {
      // 생방송 등: 넘길 수 있는 범위 안으로
      var s = v.seekable;
      if (s && s.length) {
        lo = s.start(0);
        hi = s.end(s.length - 1);
      } else {
        hi = Infinity;
      }
    }
    if (isNaN(hi)) hi = Infinity;
    t = Math.max(lo, Math.min(hi, t));
    try {
      v.currentTime = t;
    } catch (e) {
      return -1;
    }
    return t;
  };
})();
