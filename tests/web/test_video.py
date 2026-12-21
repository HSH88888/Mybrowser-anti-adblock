"""웹페이지 스크립트 테스트 — 영상 (화면비율·위치·재생 상태 알림·알림창 재생·화면에 영상이 있는지·10초 앞뒤). 진입점: python3 tests/run_tests.py video"""
from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


# ------------------------------------------------------------------ 화면비율·위치

ASPECT_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><div style="padding:40px"><video id=v src="/v.webm" muted loop playsinline
style="width:200px;height:120px"></video></div><script>document.getElementById('v').play();</script></body></html>"""


async def test_aspect(browser):
    log("전체화면 비율·위치")
    ctx, page = await new_page(browser, {"test.local": ASPECT_PAGE})
    await page.goto("https://test.local/")
    await page.wait_for_function("document.getElementById('v').readyState>=2&&!document.getElementById('v').paused")
    A = js("aspect.js")
    rect = "(()=>{var r=document.getElementById('v').getBoundingClientRect();return [Math.round(r.width),Math.round(r.height)]})()"
    await page.evaluate(A + "__mybPos(50,50,1);__mybAR(0);")
    check("맞춤 + 조절 안 함 → 영상 그대로", await page.evaluate(rect) == [200, 120], await page.evaluate(rect))
    await page.evaluate(A + "__mybPos(50,50,1);__mybAR(1);")
    await page.wait_for_timeout(300)
    r = await page.evaluate(rect)
    check("꽉 채우기 → 화면 전체", r == [400, 700], r)
    await page.evaluate(A + "__mybPos(50,50,2);__mybAR(0);")
    await page.wait_for_timeout(300)
    r = await page.evaluate(rect)
    check("맞춤 + 2배 확대 → 화면보다 크게", r[0] >= 800, r)
    await page.evaluate(A + "__mybPos(50,50,1);__mybAR(0);")
    await page.wait_for_timeout(300)
    r = await page.evaluate(rect)
    check("나가기(초기화) → 원래 크기", r == [200, 120], r)
    await ctx.close()


async def test_aspect_idle(browser):
    log("화면비율 감시 타이머 (비율 안 쓰면 쉼)")
    ctx, page = await new_page(browser, {"test.local": ASPECT_PAGE})
    await page.goto("https://test.local/")
    await page.wait_for_function("document.getElementById('v').readyState>=2&&!document.getElementById('v').paused")
    A = js("aspect.js")
    await page.evaluate(TICK_COUNTER + A + "__mybPos(50,50,1);__mybAR(0);")  # ⛶에서 나올 때(clearAspect)와 같음
    await page.wait_for_timeout(1600)
    n0 = await page.evaluate(TICKS + "(500)")
    check("비율·위치를 안 쓰면 500ms 감시가 안 돎", n0 == 0 and not (await page.evaluate("__mybAspectInfo()"))["timer"], n0)
    await page.evaluate("__mybAR(1)")
    await page.wait_for_timeout(1600)
    n1 = await page.evaluate(TICKS + "(500)")
    check("꽉 채우기를 고르면 감시가 다시 돎 (약 3번/1.6초)", n1 >= 2, n1)
    # 감시가 살아 있으면 페이지가 영상을 화면 밖으로 밀어도(쇼츠 검은 화면 원인) 다시 맞춤
    await page.evaluate("document.querySelector('div').style.transform='translateY(400px)'")
    await page.wait_for_timeout(1200)
    top = await page.evaluate("Math.round(document.getElementById('v').getBoundingClientRect().top)")
    check("감시가 밀려난 영상을 제자리로 (쇼츠 검은 화면 보정)", abs(top) <= 2, top)
    await page.evaluate("__mybPos(50,50,1);__mybAR(0)")
    n2 = await page.evaluate(TICKS + "(500)")
    await page.wait_for_timeout(1200)
    check("초기화하면 감시가 다시 쉼", await page.evaluate(TICKS + "(500)") == n2
          and not (await page.evaluate("__mybAspectInfo()"))["timer"])
    await ctx.close()


# ------------------------------------------------------------------ 재생 상태 알림

HOOK_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><video id=v src="https://test.local/v.webm" muted playsinline style="width:300px;height:200px"></video>
<script>window.states=[];window.MyBrowser={mediaState:function(p,t){states.push(p);}};</script></body></html>"""


async def test_hook(browser):
    log("재생 상태 알림")
    ctx, page = await new_page(browser, {"test.local/": HOOK_PAGE})
    await page.goto("https://test.local/")
    await page.evaluate(js("page_hook.js"))
    await page.evaluate("document.getElementById('v').play()")
    await page.wait_for_timeout(500)
    check("재생하면 앱에 '재생 중' 알림", await page.evaluate("states[states.length-1]") is True, await page.evaluate("states"))
    await page.evaluate("document.getElementById('v').pause()")
    await page.wait_for_timeout(400)
    check("멈추면 앱에 '멈춤' 알림", await page.evaluate("states[states.length-1]") is False, await page.evaluate("states"))
    await ctx.close()
    # 이미 재생 중인 페이지에 넣으면 (자동재생이 onPageFinished보다 먼저) 바로 '재생 중'을 알림
    ctx, page = await new_page(browser, {"test.local/": HOOK_PAGE})
    await page.goto("https://test.local/")
    await page.evaluate("document.getElementById('v').play()")
    await page.wait_for_function("!document.getElementById('v').paused && document.getElementById('v').readyState >= 2")
    await page.wait_for_timeout(200)
    await page.evaluate(js("page_hook.js"))
    check("이미 재생 중인 페이지에 넣으면 바로 '재생 중' 알림", await page.evaluate("states") == [True], await page.evaluate("states"))
    await page.evaluate(js("page_hook.js"))
    check("다시 넣으면(새 onPageFinished) 지금 상태를 한 번 더 알림 (리스너는 하나)",
          await page.evaluate("states") == [True, True], await page.evaluate("states"))
    await page.evaluate("document.getElementById('v').pause()")
    await page.wait_for_timeout(400)
    check("그 뒤 멈추면 '멈춤' 한 번", await page.evaluate("states") == [True, True, False], await page.evaluate("states"))
    await ctx.close()


