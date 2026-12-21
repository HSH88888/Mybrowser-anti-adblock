// 유튜브 새로고침 뒤 자동 음소거 해제 (YouTubeTools.java): __mybYtUnmute(true/false) = 켜기/끄기.
// - 앱이 유튜브 영상·쇼츠 페이지(/watch?v=ID · /shorts/ID)에만 넣는다 (YouTubeTools.pageScript).
//   페이지 안에서도 호스트·주소를 다시 확인하고, 영상 페이지가 아니면 아무것도 안 함.
// - ↻ 새로고침(또는 광고 자동 새로고침) 뒤 유튜브가 영상을 음소거로 틀고 왼쪽 위에
//   "🔇 탭하여 음소거 해제"(.ytp-unmute)를 띄우는 것을, 페이지를 받은 뒤 **첫 6초 동안**(광고·가려진 시간은 빼고) 되돌린다:
//   video.muted = false, volume이 0이면 1, 음소거 해제 버튼이 보이면 그 버튼을 누른다(0.4초에 한 번).
// - **사용자가 직접 소리 버튼을 누르면 그때부터 손대지 않는다** (페이지의 음소거 버튼·음량·음소거 해제 버튼 클릭).
//   우리가 누른 클릭은 isTrusted=false라 사용자 뜻으로 안 봄 — 그래서 자동으로 푼 뒤에도 창 안에서는 계속 지켜본다.
// - 한 영상에 소리를 켜는 시도는 최대 10번(MAX_FIX) — 유튜브가 계속 되돌려도 클릭을 반복하지 않는다.
// - 확인용 __mybYtUnmuteInfo(). 두 번 넣어도 하나만 돎(두 번째 true는 무시 — 사용자 조작 기록을 지우지 않게).
(function () {
  if (window.__mybYtUnmute) return;
  var WINDOW_MS = 6000,   // 페이지를 받은 뒤 개입하는 시간 (광고·가려진 시간은 세지 않음)
      HARD_MS = 30000,    // 광고가 아주 길어도 이 페이지에서는 여기서 그침
      TICK = 200, CONFIRM = 600, MAX_FIX = 10, CLICK_GAP = 400;

  var on = false, running = false, timer = 0;
  var startedAt = 0, last = 0, left = WINDOW_MS;
  var fixes = 0, lastClickAt = 0, okSince = 0, confirmed = false;
  var userTakeover = false; // 사용자가 직접 소리 버튼을 누름 → 그때부터 안 건드림

  function ytHost() {
    return /(^|\.)youtube\.com$/.test(location.hostname); // www·m·music 포함, youtu.be 등은 제외
  }

  // 지금 주소가 유튜브 영상·쇼츠 페이지인지 (홈·검색·재생목록 등은 아님)
  function videoPage() {
    if (!ytHost()) return false;
    var p = location.pathname || '';
    if (p === '/watch') return /[?&]v=[\w-]{6,20}(?:&|$)/.test(location.search || '');
    if (p.indexOf('/shorts/') !== 0) return false;
    var s = p.slice(8).split('/')[0];
    return /^[\w-]{6,20}$/.test(s);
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

  // 지금 영상 광고가 재생 중인지 (광고는 건드리지 않고, 그 시간도 개입 시간에서 뺀다)
  function adShowing() {
    var p = player();
    return !!(p && p.classList && (p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting')));
  }

  // 화면에 실제로 보이는지 (숨어 있는 버튼을 누르지 않게)
  function shown(el) {
    if (!el) return false;
    var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
    if (r && !(r.width > 0 && r.height > 0)) return false;
    var cs = null;
    try { cs = getComputedStyle(el); } catch (e) {}
    if (!cs) return true;
    return cs.display !== 'none' && cs.visibility !== 'hidden' && cs.opacity !== '0';
  }

  var UNMUTE_RE = /(음소거\s*해제|unmute|ミュート解除|取消静音)/i;
  var UNMUTE_TEXT_RE = /^(?:탭하여\s*)?음소거\s*해제$|^tap to unmute$/i;

  // "탭하여 음소거 해제" 버튼 (.ytp-unmute · aria-label/title에 음소거 해제·unmute · 글자 그대로)
  function unmuteButton() {
    var els = document.querySelectorAll('.ytp-unmute, button[aria-label], [role="button"][aria-label]');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      var label = (el.getAttribute('aria-label') || '') + ' ' + (el.getAttribute('title') || '');
      var text = (el.textContent || '').replace(/\s+/g, ' ').trim();
      var hit = !!(el.classList && el.classList.contains('ytp-unmute')) || UNMUTE_RE.test(label)
        || UNMUTE_TEXT_RE.test(text);
      if (hit && shown(el)) return el;
    }
    return null;
  }

  // 음소거 상태면 소리를 켠다: 음소거 해제 버튼 클릭 + muted=false + volume 0이면 1
  function fix(v, now) {
    if (!v.muted && v.volume !== 0) return;
    var did = false;
    var b = unmuteButton();
    if (b && now - lastClickAt >= CLICK_GAP) {
      lastClickAt = now;
      try { b.click(); } catch (e) {}
      did = true;
    }
    if (v.muted) { try { v.muted = false; did = true; } catch (e) {} }
    if (v.volume === 0) { try { v.volume = 1; did = true; } catch (e) {} }
    if (did) fixes++;
  }

  // 사용자가 직접 누른 소리 버튼인지 (.ytp-mute-button·음량·음소거 해제 등, 위로 4칸까지)
  var SOUND_RE = /(음소거|음량|볼륨|소리\s*켜기|소리\s*끄기|mute|volume|unmute|ミュート|音量)/i;

  function soundControl(el) {
    for (var i = 0; el && i < 4; i++, el = el.parentElement) {
      if (!el.getAttribute) continue;
      var cls = el.classList;
      if (cls && (cls.contains('ytp-mute-button') || cls.contains('ytp-volume-button')
          || cls.contains('ytp-volume-area') || cls.contains('ytp-volume-slider')
          || cls.contains('ytp-unmute'))) return true;
      var s = (el.getAttribute('aria-label') || '') + ' ' + (el.getAttribute('title') || '')
        + ' ' + (el.getAttribute('data-title-no-tooltip') || '');
      if (SOUND_RE.test(s)) return true;
    }
    return false;
  }

  function onUserSound(e) {
    if (!e.isTrusted) return;   // 우리가 누른 음소거 해제 버튼은 사용자 뜻이 아님
    if (!soundControl(e.target)) return;
    userTakeover = true;        // 사용자가 직접 골랐으면 그 뒤로는 손대지 않는다
    stop();
  }

  function stop() {
    if (timer) clearInterval(timer);
    timer = 0;
    running = false;
  }

  function tick() {
    if (!running) return;
    var now = Date.now(), dt = last ? now - last : 0;
    last = now;
    if (userTakeover || now - startedAt > HARD_MS) { stop(); return; }
    if (!videoPage()) return;                  // 영상·쇼츠 페이지가 아니면 아무것도 안 함
    if (document.hidden || adShowing()) return; // 가려졌거나 광고 중 → 손대지 않고 시간도 안 셈
    left -= dt;
    if (left <= 0) { stop(); return; }          // 첫 6초가 지나면 그 뒤로는 개입 안 함
    var v = video();
    if (!v) return;
    if (v.muted || v.volume === 0) {
      okSince = 0;
      fix(v, now);
      if (fixes >= MAX_FIX) stop();
      return;
    }
    // 소리가 켜져 있는 걸 확인 (한 번 확인한 뒤에도 창이 끝날 때까지는 지켜본다)
    if (!okSince) okSince = now;
    else if (now - okSince >= CONFIRM) confirmed = true;
  }

  function wake() {
    if (!running) return;
    last = 0;   // play·playing·volumechange 직후엔 바로 한 번 본다
    tick();
  }

  document.addEventListener('pointerdown', onUserSound, true);
  document.addEventListener('click', onUserSound, true);
  ['play', 'playing', 'loadedmetadata'].forEach(function (t) {
    document.addEventListener(t, wake, true);
  });
  document.addEventListener('volumechange', wake, true);

  window.__mybYtUnmute = function (x) {
    on = !!x;
    if (on) {
      if (running) return on;   // 이미 도는 중이면 그대로 (두 번째 주입이 기록을 지우지 않게)
      startedAt = Date.now();
      left = WINDOW_MS;
      last = 0;
      fixes = 0;
      lastClickAt = 0;
      okSince = 0;
      confirmed = false;
      userTakeover = false;
      running = true;
      timer = setInterval(tick, TICK);
      tick();
    } else {
      stop();
    }
    return on;
  };

  // 확인용 (테스트·점검): 지금 상태
  window.__mybYtUnmuteInfo = function () {
    var v = video();
    return { on: on, running: running, page: videoPage(), video: !!v,
      muted: v ? !!v.muted : null, volume: v ? v.volume : null,
      button: !!unmuteButton(), fixes: fixes, left: Math.max(0, Math.round(left)),
      confirmed: confirmed, user: userTakeover };
  };
})();
