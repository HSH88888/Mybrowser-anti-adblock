// 유튜브 이어보기 (YouTubeResume.java): __mybYtResume(true/false) = 켜기/끄기.
// - youtube.com 일반 영상(/watch?v=ID, 쇼츠 제외)에서 영상 id별 재생 위치를 페이지 localStorage['mybYtResume']에 저장
//   {id: {t: 위치(초), d: 영상 길이(초), at: 저장 시각}} — 5초마다·일시정지 때. 길이 60초 이상·위치 30초 이상일 때만,
//   끝에서 20초 안이면(또는 끝나면) 그 기록을 지움. 최대 200개, 넘으면 오래된 것부터 버림.
// - 그 영상을 다시 열면 currentTime이 5초 미만일 때 저장 위치로 옮기고 "⏯ 3:21부터 이어보기" 안내(3초 뒤 사라짐).
//   주소에 t=(또는 start=, #t=)가 있으면 이어보기 안 함.
// - 유튜브는 주소만 바뀌는 SPA → 1초마다 주소의 영상 id를 보고, id가 바뀌면 새로 시작.
//   주소가 먼저 바뀌고 영상은 나중에 바뀌므로, 플레이어의 영상 id(getVideoData)가 같거나(없으면 src가 바뀌거나 처음으로 돌아갈 때)
//   새 영상으로 봄 — 옛 영상의 위치를 새 id로 저장하지 않게. 광고 중(#movie_player.ad-showing)엔 아무것도 안 함.
//   옮기는 건 저장할 때의 길이와 지금 영상 길이가 2초 안으로 같을 때만 (광고·다른 영상에 잘못 옮기지 않게).
// - 두 번 넣어도 하나만 돎.
(function () {
  if (window.__mybYtResume) return;
  var KEY = 'mybYtResume', MAX = 200;
  var on = true, timer = 0, ticks = 0;
  var cur = null; // 지금 영상 상태 {id, hasT, first, src0, ct0, fresh, tried, done, seekTo, lastTouch}
  var lastTouch = 0;

  function load() {
    try {
      var o = JSON.parse(localStorage.getItem(KEY) || '{}');
      return o && typeof o === 'object' ? o : {};
    } catch (e) {
      return {};
    }
  }
  function store(o) {
    try {
      var ids = Object.keys(o);
      if (ids.length > MAX) {
        ids.sort(function (a, b) { return (o[a].at || 0) - (o[b].at || 0); });
        for (var i = 0; i < ids.length - MAX; i++) delete o[ids[i]];
      }
      localStorage.setItem(KEY, JSON.stringify(o));
    } catch (e) {}
  }
  function urlId() {
    if (!/(^|\.)youtube\.com$/.test(location.hostname)) return null;
    if (location.pathname !== '/watch') return null; // 쇼츠(/shorts/)·첫 화면 등 제외
    var id = new URLSearchParams(location.search).get('v');
    return id && /^[\w-]{6,20}$/.test(id) ? id : null;
  }
  function urlHasT() {
    var q = new URLSearchParams(location.search);
    return q.has('t') || q.has('start') || /(^#|[#&])t=/.test(location.hash);
  }
  function player() {
    return document.getElementById('movie_player');
  }
  function video() {
    var v = document.querySelector('#movie_player video, video.html5-main-video');
    if (v) return v;
    var vs = document.querySelectorAll('video'), best = null, ba = 0;
    for (var i = 0; i < vs.length; i++) {
      var r = vs[i].getBoundingClientRect(), a = r.width * r.height;
      if (a > ba) { best = vs[i]; ba = a; }
    }
    return best;
  }
  function apiId() {
    var p = player();
    try {
      if (p && typeof p.getVideoData === 'function') return (p.getVideoData() || {}).video_id || '';
    } catch (e) {}
    return null; // 알 수 없음
  }
  function adShowing() {
    var p = player();
    return !!(p && p.classList && (p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting')));
  }
  function fmt(s) {
    s = Math.floor(s);
    var h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = s % 60;
    var mm = h ? (m < 10 ? '0' : '') + m : '' + m;
    return (h ? h + ':' : '') + mm + ':' + (x < 10 ? '0' : '') + x;
  }
  function note(text, v) {
    var n = document.getElementById('myb-yt-resume-note');
    if (!n) {
      n = document.createElement('div');
      n.id = 'myb-yt-resume-note';
      n.style.cssText = 'position:fixed;z-index:2147483647;pointer-events:none;background:rgba(0,0,0,.78);color:#fff;'
        + 'font:bold 14px sans-serif;padding:8px 12px;border-radius:16px;transition:opacity .3s;opacity:1';
      (document.body || document.documentElement).appendChild(n);
    }
    n.textContent = text;
    // 영상 왼쪽 아래 (영상이 화면 밖이면 화면 위쪽)
    var r = v ? v.getBoundingClientRect() : null, top = 70, left = 12;
    if (r && r.bottom > 60 && r.top < innerHeight) {
      top = Math.max(8, Math.min(innerHeight - 50, r.bottom - 50));
      left = Math.max(8, r.left + 12);
    }
    n.style.top = top + 'px';
    n.style.left = left + 'px';
    n.style.opacity = '1';
    n.style.display = 'block';
    clearTimeout(n.__t);
    n.__t = setTimeout(function () {
      n.style.opacity = '0';
      n.__t = setTimeout(function () { n.style.display = 'none'; }, 350);
    }, 3000);
  }

  function hideNote() {
    var n = document.getElementById('myb-yt-resume-note');
    if (n) {
      clearTimeout(n.__t);
      n.style.display = 'none';
    }
  }

  // 이 영상 요소가 지금 주소의 영상인지 (주소가 먼저 바뀌고 영상은 나중에 바뀜)
  function isFresh(v) {
    if (cur.fresh) return true;
    var a = apiId();
    if (a !== null) {
      cur.fresh = a === cur.id;
      return cur.fresh;
    }
    if (cur.first || (v.currentSrc || v.src) !== cur.src0 || (cur.ct0 >= 5 && v.currentTime < 5)) cur.fresh = true;
    return cur.fresh;
  }

  function save(v, force) {
    if (!cur || !cur.done || !isFresh(v) || adShowing()) return;
    var d = v.duration, t = v.currentTime;
    if (!isFinite(d) || d < 60) return;
    var o = load();
    if (t >= d - 20 || v.ended) {
      if (o[cur.id]) { delete o[cur.id]; store(o); }
      return;
    }
    if (t < 30) return;
    if (!force && o[cur.id] && Math.abs(o[cur.id].t - t) < 1) return;
    o[cur.id] = { t: Math.floor(t), d: Math.round(d), at: Date.now() };
    store(o);
  }

  // 다시 연 영상이면 저장 위치로 (한 영상에 한 번, 유튜브가 처음으로 되돌리면 두 번까지 다시)
  function restore(v) {
    if (cur.done) {
      // 옮긴 뒤 유튜브가 다시 처음으로 돌렸으면(화면을 안 만졌을 때만) 한 번 더
      if (cur.seekTo && cur.retry < 2 && Date.now() - cur.seekAt < 4000 && lastTouch < cur.seekAt
          && v.currentTime < 5 && cur.seekTo > 5) {
        cur.retry++;
        cur.seekAt = Date.now();
        try { v.currentTime = cur.seekTo; } catch (e) {}
      }
      return;
    }
    if (!isFresh(v) || adShowing()) return;
    var d = v.duration;
    if (!isFinite(d) || !(d > 0)) return; // 아직 길이 모름
    var s = cur.hasT ? null : load()[cur.id];
    if (!s || !(s.t >= 30)) { cur.done = true; return; }
    if (v.currentTime >= 5) { cur.done = true; return; } // 이미 다른 데서 시작함 (유튜브 자체 이어보기 등)
    if (Math.abs((s.d || 0) - d) > 2) return; // 길이가 다름 → 광고이거나 아직 옛 영상. 기다림
    if (s.t >= d - 20) { cur.done = true; return; }
    cur.done = true;
    cur.seekTo = s.t;
    cur.seekAt = Date.now();
    cur.retry = 0;
    try { v.currentTime = s.t; } catch (e) {}
    note('⏯ ' + fmt(s.t) + '부터 이어보기', v);
  }

  function tick(byTimer) {
    if (!on) return;
    if (byTimer) ticks++;
    var id = urlId();
    if (!id) {
      if (cur) hideNote();
      cur = null;
      return;
    }
    var v = video();
    if (!cur || cur.id !== id) {
      hideNote(); // 다른 영상으로 넘어가면 앞 영상 안내는 바로 치움
      cur = { id: id, hasT: urlHasT(), first: ticks === 0, src0: v ? (v.currentSrc || v.src) : '',
        ct0: v ? v.currentTime : 0, fresh: false, done: false, seekTo: 0, seekAt: 0, retry: 0 };
    }
    if (!v) return;
    restore(v);
    // 처음 몇 초 동안 길이를 모르면(광고 등) 기다리다 5초 넘게 재생되면 이어보기 포기
    if (!cur.done && isFresh(v) && !adShowing() && v.currentTime >= 5) cur.done = true;
    if (byTimer && ticks % 5 === 0) save(v, false);
  }

  ['touchstart', 'pointerdown', 'mousedown', 'keydown'].forEach(function (t) {
    window.addEventListener(t, function () { lastTouch = Date.now(); }, true);
  });
  document.addEventListener('pause', function (e) {
    if (on && cur && e.target && e.target.tagName === 'VIDEO' && e.target === video()) save(e.target, true);
  }, true);
  document.addEventListener('ended', function (e) {
    if (on && cur && e.target && e.target.tagName === 'VIDEO' && e.target === video()) save(e.target, true);
  }, true);
  document.addEventListener('loadedmetadata', function () {
    if (on) tick();
  }, true);

  window.__mybYtResume = function (x) {
    on = !!x;
    if (on && !timer) {
      ticks = 0;
      cur = null;
      timer = setInterval(function () { tick(true); }, 1000);
      tick(false);
    } else if (!on && timer) {
      clearInterval(timer);
      timer = 0;
      cur = null;
    }
    return on;
  };
})();