# ------------------------------------------------------------------ 알림창 재생/일시정지

MEDIA_PAGE = """<!doctype html><html><body>
<video id=a src="https://test.local/v.webm" muted playsinline loop></video>
<video id=b src="https://test.local/v.webm" muted playsinline loop></video></body></html>"""


async def test_media_control(browser):
    log("알림창 재생/일시정지")
    ctx, page = await new_page(browser, {"test.local/": MEDIA_PAGE})
    await page.goto("https://test.local/")
    paused = "[...document.querySelectorAll('video')].map(v=>v.paused)"
    await page.evaluate("document.getElementById('b').play()")
    await page.wait_for_timeout(300)
    await page.evaluate(js("media_control.js") + "__mybMedia('pause')")
    await page.wait_for_timeout(200)
    check("일시정지 → 재생 중이던 영상이 멈춤", await page.evaluate(paused) == [True, True], await page.evaluate(paused))
    await page.evaluate(js("media_control.js") + "__mybMedia('play')")
    await page.wait_for_timeout(300)
    check("재생 → 멈췄던 그 영상만 다시 재생", await page.evaluate(paused) == [True, False], await page.evaluate(paused))
    await page.evaluate("document.getElementById('b').pause()")
    await page.evaluate("__mybMedia('play')")
    await page.wait_for_timeout(300)
    check("멈춘 표시가 없으면 첫 영상 재생", (await page.evaluate(paused))[0] is False, await page.evaluate(paused))
    await ctx.close()


# ------------------------------------------------------------------ 화면에 영상이 있는지 (⛶ 제어창의 비율·위치 조절)



async def test_has_video(browser):
    log("화면에 영상이 있는지 (has_video.js)")
    ctx, page = await new_page(browser, {"news.test": HASV_PAGE})
    await page.goto("https://news.test/")
    q = js("has_video.js")
    check("영상 없는 글 페이지 → 없음", await page.evaluate(q) is False)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'far';
        v.style.cssText = 'width:300px;height:200px;position:absolute;top:2500px'; document.body.appendChild(v); }""")
    check("화면 밖 영상 → 없음", await page.evaluate(q) is False)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'tiny';
        v.style.cssText = 'width:20px;height:20px'; document.body.prepend(v); }""")
    check("아주 작은 영상 → 없음", await page.evaluate(q) is False)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'hid';
        v.style.cssText = 'width:300px;height:200px;visibility:hidden'; document.body.prepend(v); }""")
    check("숨긴 영상 → 없음", await page.evaluate(q) is False)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'gone';
        v.style.cssText = 'width:300px;height:200px;display:none'; document.body.prepend(v); }""")
    check("display:none 영상 → 없음", await page.evaluate(q) is False)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'main';
        v.style.cssText = 'width:300px;height:200px'; document.body.prepend(v); }""")
    check("화면에 보이는 영상(멈춰 있어도) → 있음", await page.evaluate(q) is True)
    await page.evaluate("window.scrollTo(0, 2400)")
    check("스크롤해서 아래 영상이 보이면 → 있음", await page.evaluate("document.getElementById('main').remove()") is None
          and await page.evaluate(q) is True)
    await ctx.close()


# ------------------------------------------------------------------ 10초 앞뒤 (video_seek.js)

# 길이·위치를 마음대로 정하는 가짜 영상 (진짜 video 요소에 값만 덮어씀)
SEEK_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><video id=big style="width:380px;height:220px;display:block"></video>
<video id=small style="width:200px;height:110px;display:block"></video><script>""" + FAKE_VIDEO_JS + """
window.B = fakeVideo(document.getElementById('big'), { t: 30, d: 60, paused: true });
window.S = fakeVideo(document.getElementById('small'), { t: 30, d: 60, paused: false });
</script></body></html>"""


async def test_video_seek(browser):
    log("10초 앞뒤 넘기기 (video_seek.js)")
    ctx, page = await new_page(browser, {"seek.test": SEEK_PAGE})
    await page.goto("https://seek.test/")
    await page.evaluate(js("video_seek.js"))
    r = await page.evaluate("[__mybSeek(10), B.t, S.t]")
    check("재생 중인 영상을 고름 (멈춘 큰 영상보다 먼저) +10초", r == [40, 30, 40], r)
    await page.evaluate("S.paused = true")
    r = await page.evaluate("[__mybSeek(-10), B.t, S.t]")
    check("재생 중이 없으면 가장 큰 영상 −10초", r == [20, 20, 40], r)
    await page.evaluate("B.t = 4")
    r = await page.evaluate("[__mybSeek(-10), B.t]")
    check("처음에서 −10초 → 0 (음수 안 됨)", r == [0, 0], r)
    await page.evaluate("B.t = 55")
    r = await page.evaluate("[__mybSeek(10), B.t]")
    check("끝에서 +10초 → 길이(60)까지만", r == [60, 60], r)
    await page.evaluate("B.d = Infinity; B.t = 195; B.seekable = null;")
    await page.evaluate("""Object.defineProperty(document.getElementById('big'), 'seekable', { get: function () {
        return { length: 1, start: function () { return 100; }, end: function () { return 200; } }; } })""")
    r = await page.evaluate("[__mybSeek(10), B.t]")
    check("생방송(길이 무한) +10초 → 넘길 수 있는 끝까지", r == [200, 200], r)
    await page.evaluate("B.t = 105")
    r = await page.evaluate("[__mybSeek(-10), B.t]")
    check("생방송 −10초 → 넘길 수 있는 처음까지", r == [100, 100], r)
    await page.evaluate("document.getElementById('small').setAttribute('data-myb-lift', '1'); S.t = 30;")
    r = await page.evaluate("[__mybSeek(10), S.t]")
    check("확대한 영상(data-myb-lift)이 먼저", r == [40, 40], r)
    r = await page.evaluate("B.t = 150, [__mybSeek(-10, document.getElementById('big')), B.t, S.t]")
    check("영상을 넘겨 주면 그 영상을 넘김 (확대 영상보다 먼저)", r == [140, 140, 40], r)
    await page.evaluate("document.querySelectorAll('video').forEach(v => v.remove())")
    check("영상이 없으면 -1", await page.evaluate("__mybSeek(10)") == -1)
    await ctx.close()



