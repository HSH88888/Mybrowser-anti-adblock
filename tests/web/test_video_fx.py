"""웹페이지 스크립트 테스트 — 영상 화질 개선. 진입점: python3 tests/run_tests.py video_fx"""
from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


# ------------------------------------------------------------------ 영상 화질 개선 (video_fx.js)

FX_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><p>영상 페이지</p>
<video id=v src="/v.webm" muted loop playsinline style="width:320px;height:180px;filter:blur(0px)"></video>
<div style="height:3000px"></div></body></html>"""

FX_ON = "{on:1,nz:50,sp:40,ct:25,sa:30}"   # 2.0.63 새 칸 (노이즈·선명도·대비·채도)


async def test_video_fx(browser):
    log("화질 색감 조절 (video_fx.js, 2.0.63 — 예전 화질 개선)")
    ctx, page = await new_page(browser, {"fx.test": FX_PAGE})
    await page.goto("https://fx.test/")
    await page.evaluate("document.getElementById('v').play()")
    await page.wait_for_timeout(300)
    await page.evaluate(js("video_fx.js") + "__mybFx(" + FX_ON + ")")
    await page.wait_for_timeout(200)
    f = await page.evaluate("document.getElementById('v').style.filter")
    check("켜면 영상에 대비·채도·선명도 filter (원래 filter 뒤에)", f.startswith("blur(0px) contrast(1.250) saturate(1.300) url(") or
          (f.startswith("blur(0px) contrast(1.25) saturate(1.3) url(")), f)
    check("선명하게 SVG 필터가 문서에 생김", await page.evaluate("!!document.getElementById('myb-fx-sharp')"))
    st = await page.evaluate("""() => { var v = document.getElementById('v').getBoundingClientRect();
        var g = document.getElementById('myb-fx-grain'), s = document.getElementById('myb-fx-scan'), d = document.getElementById('myb-fx-grid');
        if (!g) return null; var r = g.getBoundingClientRect();
        return {gd: getComputedStyle(g).display, sd: s ? 'x' : 'gone', dd: d ? 'x' : 'gone',
          pe: getComputedStyle(g).pointerEvents, blend: getComputedStyle(g).mixBlendMode,
          inside: r.left >= v.left - 1 && r.top >= v.top - 1 && r.right <= v.right + 1 && r.bottom <= v.bottom + 1 && r.width > 50}; }""")
    check("노이즈 층이 영상 위에 보임 · 가로줄·격자 층은 없음 (2.0.63에 뺌)", st and st["gd"] == "block" and st["sd"] == "gone" and st["dd"] == "gone", st)
    check("층은 터치를 통과 + overlay 섞기", st and st["pe"] == "none" and st["blend"] == "overlay", st)
    check("층이 영상 칸 안에 맞춰짐", st and st["inside"], st)
    # 스크롤하면 층도 따라감
    await page.evaluate("window.scrollTo(0, 60)")
    await page.wait_for_timeout(150)
    top = await page.evaluate("[document.getElementById('v').getBoundingClientRect().top, document.getElementById('myb-fx-grain').getBoundingClientRect().top]")
    check("스크롤하면 층이 영상을 따라감", top[1] >= top[0] - 1 and top[1] < top[0] + 120, top)
    await page.evaluate("window.scrollTo(0, 0)")
    # 원본 보기
    await page.evaluate("__mybFxCompare(true)")
    await page.wait_for_timeout(100)
    c = await page.evaluate("[document.getElementById('v').style.filter, getComputedStyle(document.getElementById('myb-fx-grain')).display]")
    check("원본 보기 → filter 원래대로·층 숨김", c[0] == "blur(0px)" and c[1] == "none", c)
    await page.evaluate("__mybFxCompare(false)")
    await page.wait_for_timeout(100)
    c = await page.evaluate("[document.getElementById('v').style.filter, getComputedStyle(document.getElementById('myb-fx-grain')).display]")
    check("원본 보기 끝 → 다시 효과", "contrast(" in c[0] and c[1] == "block", c)
    # 두 번 넣어도 하나
    await page.evaluate(js("video_fx.js") + "__mybFx(" + FX_ON + ")")
    await page.wait_for_timeout(100)
    cnt = await page.evaluate("[document.querySelectorAll('#myb-fx-grain').length, document.querySelectorAll('#myb-fx-sharp').length, (document.getElementById('v').style.filter.match(/contrast/g)||[]).length]")
    check("두 번 넣어도 층·필터 하나", cnt == [1, 1, 1], cnt)
    # 세기 바꾸기
    await page.evaluate("__mybFx({on:1,ct:25})")
    await page.wait_for_timeout(100)
    c = await page.evaluate("[document.getElementById('v').style.filter, !!document.getElementById('myb-fx-grain') && getComputedStyle(document.getElementById('myb-fx-grain')).display]")
    check("막대 바꾸면 바로 적용 (선명도·노이즈 0 → 빠짐)", "url(" not in c[0] and "contrast(1.25)" in c[0] and c[1] in (False, "none"), c)
    # 영상이 화면 밖이면 층 숨김
    await page.evaluate("__mybFx(" + FX_ON + ")")
    await page.evaluate("window.scrollTo(0, 1500)")
    await page.wait_for_timeout(400)
    c = await page.evaluate("getComputedStyle(document.getElementById('myb-fx-grain')).display")
    check("영상이 화면에 없으면 층 숨김", c == "none", c)
    await page.evaluate("window.scrollTo(0, 0)")
    await page.wait_for_timeout(400)
    # 끄면 원래대로
    await page.evaluate("__mybFx({on:0})")
    c = await page.evaluate("[document.getElementById('v').style.filter, document.querySelectorAll('[id^=myb-fx]').length]")
    check("끄면 원래 filter 복원 + 층·SVG 모두 치움", c == ["blur(0px)", 0], c)
    await page.wait_for_timeout(400)
    c = await page.evaluate("document.getElementById('v').style.filter")
    check("끈 뒤엔 다시 건드리지 않음", c == "blur(0px)", c)
    await ctx.close()

    # 영상 없는 페이지
    ctx, page = await new_page(browser, {"news.test": HASV_PAGE})
    await page.goto("https://news.test/")
    await page.evaluate(js("video_fx.js") + "__mybFx(" + FX_ON + ")")
    await page.wait_for_timeout(300)
    c = await page.evaluate("Array.from(document.querySelectorAll('[id^=myb-fx-g],[id^=myb-fx-s]')).filter(e => e.tagName === 'DIV' && getComputedStyle(e).display !== 'none').length")
    check("영상 없는 페이지 → 보이는 층 없음", c == 0, c)
    # 나중에 영상이 생기면 (인스타 넘김 등) 따라 붙음
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'late'; v.src = '/v.webm'; v.muted = true;
        v.style.cssText = 'width:300px;height:200px'; document.body.prepend(v); v.play(); }""")
    await page.wait_for_timeout(600)
    c = await page.evaluate("[document.getElementById('late').style.filter, getComputedStyle(document.getElementById('myb-fx-grain')).display]")
    check("나중에 생긴 영상에도 효과", "contrast(" in c[0] and c[1] == "block", c)
    await ctx.close()


