"""웹페이지 스크립트 테스트 — 그 밖 (네이버 AI 탭·읽어주기 글 뽑기·손가락 확대). 진입점: python3 tests/run_tests.py misc"""
from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


# ------------------------------------------------------------------ 네이버 AI 탭

NAVER_PAGE = """<!doctype html><html><body><nav>
<a href="https://search.naver.com/?tab=all">전체</a> <a id=ai href="https://search.naver.com/?tab=ai">AI</a>
<a href="https://search.naver.com/?tab=img">이미지</a></nav>
<script>document.getElementById('ai').onclick=function(e){e.preventDefault();window.clicked=1;};</script></body></html>"""


async def test_naver(browser):
    log("네이버 AI 탭")
    ctx, page = await new_page(browser, {"naver.com": NAVER_PAGE})
    await page.goto("https://search.naver.com/search.naver?query=x")
    res = await page.evaluate(js("naver_ai_tab.js"))
    ok = await page.evaluate("window.clicked===1")
    check("AI 탭을 찾아 누름", ok and "tab=ai" in (res or ""), res)
    await ctx.close()


# ------------------------------------------------------------------ 읽어주기

TEXT_PAGE = """<!doctype html><html><body><header>메뉴</header><article><h1>제목</h1>
<p>첫 문단입니다.</p>


<p>둘째   문단입니다.</p></article><p id=s>선택할 글</p></body></html>"""


async def test_text(browser):
    log("읽어주기 글자 가져오기")
    ctx, page = await new_page(browser, {"test.local": TEXT_PAGE})
    await page.goto("https://test.local/")
    t = await page.evaluate(js("page_text.js"))
    check("본문(article)만 가져옴", t.startswith("제목") and "메뉴" not in t and "둘째 문단" in t, t)
    await page.evaluate("var r=document.createRange();r.selectNodeContents(document.getElementById('s'));"
                        "getSelection().removeAllRanges();getSelection().addRange(r);")
    check("선택한 글 가져옴", await page.evaluate(js("selection.js")) == "선택할 글")
    await ctx.close()


ZOOM_PAGE = """<!doctype html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"></head>
<body>글</body></html>"""


async def test_force_zoom(browser):
    log("손가락 확대 허용")
    ctx, page = await new_page(browser, {"instagram.com": ZOOM_PAGE})
    await page.goto("https://www.instagram.com/")
    await page.evaluate(js("force_zoom.js"))
    meta = "document.querySelector('meta[name=viewport]').getAttribute('content')"
    c = await page.evaluate(meta)
    check("확대 막힘을 풀어 줌", "user-scalable=yes" in c and "maximum-scale=10" in c
          and "user-scalable=no" not in c and "width=device-width" in c, c)
    await page.evaluate("document.querySelector('meta[name=viewport]').setAttribute('content',"
                        "'width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no')")
    await page.wait_for_timeout(200)
    c = await page.evaluate(meta)
    check("사이트가 다시 막아도 또 풀어 줌", "user-scalable=yes" in c and "user-scalable=no" not in c, c)
    check("막혀 있던 페이지는 minimum-scale을 넣어 저절로 작아지지 않게", "minimum-scale=1" in c
          and "initial-scale=1" in c, c)
    # 넓은 요소가 생겨도 화면이 저절로 작아지지(축소 맞춤) 않음 — 고치기 전엔 384폭 화면에 1200px이 다 보이게 작아졌음
    await page.evaluate("var d=document.createElement('div');d.style.cssText='width:1200px;height:4px';document.body.appendChild(d)")
    await page.wait_for_timeout(200)
    iw = await page.evaluate("innerWidth")
    check("넓은 요소가 생겨도 화면 폭(배율) 그대로", iw == 400, iw)
    await ctx.close()
    # 처음부터 확대를 허용하던 페이지는 minimum-scale을 넣지 않음 (원래 동작 그대로)
    ctx, page = await new_page(browser, {"example.com": ZOOM_PAGE.replace(", maximum-scale=1, user-scalable=no", "")})
    await page.goto("https://example.com/")
    await page.evaluate(js("force_zoom.js"))
    c = await page.evaluate(meta)
    check("확대를 막지 않던 페이지는 minimum-scale을 안 넣음", "minimum-scale" not in c and "maximum-scale=10" in c, c)
    await ctx.close()


# ------------------------------------------------------------------ 홈 화면 (1.0.80 초슬림)

HOME_PAGE = (ROOT / "app/src/main/assets/home.html").read_text(encoding="utf-8")

HOME_STUB = """window.__calls = [];
window.MyBrowser = {
  getTheme: function () { return '#3D5AFE'; },
  getDials: function () { return JSON.stringify(window.__dials || []); },
  saveDials: function (s) { window.__saved = s; },
  blockedTotal: function () { return 7803; },
  engineName: function () { return '네이버'; },
  searchUrl: function (q) { return 'https://m.search.naver.com/search.naver?query=' + encodeURIComponent(q); },
  askAi: function (q) { window.__calls.push('ask:' + q); },
  openShield: function () { window.__calls.push('shield'); },
  openShortcutFolder: function (n) { window.__calls.push('folder:' + n); },
  voiceShortcut: function () { window.__calls.push('voice'); }
};"""


