// 유튜브 무광고(광고 0개 배정) 요청·응답 스크럽 + 소리 복원 + 즉시 넘기기 안전망 (1.0.10) — AdBlock.java가 유튜브 페이지에만 넣는다.
// - 광고 차단이 켜져 있을 때 유튜브 페이지(youtube.com·m.youtube.com 등)에만 앱이 넣는다.
//   이 파일도 호스트를 다시 확인하고, 두 번 넣어도 한 번만 돈다(window.__mybYtAdScrub).
// - 1.0.9 — 브레이브·애드가드식 근본 무광고: 광고를 "지워서" 재생하지 않는 대신, 서버가 처음부터 광고를 배정하지 않게 한다.
//   ① 요청(Request) 레벨 — /youtubei/v1/player · /get_watch 로 나가는 요청 본문(JSON 글·Uint8Array·ArrayBuffer·
//      new Request·XHR.send, gzip 요청은 TextEncoder.prototype.encode 훅)을 검사해 "contentPlaybackContext" 가 있는
//      일반 영상 요청(쇼츠/Shorts 제외)이면 params = "eAFgAQ" 를 최상위(body.params) · body.playerRequest.params(get_watch) ·
//      각 playbackContext 쪽에 건다(기존 필드는 유지). context.client.configInfo.appInstallData 가 있으면 지운다.
//      contentPlaybackContext.lactMilliseconds 같은 사용자 활동 시간 필드는 절대 건드리지 않는다.
//      바꾼 요청 수는 reqPatched, 실패는 reqErrors 에 센다 — 실패하면 원본 본문을 그대로 보낸다(fail-safe).
//   ② 응답(Response) 레벨 — /youtubei/v1/player · /get_watch 응답 JSON 글에서 광고 목록 키 "이름만" 바꾼다
//      (uBO trusted-replace-fetch-response 방식 · JSON.parse/재직렬화 없음):
//        "adPlacements": → "no_ads": · "adSlots": → "no_ads_slots": · "playerAds": → "no_ads_player":
//      adBreakHeartbeatParams · adBreakParams 는 그대로 보존한다. fetch 새 Response 는 content-length·
//      content-encoding·transfer-encoding 헤더를 지우고, 에러가 나면 원본 응답을 그대로 돌려준다.
//      XHR 은 responseText·response(responseType=json 포함) 게터로 같은 치환을 한다.
//   ③ ytInitialPlayerResponse — 페이지 첫 로드 때 이미 있던 객체와, Object.defineProperty setter 로 뒤에 들어오는
//      객체에서 adPlacements · playerAds · adSlots 를 undefined 로 정리한다(uBO set 스크립트릿과 같은 효과).
//      정리한 칸 수는 initialPruned 에 센다.
//   ④ 스킵은 최후 안전망 — 1.0.8 의 .ad-showing · .ad-interrupting · 보이는 .ytp-ad-player-overlay 감지 →
//      임시 음소거(끝나면 원래 muted 복원) · currentTime = Math.max(0, duration - 0.1) · 임시 16배속(끝나면 원래 값 복원) ·
//      보이는 건너뛰기·닫기 단추 클릭(같은 단추만 400ms 잠금) · 광고 중에만 100ms 폴링은 그대로 둔다.
//      광고가 0개 배정되면 발동하지 않는다.
// - 1.0.10 소리 복원 — eAFgAQ 는 유튜브가 무음 미리보기에도 쓰는 무광고 컨텍스트라, 서버가 응답의
//   playerConfig.audioConfig.muteOnStart: true 를 내려보내 1.0.9 실기기에서 2번째 영상부터 무음으로 시작했다.
//   ① 패치한 videoId 기억 — 요청 레벨에서 params = eAFgAQ 를 건 요청 본문의 videoId(최상위 videoId 또는
//      playerRequest.videoId)를 최근 30개 링 버퍼(patchedVids)에 기록한다.
//   ② muteOnStart: true → false (patchedVids 에 있는 영상만) — /youtubei/v1/player · /get_watch 응답 글에서
//      응답 안 videoDetails.videoId 가 patchedVids 와 맞을 때만 "muteOnStart": true 를 "muteOnStart":false 로 바꾼다.
//      응답 객체(XHR responseType=json · JSON.parse 훅 · ytInitialPlayerResponse)도 같은 조건으로
//      playerConfig.audioConfig.muteOnStart 를 false 로 되돌린다. patchedVids 에 없는 미리보기·호버 프리뷰 영상은
//      그대로 둔다(무음 유지). 실패하면 원본 그대로(fail-safe).
//   ③ 계측 — 되돌린 횟수는 stats.muteCleared → __mybYtAdScrubInfo().muteCleared · patchedVidCount.
// - 1.0.6 지연 계측 — fetch 한 건마다 { kind, at, wall, netMs, textMs, scrubMs, bytes, fields } 를
//   최근 20건 링 버퍼(timings)에 남긴다(1.0.9부터 본문을 다시 읽어 키 이름을 바꾸므로 textMs·scrubMs·bytes·fields 를 잰다).
//   ② <video> 수명주기(loadstart·loadedmetadata·canplay·playing·waiting·stalled·emptied)는 document 캡처 패시브
//      리스너로 듣고 { kind, at, rs, ns, ct, dur, paused, muted } 를 최근 25건(videoEvents)에 남긴다.
// - 광고 데이터 추출(AdDebugExport)이 이 파일의 상태를 읽을 수 있게 window.__mybYtAdScrubInfo 를 둔다
//   (scrubMode: "proactive-request+no_ads" · reqPatched · reqErrors · scrubbed · fields · initialPruned · adSkipCount · adNow · timings · videoEvents).
(function () {
  if (window.__mybYtAdScrub) return;
  window.__mybYtAdScrub = 1;
  if (!/(^|\.)youtube\.com$/.test(location.hostname)) return;

  var SCRUB_MODE = 'proactive-request+no_ads';
  var ADS_PARAMS = 'eAFgAQ';
  var TARGET_RE = /\/youtubei\/v1\/(?:player|get_watch)(?:[/?#]|$)/;
  var AD_KEYS = ['adPlacements', 'playerAds', 'adSlots'];
  var OBJ_RENAME = [['adPlacements', 'no_ads'], ['adSlots', 'no_ads_slots'], ['playerAds', 'no_ads_player']];
  var stats = { fetch: 0, xhr: 0, scrubbed: 0, fields: 0, reqPatched: 0, reqErrors: 0, initialPruned: 0, skips: 0, seeks: 0, mutes: 0, muteCleared: 0 };
  var PATCHED_VID_CAP = 30, patchedVids = [];   // 1.0.10 — eAFgAQ 로 바꾼 요청의 videoId 최근 30개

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

  function hasOwn(o, k) { return Object.prototype.hasOwnProperty.call(o, k); }
  function isArr(o) { return Object.prototype.toString.call(o) === '[object Array]'; }

  // ---------------------------------------------------------------- 1.0.10 패치한 영상 기억 (최근 30개)
  // params = eAFgAQ 를 건 영상의 videoId 만 기억한다 — 응답의 muteOnStart: true 는 이 영상들에만 되돌린다
  // (패치하지 않은 미리보기·호버 프리뷰 영상의 muteOnStart: true 는 절대 건드리지 않는다).
  function reqVideoId(o) {
    try {
      if (typeof o.videoId === 'string' && o.videoId) return o.videoId;
      if (o.playerRequest && typeof o.playerRequest === 'object'
          && typeof o.playerRequest.videoId === 'string' && o.playerRequest.videoId) return o.playerRequest.videoId;
    } catch (e) {}
    return '';
  }

  function rememberPatchedVid(vid) {
    if (typeof vid !== 'string' || !vid) return;
    for (var i = 0; i < patchedVids.length; i++) {
      if (patchedVids[i] === vid) { patchedVids.splice(i, 1); break; }
    }
    patchedVids.push(vid);
    if (patchedVids.length > PATCHED_VID_CAP) patchedVids.shift();
  }

  function isPatchedVid(vid) {
    if (typeof vid !== 'string' || !vid) return false;
    for (var i = 0; i < patchedVids.length; i++) {
      if (patchedVids[i] === vid) return true;
    }
    return false;
  }

  // ---------------------------------------------------------------- ① 요청(Request) 레벨 (1.0.9)
  // 쇼츠 요청인가 — 쇼츠 URL(/shorts/<id> 또는 /shorts/)이나 본문의 isShorts·videoId 맥락으로 판별한다.
  // 쇼츠는 절대 건드리지 않는다.
  function isShortsReq(url, text) {
    try {
      if (/\/shorts(?:\/|[?#]|$)/.test(String(url || ''))) return true;
      if (text && /"isShorts"\s*:\s*true/.test(text)) return true;
      var p = String(location.pathname || '');
      if (/^\/shorts(?:\/|$)/.test(p)) {
        var m = p.match(/^\/shorts\/([^\/?#]+)/);
        var sid = m ? m[1] : '';
        var vm = text ? String(text).match(/"videoId"\s*:\s*"([^"]+)"/) : null;
        var vid = vm ? vm[1] : '';
        if (!sid || !vid || vid === sid) return true;
      }
    } catch (e) {}
    return false;
  }

  // JSON 요청 객체에 params = "eAFgAQ" 를 걸고 context.client.configInfo.appInstallData 를 지운다.
  // contentPlaybackContext.lactMilliseconds 같은 기존 필드는 건드리지 않는다. 바꾼 칸 수를 돌려준다.
  function patchReqObject(root) {
    var n = 0;
    // 최상위 요청 body.params
    if (root.params !== ADS_PARAMS) {
      try { root.params = ADS_PARAMS; n++; } catch (e) {}
    }
    // get_watch: body.playerRequest.params
    if (root.playerRequest && typeof root.playerRequest === 'object' && !isArr(root.playerRequest)
        && root.playerRequest.params !== ADS_PARAMS) {
      try { root.playerRequest.params = ADS_PARAMS; n++; } catch (e) {}
    }
    n += patchReqWalk(root, 0);
    return n;
  }

  function patchReqWalk(o, depth) {
    if (!o || typeof o !== 'object' || depth > 30) return 0;
    var n = 0, k, i;
    if (isArr(o)) {
      for (i = 0; i < o.length; i++) n += patchReqWalk(o[i], depth + 1);
      return n;
    }
    // contentPlaybackContext 를 가진 (중첩) 요청 노드에도 params
    if (hasOwn(o, 'contentPlaybackContext') && o.params !== ADS_PARAMS) {
      try { o.params = ADS_PARAMS; n++; } catch (e) {}
    }
    // 각 playbackContext 쪽 — 기존 필드(contentPlaybackContext 포함)는 그대로 두고 params 만
    if (o.playbackContext && typeof o.playbackContext === 'object' && !isArr(o.playbackContext)
        && o.playbackContext.params !== ADS_PARAMS) {
      try { o.playbackContext.params = ADS_PARAMS; n++; } catch (e) {}
    }
    // context.client.configInfo.appInstallData 삭제
    if (o.context && typeof o.context === 'object'
        && o.context.client && typeof o.context.client === 'object'
        && o.context.client.configInfo && typeof o.context.client.configInfo === 'object'
        && hasOwn(o.context.client.configInfo, 'appInstallData')) {
      try { delete o.context.client.configInfo.appInstallData; n++; } catch (e) {}
    }
    for (k in o) {
      if (hasOwn(o, k) && o[k] && typeof o[k] === 'object') n += patchReqWalk(o[k], depth + 1);
    }
    return n;
  }

  // 요청 JSON 글 — contentPlaybackContext 가 들어 있는 일반 영상 요청만 바꾼다(쇼츠 제외).
  // 바꿀 것이 없거나 JSON 이 아니면 null (부른 쪽이 원래 본문을 그대로 보낸다 — fail-safe).
  function patchReqText(text, url) {
    if (typeof text !== 'string' || text.length < 2) return null;
    if (text.indexOf('contentPlaybackContext') < 0) return null;
    var t = text.replace(/^\s+/, '');
    if (t.charAt(0) !== '{') return null;
    if (isShortsReq(url, text)) return null;
    var o;
    try { o = JSON.parse(t); } catch (e) { stats.reqErrors++; return null; }
    if (!o || typeof o !== 'object' || isArr(o)) return null;
    var n = 0;
    try { n = patchReqObject(o); } catch (e) { stats.reqErrors++; return null; }
    if (!n) return null;
    try { rememberPatchedVid(reqVideoId(o)); } catch (e) {}
    var out;
    try { out = JSON.stringify(o); } catch (e) { stats.reqErrors++; return null; }
    stats.reqPatched++;
    return out;
  }

  // fetch·Request·XHR 보내기 직전 요청 본문을 고친다. 문자열·Uint8Array·ArrayBuffer 를 다루며
  // 고칠 것이 없거나 실패하면 null (원래 본문을 그대로 보낸다 — fail-safe).
  function patchReqBody(body, url) {
    if (body == null) return null;
    try {
      if (typeof body === 'string') return patchReqText(body, url);
      if (typeof URLSearchParams === 'function' && body instanceof URLSearchParams) return null;
      var bytes = null, isAb = false;
      if (typeof ArrayBuffer === 'function' && body instanceof ArrayBuffer) {
        bytes = new Uint8Array(body); isAb = true;
      } else if (typeof ArrayBuffer === 'function' && ArrayBuffer.isView && ArrayBuffer.isView(body)) {
        bytes = new Uint8Array(body.buffer, body.byteOffset, body.byteLength);
      } else {
        return null;
      }
      if (!bytes || bytes.length < 2) return null;
      if (bytes[0] === 0x1f && bytes[1] === 0x8b) return null;    // gzip (TextEncoder 훅이 미리 고침)
      var b0 = bytes[0];
      if (b0 !== 0x7b && b0 !== 0x20 && b0 !== 0x09 && b0 !== 0x0a && b0 !== 0x0d) return null;
      var text = new TextDecoder('utf-8').decode(bytes);
      var patched = patchReqText(text, url);
      if (patched === null) return null;
      var enc;
      inEncode = 1;
      try { enc = new TextEncoder().encode(patched); } finally { inEncode = 0; }
      if (isAb) return enc.buffer.slice(enc.byteOffset, enc.byteOffset + enc.byteLength);
      return enc;
    } catch (e) {
      stats.reqErrors++;
      return null;
    }
  }

  // gzip·바이트 요청 대비 — 플레이어 요청 JSON 글을 TextEncoder.encode 가 받는 순간 고친다.
  // (fetch 가 이미 고친 글은 두 번 해도 그대로 — 멱등. 주소를 모르므로 player/get_watch 모양만 본다)
  var inEncode = 0;
  function wrapTextEncoder() {
    if (typeof TextEncoder !== 'function' || !TextEncoder.prototype || typeof TextEncoder.prototype.encode !== 'function') return;
    var orig = TextEncoder.prototype.encode;
    TextEncoder.prototype.encode = function (str) {
      if (!inEncode && typeof str === 'string' && str.length > 2 && str.indexOf('contentPlaybackContext') >= 0
          && /^\s*\{/.test(str)) {
        try {
          var t = str.replace(/^\s+/, '');
          if (!/"browseId"|"continuation"|"query"/.test(t.slice(0, 200))) {
            var out = patchReqText(str, /^\/shorts(?:\/|$)/.test(String(location.pathname || '')) ? '/shorts/' : '');
            if (out !== null) str = out;
          }
        } catch (e) { stats.reqErrors++; }
      }
      return orig.apply(this, arguments.length ? [str] : arguments);
    };
  }

  // new Request(url, { body }) 로 미리 만들어 두는 요청도 본문을 고친다
  function wrapRequest() {
    var Orig = window.Request;
    if (typeof Orig !== 'function') return;
    function WrappedRequest(input, init) {
      try {
        var u = typeof input === 'string' ? input : (input && input.url) || '';
        if (targetUrl(u) && init && typeof init === 'object' && init.body != null) {
          var nb = patchReqBody(init.body, u);
          if (nb !== null) {
            var copy = {};
            for (var k in init) { if (hasOwn(init, k)) copy[k] = init[k]; }
            copy.body = nb;
            init = copy;
          }
        }
      } catch (e) { stats.reqErrors++; }
      return new Orig(input, init);
    }
    WrappedRequest.prototype = Orig.prototype;
    try { Object.setPrototypeOf(WrappedRequest, Orig); } catch (e) {}
    window.Request = WrappedRequest;
  }

  // ---------------------------------------------------------------- ①' muteOnStart 복원 (1.0.10)
  // eAFgAQ 는 유튜브가 무음 미리보기에도 쓰는 무광고 컨텍스트라, 서버가 응답의
  // playerConfig.audioConfig.muteOnStart: true 를 내려보낸다. 패치한 영상(patchedVids)일 때만 false 로 되돌린다.
  // 응답 글에서 플레이 중 영상의 videoDetails.videoId 를 찾는다 — patchedVids 에 없으면 건드리지 않는다.
  function responseVideoIds(text) {
    var ids = [];
    var key = '"videoDetails"';
    var pos = 0, idx;
    while ((idx = text.indexOf(key, pos)) >= 0) {
      pos = idx + key.length;
      var seg = text.slice(pos, pos + 600);
      if (!/^\s*:\s*\{/.test(seg)) continue;
      var m = /"videoId"\s*:\s*"([^"]+)"/.exec(seg);
      if (m) ids.push(m[1]);
    }
    return ids;
  }

  function textHasPatchedVid(text) {
    var ids = responseVideoIds(text);
    for (var i = 0; i < ids.length; i++) {
      if (isPatchedVid(ids[i])) return true;
    }
    return false;
  }

  function fixMuteText(text) {
    if (typeof text !== 'string' || text.indexOf('muteOnStart') < 0) return null;
    if (!/"muteOnStart"\s*:\s*true/.test(text)) return null;
    try { if (!textHasPatchedVid(text)) return null; } catch (e) { return null; }
    var n = 0;
    var out = text.replace(/"muteOnStart"\s*:\s*true/g, function () { n++; return '"muteOnStart":false'; });
    if (!n) return null;
    stats.muteCleared += n;
    return { text: out, n: n };
  }

  // 응답 객체(XHR responseType=json · JSON.parse 훅 · ytInitialPlayerResponse) 쪽 — videoDetails.videoId 가
  // patchedVids 에 있고 playerConfig.audioConfig.muteOnStart === true 일 때만 false 로 되돌린다.
  function fixMutePlayerObject(p) {
    if (!p || typeof p !== 'object') return 0;
    try {
      var vd = p.videoDetails;
      var pc = p.playerConfig;
      var ac = pc && pc.audioConfig;
      if (vd && typeof vd === 'object' && isPatchedVid(vd.videoId)
          && ac && typeof ac === 'object' && ac.muteOnStart === true) {
        ac.muteOnStart = false;
        return 1;
      }
    } catch (e) {}
    return 0;
  }

  function fixMuteObject(o, depth) {
    if (!o || typeof o !== 'object' || depth > 4) return 0;
    var n = 0, i;
    if (isArr(o)) {
      for (i = 0; i < o.length && i < 10; i++) n += fixMuteObject(o[i], depth + 1);
      return n;
    }
    n += fixMutePlayerObject(o);
    if (hasOwn(o, 'playerResponse')) n += fixMuteObject(o.playerResponse, depth + 1);
    if (hasOwn(o, 'player')) n += fixMuteObject(o.player, depth + 1);
    return n;
  }

  // ---------------------------------------------------------------- ② 응답 no_ads 키 이름 치환 (1.0.9)
  // uBO trusted-replace-fetch-response 방식 — 응답 JSON 글에서 광고 목록 키 "이름만" 바꾼다.
  // JSON.parse·재직렬화를 하지 않아 588KB 응답도 빠르고 구조를 깨뜨리지 않는다. adBreak* 는 그대로.
  // 1.0.10 — 같은 응답 글에서 패치한 영상의 muteOnStart: true 도 false 로 되돌린다. 바꾼 것이 없으면 null.
  function scrubText(text) {
    if (typeof text !== 'string' || text.length < 2) return null;
    var n = 0;
    var out = text
      .replace(/"adPlacements"\s*:/g, function () { n++; return '"no_ads":'; })
      .replace(/"adSlots"\s*:/g, function () { n++; return '"no_ads_slots":'; })
      .replace(/"playerAds"\s*:/g, function () { n++; return '"no_ads_player":'; });
    var mute = null;
    try { mute = fixMuteText(out); } catch (e) { mute = null; }
    if (mute) out = mute.text;
    if (!n && !mute) return null;
    if (n) { stats.scrubbed++; stats.fields += n; }
    return { text: out, fields: n };
  }

  // XHR responseType=json — 이미 객체로 파싱된 응답에서 키 이름만 옮긴다 (adBreak* 는 그대로).
  function scrubObject(o, depth) {
    if (!o || typeof o !== 'object' || depth > 60) return 0;
    var n = 0, k;
    if (isArr(o)) {
      for (k = 0; k < o.length; k++) n += scrubObject(o[k], depth + 1);
      return n;
    }
    for (var i = 0; i < OBJ_RENAME.length; i++) {
      if (!hasOwn(o, OBJ_RENAME[i][0])) continue;
      try { o[OBJ_RENAME[i][1]] = o[OBJ_RENAME[i][0]]; delete o[OBJ_RENAME[i][0]]; n++; } catch (e) {}
    }
    for (k in o) {
      if (hasOwn(o, k) && o[k] && typeof o[k] === 'object') n += scrubObject(o[k], depth + 1);
    }
    return n;
  }

  // ---------------------------------------------------------------- fetch
  function patchInitBody(init, url) {
    if (!init || typeof init !== 'object' || init.body == null) return null;
    var nb = patchReqBody(init.body, url);
    if (nb === null) return null;
    var copy = {};
    for (var k in init) { if (hasOwn(init, k)) copy[k] = init[k]; }
    copy.body = nb;
    return copy;
  }

  function wrapFetch() {
    if (typeof window.fetch !== 'function') return;
    var orig = window.fetch;
    window.fetch = function (input, init) {
      var t0 = nowMs();   // fetch() 를 부른 순간 — 네트워크 RTT 의 시작
      var u = '';
      try { u = typeof input === 'string' ? input : (input && (input.url || String(input))) || ''; } catch (e) {}
      var isTarget = targetUrl(u);
      var callArgs = arguments;
      if (isTarget) {
        try {
          var newInit = patchInitBody(init, u);
          if (newInit) callArgs = [input, newInit];
        } catch (e) { stats.reqErrors++; }
      }
      var p = orig.apply(this, callArgs);
      if (!isTarget || !p || typeof p.then !== 'function') return p;
      var rec = { kind: urlKind(u), at: t0, wall: Date.now(),
        netMs: -1, textMs: -1, scrubMs: -1, bytes: 0, fields: 0 };
      var pushed = false;
      function finish() { if (!pushed) { pushed = true; pushRing(timings, TIMING_CAP, rec); } }
      return p.then(function (res) {
        var tNet = nowMs();   // 응답 promise 가 풀린 순간
        stats.fetch++;
        rec.netMs = Math.max(0, tNet - t0);
        try {
          if (!res || typeof res.clone !== 'function') { finish(); return res; }
          if (res.status === 204 || res.status === 205 || res.status === 304) { finish(); return res; }
          return res.clone().text().then(function (text) {
            var tText = nowMs();   // res.clone().text() 가 끝난 순간
            var cleaned = scrubText(text);
            var tScrub = nowMs();   // 키 이름 치환이 끝난 순간
            rec.textMs = Math.max(0, tText - tNet);
            rec.scrubMs = Math.max(0, tScrub - tText);
            rec.bytes = text.length;
            rec.fields = cleaned ? cleaned.fields : 0;
            finish();
            if (!cleaned) return res;
            var h = new Headers(res.headers);
            h.delete('content-length');
            h.delete('content-encoding');
            h.delete('transfer-encoding');
            var out = new Response(cleaned.text, { status: res.status, statusText: res.statusText, headers: h });
            try { Object.defineProperty(out, 'url', { value: res.url }); } catch (e) {}
            return out;
          }).catch(function () { finish(); return res; });
        } catch (e) { finish(); return res; }
      }, function (err) {
        rec.netMs = Math.max(0, nowMs() - t0);
        finish();
        throw err;
      });
    };
  }

  // ---------------------------------------------------------------- XMLHttpRequest
  function xhrText(xhr, raw) {
    if (typeof raw !== 'string') return raw;
    var c = xhr.__mybYtAdCache;
    if (c && c.raw === raw) return c.out;
    var cleaned = null;
    try { cleaned = scrubText(raw); } catch (e) { cleaned = null; }
    var out = cleaned === null ? raw : cleaned.text;
    try { xhr.__mybYtAdCache = { raw: raw, out: out }; } catch (e) {}
    return out;
  }

  function attachXhr(xhr, rtDesc, rDesc) {
    if (!xhr || xhr.__mybYtAdXhr || !targetUrl(xhr.__mybYtAdUrl)) return;
    xhr.__mybYtAdXhr = 1;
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
              var m = fixMuteObject(raw, 0);
              if (m) stats.muteCleared += m;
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
    proto.send = function (body) {
      var args = arguments;
      try {
        if (targetUrl(this.__mybYtAdUrl)) {
          stats.xhr++;
          if (args.length > 0 && args[0] != null) {
            var nb = patchReqBody(args[0], this.__mybYtAdUrl);
            if (nb !== null) { args = Array.prototype.slice.call(arguments); args[0] = nb; }
          }
          attachXhr(this, rtDesc, rDesc);
        }
      } catch (e) { stats.reqErrors++; args = arguments; }
      return origSend.apply(this, args);
    };
  }

  // ---------------------------------------------------------------- ③ ytInitialPlayerResponse 초기 객체 정리 (1.0.9)
  // 페이지 첫 로드 때 이미 있던 객체와, Object.defineProperty setter 로 뒤에 들어오는 객체에서
  // adPlacements · playerAds · adSlots 를 undefined 로 정리한다 (uBO set 스크립트릿과 같은 효과).
  function pruneInitial(o, depth) {
    if (!o || typeof o !== 'object' || depth > 60) return 0;
    var n = 0, k;
    if (isArr(o)) {
      for (k = 0; k < o.length; k++) n += pruneInitial(o[k], depth + 1);
      return n;
    }
    for (var i = 0; i < AD_KEYS.length; i++) {
      k = AD_KEYS[i];
      if (!hasOwn(o, k) || o[k] === undefined) continue;
      try { o[k] = undefined; n++; } catch (e) {}
    }
    try { var mc = fixMutePlayerObject(o); if (mc) stats.muteCleared += mc; } catch (e) {}
    for (k in o) {
      if (hasOwn(o, k) && o[k] && typeof o[k] === 'object') n += pruneInitial(o[k], depth + 1);
    }
    return n;
  }

  function installInitialPruner() {
    try {
      var cur = window.ytInitialPlayerResponse;
      if (cur && typeof cur === 'object') stats.initialPruned += pruneInitial(cur, 0);
      var d = Object.getOwnPropertyDescriptor(window, 'ytInitialPlayerResponse');
      if (d && d.configurable === false) return;
      var val = cur;
      Object.defineProperty(window, 'ytInitialPlayerResponse', {
        configurable: true,
        enumerable: true,
        get: function () { return val; },
        set: function (v) {
          try { if (v && typeof v === 'object') stats.initialPruned += pruneInitial(v, 0); } catch (e) {}
          val = v;
        }
      });
    } catch (e) {}
  }

  // ---------------------------------------------------------------- JSON.parse 훅 (1.0.10)
  // 페이지가 응답 글을 JSON.parse 로 파싱하는 경로(get_watch·SPA 전환 등) — 패치한 영상(patchedVids)의
  // 플레이어 응답 객체에만 동작한다. 미리보기·다른 JSON 은 건드리지 않는다.
  function looksLikePlayerResponse(o) {
    if (!o || typeof o !== 'object') return false;
    if (isArr(o)) {
      if (o.length > 10) return false;
      for (var i = 0; i < o.length; i++) { if (looksLikePlayerResponse(o[i])) return true; }
      return false;
    }
    return !!(o.playerResponse || o.playerConfig || hasOwn(o, 'videoDetails'));
  }

  function wrapJsonParse() {
    if (!window.JSON || typeof window.JSON.parse !== 'function') return;
    var origParse = window.JSON.parse;
    window.JSON.parse = function (str, reviver) {
      var out = arguments.length > 1 ? origParse.call(window.JSON, str, reviver) : origParse.call(window.JSON, str);
      try {
        if (patchedVids.length && looksLikePlayerResponse(out)) {
          var m = fixMuteObject(out, 0);
          if (m) stats.muteCleared += m;
        }
      } catch (e) {}
      return out;
    };
  }

  // ---------------------------------------------------------------- DOM 즉시 넘기기 (최후 안전망)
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

  installInitialPruner();
  wrapTextEncoder();
  wrapRequest();
  wrapFetch();
  wrapXhr();
  wrapJsonParse();
  startObserver();
  listenVideoEvents();

  // 광고 데이터 추출(AdDebugExport)에서 읽는 상태 — 다음 로그에 요청 변조·응답 치환·초기 정리·지금 광고 여부가 남는다
  window.__mybYtAdScrubInfo = function () {
    return {
      active: true, host: String(location.hostname || ''),
      scrubMode: SCRUB_MODE,
      fetch: stats.fetch, xhr: stats.xhr, scrubbed: stats.scrubbed, fields: stats.fields,
      reqPatched: stats.reqPatched, reqErrors: stats.reqErrors, initialPruned: stats.initialPruned,
      muteCleared: stats.muteCleared, patchedVidCount: patchedVids.length,
      skips: stats.skips, adSkipCount: stats.skips, seeks: stats.seeks, mutes: stats.mutes,
      timer: !!adTimer, adNow: adActive(),
      timings: timings.slice(), videoEvents: videoEvents.slice()
    };
  };
})();