# ------------------------------------------------------------------ 🎧 싱크 조절 (av_sync.js)

AV_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head><body style="margin:0">
<video id=same src="/v.webm" muted loop playsinline style="width:160px;height:90px"></video>
<video id=blob muted loop playsinline style="width:160px;height:90px"></video>
<video id=cross src="https://other.test/v.webm" muted loop playsinline style="width:160px;height:90px"></video>
<script>fetch('/v.webm').then(r => r.blob()).then(b => { var v = document.getElementById('blob');
  v.src = URL.createObjectURL(b); v.play(); });
document.getElementById('same').play(); document.getElementById('cross').play();</script></body></html>"""
AV_INFO = "__mybAvSyncInfo()"


async def test_av_sync(browser):
    log("🎧 싱크 조절 (소리 늦추기)")
    ctx, page = await new_page(browser, {"av.test": AV_PAGE})
    await page.goto("https://av.test/")
    await page.wait_for_function("['same','blob','cross'].every(i => document.getElementById(i).readyState >= 2)", timeout=8000)
    await page.evaluate(js("audio_hub.js") + js("av_sync.js") + "__mybAvSync(0);")
    info = await page.evaluate(AV_INFO)
    check("0이면 아무 영상도 연결 안 함 (Web Audio 안 씀)", info["linked"] == [] and info["state"] == "none", info)
    await page.evaluate("__mybAvSync(300)")
    await page.wait_for_timeout(300)
    info = await page.evaluate(AV_INFO)
    ids = sorted(l["id"] for l in info["linked"])
    check("같은 출처·blob(유튜브 같은 MSE) 영상만 연결", ids == ["blob", "same"] and info["state"] == "running", info)
    check("늦춤 300ms (DelayNode 값도)", all(l["delay"] == 300 and l["node"] == 300 for l in info["linked"]), info)
    check("다른 출처 영상은 건너뜀 (무음이 되지 않게)", any("other.test" in k for k in info["skipped"]), info)
    t0 = await page.evaluate("[document.getElementById('same').currentTime, document.getElementById('blob').currentTime]")
    await page.wait_for_timeout(600)
    t1 = await page.evaluate("[document.getElementById('same').currentTime, document.getElementById('blob').currentTime]")
    check("연결 뒤에도 영상은 계속 재생", t1[0] > t0[0] and t1[1] > t0[1], (t0, t1))
    await page.evaluate("__mybAvSync(120)")
    info = await page.evaluate(AV_INFO)
    check("값을 바꾸면 늦춤도 바로 120ms", sorted(l["delay"] for l in info["linked"]) == [120, 120], info)
    await page.evaluate("__mybAvSync(0)")
    info = await page.evaluate(AV_INFO)
    check("0으로 되돌리면 늦춤 0 (연결은 그대로)", [l["delay"] for l in info["linked"]] == [0, 0], info)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'late'; v.muted = true; v.loop = true;
        v.src = '/v.webm'; document.body.appendChild(v); v.play(); }""")
    await page.wait_for_function("document.getElementById('late').readyState >= 2")
    await page.wait_for_timeout(200)
    check("0일 때 새로 생긴 영상은 건드리지 않음", "late" not in [l["id"] for l in (await page.evaluate(AV_INFO))["linked"]])
    await page.evaluate("__mybAvSync(200)")
    info = await page.evaluate(AV_INFO)
    check("다시 켜면 새 영상도 연결 + 200ms", sorted((l["id"], l["delay"]) for l in info["linked"])
          == [("blob", 200), ("late", 200), ("same", 200)], info)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'later'; v.muted = true; v.loop = true;
        v.src = '/v.webm'; document.body.appendChild(v); v.play(); }""")
    await page.wait_for_function("document.getElementById('later').readyState >= 2")
    await page.wait_for_timeout(200)
    check("켜진 동안 새로 재생된 영상도 바로 연결", "later" in [l["id"] for l in (await page.evaluate(AV_INFO))["linked"]])
    await page.evaluate("window.__f = window.__mybAvSync;" + js("audio_hub.js") + js("av_sync.js") + "__mybAvSync(200);")
    info = await page.evaluate(AV_INFO)
    check("두 번 넣어도 하나만 (연결 4개 그대로)", await page.evaluate("window.__f === window.__mybAvSync") and len(info["linked"]) == 4, info)
    # 배속(video_speed.js)·백그라운드 재생(keep_visible.js)과 같이
    await page.evaluate(js("video_speed.js") + "__mybSpeed(1.5, true);" + js("keep_visible.js")
                        + "document.dispatchEvent(new Event('visibilitychange'));")
    await page.wait_for_timeout(600)
    r = await page.evaluate("[document.getElementById('same').playbackRate, document.getElementById('same').paused]")
    check("배속·백그라운드 재생과 같이 써도 1.5배로 계속 재생, 컨텍스트 running",
          r == [1.5, False] and (await page.evaluate(AV_INFO))["state"] == "running", (r, await page.evaluate(AV_INFO)))
    await ctx.close()

# ------------------------------------------------------------------ 🎧 싱크 조절 — 영상 늦추기 (1.0.91, ms < 0)

AV_GEO = """() => ['same','blob'].map(function (id) {
  var v = document.getElementById(id), vr = v.getBoundingClientRect();
  var cs = document.querySelectorAll('canvas[data-myb-avcanvas]');
  for (var i = 0; i < cs.length; i++) {
    var r = cs[i].getBoundingClientRect();
    if (Math.abs(r.left - vr.left) < 1 && Math.abs(r.top - vr.top) < 1)
      return { id: id, ok: Math.abs(r.width - vr.width) < 1 && Math.abs(r.height - vr.height) < 1,
               pe: getComputedStyle(cs[i]).pointerEvents, pos: getComputedStyle(cs[i]).position };
  }
  return { id: id, ok: false, pe: 'none', pos: 'none' };
})"""
AV_CLOCK = "[document.getElementById('same').currentTime, document.getElementById('blob').currentTime]"


async def test_av_sync_neg(browser):
    log("🎧 싱크 조절 — 영상 늦추기 (소리 앞당기기, 1ms 단위)")
    ctx, page = await new_page(browser, {"av2.test": AV_PAGE})
    await page.goto("https://av2.test/")
    await page.wait_for_function("['same','blob','cross'].every(i => document.getElementById(i).readyState >= 2)", timeout=8000)
    await page.evaluate(js("audio_hub.js") + js("av_sync.js"))
    await page.evaluate("__mybAvSync(-300)")
    info = await page.evaluate(AV_INFO)
    check("-300: 처음엔 캔버스가 없음 (프레임이 쌓이기 전 까만 화면 방지)", info["canvases"] == 0 and info["vms"] == 300, info)
    check("-300: 소리(Web Audio)는 건드리지 않음", info["linked"] == [] and info["state"] == "none", info)
    await page.wait_for_timeout(1400)
    info = await page.evaluate(AV_INFO)
    ids = sorted(v["id"] for v in info["vids"])
    check("-300: 같은 출처·blob 영상만 늦춤 (2개)", ids == ["blob", "same"], info)
    check("-300: 캔버스를 보이고 프레임을 그림",
          all(v["canvas"] and v["shown"] and v["drawn"] > 0 for v in info["vids"]) and info["canvases"] == 2, info)
    check("-300: 링 버퍼에 지연만큼 프레임이 쌓임", all(v["buffer"] >= 3 for v in info["vids"]), info)
    check("-300: 다른 출처 영상은 사유를 남기고 건너뜀",
          any("other.test" in k for k in info["skipped"]), info)
    geo = await page.evaluate(AV_GEO)
    check("-300: 캔버스가 영상 위에 정확히 겹침 (위치·크기)", all(g["ok"] for g in geo), geo)
    check("-300: 캔버스는 터치를 막지 않음 (pointer-events none)",
          all(g["pe"] == "none" for g in geo), geo)
    t0 = await page.evaluate(AV_CLOCK)
    await page.wait_for_timeout(500)
    t1 = await page.evaluate(AV_CLOCK)
    check("-300: 영상은 계속 재생 (멈추지 않음)", t1[0] > t0[0] and t1[1] > t0[1], (t0, t1))
    check("-300: 떠 둔 ImageBitmap이 메모리에 계속 쌓이지 않음 (상한 안)",
          0 < info["open"] <= 200, info["open"])

    await page.evaluate("__mybAvSync(-1)")
    info = await page.evaluate(AV_INFO)
    check("1ms 단위 그대로 (-1)", info["ms"] == -1 and info["vms"] == 1, info)
    await page.evaluate("__mybAvSync(-800)")
    check("-800까지 그대로 (2.0.76)", (await page.evaluate(AV_INFO))["ms"] == -800)
    await page.evaluate("__mybAvSync(-801)")
    check("범위 밖은 -800으로", (await page.evaluate(AV_INFO))["ms"] == -800)
    await page.evaluate("__mybAvSync(9999)")
    info = await page.evaluate(AV_INFO)
    check("범위 밖은 +500으로 (소리 늦추기)", info["ms"] == 500 and sorted(l["delay"] for l in info["linked"]) == [500, 500], info)

    await page.evaluate("__mybAvSync(-300)")
    await page.wait_for_timeout(900)
    await page.evaluate("__mybAvSync(300)")
    info = await page.evaluate(AV_INFO)
    check("양수로 바꾸면 영상 캔버스·버퍼 정리",
          info["canvases"] == 0 and info["open"] == 0 and info["vids"] == [], info)
    check("양수로 바꾸면 소리 늦추기 300ms", sorted(l["delay"] for l in info["linked"]) == [300, 300], info)
    await page.evaluate("__mybAvSync(0)")
    info = await page.evaluate(AV_INFO)
    check("0으로 되돌리면 늦춤 0 + 캔버스·버퍼 없음",
          [l["delay"] for l in info["linked"]] == [0, 0] and info["canvases"] == 0 and info["open"] == 0, info)

    # 일시정지 → 캔버스 제거 + 버퍼 전부 close
    await page.evaluate("__mybAvSync(-300)")
    await page.wait_for_timeout(900)
    await page.evaluate("document.querySelectorAll('video').forEach(v => v.pause())")
    await page.wait_for_timeout(400)
    info = await page.evaluate(AV_INFO)
    check("일시정지하면 캔버스를 걷고 버퍼를 닫음", info["canvases"] == 0 and info["open"] == 0 and info["vids"] == [], info)
    # 다시 재생하면 저절로 다시 늦춤
    await page.evaluate("document.getElementById('same').play(); document.getElementById('blob').play()")
    await page.wait_for_timeout(1200)
    info = await page.evaluate(AV_INFO)
    check("다시 재생하면 저절로 다시 늦춤", sorted(v["id"] for v in info["vids"]) == ["blob", "same"], info)
    # DOM에서 빠진 영상은 캔버스·버퍼도 함께 정리
    await page.evaluate("document.getElementById('blob').remove()")
    await page.wait_for_timeout(500)
    info = await page.evaluate(AV_INFO)
    check("DOM에서 빠진 영상은 정리 (남은 영상만)", [v["id"] for v in info["vids"]] == ["same"], info)
    check("DOM에서 빠진 영상의 프레임도 닫힘 (남은 영상 버퍼만큼만 남음)",
          info["open"] <= info["vids"][0]["buffer"] + 3, (info["open"], info["vids"]))
    await page.evaluate("__mybAvSync(0)")
    info = await page.evaluate(AV_INFO)
    check("끝나면 캔버스·ImageBitmap 모두 정리 (누수 없음)", info["canvases"] == 0 and info["open"] == 0, info)
    await ctx.close()


async def test_av_sync_neg_fallback(browser):
    log("🎧 싱크 조절 — 영상 늦추기가 안 될 때 (원본 영상 그대로)")
    ctx, page = await new_page(browser, {"av3.test": AV_PAGE})
    await page.goto("https://av3.test/")
    await page.wait_for_function("['same','blob','cross'].every(i => document.getElementById(i).readyState >= 2)", timeout=8000)
    await page.evaluate("window.createImageBitmap = undefined;")
    await page.evaluate(js("audio_hub.js") + js("av_sync.js") + "__mybAvSync(-300);")
    await page.wait_for_timeout(700)
    info = await page.evaluate(AV_INFO)
    check("createImageBitmap이 없으면 캔버스를 안 만듦", info["canvases"] == 0 and info["vids"] == [], info)
    check("안 되는 사유를 남김 (미지원)", any("미지원" in k for k in info["skipped"]), info)
    check("그래도 값은 -300으로 기억", info["ms"] == -300 and info["vms"] == 300, info)
    t0 = await page.evaluate("[...document.querySelectorAll('video')].map(v => v.currentTime)")
    await page.wait_for_timeout(400)
    t1 = await page.evaluate("[...document.querySelectorAll('video')].map(v => v.currentTime)")
    check("안 되어도 영상은 계속 재생 (까매지거나 멈추지 않음)", all(b > a for a, b in zip(t0, t1)), (t0, t1))
    await ctx.close()


# ------------------------------------------------------------------ ⛶ 제어창 화질 알약 (video_quality.js, 1.0.124)

# 유튜브 흉내 — #movie_player 에 플레이어 API를 흉내 낸 함수를 붙인다
YTQ_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><div id="movie_player" style="width:380px;height:220px"></div><script>
window.q = { cur: '1080p60', levels: ['hd1080','hd720','large','medium','small'], set: [] };
var p = document.getElementById('movie_player');
p.getPlaybackQuality = function () { return 'hd1080'; };
p.getPlaybackQualityLabel = function () { return window.q.cur; };
p.getAvailableQualityLevels = function () { return window.q.levels; };
p.setPlaybackQualityRange = function (a, b) { window.q.set.push([a, b]); };
p.setPlaybackQuality = function (a) { window.q.set.push([a]); };
</script></body></html>"""

