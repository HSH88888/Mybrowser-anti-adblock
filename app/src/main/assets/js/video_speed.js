// 재생 속도(배속) 유지 (PlaybackSpeed.java): __mybSpeed(1.5) = 고른 속도를 지금 영상 + 이후 새로 재생되는 영상에 적용.
// - 유튜브 등은 영상이 바뀌면 속도를 1로 되돌리므로 500ms마다 영상들을 살펴, **새 영상(영상 요소가 처음 보이거나 src가 바뀜)일 때만** 우리 값을 걸어 줌.
// - 새 영상이 잡힌 뒤 잠깐(2초 넘게 재생되고 마지막 적용에서 1.5초 지날 때까지 — 반복 재생 짧은 영상도 되게 실제 재생 시간으로 셈)은 페이지가 1로 되돌리면 다시 맞춤.
//   그 뒤에는 그 영상의 속도를 다시 건드리지 않음 → 유튜브 자체 메뉴로 바꾼 속도는 존중 (싸우지 않음).
//   잠깐 동안이라도 화면을 만진 직후(1.5초 안) 속도가 바뀌면 사용자가 바꾼 것으로 보고 손 뗌.
// - __mybSpeed(r, true) = 사용자가 앱에서 직접 고름 → 지금 있는 영상 모두 바로 그 속도로 (1이면 우리가 바꾼 영상만 1로).
// - 1배면 감시도 멈춤 (아무것도 안 건드림). 페이지에 영상이 없으면 쉬다가 영상 신호(loadedmetadata·play·playing)로 깨어남. 두 번 넣어도 하나만 돎.
(function () {
  if (window.__mybSpeed) return;
  var rate = 1, timer = 0, lastTouch = 0;
  var GRACE_PLAY = 2000, GRACE_MS = 1500;

  function key(v) {
    return v.currentSrc || v.src || '';
  }
  function now() {
    return Date.now();
  }
  function fresh(k) {
    return { src: k, start: now(), last: now(), played: 0, guard: true, mine: false, at: 0 };
  }
  function setRate(v, r) {
    var st = v.__mybSpd;
    st.mine = true;
    st.at = now();
    try {
      v.playbackRate = r;
    } catch (e) {}
  }
  // 새 영상인지 보고, 잠깐 동안은 페이지가 되돌린 속도를 다시 맞춤
  function look(v) {
    var k = key(v), st = v.__mybSpd;
    if (!st || st.src !== k) {
      // 새 영상 (처음 보거나 src가 바뀜)
      st = v.__mybSpd = fresh(k);
      if (!k) return; // 아직 src 없음 → 생기면 다시 '새 영상'으로 봄
      if (rate !== 1) setRate(v, rate);
      return;
    }
    if (!st.guard || !k) return;
    // 지켜 주는 시간이 끝났는지 (2초 넘게 재생 + 마지막 적용에서 1.5초)
    var t = now();
    if (!v.paused && !v.ended && v.readyState > 2) st.played += t - st.last;
    st.last = t;
    if (st.played > GRACE_PLAY && t - st.at > GRACE_MS) {
      st.guard = false;
      return;
    }
    if (rate !== 1 && Math.abs(v.playbackRate - rate) > 0.001) setRate(v, rate);
  }
  // 페이지에 영상이 하나도 없으면(글 페이지 등) 1초 뒤 감시를 쉼 → 영상이 생겨 loadedmetadata·play·playing이
  // 오면(아래 document 캡처 리스너) 다시 시작. 영상이 있는 동안은 예전처럼 500ms마다 (멈춰 있어도 — src가 바뀌는 걸 봐야 해서)
  var empty = 0;
  function tick() {
    var vs = document.querySelectorAll('video');
    for (var i = 0; i < vs.length; i++) look(vs[i]);
    empty = vs.length ? 0 : empty + 1;
    if (empty >= 2) stop();
  }
  function start() {
    empty = 0;
    if (!timer) timer = setInterval(tick, 500);
  }
  function stop() {
    if (timer) clearInterval(timer);
    timer = 0;
  }

  // 지켜 주는 시간 중 화면을 만진 직후 속도가 바뀌면 = 사용자가 유튜브 메뉴로 바꿈 → 그 영상은 손 뗌
  ['touchstart', 'pointerdown', 'mousedown', 'keydown'].forEach(function (t) {
    window.addEventListener(t, function () {
      lastTouch = now();
    }, true);
  });
  document.addEventListener('ratechange', function (e) {
    var v = e.target, st = v && v.__mybSpd;
    if (!st || !st.guard) return;
    if (Math.abs(v.playbackRate - rate) < 0.001) return; // 우리가 건 값
    if (lastTouch > st.start && now() - lastTouch < 1500) st.guard = false;
  }, true);
  // 새 영상이 재생되기 시작하면 500ms를 기다리지 않고 바로
  // (영상이 없어 쉬던 감시도 여기서 깨움)
  ['loadedmetadata', 'play', 'playing'].forEach(function (t) {
    document.addEventListener(t, function (e) {
      if (rate !== 1 && e.target && e.target.tagName === 'VIDEO') {
        if (t !== 'playing') look(e.target); // (예전과 같이 loadedmetadata·play 때만 바로 살핌)
        start();
      }
    }, true);
  });

  window.__mybSpeed = function (r, byUser) {
    r = +r;
    if (!(r > 0)) r = 1;
    var old = rate;
    rate = r;
    var vs = document.querySelectorAll('video');
    for (var i = 0; i < vs.length; i++) {
      var v = vs[i];
      if (!v.__mybSpd) v.__mybSpd = fresh(key(v));
      var st = v.__mybSpd;
      if (r !== 1) {
        // 앱에서 직접 고름 → 지금 영상 모두 / 페이지를 처음 열 때 → 아직 손 안 댄 영상만
        if (byUser || st.guard) {
          st.src = key(v);
          setRate(v, r);
          st.played = 0;
          st.last = now();
          st.guard = true;
        }
      } else if (byUser && st.mine && Math.abs(v.playbackRate - old) < 0.001) {
        // 1배로 되돌림: 우리가 바꾼 영상만 1로 (페이지·사용자가 바꾼 건 그대로)
        try {
          v.playbackRate = 1;
        } catch (e) {}
        st.mine = false;
        st.guard = false;
      }
    }
    if (rate !== 1) start();
    else stop();
    return rate;
  };
  window.__mybSpeedInfo = function () { return { rate: rate, timer: !!timer }; }; // 확인용
})();
