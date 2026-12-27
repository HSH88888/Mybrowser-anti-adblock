// 유튜브 광고 즉시 넘기기 전용 (1.0.8 · 2안) — AdBlock.java가 유튜브 페이지에만 넣는다.
// - 광고 차단이 켜져 있을 때 유튜브 페이지(youtube.com·m.youtube.com 등)에만 앱이 넣는다.
//   이 파일도 호스트를 다시 확인하고, 두 번 넣어도 한 번만 돈다(window.__mybYtAdScrub).
// - 1.0.8 (2안) — get_watch · player 응답을 건드리지 않는다. 1.0.3~1.0.7은 fetch/XHR 응답 본문에서
//   광고 칸(adPlacements·playerAds·adSlots·adBreak*)을 지우거나 빈 배열 []로 바꿨는데,
//   1.0.7 실기기 로그에서도 video:loadstart → video:loadedmetadata 16.1초 멈춤이 그대로 재현됐고
//   광고 차단을 끄면 0초에 바로 재생됐다. 이제 원본 응답을 손대지 않고 그대로 통과시킨다
//   (scrubMode: "skip-only" · scrubbed: 0 · fields: 0).
// - ① window.fetch 는 /youtubei/v1/player · /get_watch 요청이면 응답이 온 시간(netMs)만 재고
//   원래 fetch 의 promise 와 응답을 그대로 돌려준다. 본문을 읽지 않는다(res.clone().text() 없음 · 새 Response 없음).
// - ② XMLHttpRequest 는 responseText·response 를 바꾸지 않고 요청 수만 센다.
// - ③ window.ytInitialPlayerResponse 도 건드리지 않는다.
// - ④ 플레이어에 .ad-showing · .ad-interrupting 또는 보이는 .ytp-ad-player-overlay 가 있으면
//   video 를 잠깐 음소거(끝나면 원래 muted 복원)하고, duration 이 유한하고 0보다 크면
//   currentTime = Math.max(0, duration - 0.1) 로 끝 직전까지 넘기며, playbackRate 를 잠깐 올렸다가
//   끝나면 원래 값으로 되돌리고, 보이는 건너뛰기·닫기 단추를 발견 즉시 누른다.
// - 광고 시작은 가벼운 MutationObserver 로 보고, 광고가 떠 있는 동안에만 100ms 간격으로 다시 본다.
//   0~100ms 안에 반응하도록 100ms 안쪽으로 한 번씩만 본다.
// - 광고가 끝나면(!adNow) 간격을 멈추고 원래 muted·playbackRate 를 되돌리며 observer 만 남긴다.
//   이동 직전에 광고 상태(.ad-showing 등)를 다시 확인해 본 영상을 건너뛰지 않는다.
// - 광고 데이터 추출(AdDebugExport)이 이 파일의 상태를 읽을 수 있게 window.__mybYtAdScrubInfo 를 둔다.
// - 1.0.6 지연 계측 — fetch 한 건마다 { kind, at, wall, netMs, textMs, scrubMs, bytes, fields } 를
//   최근 20건 링 버퍼(timings)에 남긴다. 1.0.8부터 본문을 읽지 않으므로 textMs·scrubMs 는 -1,
//   bytes·fields 는 0 이다. ② <video> 수명주기(loadstart·loadedmetadata·canplay·playing·waiting·stalled·emptied)는
//   document 캡처 패시브 리스너로 듣고 { kind, at, rs, ns, ct, dur, paused, muted } 를 최근 25건(videoEvents)에 남긴다.
(function () {
  if (window.__mybYtAdScrub) return;
  window.__mybYtAdScrub = 1;
  if (!/(^|\.)youtube\.com$/.test(location.hostname)) return;

  var SCRUB_MODE = 'skip-only';
  var TARGET_RE = /\/youtubei\/v1\/(?:player|get_watch)(?:[/?#]|$)/;
  var stats = { fetch: 0, xhr: 0, scrubbed: 0, fields: 0, skips: 0, seeks: 0, mutes: 0 };

  // 1.0.6 지연 계측 링 버퍼 (최근 것만 — 메모리 작게, 동작은 건드리지 않음)
  var TIMING_CAP = 20, VIDEO_CAP = 25;
  var timings = [], videoEvents = [];

  function nowMs() { return Math.round(performance.now()); }

  function pushRing(arr, cap, item) {
    arr.push(item);
    if (arr.length > cap) arr.shift();
  }

  function urlKind(u) {
    return /\/youtubei\/v1\/get_watch(?:[/?#]|$)/.test(String(u || '')) ? 'get_watch' : 'player';
  }

  function targetUrl(u) {
    if (!u) return false;
    try { return TARGET_RE.test(String(u)); } catch (e) { return false; }
  }

  // ---------------------------------------------------------------- fetch
  // 1.0.8 — 응답 본문을 읽지도 바꾸지도 않는다. 원래 promise 를 그대로 돌려주고,
  //        응답이 온 시간(netMs)만 옆에서 재서 timings 에 남긴다.
  function wrapFetch() {
    if (typeof window.fetch !== 'function') return;
    var orig = window.fetch;
    window.fetch = function (input, init) {
      var t0 = nowMs();   // fetch() 를 부른 순간 — 네트워크 RTT 의 시작
      var p = orig.apply(this, arguments);
      var u = '';
      try { u = typeof input === 'string' ? input : (input && (input.url || String(input))) || ''; } catch (e) {}
      if (!targetUrl(u) || !p || typeof p.then !== 'function') return p;
      var rec = { kind: urlKind(u), at: t0, wall: Date.now(),
        netMs: -1, textMs: -1, scrubMs: -1, bytes: 0, fields: 0 };
      p.then(function () {
        stats.fetch++;
        rec.netMs = Math.max(0, nowMs() - t0);   // 응답 promise 가 풀린 순간
        pushRing(timings, TIMING_CAP, rec);
      }, function () {
        rec.netMs = Math.max(0, nowMs() - t0);
        pushRing(timings, TIMING_CAP, rec);
      });
      return p;   // 원래 fetch 가 돌려준 promise·응답을 그대로 — 본문을 건드리지 않는다
    };
  }

  // ---------------------------------------------------------------- XMLHttpRequest
  // 1.0.8 — responseText·response 를 덮어쓰지 않는다. 대상 요청 수만 센다.
  function wrapXhr() {
    var X = window.XMLHttpRequest;
    if (!X || !X.prototype) return;
    var proto = X.prototype;
    var origOpen = proto.open, origSend = proto.send;
    if (typeof origOpen !== 'function' || typeof origSend !== 'function') return;
    proto.open = function (method, url) {
      try {
        this.__mybYtAdUrl = typeof url === 'string' ? url : (url && (url.href || String(url))) || '';
      } catch (e) {}
      return origOpen.apply(this, arguments);
    };
    proto.send = function () {
      try { if (targetUrl(this.__mybYtAdUrl)) stats.xhr++; } catch (e) {}
      return origSend.apply(this, arguments);
    };
  }

  // ---------------------------------------------------------------- DOM 즉시 넘기기
  var AD_ACTIVE_SEL = '.ad-showing, .ad-interrupting';
  var AD_OVERLAY_SEL = '.ytp-ad-player-overlay, ytm-ad-overlay, .ytm-ad-overlay';
  var SKIP_SEL = '.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-overlay-close-button';
  var SKIP_GAP = 400;       // 같은 단추를 연달아 누르지 않게 (다른 단추가 새로 뜨면 바로 누른다)
  var POLL_MS = 100;        // 광고가 떠 있는 동안에만 짧은 간격으로 다시 본다 (0~100ms 반응)
  var AD_RATE = 16;         // 광고 동안만 임시 배속 (끝나면 원래 값 복원)
  var adTimer = 0, lastSkipEl = null, lastSkipAt = 0, lastCheck = 0, trailTimer = 0;
  var saved = [];           // 광고 동안 우리가 바꾼 video 와 원래 muted·playbackRate

  function hasClass(el, c) { return !!(el && el.classList && el.classList.contains(c)); }

  function shown(el) {
    if (!el) return false;
    try {
      var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
      if (!r || !(r.width > 0 && r.height > 0)) return false;
      var cs = getComputedStyle(el);
      if (!cs) return true;
      if (cs.display === 'none' || cs.visibility === 'hidden') return false;
      if (parseFloat(cs.opacity || '1') <= 0) return false;
      return true;
    } catch (e) { return false; }
  }

  // 광고가 지금 떠 있는지 — .ad-showing/.ad-interrupting 클래스 또는 화면에 보이는 광고 덮개
  function adActive() {
    try {
      if (document.querySelector(AD_ACTIVE_SEL)) return true;
      var ov = document.querySelectorAll(AD_OVERLAY_SEL);
      for (var i = 0; i < ov.length; i++) {
        if (shown(ov[i])) return true;
      }
    } catch (e) {}
    return false;
  }

  function playerVideo() {
    var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
    var v = p && p.querySelector ? p.querySelector('video') : null;
    return v || document.querySelector('video');
  }

  // 광고에 손대기 전 원래 muted·playbackRate 를 기억해 둔다 (영상 하나당 한 번)
  function rememberVideo(v) {
    for (var i = 0; i < saved.length; i++) {
      if (saved[i].video === v) return saved[i];
    }
    var entry;
    try { entry = { video: v, muted: !!v.muted, rate: v.playbackRate }; }
    catch (e) { entry = { video: v, muted: false, rate: 1 }; }
    saved.push(entry);
    return entry;
  }

  function restoreMuted() {
    for (var i = 0; i < saved.length; i++) {
      try { saved[i].video.muted = saved[i].muted; } catch (e) {}
      try { saved[i].video.playbackRate = saved[i].rate; } catch (e) {}
    }
    saved = [];
  }

  function clickSkipButtons() {
    var now = Date.now();
    var els = document.querySelectorAll(SKIP_SEL);
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (!shown(el)) continue;
      if (el.disabled || el.getAttribute('aria-disabled') === 'true') continue;
      if (hasClass(el, 'ytp-ad-skip-button-disabled')) continue;
      if (el === lastSkipEl && now - lastSkipAt < SKIP_GAP) continue;
      try { el.click(); } catch (e) {}
      stats.skips++;
      lastSkipEl = el;
      lastSkipAt = now;
      return;
    }
  }

  function evaluate() {
    var active = adActive();
    if (!active) {
      if (adTimer) { clearInterval(adTimer); adTimer = 0; }
      if (saved.length) restoreMuted();
      return;
    }
    if (!adTimer) adTimer = setInterval(evaluate, POLL_MS);   // 광고가 떠 있는 동안에만 짧은 간격으로 다시 봄
    clickSkipButtons();
    var v = playerVideo();
    if (!v) return;
    rememberVideo(v);
    if (!adActive()) return;   // 클릭·조회 사이에 광고가 끝났으면 본 영상을 건드리지 않는다
    try {
      if (!v.muted) { v.muted = true; stats.mutes++; }
    } catch (e) {}
    try {
      var d = v.duration;
      if (typeof d === 'number' && isFinite(d) && d > 0) {
        // 끝 직전까지 보낸다 — 정확히 duration 으로 옮기면 ended 가 먼저 나 본 영상이 넘어갈 수 있다
        var target = Math.max(0, d - 0.1);
        if (Math.abs(target - v.currentTime) > 0.05) {
          v.currentTime = target;
          stats.seeks++;
        }
        try {
          if (v.playbackRate < AD_RATE) v.playbackRate = AD_RATE;
        } catch (e) {}
      }
    } catch (e) {}
  }

  // 가벼운 DOM 감시 — 광고 시작/끝을 보고, 100ms 안쪽으로 한 번씩만 본다
  function scheduleCheck() {
    var now = Date.now();
    var wait = lastCheck + 100 - now;
    if (wait <= 0) { lastCheck = now; evaluate(); }
    else if (!trailTimer) {
      trailTimer = setTimeout(function () { trailTimer = 0; lastCheck = Date.now(); evaluate(); }, wait);
    }
  }

  function startObserver() {
    try {
      var obs = new MutationObserver(scheduleCheck);
      obs.observe(document.documentElement || document, {
        childList: true, subtree: true, attributes: true, attributeFilter: ['class']
      });
    } catch (e) {}
    try {
      document.addEventListener('play', scheduleCheck, true);
      document.addEventListener('loadedmetadata', scheduleCheck, true);
    } catch (e) {}
    scheduleCheck();
  }

  // ---------------------------------------------------------------- 지연 계측 (1.0.6) — <video> 수명주기
  var VIDEO_EVENTS = ['loadstart', 'loadedmetadata', 'canplay', 'playing', 'waiting', 'stalled', 'emptied'];
  var vLastAt = {};

  function onVideoEvent(ev) {
    var v = ev && ev.target;
    if (!v || v.tagName !== 'VIDEO') return;
    var type = ev.type;
    var at = nowMs();
    // 같은 이벤트가 몰려올 때만 중복을 거른다 (waiting·playing·stalled)
    if ((type === 'waiting' || type === 'playing' || type === 'stalled')
        && at - (vLastAt[type] || -1e9) < 250) return;
    vLastAt[type] = at;
    var d = v.duration;
    pushRing(videoEvents, VIDEO_CAP, {
      kind: 'video:' + type, at: at,
      rs: v.readyState, ns: v.networkState,
      ct: +(Number(v.currentTime) || 0).toFixed(2),
      dur: (typeof d === 'number' && isFinite(d)) ? +d.toFixed(1) : -1,
      paused: !!v.paused, muted: !!v.muted
    });
  }

  function listenVideoEvents() {
    for (var i = 0; i < VIDEO_EVENTS.length; i++) {
      try {
        document.addEventListener(VIDEO_EVENTS[i], onVideoEvent, { capture: true, passive: true });
      } catch (e) {
        try { document.addEventListener(VIDEO_EVENTS[i], onVideoEvent, true); } catch (e2) {}
      }
    }
  }

  wrapFetch();
  wrapXhr();
  startObserver();
  listenVideoEvents();

  // 광고 데이터 추출(AdDebugExport)에서 읽는 상태 — 다음 로그에 스크럽 없음(skip-only)과 지금 광고 여부가 남는다
  window.__mybYtAdScrubInfo = function () {
    return {
      active: true, host: String(location.hostname || ''),
      scrubMode: SCRUB_MODE,
      fetch: stats.fetch, xhr: stats.xhr, scrubbed: stats.scrubbed, fields: stats.fields,
      skips: stats.skips, adSkipCount: stats.skips, seeks: stats.seeks, mutes: stats.mutes,
      timer: !!adTimer, adNow: adActive(),
      timings: timings.slice(), videoEvents: videoEvents.slice()
    };
  };
})();