async def test_home(browser):
    """홈은 시계·날짜·인사·가운데 검색창 없이 바로가기부터, 광고 차단 한 줄 카드 (1.0.80)"""
    log("홈 화면 (초슬림)")
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_STUB)
    await page.goto("https://home.test/")
    check("시계·날짜·인사말이 없음",
          await page.evaluate("!document.getElementById('clock') && !document.getElementById('date')"
                              " && !document.getElementById('hello')"))
    check("가운데 검색창이 없음",
          await page.evaluate("!document.querySelector('.search') && !document.getElementById('q')"
                              " && !document.getElementById('sform')"))
    first = await page.evaluate("(() => { for (const el of document.body.children) {"
                                " if (el.tagName !== 'SCRIPT') return el.className || el.tagName; } })()")
    check("맨 위부터 바로가기 머리", first == "section", first)
    check("광고 차단 개수 한 줄",
          await page.evaluate("document.getElementById('blocked').textContent") == "7,803")

    # 담은 사이트·폴더 그리기 (가짜 앱 연결)
    await page.evaluate("window.__dials = [{n:'읽을거리',t:'folder'},"
                        "{n:'네이버',u:'https://m.naver.com',f:'읽을거리'},{n:'유튜브',u:'https://m.youtube.com'}];")
    await page.evaluate("window.refreshDials()")
    n = await page.evaluate("document.querySelectorAll('#grid .tile').length")
    check("홈 칸(바같 타일만) + '추가'·'말로 추가' 칸이 그려짐", n == 4, n)
    check("폴더 안 사이트는 홈에 따로 안 보임",
          await page.evaluate("[...document.querySelectorAll('#grid .name')].map(e => e.textContent).join(',')")
          == "읽을거리,유튜브,추가,말로 추가", n)
    check("'추가' 바로 다음 칸이 '말로 추가'",
          await page.evaluate("document.querySelector('#grid .add').nextElementSibling.className")
          == "tile add voice"
          and await page.evaluate("document.querySelector('#grid .voice .name').textContent") == "말로 추가")
    check("폴더 타일에 안 사이트 파비콘(첫 글자)이 보이는 2×2 격자",
          await page.evaluate("document.querySelectorAll('#grid .icon.dir .mini span').length") == 4
          and await page.evaluate("document.querySelectorAll('#grid .icon.dir .mini b').length") == 1)

    # 1.0.82: 열 수 — 전면 커버(560)·펼친 세로(830)·펼친 가로(1070) 모두 6열
    for w in (560, 830, 1070):
        await page.set_viewport_size({"width": w, "height": 800})
        cols = await page.evaluate(
            "getComputedStyle(document.getElementById('grid')).gridTemplateColumns.split(' ').length")
        check(str(w) + "px 폭에서 6열", cols == 6, cols)
    await page.set_viewport_size({"width": 560, "height": 800})
    await page.wait_for_timeout(120)
    check("전면 커버(560px)에서는 아이콘을 46px로 줄여 6칸에 넣음",
          await page.evaluate("Math.round(parseFloat(getComputedStyle(document.querySelector('#grid .icon')).width))") == 46)
    lay = await page.evaluate("""(() => {
        const g = document.getElementById('grid');
        const gr = g.getBoundingClientRect();
        const icons = [...g.querySelectorAll('.icon')].map(e => e.getBoundingClientRect());
        let overlap = 0, out = 0;
        for (let i = 0; i < icons.length; i++) {
          for (let j = i + 1; j < icons.length; j++) {
            const a = icons[i], b = icons[j];
            if (Math.abs(a.top - b.top) < 2 && a.right > b.left + 0.5) overlap++;
          }
          if (icons[i].left < gr.left - 0.5 || icons[i].right > gr.right + 0.5) out++;
        }
        return {count: icons.length, overlap: overlap, out: out, w: Math.round(icons[0].width)};
      })()""")
    check("560px 폭에서 타일이 겹치거나 그리드 밖으로 넘치지 않음",
          lay["overlap"] == 0 and lay["out"] == 0, lay)
    await page.set_viewport_size({"width": 830, "height": 800})
    await page.wait_for_timeout(120)
    check("펼친 화면에서는 아이콘 54px 그대로",
          await page.evaluate("Math.round(parseFloat(getComputedStyle(document.querySelector('#grid .icon')).width))") == 54)

    # 1.0.86: 파비콘은 둥근 네모 안에 작게 들어가지 않고 타일을 꽉 채운다 (삼성 인터넷 방식)
    fill = await page.evaluate("""(() => {
        const icon = document.querySelector('#grid .icon');
        const img = document.createElement('img');
        img.src = 'data:,'; icon.appendChild(img);
        const ib = icon.getBoundingClientRect(), mb = img.getBoundingClientRect();
        const out = {pad: getComputedStyle(icon).padding, fit: getComputedStyle(img).objectFit,
          iw: Math.round(ib.width), ih: Math.round(ib.height), w: Math.round(mb.width), h: Math.round(mb.height),
          left: Math.round(mb.left - ib.left), top: Math.round(mb.top - ib.top),
          bottom: Math.round(ib.bottom),
          name: Math.round(document.querySelector('#grid .name').getBoundingClientRect().top)};
        img.remove();
        return out;
      })()""")
    check("파비콘 타일에는 안쪽 여백이 없음", fill["pad"] == "0px", fill)
    check("파비콘은 타일을 가로세로 꽉 채움 (작게 들어가지 않음)",
          fill["w"] == fill["iw"] and fill["h"] == fill["ih"], fill)
    check("파비콘은 타일 왼쪽 위 모서리부터 채움", fill["left"] == 0 and fill["top"] == 0, fill)
    check("파비콘은 cover로 잘라 맞춤", fill["fit"] == "cover", fill)
    check("이름 글자는 타일 아래에 그대로", fill["name"] >= fill["bottom"], fill)
    plate = await page.evaluate("""(() => {
        const fav = document.createElement('div'); fav.className = 'icon fav'; document.body.appendChild(fav);
        const plain = document.createElement('div'); plain.className = 'icon'; document.body.appendChild(plain);
        const dotted = document.querySelector('#grid .add .icon');
        const r = {fav: getComputedStyle(fav).backgroundColor, plain: getComputedStyle(plain).backgroundColor,
                   dotted: getComputedStyle(dotted).backgroundColor};
        fav.remove(); plain.remove(); return r;
      })()""")
    check("파비콘이 뜬 타일 바탕은 테마와 상관없이 흰색", plate["fav"] == "rgb(255, 255, 255)", plate)
    check("글자 폴백 타일은 테마 바탕 그대로", plate["plain"] != "rgb(255, 255, 255)", plate)
    check("'+ 추가' 점선 타일은 바탕 없이 테마 그대로", plate["dotted"] in ("rgba(0, 0, 0, 0)", "transparent"), plate)
    check("파비콘은 커진 만큼 큰 원본(128px)으로 받음", "sz=128" in HOME_PAGE)
    await page.set_viewport_size({"width": 400, "height": 700})

    # 광고 차단 줄 → 방패 대화상자, 폴더 타일 → 폴더 목록
    await page.click("#statsRow")
    check("광고 차단 줄을 누르면 방패 대화상자", "shield" in await page.evaluate("window.__calls"))
    await page.click("#grid .tile .icon")
    check("폴더 타일을 누르면 폴더 목록", "folder:읽을거리" in await page.evaluate("window.__calls"))

    # 1.0.82: '말로 추가' 칸 → 추가 창을 거치지 않고 곧바로 음성 인식
    await page.click("#grid .voice")
    check("'말로 추가' 칸을 누르면 곧바로 음성 인식", "voice" in await page.evaluate("window.__calls"))
    check("음성 인식은 추가 창을 거치지 않음",
          await page.evaluate("!document.getElementById('modal').classList.contains('show')"))

    # 편집 → 삭제는 저장까지
    await page.click("#editBtn")
    check("편집을 누르면 편집 모드", await page.evaluate("document.body.classList.contains('edit')"))
    check("편집 버튼 글자가 '완료'", await page.evaluate("document.getElementById('editBtn').textContent") == "완료")
    check("편집 중에는 '말로 추가' 칸을 감춤 (지우는 편집과 안 섞이게)",
          await page.evaluate("getComputedStyle(document.querySelector('#grid .voice')).visibility") == "hidden")
    before = await page.evaluate("location.href")
    await page.click("#grid .tile .icon")
    check("편집 중에는 타일을 눌러도 이동하지 않음", await page.evaluate("location.href") == before)
    await page.click("#grid .del")
    saved = await page.evaluate("JSON.parse(window.__saved).length")
    check("삭제하면 바로 저장됨", saved == 2, saved)
    check("지운 칸이 화면에서 빠짐",
          await page.evaluate("document.querySelectorAll('#grid .tile').length") == 4)
    check("폴더를 지우면 안의 사이트는 홈으로 내려옴 (지우지 않음)",
          await page.evaluate("[...document.querySelectorAll('#grid .name')].map(e => e.textContent).join(',')")
          == "네이버,유튜브,추가,말로 추가")
    await page.click("#editBtn")

    # 추가 칸 → 추가 창
    await page.click("#grid .add:not(.voice)")
    check("추가 칸을 누르면 추가 창", await page.evaluate(
        "document.getElementById('modal').classList.contains('show')"))
    check("추가 창에는 🎤 버튼이 없음",
          await page.evaluate("!document.querySelector('#modal .mic')"))

    # 키보드가 올라와 화면이 좁아져도(짧은 화면) 창 맨 위가 위로 잘리지 않음 (1.0.82)
    await page.set_viewport_size({"width": 560, "height": 240})
    await page.wait_for_timeout(150)
    box = await page.evaluate("(() => { const m = document.getElementById('modal');"
                              " const h = m.querySelector('.sheet h3').getBoundingClientRect();"
                              " return {top: Math.round(h.top), vh: innerHeight}; })()")
    check("좁은 화면에서도 추가 창 맨 위가 보임", 0 <= box["top"] < 40, box)
    check("넘친 내용은 창을 스크롤해 닿을 수 있음",
          await page.evaluate("(() => { const m = document.getElementById('modal');"
                              " return m.scrollHeight > m.clientHeight; })()"))
    await page.set_viewport_size({"width": 400, "height": 700})
    await ctx.close()