# ---------------------------------------------------------------- 감마·색온도·틴트·빨강초록파랑 (2.0.63)

async def test_video_fx_grade(browser):
    """2.0.63 — 화질 색감 조절의 새 칸: 감마·빨강초록파랑 양은 SVG feComponentTransfer, 색온도는 빨강↑파랑↓. Trusted Types CSP."""
    log("화질 색감 조절 — 감마·색온도·빨강초록파랑 (2.0.63)")
    ctx, page = await new_page(browser, {"fx.test": FX_PAGE},
                               headers={"Content-Security-Policy": "require-trusted-types-for 'script'"})
    await page.goto("https://fx.test/")
    await page.evaluate("document.getElementById('v').play()")
    await page.wait_for_timeout(300)
    await page.evaluate(js("video_fx.js") + "__mybFx({on:1,gm:50,tp:50,r:10})")
    await page.wait_for_timeout(300)
    st = await page.evaluate("""() => { var f = document.querySelectorAll('#myb-fx-grade feFuncR, #myb-fx-grade feFuncG, #myb-fx-grade feFuncB');
      return {filter: document.getElementById('v').style.filter, n: f.length, ns: f.length ? f[0].namespaceURI : '',
        amp: Array.from(f).map(e => +e.getAttribute('amplitude')), ex: f.length ? +f[0].getAttribute('exponent') : 0}; }""")
    check("감마·색은 SVG 필터 하나(#myb-fx-grade, createElementNS)", st["n"] == 3 and st["ns"] == "http://www.w3.org/2000/svg"
          and "url(" in st["filter"] and "myb-fx-grade" in st["filter"], st)
    check("감마 +50 → 지수 0.5 (중간 밝기 올림)", abs(st["ex"] - 0.5) < 0.001, st)
    check("색온도 +50·빨강 +10 → 빨강 1.4 · 초록 1 · 파랑 0.7", abs(st["amp"][0] - 1.4) < 0.001 and abs(st["amp"][1] - 1) < 0.001
          and abs(st["amp"][2] - 0.7) < 0.001, st)
    await page.evaluate("__mybFx({on:1,br:-20,sa:-100})")
    await page.wait_for_timeout(300)
    f = await page.evaluate("document.getElementById('v').style.filter")
    check("밝기 −20·채도 −100 → brightness(0.8) saturate(0) · 그레이드 필터 빠짐", "brightness(0.8)" in f and "saturate(0)" in f
          and "myb-fx-grade" not in f, f)
    await page.evaluate("__mybFx({on:1,br:999,sa:-500})")
    await page.wait_for_timeout(300)
    f = await page.evaluate("document.getElementById('v').style.filter")
    check("범위 밖 값은 끝값으로 (밝기 +50 → 1.5, 채도 −100 → 0)", "brightness(1.5)" in f and "saturate(0)" in f, f)
    await page.evaluate("__mybFx({on:0})")
    await page.wait_for_timeout(200)
    c = await page.evaluate("[document.getElementById('v').style.filter, document.querySelectorAll('[id^=myb-fx]').length]")
    check("끄면 원래 filter 복원 + SVG·층 모두 치움", c == ["blur(0px)", 0], c)
    await ctx.close()


