"""웹페이지 스크립트 테스트 — 번역 모드. 진입점: python3 tests/run_tests.py translate"""
from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


TR_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="font:18px sans-serif;margin:20px">
<h1 id=cap><span>A dazzling aerial battle and robot transformation.</span><br><span>A fighter jet engages in an
intense dogfight with an <b>alien aircraft</b> and then transforms into a robot.</span><br><br>
<a href="#x" id=tag>#dreamina</a><br><a href="#y">@dreamina_ai</a></h1>
<p>11월 10일 오리지널 오디오</p>
<p id=kr><a href="#u">bodyfriend.official</a> 💸바디프랜드 안마의자가 100만원대?!</p>
<div style="white-space:pre-line">Great shot of the sky
Another line without a period</div>
<p><a id=lk href="#gone" onclick="window.__linkClicked=1">Read the full story here. It is great!</a></p>
<p>팔로우 · 더 보기</p>
<div style="height:1500px"></div><p id=far>This sentence lives far below the screen.</p><div style="height:1500px"></div>
</body></html>"""

LANG_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="font:16px sans-serif;margin:10px">
<p id=ko>오늘은 날씨가 정말 좋아서 산책을 했다.</p>
<p id=fr>Je pense que c'est une très bonne idée pour nous.</p>
<p id=zh>今天天气很好，我们去公园散步吧。明天我们再见面！</p>
<p id=ja>今日はとても良い天気ですね。</p>
<p id=es>El perro está en la casa con los niños.</p>
<p id=de>Ich glaube, das ist eine gute Idee für uns.</p>
<p id=ru>Это очень хорошая идея для нас.</p>
<p id=en>The weather is really nice today.</p>
</body></html>"""

TR_MOCK = "window.__picked=[];window.MyBrowser={translatePick:function(t,l){window.__picked.push([t,l])}}"
HL_SIZES = ("(function(){var o={};['en','ko','zh','ja','fr','es','de','ru','x','pick'].forEach(function(l){"
            "var h=CSS.highlights.get('myb-tr-'+l);o[l]=h?h.size:0});return o})()")


async def click_on(page, sel, dx=None):
    box = await page.evaluate("(function(){var b=document.querySelector('%s').getBoundingClientRect();"
                              "return [b.left,b.top,b.width,b.height]})()" % sel)
    await page.mouse.click(box[0] + (dx if dx is not None else box[2] / 2), box[1] + box[3] / 2)