# 홈 화면 끌기 테스트용 가짜 앱 연결 (순서 바꾸기·겹쳐서 폴더 — 진짜 로직은 자바 Pure가 하고, 여기서는 계약만 흉내 낸다)
HOME_DRAG_STUB = HOME_STUB + """
window.MyBrowser.reorderDials = function (fromKey, at) {
  window.__calls.push('reorder:' + fromKey + ':' + at);
  var keyOf = function (x) { return x.t === 'folder' ? 'folder:' + x.n : x.u; };
  var d = window.__dials || [];
  var tops = d.filter(function (x) { return !x.f; });
  var from = -1;
  tops.forEach(function (x, i) { if (keyOf(x) === fromKey) from = i; });
  if (from < 0) return '';
  var moved = tops.splice(from, 1)[0];
  tops.splice(Math.max(0, Math.min(tops.length, at)), 0, moved);
  var k = 0;
  window.__dials = d.map(function (x) { return x.f ? x : tops[k++]; });
  window.__saved = JSON.stringify(window.__dials);
  return window.__saved;
};
window.MyBrowser.groupDials = function (fromKey, ontoKey) {
  window.__calls.push('group:' + fromKey + ':' + ontoKey);
  var d = window.__dials || [];
  var src = d.filter(function (x) { return x.u === fromKey; })[0];
  if (!src) return '';
  if (ontoKey.indexOf('folder:') === 0) {
    var f = ontoKey.slice(7);
    window.__dials = d.map(function (x) { return x.u === fromKey ? { n: x.n, u: x.u, f: f } : x; });
    return JSON.stringify(window.__dials);
  }
  var dirs = d.filter(function (x) { return x.t === 'folder'; }).map(function (x) { return x.n; });
  var name = dirs.indexOf('폴더') < 0 ? '폴더' : '폴더 2';
  var out = [];
  d.forEach(function (x) {
    if (x.u === fromKey) return;
    if (x.u === ontoKey) {
      out.push({ n: name, t: 'folder' });
      out.push({ n: x.n, u: x.u, f: name });
      out.push({ n: src.n, u: src.u, f: name });
    } else out.push(x);
  });
  window.__dials = out;
  return JSON.stringify(out);
};
"""

# 끌기 테스트의 타일들: 홈 4개(네이버·유튜브·읽을거리 폴더·구글) + 폴더 안 GitHub
DRAG_DIALS = ("[{n:'네이버',u:'https://m.naver.com'},{n:'유튜브',u:'https://m.youtube.com'},"
              "{n:'읽을거리',t:'folder'},{n:'GitHub',u:'https://github.com',f:'읽을거리'},"
              "{n:'구글',u:'https://www.google.com'}]")


async def test_home_drag(browser):
    """1.0.85: 편집에서 바로 끌거나 450ms 길게 누르면 끌기가 시작 — 순서 이동 · 겹쳐서 폴더
    (저장·검증은 자바 쪽, 홈 JS는 손가락을 따라가는 화면과 '놓을 곳' 표시만)"""
    log("홈 화면 (끌어 옮기기·겹쳐서 폴더)")
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_DRAG_STUB)
    await page.goto("https://home.test/")
    # 타일을 눌러 사이트로 이동하지는 않게 (끌기만 보는 테스트)
    await page.evaluate("document.addEventListener('click', function (e) {"
                        " if (e.target.closest && e.target.closest('#grid .tile')) e.preventDefault(); }, true)")

    async def reset():
        await page.evaluate("window.__calls = []; window.__dials = " + DRAG_DIALS + "; window.refreshDials();")
        if await page.evaluate("document.body.classList.contains('edit')"):
            await page.click("#editBtn")

    async def icon(key):
        return await page.evaluate(
            "k => { const t = [...document.querySelectorAll('#grid .tile')]"
            ".filter(e => e.dataset.key === k)[0]; if (!t) return null;"
            " const r = t.querySelector('.icon').getBoundingClientRect();"
            " return {x: r.left + r.width / 2, y: r.top + r.height / 2, w: r.width}; }", key)

    async def badge(key):
        return await page.evaluate(
            "k => { const t = [...document.querySelectorAll('#grid .tile')]"
            ".filter(e => e.dataset.key === k)[0];"
            " const m = t && t.querySelector('.mini');"
            " return m ? String(m.querySelectorAll('b').length) : ''; }", key)

    async def names():
        return await page.evaluate(
            "[...document.querySelectorAll('#grid .tile:not(.add) .name')].map(e => e.textContent).join(',')")

    async def tile_of(sel):
        return await page.evaluate(
            "s => { const e = document.querySelector(s); if (!e) return null;"
            " const r = e.getBoundingClientRect(); return {x: r.left + r.width / 2, y: r.top + r.height / 2}; }", sel)

    async def press_drag(src, dst, hold=0):
        await page.mouse.move(src["x"], src["y"])
        await page.mouse.down()
        if hold:
            await page.wait_for_timeout(hold)
        await page.mouse.move(dst[0], dst[1], steps=6)
        await page.wait_for_timeout(50)

    calls = lambda: page.evaluate("window.__calls")  # noqa: E731

    # ---- 1) 평소(편집 아님): 450ms 꾹 누르고 끌면 순서가 바뀐다
    await reset()
    naver, google = await icon("https://m.naver.com"), await icon("https://www.google.com")
    await press_drag(naver, (google["x"] - google["w"] * 0.8, google["y"]), hold=520)
    check("꾹 누르면 끌기가 시작됨 (살짝 커진 복제가 따라옴)",
          await page.evaluate("!!document.querySelector('.tile.ghost') && "
                              "document.body.classList.contains('dragging')"))
    check("놓을 자리가 표시됨 (세로 막대)",
          await page.evaluate("!!document.querySelector('#grid .ins-before, #grid .ins-after')"))
    await page.mouse.up()
    check("끌어 놓으면 새 순서로 저장을 요청 (네이버 → 구글 앞)",
          "reorder:https://m.naver.com:2" in await calls(), await calls())
    check("화면도 새 순서 (유튜브,읽을거리,네이버,구글)", await names() == "유튜브,읽을거리,네이버,구글", await names())
    check("끌기는 편집 모드로 들어가지 않는다",
          not await page.evaluate("document.body.classList.contains('edit')"))
    check("끌고 나면 복제·표시가 지워짐", await page.evaluate(
        "!document.querySelector('.ghost') && !document.querySelector('.ins-before') "
        "&& !document.querySelector('.ins-after') && !document.body.classList.contains('dragging')"))

    # ---- 2) 평소에는 꾹 누르기 전에 움직이면 끌기가 아니다 (스크롤·탭과 안 겹침)
    await reset()
    you = await icon("https://m.youtube.com")
    await page.mouse.move(you["x"], you["y"])
    await page.mouse.down()
    await page.mouse.move(you["x"] + 40, you["y"] + 4, steps=4)
    check("빠르게 움직이면 끌기가 시작되지 않음",
          not await page.evaluate("document.body.classList.contains('dragging')"))
    await page.mouse.up()
    check("그냥 움직인 것은 순서를 바꾸지 않음",
          not [c for c in await calls() if c.startswith("reorder:")], await calls())

    # ---- 3) 편집 모드에서는 바로 끌 수 있다 (꾹 누르기 불필요)
    await reset()
    await page.click("#editBtn")
    you, naver = await icon("https://m.youtube.com"), await icon("https://m.naver.com")
    await press_drag(you, (naver["x"] - naver["w"] * 0.8, naver["y"]), hold=0)
    await page.mouse.up()
    check("편집 중에는 바로 끌어서 맨 앞으로",
          "reorder:https://m.youtube.com:0" in await calls(), await calls())
    check("편집 중 끌어도 삭제(−)는 눌리지 않음", await page.evaluate("window.__dials.length") == 5)

    # ---- 4) 겹쳐 놓기: 사이트 → 사이트 = 새 폴더
    await reset()
    naver, you = await icon("https://m.naver.com"), await icon("https://m.youtube.com")
    await press_drag(naver, (you["x"], you["y"]), hold=520)
    check("대상 아이콘 가운데에 오면 폴더 미리보기(링)",
          await page.evaluate("!!document.querySelector('#grid .tile.drop-group')"))
    check("겹쳐 놓을 때는 끼워 넣기 막대를 숨김",
          not await page.evaluate("!!document.querySelector('#grid .ins-before, #grid .ins-after')"))
    await page.mouse.up()
    check("사이트끼리 겹쳐 놓으면 새 폴더로 묶기",
          "group:https://m.naver.com:https://m.youtube.com" in await calls(), await calls())
    check("새 폴더 타일이 그 자리에 생기고 안에 2개(2×2 격자)",
          await badge("folder:폴더") == "2", await badge("folder:폴더"))
    home_names = await names()
    check("두 사이트는 홈에서 빠짐", "네이버" not in home_names and "유튜브" not in home_names, home_names)
    check("새 폴더는 놓은 자리(두 번째 칸)에 생김", home_names == "폴더,읽을거리,구글", home_names)
    check("아래 한 줄 안내: 폴더로 묶었어요",
          "폴더로 묶었어요" in await page.evaluate("document.getElementById('toast').textContent") and
          await page.evaluate("document.getElementById('toast').classList.contains('show')"))

    # ---- 5) 겹쳐 놓기: 사이트 → 폴더 = 그 폴더에 넣기
    await reset()
    google, folder = await icon("https://www.google.com"), await icon("folder:읽을거리")
    await press_drag(google, (folder["x"], folder["y"]), hold=520)
    check("폴더 타일 가운데에 오면 넣기 미리보기",
          await page.evaluate("!!document.querySelector('#grid .tile.drop-into')"))
    await page.mouse.up()
    check("폴더 위에 놓으면 그 폴더에 넣기",
          "group:https://www.google.com:folder:읽을거리" in await calls(), await calls())
    check("폴더 안이 2개로 (2×2 격자에 2칸)", await badge("folder:읽을거리") == "2", await badge("folder:읽을거리"))
    check("아래 한 줄 안내: 폴더에 넣었어요",
          "폴더에 넣었어요" in await page.evaluate("document.getElementById('toast').textContent"))

    # ---- 6) 폴더는 겹쳐 놓기가 안 된다 (순서 이동만)
    await reset()
    folder, naver = await icon("folder:읽을거리"), await icon("https://m.naver.com")
    await press_drag(folder, (naver["x"], naver["y"]), hold=520)
    check("폴더를 끌 때는 폴더 미리보기가 안 뜸",
          not await page.evaluate("!!document.querySelector('#grid .drop-group, #grid .drop-into')"))
    await page.mouse.up()
    check("폴더를 놓으면 순서만 바뀜 (겹쳐 놓기 안 함)",
          not [c for c in await calls() if c.startswith("group:")]
          and [c for c in await calls() if c.startswith("reorder:folder:읽을거리")], await calls())

    # ---- 7) `-` · `+ 추가` · `말로 추가` 에서는 끌기가 시작되지 않는다
    await reset()
    await page.click("#editBtn")
    del_box = await tile_of("#grid .tile .del")
    await page.mouse.move(del_box["x"], del_box["y"])
    await page.mouse.down()
    await page.mouse.move(del_box["x"] + 30, del_box["y"] + 20, steps=4)
    check("− 삭제 버튼을 끌어도 끌기가 시작되지 않음",
          not await page.evaluate("document.body.classList.contains('dragging')"))
    await page.mouse.up()
    await page.click("#editBtn")
    add_box = await tile_of("#grid .add:not(.voice) .icon")
    await page.mouse.move(add_box["x"], add_box["y"])
    await page.mouse.down()
    await page.wait_for_timeout(520)
    await page.mouse.move(add_box["x"] + 30, add_box["y"], steps=3)
    check("`+ 추가` 타일은 꾹 눌러도 끌기가 시작되지 않음",
          not await page.evaluate("document.body.classList.contains('dragging')")
          and not await page.evaluate("!!document.querySelector('.ghost')"))
    await page.mouse.up()
    await page.evaluate("document.getElementById('modal').classList.remove('show')")
    voice_box = await tile_of("#grid .voice .icon")
    await page.mouse.move(voice_box["x"], voice_box["y"])
    await page.mouse.down()
    await page.wait_for_timeout(520)
    await page.mouse.move(voice_box["x"] - 30, voice_box["y"], steps=3)
    check("`말로 추가` 타일도 끌기가 시작되지 않음",
          not await page.evaluate("document.body.classList.contains('dragging')"))
    await page.mouse.up()
    await ctx.close()


