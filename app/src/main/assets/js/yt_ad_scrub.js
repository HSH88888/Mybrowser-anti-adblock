// 유튜브 광고 데이터 스크럽 + 즉시 넘기기 (AdBlock.java, 1.0.3)
// - 광고 차단이 켜져 있을 때 유튜브 페이지(youtube.com·m.youtube.com 등)에만 앱이 넣는다.
//   이 파일도 호스트를 다시 확인하고, 두 번 넣어도 한 번만 돈다(window.__mybYtAdScrub).
// - ① window.fetch · XMLHttpRequest 가 받는 /youtubei/v1/player · /youtubei/v1/get_watch
//   JSON 응답에서 광고 칸(adPlacements · playerAds · adSlots · adBreakHeartbeatParams · adBreakParams)을
//   playerResponse 안쪽까지 지운다. JSON 이 아니거나 바꿀 것이 없으면 원래 응답을 그대로 돌려준다.
//   새 Response 를 만들 때는 본문을 text 로 읽은 뒤라 content-length·content-encoding 헤더를 지운다.
// - ② 플레이어에 .ad-showing · .ad-interrupting 또는 보이는 .ytp-ad-player-overlay 가 있으면
//   video 를 잠깐 음소거(광고가 끝나면 원래 muted 로 되돌림)하고, duration 이 유한하고 0보다 크면
//   currentTime = duration 으로 넘기며, 보이는 건너뛰기·닫기 단추를 누른다.
// - 광고 시작은 가벼운 MutationObserver 로 보고, 광고가 떠 있는 동안에만 200ms 짧은 간격으로 다시 본다.
// - 광고 데이터 추출(AdDebugExport)이 이 파일의 상태를 읽을 수 있게 window.__mybYtAdScrubInfo 를 둔다.
(function () {
  if (window.__mybYtAdScrub) return;
  window.__mybYtAdScrub = 1;
  if (!/(^|\.)youtube\.com$/.test(location.hostname)) return;

  var AD_KEYS = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams', 'adBreakParams'];
  var TARGET_RE = /\/youtubei\/v1\/(?:player|get_watch)(?:[/?#]|$)/;
  var stats = { fetch: 0, xhr: 0, scrubbed: 0, fields: 0, skips: 0, seeks: 0, mutes: 0 };

  function targetUrl(u) {
    if (!u) return false;
    try { return TARGET_RE.test(String(u)); } catch (e) { return false; }
  }

  // JSON 객체에서 광고 칸을 모두 지운다 (중첩 playerResponse 포함). 지운 칸 수를 돌려준다.
  function scrubObject(o, depth) {
    if (!o || typeof o !== 'object' || depth > 60) return 0;
    var n = 0, k;
    if (Object.prototype.toString.call(o) === '[object Array]') {
      for (k = 0; k < o.length; k++) n += scrubObject(o[k], depth + 1);
      return n;
    }
    for (var i = 0; i < AD_KEYS.length; i++) {
      k = AD_KEYS[i];
      if (Object.prototype.hasOwnProperty.call(o, k)) {
        try { delete o[k]; n++; } catch (e) {}
      }
    }
    for (k in o) {
      if (Object.prototype.hasOwnProperty.call(o, k)) n += scrubObject(o[k], depth + 1);
    }
    return n;
  }

  // JSON 글에서 광고 칸을 지운다. 바꿀 것이 없거나 JSON 이 아니면 null (부른 쪽이 원래 응답을 씀).
  function scrubText(text) {
    if (typeof text !== 'string' || text.length < 2) return null;
    var t = text.replace(/^\s+/, '');
    if (t.charAt(0) !== '{' && t.charAt(0) !== '[') return null;
    var o;
    try { o = JSON.parse(t); } catch (e) { return null; }
    var n = scrubObject(o, 0);
    if (!n) return null;
    var out;
    try { out = JSON.stringify(o); } catch (e) { return null; }
    stats.scrubbed++;
    stats.fields += n;
    return out;
  }

  // ---------------------------------------------------------------- fetch
  function wrapFetch() {
    if (typeof window.fetch !== 'function' || typeof window.Response !== 'function'
        || typeof window.Headers !== 'function') return;
    var orig = window.fetch;
    window.fetch = function (input, init) {
      var p = orig.apply(this, arguments);
      var u = '';
      try { u = typeof input === 'string' ? input : (input && (input.url || String(input))) || ''; } catch (e) {}
      if (!targetUrl(u) || !p || typeof p.then !== 'function') return p;
      return p.then(function (res) {
        stats.fetch++;
        try {
          if (!res || typeof res.clone !== 'function') return res;
          if (res.status === 204 || res.status === 205 || res.status === 304) return res;
          return res.clone().text().then(function (text) {
            var cleaned = scrubText(text);
            if (cleaned === null) return res;
            var h = new Headers(res.headers);
            h.delete('content-length');
            h.delete('content-encoding');
            h.delete('transfer-encoding');
            var out = new Response(cleaned, { status: res.status, statusText: res.statusText, headers: h });
            try { Object.defineProperty(out, 'url', { value: res.url }); } catch (e) {}
            return out;
          }).catch(function () { return res; });
        } catch (e) { return res; }
      });
    };
  }

  // ---------------------------------------------------------------- XMLHttpRequest
  function xhrText(xhr, raw) {
    if (typeof raw !== 'string') return raw;
    var c = xhr.__mybYtAdCache;
    if (c && c.raw === raw) return c.out;
    var cleaned = scrubText(raw);
    var out = cleaned === null ? raw : cleaned;
    try { xhr.__mybYtAdCache = { raw: raw, out: out }; } catch (e) {}
    return out;
  }

  function attachXhr(xhr, rtDesc, rDesc) {
    if (!xhr || xhr.__mybYtAdXhr || !targetUrl(xhr.__mybYtAdUrl)) return;
    xhr.__mybYtAdXhr = 1;
    stats.xhr++;
    if (rtDesc && typeof rtDesc.get === 'function') {
      try {
        Object.defineProperty(xhr, 'responseText', {
          configurable: true,
          get: function () {
            var raw = rtDesc.get.call(this);
            var rt = this.responseType || '';
            if (rt !== '' && rt !== 'text') return raw;
            return xhrText(this, raw);
          }
        });
      } catch (e) {}
    }
    if (rDesc && typeof rDesc.get === 'function') {
      try {
        Object.defineProperty(xhr, 'response', {
          configurable: true,
          get: function () {
            var raw = rDesc.get.call(this);
            var rt = this.responseType || '';
            if (rt === '' || rt === 'text') return xhrText(this, raw);
            if (rt === 'json' && raw && typeof raw === 'object') {
              var n = scrubObject(raw, 0);
              if (n) { stats.scrubbed++; stats.fields += n; }
              return raw;
            }
            return raw;
          }
        });
      } catch (e) {}
    }
  }

  function wrapXhr() {
    var X = window.XMLHttpRequest;
    if (!X || !X.prototype) return;
    var proto = X.prototype;
    var origOpen = proto.open, origSend = proto.send;
    if (typeof origOpen !== 'function' || typeof origSend !== 'function') return;
    var rtDesc = null, rDesc = null;
    try { rtDesc = Object.getOwnPropertyDescriptor(proto, 'responseText'); } catch (e) {}
    try { rDesc = Object.getOwnPropertyDescriptor(proto, 'response'); } catch (e) {}
    proto.open = function (method, url) {
      try {
        this.__mybYtAdUrl = typeof url === 'string' ? url : (url && (url.href || String(url))) || '';
        this.__mybYtAdXhr = 0;
        this.__mybYtAdCache = null;
      } catch (e) {}
      return origOpen.apply(this, arguments);
    };
    proto.send = function () {
      try { attachXhr(this, rtDesc, rDesc); } catch (e) {}
      return origSend.apply(this, arguments);
    };
  }

  // ---------------------------------------------------------------- DOM 즉시 넘기기
  var AD_ACTIVE_SEL = '.ad-showing, .ad-interrupting';
  var AD_OVERLAY_SEL = '.ytp-ad-player-overlay, ytm-ad-overlay, .ytm-ad-overlay';
  var SKIP_SEL = '.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-overlay-close-button';
  var SKIP_GAP = 400;
  var adTimer = 0, lastSkipAt = 0, lastCheck = 0, trailTimer = 0;
  var savedMuted = [];   // 광고 동안 우리가 음소거한 video 와 원래 muted 값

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

  function muteForAd(v) {
    if (!v) return;
    var found = false;
    for (var i = 0; i < savedMuted.length; i++) {
      if (savedMuted[i].video === v) { found = true; break; }
    }
    if (!found) savedMuted.push({ video: v, muted: !!v.muted });
    try {
      if (!v.muted) { v.muted = true; stats.mutes++; }
    } catch (e) {}
  }

  function restoreMuted() {
    for (var i = 0; i < savedMuted.length; i++) {
      try { savedMuted[i].video.muted = savedMuted[i].muted; } catch (e) {}
    }
    savedMuted = [];
  }

  function clickSkipButtons() {
    var now = Date.now();
    if (now - lastSkipAt < SKIP_GAP) return;
    var els = document.querySelectorAll(SKIP_SEL);
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (!shown(el)) continue;
      if (el.disabled || el.getAttribute('aria-disabled') === 'true') continue;
      if (hasClass(el, 'ytp-ad-skip-button-disabled')) continue;
      try { el.click(); } catch (e) {}
      stats.skips++;
      lastSkipAt = now;
      return;
    }
  }

  function evaluate() {
    var active = adActive();
    if (!active) {
      if (adTimer) { clearInterval(adTimer); adTimer = 0; }
      if (savedMuted.length) restoreMuted();
      return;
    }
    if (!adTimer) adTimer = setInterval(evaluate, 200);   // 광고가 떠 있는 동안에만 짧은 간격으로 다시 봄
    var v = playerVideo();
    muteForAd(v);
    clickSkipButtons();
    if (v) {
      try {
        var d = v.duration;
        if (typeof d === 'number' && isFinite(d) && d > 0 && d - v.currentTime > 0.05) {
          v.currentTime = d;
          stats.seeks++;
        }
      } catch (e) {}
    }
  }

  // 가벼운 DOM 감시 — 광고 시작/끝을 보고, 100ms 안팎으로 한 번씩만 본다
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

  // 페이지에 이미 들어 있던 첫 플레이어 응답에서도 광고 칸을 지운다 (있으면 이득, 없으면 그냥 지나감)
  try {
    var init = window.ytInitialPlayerResponse;
    if (init && typeof init === 'object') {
      var n0 = scrubObject(init, 0);
      if (n0) { stats.scrubbed++; stats.fields += n0; }
    }
  } catch (e) {}

  wrapFetch();
  wrapXhr();
  startObserver();

  // 광고 데이터 추출(AdDebugExport)에서 읽는 상태 — 다음 로그에 스크럽 횟수·지금 광고 여부가 남는다
  window.__mybYtAdScrubInfo = function () {
    return {
      active: true, host: String(location.hostname || ''),
      fetch: stats.fetch, xhr: stats.xhr, scrubbed: stats.scrubbed, fields: stats.fields,
      skips: stats.skips, seeks: stats.seeks, mutes: stats.mutes,
      timer: !!adTimer, adNow: adActive()
    };
  };
})();