# 유튜브가 아닌 사이트 — 화면에 보이는 영상 하나 (videoHeight만 덮어씀)
NATIVEQ_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><video id=p style="width:300px;height:200px;display:block"></video>
<video id=m style="width:300px;height:200px;display:block"></video><script>
window.S = { p: true, m: false };
function fake(v, h, key) {
  Object.defineProperty(v, 'videoHeight', { get: function () { return h; } });
  Object.defineProperty(v, 'paused', { get: function () { return window.S[key]; } });
}
fake(document.getElementById('p'), 1080, 'p');
fake(document.getElementById('m'), 480, 'm');
</script></body></html>"""


async def test_video_quality(browser):
    log("⛶ 제어창 화질 알약 (지금 해상도·고르기 — video_quality.js)")
    Q = js("video_quality.js")
    ctx, page = await new_page(browser, {"ytq.test": YTQ_PAGE})
    await page.goto("https://ytq.test/watch?v=abc")
    r = await page.evaluate(Q + "__mybQuality()")
    check("유튜브: 지금 화질·고를 수 있는 목록을 보고 ('1|지금|id:이름,…')",
          r == "1|1080p60|hd1080:1080p,hd720:720p,large:480p,medium:360p,small:240p", r)
    await page.evaluate("window.q.cur = '480p'")
    r = await page.evaluate("__mybQuality()")
    check("화질이 바뀌면 보고도 바뀜 (읽을 때마다 새로)", r.startswith("1|480p|"), r)
    await page.evaluate("window.q.cur = ''")
    r = await page.evaluate("__mybQuality()")
    check("이름이 비면 레벨(hd1080)에서 1080p로 읽음", r.startswith("1|1080p|"), r)
    check("목록 순서는 유튜브가 준 그대로 (높은 화질부터)", r.count(":") == 5, r)
    await page.evaluate(Q + "__mybQualitySet('hd1440')")
    r = await page.evaluate("window.q.set")
    check("해상도를 고르면 setPlaybackQualityRange + setPlaybackQuality로 바꿈",
          r[-2:] == [["hd1440", "hd1440"], ["hd1440"]], r)
    check("고르면 앱의 자동 화질 반복(__mybQ)을 이 페이지에서 끔 (고른 화질이 안 되돌아가게)",
          await page.evaluate("window.__mybQ") == 0)
    r = await page.evaluate("__mybQualitySet('auto')")
    check("'자동'은 default로 (자동 화질)", r is True and (await page.evaluate("window.q.set"))[-2:] == [["default", "default"], ["default"]])
    await page.evaluate("window.q.levels = []")
    r = await page.evaluate("__mybQuality()")
    check("목록이 비면 지금 화질만", r == "1|1080p|", r)
    await ctx.close()

    ctx, page = await new_page(browser, {"nativeq.test": NATIVEQ_PAGE})
    await page.goto("https://nativeq.test/")
    r = await page.evaluate(Q + "__mybQuality()")
    check("일반 사이트: 재생 중인 영상의 해상도만 ('0|480p|')", r == "0|480p|", r)
    check("일반 사이트에서는 바꾸지 않음 (false)", await page.evaluate("__mybQualitySet('hd1080')") is False)
    await page.evaluate("window.S.p = false")
    r = await page.evaluate("__mybQuality()")
    check("둘 다 재생 중이면 큰 영상(1080p)을 읽음", r == "0|1080p|", r)
    await ctx.close()

    ctx, page = await new_page(browser, {"noneq.test": HASV_PAGE})
    await page.goto("https://noneq.test/")
    r = await page.evaluate(Q + "__mybQuality()")
    check("영상이 없으면 빈 보고 ('0||') — 알약은 '화질'로 남는다", r == "0||", r)
    check("영상이 없어도 스크립트는 말없이 끝남 (false)", await page.evaluate("__mybQualitySet('auto')") is False)
    await page.evaluate(Q)
    check("여러 번 넣어도 한 번만 (window.__mybVqi — 1.0.125)", await page.evaluate("window.__mybVqi") == 1)
    await ctx.close()

    # 1.0.125 (사용자 제보): 앱은 유튜브 페이지마다 yt_quality.js를 먼저 넣는다(onPageFinished).
    # 그 스크립트의 중복 실행 방지 변수가 __mybQi였고 이 파일도 같은 이름을 써서, 유튜브에서는
    # 이 파일이 통째로 건너뛰어져 __mybQuality가 아예 없었다(알약이 '화질'에서 안 바뀜).
    ctx, page = await new_page(browser, {"youtube.com": YTQ_PAGE})
    await page.goto("https://www.youtube.com/watch?v=abc")
    both = js("yt_quality.js") + Q
    r = await page.evaluate(both + "[typeof __mybQuality, typeof __mybQualitySet]")
    check("유튜브: yt_quality.js를 먼저 넣어도 __mybQuality·__mybQualitySet가 정의됨 (1.0.125)",
          r == ["function", "function"], r)
    r = await page.evaluate("__mybQuality()")
    check("유튜브: 그 뒤에도 화질 보고가 정상 ('1|지금|id:이름,…')",
          r == "1|1080p60|hd1080:1080p,hd720:720p,large:480p,medium:360p,small:240p", r)
    await page.evaluate("__mybQualitySet('hd720')")
    r = await page.evaluate("window.q.set")
    check("유튜브: 그 뒤에도 해상도를 바꿀 수 있음", r[-2:] == [["hd720", "hd720"], ["hd720"]], r)
    r = await page.evaluate("[window.__mybQi, window.__mybVqi]")
    check("두 스크립트가 서로 다른 변수로 한 번씩만 돎 (__mybQi=1 · __mybVqi=1)", r == [1, 1], r)
    await ctx.close()


# 이 묶음의 테스트 (원래 순서)

# ------------------------------------------------------------------ 🎵 음장 효과 + 이퀄라이저 (2.0.75, sound_fx.js + audio_hub.js)

SFX_INFO = "__mybSoundFxInfo()"
HUB_INFO = "__mybAudioInfo()"


async def test_sound_fx(browser):
    log("🎵 음장 효과 + 이퀄라이저 (2.0.75 — 싱크와 소리 통로 공유)")
    csp = {"Content-Security-Policy": "require-trusted-types-for 'script'"}
    ctx, page = await new_page(browser, {"sfx.test": AV_PAGE}, headers=csp)
    await page.goto("https://sfx.test/")
    await page.wait_for_function("['same','blob','cross'].every(i => document.getElementById(i).readyState >= 2)", timeout=8000)
    # 통로 없이 음장만 들어오면 아무것도 안 하고 멈추지 않음
    r = await page.evaluate(js("sound_fx.js") + "[__mybSoundFx(2,60,[0,0,0,0,0,0,0]), __mybSoundFxInfo()]")
    check("통로(audio_hub)가 없으면 아무것도 안 함 (오류 없음)", r[0] is False and r[1]["hub"] is False, r)
    await ctx.close()

    ctx, page = await new_page(browser, {"sfx.test": AV_PAGE}, headers=csp)
    await page.goto("https://sfx.test/")
    await page.wait_for_function("['same','blob','cross'].every(i => document.getElementById(i).readyState >= 2)", timeout=8000)
    await page.evaluate(js("audio_hub.js") + js("sound_fx.js") + "__mybSoundFx(0,60,[0,0,0,0,0,0,0]);")
    hub = await page.evaluate(HUB_INFO)
    check("원음 + EQ 0이면 아무 영상도 잡지 않음 (Web Audio 안 씀)", hub["chains"] == 0 and hub["state"] == "none", hub)
    await page.evaluate("__mybSoundFx(2,60,[0,0,0,0,0,0,0])")
    await page.wait_for_timeout(300)
    info = await page.evaluate(SFX_INFO)
    hub = await page.evaluate(HUB_INFO)
    check("콘서트홀: 같은 출처·blob 영상만 통로에 끼움 (2개, Trusted Types CSP에서도)",
          info["on"] and info["chains"] == 2 and info["inserted"] == 2 and hub["state"] == "running", (info, hub))
    check("다른 출처 영상은 건너뜀 (무음 방지)", any("other.test" in k for k in hub["skipped"]), hub)
    # 싱크를 나중에 켜도 같은 통로를 씀 (영상 소리는 한 번만 잡을 수 있다)
    await page.evaluate(js("av_sync.js") + "__mybAvSync(200);")
    av = await page.evaluate(AV_INFO)
    check("음장 뒤에 싱크를 켜도 같은 통로에 지연 200ms (두 번 잡기 오류 없음)",
          sorted(l["id"] for l in av["linked"]) == ["blob", "same"] and all(l["node"] == 200 for l in av["linked"])
          and not any("연결 실패" in k for k in av["skipped"]), av)
    check("통로는 영상마다 하나 (2개 그대로)", (await page.evaluate(HUB_INFO))["chains"] == 2)
    # 모든 효과·이퀄라이저 끝값에서 오류 없이
    errs = await page.evaluate("""() => { var bad = [];
        for (var p = 0; p <= 6; p++) { try { __mybSoundFx(p, 100, [12,-12,12,-12,12,-12,12]); } catch (e) { bad.push(p + ':' + e); } }
        return bad; }""")
    check("효과 7가지 × EQ 끝값(±12dB) 모두 오류 없음", errs == [], errs)
    info = await page.evaluate("__mybSoundFx(9, 500, [99,-99,'x']), __mybSoundFxInfo()")
    check("범위 밖 값은 잘라 냄 (효과 6·강도 100·EQ ±12·이상한 값 0)",
          info["p"] == 6 and info["k"] == 100 and info["eq"][:3] == [12, -12, 0], info)
    t0 = await page.evaluate(AV_CLOCK)
    await page.wait_for_timeout(500)
    t1 = await page.evaluate(AV_CLOCK)
    check("효과를 끼운 뒤에도 영상은 계속 재생", t1[0] > t0[0] and t1[1] > t0[1], (t0, t1))
    # 끄면 빼서 그냥 통과, 싱크 지연은 그대로
    await page.evaluate("__mybSoundFx(0,60,[0,0,0,0,0,0,0])")
    info = await page.evaluate(SFX_INFO)
    av = await page.evaluate(AV_INFO)
    check("끄면 끼움을 빼서 그냥 통과 (통로·싱크 지연 200 그대로)",
          not info["on"] and info["inserted"] == 0 and all(l["node"] == 200 for l in av["linked"]), (info, av))
    # EQ만 켜도 끼움
    await page.evaluate("__mybSoundFx(0,0,[0,0,0,4,0,0,0])")
    check("원음이어도 EQ만 바꾸면 끼움", (await page.evaluate(SFX_INFO))["inserted"] == 2)
    # 두 번 넣어도 하나만
    await page.evaluate("window.__s = window.__mybSoundFx;" + js("audio_hub.js") + js("sound_fx.js"))
    check("두 번 넣어도 하나만 (함수 그대로)", await page.evaluate("window.__s === window.__mybSoundFx"))
    await ctx.close()

    # 반대 순서: 싱크가 먼저 잡고 음장이 나중
    ctx, page = await new_page(browser, {"sfx2.test": AV_PAGE})
    await page.goto("https://sfx2.test/")
    await page.wait_for_function("['same','blob','cross'].every(i => document.getElementById(i).readyState >= 2)", timeout=8000)
    await page.evaluate(js("audio_hub.js") + js("av_sync.js") + "__mybAvSync(150);")
    await page.wait_for_timeout(300)
    await page.evaluate(js("audio_hub.js") + js("sound_fx.js") + "__mybSoundFx(5,80,[0,0,0,0,0,0,0]);")
    await page.wait_for_timeout(200)
    info = await page.evaluate(SFX_INFO)
    av = await page.evaluate(AV_INFO)
    check("싱크가 먼저 잡은 통로에 음장이 끼움 (3D 넓게) + 지연 150 그대로",
          info["inserted"] == 2 and info["chains"] == 2 and all(l["node"] == 150 for l in av["linked"])
          and not any("연결 실패" in k for k in av["skipped"]), (info, av))
    await ctx.close()


TONE_PAGE = """<!doctype html><html><body><audio id=tone src="/tone.wav" loop></audio>
<script>document.getElementById('tone').play();</script></body></html>"""


async def test_sound_fx_level(browser):
    log("🎵 음장 효과 — 효과를 끼워도 소리가 실제로 흐름 (무음 방지, 2.0.75)")
    ctx, page = await new_page(browser, {"tone.test": TONE_PAGE})
    await page.goto("https://tone.test/")
    await page.wait_for_function("document.getElementById('tone').readyState >= 2 && !document.getElementById('tone').paused", timeout=8000)
    await page.evaluate(js("audio_hub.js") + js("sound_fx.js") + "__mybSoundFx(0,0,[0,0,0,1,0,0,0]);")
    await page.wait_for_timeout(300)
    # 통로 끝(fxOut)에 분석기를 달아 소리 크기(RMS)를 잰다
    ok = await page.evaluate("""() => { var ch = document.getElementById('tone').__mybChain; if (!ch) return false;
        var an = ch.ctx.createAnalyser(); an.fftSize = 2048; ch.fxOut.connect(an); window.__an = an; return true; }""")
    check("소리 통로가 만들어짐 (같은 출처 오디오)", ok)
    rms = """() => new Promise(res => setTimeout(() => { var a = new Float32Array(window.__an.fftSize);
        window.__an.getFloatTimeDomainData(a); var s = 0; for (var i = 0; i < a.length; i++) s += a[i] * a[i];
        res(Math.sqrt(s / a.length)); }, 400))"""
    levels = {}
    for p, name in enumerate(["원음+EQ", "영화관", "콘서트홀", "저음 강조", "목소리 또렷", "3D 넓게", "밤 모드"]):
        await page.evaluate(f"__mybSoundFx({p}, 80, [0,0,0,1,0,0,0])")
        levels[name] = round(await page.evaluate(rms), 3)
    log("    레벨 " + str(levels))
    check("효과 7가지 모두 소리가 흐름 (RMS > 0.02)", all(v > 0.02 for v in levels.values()), levels)
    check("EQ를 끝까지 올려도 리미터가 찢어지지 않게 (RMS < 0.95)",
          (await page.evaluate("__mybSoundFx(3,100,[12,12,12,12,12,12,12])") is not None)
          and await page.evaluate(rms) < 0.95)
    await page.evaluate("__mybSoundFx(0,0,[0,0,0,0,0,0,0])")
    check("끄면 그냥 통과 — 소리 그대로 흐름", await page.evaluate(rms) > 0.02)
    await ctx.close()


YT_LIKE_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head><body style="margin:0">
<div style="height:40px"></div>
<div id=player style="position:relative;width:320px;height:180px;background:#000">
  <div class=html5-video-container><video id=same src="/v.webm" muted loop playsinline
    style="position:absolute;left:0;top:0;width:320px;height:180px"></video></div>
  <div id=ctrl style="position:absolute;left:120px;top:60px;width:80px;height:60px;background:rgb(255,0,0)"></div>
</div>
<div style="height:2000px"></div>
<script>document.getElementById('same').play();</script></body></html>"""