# ------------------------------------------------------------------ 1.0.90 둥근 카드·폴더 타일 (커버 화면 잘림)

CARD_DIALS = ("[{n:'읽을거리',t:'folder'},{n:'네이버',u:'https://m.naver.com',f:'읽을거리'},"
              "{n:'유튜브',u:'https://m.youtube.com',f:'읽을거리'},"
              "{n:'구글',u:'https://www.google.com',f:'읽을거리'},"
              "{n:'GitHub',u:'https://github.com',f:'읽을거리'},"
              "{n:'티스토리',u:'https://www.tistory.com',f:'읽을거리'},"
              "{n:'쿠팡',u:'https://m.coupang.com'},{n:'DVDPrime',u:'https://dvdprime.com'},"
              "{n:'업무',t:'folder'},{n:'노션',u:'https://www.notion.so',f:'업무'}]")


async def test_home_cards_1090(browser):
    """1.0.90: 폴더 타일 = 반투명 둥근 네모 안 파비콘 2×2, 추가 창 = 가운데 둥근 카드 + 폴더 칩.
    폴드8 전면 커버 폭(560px)과 더 좁은 360px에서 좌우가 잘리지 않는지(넘침 0) 확인."""
    log("홈 둥근 카드·폴더 타일 (1.0.90 · 커버 폭)")
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_STUB)
    await page.goto("https://home.test/")
    await page.evaluate("window.__dials = " + CARD_DIALS + "; window.refreshDials();")

    # ---- 폴더 타일: 반투명 둥근 네모 + 파비콘 2×2 (최대 4개)
    info = await page.evaluate("""(() => {
        const t = [...document.querySelectorAll('#grid .tile')].filter(e => e.dataset.key === 'folder:읽을거리')[0];
        const icon = t.querySelector('.icon');
        const mini = icon.querySelector('.mini');
        const cells = mini ? [...mini.children] : [];
        const r = icon.getBoundingClientRect();
        const ir = t.getBoundingClientRect();
        const cs = getComputedStyle(icon);
        return {dir: icon.classList.contains('dir'), bg: cs.backgroundColor, radius: cs.borderRadius,
                w: Math.round(r.width), h: Math.round(r.height),
                mini: !!mini, cells: cells.length, imgs: mini ? mini.querySelectorAll('img').length : 0,
                letters: mini ? mini.querySelectorAll('b').length : 0,
                cols: mini ? getComputedStyle(mini).gridTemplateColumns.split(' ').length : 0,
                rows: mini ? getComputedStyle(mini).gridTemplateRows.split(' ').length : 0,
                empty: cells.filter(c => c.classList.contains('e')).length,
                badge: !!icon.querySelector('.count'),
                siteW: Math.round([...document.querySelectorAll('#grid .tile')]
                  .filter(e => !e.dataset.dir && !e.classList.contains('add'))
                  .map(e => e.querySelector('.icon').getBoundingClientRect().width)[0] || 0),
                name: (t.querySelector('.name') || {}).textContent || ''};
      })()""")
    check("폴더 타일이 반투명 둥근 네모 (dir 바탕)", info["dir"] and info["bg"] not in ("rgb(240, 242, 246)",), info)
    check("폴더 타일 크기는 홈의 사이트 타일과 같음 (6열 그리드 그대로)",
          info["w"] == info["siteW"] and info["w"] == info["h"] and info["siteW"] > 0, info)
    check("폴더 안 파비콘 2×2 미니 격자", info["mini"] and info["cols"] == 2 and info["rows"] == 2, info)
    check("미니 격자는 4칸 (안에 5개 중 앞 4개) · 칸마다 파비콘 또는 첫 글자",
          info["cells"] == 4 and info["letters"] == 4, info)
    check("빈 칸 없음 (안에 5개 이상)", info["empty"] == 0, info)
    check("폴더 타일에는 개수 배지를 두지 않음 (파비콘이 내용을 보여 줌)", not info["badge"], info)
    empty_box = await page.evaluate("""(() => {
        const empty = document.createElement('a'); empty.className = 'tile';
        const icon = document.createElement('div'); icon.className = 'icon dir';
        const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
        svg.setAttribute('class', 'vec'); icon.appendChild(svg); empty.appendChild(icon);
        return {mini: !!icon.querySelector('.mini')};
      })()""")
    check("안이 빈 폴더는 폴더 모양(미니 격자 없음)로 그릴 수 있음", empty_box == {"mini": False}, empty_box)

    # ---- 추가 창: 가운데 둥근 카드 + 폴더 칩 (360px·560px 어느 폭에서도 안 잘림)
    for w, h in ((560, 800), (360, 780), (360, 260)):
        await page.set_viewport_size({"width": w, "height": h})
        await page.wait_for_timeout(120)
        await page.evaluate("document.getElementById('modal').classList.add('show')")
        await page.wait_for_timeout(120)
        card = await page.evaluate("""(() => {
            const vw = innerWidth, vh = innerHeight;
            const s = document.querySelector('#modal .sheet');
            const r = s.getBoundingClientRect();
            const cs = getComputedStyle(s);
            const ok = document.getElementById('okBtn').getBoundingClientRect();
            const cancel = document.getElementById('cancelBtn').getBoundingClientRect();
            const chips = [...document.querySelectorAll('#fFolderChips button')].map(b => b.textContent);
            return {vw: vw, vh: vh, left: Math.round(r.left), right: Math.round(r.right),
                    w: Math.round(r.width), radius: cs.borderRadius, maxw: cs.maxWidth,
                    scrollW: document.documentElement.scrollWidth,
                    okW: Math.round(ok.width), cancelW: Math.round(cancel.width),
                    sameRow: Math.abs(ok.top - cancel.top) < 2,
                    okIn: ok.left >= 0 && ok.right <= vw,
                    cancelIn: cancel.left >= 0 && cancel.right <= vw,
                    titleTop: Math.round(document.querySelector('#modal h3').getBoundingClientRect().top),
                    chips: chips};
          })()""")
        check(f"{w}×{h}: 카드가 화면 안에 (좌우 여백 16px)", card["left"] >= 14 and card["right"] <= card["vw"] - 14, card)
        check(f"{w}×{h}: 카드 폭 ≤ 화면폭−32·최대 360", card["w"] <= min(card["vw"] - 32, 360) + 1, card)
        check(f"{w}×{h}: 화면이 가로로 넘치지 않음", card["scrollW"] <= card["vw"], card)
        check(f"{w}×{h}: [취소]·[추가]가 나란히, 둘 다 화면 안", card["sameRow"] and card["okIn"] and card["cancelIn"], card)
        check(f"{w}×{h}: 두 버튼 폭이 비슷함 (50:50)", abs(card["okW"] - card["cancelW"]) <= 2, card)
        check(f"{w}×{h}: 카드 모서리 24px", card["radius"].startswith("24px"), card)
        check(f"{w}×{h}: 넣을 곳 칩 = 홈·읽을거리·업무", card["chips"] == ["홈", "읽을거리", "업무"], card)
        if h < 400:
            check("키보드로 짧아져도 카드 맨 위가 보임", 0 <= card["titleTop"] < 60, card)
        await page.evaluate("document.getElementById('modal').classList.remove('show')")

    # ---- 폴더 칩을 고르면 그 폴더로 담김
    await page.set_viewport_size({"width": 360, "height": 780})
    await page.evaluate("document.getElementById('modal').classList.add('show')")
    await page.wait_for_timeout(100)
    await page.fill("#fName", "경기도청")
    await page.fill("#fUrl", "gg.go.kr")
    await page.click("#fFolderChips button:nth-child(3)")   # 업무
    check("고른 칩만 켜짐", await page.evaluate(
        "[...document.querySelectorAll('#fFolderChips button')].map(b => b.className).join(',')")
        == ",,on", await page.evaluate(
        "[...document.querySelectorAll('#fFolderChips button')].map(b => b.className).join(',')"))
    await page.click("#okBtn")
    saved = await page.evaluate("JSON.parse(window.__saved)")
    item = [x for x in saved if x["n"] == "경기도청"]
    check("추가하면 고른 폴더(f)로 저장", bool(item) and item[0].get("f") == "업무", item)
    check("추가하면 창이 닫힘",
          await page.evaluate("!document.getElementById('modal').classList.contains('show')"))

    # ---- 홈 타일도 좁은 폭에서 안 넘침
    await page.wait_for_timeout(100)
    lay = await page.evaluate("""(() => {
        const g = document.getElementById('grid');
        const gr = g.getBoundingClientRect();
        const icons = [...g.querySelectorAll('.icon')].map(e => e.getBoundingClientRect());
        let out = 0, overlap = 0;
        icons.forEach((a, i) => {
          if (a.left < gr.left - 0.5 || a.right > gr.right + 0.5) out++;
          icons.forEach((b, j) => { if (j > i && Math.abs(a.top - b.top) < 2 && a.right > b.left + 0.5) overlap++; });
        });
        return {out: out, overlap: overlap, scrollW: document.documentElement.scrollWidth, vw: innerWidth};
      })()""")
    check("360px 폭에서도 타일이 그리드 밖으로 넘치지 않음", lay["out"] == 0 and lay["overlap"] == 0, lay)
    check("360px 폭에서도 가로 넘침 없음", lay["scrollW"] <= lay["vw"], lay)
    await ctx.close()


