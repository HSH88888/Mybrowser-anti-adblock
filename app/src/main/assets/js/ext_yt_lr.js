// 확장 #1: 유튜브 이중 자막 (2.0.26 — 하단 툴바 바로 위 카드 · 원하면 떠 있는 팝업, 랭귀지 리액터 방식 CC 자막 추출 + 단어 클릭 사전)
// 2.0.28 — 유튜브가 거는 `require-trusted-types-for 'script'`에서 죽지 않게 innerHTML 대입을 모두 없앴다
//   (grab·mini는 createElement+textContent, 엔티티 복원은 decodeEntities 정규식). 이 파일에 HTML 대입 싱크 0건.
// 2.0.29 — 구글 번역 429(Too Many Requests)로 한글 자막·단어 뜻이 비던 것:
//   ① 실시간 CC는 문장이 450ms 넘게 그대로이거나 끝맺음 기호일 때만 번역한다(단어마다 부르지 않음),
//      같은 문장은 다시 부르지 않는다(transCache·lineCache). 요청은 한 번에 하나씩 220ms 간격(queueTrans).
//   ② translate_a/single이 429면 3분 동안 안 부르고 **백업 번역**으로 간다 — clients5.google.com(같은 구글,
//      quota가 따로 세는 문 · CORS `*`) → api.mymemory.translated.net. 유튜브 자체 한국어 트랙(tlang=ko)이 있으면 그것이 1순위.
//   ③ 사전 카드에 🔊 발음 버튼: dictionaryapi.dev의 phonetics[].audio(mp3)를 재생, 없거나 막히면 기기 TTS
//      (window.MyBrowser.speak) → window.speechSynthesis. ④ 실시간 CC에서도 이전·다시·한 문장씩이 돈다(liveHistory).
// 2.0.38 — **자막 문장 🔊 · 한 번 톡으로 재생** (사용자 요청: "유튜브 이중 자막 기능만")
//   ① 카드 제어 줄에 `🔊`(`이전 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기`) — 지금 자막 문장을 앱의 구글 TTS
//      (`MyBrowser.speak` → `ExtensionHub.fetchGtts`, Referer 없는 mp3 → MediaPlayer → 기기 TTS 0.9배속)로 읽는다.
//      자막이 없을 때의 안내 문구('자막을 불러오는 중…' 등)는 읽지 않는다. 전체화면 네이티브 오버레이의 `🔊 문장`도 같은 길.
//   ② 단어 사전·문장 🔊 때문에 **우리가** 멈춘 영상만 `pausedByExt`로 표시하고, 그 상태에서 카드 바깥을
//      **한 번 톡**(이동 12px 미만) 치면 곧바로 재생한다 — ▶를 다시 눌러야 하던 두 번 터치를 없앤다.
//      이미 멈춰 있던 영상(사용자가 멈춤)은 건드리지 않고, 사전 카드(전체화면 사전 박스 포함)도 함께 닫는다.
// 2.0.39 — **단어 뜻 세 가지 · 영영 풀이 한글 해석 · 사전 박스 내부 스크롤 · `다음` 버튼** (사용자 요청)
//   ① 사전: dictionaryapi.dev의 meanings를 **최대 3개**(품사 + 영영 풀이 + 있으면 예문)까지 보여 주고,
//      첫 번째 영영 풀이에는 구글 번역(HI) **한글 해석 1줄**을 붙인다 — 단어당 1회만 부르고 캐시한다.
//      한글 단어 뜻(senses)도 **최대 4개**까지 한 줄에 하나씩.
//   ② 사전 박스 본문(`.dbody`)은 `max-height:156px` · `overflow-y:auto` · `overscroll-behavior:contain` —
//      뜻이 많아도 카드가 화면을 덮지 않고, 박스 안 스크롤이 뒤의 유튜브 페이지로 새지 않는다.
//   ③ 제어 줄은 `이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기` — `다음`은 큐 모드에서 다음 큐,
//      실시간 CC에서는 `이전`으로 되감았던 문장(`liveFuture`)을 한 칸 앞으로, 이미 최신이면 3초 앞으로 간다.
// 2.0.40 — **전체화면 기본 자막 겹침 수정 · 단어 즐겨찾기(색칠) · 단어장·맞추기** (사용자 지시, 스크린샷 45801·45803·45805·45807)
//   ① 전체화면에서 유튜브 기본 자막이 우리 자막 뒤로 겹쳐 보이던 것 — 앱의 전체화면 자막 바가 떠 있을 때
//      (`window.__mybExtFsSub`, `ExtensionHub.syncFsSub`가 알려 준다)도 기본 자막을 숨긴다.
//      `display:none`은 쓰지 않는다 — `.ytp-caption-segment`의 `textContent` 읽기(실시간 CC)는 그대로 살아 있어야 한다.
//      전체화면을 들고 나도(`fullscreenchange`) 숨김 스타일을 다시 세운다.
//   ② 사전 카드의 `☆ 즐겨찾기`/`★ 저장됨` — 담은 단어는 자막 문장에서 **금빛으로 색칠**되고(전체화면 네이티브 오버레이도 같다),
//      `★`를 끄면 색칠도 즉시 풀린다. 저장은 앱의 별도 저장소(`MyBrowser.vocabToggle` → `YtVocabStore`, SharedPreferences "myb_ext_vocab").
//   ③ `⭐ 단어장` — 사전 카드 아래·전체화면 사전 박스·`더보기 › 확장 기능`에서 연다(`MyBrowser.vocabOpen`, `YtVocabUi`).
// ExtensionHub가 ON일 때만 유튜브에 주입되며, 끄면 window.__mybExtOff_yt_lr()가 즉시 정리한다.
// 화면 밖으로 나가는 입구: window.__mybExtBottomPx(px) = 앱 하단 바 높이 · window.__mybExtPopup_yt_lr(on) = 팝업 전환
(function () {
  if (window.__mybExtYtLr) return;
  window.__mybExtYtLr = 1;

  var HOST_ID = '__myb-ext-yt-lr';
  var LAYOUT_STYLE_ID = '__myb-ext-yt-lr-layout';
  var curVid = '';
  var origCues = [];
  var koCues = [];
  var lastIdx = -1;
  var lastDomText = '';
  var showKo = true;
  var autoPause = false;
  var collapsed = false;
  var pausedForIdx = -1;
  var loading = false;
  var timer = 0;
  var dictCache = {};
  var transCache = {};        // 번역 엔진 결과 (2.0.29 — 같은 문장·단어를 다시 부르지 않는다)
  var lineCache = {};
  var linePending = {};
  var liveHistory = [];       // 실시간 CC에서 지나간 문장 [{t, s}] — 이전·다시가 이 영상 시각으로 되돌아간다 (2.0.29)
  var liveText = '';          // 지금 자막 띠에 보이는 글 (디바운스 판단용)
  var liveSeenAt = 0;         // 그 글이 처음 보인 때 (ms)
  var liveStartSec = 0;       // 그 글이 처음 보인 영상 시각 (초)
  var liveShown = '';         // 카드에 마지막으로 그린 실시간 문장
  var liveFuture = [];        // 2.0.39 — '이전'으로 되감을 때 잘라 낸 뒤쪽 문장. '다음'이 한 칸씩 다시 쓴다
  var gtxDownUntil = 0;       // translate_a/single이 429·403이면 그때까지 안 부른다 (2.0.29)
  var altDownUntil = 0;       // clients5 백업도 막히면
  var myMemDownUntil = 0;     // MyMemory까지 막히면
  var transQueue = null;      // 번역 요청 줄 (한 번에 하나씩, 사이 간격)
  var lastTransAt = 0;
  var pronAudio = null;       // 지금 재생 중인 발음 (2.0.29 🔊)
  var pausedByExt = false;    // 2.0.38 — 우리가(단어 사전·문장 🔊) 멈춘 영상인가 — 사용자가 멈춘 영상은 건드리지 않는다
  var tapStart = null;        // 2.0.38 — 카드 바깥 '한 번 톡' 판별 (pointerdown 자리·pointerId)
  var TAP_SLOP = 12;          // 이만큼 넘게 움직였으면 스크롤·끌기다 — 짧은 탭만 '재생'으로 본다
  var dictWanted = false;     // 2.0.38 — 사전 카드를 닫은 뒤 늦게 온 뜻이 다시 열지 않게
  // 2.0.40 — 앱의 전체화면 자막 바가 떠 있는지 (ExtensionHub.syncFsSub → window.__mybExtFsSub).
  //   페이지를 열 때 앱이 window.__mybExtFsSub=0/1 로 심고, 켜고 끌 때마다 함수로 다시 알려 준다.
  var fsSubOn = typeof window.__mybExtFsSub === 'number' ? !!window.__mybExtFsSub : true;
  // 2.0.40 — 단어장에 담은 단어의 key(소문자) 모음. 앱(MyBrowser.vocabKeys → YtVocabStore)이 원본이다.
  var vocab = {};

  // 2.0.29 — 429를 피하는 문턱값
  var LIVE_HOLD_MS = 450;     // 실시간 CC: 문장이 이만큼 그대로 있어야 번역한다
  var TRANS_GAP_MS = 220;     // 번역 요청 사이 최소 간격 (한꺼번에 몰아 쏘지 않는다)
  var GTX_COOLDOWN_MS = 180000;   // 429 뒤 3분은 translate_a/single을 안 부른다
  var ALT_COOLDOWN_MS = 180000;
  var MYMEM_COOLDOWN_MS = 600000;
  var SENT_END = /[.!?…。？！]["'”’)\]]?$/;
  var signedUrls = {};
  var capturedCues = {};
  var darkMode = typeof window.__mybExtDark === 'number'
    ? !!window.__mybExtDark
    : (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches);

  // ------------------------------------------------------------------ 1. 유튜브 timedtext 네트워크 후킹 (PoToken 서명 포함 캡처)

  /** HTML 엔티티(&amp; · &lt; · &#39; · &#x1F600; …)를 글자로 되돌린다. (2.0.28)
   *  전에는 `textarea.innerHTML = raw`로 복원했는데, m.youtube.com이
   *  `Content-Security-Policy: require-trusted-types-for 'script'`를 걸어 두어
   *  `innerHTML` 대입이 곧바로 TypeError로 죽었다(스크립트 전체가 그 자리에서 멈춤).
   *  그래서 DOM을 거치지 않고 정규식으로 바로 바꾼다 — Trusted Types 위반 0건. */
  var NAMED_ENTITIES = {
    amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: '\u00a0',
    hellip: '\u2026', mdash: '\u2014', ndash: '\u2013', middot: '\u00b7',
    lsquo: '\u2018', rsquo: '\u2019', ldquo: '\u201c', rdquo: '\u201d'
  };

  function decodeEntities(text) {
    if (!text || text.indexOf('&') < 0) return text || '';
    return text.replace(/&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);/g, function (whole, body) {
      if (body.charAt(0) === '#') {
        var hex = body.charAt(1) === 'x' || body.charAt(1) === 'X';
        var code = parseInt(hex ? body.slice(2) : body.slice(1), hex ? 16 : 10);
        if (!isFinite(code) || code <= 0 || code > 0x10FFFF) return whole;
        try { return String.fromCodePoint(code); } catch (e) { return whole; }
      }
      var v = NAMED_ENTITIES[body.toLowerCase()];
      return v == null ? whole : v;
    });
  }

  /** 태그를 떼고 글자만 — `<s>` 조각은 DOM textContent처럼 그냥 이어 붙인다(원래 조각마다 빈칸이 들어 있다) */
  function stripTags(html) {
    return (html || '').replace(/<[^>]*>/g, '');
  }

  /** 태그 하나의 속성 → { t: '1234', d: '2500' } (작은따옴표·큰따옴표 둘 다) */
  function parseAttrs(tag) {
    var o = {};
    var re = /([\w:-]+)\s*=\s*("([^"]*)"|'([^']*)')/g;
    var m;
    while ((m = re.exec(tag || ''))) {
      o[m[1].toLowerCase()] = m[3] != null ? m[3] : m[4];
    }
    return o;
  }

  /** 자막 XML → [{s, e, t}]
   *  2.0.28: `DOMParser.parseFromString`은 형식(text/xml)과 상관없이 **TrustedHTML 싱크**라
   *  유튜브(require-trusted-types-for 'script')에서는 호출 즉시 TypeError가 났다(→ 자막 파싱 늘 빈 목록).
   *  그래서 태그·속성을 정규식으로 직접 읽는다 — timedtext 응답(srv1 `<text>`, srv3 `<p>`)은 구조가 단순하다. */
  function parseXmlCues(xmlText) {
    var out = [];
    if (!xmlText || xmlText.indexOf('<') < 0) return out;
    try {
      // srv3 형식: <p t="1234" d="2500"><s>…</s></p>
      var ps = xmlText.match(/<p\b[^>]*>[\s\S]*?<\/p>/g);
      if (ps && ps.length) {
        for (var i = 0; i < ps.length; i++) {
          var pa = parseAttrs(ps[i].match(/<p\b[^>]*>/)[0]);
          if (pa.t == null) continue;
          var tMs = parseInt(pa.t || '0', 10);
          var dMs = parseInt(pa.d || '2500', 10);
          var pTxt = decodeEntities(stripTags(ps[i])).replace(/\s+/g, ' ').trim();
          if (!pTxt) continue;
          var pSec = tMs / 1000;
          out.push({ s: pSec, e: pSec + Math.max(0.4, dMs / 1000), t: pTxt });
        }
        return out;
      }
      // 표준 XML 형식: <text start="1.23" dur="2.5">…</text>
      var ts = xmlText.match(/<text\b[^>]*>[\s\S]*?<\/text>/g);
      if (!ts) return out;
      for (var j = 0; j < ts.length; j++) {
        var ta = parseAttrs(ts[j].match(/<text\b[^>]*>/)[0]);
        if (ta.start == null) continue;
        var stSec = parseFloat(ta.start || '0');
        var duSec = parseFloat(ta.dur || '2.5');
        // 이중 인코딩된 HTML 엔티티 복원 — 원래 textContent(1회) + textarea.innerHTML(2회)과 같게 두 번 푼다
        var raw = decodeEntities(decodeEntities(stripTags(ts[j]))).replace(/\s+/g, ' ').trim();
        if (raw) out.push({ s: stSec, e: stSec + Math.max(0.4, duSec), t: raw });
      }
    } catch (e) {}
    return out;
  }

  function parseJson3(data) {
    var out = [];
    if (!data || !Array.isArray(data.events)) return out;
    for (var i = 0; i < data.events.length; i++) {
      var ev = data.events[i];
      if (!ev || !ev.segs || ev.tStartMs == null) continue;
      var txt = ev.segs.map(function (s) { return s.utf8 || ''; }).join('').replace(/\s+/g, ' ').trim();
      if (!txt) continue;
      var s = ev.tStartMs / 1000;
      var d = (ev.dDurationMs || 2500) / 1000;
      out.push({ s: s, e: s + Math.max(0.4, d), t: txt });
    }
    return out;
  }

  function parseAnyPayload(text) {
    if (!text) return [];
    var trimmed = text.trim();
    if (!trimmed) return [];
    if (trimmed.charAt(0) === '{') {
      try { return parseJson3(JSON.parse(trimmed)); } catch (e) { return []; }
    }
    if (trimmed.charAt(0) === '<') return parseXmlCues(trimmed);
    return [];
  }

  function onTimedtextCaptured(urlStr, bodyText) {
    try {
      var u = new URL(urlStr, location.origin);
      if (u.pathname.indexOf('/api/timedtext') < 0) return;
      var vid = u.searchParams.get('v') || curVid;
      if (!vid) return;
      var tlang = (u.searchParams.get('tlang') || '').toLowerCase();
      var lang = (u.searchParams.get('lang') || '').toLowerCase();
      var cues = parseAnyPayload(bodyText);
      if (!cues.length) return;

      if (!capturedCues[vid]) capturedCues[vid] = { orig: [], ko: [] };
      var isKoTrack = tlang.indexOf('ko') === 0 || (!tlang && lang.indexOf('ko') === 0);
      if (tlang.indexOf('ko') === 0) {
        capturedCues[vid].ko = cues;
        if (vid === curVid) {
          koCues = cues;
          lastIdx = -1;
        }
      } else {
        capturedCues[vid].orig = cues;
        signedUrls[vid] = u.href;
        if (vid === curVid) {
          origCues = cues;
          lastIdx = -1;
          setStatus('자막');
          // 원어가 한국어가 아니면 같은 pot 서명 주소로 한국어 번역 자막도 즉시 미리 받음
          if (!isKoTrack && !koCues.length) {
            fetchKoFromSignedUrl(vid, u.href);
          }
        }
      }
    } catch (e) {}
  }

  function fetchKoFromSignedUrl(vid, baseHref) {
    try {
      var u = new URL(baseHref, location.origin);
      u.searchParams.set('tlang', 'ko');
      u.searchParams.set('fmt', 'json3');
      var href = u.href;
      /** 유튜브 자체 한국어 트랙이 1순위 — 받으면 문장 번역을 아예 안 한다(429도 없다). 비어 오면 2초·4초 간격으로 두 번 더 (2.0.29) */
      function attempt(n) {
        if (vid !== curVid || koCues.length) return;
        fetch(href, { credentials: 'include' })
          .then(function (r) { return r.text(); })
          .then(function (txt) {
            var list = parseAnyPayload(txt);
            if (list.length) {
              if (vid === curVid) {
                koCues = list;
                lastIdx = -1;
              }
              return;
            }
            if (n < 3) setTimeout(function () { attempt(n + 1); }, 2000 * n);
          }).catch(function () {
            if (n < 3) setTimeout(function () { attempt(n + 1); }, 2000 * n);
          });
      }
      attempt(1);
    } catch (e) {}
  }

  window.__mybYtCaptionCb = onTimedtextCaptured;

  var origFetch = window.fetch;
  if (origFetch && !window.__mybYtFetchHooked) {
    window.__mybYtFetchHooked = 1;
    window.fetch = function (input, init) {
      var urlStr = typeof input === 'string' ? input : (input && input.url ? input.url : '');
      var resPromise = origFetch.apply(this, arguments);
      if (window.__mybYtCaptionCb && urlStr && urlStr.indexOf('/api/timedtext') >= 0) {
        resPromise.then(function (res) {
          try {
            res.clone().text().then(function (t) {
              if (window.__mybYtCaptionCb) window.__mybYtCaptionCb(urlStr, t);
            }).catch(function () {});
          } catch (e) {}
        }).catch(function () {});
      }
      return resPromise;
    };
  }

  if (window.XMLHttpRequest && !window.__mybYtXhrHooked) {
    window.__mybYtXhrHooked = 1;
    var xhrOpen = XMLHttpRequest.prototype.open;
    var xhrSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function (m, url) {
      this.__mybUrl = typeof url === 'string' ? url : '';
      return xhrOpen.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function () {
      if (window.__mybYtCaptionCb && this.__mybUrl && this.__mybUrl.indexOf('/api/timedtext') >= 0) {
        var self = this;
        self.addEventListener('load', function () {
          try {
            if (window.__mybYtCaptionCb && typeof self.responseText === 'string' && self.responseText) {
              window.__mybYtCaptionCb(self.__mybUrl, self.responseText);
            }
          } catch (e) {}
        });
      }
      return xhrSend.apply(this, arguments);
    };
  }

  // ------------------------------------------------------------------ 2. 하단 툴바 위 카드 UI (고정 ↔ 떠 있는 팝업 · 앱 색·모서리와 통일)
  //   기본은 **하단 툴바 바로 위에 붙는 고정 카드** — 바가 없으면 화면 맨 아래에서 8px.
  //   Native(FullscreenBar)가 window.__mybExtBottomPx(px)로 **지금 보이는 하단 바 높이**를 알려 주면
  //   그만큼 비켜 앉는다(바가 내려간 ⛶·숨김 상태면 0이 와서 화면 맨 아래로 내려간다).
  //   `더보기 › 확장 기능 › 떠 있는 팝업으로 보기`(또는 window.__mybExtPopup_yt_lr(on))를 켜면
  //   손가락으로 끌어 옮길 수 있는 팝업이 된다 — 켜고 끈 값은 앱(ExtensionHub/Prefs)이 저장한다.
  //   색·모서리·테두리·글자 크기는 앱 토큰(surface·surface_variant·surface_container·outline·accent·accent_soft)과
  //   SheetUi.card(16dp)·SheetUi.button(14dp)에 맞췄다.
  var layoutStyle = document.getElementById(LAYOUT_STYLE_ID);
  if (!layoutStyle) {
    layoutStyle = document.createElement('style');
    layoutStyle.id = LAYOUT_STYLE_ID;
    (document.head || document.documentElement).appendChild(layoutStyle);
  }

  var host = document.createElement('div');
  host.id = HOST_ID;
  host.style.cssText = 'position:fixed;left:0;right:0;top:0;bottom:0;z-index:2147483000;display:none;pointer-events:none;';
  var root = host.attachShadow ? host.attachShadow({ mode: 'open' }) : host;

  var st = document.createElement('style');
  st.textContent =
    ':host{--card:#FFFFFF;--alt:#F6F8FB;--pill:#F0F2F6;--line:#E3E7ED;--ink:#101318;--sub:#5F6875;--acc:#1667D9;--accSoft:#E8F0FE;--dock:0px;}' +
    ':host(.dark){--card:#12151B;--alt:#191D24;--pill:#232830;--line:#2E343D;--ink:#E7EAF0;--sub:#AFB8C6;--acc:#8AB4F8;--accSoft:#223A5E;}' +
    ':host(.dark) .w.sv{background:#7A5B00;color:#FFEDB0;}' +
    ':host(.dark) .w.sv.sel{background:var(--accSoft);color:var(--acc);}' +
    '*{box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;-webkit-tap-highlight-color:transparent;}' +
    '.card{position:fixed;left:10px;right:10px;bottom:calc(var(--dock) + 8px);max-width:440px;margin:0 auto;' +
    'background:var(--card);color:var(--ink);border:1px solid var(--line);border-radius:16px;' +
    'box-shadow:0 8px 24px rgba(0,0,0,.16);padding:4px 10px 8px;pointer-events:auto;}' +
    '.card.hide{display:none;}' +
    '.grab{display:none;height:18px;margin:-2px 0 2px;align-items:center;justify-content:center;cursor:grab;touch-action:none;}' +
    '.grab i{display:block;width:36px;height:4px;border-radius:2px;background:var(--line);}' +
    '.card.pop .grab{display:flex;}' +
    '.card.pop{touch-action:none;}' +
    '.card.drag{box-shadow:0 14px 32px rgba(0,0,0,.24);}' +
    '.top{display:flex;align-items:center;justify-content:space-between;gap:6px;}' +
    '.tag{flex:1 1 auto;min-width:0;font-size:12px;font-weight:700;color:var(--sub);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}' +
    '.ctrls{display:flex;align-items:center;gap:4px;flex-wrap:nowrap;flex-shrink:0;}' +
    'button,a.pill{height:28px;padding:0 7px;border-radius:14px;border:1px solid transparent;background:var(--pill);' +
    'color:var(--sub);font-size:11px;font-weight:700;cursor:pointer;display:inline-flex;align-items:center;' +
    'justify-content:center;text-decoration:none;white-space:nowrap;}' +
    'button.on{background:var(--accSoft);border-color:var(--acc);color:var(--acc);}' +
    '.lines{margin-top:5px;min-height:20px;}' +
    '.orig{font-size:14.5px;line-height:1.42;font-weight:600;color:var(--ink);word-break:keep-all;}' +
    '.w{display:inline-block;padding:0 2px;border-radius:4px;cursor:pointer;}' +
    '.w.sel{background:var(--accSoft);color:var(--acc);}' +
    // 2.0.40 — 단어장에 담은 단어는 금빛으로 색칠 (다크는 어두운 금빛 바탕 + 밝은 글자)
    '.w.sv{background:#FFE082;color:#3A2B00;}' +
    '.w.sv.sel{background:var(--accSoft);color:var(--acc);}' +
    '.ko{font-size:13px;line-height:1.38;color:var(--acc);margin-top:2px;word-break:keep-all;}' +
    '.ko.hide{display:none;}' +
    '.dict{display:none;margin:7px 0 1px;background:var(--alt);color:var(--ink);border:1px solid var(--line);' +
    'border-radius:14px;padding:10px 12px;}' +
    '.dict.show{display:block;}' +
    '.dh{display:flex;align-items:center;justify-content:space-between;gap:8px;}' +
    '.dw{font-size:15px;font-weight:800;color:var(--acc);}' +
    '.dp{font-size:12px;color:var(--sub);margin-left:6px;font-weight:400;}' +
    '.say{height:24px;padding:0 6px;margin-left:5px;font-size:13px;line-height:1;background:transparent;vertical-align:middle;}' +
    '.say:active{background:var(--accSoft);}' +
    '.dm{font-size:13.5px;color:var(--ink);line-height:1.45;font-weight:600;}' +
    '.de{font-size:12px;color:var(--sub);margin-top:3px;line-height:1.38;}' +
    '.df{display:flex;flex-wrap:wrap;justify-content:flex-end;gap:6px;margin-top:8px;}' +
    // 2.0.40 — 즐겨찾기(☆/★) — 담긴 단어는 금빛 알약
    'button.star.on{background:#FFF3C4;border-color:#C9A227;color:#6B5200;}' +
    ':host(.dark) button.star.on{background:#4A3B00;border-color:#C9A227;color:#FFEDB0;}' +
    // 2.0.39 — 사전 박스 본문만 스크롤 (뜻이 3개 + 예문까지 와도 카드가 화면을 덮지 않게)
    '.dbody{margin-top:5px;max-height:156px;overflow-y:auto;overscroll-behavior:contain;' +
    '-webkit-overflow-scrolling:touch;touch-action:pan-y;}' +
    '.dbody::-webkit-scrollbar{width:4px;}' +
    '.dbody::-webkit-scrollbar-thumb{background:var(--line);border-radius:2px;}' +
    '.dml{font-size:13.5px;line-height:1.45;font-weight:600;color:var(--ink);}' +
    '.dml+.dml{margin-top:1px;}' +
    '.dpos{font-size:11.5px;font-weight:800;color:var(--acc);margin-top:6px;}' +
    '.ddef{font-size:12.5px;line-height:1.4;color:var(--sub);margin-top:1px;}' +
    '.dex{font-size:11.5px;line-height:1.35;color:var(--sub);opacity:.85;margin-top:1px;}' +
    '.dk{font-size:12px;line-height:1.38;color:var(--acc);margin-top:6px;}' +
    '.dk.hide{display:none;}' +
    // 2.0.39 — 가로로 눕힌 짧은 화면에서는 사전 본문을 더 줄인다 (카드가 화면 위로 넘치지 않게)
    '@media(max-height:520px){.dbody{max-height:78px;}}' +
    // 2.0.39 — 폴드8 커버(344dp)에서도 버튼 7개가 한 줄에 눌리는 크기로 들어간다
    '@media(max-width:360px){' +
    '.card{left:6px;right:6px;padding:4px 7px 8px;}' +
    '.top{gap:4px;}' +
    '.ctrls{gap:3px;}' +
    'button,a.pill{padding:0 5px;font-size:10.5px;}' +
    '.tag{font-size:11px;}' +
    '}' +
    '.mini{position:fixed;right:10px;bottom:calc(var(--dock) + 8px);display:none;align-items:center;gap:6px;height:34px;' +
    'padding:0 13px;border-radius:16px;background:var(--card);border:1px solid var(--line);' +
    'box-shadow:0 6px 18px rgba(0,0,0,.16);color:var(--ink);font-size:12px;font-weight:700;' +
    'pointer-events:auto;cursor:pointer;white-space:nowrap;}' +
    '.mini.show{display:inline-flex;}' +
    '.mini b{color:var(--acc);font-weight:800;}';
  root.appendChild(st);

  function applyTheme(isDark) {
    darkMode = !!isDark;
    if (darkMode) host.classList.add('dark');
    else host.classList.remove('dark');
  }
  applyTheme(darkMode);
  window.__mybExtTheme_yt_lr = applyTheme;

  var card = document.createElement('div');
  card.className = 'card';

  var grab = document.createElement('div');
  grab.className = 'grab';
  grab.appendChild(document.createElement('i'));   // innerHTML 금지 (유튜브 Trusted Types)

  var topRow = document.createElement('div');
  topRow.className = 'top';
  var elTag = document.createElement('span');
  elTag.className = 'tag';
  elTag.textContent = '이중 자막';
  var ctrls = document.createElement('div');
  ctrls.className = 'ctrls';

  function mkBtn(txt, fn) {
    var b = document.createElement('button');
    b.type = 'button';
    b.textContent = txt;
    b.addEventListener('click', function (e) { e.stopPropagation(); fn(b); });
    return b;
  }

  /** 영상의 한 시점으로 되돌려 재생 — 이전·다시·실시간 CC가 같이 쓴다 (2.0.29) */
  function seekTo(sec) {
    var v = getVideo();
    if (!v) return null;
    pausedForIdx = -1;
    pausedByExt = false;   // 우리가 재생했으니 '우리가 멈춤'은 끝난다 (2.0.38)
    hideDict();
    v.currentTime = Math.max(0, sec + 0.02);
    if (v.paused) v.play().catch(function () {});
    return v;
  }

  /** liveHistory에서 그 문장이 마지막으로 나온 자리 */
  function liveIndexFor(text) {
    for (var i = liveHistory.length - 1; i >= 0; i--) if (liveHistory[i].t === text) return i;
    return -1;
  }

  var btnPrev = mkBtn('이전', function () {
    var v = getVideo();
    if (!v) return;
    if (origCues.length) {
      var idx = Math.max(0, (lastIdx > 0 ? lastIdx - 1 : findCue(origCues, v.currentTime) - 1));
      if (idx < 0) idx = 0;
      seekTo(origCues[idx].s);
      return;
    }
    // 실시간 CC 모드 — 지나간 문장(liveHistory)으로 되돌아간다 (2.0.29)
    if (!liveHistory.length) return;
    var i = liveIndexFor(liveShown || liveText);
    if (i < 0) i = liveHistory.length;
    i = Math.max(0, i - 1);
    liveFuture = liveHistory.slice(i + 1).concat(liveFuture);   // 잘라 낸 뒤쪽 문장은 '다음'이 다시 쓴다 (2.0.39)
    liveHistory.length = i + 1;   // 되감은 뒤의 문장만 남긴다 (다시 쌓이면 순서가 엉킴)
    liveShown = '';
    seekTo(liveHistory[i].s);
  });
  /** 2.0.39 — 앞으로 한 문장: 큐 모드는 다음 큐, 실시간 CC는 '이전'으로 되감은 문장(liveFuture)을 한 칸,
   *  이미 최신이면 영상만 3초 앞으로 (안전하게 끝 근처에서 멈춘다). */
  var btnNext = mkBtn('다음', function () {
    var v = getVideo();
    if (!v) return;
    if (origCues.length) {
      var idx = lastIdx >= 0 ? lastIdx : findCue(origCues, v.currentTime);
      if (idx < 0) idx = 0;
      if (idx >= origCues.length - 1) return;   // 마지막 큐 — 그대로 둔다(끝을 넘어가지 않는다)
      var nextIdx = idx + 1;
      seekTo(origCues[nextIdx].s);
      return;
    }
    if (liveFuture.length) {   // 되감았던 문장을 다시 앞으로
      var nx = liveFuture.shift();
      if (!liveHistory.length || liveHistory[liveHistory.length - 1].t !== nx.t) liveHistory.push(nx);
      liveShown = '';
      seekTo(nx.s);
      return;
    }
    if (!liveHistory.length) return;
    var to = v.currentTime + 3;
    if (isFinite(v.duration) && v.duration > 0) to = Math.min(to, Math.max(0, v.duration - 0.3));
    seekTo(to);
  });
  var btnRep = mkBtn('다시', function () {
    var v = getVideo();
    if (!v) return;
    if (origCues.length) {
      var idx = lastIdx >= 0 ? lastIdx : findCue(origCues, v.currentTime);
      if (idx < 0) idx = 0;
      seekTo(origCues[idx].s);
      return;
    }
    if (!liveHistory.length) return;
    var k = liveIndexFor(liveShown || liveText);
    if (k < 0) k = liveHistory.length - 1;
    liveShown = '';   // 같은 문장이 다시 올리고 → 다시 그리기·한 문장씩이 다시 돈다
    seekTo(liveHistory[k].s);
  });
  var btnPause = mkBtn('한 문장씩', function (b) {
    autoPause = !autoPause;
    pausedForIdx = -1;
    b.className = autoPause ? 'on' : '';
  });
  var btnKo = mkBtn('한글', function (b) {
    showKo = !showKo;
    b.className = showKo ? 'on' : '';
    elKo.className = showKo ? 'ko' : 'ko hide';
    syncCc();
  });
  btnKo.className = 'on';
  /** 2.0.38 — 지금 자막 문장 발음 듣기 (앱의 구글 TTS → 기기 TTS) */
  var btnSay = mkBtn('🔊', function () { playLine(); });
  btnSay.title = '자막 문장 발음 듣기';
  btnSay.setAttribute('aria-label', '자막 문장 발음 듣기');
  var btnFold = mkBtn('접기', function () {
    collapsed = true;
    hideDict();
    applyClasses();
  });

  ctrls.appendChild(btnPrev);
  ctrls.appendChild(btnNext);   // 2.0.39 — 이전 · 다음 · 다시
  ctrls.appendChild(btnRep);
  ctrls.appendChild(btnPause);
  ctrls.appendChild(btnKo);
  ctrls.appendChild(btnSay);   // 2.0.38 — 이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기
  ctrls.appendChild(btnFold);
  topRow.appendChild(elTag);
  topRow.appendChild(ctrls);

  var lines = document.createElement('div');
  lines.className = 'lines';
  var elOrig = document.createElement('div');
  elOrig.className = 'orig';
  elOrig.textContent = '자막을 불러오는 중…';
  var elKo = document.createElement('div');
  elKo.className = 'ko';
  lines.appendChild(elOrig);
  lines.appendChild(elKo);

  card.appendChild(grab);
  card.appendChild(topRow);
  card.appendChild(lines);

  var mini = document.createElement('div');
  mini.className = 'mini';
  var miniTxt = document.createElement('span');   // innerHTML 금지 (유튜브 Trusted Types)
  miniTxt.textContent = '유튜브 이중 자막 · 펼치기';
  var miniArrow = document.createElement('b');
  miniArrow.textContent = '▴';
  mini.appendChild(miniTxt);
  mini.appendChild(miniArrow);
  mini.addEventListener('click', function () {
    collapsed = false;
    applyClasses();
  });

  // 단어 사전 카드 — 자막 카드 안(아래)에 붙어 카드가 위로 자란다
  var dict = document.createElement('div');
  dict.className = 'dict';
  var dh = document.createElement('div');
  dh.className = 'dh';
  var dTitle = document.createElement('div');
  var dw = document.createElement('span');
  dw.className = 'dw';
  var dp = document.createElement('span');
  dp.className = 'dp';
  var dSayAudio = '';
  var dSay = mkBtn('🔊', function () { playWord(dw.textContent, dSayAudio); });   // 2.0.29 발음 듣기
  dSay.className = 'say';
  dSay.title = '발음 듣기';
  dSay.setAttribute('aria-label', '발음 듣기');
  dTitle.appendChild(dw);
  dTitle.appendChild(dp);
  dTitle.appendChild(dSay);
  var dClose = mkBtn('닫기', function () { hideDict(); });
  dh.appendChild(dTitle);
  dh.appendChild(dClose);
  var dbody = document.createElement('div');   // 2.0.39 — 뜻이 많아도 카드가 화면을 덮지 않게 이 본문만 스크롤한다
  dbody.className = 'dbody';
  var dm = document.createElement('div');
  dm.className = 'dm';
  var deRow = document.createElement('div');
  deRow.className = 'de';
  deRow.style.display = 'none';
  deRow.style.alignItems = 'center';
  deRow.style.gap = '4px';
  var de = document.createElement('span');
  de.style.flex = '1 1 auto';
  de.style.whiteSpace = 'pre-wrap';   // 2.0.39 — 뜻이 여러 개면 줄바꿈\n 그대로 보인다(예문 들여쓰기도 유지)
  var dSayEn = mkBtn('🔊', function () { playText(de.textContent); });
  dSayEn.className = 'say';
  dSayEn.title = '영영 풀이 발음 듣기';
  dSayEn.setAttribute('aria-label', '영영 풀이 발음 듣기');
  deRow.appendChild(de);
  deRow.appendChild(dSayEn);
  var dk = document.createElement('div');   // 2.0.39 — 첫 영영 풀이의 한글 해석
  dk.className = 'dk hide';  var df = document.createElement('div');
  df.className = 'df';
  var dNaver = document.createElement('a');
  dNaver.className = 'pill';
  dNaver.textContent = '네이버 사전 ↗';
  dNaver.target = '_self';
  // 2.0.40 — ☆ 즐겨찾기(단어장 담기) · ⭐ 단어장(앱 화면)
  var dStar = mkBtn('☆ 즐겨찾기', function () { toggleVocab(); });
  dStar.className = 'pill star';
  dStar.title = '단어장에 담기';
  dStar.setAttribute('aria-label', '단어장에 담기');
  var dVocab = mkBtn('⭐ 단어장', function () {
    try {
      if (window.MyBrowser && typeof window.MyBrowser.vocabOpen === 'function') window.MyBrowser.vocabOpen();
    } catch (e) {}
  });
  dVocab.className = 'pill';
  dVocab.title = '단어장 열기';
  dVocab.setAttribute('aria-label', '단어장 열기');
  df.appendChild(dStar);
  df.appendChild(dVocab);
  df.appendChild(dNaver);
  dbody.appendChild(dm);
  dbody.appendChild(dk);     // 한글 뜻 바로 아래에 — 영영 풀이에 밀리지 않고 먼저 보이게
  dbody.appendChild(deRow);
  dict.appendChild(dh);
  dict.appendChild(dbody);
  dict.appendChild(df);
  card.appendChild(dict);

  root.appendChild(card);
  root.appendChild(mini);
  (document.body || document.documentElement).appendChild(host);

  /** 카드 제목 — 기본 상태(statusBase)와 곁들임(statusExtra, 예: '백업 번역')을 따로 기억한다 (2.0.29) */
  var statusBase = '자막';
  var statusExtra = '';
  function setStatus(txt, extra) {
    if (txt) {
      statusBase = txt;
      statusExtra = '';
    }
    if (extra !== undefined) statusExtra = extra;
    var t = statusBase === '자막' ? '' : ' · ' + statusBase;
    if (statusExtra) t += ' · ' + statusExtra;
    elTag.textContent = '이중 자막' + t;
  }

  // ------------------------------------------------------------------ 2-1. 하단 바 위 고정 ↔ 떠 있는 팝업

  // 페이지를 열 때 앱(ExtensionHub)이 심어 둔 시작값 — 첫 그리기부터 제자리에 있게
  var dockPx = typeof window.__mybExtDock === 'number'
    ? Math.max(0, Math.round(window.__mybExtDock))
    : 0;
  var popup = typeof window.__mybExtPopup === 'number' ? !!window.__mybExtPopup : false;
  if (dockPx) host.style.setProperty('--dock', dockPx + 'px');

  /** 지금 보이는 하단 툴바 높이(px) — 앱이 알려 준다. 0이면 화면 맨 아래에서 8px */
  function setDock(px) {
    var v = Math.max(0, Math.round(px || 0));
    if (v === dockPx) return;
    dockPx = v;
    host.style.setProperty('--dock', v + 'px');
  }
  window.__mybExtBottomPx = setDock;

  function applyClasses() {
    card.className = 'card' + (popup ? ' pop' : '') + (collapsed ? ' hide' : '');
    mini.className = collapsed ? 'mini show' : 'mini';
    syncCc();
  }

  /** 카드를 지금 자리(고정 위치)에 그대로 두고 떼어 낸다 — 켜는 순간 위치가 튀지 않게 */
  function detachDock() {
    var r = card.getBoundingClientRect();
    card.style.width = Math.round(r.width) + 'px';
    card.style.left = Math.round(r.left) + 'px';
    card.style.top = Math.round(r.top) + 'px';
    card.style.right = 'auto';
    card.style.bottom = 'auto';
    card.style.margin = '0';
  }

  /** 다시 하단 바 위 고정으로 — 인라인 위치를 모두 지우면 CSS가 잡는다 */
  function attachDock() {
    card.style.width = '';
    card.style.left = '';
    card.style.top = '';
    card.style.right = '';
    card.style.bottom = '';
    card.style.margin = '';
  }

  /** 화면에 실제로 그려지고 있는가 — 그 전에는 getBoundingClientRect가 0이라 자리를 못 잡는다 */
  function onScreen() {
    return host.style.display !== 'none' && card.offsetWidth > 0;
  }
  /** 숨은 채로 팝업이 켜져 있었으면, 처음 보이게 되는 순간 지금 자리에서 떼어 낸다 */
  var needDetach = false;

  /** 떠 있는 팝업으로 보기 ↔ 하단 바 위 고정 (앱의 스위치·자막 카드가 함께 부른다)
   *  순서가 중요하다: 손잡이(.grab)가 보이는 클래스를 **먼저** 붙여야 높이가 정해지고,
   *  그 뒤에 재면 카드의 아래 끝이 그대로라 켜는 순간 위로만 자란다(툴바 위에서 튀지 않는다). */
  function setPopup(on) {
    popup = !!on;
    applyClasses();
    if (popup) {
      if (onScreen()) detachDock();
      else needDetach = true;
    } else {
      needDetach = false;
      attachDock();
    }
  }
  window.__mybExtPopup_yt_lr = setPopup;

  function clampNo(n, lo, hi) {
    return Math.max(lo, Math.min(hi, n));
  }

  /** 카드가 화면 밖으로 나가지 않게 (폴드 펼치기·접기·회전에서도) */
  function place(x, y) {
    var w = card.offsetWidth || 0;
    var h = card.offsetHeight || 0;
    var vw = window.innerWidth || 360;
    var vh = window.innerHeight || 640;
    card.style.left = clampNo(x, 6, Math.max(6, vw - w - 6)) + 'px';
    card.style.top = clampNo(y, 6, Math.max(6, vh - h - 6)) + 'px';
  }

  var drag = null;
  grab.addEventListener('pointerdown', function (e) {
    if (!popup) return;
    var r = card.getBoundingClientRect();
    drag = { x: e.clientX, y: e.clientY, left: r.left, top: r.top };
    card.style.width = Math.round(r.width) + 'px';
    card.classList.add('drag');
    if (grab.setPointerCapture) {
      try { grab.setPointerCapture(e.pointerId); } catch (err) {}
    }
    e.preventDefault();
  });
  grab.addEventListener('pointermove', function (e) {
    if (!drag) return;
    place(drag.left + (e.clientX - drag.x), drag.top + (e.clientY - drag.y));
    e.preventDefault();
  });
  function endDrag() {
    drag = null;
    card.classList.remove('drag');
  }
  grab.addEventListener('pointerup', endDrag);
  grab.addEventListener('pointercancel', endDrag);

  window.addEventListener('resize', function () {
    if (!popup || !onScreen()) return;   // 폴드 펼치기·접기·회전 — 화면 밖으로 나가지 않게 폭·자리를 다시 잠근다
    var r = card.getBoundingClientRect();
    var w = Math.min(r.width, Math.max(120, (window.innerWidth || 360) - 12));
    card.style.width = Math.round(w) + 'px';
    place(r.left, r.top);
  });

  if (popup) needDetach = true;   // 페이지를 열 때부터 팝업이면 첫 표시에서 자리를 잡는다
  applyClasses();

  /** 2.0.40 — 전체화면을 드나들면 바로 다시 계산한다 (180ms tick을 기다리지 않게) */
  function onFsChange() {
    lastCc = '';
    syncCc();
  }
  document.addEventListener('fullscreenchange', onFsChange, true);
  document.addEventListener('webkitfullscreenchange', onFsChange, true);

  /**
   * 유튜브 기본 자막(CC)을 숨길지만 정한다 — 카드가 보이거나, 전체화면에서 앱의 자막 바가 떠 있을 때 (2.0.40).
   * 2.0.26: 페이지를 밀어 내던 `html{padding-top}`·`#header-bar{top}` 규칙은 없앴다(카드가 떠 있으므로).
   * 2.0.40: 전에는 `!document.fullscreenElement`일 때만 숨겨, 전체화면에서는 유튜브 자막이 우리 자막 뒤에
   *   **두 겹으로 겹쳐 보였다**(스크린샷). 이제 전체화면에서 앱의 네이티브 자막 바가 떠 있으면(fsSubOn) 그대로 숨긴다.
   *   `visibility:hidden` + `opacity:0`만 쓴다 — `display:none`을 주면 `.ytp-caption-segment`의 `textContent`가
   *   비어 실시간 CC 읽기(`readLiveCcDom`)가 죽는다.
   */
  var lastCc = '';
  // 기본 자막을 덮는 규칙 — 자막 창·조각·모바일 자막 렌더러·영상 트랙 자체(::-webkit-…)까지
  var CC_HIDE_CSS =
    '.ytp-caption-window-container,.caption-window,.caption-window-container,.caption-visual-line' +
    '{visibility:hidden!important;opacity:0!important;pointer-events:none!important;}' +
    '.ytp-caption-segment{visibility:hidden!important;opacity:0!important;}' +
    'ytm-closed-caption-renderer,.ytmClosedCaptionRendererHost,.ytmClosedCaptionRendererCaption' +
    '{visibility:hidden!important;opacity:0!important;}' +
    'video::-webkit-media-text-track-display{visibility:hidden!important;}';

  function syncCc() {
    var inFs = !!document.fullscreenElement;
    var haveCaption = origCues.length > 0 || !!lastDomText;
    var cardUp = host.style.display !== 'none' && !collapsed;
    var hideNativeCc = haveCaption && (cardUp || (inFs && fsSubOn));
    var key = hideNativeCc ? '1' : '0';
    if (key === lastCc) return;
    lastCc = key;
    layoutStyle.textContent = hideNativeCc ? CC_HIDE_CSS : '';
  }

  /** 앱이 알려 주는 '전체화면 자막 바가 떠 있나' — 켜고 끌 때마다 (ExtensionHub.Pure.fsSubJs) */
  window.__mybExtFsSub = function (on) {
    fsSubOn = !!on;
    lastCc = '';   // 전체화면을 드나들어도 숨김 스타일이 플리지 않게 다시 계산한다
    syncCc();
  };

  // ------------------------------------------------------------------ 3-0. 번역 엔진 — 429에 안 무너지게 (2.0.29)
  //   primary: translate.googleapis.com/translate_a/single (단어 품사별 뜻 dt=bd까지)
  //   백업 1: clients5.google.com/translate_a/t?client=dict-chrome-ex — 같은 구글인데 quota를 따로 세서 429가 나도 살아 있다(CORS *)
  //   백업 2: api.mymemory.translated.net/get — 다른 회사(번역 메모리). 구글 쪽이 다 막혔을 때 마지막
  //   셋 다 안 되면 빈 값으로 풀고, 다음 문장에서 다시 시도한다(쿨다운이 끝나면 primary부터).

  function nowMs() {
    return Date.now ? Date.now() : +new Date();
  }

  /** JSON 하나 받기 — 6초 넘으면 포기 (429·먹통에서 카드가 영영 '찾는 중'이 되지 않게) */
  function fetchJson(url, ms) {
    return new Promise(function (resolve, reject) {
      var done = false, ctl = null;
      try { if (window.AbortController) ctl = new AbortController(); } catch (e) {}
      var timer = setTimeout(function () {
        if (done) return;
        done = true;
        try { if (ctl) ctl.abort(); } catch (e) {}
        reject(new Error('timeout'));
      }, ms || 6000);
      function end(err, data) {
        if (done) return;
        done = true;
        clearTimeout(timer);
        if (err) reject(err); else resolve(data);
      }
      try {
        fetch(url, { credentials: 'omit', signal: ctl ? ctl.signal : undefined })
          .then(function (r) {
            if (!r || !r.ok) {
              var e = new Error('http ' + (r ? r.status : 0));
              e.status = r ? r.status : 0;
              throw e;
            }
            return r.json();
          })
          .then(function (d) { end(null, d); }, function (e) { end(e || new Error('fail')); });
      } catch (e) { end(e); }
    });
  }

  /** translate_a/single 응답 → { ko, senses } (senses = 품사별 뜻, dt=bd) */
  function readGtx(d) {
    var ko = '', senses = [];
    if (d && Array.isArray(d[0])) {
      for (var i = 0; i < d[0].length; i++) if (d[0][i] && d[0][i][0]) ko += d[0][i][0];
    }
    if (d && Array.isArray(d[1])) {
      // 2.0.39 — 품사별 뜻을 최대 3개까지 (사용자 요청: 단어 뜻 더 넣기)
      for (var j = 0; j < Math.min(3, d[1].length); j++) {
        var grp = d[1][j] || [];
        var pos = grp[0] ? String(grp[0]) : '';
        var raw = Array.isArray(grp[1]) ? grp[1] : [];
        var words = [];
        for (var k = 0; k < raw.length && words.length < 4; k++) {
          var one = typeof raw[k] === 'string' ? raw[k] : ((raw[k] && raw[k].word) || '');   // 엔진에 따라 글자/객체
          if (one) words.push(String(one));
        }
        var terms = words.join(', ');
        if (terms) senses.push((pos ? '[' + pos + '] ' : '') + terms);
      }
    }
    return { ko: ko, senses: senses, backup: false };
  }

  function gtxSingle(text, withSenses) {
    var url = 'https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ko&dt=t'
      + (withSenses ? '&dt=bd' : '') + '&q=' + encodeURIComponent(text);
    return fetchJson(url, 6000).then(readGtx);
  }

  /** 백업 1 — clients5 (크롬 사전 확장이 쓰는 문). translate.googleapis.com의 429와 따로 세어진다 */
  function altTranslate(text) {
    var url = 'https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=ko&q='
      + encodeURIComponent(text);
    return fetchJson(url, 6000).then(function (d) {
      var ko = '';
      if (Array.isArray(d) && Array.isArray(d[0])) ko = d[0][0] || '';
      if (!ko) throw new Error('empty');
      return { ko: ko, senses: [], backup: true };
    });
  }

  /** 백업 2 — MyMemory (번역 메모리라 단어는 잘 맞고 긴 문장은 어색할 수 있다) */
  function myMemoryTranslate(text) {
    var url = 'https://api.mymemory.translated.net/get?q=' + encodeURIComponent(text) + '&langpair=en%7Cko';
    return fetchJson(url, 7000).then(function (d) {
      var ko = d && d.responseData && d.responseData.translatedText ? String(d.responseData.translatedText) : '';
      if (!ko || ko.toUpperCase().indexOf('MYMEMORY WARNING') >= 0) throw new Error('empty');
      if (ko.toLowerCase() === String(text).toLowerCase()) throw new Error('same');
      return { ko: ko, senses: [], backup: true };
    });
  }

  /** 요청 줄 — 한 번에 하나씩, 사이에 TRANS_GAP_MS를 띄운다 (몰아 쏘면 또 429) */
  function queueTrans(run) {
    var p = (transQueue || Promise.resolve()).then(function () {
      var wait = Math.max(0, TRANS_GAP_MS - (nowMs() - lastTransAt));
      return new Promise(function (res) { setTimeout(res, wait); });
    }).then(function () {
      lastTransAt = nowMs();
      return run();
    });
    transQueue = p.then(function () { return null; }, function () { return null; });
    return p;
  }

  /** 순서대로 시도: primary(살아 있을 때만) → clients5 → MyMemory. 하나라도 되면 그 값을 쓴다 */
  function runTrans(text, withSenses) {
    var t = nowMs(), tries = [];
    if (t >= gtxDownUntil) {
      tries.push(function () {
        return gtxSingle(text, withSenses).catch(function (e) {
          if (!e || e.status === 429 || e.status === 403 || e.status === 0) gtxDownUntil = nowMs() + GTX_COOLDOWN_MS;
          throw e;
        });
      });
    }
    if (t >= altDownUntil) {
      tries.push(function () {
        return altTranslate(text).catch(function (e) {
          if (!e || !e.status || e.status === 404 || e.status === 429) altDownUntil = nowMs() + ALT_COOLDOWN_MS;
          throw e;
        });
      });
    }
    if (t >= myMemDownUntil) {
      tries.push(function () {
        return myMemoryTranslate(text).catch(function (e) {
          if (!e || !e.status || e.status === 429) myMemDownUntil = nowMs() + MYMEM_COOLDOWN_MS;
          throw e;
        });
      });
    }
    if (!tries.length) return Promise.reject(new Error('all down'));
    var i = 0;
    function next() {
      var idx = i++;
      return tries[idx]().then(function (res) {
        if (res && res.ko) return res;
        if (i < tries.length) return next();
        throw new Error('empty');
      }, function (e) {
        if (i < tries.length) return next();
        throw e;
      });
    }
    return next();
  }

  /** 문장·단어 번역 한 입구 (캐시 먼저) — 실패하면 빈 값으로 풀린다(카드가 멈추지 않게) */
  function translateText(text, withSenses) {
    var src = (text || '').trim();
    if (!src) return Promise.resolve(null);
    var key = (withSenses ? 'w:' : 's:') + src;
    if (transCache[key]) return Promise.resolve(transCache[key]);
    return queueTrans(function () { return runTrans(src, withSenses); }).then(function (res) {
      transCache[key] = res;
      return res;
    });
  }

  // ------------------------------------------------------------------ 3. 단어 클릭 사전 & 실시간 번역 백업
  function hideDict() {
    dictWanted = false;   // 닫은 뒤 늦게 온 사전 결과는 다시 열지 않는다 (2.0.38)
    dict.className = 'dict';
    var sels = elOrig.querySelectorAll('.w.sel');
    for (var i = 0; i < sels.length; i++) sels[i].classList.remove('sel');
  }

  // ------------------------------------------------------------------ 3-2. 단어장 · 즐겨찾기(단어 색칠) (2.0.40)
  //   원본은 앱의 별도 저장소(`YtVocabStore` → SharedPreferences "myb_ext_vocab", 브라우저 설정과 무관)이고,
  //   페이지는 앱이 준 key 목록만 들고 자막 문장의 단어를 금빛으로 색칠한다.

  /** 앱이 준 키 목록(JSON 배열)으로 색칠 목록을 갈아 끼우고 지금 문장을 다시 그린다 */
  function vocabApply(json) {
    var next = {};
    try {
      var arr = JSON.parse(json || '[]');
      for (var i = 0; i < arr.length; i++) {
        var k = String(arr[i] || '').toLowerCase();
        if (k) next[k] = 1;
      }
    } catch (e) {}
    vocab = next;
    rerenderLine();
    paintStar(isSavedWord(dw.textContent));
  }
  window.__mybExtVocabSync = vocabApply;

  /** 앱에서 다시 읽어 온다 (페이지를 열 때·단어장을 고친 뒤) */
  function refreshVocab() {
    try {
      if (window.MyBrowser && typeof window.MyBrowser.vocabKeys === 'function') {
        vocabApply(window.MyBrowser.vocabKeys());
      }
    } catch (e) {}
  }

  /** 이 단어가 단어장에 있나 (문장부호를 뗀 소문자로) */
  function isSavedWord(w) {
    var k = cleanWord(w).toLowerCase();
    return !!k && !!vocab[k];
  }
  /** 전체화면 사전 박스(Java)가 ☆/★ 을 그릴 때 물어 본다 */
  window.__mybExtVocabHas = function (w) { return isSavedWord(w) ? 1 : 0; };

  /** 지금 자막 문장을 같은 글로 다시 그린다 — 색칠만 바뀐다 */
  function rerenderLine() {
    var t = elOrig.textContent || '';
    if (!t || isGuideLine(t)) return;
    renderOrigWords(t);
  }

  /** 사전 카드의 ☆/★ 표시 */
  function paintStar(on) {
    dStar.textContent = on ? '★ 저장됨' : '☆ 즐겨찾기';
    dStar.className = 'pill star' + (on ? ' on' : '');
    dStar.title = on ? '단어장에서 빼기' : '단어장에 담기';
    dStar.setAttribute('aria-label', dStar.title);
  }

  /** 지금 사전 단어를 단어장에 담기 ↔ 빼기 — 앱이 저장하고 새 상태("1"/"0")를 돌려준다 */
  function toggleVocab() {
    var word = (dw.textContent || '').trim();
    if (!word) return;
    var w = cleanWord(word);
    if (!w) return;
    var r = dictCache[word.toLowerCase()] || {};
    var saved = false;
    try {
      if (window.MyBrowser && typeof window.MyBrowser.vocabToggle === 'function') {
        saved = window.MyBrowser.vocabToggle(word, r.phonetic || dp.textContent || '',
          r.ko || dm.textContent || '', r.enKo || '', r.en || de.textContent || '') === '1';
      }
    } catch (e) {}
    if (saved) vocab[w.toLowerCase()] = 1;
    else delete vocab[w.toLowerCase()];
    paintStar(saved);
    rerenderLine();
    lastBridgeSub = '';   // 전체화면 오버레이도 다시 칠하게 한 번 더 알린다
    pushNativeSub();
  }

  function cleanWord(raw) {
    return (raw || '').replace(/^[^A-Za-z가-힣0-9']+|[^A-Za-z가-힣0-9']+$/g, '');
  }

  function renderOrigWords(sentence) {
    elOrig.textContent = '';
    var parts = (sentence || '').split(/(\s+)/);
    for (var i = 0; i < parts.length; i++) {
      var p = parts[i];
      if (!p) continue;
      if (/^\s+$/.test(p)) {
        elOrig.appendChild(document.createTextNode(p));
        continue;
      }
      var sp = document.createElement('span');
      sp.className = isSavedWord(p) ? 'w sv' : 'w';   // 2.0.40 — 단어장에 담은 단어는 금빛
      sp.textContent = p;
      (function (token, el) {
        el.addEventListener('click', function (e) {
          e.stopPropagation();
          var w = cleanWord(token);
          if (!w) return;
          pauseForRead();   // 우리가 멈춘 것이면 카드 바깥 한 번 톡으로 다시 재생된다 (2.0.38)
          hideDict();
          el.classList.add('sel');
          lookupWord(w);
        });
      })(p, sp);
      elOrig.appendChild(sp);
    }
    syncCc();
  }

  var lastBridgeSub = '';
  function pushNativeSub() {
    try {
      if (!window.MyBrowser || typeof window.MyBrowser.ytSub !== 'function') return;
      var o = (elOrig.textContent || '').trim();
      var k = showKo ? (elKo.textContent || '').trim() : '';
      var sig = o + '\u0001' + k + '\u0001' + (autoPause ? '1' : '0') + '\u0001' + (showKo ? '1' : '0');
      if (sig === lastBridgeSub) return;
      lastBridgeSub = sig;
      window.MyBrowser.ytSub(o, k, !!autoPause, !!showKo);
    } catch (e) {}
  }

  /** 한글 뜻 줄 목록 — senses가 여러 개 오면 최대 4개 (2.0.39) */
  function koSenseList(r) {
    if (r && Array.isArray(r.koList) && r.koList.length) return r.koList.slice(0, 4);
    if (r && r.ko) return String(r.ko).split('\n');
    return [];
  }

  /** 영영 풀이 — 최대 3개 뜻(품사 + 풀이 + 예문). `de`(textContent, pre-line)와 전체화면 사전이 같이 쓴다 (2.0.39) */
  function enMeaningText(list) {
    var out = [];
    for (var i = 0; i < list.length; i++) {
      var m = list[i] || {};
      var head = (list.length > 1 ? (i + 1) + '. ' : '') + (m.pos ? '[' + m.pos + '] ' : '') + (m.def || '');
      if (head) out.push(head);
      if (m.ex) out.push('   예: ' + m.ex);
    }
    return out.join('\n');
  }

  function showDictResult(word, r) {
    var sameWord = dw.textContent === word;   // 같은 단어의 2단계(한글 해석) 갱신이면 스크롤 자리를 지킨다
    dw.textContent = word;
    paintStar(isSavedWord(word));   // 2.0.40 — 담긴 단어면 ★ 저장됨
    dp.textContent = r.phonetic || '';
    // 2.0.39 — 한글 뜻은 여러 개면 한 줄에 하나씩 (최대 4개)
    while (dm.firstChild) dm.removeChild(dm.firstChild);
    var ks = koSenseList(r);
    if (!ks.length) ks = ['뜻을 찾지 못했어요'];
    for (var i = 0; i < ks.length; i++) {
      if (i) dm.appendChild(document.createTextNode('\n'));
      var line = document.createElement('div');
      line.className = 'dml';
      line.textContent = ks[i];
      dm.appendChild(line);
    }
    de.textContent = r.en || '';
    deRow.style.display = r.en ? 'flex' : 'none';
    dk.textContent = r.enKo ? '영영 뜻 해석: ' + r.enKo : '';
    dk.className = r.enKo ? 'dk' : 'dk hide';
    if (!sameWord) dbody.scrollTop = 0;   // 새 단어는 늘 처음부터 보인다
    dNaver.href = 'https://en.dict.naver.com/#/search?query=' + encodeURIComponent(word);
    dSayAudio = r.audio || '';
    dSay.style.display = /^[A-Za-z][A-Za-z'-]*$/.test(cleanWord(word)) ? '' : 'none';
    dict.className = 'dict show';
    try {
      if (window.MyBrowser && typeof window.MyBrowser.ytDict === 'function') {
        window.MyBrowser.ytDict(word || '', r.phonetic || '', ks.join('\n'), r.en || '');
      }
    } catch (e) {}
  }

  /** 오디오 URL 재생 — 실패·차단(CSP/429) 시 onFail 콜백을 한 번만 부른다 */
  function playAudioUrl(url, onFail) {
    var failed = false;
    function fail() {
      if (failed) return;
      failed = true;
      if (onFail) onFail();
    }
    try {
      if (pronAudio) { try { pronAudio.pause(); } catch (e) {} }
      pronAudio = new Audio(url);
      if (pronAudio && typeof pronAudio.addEventListener === 'function') {
        pronAudio.addEventListener('error', fail, { once: true });
      }
      var p = pronAudio.play();
      if (p && p.catch) p.catch(fail);
    } catch (e) {
      fail();
    }
  }

  /** 구글 번역 TTS(mp3) 시도 → 막히거나 실패하면 자동으로 기기 TTS(0.9배속)로 폴백 */
  function playGoogleTts(text, onFail) {
    var q = (text || '').replace(/\s+/g, ' ').trim().slice(0, 180);
    if (!q) { if (onFail) onFail(); return; }
    // 2.0.37 — 웹뷰의 <audio> 요청에는 `Referer: https://m.youtube.com/`가 붙는데, 구글 translate_tts는 그 Referer를
    //   404로 거절한다(Referer 없이 부르면 200). 그래서 앱이 있으면 웹뷰 <audio>를 거치지 않고
    //   앱(ExtensionHub.speak — Referer 없이 받아 MediaPlayer로 재생, 실패하면 기기 TTS 0.9배속)에 맡긴다.
    //   앱 브리지가 없는 웹 테스트 환경에서는 예전처럼 <audio>로 직접 시도한다.
    if (window.MyBrowser && typeof window.MyBrowser.speak === 'function') { speakWord(q); return; }
    var gUrl = 'https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=en&q=' + encodeURIComponent(q);
    playAudioUrl(gUrl, onFail);
  }

  /** 영영 풀이·문장 발음: 구글 번역 TTS → 기기 TTS(0.9배속) → speechSynthesis */
  function playText(text) {
    var t = (text || '').replace(/\s+/g, ' ').trim();
    if (!t) return;
    playGoogleTts(t, function () { speakWord(t); });
  }

  // ------------------------------------------------------------------ 3-1. 자막 문장 🔊 · 한 번 톡으로 재생 (2.0.38)
  //   읽어 주려고 **우리가** 멈춘 영상만 '우리가 멈춤(pausedByExt)'으로 세운다 — 사용자가 멈춰 둔 영상은 건드리지 않는다.
  //   카드에 있는 안내 문구는 자막이 아니므로 읽지 않는다.
  var GUIDE_LINES = [
    '자막을 불러오는 중…',
    '자막 데이터를 불러오고 있어요…',
    '영상의 CC 버튼을 켜면 자막이 바로 연동돼요',
    '이 영상에는 자막(CC)이 없어요',
    '재생하면 단어를 눌러 뜻을 볼 수 있어요'
  ];

  function isGuideLine(t) {
    for (var i = 0; i < GUIDE_LINES.length; i++) if (t === GUIDE_LINES[i]) return true;
    return false;
  }

  /** 지금 카드에 있는 원어 자막 한 문장 (안내 문구면 '') */
  function currentLine() {
    var t = (elOrig.textContent || '').replace(/\s+/g, ' ').trim();
    return isGuideLine(t) ? '' : t;
  }

  /** 읽어 주려고 멈춘다 — 이미 멈춰 있던 영상이면 `pausedByExt`를 세우지 않는다 (2.0.38) */
  function pauseForRead() {
    var v = getVideo();
    if (v && !v.paused) {
      v.pause();
      pausedByExt = true;
    }
    return v;
  }

  /** 지금 자막 문장을 읽어 준다 — 앱의 구글 TTS(MyBrowser.speak → fetchGtts) → 기기 TTS (2.0.38) */
  function playLine() {
    var t = currentLine();
    if (!t) return false;   // 안내 문구·빈 줄은 읽지 않는다
    pauseForRead();
    playText(t);
    return true;
  }

  /** 전체화면 네이티브 사전 박스(fsDictBox)도 함께 닫는다 (2.0.38) */
  function closeFsDict() {
    try {
      if (window.MyBrowser && typeof window.MyBrowser.ytDictClose === 'function') window.MyBrowser.ytDictClose();
    } catch (e) {}
  }

  /** 🔊 — 사전 mp3 → 구글 번역 TTS → 기기 TTS(0.9배속) → 웹 speechSynthesis */
  function playWord(word, url) {
    var w = cleanWord(word || '');
    if (!w) return;
    if (url) {
      playAudioUrl(url, function () { playGoogleTts(w, function () { speakWord(w); }); });
      return;
    }
    playGoogleTts(w, function () { speakWord(w); });
  }

  /** 앱(안드로이드 TTS)이 있으면 그쪽이 가장 확실하다 — 웹뷰의 speechSynthesis는 기기에 따라 없다 */
  function speakWord(w) {
    try {
      if (window.MyBrowser && typeof window.MyBrowser.speak === 'function') {
        window.MyBrowser.speak(w);
        return;
      }
    } catch (e) {}
    try {
      if (window.speechSynthesis && window.SpeechSynthesisUtterance) {
        window.speechSynthesis.cancel();
        var u = new SpeechSynthesisUtterance(w);
        u.lang = 'en-US';
        u.rate = 0.9;
        window.speechSynthesis.speak(u);
      }
    } catch (e) {}
  }

  /** 사전 한 장 — 한글(번역 엔진: 캐시·429 백업) + 발음기호·영어 뜻 3개·예문·발음 mp3(dictionaryapi.dev)
   *  2.0.39 — 영영 풀이를 최대 3개(품사·예문 포함) 보여 주고, 첫 풀이에 한글 해석 1줄을 붙인다(단어당 1회 번역). */
  function lookupWord(word) {
    var key = word.toLowerCase();
    dictWanted = true;   // 이 단어의 결과는 보여 준다 (2.0.38)
    if (dictCache[key]) {
      showDictResult(word, dictCache[key]);
      return;
    }
    showDictResult(word, { ko: '사전 찾는 중…', en: '', phonetic: '', audio: '' });
    var isEn = /^[A-Za-z][A-Za-z'-]*$/.test(word);
    var pKo = translateText(word, true).then(function (res) {
      var list = ((res && res.senses) || []).slice(0, 4);   // 2.0.39 — 한글 뜻 최대 4개
      if (!list.length && res && res.ko) list.push(res.ko);
      return list;
    }).catch(function () { return []; });

    var pEn = isEn
      ? fetchJson('https://api.dictionaryapi.dev/api/v2/entries/en/' + encodeURIComponent(key), 6000)
          .then(function (arr) {
            if (!Array.isArray(arr) || !arr[0]) return { phonetic: '', en: '', audio: '', meanings: [] };
            var item = arr[0];
            var ph = item.phonetic || '';
            var audio = '';
            if (Array.isArray(item.phonetics)) {
              var any = '';
              for (var i = 0; i < item.phonetics.length; i++) {
                var it = item.phonetics[i] || {};
                if (!ph && it.text) ph = it.text;
                if (!it.audio) continue;
                if (/\.mp3(\?|$)/i.test(it.audio)) { audio = it.audio; break; }   // mp3를 먼저 (2.0.29)
                if (!any) any = it.audio;
              }
              if (!audio) audio = any;
            }
            // 2.0.39 — 뜻을 최대 3개까지 (품사는 그 뜻에서 처음 나올 때만 적는다)
            var meanings = [];
            if (Array.isArray(item.meanings)) {
              for (var mi = 0; mi < item.meanings.length && meanings.length < 3; mi++) {
                var mg = item.meanings[mi] || {};
                var pos = String(mg.partOfSpeech || '').trim();
                var dfs = Array.isArray(mg.definitions) ? mg.definitions : [];
                for (var di = 0; di < Math.min(2, dfs.length) && meanings.length < 3; di++) {
                  var d0 = dfs[di] || {};
                  var one = String(d0.definition || '').trim();
                  if (!one) continue;
                  meanings.push({ pos: di === 0 ? pos : '', def: one, ex: String(d0.example || '').trim() });
                }
              }
            }
            var def = enMeaningText(meanings);
            var got = { phonetic: ph, en: def, audio: audio, meanings: meanings };
            return got;
          }).catch(function () { return { phonetic: '', en: '', audio: '', meanings: [] }; })
      : Promise.resolve({ phonetic: '', en: '', audio: '', meanings: [] });

    Promise.all([pKo, pEn]).then(function (res) {
      var koList = res[0] || [];
      var meanings = (res[1] && res[1].meanings) || [];
      var out = { ko: koList.join('\n'), koList: koList, phonetic: res[1].phonetic || '',
                  en: res[1].en || '', enKo: '', meanings: meanings, audio: res[1].audio || '' };
      dictCache[key] = out;
      if (dictWanted && dw.textContent === word) showDictResult(word, out);
      // 첫 영영 풀이의 한글 해석 1줄 — 한 번만 부르고 캐시에 남긴다 (429 부담을 늘리지 않게) (2.0.39)
      if (meanings.length && meanings[0].def) {
        translateText(meanings[0].def, false).then(function (tr) {
          if (!tr || !tr.ko) return;
          out.enKo = tr.ko;
          if (dictWanted && dw.textContent === word) showDictResult(word, out);
        }, function () {});
      }
    });
  }

  /** 자막 한 줄 번역 — 캐시·진행 중이면 다시 부르지 않고, 429는 엔진이 백업으로 넘긴다 (2.0.29) */
  function translateLine(text, applyNow) {
    if (!text || /[가-힣]/.test(text)) return;
    if (lineCache[text]) {
      if (applyNow) { elKo.textContent = lineCache[text]; syncCc(); }
      return;
    }
    if (linePending[text]) return;
    linePending[text] = 1;
    translateText(text, false).then(function (res) {
      delete linePending[text];
      if (!res || !res.ko) return;
      lineCache[text] = res.ko;
      if (applyNow && (elOrig.textContent || '').trim() === text.trim()) {
        elKo.textContent = res.ko;
        syncCc();
      }
      if (res.backup) setStatus(null, '백업 번역');
    }, function () {
      delete linePending[text];
    });
  }

  // ------------------------------------------------------------------ 4. 4중 자막 로딩 (플레이어 API + 서명 후킹 + 직접 요청 + 실시간 CC DOM)
  function getVideo() {
    var vs = document.querySelectorAll('video');
    for (var i = 0; i < vs.length; i++) {
      if (vs[i].readyState > 0 || vs[i].duration > 0) return vs[i];
    }
    return vs[0] || null;
  }

  function getPlayer() {
    return document.getElementById('movie_player') || document.querySelector('.html5-video-player');
  }

  function videoIdFromUrl() {
    try {
      var u = new URL(location.href);
      if (u.pathname === '/watch') return u.searchParams.get('v') || '';
      var m = u.pathname.match(/^\/shorts\/([A-Za-z0-9_-]+)/);
      return m ? m[1] : '';
    } catch (e) {
      return '';
    }
  }

  function findCue(list, sec) {
    var lo = 0, hi = list.length - 1, ans = -1;
    while (lo <= hi) {
      var mid = (lo + hi) >> 1;
      if (list[mid].s <= sec) { ans = mid; lo = mid + 1; }
      else hi = mid - 1;
    }
    if (ans >= 0 && sec <= list[ans].e + 0.35) return ans;
    return -1;
  }

  function pickTrack(tracks) {
    if (!tracks || !tracks.length) return null;
    for (var i = 0; i < tracks.length; i++) {
      var lc = (tracks[i].languageCode || '').toLowerCase();
      if (lc && lc.indexOf('ko') !== 0 && tracks[i].kind !== 'asr') return tracks[i];
    }
    for (var j = 0; j < tracks.length; j++) {
      var lc2 = (tracks[j].languageCode || '').toLowerCase();
      if (lc2 && lc2.indexOf('ko') !== 0) return tracks[j];
    }
    return tracks[0];
  }

  function getTracksFromPlayer(vid) {
    try {
      var mp = getPlayer();
      if (mp && typeof mp.getPlayerResponse === 'function') {
        var pr = mp.getPlayerResponse();
        if (pr && pr.videoDetails && pr.videoDetails.videoId === vid
            && pr.captions && pr.captions.playerCaptionsTracklistRenderer) {
          var t = pr.captions.playerCaptionsTracklistRenderer.captionTracks;
          if (t && t.length) return t;
        }
      }
    } catch (e) {}
    try {
      var ipr = window.ytInitialPlayerResponse;
      if (ipr && ipr.videoDetails && ipr.videoDetails.videoId === vid
          && ipr.captions && ipr.captions.playerCaptionsTracklistRenderer) {
        var t2 = ipr.captions.playerCaptionsTracklistRenderer.captionTracks;
        if (t2 && t2.length) return t2;
      }
    } catch (e) {}
    return null;
  }

  function triggerPlayerCaptions() {
    try {
      var mp = getPlayer();
      if (!mp) return;
      if (typeof mp.loadModule === 'function') mp.loadModule('captions');
      if (typeof mp.getOption === 'function' && typeof mp.setOption === 'function') {
        var list = mp.getOption('captions', 'tracklist');
        if (Array.isArray(list) && list.length) {
          var chosen = pickTrack(list) || list[0];
          mp.setOption('captions', 'track', chosen);
        }
      }
    } catch (e) {}
  }

  function extractTracksFromHtml(html) {
    var m = html.match(/"captionTracks"\s*:\s*(\[[\s\S]*?\])\s*,\s*"/);
    if (!m) return null;
    try { return JSON.parse(m[1]); } catch (e) { return null; }
  }

  function fetchTrackAnyFormat(baseUrl, tlang) {
    function buildUrl(fmt) {
      var u = new URL(baseUrl, location.origin);
      if (fmt) u.searchParams.set('fmt', fmt);
      else u.searchParams.delete('fmt');
      if (tlang) u.searchParams.set('tlang', tlang);
      else u.searchParams.delete('tlang');
      return u.href;
    }
    return fetch(buildUrl('json3'), { credentials: 'include' })
      .then(function (r) { return r.text(); })
      .then(function (txt) {
        var c = parseAnyPayload(txt);
        if (c.length) return c;
        return fetch(buildUrl(''), { credentials: 'include' })
          .then(function (r2) { return r2.text(); })
          .then(parseAnyPayload);
      }).catch(function () { return []; });
  }

  function findSignedUrlFromPerformance(vid) {
    try {
      if (!window.performance || !performance.getEntriesByType) return '';
      var entries = performance.getEntriesByType('resource');
      for (var i = entries.length - 1; i >= 0; i--) {
        var name = entries[i] && entries[i].name ? entries[i].name : '';
        if (name.indexOf('/api/timedtext') >= 0 && name.indexOf('v=' + vid) >= 0) {
          return name;
        }
      }
    } catch (e) {}
    return '';
  }

  function loadTracksFor(vid) {
    if (loading || !vid) return;
    loading = true;
    origCues = [];
    koCues = [];
    lastIdx = -1;
    lastDomText = '';
    liveHistory.length = 0;   // 영상이 바뀌면 지나간 실시간 문장도 새로 (2.0.29)
    liveFuture.length = 0;    // 2.0.39 — '다음'이 되돌아갈 목록도
    liveText = '';
    liveShown = '';
    pausedForIdx = -1;
    pausedByExt = false;   // 영상이 바뀌면 '우리가 멈춤'도 새로 (2.0.38)
    hideDict();
    setStatus('자막 불러오는 중');
    elOrig.textContent = '자막 데이터를 불러오고 있어요…';
    elKo.textContent = '';
    syncCc();

    // 이미 플레이어 통신에서 가로채 둔 자막이 있으면 즉시 사용
    if (capturedCues[vid] && capturedCues[vid].orig.length) {
      origCues = capturedCues[vid].orig;
      koCues = capturedCues[vid].ko || [];
      setStatus('자막');
      elOrig.textContent = '재생하면 단어를 눌러 뜻을 볼 수 있어요';
      loading = false;
      syncCc();
      return;
    }

    // 랭귀지 리액터처럼 플레이어 자막 모듈을 미리 깨워 서명된 timedtext 로딩 유도
    triggerPlayerCaptions();
    setTimeout(function () { if (vid === curVid && !origCues.length) triggerPlayerCaptions(); }, 900);

    var tracks = getTracksFromPlayer(vid);
    var p = tracks ? Promise.resolve(tracks)
      : fetch(location.href, { credentials: 'include' })
          .then(function (r) { return r.text(); })
          .then(extractTracksFromHtml)
          .catch(function () { return null; });

    p.then(function (list) {
      if (vid !== curVid) return;
      if (origCues.length) return; // 이미 훅으로 수신 완료
      var tr = pickTrack(list);
      if (!tr || !tr.baseUrl) {
        setStatus('자막 없음');
        elOrig.textContent = '이 영상에는 자막(CC)이 없어요';
        elKo.textContent = '';
        syncCc();
        return;
      }
      var isKo = (tr.languageCode || '').toLowerCase().indexOf('ko') === 0;
      var signed = signedUrls[vid] || findSignedUrlFromPerformance(vid) || tr.baseUrl;
      return Promise.all([
        fetchTrackAnyFormat(signed, ''),
        isKo ? Promise.resolve([]) : fetchTrackAnyFormat(signed, 'ko')
      ]).then(function (res) {
        if (vid !== curVid) return;
        if (!origCues.length && res[0].length) origCues = res[0];
        if (!koCues.length && res[1].length) koCues = res[1];
        if (origCues.length) {
          setStatus('자막');
          elOrig.textContent = '재생하면 단어를 눌러 뜻을 볼 수 있어요';
          elKo.textContent = '';
        } else {
          // PoToken 등으로 직접 요청이 비어 있으면 플레이어 CC 연동 대기 (실시간 DOM + 훅 자동 수신)
          setStatus('CC 대기');
          elOrig.textContent = '영상의 CC 버튼을 켜면 자막이 바로 연동돼요';
          elKo.textContent = '';
        }
        syncCc();
      });
    }).catch(function () {
      if (vid === curVid && !origCues.length) {
        setStatus('CC 대기');
        elOrig.textContent = '영상의 CC 버튼을 켜면 자막이 바로 연동돼요';
        syncCc();
      }
    }).finally(function () {
      loading = false;
    });
  }

  function readLiveCcDom() {
    var segs = document.querySelectorAll('.ytp-caption-segment');
    if (!segs || !segs.length) return '';
    var parts = [];
    for (var i = 0; i < segs.length; i++) {
      var t = (segs[i].textContent || '').replace(/\s+/g, ' ').trim();
      if (t) parts.push(t);
    }
    return parts.join(' ').trim();
  }

  /** 실시간 CC에서 한 문장을 카드에 올린다 — 지나간 문장은 liveHistory에 남겨 이전·다시가 되돌아간다 (2.0.29) */
  function commitLive(text, atSec) {
    if (!text || text === liveShown) return;
    liveShown = text;
    lastDomText = text;   // syncCc가 유튜브 기본 자막을 가린다
    setStatus('실시간 CC');
    hideDict();
    renderOrigWords(text);
    if (!liveHistory.length || liveHistory[liveHistory.length - 1].t !== text) {
      // 2.0.39 — '이전'으로 되감았던 문장을 다시 들으면 '다음' 목록에서 하나 줄인다
      if (liveFuture.length && liveFuture[0].t === text) liveFuture.shift();
      liveHistory.push({ t: text, s: Math.max(0, atSec || 0) });
      if (liveHistory.length > 80) liveHistory.shift();
    }
    if (showKo) {
      elKo.textContent = lineCache[text] || '';
      translateLine(text, true);
    }
    syncCc();
    var v = getVideo();
    if (autoPause && v && !v.paused) {   // 한 문장씩 — 실시간 CC에서도 문장 끝에서 멈춘다
      pausedForIdx = -1;
      v.pause();
    }
  }

  function tick() {
    var vid = videoIdFromUrl();
    if (!vid) {
      host.style.display = 'none';
      curVid = '';
      syncCc();
      return;
    }
    var inFs = !!document.fullscreenElement;
    host.style.display = inFs ? 'none' : 'block';
    if (!inFs && needDetach) {
      needDetach = false;
      detachDock();
    }
    if (vid !== curVid) {
      curVid = vid;
      loadTracksFor(vid);
      return;
    }
    syncCc();
    var v = getVideo();
    if (!v) return;

    // 1순위: 미리 받아 둔 전체 타임라인 자막
    if (origCues.length) {
      var sec = v.currentTime;
      var idx = findCue(origCues, sec);
      if (autoPause && lastIdx >= 0 && lastIdx !== pausedForIdx && !v.paused && sec >= origCues[lastIdx].e - 0.08) {
        pausedForIdx = lastIdx;
        v.pause();
      }
      if (idx !== lastIdx && idx >= 0) {
        lastIdx = idx;
        hideDict();
        var origText = origCues[idx].t;
        renderOrigWords(origText);
        if (koCues.length) {
          var kIdx = findCue(koCues, sec);
          elKo.textContent = kIdx >= 0 ? koCues[kIdx].t : '';
        } else if (showKo) {
          elKo.textContent = lineCache[origText] || '';
          translateLine(origText, true);   // 미리 번역(idx+1·idx+2)는 없앴다 — 429의 큰 몫이었다 (2.0.29)
        }
        syncCc();
      }
      pushNativeSub();
      return;
    }

    // 2순위: 실시간 CC DOM — 문장이 LIVE_HOLD_MS 넘게 그대로이거나 끝맺음 기호일 때만 번역한다 (2.0.29, 429 방지)
    var live = readLiveCcDom();
    if (!live) {
      liveText = '';
      liveShown = '';   // 자막 띠가 잠깐 비면 같은 문장도 다시 올릴 수 있게
      return;
    }
    if (live !== liveText) {
      liveText = live;
      liveSeenAt = nowMs();
      liveStartSec = v.currentTime;
    }
    if (live !== liveShown) {
      var held = nowMs() - liveSeenAt >= LIVE_HOLD_MS;
      if (held || SENT_END.test(live.trim())) commitLive(live, liveStartSec);
    }
    pushNativeSub();
  }

  window.__mybExtCmd_yt_lr = function (cmd, arg) {
    if (cmd === 'prev') { btnPrev.click(); pushNativeSub(); }
    else if (cmd === 'next') { btnNext.click(); pushNativeSub(); }   // 2.0.39 — 전체화면 `다음`
    else if (cmd === 'rep') { btnRep.click(); pushNativeSub(); }
    else if (cmd === 'pause') { btnPause.click(); pushNativeSub(); }
    else if (cmd === 'ko') { btnKo.click(); pushNativeSub(); }
    else if (cmd === 'lookup' && arg) {
      var w = cleanWord(arg);
      if (!w) return;
      pauseForRead();   // 전체화면 단어 터치도 '우리가 멈춤' (2.0.38)
      lookupWord(w);
    }
    else if (cmd === 'playLine') {
      playLine();       // 2.0.38 — 전체화면 오버레이의 🔊 문장
      pushNativeSub();
    }
    else if (cmd === 'play') {
      playWord(arg || dw.textContent, dSayAudio);
    } else if (cmd === 'playEn') {
      playText(arg || de.textContent);
    } else if (cmd === 'vocabToggle') {
      toggleVocab();   // 2.0.40 — 전체화면 사전 박스의 ☆ 저장
    } else if (cmd === 'vocabOpen') {
      try {
        if (window.MyBrowser && typeof window.MyBrowser.vocabOpen === 'function') window.MyBrowser.vocabOpen();
      } catch (e) {}
    }
  };

  // ------------------------------------------------------------------ 5. 카드 바깥 '한 번 톡' = 우리가 멈춘 영상 바로 재생 (2.0.38)
  //   단어를 누르거나 문장 🔊를 누르면 읽어 주려고 영상을 멈춘다. 유튜브 기본 플레이어는 그 뒤 ▶를 한 번 더
  //   눌러야 재생되므로, **자막·사전 카드 바깥을 짧게 한 번 톡**(이동 12px 미만 — 스크롤·끌기는 아님) 치면
  //   곧바로 재생하고 열려 있던 사전 카드도 닫는다. 우리가 멈추지 않은 영상은 손대지 않는다.
  function insideUi(e) {
    var path = e && e.composedPath ? e.composedPath() : [];
    for (var i = 0; i < path.length; i++) {
      if (path[i] === host || path[i] === card || path[i] === mini) return true;   // shadow DOM 안(카드·접기 알약)
    }
    var t = e && e.target;   // composedPath가 없으면 겨눈 요소를 거슬러 본다 (shadow 이벤트는 host로 다시 겨눠진다)
    while (t) {
      if (t === host || t === card || t === mini) return true;
      t = t.parentNode || t.host || null;
    }
    return false;
  }

  function onDocDown(e) {
    tapStart = null;
    if (!pausedByExt) return;
    if (e.isPrimary === false) return;
    if (e.pointerType === 'mouse' && e.button !== 0) return;
    if (insideUi(e)) return;
    tapStart = { x: e.clientX, y: e.clientY, id: e.pointerId };
  }

  function onDocUp(e) {
    var s = tapStart;
    tapStart = null;
    if (!s || !pausedByExt || s.id !== e.pointerId) return;
    if (Math.abs(e.clientX - s.x) >= TAP_SLOP || Math.abs(e.clientY - s.y) >= TAP_SLOP) return;
    pausedByExt = false;
    var v = getVideo();
    if (v && v.paused) v.play().catch(function () {});   // 두 번 터치 없이 한 번에 ▶
    hideDict();
    closeFsDict();
  }

  function onDocCancel() {
    tapStart = null;
  }

  /** 사용자가 스스로 재생했으면(▶·플레이어 조작) '우리가 멈춤'은 끝난다 */
  function onDocPlay(e) {
    var t = e && e.target;
    if (!t || String(t.tagName || '').toLowerCase() !== 'video') return;
    pausedByExt = false;
  }

  document.addEventListener('pointerdown', onDocDown, true);
  document.addEventListener('pointerup', onDocUp, true);
  document.addEventListener('pointercancel', onDocCancel, true);
  document.addEventListener('play', onDocPlay, true);

  timer = setInterval(tick, 180);
  tick();
  refreshVocab();   // 2.0.40 — 단어장 색칠 목록을 앱에서 바로 읽는다 (그림을 다 만든 뒤)

  window.__mybExtOff_yt_lr = function () {
    clearInterval(timer);
    document.removeEventListener('pointerdown', onDocDown, true);   // 2.0.38 — 페이지에 남기지 않는다
    document.removeEventListener('pointerup', onDocUp, true);
    document.removeEventListener('pointercancel', onDocCancel, true);
    document.removeEventListener('play', onDocPlay, true);
    document.removeEventListener('fullscreenchange', onFsChange, true);   // 2.0.40
    document.removeEventListener('webkitfullscreenchange', onFsChange, true);
    tapStart = null;
    pausedByExt = false;
    if (pronAudio) { try { pronAudio.pause(); } catch (e) {} pronAudio = null; }
    liveHistory.length = 0;
    liveFuture.length = 0;   // 2.0.39
    if (host && host.parentNode) host.parentNode.removeChild(host);
    if (layoutStyle && layoutStyle.parentNode) layoutStyle.parentNode.removeChild(layoutStyle);
    window.__mybExtYtLr = 0;
    window.__mybExtTheme_yt_lr = null;
    window.__mybExtPopup_yt_lr = null;
    window.__mybExtBottomPx = null;
    window.__mybExtCmd_yt_lr = null;
    window.__mybExtFsSub = null;         // 2.0.40 — 전체화면 자막 바 상태 입구
    window.__mybExtVocabSync = null;     // 2.0.40 — 단어장 색칠 갱신 입구
    window.__mybExtVocabHas = null;
    window.__mybYtCaptionCb = null;
  };
})();
