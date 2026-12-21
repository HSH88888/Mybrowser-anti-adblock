// 유튜브 영상 광고 자동 새로고침 (AdBlock.java): __mybYtAdReload(true/false) = 켜기/끄기.
// - 광고 차단이 켜져 있을 때 앱이 유튜브 영상 페이지(/watch?v=ID · /shorts/ID)에만 넣는다
//   (AdBlock.pageScript). 그래도 이 파일 혼자서 유튜브 호스트·영상 주소를 다시 확인하고, 아니면 아무것도 안 함.
// - 플레이어(#movie_player.ad-showing · .ad-interrupting · .ad-showing · .ytp-ad-player-overlay)·
//   모바일 광고 덮개(ytm-ad-overlay)·플레이어 광고 모듈(.ytp-ad-module)·건너뛰기 버튼
//   (.ytp-ad-skip-button · .ytp-ad-skip-button-modern · .ytp-skip-ad-button)까지 보고,
//   **플레이어 안의 광고만** 광고로 인정한다(피드·홈의 추천/배너 광고는 아님 — `inFeed`).
// - 잠깐 스치는 표시로 잘못 새로고침하지 않게 1초 넘게 이어질 때만 인정하고,
//   앱이 가려져 있을 때(document.hidden)는 새로고침하지 않는다 (보지 않는 사이 재생이 끊기지 않게).
// - 광고가 감지되면 16배속·음소거·자동 건너뛰기 없이 **바로 페이지를 새로고침**해 광고 없이 다시 받아 본다.
// - 영상마다 센 횟수는 sessionStorage['mybYtAdReload'] = {영상ID: {count, lastAt}} 에 남는다
//   (새로고침해도 남는다 · 4초 쿨다운).
// - 2.0.80 — **기본은 횟수 제한 없음**(limitOn = false): 광고가 뜰 때마다 새로고침한다. 광고에서 하는 일이라
//   별 영향이 없고, 5번으로 막으면 광고가 계속 붙는 영상에서 그냥 광고를 보게 되기 때문(사용자 요청).
//   다만 무한 루프가 걱정되면 옵션(영상 › 광고 새로고침 횟수 제한)을 켜면 영상마다 최대 MAX = 5번으로 막고,
//   count 가 5면 더 새로고침하지 않고 안내만 한 번 한 뒤 그대로 둔다. `window.__mybYtAdLimit(true/false)`로 앱이 알려 준다.
//   (2.0.79 — 2번 → 5번. 광고가 다시 붙는 영상이 있어 두 번으로는 모자랐다)
// - 유튜브는 주소만 바뀌는 SPA → 0.4초마다 지금 주소의 영상 ID를 새로 읽는다. 두 번 넣어도 하나만 돎.
// - 2.0.52 — **전체화면이면 새로고침하지 않는다**(사용자 요청 — 재생목록 전체화면에서 광고마다 전체화면이 풀림).
//   새로고침하면 전체화면이던 영상 요소가 사라져 안드로이드가 전체화면을 푼다. 대신 그 자리에서 넘긴다:
//   건너뛰기 버튼이 눌릴 수 있으면 누르고, 아니면 광고 영상만 음소거 + 끝으로 + 16배속.
//   손대기 전 음소거·배속을 기억했다가 광고가 끝나면 그대로 되돌린다(본 영상이 소리 없이·빠르게 나오지 않게).
//   8초 안에 안 끝나면 그대로 둔다 — 전체화면을 깨지 않는 쪽. 새로고침 횟수(5번)는 쓰지 않는다.
// - 2.0.53 — 넘기는 동안 전체화면 안에 안내판("광고 넘기는 중…" + [전체화면 나가기])을 계속 띄운다
//   (넘기는 동안 유튜브 버튼이 사라져 아무것도 안 눌렸다). 광고가 끝나면 안내판도 사라진다.
//   **앱이 화면 밖(백그라운드 재생)일 때도** 새로고침하지 않고 그 자리에서 넘긴다 — 앱이 __mybYtAdBg(true)로 알려 준다
//   (keep_visible.js 때문에 document.hidden은 늘 false라 페이지는 모른다. 화면 밖 새로고침은 다시 재생되지 않아 멈췄다).
(function () {
  if (window.__mybYtAdReload) return;
  var KEY = 'mybYtAdReload', MAX = 5, COOLDOWN = 4000, CONFIRM = 1000, TICK = 400, MAX_IDS = 60;
  /** 2.0.80 — 횟수 제한을 켰는지 (기본 false = 제한 없음 · 앱이 __mybYtAdLimit로 알려 준다) */
  var limitOn = false;
  /** 광고가 떠 있는 동안 쓰는 셀렉터 — 플레이어 안의 광고만 (피드·홈은 inFeed가 거른다) */
  var AD_SEL = '.ad-showing, .ad-interrupting, .ytp-ad-player-overlay, .ytp-ad-player-overlay-layout,' +
    '.ytp-ad-module, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button,' +
    'ytm-ad-overlay, .ytm-ad-overlay';
  /** 피드·홈의 영상 카드 (여기 안의 광고 표시는 재생을 막지 않으므로 광고가 아니다) */
  var FEED_NAMES = ['ytd-rich-item-renderer', 'ytd-item-section-renderer', 'ytd-compact-video-renderer',
    'ytd-video-renderer', 'ytd-reel-item-renderer', 'ytd-reel-video-renderer', 'ytd-playlist-video-renderer',
    'ytm-rich-item-renderer', 'ytm-video-with-context-renderer', 'ytm-compact-video-renderer'];
  /** 유튜브는 이 칸들을 <ytd-…> 태그로 그리지만, 흉내 페이지·바뀐 화면은 클래스일 수 있어 둘 다 본다 */
  var FEED = FEED_NAMES.join(',') + ',' +
    FEED_NAMES.map(function (n) { return '.' + n; }).join(',');

  var on = false, timer = 0, adSince = 0, counted = false, limitNoticed = false; // counted = 이 페이지에서 이미 셈 (새로고침 전 중복 방지)

  function ytHost() {
    return /(^|\.)youtube\.com$/.test(location.hostname); // www·m·music 포함, youtu.be 등은 제외
  }

  // 지금 주소의 영상 ID (없으면 null) — /watch?v=ID 와 /shorts/ID 만. 홈·검색·재생목록 등은 null
  function videoId() {
    if (!ytHost()) return null;
    var p = location.pathname || '';
    if (p === '/watch') {
      var m = /[?&]v=([\w-]{6,20})(?:&|$)/.exec(location.search || '');
      return m ? m[1] : null;
    }
    if (p.indexOf('/shorts/') === 0) {
      var s = p.slice(8).split('/')[0];
      return /^[\w-]{6,20}$/.test(s) ? s : null;
    }
    return null;
  }

  function load() {
    try {
      var o = JSON.parse(sessionStorage.getItem(KEY) || '{}');
      return o && typeof o === 'object' ? o : {};
    } catch (e) {
      return {};
    }
  }
  function store(o) {
    try {
      var ids = Object.keys(o);
      if (ids.length > MAX_IDS) {
        ids.sort(function (a, b) { return (o[a].lastAt || 0) - (o[b].lastAt || 0); });
        for (var i = 0; i < ids.length - MAX_IDS; i++) delete o[ids[i]];
      }
      sessionStorage.setItem(KEY, JSON.stringify(o));
    } catch (e) {}
  }

  // 화면에 실제로 그려져 있는지 (숨어 있는 광고 표시 요소로 잘못 새로고침하지 않게)
  function shown(el) {
    if (!el) return false;
    var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
    if (r && !(r.width > 0 && r.height > 0)) return false;
    var cs = null;
    try { cs = getComputedStyle(el); } catch (e) {}
    return !(cs && (cs.display === 'none' || cs.visibility === 'hidden'));
  }

  function inPlayer(el) {
    try { return !!(el.closest && el.closest('.html5-video-player, #movie_player, .html5-video-container')); } catch (e) { return false; }
  }
  function inFeed(el) {
    try { return !!(el.closest && el.closest(FEED)); } catch (e) { return false; }
  }
  function hasClass(el, c) {
    return !!(el && el.classList && el.classList.contains(c));
  }

  // 지금 영상 광고가 떠 있는지 — 플레이어 안의 광고만 (피드·홈의 배너/추천은 재생을 막지 않으므로 안 셈)
  function adShowing() {
    var p = document.getElementById('movie_player');
    if (p && p.classList && (p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting'))) return true;
    var els = document.querySelectorAll(AD_SEL);
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el === p) continue;
      if (!shown(el)) continue;
      if (inFeed(el)) continue;                              // 피드·홈의 영상 카드 안 → 광고 아님
      if (inPlayer(el)) return true;                          // 플레이어 안의 광고 덮개·모듈·건너뛰기
      if (hasClass(el, 'ytm-ad-overlay') && p) return true;    // 모바일 유튜브의 광고 덮개 (<ytm-ad-overlay>·클래스 둘 다)
    }
    return false;
  }

  // ---------------------------------------------------------------- 전체화면: 그 자리에서 넘기기 (2.0.52)
  var SKIP_SEL = '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button';
  var SKIP_GIVEUP = 8000;
  var skip = null; // {since, video, muted, rate}
  var bg = false;  // 2.0.53 — 앱이 화면 밖 (AdBlock.onPause/onResume가 알려 줌)
  var panel = null, panelText = null;
  function fullscreen() {
    return !!(document.fullscreenElement || document.webkitFullscreenElement);
  }
  function playerVideo() {
    var p = document.getElementById('movie_player');
    var v = p && p.querySelector ? p.querySelector('video') : null;
    return v || document.querySelector('video');
  }
  function skipButton() {
    var b = document.querySelectorAll(SKIP_SEL);
    for (var i = 0; i < b.length; i++) {
      var el = b[i];
      if (!shown(el) || inFeed(el)) continue;
      if (el.getAttribute('aria-disabled') === 'true' || hasClass(el, 'ytp-ad-skip-button-disabled')) continue;
      return el;
    }
    return null;
  }
  /** 전체화면 안내판 — 전체화면 요소 안에 붙어야 보인다. createElement만 (Trusted Types) */
  function showPanel(text) {
    var host = document.fullscreenElement || document.webkitFullscreenElement;
    if (!host) { hidePanel(); return; }
    if (!panel || panel.parentNode !== host) {
      hidePanel();
      panel = document.createElement('div');
      panel.id = 'myb-ad-skip-panel';
      panel.style.cssText = 'position:fixed;top:16px;left:50%;transform:translateX(-50%);z-index:2147483647;' +
        'display:flex;align-items:center;gap:12px;padding:10px 14px;border-radius:14px;' +
        'background:rgba(20,20,20,.86);color:#fff;font:15px/1.3 sans-serif;box-shadow:0 2px 12px rgba(0,0,0,.4)';
      panelText = document.createElement('span');
      var out = document.createElement('button');
      out.type = 'button';
      out.textContent = '전체화면 나가기';
      out.style.cssText = 'border:0;border-radius:10px;padding:8px 12px;background:#fff;color:#111;font:600 14px sans-serif';
      out.addEventListener('click', function (e) {
        e.stopPropagation();
        hidePanel();
        try {
          if (document.exitFullscreen) document.exitFullscreen();
          else if (document.webkitExitFullscreen) document.webkitExitFullscreen();
        } catch (err) {}
      }, true);
      panel.appendChild(panelText);
      panel.appendChild(out);
      host.appendChild(panel);
    }
    panelText.textContent = text;
  }
  function hidePanel() {
    if (panel && panel.parentNode) panel.parentNode.removeChild(panel);
    panel = null;
    panelText = null;
  }
  function skipInPlace(now) {
    if (!skip) {
      var v0 = playerVideo();
      skip = { since: now, video: v0, muted: v0 ? !!v0.muted : false, rate: v0 ? (v0.playbackRate || 1) : 1 };
      if (!bg) notice('skip', 0);   // 화면 밖에선 다른 앱 위에 알림을 띄우지 않는다
    }
    if (now - skip.since > SKIP_GIVEUP) {            // 안 끝남 → 그대로 둔다 (전체화면을 깨지 않음)
      showPanel('광고를 넘기지 못했어요');
      return;
    }
    showPanel('광고 넘기는 중…');
    var b = skipButton();
    if (b) {
      try { b.click(); } catch (e) {}
      return;
    }
    var v = skip.video;
    if (!v) return;
    try { v.muted = true; } catch (e) {}
    try {
      if (isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.3) v.currentTime = v.duration - 0.1;
    } catch (e) {}
    try { if (v.playbackRate < 16) v.playbackRate = 16; } catch (e) {}
  }
  /** 광고가 끝나면(또는 끌 때) 손대기 전 음소거·배속으로 되돌린다 */
  function endSkip() {
    hidePanel();
    if (!skip) return;
    var v = skip.video;
    if (v) {
      try { v.muted = skip.muted; } catch (e) {}
      try { v.playbackRate = skip.rate; } catch (e) {}
    }
    skip = null;
  }

  function tick() {
    if (!on) return;
    var id = videoId();
    if (!id || document.hidden || !adShowing()) {
      adSince = 0; // 영상 페이지가 아니거나·가려져 있거나·광고가 아니면 셈하지 않음
      limitNoticed = false;
      endSkip();
      return;
    }
    var now = Date.now();
    if (!adSince) adSince = now;
    if (skip) return skipInPlace(now);               // 이미 그 자리에서 넘기는 중 (전체화면을 나와도 이 광고는 끝까지)
    if (counted || now - adSince < CONFIRM) return; // 1초 넘게 이어져야 광고로 인정
    if (fullscreen() || bg) return skipInPlace(now); // 2.0.52 전체화면 · 2.0.53 화면 밖 — 새로고침하지 않는다
    var o = load();
    var e = o[id] || { count: 0, lastAt: 0 };
    if (limitOn && (e.count || 0) >= MAX) {         // 2.0.80 — 제한을 켰고 이미 5번 새로고침 → 더 하지 않음
      if (!limitNoticed) { limitNoticed = true; notice('limit', e.count || 0); }   // 2.0.48 — 광고가 떠 있는 동안 한 번만
      return;
    }
    if (now - (e.lastAt || 0) < COOLDOWN) return;   // 방금 셈 (새로고침 직전·새 페이지가 바로 물은 광고)
    e.count = (e.count || 0) + 1;
    e.lastAt = now;
    o[id] = e;
    store(o);
    counted = true;
    notice('reload', e.count);   // 2.0.48 — 앱이 "광고 감지 → 새로고침 (n)"을 잠깐 띄운다 (설정에서 끌 수 있음, 2.0.80 글은 제한 여부에 따름)
    try { location.reload(); } catch (err) {}
  }

  /** 2.0.48 — 광고를 알아챘는지 앱에 알린다 (확인용 알림: 감지를 못 하는지, 새로고침해도 또 나오는지 가리기) */
  function notice(kind, n) {
    try {
      if (window.MyBrowser && typeof window.MyBrowser.ytAdEvent === 'function') window.MyBrowser.ytAdEvent(kind, n | 0);
    } catch (err) {}
  }

  window.__mybYtAdBg = function (x) {
    bg = !!x;
    return bg;
  };
  /** 2.0.80 — 광고 새로고침 횟수 제한 (false = 무제한, 기본값 · true = 영상당 MAX번). 열린 탭에 바로 적용된다 */
  window.__mybYtAdLimit = function (x) {
    limitOn = !!x;
    limitNoticed = false;   // 다시 켜면 안내를 새로 할 수 있게
    return limitOn;
  };
  window.__mybYtAdReload = function (x) {
    on = !!x;
    if (on && !timer) {
      adSince = 0;
      counted = false;
      timer = setInterval(tick, TICK);
      tick();
    } else if (!on && timer) {
      clearInterval(timer);
      timer = 0;
      adSince = 0;
      endSkip();
    } else if (!on) {
      adSince = 0;
    }
    return on;
  };

  // 확인용 (테스트·점검): 지금 상태와 이 영상에 센 횟수
  window.__mybYtAdReloadInfo = function () {
    var id = videoId(), o = load(), e = id ? o[id] : null;
    return {
      on: on, limit: limitOn, max: MAX, id: id, ad: adShowing(), hidden: !!document.hidden,
      count: e ? (e.count || 0) : 0, lastAt: e ? (e.lastAt || 0) : 0,
      reloading: counted, timer: !!timer
    };
  };
})();