# ------------------------------------------------------------------ 1.0.93: 홈 길게 누르기 · 추가 창

TILE_DIALS_1093 = ("[{n:'네이버',u:'https://www.naver.com'},{n:'유튜브',u:'https://m.youtube.com'},"
                   "{n:'읽을거리',t:'folder'},{n:'구글',u:'https://www.google.com',f:'읽을거리'}]")


async def test_home_long_press_1093(browser):
    """1.0.93 (실기기 피드백): 홈 바로가기를 꾹 눌러도 이미지 메뉴(구글 렌즈·이미지 저장·이미지 주소 복사·
    이미지만 크게 보기)가 끼어들지 않게 — 타일 그림이 손가락을 받지 않는다(pointer-events: none).
    웹뷰 쪽 메뉴 차단은 check_home_long_press_1093(정적) + tests/HomePressCheck.java가 본다."""
    log("홈 타일 길게 누르기 — 이미지 메뉴 막기 (1.0.93)")
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_STUB)
    await page.goto("https://home.test/")
    await page.evaluate("window.__dials = " + TILE_DIALS_1093 + "; window.refreshDials();")
    st = await page.evaluate("""(() => {
        const t = document.querySelector('#grid .tile');
        const icon = t.querySelector('.icon');
        const img = document.createElement('img');
        img.src = 'data:image/gif;base64,R0lGODlhAQABAAAAACw=';
        icon.appendChild(img);
        const cs = getComputedStyle(img);
        const evImg = new MouseEvent('contextmenu', {bubbles: true, cancelable: true});
        img.dispatchEvent(evImg);
        const evName = new MouseEvent('contextmenu', {bubbles: true, cancelable: true});
        t.querySelector('.name').dispatchEvent(evName);
        const dir = [...document.querySelectorAll('#grid .tile')]
          .filter(e => e.dataset.key === 'folder:읽을거리')[0];
        const mini = dir ? dir.querySelector('.mini img') : null;
        return {pe: cs.pointerEvents, drag: cs.webkitUserDrag, userSel: cs.userSelect,
                iconPe: getComputedStyle(icon).pointerEvents,
                tileSel: getComputedStyle(t).userSelect,
                blockedImg: evImg.defaultPrevented, blockedName: evName.defaultPrevented,
                folderPe: mini ? getComputedStyle(mini).pointerEvents : 'no-img'};
      })()""")
    check("타일 그림은 손가락을 받지 않음 (pointer-events: none · 아이콘 칸은 그대로 받음)",
          st["pe"] == "none" and st["iconPe"] == "auto", st)
    check("타일 그림은 끌리지 않음 (-webkit-user-drag: none)", st["drag"] == "none", st)
    check("타일·그림은 글자 선택 없음 (user-select: none)",
          st["userSel"] == "none" and st["tileSel"] == "none", st)
    check("타일 길게 누르기 메뉴는 막힘 (contextmenu 기본 동작 취소) — 그림·이름 둘 다",
          st["blockedImg"] is True and st["blockedName"] is True, st)
    check("폴더 안 파비콘도 손가락을 받지 않음", st["folderPe"] in ("none", "no-img"), st)
    await ctx.close()