async def test_translate(browser):
    log("번역 모드 (문장 고르기)")
    ctx, page = await new_page(browser, {"instagram.com": TR_PAGE})
    await page.goto("https://www.instagram.com/")
    await page.evaluate(TR_MOCK)
    await page.evaluate(js("translate_pick.js"))
    n = await page.evaluate("__mybTr(true)")
    sizes = await page.evaluate(HL_SIZES)
    check("문장만 찾음 (해시태그·아이디·날짜·메뉴 글 제외)", n == 7 and sizes["en"] == 6 and sizes["ko"] == 1,
          (n, sizes))
    check("글자 자체에 칠함 (겹친 층 안 씀 → 스크롤해도 안 어긋남)",
          await page.evaluate("!document.getElementById('__myb_tr_layer')"))
    await click_on(page, "#cap b")
    picked = await page.evaluate("window.__picked")
    check("누른 문장을 통째로 언어와 함께 보냄", picked == [["A fighter jet engages in an intense dogfight with an alien "
                                              "aircraft and then transforms into a robot.", "en"]], picked)
    await click_on(page, "#lk", 20)
    check("링크 속 문장을 눌러도 링크로 안 넘어감",
          await page.evaluate("!window.__linkClicked && location.hash===''"), await page.evaluate("location.hash"))
    check("링크 문장도 보냄", (await page.evaluate("window.__picked"))[-1][0] == "Read the full story here.")
    await click_on(page, "#kr", 200)
    last = (await page.evaluate("window.__picked"))[-1]
    check("한국어 문장은 'ko'로 보냄", last[1] == "ko" and "안마의자가" in last[0], last)
    await click_on(page, "#tag", 5)
    check("문장이 아닌 곳은 평소처럼 눌림", await page.evaluate("location.hash") == "#x")
    check("고른 문장만 노랗게", (await page.evaluate(HL_SIZES))["pick"] == 1)
    # 멀리 있는 문장까지 스크롤한 직후(다시 그리기 전)에 눌러도 정확히 고름
    await page.evaluate("document.getElementById('far').scrollIntoView({block:'center'})")
    await page.wait_for_timeout(200)
    box = await page.evaluate("(function(){var b=document.getElementById('far').getBoundingClientRect();"
                              "return [b.left+30,b.top+b.height/2]})()")
    await page.evaluate("window.scrollBy(0,40)")
    await page.mouse.click(box[0], box[1] - 40)
    last = (await page.evaluate("window.__picked"))[-1]
    check("스크롤 직후 눌러도 그 문장", last[0] == "This sentence lives far below the screen.", last)
    await page.evaluate("__mybTr(false)")
    check("끄면 색이 사라짐", await page.evaluate("!CSS.highlights.has('myb-tr-en') && !document.getElementById('__myb_tr_style')"))
    await ctx.close()

    log("번역 모드 (언어 알아내기)")
    ctx, page = await new_page(browser, {"example.com": LANG_PAGE})
    await page.goto("https://example.com/")
    await page.evaluate(TR_MOCK)
    await page.evaluate(js("translate_pick.js"))
    await page.evaluate("__mybTr(true)")
    sizes = await page.evaluate(HL_SIZES)
    want = {"en": 1, "ko": 1, "zh": 2, "ja": 1, "fr": 1, "es": 1, "de": 1, "ru": 1}
    check("8개 언어를 각각 알아봄", all(sizes[k] == v for k, v in want.items()), sizes)
    for lang in ("ko", "fr", "ja", "de"):
        await click_on(page, "#" + lang, 30)
        last = (await page.evaluate("window.__picked"))[-1]
        check(lang + " 문장을 누르면 언어 코드 " + lang, last[1] == lang, last)
    await page.evaluate("__mybTr(true,'en,ko')")
    sizes = await page.evaluate(HL_SIZES)
    check("고른 언어만 색칠 (영어·한국어)", sizes["en"] == 1 and sizes["ko"] == 1 and sizes["zh"] == 0
          and sizes["fr"] == 0, sizes)
    await page.evaluate("window.__picked=[]")
    await click_on(page, "#fr", 30)
    last = await page.evaluate("window.__picked")
    check("색을 안 칠한 언어도 누르면 번역됨", len(last) == 1 and last[0][1] == "fr", last)
    check("누른 문장은 색이 없어도 노랗게", (await page.evaluate(HL_SIZES))["pick"] == 1)
    await page.evaluate("__mybTr(true,'')")
    sizes = await page.evaluate(HL_SIZES)
    check("색 모두 끄기: 아무 색도 없음", all(sizes[k] == 0 for k in want), sizes)
    await page.evaluate("window.__picked=[]")
    await click_on(page, "#ko", 30)
    last = await page.evaluate("window.__picked")
    check("색 모두 꺼도 문장을 누르면 번역됨", len(last) == 1 and last[0][1] == "ko", last)
    await page.evaluate("__mybTr(true,'en,ko','en:#ff4d4d,ko:#3d6bff')")
    css = await page.evaluate("document.getElementById('__myb_tr_style').textContent")
    check("고른 색으로 칠함 (영어 빨강·한국어 파랑)", "myb-tr-en){background-color:rgba(255,77,77,.22)" in css
          and "myb-tr-ko){background-color:rgba(61,107,255,.22)" in css, css[:200])
    await page.evaluate("__mybTr(true,'en','en:bad,ko:#12')")
    css2 = await page.evaluate("document.getElementById('__myb_tr_style').textContent")
    check("잘못된 색 값은 무시 (앞의 색 유지)", "rgba(255,77,77,.22)" in css2, css2[:120])
    await ctx.close()



# ------------------------------------------------------------------ AI 질문 모드 (하단 'AI' 버튼 → __mybTr(true,언어,색,'ask'))
# 1.0.109: AI 모드도 둘째 인자(언어 표시)를 받는다 — 앱은 늘 설정 aiLangs를 넘긴다 (기본 = 여덟 언어 전부)
ASK_LANGS = "en,ko,zh,ja,fr,es,de,ru"

ASK_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="font:18px sans-serif;margin:20px">
<p id=ko>오늘은 날씨가 정말 좋아서
  산책을 했다.</p>