# ------------------------------------------------------------------ 화질 필터 (video_filter.js, 2.0.61)

FLT_STATE = """() => { var v = document.getElementById('v'), L = document.getElementById('myb-filter-layer');
  var vr = v.getBoundingClientRect(), r = L ? L.getBoundingClientRect() : null;
  return {f: v.style.filter, has: !!L, n: L ? L.children.length : 0, d: L ? getComputedStyle(L).display : 'x',
    pe: L ? getComputedStyle(L).pointerEvents : 'x', stamp: !!(L && L.querySelector('.myb-flt-stamp')),
    inside: !!r && r.width > 50 && r.left >= vr.left - 1 && r.top >= vr.top - 1 && r.right <= vr.right + 1 && r.bottom <= vr.bottom + 1}; }"""


async def test_video_filter(browser):
    """2.0.61 — 화질 필터: 영상 filter에 제 몫만 덧붙이고, 화질 개선과 같이 켜도 끝없이 늘지 않는다. Trusted Types CSP."""
    log("화질 필터 (2.0.61 · video_filter.js)")
    ctx, page = await new_page(browser, {"fx.test": FX_PAGE},
                               headers={"Content-Security-Policy": "require-trusted-types-for 'script'"})
    await page.goto("https://fx.test/")
    await page.evaluate("document.getElementById('v').play()")
    await page.wait_for_timeout(300)
    await page.evaluate(js("video_filter.js") + "__mybFilter(1)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("80년대 비디오: 원래 filter 뒤에 색이 붙음 (2.0.62 덜 진하게)",
          st["f"].startswith("blur(0px) saturate(1.25)") and "sepia(0.1)" in st["f"] and "blur(0.8px)" in st["f"], st)
    check("80년대 비디오: 겹친 층(노이즈·옅은 줄·트래킹 띠·비네트·글씨)이 영상 칸 안, 터치 통과",
          st["has"] and st["d"] == "block" and st["n"] == 5 and st["stamp"] and st["pe"] == "none" and st["inside"], st)
    # 2.0.62: 노이즈가 움직인다 (자리가 바뀜)
    p1 = await page.evaluate("document.querySelector('#myb-filter-layer .myb-flt-grain').style.backgroundPosition")
    await page.wait_for_timeout(200)
    p2 = await page.evaluate("document.querySelector('#myb-filter-layer .myb-flt-grain').style.backgroundPosition")
    check("80년대 비디오: 테이프 노이즈가 움직임 (멈춘 얼룩 아님)", p1 != p2 and p2 != "", [p1, p2])
    # 2.0.62: 강도 — 50%면 색이 절반만, 층은 반투명 / 0%면 색·층 없음
    await page.evaluate("__mybFilter(1, 50)")
    await page.wait_for_timeout(300)
    half = await page.evaluate("[document.getElementById('v').style.filter, getComputedStyle(document.getElementById('myb-filter-layer')).opacity]")
    check("강도 50%: saturate 1.125·층 투명도 0.5", "saturate(1.125)" in half[0] and "saturate(1.25)" not in half[0]
          and abs(float(half[1]) - 0.5) < 0.01, half)
    await page.evaluate("__mybFilter(1, 0)")
    await page.wait_for_timeout(300)
    zero = await page.evaluate("[document.getElementById('v').style.filter, getComputedStyle(document.getElementById('myb-filter-layer')).display]")
    check("강도 0%: 색 없음·층 숨김 (원래 filter만)", zero[0] == "blur(0px)" and zero[1] == "none", zero)
    await page.evaluate("__mybFilter(1, 150)")
    await page.wait_for_timeout(300)
    big = await page.evaluate("document.getElementById('v').style.filter")
    check("강도 150%: 더 진하게 (saturate 1.375)", "saturate(1.375)" in big, big)
    await page.evaluate("__mybFilter(9)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("깨끗한 흑백 (2.0.62): 흑백 색만, 겹친 층 없음 (알갱이 없음)", "grayscale(1)" in st["f"] and "contrast(1.05)" in st["f"]
          and st["n"] == 0, st)
    await page.evaluate("__mybFilter(10)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("영화관 필름 (2.0.62): 깊은 대비 + 층 4장(알갱이·번짐·비네트·깜빡임)", "contrast(1.12)" in st["f"] and st["n"] == 4, st)
    await page.evaluate("__mybFilter(7)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("80년대 미국 영화 (2.0.62): 따뜻한 색 + 층 4장", "sepia(0.22)" in st["f"] and st["n"] == 4, st)
    await page.evaluate("__mybFilter(8)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("80년대 드라마 (2.0.62): 부드러운 색 + 층 3장", "contrast(0.86)" in st["f"] and "blur(0.7px)" in st["f"] and st["n"] == 3, st)
    await page.evaluate("__mybFilter(6)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("흑백으로 바꾸면 앞 필터 몫은 빠지고 흑백만", "grayscale(1)" in st["f"] and "saturate(1.5)" not in st["f"]
          and st["n"] == 1 and not st["stamp"], st)
    # 화질 개선과 같이 — 1초 동안 filter 글자가 늘어나지 않아야 한다 (서로 '원래 값'으로 삼아 덧붙이던 위험)
    await page.evaluate(js("video_fx.js") + "__mybFx(" + FX_ON + ")")
    await page.wait_for_timeout(400)
    f1 = await page.evaluate("document.getElementById('v').style.filter")
    await page.wait_for_timeout(1000)
    f2 = await page.evaluate("document.getElementById('v').style.filter")
    check("화질 개선과 같이 켜도 filter가 그대로 (끝없이 늘지 않음)", f1 == f2 and f1.count("grayscale(1)") == 1
          and "url(" in f1, [f1, f2])
    await page.evaluate("__mybFx({on:0})")
    await page.wait_for_timeout(300)
    f3 = await page.evaluate("document.getElementById('v').style.filter")
    check("화질 개선을 꺼도 필터는 남음", "grayscale(1)" in f3 and "url(" not in f3, f3)
    await page.evaluate("__mybFilter(0)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("원본으로: 필터 몫·층 모두 걷힘, 원래 filter는 남음", st["f"] == "blur(0px)" and not st["has"], st)
    await page.evaluate(js("video_filter.js") + "__mybFilter(3)")
    await page.wait_for_timeout(300)
    st = await page.evaluate(FLT_STATE)
    check("두 번 넣어도 하나 · 다시 켜면 폴라로이드", "saturate(0.65)" in st["f"] and st["f"].count("sepia(0.18)") == 1
          and await page.evaluate("document.querySelectorAll('#myb-filter-layer').length") == 1, st)
    await ctx.close()

# 이 묶음의 테스트 (원래 순서)
TESTS = [test_video_fx, test_video_fx_grade, test_video_filter]