async def test_home_modal_1093(browser):
    """1.0.93: 폴드8 전면 커버에서 키보드가 올라온 만큼 화면이 짧아져도(360×260·360×300)
    `+ 추가` 창의 [취소] [추가]가 1px도 잘리지 않고 스크롤 없이 다 보인다.
    카드는 1.0.90보다 컴팩트(패딩 14px 16px · 입력창·칩·버튼 높이 축소)하고,
    짧은 화면에서는 가운데가 아니라 위(8px)에 붙는다."""
    log("추가 창 컴팩트 · 키보드 올라온 화면(360×260·360×300)에서 버튼이 다 보임 (1.0.93)")
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_STUB)
    await page.goto("https://home.test/")
    await page.evaluate("window.__dials = " + TILE_DIALS_1093 + "; window.refreshDials();")
    for w, h in ((360, 260), (360, 300)):
        await page.set_viewport_size({"width": w, "height": h})
        await page.wait_for_timeout(120)
        await page.evaluate("document.getElementById('modal').classList.add('show')")
        await page.wait_for_timeout(120)
        m = await page.evaluate("""(() => {
            const vw = innerWidth, vh = innerHeight;
            const box = document.getElementById('modal');
            const sheet = document.querySelector('#modal .sheet');
            const cs = getComputedStyle(sheet), mb = getComputedStyle(box);
            const sr = sheet.getBoundingClientRect();
            const ok = document.getElementById('okBtn').getBoundingClientRect();
            const ca = document.getElementById('cancelBtn').getBoundingClientRect();
            return {vw: vw, vh: vh,
                    padTop: parseFloat(mb.paddingTop), padBottom: parseFloat(mb.paddingBottom),
                    padLeft: parseFloat(mb.paddingLeft),
                    sheetPad: cs.padding, sheetTop: sr.top, sheetBottom: sr.bottom, sheetH: sr.height,
                    modalScroll: box.scrollHeight, modalClient: box.clientHeight, scrollTop: box.scrollTop,
                    sheetScrolls: sheet.scrollHeight - sheet.clientHeight,
                    okTop: ok.top, okBottom: ok.bottom, caTop: ca.top, caBottom: ca.bottom,
                    okLeft: ok.left, okRight: ok.right, okH: ok.height,
                    inH: document.getElementById('fName').getBoundingClientRect().height,
                    titleTop: document.querySelector('#modal h3').getBoundingClientRect().top,
                    sameRow: Math.abs(ok.top - ca.top) < 1,
                    scrollW: document.documentElement.scrollWidth};
          })()""")
        bottom = m["vh"] - m["padBottom"]   # 창이 실제로 보여 주는 아래 끝
        check(f"{w}×{h}: [추가]가 아래로 1px도 안 잘림", m["okBottom"] <= bottom + 0.5, m)
        check(f"{w}×{h}: [취소]도 위·아래로 안 잘림",
              m["caTop"] >= m["padTop"] - 0.5 and m["caBottom"] <= bottom + 0.5, m)
        check(f"{w}×{h}: 창이 스크롤 없이 다 보임 (창·카드 안 모두)",
              m["modalScroll"] <= m["modalClient"] + 1 and m["scrollTop"] == 0
              and m["sheetScrolls"] <= 1, m)
        check(f"{w}×{h}: 카드가 화면 안에 (아래로도 안 넘침)", m["sheetBottom"] <= m["vh"], m)
        check(f"{w}×{h}: 짧은 화면에서는 카드를 위에 바짝 (↔ 가운데)",
              abs(m["sheetTop"] - m["padTop"]) < 1.5 and abs(m["padTop"] - 8) < 0.5, m)
        check(f"{w}×{h}: [취소]·[추가]가 한 줄에 나란히", m["sameRow"], m)
        check(f"{w}×{h}: 카드가 가로로 안 넘침 (좌우 여백 16px)",
              m["padLeft"] >= 15.5 and m["okLeft"] >= m["padLeft"] - 0.5 and m["scrollW"] <= m["vw"], m)
        check(f"{w}×{h}: 카드가 컴팩트 (패딩 14px 16px · 입력창 ≤ 38 · 버튼 ≤ 42 · 제목 위 ≤ 30)",
              m["sheetPad"] == "14px 16px" and m["inH"] <= 38 and m["okH"] <= 42
              and m["titleTop"] <= 30, m)
        await page.evaluate("document.getElementById('modal').classList.remove('show')")

    # 키보드가 없는 화면에서는 예전처럼 가운데 (짧은 화면 규칙이 큰 화면을 건드리지 않음)
    await page.set_viewport_size({"width": 360, "height": 780})
    await page.wait_for_timeout(120)
    await page.evaluate("document.getElementById('modal').classList.add('show')")
    await page.wait_for_timeout(120)
    big = await page.evaluate("""(() => {
        const box = document.getElementById('modal');
        const sr = document.querySelector('#modal .sheet').getBoundingClientRect();
        return {vh: innerHeight, sheetTop: sr.top, sheetBottom: sr.bottom, sheetH: Math.round(sr.height),
                mid: Math.abs((sr.top + sr.bottom) / 2 - innerHeight / 2)};
      })()""")
    check("키보드가 없으면 카드는 화면 가운데 (컴팩트해서 높이 240 이하)",
          big["mid"] <= 2 and big["sheetH"] <= 240, big)
    await ctx.close()


# ------------------------------------------------------------------ 말로 입력 (voice_fill.js, 1.0.95)

FILL_PAGE = """<!doctype html><html><body>
<form id=f action="/result" onsubmit="window.__sent=1;return false;">
  <input type=search name=q id=q></form>
<p>본문</p></body></html>"""

EDITABLE_PAGE = """<!doctype html><html><body>
<div id=box contenteditable="true" style="min-width:200px;min-height:30px;border:1px solid #000">여기</div>
</body></html>"""

NOFIELD_PAGE = """<!doctype html><html><body><p>입력칸이 없는 페이지</p>
<input type=hidden name=q></body></html>"""