async def test_av_sync_neg_controls(browser):
    log("🎧 싱크 조절 — 영상 늦추기 캔버스가 사이트 컨트롤을 가리지 않음 (2.0.76)")
    ctx, page = await new_page(browser, {"ytl.test": YT_LIKE_PAGE})
    await page.goto("https://ytl.test/")
    await page.wait_for_function("document.getElementById('same').readyState >= 2", timeout=8000)
    await page.evaluate(js("audio_hub.js") + js("av_sync.js") + "__mybAvSync(-300);")
    await page.wait_for_function("__mybAvSyncInfo().vids.length === 1 && __mybAvSyncInfo().vids[0].shown", timeout=6000)
    await page.wait_for_timeout(300)
    st = await page.evaluate("""() => { var cv = document.querySelector('canvas[data-myb-avcanvas]'), v = document.getElementById('same');
        var a = cv.getBoundingClientRect(), b = v.getBoundingClientRect();
        return { sib: cv.previousSibling === v, z: getComputedStyle(cv).zIndex, pe: getComputedStyle(cv).pointerEvents,
                 dx: Math.abs(a.left - b.left) + Math.abs(a.top - b.top), dw: Math.abs(a.width - b.width) + Math.abs(a.height - b.height) }; }""")
    check("캔버스는 영상 바로 뒤 형제 + 층은 영상과 같음 (z-index 최대 아님)", st["sib"] and st["z"] == "auto", st)
    check("캔버스가 영상 위에 정확히 겹침 + 터치 통과", st["dx"] < 1 and st["dw"] < 1 and st["pe"] == "none", st)
    # CI에는 PIL이 없다 → 1×1 화면 조각 PNG를 zlib로 직접 풂 (한 줄짜리라 필터를 되돌릴 것이 없음)
    import struct
    import zlib
    png = await page.screenshot(clip={"x": 160, "y": 40 + 90, "width": 1, "height": 1})
    pos, idat = 8, b""
    while pos < len(png):
        n = struct.unpack(">I", png[pos:pos + 4])[0]
        if png[pos + 4:pos + 8] == b"IDAT":
            idat += png[pos + 8:pos + 8 + n]
        pos += 12 + n
    raw = zlib.decompress(idat)
    px = tuple(raw[1:4])
    check("사이트 컨트롤(빨간 상자)이 캔버스 위에 그대로 보임 (유튜브 컨트롤 가림 고침)",
          px[0] > 200 and px[1] < 60 and px[2] < 60, px)
    # 페이지를 내려도 캔버스가 영상을 따라감 (body 기준 고정 위치가 아니라 영상 틀 안)
    await page.evaluate("window.scrollTo(0, 100)")
    await page.wait_for_timeout(600)
    st = await page.evaluate("""() => { var a = document.querySelector('canvas[data-myb-avcanvas]').getBoundingClientRect(),
        b = document.getElementById('same').getBoundingClientRect(); return Math.abs(a.top - b.top) + Math.abs(a.left - b.left); }""")
    check("스크롤해도 캔버스가 영상과 같은 자리", st < 1, st)
    await page.evaluate("__mybAvSync(0)")
    check("끄면 캔버스 정리", (await page.evaluate(AV_INFO))["canvases"] == 0)
    await ctx.close()

TESTS = [test_aspect, test_aspect_idle, test_hook, test_media_control, test_has_video, test_video_seek, test_av_sync,
         test_av_sync_neg, test_av_sync_neg_controls, test_av_sync_neg_fallback, test_sound_fx, test_sound_fx_level, test_video_quality]
