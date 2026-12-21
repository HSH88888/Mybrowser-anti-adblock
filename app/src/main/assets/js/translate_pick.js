// 번역 모드 (하단 '文' 버튼): 화면에 보이는 문장마다 언어를 알아내(AI 없이 글자·낱말로) 언어별 옅은 색을 칠하고,
// 문장을 누르면 그 문장과 언어를 앱(MyBrowser.translatePick(글, 언어))으로 보낸다
// → 앱이 아래 창에서 구글 AI 모드로 번역 (한국어 → 영어, 그 밖의 언어 → 한국어).
// 언어 코드: en 영어 · ko 한국어 · zh 중국어 · ja 일본어 · fr 프랑스어 · es 스페인어 · de 독일어 · ru 러시아어
// 페이지 글자(DOM)는 건드리지 않음 (인스타그램 같은 사이트가 깨지지 않게).
// 밑줄은 브라우저의 글자 강조 기능(CSS.highlights)으로 글자 자체에 칠함 → 스크롤해도 글자와 함께 움직임.
// (예전엔 위에 겹친 층에 그렸더니 스크롤할 때 밑줄이 글자를 늦게 따라와 어긋나 보였음)
// 사용: __mybTr(true, 'en,ko,...') 켜기(색을 칠할 언어, 빼면 전부. 찾은 문장 수를 돌려줌) / __mybTr(false) 끄기
//       색을 안 칠하는 언어도 문장은 찾아 둠 → 누르면 그대로 번역됨 (사용자 요청: 색이 지저분하면 표시만 끄기)
//       __mybTr(true, 'en,ko', 'en:#6edc46,ko:#ffa032') 세 번째 = 언어별 색 (사용자가 고른 색, 빼면 기본)
//       __mybTr('clear') 노란 표시만 지우기
//       __mybTr(true, '', '', 'ask') = AI 질문 모드 (하단 'AI' 버튼, AiAsk.java): 언어를 몰라도 낱말 2개 이상이면 문장으로 보고,
//       **언어별 AI 색**을 칠함 (번역 모드와 구분되는 보라·파랑 계열 palette, 언어를 모르면 회색) — AI 모드가 켜졌다는 표시.
//       누르면 MyBrowser.askPick(글)로 보냄 (앱이 그 문장 그대로 AI에게 물음).
//       1.0.108: AI 질문 모드도 셋째 인자로 **고른 밑줄·강조 색**을 받는다 ("en:#1a73e8,ko:#d93025" — 빈 값 = 언어별 기본 색).
//       1.0.109: AI 질문 모드도 둘째 인자(언어 표시)를 받는다 — 체크한 언어만 색을 칠하고,
//       체크를 뺀 언어도 문장은 찾아 두어 누르면 그대로 질문한다 (文의 언어 표시 설정과 같은 규약, 빈 값 = 색 모두 끔).
//       언어를 못 알아낸 문장('xx')은 하나라도 켜져 있으면 x 색으로 칠한다 (모두 끄면 안 보임).
// 2.0.29: 강조 기능이 없는 웹뷰의 겹친 층도 innerHTML 대신 createElement + appendChild로 그린다
//   (유튜브 `require-trusted-types-for 'script'`에서 innerHTML 대입은 TypeError — 이 파일에 HTML 대입 싱크 0건).
(function () {
  if (window.__mybTr) return;
  var ON = false, layer = null, sents = [], picked = null, timer = null, redrawT = null, styleEl = null;
  var MODE = 'tr';                 // 'tr' 번역 모드 · 'ask' AI 질문 모드
  var HL = !!(window.CSS && CSS.highlights && window.Highlight);
  var SKIP = { SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, INPUT: 1, SELECT: 1, OPTION: 1, SVG: 1, CODE: 1, PRE: 1 };
  var ENDS = '.!?';
  var CJK_ENDS = '。！？';           // 중국어·일본어 문장 끝 (뒤에 띄어쓰기가 없어도 끊음)
  var QUOTES = '"\'”’)]」』）';
  var LANGS = ['en', 'ko', 'zh', 'ja', 'fr', 'es', 'de', 'ru'];
  var shown = null;                // 색을 칠할 언어 {en:1,...}, null이면 전부 (번역은 모든 언어)
  var shownAny = false;            // 하나라도 켜져 있는지 (AI 모드의 언어 모르는 문장 'xx'는 이때만 칠함, 1.0.109)
  // 언어별 옅은 형광색 [배경, 밑줄]
  var COLORS = {
    en: ['rgba(110,220,70,.22)', '#43a047'],   // 연두
    ko: ['rgba(255,160,50,.22)', '#ef8a00'],   // 연주황
    zh: ['rgba(255,90,130,.18)', '#e0457b'],   // 연분홍
    ja: ['rgba(170,110,255,.18)', '#8e5bd6'],  // 연보라
    fr: ['rgba(60,170,255,.18)', '#1e88e5'],   // 하늘 (유럽 언어)
    es: ['rgba(60,170,255,.18)', '#1e88e5'],
    de: ['rgba(60,170,255,.18)', '#1e88e5'],
    ru: ['rgba(0,190,170,.18)', '#00897b']     // 청록
  };
  // AI 질문 모드의 언어별 색 (번역 모드와 한눈에 구분되게 AI 색 계열) — x = 언어를 모르는 문장
  var AI_COLORS = {
    en: ['rgba(26,115,232,.20)', '#1a73e8'],   // 파랑
    ko: ['rgba(232,69,60,.16)', '#d93025'],    // 빨강
    zh: ['rgba(249,171,0,.24)', '#a86a00'],    // 노랑
    ja: ['rgba(147,52,230,.18)', '#7b2ff2'],   // 보라
    fr: ['rgba(0,151,167,.18)', '#00838f'],    // 청록
    es: ['rgba(0,151,167,.18)', '#00838f'],
    de: ['rgba(0,151,167,.18)', '#00838f'],
    ru: ['rgba(0,166,90,.18)', '#0b8043'],     // 초록
    x:  ['rgba(124,77,255,.14)', '#7c4dff']    // 언어를 모름
  };
  var AI_DEFAULT = {};             // 언어별 기본 AI 색 (고른 색을 가려내려면 기본값이 있어야 함, 1.0.108)
  Object.keys(AI_COLORS).forEach(function (k) { AI_DEFAULT[k] = AI_COLORS[k].slice(); });
  var LETTER = /[A-Za-z\u00C0-\u024F\u0400-\u04FF\u3040-\u30FF\u3400-\u9FFF\uAC00-\uD7AF]/;

  function cnt(t, re) {
    return (t.match(re) || []).length;
  }

  // 이 문장에 색을 칠할지 (1.0.109) — shown이 null이면 전부, 언어를 모르는 문장('xx')은 하나라도 켜져 있으면 칠함
  function shownLang(l) {
    if (!shown) return true;
    return l === 'xx' ? shownAny : !!shown[l];
  }

  // 낱말 목록 중 몇 개가 나오는지 (유럽 언어 구분용)
  function hits(words, list) {
    var n = 0;
    for (var i = 0; i < words.length; i++) if (list[words[i]]) n++;
    return n;
  }

  function set(str) {
    var o = {};
    str.split(' ').forEach(function (w) { o[w] = 1; });
    return o;
  }

  var STOP = {
    en: set('the and is are was were of to in that it with for you this on be have has not but they we your what my all can will just'),
    fr: set('le la les des est et une un du que qui dans pour pas je vous nous il elle sur avec ce ne au aux mais plus très cette sont'),
    es: set('el los las es y que en por con una un no se del al para como pero muy su lo está son'),
    de: set('der die das und ist nicht ein eine ich mit zu den dem von auf für sich auch es sie wir sind')
  };

  // 문장의 언어 알아내기 (#태그·@아이디·주소 제외). 문장이 아니면 null
  function detectLang(t) {
    t = t.replace(/(^|\s)[#@]\S+/g, ' ').replace(/https?:\/\/\S+/g, ' ') // 해시태그·아이디·주소는 빼고 봄
      .replace(/[A-Za-z0-9_]+(?:[._][A-Za-z0-9_]+)+/g, ' '); // bodyfriend.official, all_in_toon 같은 아이디
    var hangul = cnt(t, /[가-힯]/g), kana = cnt(t, /[぀-ヿ]/g), han = cnt(t, /[㐀-鿿]/g);
    var latin = cnt(t, /[A-Za-zÀ-ɏ]/g), cyr = cnt(t, /[Ѐ-ӿ]/g);
    var letters = hangul + kana + han + latin + cyr;
    if (!letters) return null;
    var tokens = t.split(/\s+/).filter(function (w) { return LETTER.test(w); });
    if (hangul / letters > 0.5) {
      // 한국어: 낱말 3개 이상이거나, 문장처럼 끝남 (다·요·까·죠 또는 문장부호). '오리지널 오디오' 같은 메뉴 글은 제외
      if (hangul < 4) return null;
      // 한글 2자 이상 들어간 낱말만 셈 ('11월 10일' 같은 날짜는 낱말로 안 봄)
      tokens = tokens.filter(function (w) { return cnt(w, /[\uAC00-\uD7AF]/g) >= 2; });
      var sentenceEnd = /[.!?。…~]\s*$|[다요까죠네음함임][.!?~…]*\s*$/.test(t.trim());
      return tokens.length >= 3 || (tokens.length >= 2 && sentenceEnd) ? 'ko' : null;
    }
    if ((kana + han) / letters > 0.5) {
      if (kana + han < 4) return null;
      return kana > 0 ? 'ja' : 'zh';
    }
    if (cyr / letters > 0.5) return tokens.length >= 2 && cyr >= 6 ? 'ru' : null;
    if (latin / letters > 0.5) {
      // 띄어 쓴 낱말이 2개 이상이어야 문장으로 봄
      var words = (t.toLowerCase().match(/[a-zÀ-ɏ][a-zÀ-ɏ'’-]+/g) || []);
      if (words.length < 2 || tokens.length < 2) return null;
      var best = 'en', score = hits(words, STOP.en) + 0.5;
      ['fr', 'es', 'de'].forEach(function (l) {
        var sc = hits(words, STOP[l]);
        if (l === 'fr') sc += cnt(t, /[éèêàçùœ]/gi) * 0.7;
        if (l === 'es') sc += cnt(t, /[ñ¿¡áíóú]/gi) * 0.7;
        if (l === 'de') sc += cnt(t, /[äöüß]/gi) * 0.7;
        if (sc > score) {
          best = l;
          score = sc;
        }
      });
      return best;
    }
    return null;
  }

  function blockOf(el, cache) {
    var e = el;
    while (e && e !== document.body) {
      var d = cache.get(e);
      if (d === undefined) {
        d = getComputedStyle(e).display;
        cache.set(e, d);
      }
      if (d.indexOf('inline') !== 0 && d !== 'contents') return e;
      e = e.parentElement;
    }
    return document.body;
  }

  function visibleEl(el) {
    var r = el.getBoundingClientRect();
    return r.bottom > -innerHeight && r.top < innerHeight * 2 && r.width > 0 && r.height > 0;
  }

  // 화면 근처의 글을 블록(문단)별로 모아 문장으로 나눈 뒤, 각 문장의 화면 위치(사각형)를 구함
  function scan() {
    var out = [];
    if (!document.body) return out;
    var cache = new Map(), groups = new Map(), order = [];
    var w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, {
      acceptNode: function (n) {
        if (!LETTER.test(n.data)) return NodeFilter.FILTER_REJECT;
        var p = n.parentElement;
        if (!p || SKIP[p.nodeName.toUpperCase()] || (layer && layer.contains(p))) return NodeFilter.FILTER_REJECT;
        if (p.closest('svg,[contenteditable=""],[contenteditable=true],[aria-hidden=true]')) return NodeFilter.FILTER_REJECT;
        return NodeFilter.FILTER_ACCEPT;
      }
    });
    var n, count = 0;
    while ((n = w.nextNode()) && count < 4000) {
      count++;
      var b = blockOf(n.parentElement, cache);
      var g = groups.get(b);
      if (!g) {
        if (!visibleEl(n.parentElement)) continue;
        g = [];
        groups.set(b, g);
        order.push(b);
      }
      g.push(n);
    }
    for (var i = 0; i < order.length && out.length < 300; i++) splitGroup(groups.get(order[i]), out);
    return out;
  }

  function splitGroup(nodes, out) {
    var text = '', map = [];
    for (var i = 0; i < nodes.length; i++) {
      var nd = nodes[i];
      // <br> 뒤에서 시작하는 줄은 새 문장으로 (줄바꿈 표시를 넣어 둠)
      if (i > 0 && brBetween(nodes[i - 1], nd)) text += '\n';
      map.push({ node: nd, start: text.length });
      // 글 속 줄바꿈은 화면에서도 줄이 바뀔 때(white-space: pre 계열)만 문장 끝으로 봄. 글자 수는 그대로 유지
      var ws = getComputedStyle(nd.parentElement).whiteSpace;
      text += /pre|break/.test(ws) ? nd.data : nd.data.replace(/[\r\n]/g, ' ');
    }
    var s = 0;
    for (var k = 0; k <= text.length; k++) {
      var c = text.charAt(k), end = -1, next = k + 1;
      if (k === text.length || c === '\n') end = k;
      else if (CJK_ENDS.indexOf(c) >= 0) {
        var m = k + 1;
        while (m < text.length && (CJK_ENDS.indexOf(text.charAt(m)) >= 0 || QUOTES.indexOf(text.charAt(m)) >= 0)) m++;
        end = m;
        next = m;
        k = m - 1;
      } else if (ENDS.indexOf(c) >= 0) {
        var j = k + 1;
        while (j < text.length && (ENDS.indexOf(text.charAt(j)) >= 0 || QUOTES.indexOf(text.charAt(j)) >= 0)) j++;
        if (j >= text.length || /\s/.test(text.charAt(j))) {
          end = j;
          next = j;
          k = j - 1;
        }
      }
      if (end < 0) continue;
      addSentence(text, map, s, end, out);
      s = next;
      if (out.length >= 300) return;
    }
  }

  function brBetween(a, b) {
    var r = document.createRange();
    try {
      r.setStartAfter(a);
      r.setEndBefore(b);
    } catch (e) {
      return false;
    }
    var f = r.cloneContents();
    return !!(f.querySelector && f.querySelector('br'));
  }

  // 합친 글의 위치 → (글자 노드, 노드 안 위치). 끝 위치는 앞 노드의 끝으로 잡음
  function locate(map, pos, isEnd) {
    for (var i = map.length - 1; i >= 0; i--) {
      var m = map[i];
      if (isEnd ? pos > m.start : pos >= m.start) {
        return { node: m.node, off: Math.max(0, Math.min(pos - m.start, m.node.data.length)) };
      }
    }
    return { node: map[0].node, off: 0 };
  }

  function addSentence(text, map, s, e, out) {
    while (s < e && /\s/.test(text.charAt(s))) s++;
    while (e > s && /\s/.test(text.charAt(e - 1))) e--;
    if (e - s < 4) return;
    var t = text.slice(s, e).replace(/\s+/g, ' ');
    var lang = detectLang(t);
    // AI 질문 모드: 언어를 못 알아낸 글도 낱말 2개 이상(글자 4개 이상)이면 문장으로 (한국어 짧은 글·숫자 섞인 글 등)
    if (!lang && MODE === 'ask' && cnt(t, new RegExp(LETTER.source, 'g')) >= 4
        && t.split(/\s+/).filter(function (w) { return LETTER.test(w); }).length >= 2) lang = 'xx';
    if (!lang) return;
    if ((lang === 'en' || lang === 'fr' || lang === 'es' || lang === 'de' || lang === 'ru') && t.length < 8) return;
    var a = locate(map, s, false), b = locate(map, e, true);
    var r = document.createRange();
    try {
      r.setStart(a.node, a.off);
      r.setEnd(b.node, b.off);
    } catch (err) {
      return;
    }
    var list = r.getClientRects(), near = false;
    for (var i = 0; i < list.length && !near; i++) {
      var q = list[i];
      near = q.width >= 2 && q.height >= 2 && q.bottom > -innerHeight && q.top < innerHeight * 2;
    }
    if (near) out.push({ text: t, range: r, lang: lang });
  }

  // 고른 색(#rrggbb) → [옅은 배경, 밑줄 색]
  function setColor(l, hex) {
    if (!COLORS[l] || !/^#[0-9a-f]{6}$/i.test(hex)) return;
    var n = parseInt(hex.slice(1), 16), r = n >> 16, g = (n >> 8) & 255, b = n & 255;
    // 밑줄은 같은 색을 조금 진하게
    COLORS[l] = ['rgba(' + r + ',' + g + ',' + b + ',.22)',
      'rgb(' + Math.round(r * 0.75) + ',' + Math.round(g * 0.75) + ',' + Math.round(b * 0.75) + ')'];
  }

  // AI 질문 모드의 색 (1.0.108): 먼저 언어별 기본 색으로 되돌리고, 고른 색을 덮어쓴다.
  // "" = 언어별 기본 색 그대로 (사용자가 '언어별 기본'을 고른 경우 — 앞서 고른 색이 남지 않게)
  function applyAiColors(str) {
    Object.keys(AI_DEFAULT).forEach(function (k) { AI_COLORS[k] = AI_DEFAULT[k].slice(); });
    if (typeof str !== 'string' || !str) return;
    str.split(',').forEach(function (p) {
      var kv = p.split(':');
      if (kv.length !== 2) return;
      var l = kv[0], hex = kv[1];
      if (!AI_COLORS[l] || !/^#[0-9a-f]{6}$/i.test(hex)) return;
      var n = parseInt(hex.slice(1), 16), r = n >> 16, g = (n >> 8) & 255, b = n & 255;
      AI_COLORS[l] = ['rgba(' + r + ',' + g + ',' + b + ',.20)',
        'rgb(' + Math.round(r * 0.8) + ',' + Math.round(g * 0.8) + ',' + Math.round(b * 0.8) + ')'];
    });
  }

  function ensureStyle() {
    if (!styleEl || !styleEl.isConnected) {
      styleEl = document.createElement('style');
      styleEl.id = '__myb_tr_style';
      (document.head || document.documentElement).appendChild(styleEl);
    }
    var pal = MODE === 'ask' ? AI_COLORS : COLORS;
    var css = '';
    LANGS.forEach(function (l) {
      css += '::highlight(myb-tr-' + l + '){background-color:' + pal[l][0] + ';text-decoration:underline dotted '
        + pal[l][1] + ';text-decoration-thickness:1px;text-underline-offset:3px}';
    });
    css += '::highlight(myb-tr-x){background-color:' + AI_COLORS.x[0] + ';text-decoration:underline dotted '
      + AI_COLORS.x[1] + ';text-decoration-thickness:1px;text-underline-offset:3px}';
    css += '::highlight(myb-tr-pick){background-color:rgba(255,213,0,.55)}';
    if (styleEl.textContent !== css) styleEl.textContent = css; // 색을 바꾸면 다시 씀
  }

  // 강조 기능이 없는 옛 웹뷰용: 페이지 좌표(스크롤 포함)에 붙인 층에 그려 창 스크롤은 함께 움직이게
  function drawLayer() {
    if (!layer || !layer.isConnected) {
      layer = document.createElement('div');
      layer.id = '__myb_tr_layer';
      layer.style.cssText = 'position:absolute;left:0;top:0;width:0;height:0;overflow:visible;'
        + 'pointer-events:none;z-index:2147483646;';
      (document.documentElement || document.body).appendChild(layer);
    }
    var sx = scrollX, sy = scrollY;
    var pal = MODE === 'ask' ? AI_COLORS : COLORS;
    var frag = document.createDocumentFragment();
    var boxes = 0;
    for (var i = 0; i < sents.length; i++) {
      var hl = picked !== null && sents[i].text === picked;
      if (!hl && !shownLang(sents[i].lang)) continue; // 색 안 칠하는 언어 (고른 문장은 노랗게)
      var col = pal[sents[i].lang] || (MODE === 'ask' ? AI_COLORS.x : ['rgba(0,0,0,0)', 'rgba(0,0,0,.28)']);
      var list = sents[i].range.getClientRects();
      for (var j = 0; j < list.length; j++) {
        var q = list[j];
        if (q.width < 2 || q.height < 2) continue;
        // 2.0.29 — 유튜브의 `require-trusted-types-for 'script'`에서 innerHTML 대입은 TypeError.
        //   div를 만들어 append (이 파일에 HTML 대입 싱크 0건).
        var box = document.createElement('div');
        box.style.cssText = 'position:absolute;left:' + (q.left + sx) + 'px;top:' + (q.top + sy) + 'px;width:' + q.width
          + 'px;height:' + q.height + 'px;border-bottom:1px dotted ' + col[1]
          + ';box-sizing:border-box;background:' + (hl ? 'rgba(255,213,0,.55)' : col[0]);
        frag.appendChild(box);
        boxes++;
      }
    }
    // 지난 그림을 지우고 지금 문장 칸만 다시 붙인다
    while (layer.firstChild) layer.removeChild(layer.firstChild);
    if (boxes) layer.appendChild(frag);
  }

  function draw() {
    if (!ON) return 0;
    sents = scan();
    if (HL) {
      ensureStyle();
      var byLang = {}, byX = new Highlight(), pick = new Highlight(), ask = MODE === 'ask';
      LANGS.forEach(function (l) { byLang[l] = new Highlight(); });
      for (var i = 0; i < sents.length; i++) {
        if (ask) { // AI 질문 모드: 언어별 AI 색 (언어를 모르면 x) — 체크한 언어만 (1.0.109)
          if (shownLang(sents[i].lang)) (byLang[sents[i].lang] || byX).add(sents[i].range);
        } else if (byLang[sents[i].lang] && shownLang(sents[i].lang)) {
          byLang[sents[i].lang].add(sents[i].range);
        }
        if (picked !== null && sents[i].text === picked) pick.add(sents[i].range);
      }
      pick.priority = 1;
      LANGS.forEach(function (l) { CSS.highlights.set('myb-tr-' + l, byLang[l]); });
      CSS.highlights.set('myb-tr-x', byX);
      CSS.highlights.set('myb-tr-pick', pick);
    } else {
      drawLayer();
    }
    return sents.length;
  }

  function soon() {
    if (redrawT) return;
    redrawT = setTimeout(function () {
      redrawT = null;
      draw();
    }, 150);
  }

  // 누른 자리의 문장 (위치는 누르는 순간 다시 계산 → 스크롤 중이어도 정확)
  function hit(x, y) {
    for (var i = 0; i < sents.length; i++) {
      var list = sents[i].range.getClientRects();
      for (var j = 0; j < list.length; j++) {
        var q = list[j];
        if (q.width < 2) continue;
        if (x >= q.left - 4 && x <= q.right + 4 && y >= q.top - 4 && y <= q.bottom + 4) return sents[i];
      }
    }
    return null;
  }

  function onClick(e) {
    if (!ON) return;
    var s = hit(e.clientX, e.clientY);
    if (!s) return; // 문장이 아닌 곳은 평소처럼 (더 보기·링크 등)
    e.preventDefault();
    e.stopPropagation();
    e.stopImmediatePropagation();
    picked = s.text;
    draw();
    try {
      if (MODE === 'ask') window.MyBrowser.askPick(s.text);
      else window.MyBrowser.translatePick(s.text, s.lang);
    } catch (err) {
    }
  }

  window.__mybTr = function (on, langs, colors, mode) {
    if (on === true) {
      var m = mode === 'ask' ? 'ask' : 'tr';
      if (m !== MODE) picked = null;
      MODE = m;
    }
    var askMode = on === true && mode === 'ask';
    if (typeof colors === 'string') {
      if (askMode) {                         // AI 질문 모드: 고른 밑줄·강조 색 ("" = 언어별 기본 색)
        applyAiColors(colors);
      } else {
        colors.split(',').forEach(function (p) {
          var kv = p.split(':');
          if (kv.length === 2) setColor(kv[0], kv[1]);
        });
      }
    }
    if (typeof langs === 'string') { // 文·AI 둘 다: 체크한 언어만 색 (1.0.109 — AI는 자기 설정 aiLangs를 받고 文 설정은 안 건드림)
      shown = {};
      langs.split(',').forEach(function (l) { if (l) shown[l] = 1; });
      shownAny = Object.keys(shown).length > 0;
    }
    if (on === 'clear') {
      picked = null;
      if (ON) draw();
      return 0;
    }
    if (on && ON) return draw(); // 이미 켜져 있으면 (언어 설정이 바뀌었을 수 있으니) 다시 칠함
    if (on && !ON) {
      ON = true;
      addEventListener('click', onClick, true);
      addEventListener('scroll', soon, true);
      addEventListener('resize', soon);
      timer = setInterval(draw, 1500);
    } else if (!on && ON) {
      ON = false;
      MODE = 'tr';
      picked = null;
      removeEventListener('click', onClick, true);
      removeEventListener('scroll', soon, true);
      removeEventListener('resize', soon);
      clearInterval(timer);
      if (HL) {
        LANGS.forEach(function (l) { CSS.highlights.delete('myb-tr-' + l); });
        CSS.highlights.delete('myb-tr-x');
        CSS.highlights.delete('myb-tr-ask');
        CSS.highlights.delete('myb-tr-pick');
      }
      if (styleEl) styleEl.remove();
      if (layer) layer.remove();
      styleEl = layer = null;
      sents = [];
    }
    return ON ? draw() : 0;
  };
})();