async def test_voice_fill(browser):
    log("말로 입력 — 현재 페이지 입력칸 (1.0.95)")
    ctx, page = await new_page(browser, {"test.local": FILL_PAGE})
    await page.goto("https://test.local/")
    await page.evaluate(js("voice_fill.js"))
    await page.evaluate("window.__ev=[];var e=document.getElementById('q');"
                        "['input','change'].forEach(function(n){e.addEventListener(n,function(){__ev.push(n)})})")
    r = await page.evaluate("__mybFill('아이유', false)")
    check("입력만: 값이 들어감", await page.evaluate("document.getElementById('q').value") == "아이유", r)
    check("입력만: input 이벤트를 보냄 (사이트가 값이 바뀐 걸 앎)",
          await page.evaluate("__ev.indexOf('input') >= 0"), await page.evaluate("__ev"))
    check("입력만: 검색(제출)은 하지 않음", await page.evaluate("!window.__sent"))
    check("'ok'를 돌려줌", r == "ok", r)
    await page.evaluate("__mybFill('생수', true)")
    check("검색: 값이 바뀌고 form을 제출", await page.evaluate("document.getElementById('q').value") == "생수"
          and await page.evaluate("!!window.__sent"))
    await ctx.close()

    # React·유튜브처럼 값 setter를 인스턴스에 덮어쓴 페이지: 프로토타입 setter로 넣어야 화면 값이 바뀐다
    ctx, page = await new_page(browser, {"react.local": FILL_PAGE})
    await page.goto("https://react.local/")
    await page.evaluate("""(function(){
        var e=document.getElementById('q');
        window.__inst=0;
        Object.defineProperty(e,'value',{configurable:true,get:function(){return this.__v||''},
          set:function(v){window.__inst++;this.__v=v}});
      })()""")
    await page.evaluate(js("voice_fill.js"))
    await page.evaluate("__mybFill('아이유', true)")
    real = await page.evaluate("Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value')"
                               ".get.call(document.getElementById('q'))")
    check("React처럼 el.value를 덮어써도 진짜 값이 들어감", real == "아이유", real)
    check("인스턴스 setter를 거치지 않음 (프로토타입 setter)",
          await page.evaluate("window.__inst") == 0, await page.evaluate("window.__inst"))
    await ctx.close()

    # contenteditable
    ctx, page = await new_page(browser, {"edit.local": EDITABLE_PAGE})
    await page.goto("https://edit.local/")
    await page.evaluate(js("voice_fill.js"))
    await page.evaluate("__mybFill('안녕', false)")
    check("contenteditable에도 글자가 들어감",
          await page.evaluate("document.getElementById('box').textContent") == "안녕")
    await ctx.close()

    # 칸이 없으면 'nosearch' (자바는 검색엔진으로 넘어감)
    ctx, page = await new_page(browser, {"none.local": NOFIELD_PAGE})
    await page.goto("https://none.local/")
    await page.evaluate(js("voice_fill.js"))
    check("입력칸이 없으면 'nosearch'", await page.evaluate("__mybFill('아이유', true)") == "nosearch")
    check("숨은 input은 쓰지 않음",
          await page.evaluate("document.querySelector('input[type=hidden]').value") == "")
    await ctx.close()


# ------------------------------------------------------------------ 웹페이지 다크 모드 (1.0.106)

DARK_PAGE = """<!doctype html><html><head><style>body{background:#fff;color:#111}</style></head>
<body><h1 id=h>제목</h1><p id=p>본문 글자</p>
<img id=im alt="" src="data:image/gif;base64,R0lGODlhAQABAAAAACw=" width=40 height=40>
<video id=v width=40 height=40></video>
<div id=bg style="background-image:url(data:image/gif;base64,R0lGODlhAQABAAAAACw=)">배경 그림</div></body></html>"""


def css_of(sel, prop):
    return ("getComputedStyle(document.querySelector(%r)).getPropertyValue(%r)" % (sel, prop))


async def test_web_dark(browser):
    log("웹페이지 다크 모드 (web_dark.js)")
    ctx, page = await new_page(browser, {"site.local": DARK_PAGE})
    await page.goto("https://site.local/")
    await page.evaluate(js("web_dark.js"))

    # 끈 상태: 아무것도 안 바뀜
    check("끈 상태에서는 html에 필터가 없음",
          await page.evaluate(css_of("html", "filter")) == "none",
          await page.evaluate(css_of("html", "filter")))

    await page.evaluate("__mybWebDark(true)")
    check("켜면 html에 거꾸로 필터 (invert 0.92 + hue-rotate)",
          "invert(0.92)" in (await page.evaluate(css_of("html", "filter")))
          and "hue-rotate(180deg)" in (await page.evaluate(css_of("html", "filter"))),
          await page.evaluate(css_of("html", "filter")))
    check("사진·영상은 원래 색으로 되돌림 (invert 1)",
          "invert(1)" in (await page.evaluate(css_of("#im", "filter")))
          and "invert(1)" in (await page.evaluate(css_of("#v", "filter")))
          and "invert(1)" in (await page.evaluate(css_of("#bg", "filter"))),
          (await page.evaluate(css_of("#im", "filter")))
          + " / " + (await page.evaluate(css_of("#v", "filter"))))
    check("글자는 필터를 안 받아 바탕과 함께 뒤집힘 (본문 p는 filter none)",
          await page.evaluate(css_of("#p", "filter")) == "none",
          await page.evaluate(css_of("#p", "filter")))
    check("스타일은 한 장만 (id=myb-web-dark-style) · 확인 함수 true",
          await page.evaluate("document.querySelectorAll('#myb-web-dark-style').length") == 1
          and await page.evaluate("__mybWebDarkInfo()") is True)

    # 두 번 켜고 스크립트를 또 넣어도 한 장만
    await page.evaluate("__mybWebDark(true)")
    await page.evaluate(js("web_dark.js"))
    await page.evaluate("__mybWebDark(true)")
    check("두 번 넣어도 하나만 돎 (스타일 한 장)",
          await page.evaluate("document.querySelectorAll('#myb-web-dark-style').length") == 1,
          await page.evaluate("document.querySelectorAll('#myb-web-dark-style').length"))

    # 페이지 안에서 새로 그려도 그대로
    await page.evaluate("document.body.appendChild(document.createElement('p')).textContent='새 글';")
    check("페이지에 글이 늘어나도 필터 유지",
          "invert" in (await page.evaluate(css_of("html", "filter"))))

    # 끄면 바로 풀림 (페이지를 다시 읽지 않음)
    await page.evaluate("__mybWebDark(false)")
    check("끄면 스타일을 지워 바로 원래대로",
          await page.evaluate(css_of("html", "filter")) == "none"
          and await page.evaluate("__mybWebDarkInfo()") is False
          and await page.evaluate("document.querySelectorAll('#myb-web-dark-style').length") == 0)
    check("끈 뒤에도 글자는 그대로 읽힘",
          await page.evaluate("document.getElementById('p').textContent") == "본문 글자")
    await ctx.close()


# ------------------------------------------------------------------ 앱 복원 뒤 홈 바로가기 (1.0.113)

# 앱이 복원·RELOAD_URL로 홈을 열 때 currentUrl이 아직 ""인 동안의 브리지를 그대로 흉내 낸다 —
# Bridge.getDials는 홈일 때만 바로가기를 돌려주므로 그동안은 '[]' (그래서 홈이 텅 비어 보였다).
HOME_RESTORE_STUB = """window.__dials = [{n:'네이버', u:'https://m.naver.com'},
  {n:'유튜브', u:'https://m.youtube.com'}];
window.__appHome = false;
window.MyBrowser = {
  getTheme: function () { return '#3D5AFE'; },
  getDials: function () { return window.__appHome ? JSON.stringify(window.__dials) : '[]'; },
  saveDials: function () {}, blockedTotal: function () { return 0; },
  engineName: function () { return '네이버'; }, searchUrl: function (q) { return q; },
  openShield: function () {}, openShortcutFolder: function () {}, voiceShortcut: function () {}
};"""


