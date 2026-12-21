"""웹페이지 스크립트 테스트 — 자동 스크롤. 진입점: python3 tests/run_tests.py auto_scroll"""
from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


# ------------------------------------------------------------------ 자동 스크롤

def scroll_page(height, inner=False, grow=False):
    """height: 내용 높이(px). inner: 문서는 안 움직이고 안쪽 div가 스크롤. grow: 끝에 오면 0.4초 뒤 내용이 늘어남(무한 스크롤 흉내)"""
    if inner:
        body = ('<style>html,body{height:100%;margin:0;overflow:hidden}#sc{height:100%;overflow-y:auto}</style>'
                f'<div id=sc><div id=c style="height:{height}px;background:linear-gradient(#fff,#888)"></div></div>')
    else:
        body = (f'<style>body{{margin:0}}</style><div id=c style="height:{height}px;'
                'background:linear-gradient(#fff,#888)"></div>')
    script = ""
    if grow:
        script = ("<script>window.__grown=0;var busy=0;addEventListener('scroll',function(){"
                  "if(busy||scrollY+innerHeight<document.documentElement.scrollHeight-5)return;busy=1;"
                  "setTimeout(function(){var c=document.getElementById('c');c.style.height=(c.offsetHeight+1500)+'px';"
                  "window.__grown++;busy=0;},400);});</script>")
    return ('<!doctype html><html><head><meta name=viewport content="width=device-width"></head><body>'
            + body + script + '</body></html>')


async def test_auto_scroll(browser):
    log("자동 스크롤")
    ctx, page = await new_page(browser, {
        "long.test": scroll_page(30000), "short.test": scroll_page(1600),
        "inner.test": scroll_page(30000, inner=True), "grow.test": scroll_page(1600, grow=True)})
    pos = "window.scrollY"

    await page.goto("https://long.test/")
    await page.evaluate(js("auto_scroll.js"))
    await page.evaluate("__mybAutoScroll(true, 300)")
    await page.wait_for_timeout(1000)
    d1 = await page.evaluate(pos)
    check("켜면 내려감 (300px/초 → 1초에 약 300px)", 150 < d1 < 450, d1)
    await page.evaluate("__mybAutoScroll(true, 1200)")
    a = await page.evaluate(pos)
    await page.wait_for_timeout(1000)
    d2 = await page.evaluate(pos) - a
    check("속도를 올리면 빨라짐", d2 > d1 * 2.5, (d1, d2))
    # 두 번 넣고 두 번 켜도 하나만 돎 (둘이 돌면 두 배로 빨라짐)
    await page.evaluate(js("auto_scroll.js"))
    await page.evaluate("__mybAutoScroll(true, 1200)")
    a = await page.evaluate(pos)
    await page.wait_for_timeout(1000)
    d3 = await page.evaluate(pos) - a
    check("두 번 넣어도 하나만 돎", d3 < d2 * 1.5, (d2, d3))
    # 화면을 만지면 멈추고, 손을 떼고 2초 뒤 이어서
    await page.evaluate("window.dispatchEvent(new Event('touchstart'))")
    await page.wait_for_timeout(100)
    p1 = await page.evaluate(pos)
    await page.wait_for_timeout(700)
    p2 = await page.evaluate(pos)
    check("만지는 동안 멈춤", abs(p2 - p1) <= 1, (p1, p2))
    await page.evaluate("window.dispatchEvent(new Event('touchend'))")
    await page.wait_for_timeout(1200)
    p3 = await page.evaluate(pos)
    check("손을 떼도 2초 동안은 그대로", abs(p3 - p2) <= 1, (p2, p3))
    await page.wait_for_timeout(1500)
    p4 = await page.evaluate(pos)
    check("2초 뒤 다시 내려감", p4 > p3 + 100, (p3, p4))
    await page.evaluate("__mybAutoScroll(false)")
    await page.wait_for_timeout(100)
    p5 = await page.evaluate(pos)
    await page.wait_for_timeout(600)
    p6 = await page.evaluate(pos)
    info = await page.evaluate("__mybAutoScrollInfo()")
    check("끄면 멈춤 (rAF도 멈춤)", abs(p6 - p5) <= 1 and not info["running"], (p5, p6, info))
    # 천천히(40px/초)도 소수점을 모아 움직임
    await page.evaluate("__mybAutoScroll(true, 40)")
    a = await page.evaluate(pos)
    await page.wait_for_timeout(1500)
    d4 = await page.evaluate(pos) - a
    check("천천히(40px/초)도 움직임", 30 <= d4 <= 90, d4)
    await page.evaluate("__mybAutoScroll(false)")

    # 끝에서 2초 멈추면 맨 위로 → 1초 뒤 다시 내려감
    await page.goto("https://short.test/")
    await page.evaluate(js("auto_scroll.js"))
    await page.evaluate("window.__log=[];setInterval(function(){__log.push(scrollY)},50);__mybAutoScroll(true, 3000)")
    await page.wait_for_timeout(6500)
    trail = await page.evaluate("__log")
    bottom = 1600 - 700
    i_bot = next((i for i, v in enumerate(trail) if v >= bottom - 2), None)
    i_top = next((i for i in range(i_bot or 0, len(trail)) if trail[i] <= 1), None) if i_bot is not None else None
    i_again = next((i for i in range((i_top or 0) + 1, len(trail)) if trail[i] > 50), None) if i_top is not None else None
    check("끝까지 내려감", i_bot is not None, trail[-5:])
    if i_bot is not None and i_top is not None:
        stay = (i_top - i_bot) * 50
        check("끝에서 약 2초 기다렸다 맨 위로", 1800 <= stay <= 3500, stay)
    else:
        check("끝에서 약 2초 기다렸다 맨 위로", False, trail[::10])
    check("맨 위에서 잠깐 쉰 뒤 다시 내려감", i_again is not None and i_again - i_top >= 15, (i_top, i_again))
    await page.evaluate("__mybAutoScroll(false)")

    # 끝에서 새 글을 불러오면(페이지가 늘면) 위로 안 가고 계속
    await page.goto("https://grow.test/")
    await page.evaluate(js("auto_scroll.js"))
    await page.evaluate("window.__log=[];setInterval(function(){__log.push(scrollY)},50);__mybAutoScroll(true, 1500)")
    await page.wait_for_timeout(4000)
    trail = await page.evaluate("__log")
    grown = await page.evaluate("__grown")
    drops = [i for i in range(1, len(trail)) if trail[i] < trail[i - 1] - 5]
    check("무한 스크롤: 늘어난 만큼 계속 내려감", grown >= 2 and not drops and trail[-1] > 1600, (grown, drops[:3], trail[-1]))
    await page.evaluate("__mybAutoScroll(false)")

    # 문서는 안 움직이고 안쪽 div가 스크롤되는 사이트
    await page.goto("https://inner.test/")
    await page.evaluate(js("auto_scroll.js"))
    await page.evaluate("__mybAutoScroll(true, 600)")
    await page.wait_for_timeout(1000)
    st = await page.evaluate("document.getElementById('sc').scrollTop")
    info = await page.evaluate("__mybAutoScrollInfo()")
    check("안쪽 div 스크롤 사이트도 내려감", st > 200 and info["target"] == "sc", (st, info))
    await page.evaluate("__mybAutoScroll(false)")
    await ctx.close()


# 이 묶음의 테스트 (원래 순서)
TESTS = [test_auto_scroll]
