"""테스트 공통: 경로·스크립트 읽기·결과 기록(check·log)·흉내 페이지(new_page)·가짜 영상 도우미.

여러 테스트가 한 브라우저에서 동시에 돌 수 있어서, 출력(log·check)은 테스트마다 모았다가
그 테스트가 끝날 때 한 번에 찍음 (run_tests.py의 run_one). 결과 목록 results는 모두 함께 씀.
"""
import contextvars
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
JS_DIR = ROOT / "app/src/main/assets/js"
VIDEO = (ROOT / "tests/fixtures/v.webm").read_bytes()


def _tone_wav():
    """440Hz 사인파 1초 (스테레오 16bit 22050Hz) — 음장 효과 통로에 소리가 실제로 흐르는지 재는 용 (2.0.75)"""
    import io
    import math
    import struct
    import wave
    rate, n = 22050, 22050
    buf = io.BytesIO()
    w = wave.open(buf, "wb")
    w.setnchannels(2)
    w.setsampwidth(2)
    w.setframerate(rate)
    frames = bytearray()
    for i in range(n):
        v = int(12000 * math.sin(2 * math.pi * 440 * i / rate))
        frames += struct.pack("<hh", v, v)
    w.writeframes(bytes(frames))
    w.close()
    return buf.getvalue()


TONE = _tone_wav()

__all__ = ["ROOT", "JS_DIR", "VIDEO", "js", "results", "check", "log", "new_page", "FAKE_VIDEO_JS", "HASV_PAGE", "TICK_COUNTER", "TICKS"]


def js(name):
    return (JS_DIR / name).read_text(encoding="utf-8") + "\n"


results = []
_out = contextvars.ContextVar("myb_test_out", default=None)  # 지금 테스트의 출력 모음 (없으면 바로 찍음)


def log(msg):
    buf = _out.get()
    if buf is None:
        print(msg)
    else:
        buf.append(msg)


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    log(("  PASS " if ok else "  FAIL ") + name + ("" if ok else "  → " + str(detail)))


async def new_page(browser, pages, headers=None, sent=None):
    """pages: {경로 접두어: html}. 모든 주소를 가짜로 응답한다.

    headers: 흉내 페이지 응답에 붙일 헤더 (예: 유튜브의 `require-trusted-types-for 'script'` CSP — 2.0.28).
    sent: 리스트를 넘기면 페이지가 실제로 보낸 요청마다 {url, method, body(bytes|None), post_data(str|None)}를 쌓는다 (1.0.9 요청 본문 확인용).
    """
    ctx = await browser.new_context(viewport={"width": 400, "height": 700}, has_touch=True, is_mobile=True)
    page = await ctx.new_page()
    extra = headers or {}

    async def handle(route):
        url = route.request.url
        if sent is not None:
            try:
                body = route.request.post_data_buffer
            except Exception:
                body = None
            try:
                pd = route.request.post_data
            except Exception:
                pd = None
            sent.append({"url": url, "method": route.request.method, "body": body, "post_data": pd})
        if url.endswith(".webm"):
            await route.fulfill(body=VIDEO, content_type="video/webm")
            return
        if url.endswith(".wav"):
            await route.fulfill(body=TONE, content_type="audio/wav")
            return
        for prefix, html in pages.items():
            if prefix in url:
                await route.fulfill(body=html, content_type="text/html; charset=utf-8", headers=extra)
                return
        await route.fulfill(status=404, body="")

    await page.route("**/*", handle)
    return ctx, page


# 가짜 영상 (video·youtube 묶음이 같이 씀)
FAKE_VIDEO_JS = """function fakeVideo(v, st) {
  ['currentTime'].forEach(function (k) { Object.defineProperty(v, k, { get: function () { return st.t; },
    set: function (x) { st.t = x; st.seeks = (st.seeks || 0) + 1; } }); });
  Object.defineProperty(v, 'duration', { get: function () { return st.d; } });
  Object.defineProperty(v, 'paused', { get: function () { return !!st.paused; } });
  Object.defineProperty(v, 'ended', { get: function () { return !!st.ended; } });
  Object.defineProperty(v, 'currentSrc', { get: function () { return st.src || ''; } });
  if (st.seekable) Object.defineProperty(v, 'seekable', { get: function () { return st.seekable; } });
  return st;
}"""


# 글만 있는 흉내 페이지 (video의 has_video·video_fx 묶음이 같이 씀)
HASV_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><p>글만 있는 페이지</p><div style="height:3000px"></div></body></html>"""


# 타이머 세기 (할 일 없을 때 쉬는지 확인용): 이 뒤에 만든 setInterval 콜백이 돈 횟수를 window.__tk['interval 500'] 등에 셈.
# 스크립트를 넣기 '전에' 넣을 것. TICKS(ms) = 그 주기 타이머의 지금까지 횟수
TICK_COUNTER = """(function(){if(window.__tk)return;window.__tk={};var si=window.setInterval;
window.setInterval=function(f,ms){var k='interval '+ms;var g=function(){window.__tk[k]=(window.__tk[k]||0)+1;return f.apply(this,arguments)};return si.call(window,g,ms)};})();"""
TICKS = "(ms => (window.__tk && window.__tk['interval ' + ms]) || 0)"