def home_redraw_js():
    """앱이 홈에 보내는 '다시 그리기' 스크립트 — HomeRestore.REDRAW_JS와 같은 글자여야 함"""
    import re
    src = (ROOT / "app/src/main/java/com/hsh/mybrowser/HomeRestore.java").read_text(encoding="utf-8")
    return re.search(r'REDRAW_JS\s*=\s*"([^"]*)"', src).group(1)


async def test_home_dials_restore_1113(browser):
    """1.0.113 (사용자 제보 45544): 앱을 다시 열면 홈 바로가기가 텅 빈 화면.
    복원 직후 currentUrl이 아직 ""라 홈 스크립트의 첫 getDials가 []를 받았기 때문 —
    앱이 currentUrl을 먼저 맞추고(onCreate), 그래도 놓쳤으면 onPageFinished가 다시 그리라고 보낸다."""
    log("앱 복원 뒤 홈 바로가기 되살리기 (1.0.113)")
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_RESTORE_STUB)
    await page.goto("https://home.test/")
    n = await page.evaluate("document.querySelectorAll('#grid .tile:not(.add)').length")
    check("앱이 홈 주소를 맞추기 전에는 바로가기가 빈 화면 (문제 재현)", n == 0, n)
    check("그때도 '+ 추가'·'말로 추가' 칸은 있음",
          await page.evaluate("document.querySelectorAll('#grid .tile.add').length") == 2)

    # 앱이 currentUrl을 홈으로 맞춘 뒤(onCreate 복원 줄) — 여기서는 onPageFinished의 두 번째 그물만 확인
    await page.evaluate("window.__appHome = true")
    await page.evaluate(home_redraw_js())
    await page.wait_for_timeout(50)
    n = await page.evaluate("document.querySelectorAll('#grid .tile:not(.add)').length")
    names = await page.evaluate("[...document.querySelectorAll('#grid .tile:not(.add) .name')]"
                                ".map(e => e.textContent).join(',')")
    check("다시 그리라고 하면 바로가기가 채워짐", n == 2, n)
    check("담아 둔 이름·순서 그대로", names == "네이버,유튜브", names)

    # 이미 그려진 홈이면 다시 그리지 않는다 (편집·끌기 중이던 화면을 건드리지 않게)
    await page.evaluate("document.querySelector('#grid .tile').dataset.mark = 'keep'")
    await page.evaluate(home_redraw_js())
    check("이미 타일이 있으면 그대로 둠 (다시 그리지 않음)",
          await page.evaluate("document.querySelector('#grid .tile').dataset.mark") == "keep")
    await ctx.close()

    # 홈 JS에 다시 그리기 함수가 있는지 (앱이 부르는 이름)
    ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
    await ctx.add_init_script(HOME_RESTORE_STUB)
    await page.goto("https://home.test/")
    check("홈이 window.refreshDials를 내놓음",
          await page.evaluate("typeof window.refreshDials") == "function")
    await ctx.close()


# ---------------------------------------------------------------- 사진 글 터치 번쩍임 제거 (tap_highlight.js, 2.0.25)

TAP_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><a id=img href="#"><img id=i src="/icon.png" width=80 height=40></a>
<a id=txt href="#">글 링크</a><div id=box style="width:200px;height:60px"></div></body></html>"""


async def test_tap_highlight(browser):
    log("사진 글 터치 번쩍임 제거 (tap_highlight.js)")
    ctx, page = await new_page(browser, {"news.test": TAP_PAGE})
    await page.goto("https://news.test/")
    await page.evaluate(js("tap_highlight.js"))
    await page.wait_for_timeout(100)
    s = await page.evaluate("""() => {
        var i = getComputedStyle(document.getElementById('i'));
        var a = getComputedStyle(document.getElementById('img'));
        var t = getComputedStyle(document.getElementById('txt'));
        var b = getComputedStyle(document.getElementById('box'));
        return { img: i.webkitTapHighlightColor, link: a.webkitTapHighlightColor,
                 text: t.webkitTapHighlightColor, box: b.webkitTapHighlightColor,
                 n: document.querySelectorAll('#myb-tap-highlight').length }; }""")
    clear = ("rgba(0, 0, 0, 0)", "transparent")
    check("이미지는 번쩍이지 않는다 (투명)", s["img"] in clear, s)
    check("이미지 링크(a:has(img))도 번쩍이지 않는다", s["link"] in clear, s)
    check("일반 글 링크의 눌림 표시는 그대로 (전체 요소에 걸지 않았다)", s["text"] not in clear, s)
    check("이미지도 링크도 아닌 칸은 그대로", s["box"] not in clear, s)
    check("스타일 한 장만 들어간다", s["n"] == 1, s)
    await page.evaluate(js("tap_highlight.js"))
    await page.wait_for_timeout(50)
    check("두 번 넣어도 한 장", await page.evaluate("document.querySelectorAll('#myb-tap-highlight').length") == 1)
    await ctx.close()


async def test_home_theme_2072(browser):
    """홈 테마 이름표 (2.0.72) — 화이트·다크·누아르, 예전 앱(getUiTheme 없음)·모르는 값은 다크/화이트로.
    누아르는 파비콘 그림을 건드리지 않고 칸 바깥 은색 고리만 (그림 크기·흰 바탕 그대로)."""
    log("홈 테마 이름표 (2.0.72 누아르)")
    cases = [("noir", True, "noir"), ("dark", True, "dark"), ("light", False, "light"),
             (None, True, "dark"), (None, False, "light"), ("purple", True, "dark")]
    for key, dark, want in cases:
        ctx, page = await new_page(browser, {"home.test": HOME_PAGE})
        stub = HOME_STUB + "window.MyBrowser.getDark = function () { return " + ("true" if dark else "false") + "; };"
        if key is not None:
            stub += "window.MyBrowser.getUiTheme = function () { return '" + key + "'; };"
        await ctx.add_init_script(stub)
        await page.goto("https://home.test/")
        got = await page.evaluate("document.documentElement.getAttribute('data-theme')")
        check("getUiTheme=" + str(key) + " · 다크=" + str(dark) + " → data-theme " + want, got == want, got)
        if want == "noir":
            await page.evaluate("window.__dials = [{n:'유튜브',u:'https://m.youtube.com'}]; window.refreshDials();")
            st = await page.evaluate("""() => { var b = getComputedStyle(document.body);
                var i = document.querySelector('#grid .tile:not(.add) .icon');
                var c = getComputedStyle(i);
                return { bg: b.backgroundColor, img: b.backgroundImage.indexOf('repeating-linear-gradient') >= 0,
                         ring: c.boxShadow, w: i.getBoundingClientRect().width, r: c.borderRadius,
                         addRing: getComputedStyle(document.querySelector('#grid .add .icon')).boxShadow }; }""")
            check("누아르 바탕 #0B0B0B + 가죽결 줄무늬", st["bg"] == "rgb(11, 11, 11)" and st["img"], st)
            check("바로가기 칸에 은색 고리 (box-shadow)", "141, 141, 141" in st["ring"], st)
            check("칸 크기·모서리는 그대로 (사이트 아이콘 모양 유지)", st["w"] >= 44 and st["r"] != "2px", st)
            check("'추가' 점선 칸에는 고리 없음", st["addRing"] in ("none", ""), st)
        await ctx.close()


# 이 묶음의 테스트 (원래 순서)
TESTS = [test_tap_highlight, test_naver, test_text, test_force_zoom, test_home, test_home_drag, test_home_cards_1090,
         test_home_long_press_1093, test_home_modal_1093, test_voice_fill, test_web_dark,
         test_home_theme_2072, test_home_dials_restore_1113]