<p id=kos>점심 메뉴</p>
<p id=en>The weather is really nice today.</p>
<p id=menu>팔로우</p>
</body></html>"""
ASK_MOCK = ("window.__asked=[];window.__picked=[];window.MyBrowser={askPick:function(t){window.__asked.push(t)},"
            "translatePick:function(t,l){window.__picked.push([t,l])}}")
ASK_CSS = "document.getElementById('__myb_tr_style').textContent"


async def test_ai_ask(browser):
    log("AI 질문 모드 (누른 문장 붙여 넣기)")
    ctx, page = await new_page(browser, {"news.test": ASK_PAGE})
    await page.goto("https://news.test/")
    await page.evaluate(ASK_MOCK)
    await page.evaluate(js("translate_pick.js"))
    n = await page.evaluate("__mybTr(true,'%s','','ask')" % ASK_LANGS)
    sizes = await page.evaluate(HL_SIZES)
    css = await page.evaluate(ASK_CSS)
    # 1.0.83: AI 모드도 문장마다 **언어별 AI 색**을 칠한다 (사용자 요청 — 눌린 상태·AI 모드가 보이게)
    check("AI 모드: 한국어 짧은 글(낱말 2개)도 문장으로, 언어별 AI 색을 칠함",
          n == 3 and sizes["ko"] == 1 and sizes["en"] == 1 and sizes["x"] == 1
          and all(sizes[k] == 0 for k in ("zh", "ja", "fr", "es", "de", "ru")), (n, sizes))
    check("AI 모드 색은 번역 모드와 다른 AI 색 (ko #d93025 · en #1a73e8)",
          "#d93025" in css and "#1a73e8" in css and "#43a047" not in css, css[:160])
    await click_on(page, "#ko")
    check("누르면 문장 글이 정리돼서(줄바꿈·공백) askPick으로", await page.evaluate("window.__asked")
          == ["오늘은 날씨가 정말 좋아서 산책을 했다."], await page.evaluate("window.__asked"))
    check("누른 문장은 노랗게", (await page.evaluate(HL_SIZES))["pick"] == 1)
    await click_on(page, "#kos", 10)
    await click_on(page, "#en", 10)
    check("번역 콜백은 안 부름, 누를 때마다 차례로", await page.evaluate("window.__picked") == []
          and await page.evaluate("window.__asked") == ["오늘은 날씨가 정말 좋아서 산책을 했다.", "점심 메뉴",
                                                        "The weather is really nice today."],
          await page.evaluate("[window.__asked, window.__picked]"))
    await page.evaluate("window.__asked=[]")
    await click_on(page, "#menu")
    check("낱말 하나뿐인 메뉴 글은 안 보냄", await page.evaluate("window.__asked") == [])
    # 文 모드로 바꾸면 (앱이 AI 모드를 끄고 文을 켬) 원래 번역 모드대로
    await page.evaluate("__mybTr(false)")
    check("끄면 표시가 모두 사라짐", (await page.evaluate(HL_SIZES))["ko"] == 0
          and await page.evaluate("!CSS.highlights.get('myb-tr-pick') && !document.getElementById('__myb_tr_style')"))
    n2 = await page.evaluate("__mybTr(true)")
    await click_on(page, "#en", 10)
    sizes = await page.evaluate(HL_SIZES)
    check("文 모드로 켜면 원래대로 (번역 색, 짧은 한국어 제외, translatePick)", n2 == 2 and sizes["en"] == 1
          and sizes["ko"] == 1 and "#43a047" in await page.evaluate(ASK_CSS)
          and await page.evaluate("window.__picked") == [["The weather is really nice today.", "en"]]
          and await page.evaluate("window.__asked") == [], (n2, sizes, await page.evaluate("[window.__asked, window.__picked]")))
    # 켜진 채로 AI 모드로 바로 바꿔도 (같은 스크립트에 모드만)
    await page.evaluate("__mybTr(true,'%s','','ask')" % ASK_LANGS)
    await click_on(page, "#kos", 10)
    check("켜진 채로 모드만 바꿔도 AI 질문으로 보냄", await page.evaluate("window.__asked") == ["점심 메뉴"],
          await page.evaluate("window.__asked"))
    await ctx.close()

# 이 묶음의 테스트 (원래 순서)
async def test_ai_colors(browser):
    log("AI 질문 모드 밑줄·강조 색 (1.0.108)")
    ctx, page = await new_page(browser, {"news.test": ASK_PAGE})
    await page.goto("https://news.test/")
    await page.evaluate(ASK_MOCK)
    await page.evaluate(js("translate_pick.js"))
    await page.evaluate("__mybTr(true,'%s','','ask')" % ASK_LANGS)
    css = await page.evaluate(ASK_CSS)
    check("색을 안 고르면 언어별 기본 AI 색 (en #1a73e8 · ko #d93025)",
          "#d93025" in css and "#1a73e8" in css, css[:160])
    # 앱이 고른 색을 세 번째 인자로 넘김 (모든 언어 + 언어를 모르는 문장 x)
    picked = "#3d6bff"
    colors = ",".join(l + ":" + picked for l in ("en", "ko", "zh", "ja", "fr", "es", "de", "ru")) + ",x:" + picked
    await page.evaluate("__mybTr(true,'%s','%s','ask')" % (ASK_LANGS, colors))
    css = await page.evaluate(ASK_CSS)
    check("고른 색으로 AI 모드 문장을 칠함 (여덟 언어 + 언어 모르는 문장까지)",
          css.count("rgba(61,107,255,.20)") >= 9, css[:200])
    check("고른 색이 언어별 기본 색을 덮음", "#d93025" not in css and "#1a73e8" not in css, css[:200])
    sizes = await page.evaluate(HL_SIZES)
    check("색을 바꿔도 문장 표시는 그대로 (다시 칠하기만)",
          sizes["ko"] == 1 and sizes["en"] == 1 and sizes["x"] == 1, sizes)
    check("고른 색이어도 문장을 누르면 그대로 AI에게", await page.evaluate("window.__asked") == [])
    await click_on(page, "#ko")
    check("색을 바꿔도 누른 문장은 askPick으로",
          await page.evaluate("window.__asked") == ["오늘은 날씨가 정말 좋아서 산책을 했다."],
          await page.evaluate("window.__asked"))
    # '언어별 기본 색'을 다시 고르면 빈 값 → 기본 색으로 되돌아간다
    await page.evaluate("__mybTr(true,'%s','','ask')" % ASK_LANGS)
    css = await page.evaluate(ASK_CSS)
    check("빈 색 = 언어별 기본 색으로 되돌아감",
          "#d93025" in css and "rgba(61,107,255,.20)" not in css, css[:200])
    await ctx.close()


async def test_ai_langs(browser):
    log("AI 질문 모드 언어별 표시·색 (1.0.109)")
    ctx, page = await new_page(browser, {"news.test": ASK_PAGE})
    await page.goto("https://news.test/")
    await page.evaluate(ASK_MOCK)
    await page.evaluate(js("translate_pick.js"))
    # 체크한 언어만 색 — 언어를 모르는 짧은 문장(x)은 하나라도 켜져 있으면 칠함
    n = await page.evaluate("__mybTr(true,'en,ko','','ask')")
    sizes = await page.evaluate(HL_SIZES)
    check("AI 모드: 체크한 영어·한국어만 색, 나머지 언어는 없음",
          n == 3 and sizes["en"] == 1 and sizes["ko"] == 1 and sizes["x"] == 1
          and all(sizes[k] == 0 for k in ("zh", "ja", "fr", "es", "de", "ru")), (n, sizes))
    # 체크를 뺀 언어는 색만 안 보이고, 그 문장을 누르면 그대로 질문
    await page.evaluate("__mybTr(true,'ko','','ask')")
    sizes = await page.evaluate(HL_SIZES)
    check("체크를 뺀 언어는 색만 안 보임", sizes["en"] == 0 and sizes["ko"] == 1, sizes)
    await click_on(page, "#en", 10)
    check("색이 없어도 그 문장을 누르면 그대로 질문",
          await page.evaluate("window.__asked") == ["The weather is really nice today."],
          await page.evaluate("window.__asked"))
    # '색 모두 끄기' = 빈 언어 → 언어를 모르는 문장까지 하나도 안 칠함, 누르면 질문은 그대로
    await page.evaluate("__mybTr(true,'','','ask')")
    sizes = await page.evaluate(HL_SIZES)
    check("색 모두 끄면 강조가 하나도 없음 (언어 모르는 문장까지)",
          all(sizes[k] == 0 for k in ("en", "ko", "zh", "ja", "fr", "es", "de", "ru", "x")), sizes)
    await page.evaluate("window.__asked=[]")
    await click_on(page, "#ko")
    check("색을 다 꺼도 문장을 누르면 질문",
          await page.evaluate("window.__asked") == ["오늘은 날씨가 정말 좋아서 산책을 했다."],
          await page.evaluate("window.__asked"))
    # 언어별 색 (고른 언어만 덮어씀)
    await page.evaluate("__mybTr(true,'en,ko','en:#ff4d4d,ko:#3d6bff','ask')")
    css = await page.evaluate(ASK_CSS)
    check("언어별로 다른 색을 칠함 (en 빨강 · ko 파랑)",
          "rgba(255,77,77,.20)" in css and "rgba(61,107,255,.20)" in css, css[:300])
    await page.evaluate("__mybTr(true,'en,ko','','ask')")
    css = await page.evaluate(ASK_CSS)
    check("색을 비우면 언어별 기본 AI 색으로 되돌아감",
          "rgba(255,77,77,.20)" not in css and "#1a73e8" in css and "#d93025" in css, css[:200])
    # AI 모드를 끄고 文을 켜면 文의 언어 표시·색 규칙 그대로 (서로 안 섞임)
    await page.evaluate("__mybTr(true,'en')")
    sizes = await page.evaluate(HL_SIZES)
    css = await page.evaluate(ASK_CSS)
    check("AI 모드 뒤 文 모드는 文 설정대로 (영어만, 번역 색)",
          sizes["en"] == 1 and sizes["ko"] == 0 and "#43a047" in css, (sizes, css[:160]))
    await ctx.close()


TESTS = [test_translate, test_ai_ask, test_ai_colors, test_ai_langs]
