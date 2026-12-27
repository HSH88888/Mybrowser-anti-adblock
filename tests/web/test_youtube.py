"""웹페이지 스크립트 테스트 — 유튜브 (쇼츠 자동 넘김·화질·재생 속도·이어보기·영상 위 버튼 줄·광고 자동 새로고침).
진입점: python3 tests/run_tests.py youtube"""
import asyncio
import json
import re
import time
from urllib.parse import unquote

from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


# ------------------------------------------------------------------ 쇼츠 자동 넘김

SHORTS_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"><style>
body{margin:0}#sc{height:100vh;overflow-y:scroll;scroll-snap-type:y mandatory}
.it{height:100vh;scroll-snap-align:start}video{width:100%;height:100%;object-fit:cover}</style></head><body>
<div id=sc></div><script>
var MODE=new URLSearchParams(location.search).get('m')||'scroll';
var sc=document.getElementById('sc');var ids=['A','B','C','D','E'];
ids.forEach(function(id){var d=document.createElement('div');d.className='it';var v=document.createElement('video');
v.src='/v.webm';v.muted=true;v.loop=true;v.playsInline=true;d.appendChild(v);sc.appendChild(d);});
function cur(){return location.pathname.split('/')[2];}
function go(){var i=ids.indexOf(cur());sc.scrollTop=(i+1)*innerHeight;sync();}
if(MODE!=='scroll')sc.style.overflow='hidden';
if(MODE==='button'){var nb=document.createElement('div');nb.id='navigation-button-down';
nb.innerHTML='<button style="position:fixed;right:10px;top:50%;z-index:9">v</button>';document.body.appendChild(nb);
nb.querySelector('button').onclick=go;}
if(MODE==='key')document.addEventListener('keydown',function(e){if(e.key==='ArrowDown')go();});
if(MODE==='touch'){var ty=0;document.addEventListener('touchstart',function(e){ty=e.touches[0].clientY;});
document.addEventListener('touchend',function(e){if(ty-e.changedTouches[0].clientY>80)go();});}
function sync(){var i=Math.round(sc.scrollTop/innerHeight);var id=ids[i];
if(id!==cur())history.pushState({},'','/shorts/'+id+location.search);
document.querySelectorAll('video').forEach(function(v,j){if(j===i)v.play();else v.pause();});}
sc.addEventListener('scroll',function(){clearTimeout(window.__t);window.__t=setTimeout(sync,150);});
setTimeout(sync,100);
</script></body></html>"""


async def test_shorts(browser):
    log("쇼츠 자동 넘김")

    # 방식마다 11초씩 지켜봐야 해서, 다섯 경우를 따로 창을 열어 동시에 봄 (확인 내용·순서는 그대로)
    async def on_mode(mode, need):
        ctx, page = await new_page(browser, {"/shorts/": SHORTS_PAGE})
        await page.goto(f"https://m.youtube.com/shorts/A?m={mode}")
        await page.evaluate(js("shorts_next.js") + "window.__mybSN=true;")
        seen = []
        for _ in range(22):
            await page.wait_for_timeout(500)
            p = await page.evaluate("location.pathname")
            if not seen or seen[-1] != p:
                seen.append(p)
        ids = [p.split("/")[2] for p in seen]
        ok = len(ids) >= need + 1 and ids == ["ABCDE"[i] for i in range(len(ids))]
        await ctx.close()
        return f"켬 · {mode} 방식으로 한 개씩 넘어감", ok, ids

    async def off():
        ctx, page = await new_page(browser, {"/shorts/": SHORTS_PAGE})
        await page.goto("https://m.youtube.com/shorts/A?m=scroll")
        await page.evaluate(js("shorts_next.js") + "window.__mybSN=false;")
        await page.wait_for_timeout(5000)
        ok = await page.evaluate("location.pathname") == "/shorts/A"
        await ctx.close()
        return "끔 · 같은 영상 반복", ok, ""

    done = await asyncio.gather(*[on_mode(m, n) for m, n in [("scroll", 2), ("button", 2), ("key", 1), ("touch", 2)]],
                                off())
    for name, ok, detail in done:
        check(name, ok, detail)


# ------------------------------------------------------------------ 유튜브 화질

YT_PAGE = """<!doctype html><html><body><div id="movie_player"></div><script>
var p=document.getElementById('movie_player');p.q='medium';p.calls=0;
p.getAvailableQualityLevels=function(){return ['hd2160','hd1440','hd1080','hd720','large','medium','auto'];};
p.getPlaybackQuality=function(){return p.q;};p.setPlaybackQualityRange=function(a){p.calls++;p.q=a;};
p.getVideoData=function(){return {video_id:'X'};};
</script></body></html>"""


async def test_quality(browser):
    log("유튜브 화질 자동 선택")
    for cap, want in [(9, "hd2160"), (7, "hd1440"), (6, "hd1080"), (5, "hd720"), (0, "medium")]:
        ctx, page = await new_page(browser, {"youtube.com": YT_PAGE})
        await page.goto("https://m.youtube.com/watch?v=X")
        await page.evaluate(f"window.__mybQ={cap};" + js("yt_quality.js") + "__mybQfix&&__mybQfix();")
        q = await page.evaluate("document.getElementById('movie_player').q")
        check(f"한도 {cap} → {want}", q == want, q)
        await ctx.close()
    ctx, page = await new_page(browser, {"youtube.com": YT_PAGE})
    await page.goto("https://m.youtube.com/watch?v=X")
    await page.evaluate("window.__mybQ=9;" + js("yt_quality.js") + "__mybQfix();__mybQfix();")
    await page.evaluate("document.getElementById('movie_player').q='large';__mybQfix();")
    check("직접 바꾼 화질은 그대로 둠", await page.evaluate("document.getElementById('movie_player').q") == "large")
    await ctx.close()
    ctx, page = await new_page(browser, {"example.com": YT_PAGE})
    await page.goto("https://example.com/")
    await page.evaluate("window.__mybQ=9;" + js("yt_quality.js"))
    check("유튜브가 아닌 곳에서는 아무것도 안 함", await page.evaluate("!window.__mybQfix"))
    await ctx.close()


# ------------------------------------------------------------------ 재생 속도 (video_speed.js)

# 유튜브 흉내: 새 영상(loadedmetadata)마다 100ms 뒤 속도를 1로 되돌림
SPEED_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><video id=a src="/v.webm" muted loop playsinline autoplay style="width:320px;height:180px"></video>
<script>document.addEventListener('loadedmetadata', function (e) {
  setTimeout(function () { e.target.playbackRate = 1; }, 100); }, true);
document.getElementById('a').play();</script></body></html>"""

RATE = "(id => document.getElementById(id).playbackRate)"


async def test_video_speed(browser):
    log("재생 속도 (video_speed.js)")
    ctx, page = await new_page(browser, {"speed.test": SPEED_PAGE})
    await page.goto("https://speed.test/")
    await page.wait_for_timeout(400)
    await page.evaluate(js("video_speed.js") + "__mybSpeed(1.5)")
    await page.wait_for_timeout(900)
    check("넣으면 재생 중 영상이 1.5배", await page.evaluate(RATE + "('a')") == 1.5)
    # 새 영상 (src 바뀜) → 페이지가 1로 되돌려도 다시 1.5
    await page.evaluate("var v = document.getElementById('a'); v.src = '/b.webm'; v.play();")
    await page.wait_for_timeout(1300)
    r = await page.evaluate(RATE + "('a')")
    check("새 영상(src 바뀜) → 페이지가 1로 되돌려도 다시 1.5배", r == 1.5, r)
    # 잠깐(2초 재생 + 1.5초)이 지난 뒤 바꾼 속도는 그대로 (유튜브 자체 메뉴)
    await page.wait_for_timeout(3200)
    await page.evaluate("document.getElementById('a').playbackRate = 1.25")
    await page.wait_for_timeout(1500)
    r = await page.evaluate(RATE + "('a')")
    check("재생 중 페이지(유튜브 메뉴)로 바꾼 속도는 존중 (싸우지 않음)", r == 1.25, r)
    # 다음 새 영상엔 다시 우리 값
    await page.evaluate("var v = document.getElementById('a'); v.src = '/v.webm'; v.play();")
    await page.wait_for_timeout(1300)
    r = await page.evaluate(RATE + "('a')")
    check("그다음 새 영상엔 다시 1.5배", r == 1.5, r)
    # 지켜 주는 잠깐 동안이라도 화면을 만지고 바꾼 속도는 바로 존중
    await page.evaluate("var v = document.getElementById('a'); v.src = '/b.webm'; v.play();")
    await page.wait_for_timeout(800)
    await page.evaluate("window.dispatchEvent(new Event('touchstart')); document.getElementById('a').playbackRate = 2;")
    await page.wait_for_timeout(1300)
    r = await page.evaluate(RATE + "('a')")
    check("화면을 만지고 바꾼 속도(2배)는 새 영상 직후라도 그대로", r == 2, r)
    # 나중에 생긴 영상 요소 (쇼츠·피드 등)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'b'; v.src = '/v.webm'; v.muted = true; v.loop = true;
        v.style.cssText = 'width:200px;height:120px'; document.body.appendChild(v); v.play(); }""")
    await page.wait_for_timeout(1300)
    r = await page.evaluate(RATE + "('b')")
    check("나중에 생긴 영상도 1.5배", r == 1.5, r)
    # 앱에서 직접 고름 → 지금 영상 모두 (사용자가 바꾼 것 포함)
    await page.evaluate("__mybSpeed(2.5, true)")
    await page.wait_for_timeout(200)
    r = await page.evaluate("[" + RATE + "('a'), " + RATE + "('b')]")
    check("앱에서 2.5배를 고르면 지금 영상 모두 2.5배", r == [2.5, 2.5], r)
    # 1배로 되돌리기: 우리가 건 것만 1, 그사이 페이지에서 바꾼 건 그대로
    await page.wait_for_timeout(3500)
    await page.evaluate("document.getElementById('a').playbackRate = 1.75")
    await page.evaluate("__mybSpeed(1, true)")
    await page.wait_for_timeout(300)
    r = await page.evaluate("[" + RATE + "('a'), " + RATE + "('b')]")
    check("1배로 되돌리면 우리가 건 영상만 1배 (페이지에서 바꾼 1.75배는 그대로)", r == [1.75, 1], r)
    # 1배일 때는 새 영상도 안 건드림
    await page.evaluate("var v = document.getElementById('b'); v.src = '/b.webm'; v.play(); setTimeout(function () { v.playbackRate = 0.8; }, 400);")
    await page.wait_for_timeout(1300)
    r = await page.evaluate(RATE + "('b')")
    check("1배일 때는 새 영상 속도도 안 건드림", r == 0.8, r)
    # 두 번 넣어도 하나
    f1 = await page.evaluate("window.__mybSpeed.toString().length + ':' + (window.__x = window.__mybSpeed, 1)")
    await page.evaluate(js("video_speed.js") + "__mybSpeed(1.5)")
    check("두 번 넣어도 하나만 돎", await page.evaluate("window.__x === window.__mybSpeed"), f1)
    await ctx.close()


# ------------------------------------------------------------------ 유튜브 이어보기 (yt_resume.js)

# 유튜브 흉내 SPA: nav(id, 길이, 덧붙일 주소) = 주소가 먼저 바뀌고 300ms 뒤 영상이 바뀜 (처음 위치 st0)
YT_WATCH = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><div id=movie_player><video style="width:400px;height:225px;display:block"></video></div><script>
""" + FAKE_VIDEO_JS + """
var p = document.getElementById('movie_player'), v = p.querySelector('video');
var id0 = new URLSearchParams(location.search).get('v') || '';
window.ST = fakeVideo(v, { t: 0, d: 600, src: 'blob:' + id0 });
p.vid = id0;
p.getVideoData = function () { return { video_id: p.vid }; };
window.nav = function (id, d, extra, path, t0) {
  history.pushState({}, '', (path || '/watch?v=') + id + (extra || ''));
  setTimeout(function () { ST.src = 'blob:' + id; ST.d = d; ST.t = t0 || 0; p.vid = id;
    v.dispatchEvent(new Event('loadedmetadata')); }, 300);
};
window.saved = function () { try { return JSON.parse(localStorage.getItem('mybYtResume') || '{}'); } catch (e) { return 'bad'; } };
window.noteText = function () { var n = document.getElementById('myb-yt-resume-note');
  return n && getComputedStyle(n).display !== 'none' && n.style.opacity !== '0' ? n.textContent : null; };
</script></body></html>"""

A, B, C, D, E, F, G, H, I, J = ("vidAAAAAAAA", "vidBBBBBBBB", "vidCCCCCCCC", "vidDDDDDDDD", "vidEEEEEEEE",
                                "vidFFFFFFFF", "vidGGGGGGGG", "vidHHHHHHHH", "vidIIIIIIII", "vidJJJJJJJJ")


async def test_yt_resume(browser):
    log("유튜브 이어보기 (yt_resume.js)")
    ctx, page = await new_page(browser, {"youtube.com": YT_WATCH, "example.com": YT_WATCH})
    await page.goto(f"https://m.youtube.com/watch?v={A}")
    await page.evaluate(js("yt_resume.js") + "__mybYtResume(true)")
    PAUSE = "document.querySelector('video').dispatchEvent(new Event('pause'))"
    await page.evaluate("ST.t = 95.6;" + PAUSE)
    s = await page.evaluate("saved()")
    check("일시정지 때 위치 저장 (id별, 길이 함께)", s.get(A, {}).get("t") == 95 and s[A].get("d") == 600, s)
    await page.evaluate("ST.t = 130")
    await page.wait_for_timeout(5600)
    s = await page.evaluate("saved()")
    check("5초마다 저장", s.get(A, {}).get("t") == 130, s)
    await page.evaluate("ST.t = 585;" + PAUSE)
    s = await page.evaluate("saved()")
    check("끝에서 20초 안이면 기록 지움", A not in s, s)
    # 주소만 바뀌고 영상은 아직 옛것 → 옛 위치를 새 id로 저장하지 않음
    await page.evaluate("ST.t = 400; localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 100, d: 600, at: 1}}));" % repr(E))
    await page.evaluate(f"nav('{E}', 600)")
    await page.evaluate(PAUSE)
    s = await page.evaluate("saved()")
    check("SPA: 영상이 바뀌기 전엔 옛 영상 위치(400)를 새 id로 저장 안 함", s.get(E, {}).get("t") == 100, s)
    await page.wait_for_timeout(700)
    r = await page.evaluate("[ST.t, noteText()]")
    check("다시 연 영상은 저장 위치로 + 안내 '⏯ 1:40부터 이어보기'", r == [100, "⏯ 1:40부터 이어보기"], r)
    await page.wait_for_timeout(3600)
    check("안내는 3초 뒤 사라짐", await page.evaluate("noteText()") is None)
    # 3:21 형식 + 유튜브가 처음으로 되돌리면 다시
    await page.evaluate("localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 201, d: 600, at: 1}}));" % repr(D))
    await page.evaluate(f"nav('{D}', 600)")
    await page.wait_for_timeout(500)
    r = await page.evaluate("[ST.t, noteText()]")
    check("3분 21초 → '⏯ 3:21부터 이어보기'", r == [201, "⏯ 3:21부터 이어보기"], r)
    await page.evaluate("ST.t = 0")
    await page.wait_for_timeout(1200)
    r = await page.evaluate("ST.t")
    check("옮긴 직후 플레이어가 처음으로 되돌리면 한 번 더 옮김", r == 201, r)
    # t= 있으면 이어보기 안 함
    await page.evaluate("localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 200, d: 600, at: 1}}));" % repr(F))
    await page.evaluate(f"nav('{F}', 600, '&t=10s')")
    await page.wait_for_timeout(1500)
    r = await page.evaluate("[ST.t, noteText()]")
    check("주소에 t= 있으면 이어보기 안 함", r == [0, None], r)
    # 쇼츠 제외 (복원도 저장도 안 함)
    await page.evaluate("localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 200, d: 600, at: 1}}));" % repr(G))
    await page.evaluate(f"nav('{G}', 600, '', '/shorts/')")
    await page.wait_for_timeout(1500)
    await page.evaluate("ST.t = 100;" + PAUSE)
    r = await page.evaluate(f"[ST.t, saved()['{G}'].t]")
    check("쇼츠는 이어보기·저장 안 함", r == [100, 200], r)
    # 짧은 영상(60초 미만)·30초 전은 저장 안 함
    await page.evaluate("localStorage.removeItem('mybYtResume')")
    await page.evaluate(f"nav('{C}', 50)")
    await page.wait_for_timeout(1500)
    await page.evaluate("ST.t = 40;" + PAUSE)
    await page.evaluate(f"nav('{B}', 600)")
    await page.wait_for_timeout(1500)
    await page.evaluate("ST.t = 20;" + PAUSE)
    s = await page.evaluate("saved()")
    check("60초 미만 영상·30초 전 위치는 저장 안 함", C not in s and B not in s, s)
    # 광고(길이 다름·ad-showing) 중엔 안 옮기고, 본 영상이 되면 옮김
    await page.evaluate("localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 200, d: 600, at: 1}}));" % repr(I))
    await page.evaluate(f"document.getElementById('movie_player').classList.add('ad-showing'); nav('{I}', 15)")
    await page.wait_for_timeout(1500)
    r = await page.evaluate("ST.t")
    check("광고 중엔 이어보기 안 함", r == 0, r)
    await page.evaluate("document.getElementById('movie_player').classList.remove('ad-showing'); ST.d = 600; ST.t = 0;")
    await page.wait_for_timeout(1300)
    r = await page.evaluate("ST.t")
    check("광고가 끝나 본 영상이 되면 저장 위치로", r == 200, r)
    # 이미 5초 넘게 재생 중이면(유튜브 자체 이어보기 등) 안 옮김
    await page.evaluate("localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 200, d: 600, at: 1}}));" % repr(J))
    await page.evaluate(f"nav('{J}', 600, '', null, 50)")
    await page.wait_for_timeout(1500)
    r = await page.evaluate("ST.t")
    check("이미 5초 넘게 진행된 영상은 안 옮김", r == 50, r)
    # 최대 200개, 오래된 것부터 버림
    await page.evaluate("""() => { var o = {}; for (var i = 0; i < 205; i++) o['old' + (1000 + i)] = { t: 100, d: 600, at: 1000 + i };
        localStorage.setItem('mybYtResume', JSON.stringify(o)); }""")
    await page.evaluate(f"nav('{H}', 600)")
    await page.wait_for_timeout(1500)
    await page.evaluate("ST.t = 77;" + PAUSE)
    r = await page.evaluate(f"(() => {{ var s = saved(); return [Object.keys(s).length, !!s['{H}'], !!s.old1000, !!s.old1005, !!s.old1006]; }})()")
    check("최대 200개 — 오래된 것부터 버림", r == [200, True, False, False, True], r)
    # 끄면 저장·복원 안 함
    await page.evaluate("__mybYtResume(false); localStorage.setItem('mybYtResume', JSON.stringify({%s: {t: 300, d: 600, at: 1}}));" % repr(A))
    await page.evaluate(f"nav('{A}', 600)")
    await page.wait_for_timeout(1500)
    await page.evaluate("ST.t = 0")
    await page.wait_for_timeout(1200)
    await page.evaluate("ST.t = 150;" + PAUSE)
    r = await page.evaluate(f"[ST.t, saved()['{A}'].t]")
    check("끄면 복원·저장 안 함", r == [150, 300], r)
    # 두 번 넣어도 하나
    await page.evaluate("window.__x = window.__mybYtResume")
    await page.evaluate(js("yt_resume.js") + "__mybYtResume(true)")
    check("두 번 넣어도 하나만 돎", await page.evaluate("window.__x === window.__mybYtResume"))
    await ctx.close()
    # 유튜브가 아닌 곳에서는 아무것도 안 함
    ctx, page = await new_page(browser, {"example.com": YT_WATCH})
    await page.goto(f"https://example.com/watch?v={A}")
    await page.evaluate(js("yt_resume.js") + "__mybYtResume(true)")
    await page.evaluate("ST.t = 100;" + PAUSE)
    check("유튜브가 아닌 사이트에서는 저장 안 함", await page.evaluate("localStorage.getItem('mybYtResume')") is None)
    await ctx.close()


async def test_video_speed_idle(browser):
    log("재생 속도 감시 타이머 (영상 없으면 쉼)")
    ctx, page = await new_page(browser, {"news.test": HASV_PAGE})
    await page.goto("https://news.test/")
    await page.evaluate(TICK_COUNTER + js("video_speed.js") + "__mybSpeed(1.5);")
    await page.wait_for_timeout(1500)
    n0 = await page.evaluate(TICKS + "(500)")
    await page.wait_for_timeout(1500)
    n1 = await page.evaluate(TICKS + "(500)")
    check("영상 없는 페이지: 1초쯤 뒤 500ms 감시가 쉼", n1 == n0 and n0 <= 3
          and not (await page.evaluate("__mybSpeedInfo()"))["timer"], (n0, n1))
    # 영상이 생겨 재생되면 깨어나 고른 속도를 걺 → 페이지가 1로 되돌려도 다시 맞춤 (예전 동작 그대로)
    await page.evaluate("""() => { var v = document.createElement('video'); v.id = 'n'; v.muted = true; v.loop = true;
        v.playsInline = true; v.src = '/v.webm'; v.style.cssText = 'width:300px;height:200px';
        document.body.prepend(v); v.play(); }""")
    await page.wait_for_function("document.getElementById('n').readyState>=2", timeout=5000)
    await page.wait_for_timeout(400)
    check("영상이 생기면 깨어나 속도 1.5", await page.evaluate("document.getElementById('n').playbackRate") == 1.5
          and (await page.evaluate("__mybSpeedInfo()"))["timer"])
    await page.evaluate("document.getElementById('n').playbackRate = 1")
    await page.wait_for_timeout(900)
    check("깨어난 감시가 되돌린 속도를 다시 맞춤", await page.evaluate("document.getElementById('n').playbackRate") == 1.5)
    await ctx.close()

# ------------------------------------------------------------------ 유튜브 광고 자동 새로고침 (yt_ad_reload.js, 1.0.89)

# 유튜브 흉내: 주소의 ad=1 → 100ms 뒤 영상 광고(#movie_player.ad-showing), ad=once → 첫 페이지에서만,
# ad=banner → 배너 광고(.ytp-ad-overlay-slot)만. seed=영상ID:횟수 → 그 영상은 이미 그만큼 센 것으로 해 둠.
# 새로고침하면 페이지를 다시 받으므로 sessionStorage 'loads'로 몇 번째로 받았는지 센다.
# 앱처럼 매 페이지에 yt_ad_reload.js와 __mybYtAdReload(true)를 넣는다 (끔 쪽은 false).
YT_AD_HEAD = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><div id=movie_player style="width:360px;height:200px;background:#000">
<video id=vid style="width:360px;height:200px"></video>
<button id=skip class="ytp-ad-skip-button ytp-ad-skip-button-modern" style="display:none;width:120px;height:32px">건너뛰기</button>
</div><div id=feed></div><script>
sessionStorage.setItem('loads', (+sessionStorage.getItem('loads') || 0) + 1);
window.__loads = function () { return +sessionStorage.getItem('loads') || 0; };
window.__adState = function () { try { return JSON.parse(sessionStorage.getItem('mybYtAdReload') || '{}'); }
  catch (e) { return {}; } };
var Q = new URLSearchParams(location.search), MODE = Q.get('ad') || 'none';
var VID = document.getElementById('vid');
if (Q.get('rate')) VID.playbackRate = +Q.get('rate');          // 광고 전 원래 배속 (복원 확인용)
if (Q.get('muted') === '1') VID.muted = true;                  // 광고 전 원래 음소거 (복원 확인용)
window.__skips = 0;
document.getElementById('skip').addEventListener('click', function () { window.__skips++; });
window.__v = function () { return { muted: !!VID.muted, rate: VID.playbackRate, skips: window.__skips }; };
window.__showSkip = function () { document.getElementById('skip').style.display = 'block'; };
window.__hideSkip = function () { document.getElementById('skip').style.display = 'none'; };
window.__endAd = function () {
  document.getElementById('movie_player').classList.remove('ad-showing');
  var o = document.querySelector('.ytp-ad-player-overlay'); if (o) o.parentNode.removeChild(o);
  window.__hideSkip();
};
if (Q.get('seed') && __loads() === 1) { var s0 = __adState(), a0 = Q.get('seed').split(':');
  s0[a0[0]] = { count: +a0[1], lastAt: 0 }; sessionStorage.setItem('mybYtAdReload', JSON.stringify(s0)); }
if (MODE === '1' || (MODE === 'once' && __loads() === 1)) setTimeout(function () {
  document.getElementById('movie_player').classList.add('ad-showing');
  var d = document.createElement('div'); d.className = 'ytp-ad-player-overlay';
  d.style.cssText = 'width:300px;height:40px'; document.getElementById('movie_player').appendChild(d); }, 100);
if (MODE === 'banner') setTimeout(function () { var d = document.createElement('div');
  d.className = 'ytp-ad-overlay-slot'; d.style.cssText = 'width:300px;height:60px';
  document.getElementById('movie_player').appendChild(d); }, 100);
// 2.0.25 감지 보강: 모바일 광고 덮개(ytm-ad-overlay)·플레이어 광고 모듈(.ytp-ad-module)
if (MODE === 'overlay') setTimeout(function () { var d = document.createElement('div');
  d.className = 'ytm-ad-overlay'; d.style.cssText = 'width:300px;height:40px';
  document.getElementById('movie_player').appendChild(d); }, 100);
if (MODE === 'module') setTimeout(function () { var d = document.createElement('div');
  d.className = 'ytp-ad-module'; d.style.cssText = 'width:300px;height:40px';
  document.getElementById('movie_player').appendChild(d); }, 100);
// 피드(홈·추천)의 광고 표시는 재생을 막지 않는다 — 광고로 세면 안 된다
if (MODE === 'feed') setTimeout(function () { var c = document.createElement('div');
  c.className = 'ytd-rich-item-renderer'; c.style.cssText = 'width:300px;height:200px';
  var d = document.createElement('div'); d.className = 'ytm-ad-overlay';
  d.style.cssText = 'width:300px;height:40px'; c.appendChild(d);
  document.getElementById('feed').appendChild(c); }, 100);
window.__go = function (id) { history.pushState({}, '', '/watch?v=' + id + '&ad=1'); };
</script>"""
YT_AD_PAGE = YT_AD_HEAD + "<script>" + js("yt_ad_reload.js") + "__mybYtAdReload(true);</script></body></html>"
YT_AD_OFF_PAGE = YT_AD_HEAD + "<script>" + js("yt_ad_reload.js") + "__mybYtAdReload(false);</script></body></html>"
# 2.0.80 — 옵션(광고 새로고침 횟수 제한)을 켠 페이지: 영상당 5번에서 멈춘다
YT_AD_LIMIT_PAGE = YT_AD_HEAD + "<script>" + js("yt_ad_reload.js") \
    + "__mybYtAdReload(true);__mybYtAdLimit(true);</script></body></html>"


async def _load_count(page):
    """이 페이지를 몇 번째로 받았는지 (새로고침 중엔 evaluate가 잠깐 실패함)"""
    try:
        return await page.evaluate("__loads()")
    except Exception:
        return None


async def _wait_load_count(page, n, timeout_ms=8000):
    t0 = time.monotonic()
    while (time.monotonic() - t0) * 1000 < timeout_ms:
        if (await _load_count(page) or 0) >= n:
            return True
        await page.wait_for_timeout(100)
    return False


async def test_yt_ad_reload(browser):
    log("유튜브 광고 자동 새로고침 — 기본은 횟수 제한 없음 (yt_ad_reload.js · 2.0.80)")
    V = "vidADAAAAAA"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_PAGE})
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1")
    await page.wait_for_timeout(300)
    info = await page.evaluate("__mybYtAdReloadInfo()")
    check("켜지고 영상 ID·광고를 알아봄 · 기본은 제한 꺼짐",
          info["on"] and info["limit"] is False and info["id"] == V and info["ad"], info)
    ok1 = await _wait_load_count(page, 2, 4000)
    st = await page.evaluate("__adState()")
    check("1회차: 광고가 뜨면 새로고침 + 그 영상 count 1", ok1 and st.get(V, {}).get("count") == 1, st)
    ok2 = await _wait_load_count(page, 3, 9000)
    st = await page.evaluate("__adState()")
    check("2회차: 4초 뒤에도 광고면 한 번 더 (count 2)", ok2 and st.get(V, {}).get("count") == 2, st)
    await ctx.close()

    # 2.0.80 — 이미 5번 쓴 영상도 제한을 안 켜면 계속 새로고침한다 (기본값 = 무제한)
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_PAGE})
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1&seed={V}:5")
    ok = await _wait_load_count(page, 2, 6000)
    st = await page.evaluate("__adState()")
    check("무제한: 5번 쓴 영상도 광고가 뜨면 또 새로고침 (count 6)", ok and st.get(V, {}).get("count") == 6, st)
    await ctx.close()

    # 옵션을 켜면 영상당 5번에서 멈춘다. 5번을 다 세려면 25초가 걸리므로,
    # 이미 4번 쓴 영상(seed=영상ID:4)으로 열어 "한 번 더(5) → 그만"만 본다.
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_LIMIT_PAGE})
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1&seed={V}:4")
    ok = await _wait_load_count(page, 2, 6000)
    st = await page.evaluate("__adState()")
    check("제한 켬: 4번 쓴 영상도 한 번 더 새로고침 (count 5)", ok and st.get(V, {}).get("count") == 5, st)
    await page.wait_for_timeout(6000)
    r = [await _load_count(page), (await page.evaluate("__adState()")).get(V, {}).get("count")]
    check("6회차 없음: count가 5면 더 새로고침하지 않고 광고로 재생", r == [2, 5], r)
    await ctx.close()


YT_AD_EVENT_PAGE = YT_AD_HEAD + "<script>window.MyBrowser={ytAdEvent:function(k,n){var a=JSON.parse(" \
    "sessionStorage.getItem('ev')||'[]');a.push(k+':'+n);sessionStorage.setItem('ev',JSON.stringify(a));}};</script>" \
    "<script>" + js("yt_ad_reload.js") + "__mybYtAdReload(true);__mybYtAdLimit(true);</script></body></html>"


async def test_yt_ad_notice(browser):
    log("유튜브 광고 감지 알림 — 앱에 알림 (2.0.48 확인용 · 2.0.79 한도 5번)")
    V = "vidADNNNNNN"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_EVENT_PAGE})
    # 이미 4번 쓴 영상으로 열어 마지막 한 번(5)과 한도 알림만 본다 (25초를 기다리지 않게)
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1&seed={V}:4")
    await _wait_load_count(page, 2, 6000)
    await page.wait_for_timeout(3000)
    ev = await page.evaluate("JSON.parse(sessionStorage.getItem('ev')||'[]')")
    check("새로고침 알림 (5/5) + 한도에 닿으면 한 번만 알림", ev == ["reload:5", "limit:5"], ev)
    await ctx.close()


FS_INIT = """Object.defineProperty(document, 'fullscreenElement', {configurable: true,
  get: function () { return window.__noFs ? null : document.getElementById('movie_player'); }});"""


async def test_yt_ad_fullscreen_skip(browser):
    """2.0.52 — 전체화면에서는 새로고침하지 않고 그 자리에서 넘긴다 (재생목록 전체화면이 광고마다 풀리던 것)"""
    log("유튜브 광고 — 전체화면이면 새로고침 대신 그 자리에서 넘기기 (2.0.52)")
    V = "vidFSxxxxxx"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_EVENT_PAGE})
    await page.add_init_script(FS_INIT)
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1&rate=1.5")
    await page.wait_for_timeout(2500)
    check("전체화면: 새로고침하지 않음 (전체화면 유지)", await _load_count(page) == 1, await _load_count(page))
    v = await page.evaluate("__v()")
    check("광고 동안만 음소거 + 16배속", v["muted"] is True and v["rate"] == 16, v)
    ev = await page.evaluate("JSON.parse(sessionStorage.getItem('ev')||'[]')")
    check("앱에 '그 자리에서 넘김' 알림 한 번", ev == ["skip:0"], ev)
    await page.evaluate("__showSkip()")
    await page.wait_for_timeout(600)
    check("건너뛰기 버튼이 보이면 누른다", (await page.evaluate("__v()"))["skips"] >= 1)
    await page.evaluate("__endAd()")
    await page.wait_for_timeout(600)
    v = await page.evaluate("__v()")
    check("광고가 끝나면 원래 음소거·배속(1.5)으로 되돌림", v["muted"] is False and v["rate"] == 1.5, v)
    check("새로고침 횟수를 쓰지 않음", (await page.evaluate("__adState()")).get(V) is None,
          await page.evaluate("__adState()"))
    await ctx.close()

    ctx, page = await new_page(browser, {"youtube.com": YT_AD_EVENT_PAGE})
    await page.add_init_script("window.__noFs = true;" + FS_INIT)
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=once")
    ok = await _wait_load_count(page, 2, 6000)
    check("전체화면이 아니면 예전처럼 새로고침", ok, await _load_count(page))
    await ctx.close()


async def test_yt_ad_skip_panel_and_bg(browser):
    """2.0.53 — 넘기는 동안 전체화면 안내판 + [전체화면 나가기], 앱이 화면 밖이면 새로고침 대신 넘김"""
    log("유튜브 광고 — 전체화면 안내판 · 화면 밖 넘기기 (2.0.53)")
    V = "vidPNLxxxxx"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_EVENT_PAGE})
    await page.add_init_script(FS_INIT + "document.exitFullscreen=function(){window.__noFs=true;return Promise.resolve();};")
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1")
    await page.wait_for_timeout(2000)
    pnl = await page.evaluate("(()=>{var p=document.getElementById('myb-ad-skip-panel');"
                              "return p?[p.parentNode.id,p.querySelector('span').textContent,p.querySelector('button').textContent]:null})()")
    check("넘기는 동안 전체화면 요소 안에 안내판", pnl == ["movie_player", "광고 넘기는 중…", "전체화면 나가기"], pnl)
    await page.click("#myb-ad-skip-panel button")
    await page.wait_for_timeout(300)
    check("[전체화면 나가기] → 전체화면이 풀리고 안내판도 사라짐",
          await page.evaluate("window.__noFs===true && !document.getElementById('myb-ad-skip-panel')"))
    await page.evaluate("__endAd()")
    await page.wait_for_timeout(600)
    check("광고가 끝나면 안내판 없음", await page.evaluate("!document.getElementById('myb-ad-skip-panel')"))
    await ctx.close()

    ctx, page = await new_page(browser, {"youtube.com": YT_AD_EVENT_PAGE})
    await page.add_init_script("window.__noFs = true;" + FS_INIT)
    await page.goto(f"https://m.youtube.com/watch?v={V}")
    await page.evaluate("__mybYtAdBg(true)")
    await page.evaluate("""(()=>{document.getElementById('movie_player').classList.add('ad-showing');
      var d=document.createElement('div');d.className='ytp-ad-player-overlay';d.style.cssText='width:300px;height:40px';
      document.getElementById('movie_player').appendChild(d);})()""")
    await page.wait_for_timeout(2500)
    check("화면 밖(백그라운드 재생): 새로고침하지 않음", await _load_count(page) == 1, await _load_count(page))
    v = await page.evaluate("__v()")
    check("화면 밖: 그 자리에서 넘김(음소거 + 16배속)", v["muted"] is True and v["rate"] == 16, v)
    ev = await page.evaluate("JSON.parse(sessionStorage.getItem('ev')||'[]')")
    check("화면 밖: 다른 앱 위에 알림을 띄우지 않음", ev == [], ev)
    check("화면 밖·전체화면 아님: 안내판 없음", await page.evaluate("!document.getElementById('myb-ad-skip-panel')"))
    await page.evaluate("__endAd()")
    await page.wait_for_timeout(600)
    v = await page.evaluate("__v()")
    check("광고가 끝나면 소리·배속 되돌림", v["muted"] is False and v["rate"] == 1, v)
    await ctx.close()


async def test_yt_ad_reload_per_video(browser):
    log("유튜브 광고 자동 새로고침 — 영상마다 따로 셈")
    A, B = "vidADCCCCCC", "vidADDDDDDD"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_LIMIT_PAGE})
    await page.goto(f"https://m.youtube.com/watch?v={A}&ad=1&seed={A}:5")
    await page.wait_for_timeout(2500)
    check("제한을 켰고 이미 한도(5번)를 다 쓴 영상은 광고가 떠도 새로고침 안 함", await _load_count(page) == 1)
    await page.evaluate(f"__go('{B}')")
    ok = await _wait_load_count(page, 2, 4000)
    st = await page.evaluate("__adState()")
    check("다른 영상으로 넘어가면 새로 1회차 (앞 영상은 5 그대로)",
          ok and st.get(B, {}).get("count") == 1 and st.get(A, {}).get("count") == 5, st)
    await ctx.close()


async def test_yt_ad_reload_shorts(browser):
    log("유튜브 광고 자동 새로고침 — 쇼츠도 (/shorts/ID)")
    S = "vidADJJJJJJ"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_PAGE})
    await page.goto(f"https://m.youtube.com/shorts/{S}?ad=1")
    ok = await _wait_load_count(page, 2, 4000)
    st = await page.evaluate("__adState()")
    check("쇼츠 광고도 1회차 새로고침 (영상 ID별 count 1)", ok and st.get(S, {}).get("count") == 1, st)
    await ctx.close()


async def test_yt_ad_reload_guard(browser):
    log("유튜브 광고 자동 새로고침 — 아닐 때는 안 함")

    async def case(name, url, pages, wait, loads, state=None):
        ctx, page = await new_page(browser, pages)
        await page.goto(url)
        await page.wait_for_timeout(wait)
        got = await _load_count(page)
        st = await page.evaluate("__adState()") if state is not None else None
        await ctx.close()
        counts = None if st is None else {k: v.get("count") for k, v in st.items()}
        return name, got == loads and (counts == state), (got, st)

    cases = [
        ("광고가 아니면 새로고침 안 함 (일반 재생)", "https://m.youtube.com/watch?v=vidADEEEEEE",
         {"youtube.com": YT_AD_PAGE}, 2500, 1, {}),
        ("배너 광고만 있으면 새로고침 안 함", "https://m.youtube.com/watch?v=vidADFFFFFF&ad=banner",
         {"youtube.com": YT_AD_PAGE}, 2500, 1, {}),
        ("유튜브 홈(영상 페이지 아님)은 감지도 안 함", "https://m.youtube.com/",
         {"youtube.com": YT_AD_PAGE}, 2500, 1, {}),
        ("다른 사이트(인스타·네이버·일반 웹)에서는 아예 안 돎",
         "https://example.com/watch?v=vidADGGGGGG&ad=1", {"example.com": YT_AD_PAGE}, 2500, 1, {}),
        ("youtu.be 주소는 대상 아님", "https://youtu.be/vidADIIIIII?ad=1", {"youtu.be": YT_AD_PAGE},
         2500, 1, {}),
        ("광고 차단 끔(__mybYtAdReload(false))이면 안 함", "https://m.youtube.com/watch?v=vidADHHHHHH&ad=1",
         {"youtube.com": YT_AD_OFF_PAGE}, 2500, 1, {}),
        ("새로 받은 페이지에 광고가 없으면 더 안 함 (광고는 1회차만)",
         "https://m.youtube.com/watch?v=vidADKKKKKK&ad=once", {"youtube.com": YT_AD_PAGE}, 6000, 2,
         {"vidADKKKKKK": 1}),
    ]
    # 창을 한꺼번에 많이 열면 브라우저가 죽는다 (-j 8로 다른 테스트와 같이 돌므로) → 둘씩
    done = []
    for i in range(0, len(cases), 2):
        done += await asyncio.gather(*(case(*c) for c in cases[i:i + 2]))
    for name, ok, detail in done:
        check(name, ok, detail)


# ---------------------------------------------------------------- 유튜브 광고 새로고침 전용 (2단계 16배속·음소거 제거)

async def test_yt_ad_reload_no_fx(browser):
    log("유튜브 광고 새로고침 전용 — 5회 다 쓴 뒤 16배속·음소거를 건드리지 않는다")
    V = "vidADSSSSSS"
    ctx, page = await new_page(browser, {"youtube.com": YT_AD_LIMIT_PAGE})
    await page.goto(f"https://m.youtube.com/watch?v={V}&ad=1&rate=1.5&seed={V}:5")
    await page.wait_for_timeout(2000)                     # CONFIRM(1초) 넘게 광고
    check("새로고침을 더 하지 않는다 (5회를 다 썼다)", await _load_count(page) == 1)
    v = await page.evaluate("__v()")
    check("음소거·16배속을 건드리지 않는다 (원래 muted=false · rate=1.5 유지)",
          v["muted"] is False and abs(v["rate"] - 1.5) < 0.01, v)
    await ctx.close()


async def test_yt_ad_reload_detect(browser):
    log("유튜브 광고 감지 보강 — 모바일 광고 덮개·광고 모듈 (2.0.25)")
    cases = [
        ("플레이어 안 ytm-ad-overlay = 광고로 봄", "overlay", 2),     # 1회 새로고침
        ("플레이어 안 .ytp-ad-module = 광고로 봄", "module", 2),
        ("피드(ytd-rich-item-renderer) 안 광고 표시는 광고 아님", "feed", 1),
    ]
    for name, mode, loads in cases:
        V = "vidAD" + mode.upper()[:6].ljust(6, "X")
        ctx, page = await new_page(browser, {"youtube.com": YT_AD_PAGE})
        await page.goto(f"https://m.youtube.com/watch?v={V}&ad={mode}")
        ok = await _wait_load_count(page, 2, 4000) if loads == 2 else None
        await page.wait_for_timeout(2200)
        got = await _load_count(page)
        await ctx.close()
        check(name, got == loads, (got, loads))
    await asyncio.sleep(0)


# ---------------------------------------------------------------- 유튜브 새로고침 뒤 자동 음소거 해제 (yt_unmute.js, 1.0.105)

# 유튜브 흉내: 처음엔 음소거 + "탭하여 음소거 해제"(.ytp-unmute) 버튼이 떠 있다.
#   mute=0 → 처음부터 소리 켜짐 / unmute=0 → 버튼 없이 음소거만 / vol=0 → 소리 크기 0
#   stuck=1 → 음소거가 안 풀리는 영상 (유튜브가 계속 되돌리는 경우 — 클릭 반복 방지 확인)
# .ytp-mute-button은 사용자가 직접 누르는 것(음소거 켜고 끄기) — 자동 해제와 구분하는 데 쓴다.
YT_UNMUTE_HEAD = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><div id="movie_player" style="position:relative;width:360px;height:200px;background:#000">
<video style="width:360px;height:200px" muted playsinline></video>
<button class="ytp-unmute" style="position:absolute;left:8px;top:8px;width:150px;height:32px">탭하여 음소거 해제</button>
<button class="ytp-mute-button" aria-label="음소거" style="position:absolute;left:8px;top:60px;width:64px;height:32px">🔇</button>
</div><script>
var V = document.querySelector('video'), Q = new URLSearchParams(location.search);
window.__clicks = 0;
window.__state = function () { return { muted: V.muted, volume: V.volume, clicks: window.__clicks }; };
window.__mute = function (m) { V.muted = !!m; };            // 유튜브가 다시 음소거하는 것을 흉내
window.__showUnmute = function () { document.querySelector('.ytp-unmute').style.display = ''; };
var ub = document.querySelector('.ytp-unmute');
ub.addEventListener('click', function () { window.__clicks++; V.muted = false; ub.style.display = 'none'; });
var mb = document.querySelector('.ytp-mute-button');
mb.addEventListener('click', function () { V.muted = !V.muted; mb.setAttribute('aria-label', V.muted ? '음소거 해제' : '음소거'); });
if (Q.get('mute') === '0') { V.muted = false; ub.style.display = 'none'; }
if (Q.get('unmute') === '0') ub.style.display = 'none';
if (Q.get('vol') === '0') V.volume = 0;
if (Q.get('stuck') === '1') Object.defineProperty(V, 'muted', { get: function () { return true; }, set: function () {} });
</script>"""
YT_UNMUTE_PAGE = YT_UNMUTE_HEAD + "<script>" + js("yt_unmute.js") + "__mybYtUnmute(true);</script></body></html>"
YT_UNMUTE_OFF_PAGE = YT_UNMUTE_HEAD + "<script>" + js("yt_unmute.js") + "__mybYtUnmute(false);</script></body></html>"


async def test_yt_unmute(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 첫 6초 안에 스스로 소리를 켬 (yt_unmute.js)")
    ctx, page = await new_page(browser, {"youtube.com": YT_UNMUTE_PAGE})
    await page.goto("https://m.youtube.com/watch?v=vidUNAAAAAA")
    await page.wait_for_timeout(1000)
    st = await page.evaluate("__state()")
    info = await page.evaluate("__mybYtUnmuteInfo()")
    check("음소거 영상을 자동으로 켬 (muted=false · volume=1 · 음소거 해제 버튼도 누름)",
          st["muted"] is False and st["volume"] == 1 and st["clicks"] >= 1, (st, info))
    check("우리가 누른 버튼은 사용자 조작으로 안 봄 (창 안에서 계속 지켜봄)",
          info["running"] and info["confirmed"] and not info["user"], info)
    await page.evaluate("__mute(true)")
    await page.wait_for_timeout(600)
    st2 = await page.evaluate("__state()")
    info2 = await page.evaluate("__mybYtUnmuteInfo()")
    check("창 안에서 유튜브가 다시 음소거하면 또 켬", st2["muted"] is False and info2["fixes"] >= 2, (st2, info2))
    await ctx.close()


async def test_yt_unmute_volume0(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 소리 크기가 0이면 1로")
    ctx, page = await new_page(browser, {"youtube.com": YT_UNMUTE_PAGE})
    await page.goto("https://m.youtube.com/watch?v=vidUNC0C0C0&mute=0&vol=0")
    await page.wait_for_timeout(800)
    st = await page.evaluate("__state()")
    check("volume이 0이면 1로 올림 (음소거 아님)", st["volume"] == 1 and st["muted"] is False, st)
    await ctx.close()


async def test_yt_unmute_shorts(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 쇼츠(/shorts/ID)도")
    ctx, page = await new_page(browser, {"youtube.com": YT_UNMUTE_PAGE})
    await page.goto("https://m.youtube.com/shorts/vidUNDDDDDD")
    await page.wait_for_timeout(900)
    st = await page.evaluate("__state()")
    info = await page.evaluate("__mybYtUnmuteInfo()")
    check("쇼츠도 음소거를 풂", st["muted"] is False and info["page"], (st, info))
    await ctx.close()


async def test_yt_unmute_user_mute(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 사용자가 직접 음소거하면 그 뒤로는 안 풂")
    ctx, page = await new_page(browser, {"youtube.com": YT_UNMUTE_PAGE})
    await page.goto("https://m.youtube.com/watch?v=vidUNBBBBBB")
    await page.wait_for_timeout(900)
    check("먼저 자동으로 소리를 켬", (await page.evaluate("__state()"))["muted"] is False)
    await page.click(".ytp-mute-button")          # 사용자가 직접 음소거 버튼을 누름
    await page.wait_for_timeout(400)
    st = await page.evaluate("__state()")
    info = await page.evaluate("__mybYtUnmuteInfo()")
    check("사용자가 누르면 바로 손을 뗌 (사용자 조작으로 기록·음소거 유지)",
          st["muted"] is True and info["user"] and not info["running"], (st, info))
    await page.evaluate("__showUnmute()")         # 버튼이 남아 있어도
    await page.wait_for_timeout(1200)
    st2 = await page.evaluate("__state()")
    info2 = await page.evaluate("__mybYtUnmuteInfo()")
    check("그 뒤로는 다시 안 켬 (음소거 그대로·버튼도 안 누름)",
          st2["muted"] is True and st2["clicks"] == st["clicks"], (st2, info2))
    await ctx.close()


async def test_yt_unmute_window(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 첫 6초가 지나면 개입 안 함")
    ctx, page = await new_page(browser, {"youtube.com": YT_UNMUTE_PAGE})
    await page.goto("https://m.youtube.com/watch?v=vidUNCCCCCC&mute=0")   # 처음부터 소리 켜짐
    await page.wait_for_timeout(6800)
    info = await page.evaluate("__mybYtUnmuteInfo()")
    check("6초가 지나면 저절로 그침", (not info["running"]) and info["left"] == 0, info)
    await page.evaluate("__mute(true); __showUnmute();")   # 그 뒤 유튜브가 음소거+버튼을 띄워도
    await page.wait_for_timeout(800)
    st = await page.evaluate("__state()")
    check("창 밖에서는 안 켬 (음소거 그대로·버튼도 안 누름)", st["muted"] is True and st["clicks"] == 0, st)
    await ctx.close()


async def test_yt_unmute_stuck(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 계속 음소거로 돌아가도 클릭을 반복하지 않음")
    ctx, page = await new_page(browser, {"youtube.com": YT_UNMUTE_PAGE})
    await page.goto("https://m.youtube.com/watch?v=vidUNE5E5E5&stuck=1")
    await page.wait_for_timeout(3500)
    st = await page.evaluate("__state()")
    info = await page.evaluate("__mybYtUnmuteInfo()")
    check("10번 시도하면 그만둠 (음소거는 그대로, 클릭도 10번 이하)",
          (not info["running"]) and info["fixes"] >= 10 and st["muted"] is True and st["clicks"] <= 10,
          (st, info))
    await ctx.close()


async def test_yt_unmute_guard(browser):
    log("유튜브 새로고침 뒤 자동 음소거 해제 — 유튜브 영상 페이지만")

    async def case(name, url, pages, page_ok, muted):
        ctx, page = await new_page(browser, pages)
        await page.goto(url)
        await page.wait_for_timeout(900)
        st = await page.evaluate("__state()")
        info = await page.evaluate("__mybYtUnmuteInfo()")
        await ctx.close()
        return name, (st["muted"] is muted) and (info["page"] is page_ok), (st, info)

    cases = [
        ("유튜브 홈(영상 페이지 아님)은 아무것도 안 함", "https://m.youtube.com/",
         {"youtube.com": YT_UNMUTE_PAGE}, False, True),
        ("유튜브 검색 결과도 안 함", "https://www.youtube.com/results?search_query=a",
         {"youtube.com": YT_UNMUTE_PAGE}, False, True),
        ("다른 사이트(일반 웹)에서는 아예 안 돎", "https://example.com/watch?v=vidUNGGGGGG",
         {"example.com": YT_UNMUTE_PAGE}, False, True),
        ("youtu.be 주소는 대상 아님", "https://youtu.be/vidUNIIIIII", {"youtu.be": YT_UNMUTE_PAGE}, False, True),
        ("끔(__mybYtUnmute(false))이면 안 함", "https://m.youtube.com/watch?v=vidUNHHHHHH",
         {"youtube.com": YT_UNMUTE_OFF_PAGE}, True, True),
    ]
    done = []
    for i in range(0, len(cases), 2):
        done += await asyncio.gather(*(case(*c) for c in cases[i:i + 2]))
    for name, ok, detail in done:
        check(name, ok, detail)


# ------------------------------------------------------------------ 유튜브 이중 자막 카드 (2.0.26)

YT_LR_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width">
<style>html,body{margin:0;background:#fff}#movie_player{height:210px;background:#000}</style></head>
<body>
<div id=movie_player><video src="/v.webm" muted playsinline></video></div>
<div style="height:2000px"></div>
<script>
// 앱이 페이지를 열 때 심는 값과 같은 모양 (ExtensionHub.scriptFor)
window.__mybExtDark = 0;
window.__mybExtPopup = 0;
window.__mybExtDock = 64;
</script>
</body></html>"""


async def test_ext_yt_lr_card(browser):
    log("유튜브 이중 자막 카드 — 하단 툴바 위 고정 ↔ 떠 있는 팝업 (2.0.26)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_PAGE})
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)   # 첫 tick이 host를 보이게 할 때까지

    st = await page.evaluate("""() => {
      const h = document.getElementById('__myb-ext-yt-lr');
      const r = h && h.shadowRoot;
      const card = r && r.querySelector('.card');
      const mini = r && r.querySelector('.mini');
      const rect = card ? card.getBoundingClientRect() : null;
      return {
        host: !!h,
        shown: h ? h.style.display : '',
        dock: h ? h.style.getPropertyValue('--dock') : '',
        card: !!card,
        position: card ? getComputedStyle(card).position : '',
        radius: card ? getComputedStyle(card).borderRadius : '',
        border: card ? getComputedStyle(card).borderTopWidth : '',
        bottomGap: rect ? Math.round(window.innerHeight - rect.bottom) : -1,
        mini: !!mini,
        dragHandle: card ? getComputedStyle(r.querySelector('.grab')).display : '',
        pageShift: getComputedStyle(document.documentElement).paddingTop,
      };
    }""")
    check("카드가 shadow DOM에 떠 있다 (페이지를 밀지 않는다)", st["host"] and st["card"]
          and st["shown"] == "block" and st["pageShift"] in ("0px", ""), st)
    check("앱이 알려 준 하단 바 높이(--dock)를 그대로 쓴다", st["dock"].strip() == "64px", st["dock"])
    check("카드는 하단 바 바로 위 (고정 8px + 바 64px = 아래에서 72px)",
          st["position"] == "fixed" and abs(st["bottomGap"] - 72) <= 1, st["bottomGap"])
    check("앱 카드와 같은 모양 (16px 모서리 · 1px 테두리)",
          st["radius"] == "16px" and st["border"] == "1px", (st["radius"], st["border"]))
    check("기본은 고정 — 끌기 손잡이가 숨겨져 있다", st["dragHandle"] == "none", st["dragHandle"])

    # 하단 바가 내려가면(⛶·숨김) 카드도 화면 맨 아래로
    dock0 = await page.evaluate("""() => {
      window.__mybExtBottomPx(0);
      const c = document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.card');
      return Math.round(window.innerHeight - c.getBoundingClientRect().bottom);
    }""")
    check("하단 바가 숨으면 0이 와서 카드가 화면 맨 아래(8px)로 내려간다", abs(dock0 - 8) <= 1, dock0)

    await page.evaluate("window.__mybExtBottomPx(64)")

    # 팝업 토글 — 켜면 끌기 손잡이 + 지금 자리 유지
    pop = await page.evaluate("""() => {
      window.__mybExtPopup_yt_lr(1);
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const c = r.querySelector('.card');
      const b = c.getBoundingClientRect();
      return { pop: c.classList.contains('pop'), grab: getComputedStyle(r.querySelector('.grab')).display,
               gap: Math.round(window.innerHeight - b.bottom), inlineTop: !!c.style.top };
    }""")
    check("팝업을 켜면 끌기 손잡이가 나오고 지금 자리에서 떨어진다 (튀지 않음)",
          pop["pop"] and pop["grab"] == "flex" and pop["inlineTop"] and abs(pop["gap"] - 72) <= 1, pop)

    # 끌어 옮기기 (pointer 이벤트)
    box = await page.evaluate("""() => {
      const g = document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.grab');
      const b = g.getBoundingClientRect();
      return { x: b.x + b.width / 2, y: b.y + b.height / 2 };
    }""")
    await page.mouse.move(box["x"], box["y"])
    await page.mouse.down()
    await page.mouse.move(box["x"], box["y"] - 160, steps=6)
    await page.mouse.up()
    moved = await page.evaluate("""() => {
      const c = document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.card');
      const b = c.getBoundingClientRect();
      return { top: Math.round(b.top), bottomGap: Math.round(window.innerHeight - b.bottom),
               inside: b.left >= 0 && b.right <= window.innerWidth + 1 && b.top >= 0 };
    }""")
    check("손잡이를 끌면 카드가 따라 움직인다 (화면 안에 남는다)",
          moved["bottomGap"] > 100 and moved["inside"], moved)

    # 접기 = 오른쪽 아래 작은 알약
    fold = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const btns = Array.from(r.querySelectorAll('button'));
      const b = btns.find(x => x.textContent === '접기');
      b.click();
      const c = r.querySelector('.card'), m = r.querySelector('.mini');
      return { cardShown: getComputedStyle(c).display, miniShown: getComputedStyle(m).display,
               text: m.textContent };
    }""")
    check("접으면 카드가 사라지고 `유튜브 이중 자막 · 펼치기` 알약이 남는다",
          fold["cardShown"] == "none" and fold["miniShown"] in ("inline-flex", "flex")
          and "유튜브 이중 자막" in fold["text"] and "펼치기" in fold["text"], fold)

    unfold = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      r.querySelector('.mini').click();
      return { card: getComputedStyle(r.querySelector('.card')).display,
               mini: getComputedStyle(r.querySelector('.mini')).display };
    }""")
    check("알약을 누르면 다시 펴진다", unfold["card"] != "none" and unfold["mini"] == "none", unfold)

    # 끄면 정리 (새 입구까지)
    off = await page.evaluate("""() => {
      window.__mybExtOff_yt_lr();
      return { host: !!document.getElementById('__myb-ext-yt-lr'),
               bottom: typeof window.__mybExtBottomPx, popup: typeof window.__mybExtPopup_yt_lr,
               style: !!document.getElementById('__myb-ext-yt-lr-layout') };
    }""")
    check("끄면 카드·스타일·새 입구가 모두 깨끗이 사라진다",
          (not off["host"]) and (not off["style"]) and off["bottom"] == "object" and off["popup"] == "object",
          off)

    await ctx.close()


# ------------------------------------------------------------------ 유튜브 이중 자막 — Trusted Types (2.0.28)

# m.youtube.com이 실제로 보내는 헤더 (2026-11 확인): require-trusted-types-for 'script'
YT_LR_CSP = {"content-security-policy": "require-trusted-types-for 'script'"}

# timedtext 응답 두 형식 (srv3 `<p>` · srv1 `<text>`) — 엔티티·숫자 엔티티 포함
YT_LR_SRV3 = ('<?xml version="1.0" encoding="utf-8"?><timedtext format="3"><body>'
              '<p t="0" d="2000"><s>Hello</s><s> there &amp; you</s></p>'
              '<p t="2500" d="1800">Second&#39;s line</p></body></timedtext>')
YT_LR_SRV1 = ('<?xml version="1.0" encoding="utf-8"?><transcript>'
              '<text start="0.2" dur="2.0">Tom &amp;amp; Jerry &amp;lt;3</text>'
              '<text start="3.0" dur="1.5">&#39;Hi&#39; &#x1F600; caf&#233;</text></transcript>')


async def test_ext_yt_lr_csp(browser):
    log("유튜브 이중 자막 — Trusted Types(require-trusted-types-for 'script')에서도 뜨고 자막을 읽는다 (2.0.28)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_PAGE}, headers=YT_LR_CSP)
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")

    # 이 페이지가 정말 Trusted Types를 강제하는지 먼저 확인 (아니면 이 테스트는 아무것도 못 잡는다)
    enforced = await page.evaluate("""() => {
      try { const d = document.createElement('div'); d.innerHTML = '<i></i>'; return false; }
      catch (e) { return String(e).indexOf('TrustedHTML') >= 0; }
    }""")
    check("흉내 페이지가 innerHTML을 막는다 (유튜브와 같은 Trusted Types 환경)", enforced, enforced)
    await page.evaluate("""() => { window.__viol = [];
      document.addEventListener('securitypolicyviolation', e => window.__viol.push(e.effectiveDirective + ':' + (e.sample || ''))); }""")

    # 스크립트 주입 — 예전에는 grab.innerHTML에서 TypeError로 통째로 죽어 카드가 아예 안 떴다
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)
    st = await page.evaluate("""() => {
      const h = document.getElementById('__myb-ext-yt-lr');
      const r = h && h.shadowRoot;
      const c = r && r.querySelector('.card');
      const m = r && r.querySelector('.mini');
      return {
        host: !!h, shown: h ? h.style.display : '', card: !!c,
        grabKids: r ? r.querySelector('.grab').children.length : -1,
        grabTag: r ? (r.querySelector('.grab').firstChild || {}).nodeName : '',
        miniKids: r ? Array.from(m.children).map(x => x.nodeName + ':' + x.textContent) : [],
        tag: r ? r.querySelector('.tag').textContent : '',
        orig: r ? r.querySelector('.orig').textContent : ''
      };
    }""")
    check("Trusted Types 페이지에서도 카드가 뜬다 (스크립트가 죽지 않는다)",
          st["host"] and st["card"] and st["shown"] == "block", st)
    check("끌기 손잡이는 createElement로 만든 i 하나", st["grabKids"] == 1 and st["grabTag"] == "I", st)
    check("접기 알약은 span·b를 createElement로 (글자 그대로)",
          st["miniKids"] == ["SPAN:유튜브 이중 자막 · 펼치기", "B:▴"], st["miniKids"])

    # 영상 위치는 흉내 도우미로 잡는다 (테스트 fixture webm은 seek가 안 된다 — 재생 위치를 직접 넣어 준다)
    await page.evaluate("(function(){" + FAKE_VIDEO_JS
                        + " window.__st = fakeVideo(document.querySelector('video'), {t: 0.5, d: 3}); })()")

    # srv3 XML (플레이어가 실제로 받는 형식) — 엔티티가 풀려 자막 줄이 그려진다
    srv3 = await page.evaluate("""async (xml) => {
      window.__st.t = 0.5;
      window.__mybYtCaptionCb('https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en&fmt=srv3', xml);
      await new Promise(r => setTimeout(r, 500));
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const first = r.querySelector('.orig').textContent;
      window.__st.t = 2.7;
      await new Promise(r => setTimeout(r, 500));
      return { first: first, second: r.querySelector('.orig').textContent,
               tag: r.querySelector('.tag').textContent };
    }""", YT_LR_SRV3)
    check("srv3 자막을 DOMParser 없이 읽어 카드에 그린다 (엔티티 복원)",
          srv3["first"].strip() == "Hello there & you", srv3)
    check("srv3 둘째 줄 — 숫자 엔티티(따옴표)도 글자로",
          srv3["second"].strip() == "Second's line", srv3)

    # srv1 XML (표준 <text>) — 이중 인코딩된 엔티티·숫자 엔티티도 원래처럼 두 번 풀어 복원
    srv1 = await page.evaluate("""async (xml) => {
      window.__st.t = 0.5;
      window.__mybYtCaptionCb('https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en', xml);
      await new Promise(r => setTimeout(r, 500));
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const first = r.querySelector('.orig').textContent;
      window.__st.t = 3.2;
      await new Promise(r => setTimeout(r, 500));
      return { first: first, second: r.querySelector('.orig').textContent,
               tag: r.querySelector('.tag').textContent };
    }""", YT_LR_SRV1)
    check("srv1 자막 — 이중 인코딩 엔티티가 글자로 돌아온다 (Tom & Jerry <3)",
          srv1["first"].strip() == "Tom & Jerry <3", srv1)
    check("srv1 자막 — 따옴표·숫자 엔티티(이모지·악센트)도 복원된다",
          srv1["second"].strip() == "'Hi' \U0001F600 caf\u00e9", srv1)
    check("자막이 잡히면 카드 제목이 '이중 자막'으로 돌아온다", "이중 자막" in srv1["tag"], srv1["tag"])

    # 접기/펼치기 — CSP에서도 그대로
    fold = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('button')).find(x => x.textContent === '접기').click();
      const c = r.querySelector('.card'), m = r.querySelector('.mini');
      const a = { card: getComputedStyle(c).display, mini: getComputedStyle(m).display, text: m.textContent };
      m.click();
      a.back = getComputedStyle(c).display;
      return a;
    }""")
    check("CSP에서도 접기 알약 ↔ 카드가 오간다",
          fold["card"] == "none" and fold["mini"] in ("inline-flex", "flex")
          and "펼치기" in fold["text"] and fold["back"] != "none", fold)

    viol = await page.evaluate("window.__viol || []")
    check("우리 스크립트가 Trusted Types 위반을 하나도 만들지 않는다 (콘솔 오류 0)",
          (not viol) and (not errs), {"violations": viol, "pageerrors": errs})

    off = await page.evaluate("""() => { window.__mybExtOff_yt_lr();
      return { host: !!document.getElementById('__myb-ext-yt-lr'), guard: window.__mybExtYtLr }; }""")
    check("CSP에서도 끄면 깨끗이 정리된다", (not off["host"]) and off["guard"] == 0, off)

    await ctx.close()


# ------------------------------------------------------------------ 429 백업 번역 · 🔊 발음 (2.0.29)

# 백업(clients5)이 돌려줄 한글 — 문장·단어를 그대로 키로 쓴다
ALT_KO = {
    "Hello there & you": "안녕 거기 & 너",
    "Second's line": "둘째 줄",
    "Hello there": "안녕 거기",
    "Hello there friend": "안녕 거기 친구",
    "Second line.": "둘째 줄.",
    "Third line.": "셋째 줄.",
    "Hello": "안녕하세요",
}

DICT_JSON = [{
    "word": "hello",
    "phonetic": "/həˈloʊ/",
    "phonetics": [
        {"text": "/həˈloʊ/", "audio": ""},
        {"text": "", "audio": "https://api.dictionaryapi.dev/media/pronunciations/en/hello-us.mp3"},
    ],
    "meanings": [{"partOfSpeech": "noun", "definitions": [{"definition": "an utterance of hello"}]}],
}]


def _trans_routes(hits):
    """번역·사전 주소를 가짜로 답한다 — primary(translate_a/single)는 진짜 429처럼 막고, clients5는 살려 둔다."""
    async def gtx(route):
        hits["gtx"] += 1
        await route.fulfill(status=429, body="<html><body>Sorry...</body></html>",
                            content_type="text/html; charset=utf-8")

    async def alt(route):
        hits["alt"] += 1
        q = unquote(route.request.url.split("q=")[-1])
        await route.fulfill(body=json.dumps([[ALT_KO.get(q, "백업: " + q), "en"]]),
                            content_type="application/json")

    async def mem(route):
        hits["mem"] += 1
        await route.fulfill(body=json.dumps({"responseData": {"translatedText": "메모리 번역", "match": 1}}),
                            content_type="application/json")

    async def dic(route):
        hits["dict"] += 1
        await route.fulfill(body=json.dumps(DICT_JSON), content_type="application/json")

    return [
        ("**/translate.googleapis.com/**", gtx),
        ("**/clients5.google.com/**", alt),
        ("**/api.mymemory.translated.net/**", mem),
        ("**/api.dictionaryapi.dev/**", dic),
    ]


async def test_ext_yt_lr_backup(browser):
    log("유튜브 이중 자막 — 구글 번역 429여도 백업으로 한글·단어 뜻·발음이 채워진다 (2.0.29)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_PAGE})
    hits = {"gtx": 0, "alt": 0, "mem": 0, "dict": 0}
    for pattern, fn in _trans_routes(hits):
        await page.route(pattern, fn)
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)
    await page.evaluate("(function(){" + FAKE_VIDEO_JS
                        + " window.__st = fakeVideo(document.querySelector('video'), {t: 0.5, d: 60}); })()")

    # srv3 자막 — 한국어 트랙이 없으니 문장 번역이 필요하다 (primary는 429)
    st = await page.evaluate("""async (xml) => {
      window.__mybYtCaptionCb('https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en&fmt=srv3', xml);
      await new Promise(r => setTimeout(r, 1800));
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      return { orig: r.querySelector('.orig').textContent, ko: r.querySelector('.ko').textContent,
               tag: r.querySelector('.tag').textContent };
    }""", YT_LR_SRV3)
    check("translate_a/single이 429여도 아래 한글 자막이 채워진다 (백업 번역)",
          st["ko"].strip() == "안녕 거기 & 너", st)
    check("429를 맞은 primary는 한 번만 부르고 3분 쉰다 (쿨다운)", hits["gtx"] == 1, dict(hits))
    check("clients5 백업을 썼고 MyMemory까지는 가지 않았다", hits["alt"] >= 1 and hits["mem"] == 0, dict(hits))
    check("카드 제목이 백업 번역임을 알린다 (\u2018자막 · 백업 번역\u2019)", "백업 번역" in st["tag"], st["tag"])

    # 둘째 줄도 이어서 채워진다 (primary는 아직 쿨다운 — 또 부르지 않는다)
    st2 = await page.evaluate("""async () => {
      window.__st.t = 2.7;
      await new Promise(r => setTimeout(r, 1200));
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      return { orig: r.querySelector('.orig').textContent, ko: r.querySelector('.ko').textContent };
    }""")
    check("다음 문장도 백업 번역으로 채운다", st2["ko"].strip() == "둘째 줄", st2)
    check("쿨다운 동안 primary(translate_a/single)는 다시 부르지 않는다", hits["gtx"] == 1, dict(hits))

    # 단어 사전 — 한글 뜻 + 발음기호 + 🔊
    await page.evaluate("window.__st.t = 0.5")
    await page.wait_for_timeout(300)
    await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const w = Array.from(r.querySelectorAll('.w')).find(x => x.textContent === 'Hello');
      w.click();
    }""")
    await page.wait_for_timeout(1500)
    d = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const say = r.querySelector('.say');
      return { word: r.querySelector('.dw').textContent, ko: r.querySelector('.dm').textContent,
               ph: r.querySelector('.dp').textContent, say: say ? getComputedStyle(say).display : 'none',
               sayText: say ? say.textContent : '', shown: getComputedStyle(r.querySelector('.dict')).display };
    }""")
    check("단어 뜻도 429를 넘어 채워진다 (사전 카드가 열린다)", d["shown"] == "block" and d["ko"].strip() == "안녕하세요", d)
    check("발음기호 옆에 🔊 버튼이 보인다", d["sayText"] == "🔊" and d["say"] != "none", d)

    # 같은 단어를 다시 눌러도 번역·사전을 다시 부르지 않는다 (캐시)
    before = dict(hits)
    await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      r.querySelector('.dict').className = 'dict';   // 닫고
      Array.from(r.querySelectorAll('.w')).find(x => x.textContent === 'Hello').click();
    }""")
    await page.wait_for_timeout(600)
    check("같은 단어를 다시 눌러도 요청이 늘지 않는다 (캐시)", dict(hits) == before, {"before": before, "after": dict(hits)})

    # 🔊 — 사전 mp3 → 구글 번역 TTS → 기기 TTS(MyBrowser.speak)
    spoke = await page.evaluate("""async () => {
      window.__spoke = []; window.__auds = [];
      window.MyBrowser = { speak: (w) => window.__spoke.push(w) };
      window.Audio = function (u) { window.__auds.push(u);
        return { play: function () { return Promise.reject(new Error('blocked')); }, pause: function () {} }; };
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      r.querySelector('.say').click();
      await new Promise(r => setTimeout(r, 300));
      return { spoke: window.__spoke.slice(), auds: window.__auds.slice() };
    }""")
    check("🔊은 사전의 mp3 주소를 먼저 재생해 본다",
          bool(spoke["auds"]) and spoke["auds"][0].endswith("hello-us.mp3"), spoke["auds"])
    # 2.0.37 — 웹뷰 <audio> 구글 TTS는 m.youtube.com Referer 때문에 늘 404라, 앱이 있으면 부르지 않는다
    check("사전 mp3가 막히면 앱에서는 웹뷰 <audio> 구글 TTS를 거치지 않고 바로 기기 TTS(MyBrowser.speak)로 간다",
          all("translate_tts" not in u for u in spoke["auds"]) and spoke["spoke"] == ["Hello"], spoke)

    # 앱 브리지가 없는 웹 환경 — 예전처럼 <audio>로 구글 번역 TTS를 시도한다 (경로 유지)
    webonly = await page.evaluate("""async () => {
      delete window.MyBrowser;
      window.__auds = [];
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      r.querySelector('.say').click();
      await new Promise(r => setTimeout(r, 300));
      return { auds: window.__auds.slice() };
    }""")
    check("앱 브리지가 없는 웹 환경은 <audio>로 구글 번역 TTS를 시도한다 (웹 테스트 경로)",
          any("translate_tts" in u for u in webonly["auds"]), webonly["auds"])
    check("스크립트 오류 0건", not errs, errs)
    await ctx.close()


# ------------------------------------------------------------------ 실시간 CC 이전·다시·한 문장씩 (2.0.29)

YT_LR_LIVE_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width">
<style>html,body{margin:0;background:#fff}#movie_player{height:210px;background:#000}</style></head>
<body>
<div id=movie_player><video src="/v.webm" muted playsinline></video>
<div class="ytp-caption-window-container"><span class="ytp-caption-segment"></span></div></div>
<div style="height:2000px"></div>
<script>
window.__mybExtDark = 0;
window.__mybExtPopup = 0;
window.__mybExtDock = 64;
</script>
</body></html>"""


async def test_ext_yt_lr_live(browser):
    log("유튜브 이중 자막 — 실시간 CC의 디바운스 번역 · 이전/다시/한 문장씩 (2.0.29)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_LIVE_PAGE})
    hits = {"gtx": 0, "alt": 0, "mem": 0, "dict": 0}
    for pattern, fn in _trans_routes(hits):
        await page.route(pattern, fn)
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)
    await page.evaluate("(function(){" + FAKE_VIDEO_JS + """
      const v = document.querySelector('video');
      window.__st = fakeVideo(v, {t: 0, d: 60});
      v.pause = function () { window.__st.paused = true; };
      v.play = function () { window.__st.paused = false; return Promise.resolve(); };
    })()""")

    def cap(text):
        return ("(t) => { document.querySelector('.ytp-caption-segment').textContent = t; }", text)

    # 단어가 바뀌는 중 (450ms 안) — 번역을 부르지 않는다
    await page.evaluate(*cap("Hello there"))
    await page.wait_for_timeout(200)
    await page.evaluate(*cap("Hello there friend"))
    await page.wait_for_timeout(200)
    h0 = dict(hits)
    ko0 = await page.evaluate("document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.ko').textContent")
    check("실시간 CC — 문장이 바뀌는 중에는 번역을 부르지 않는다 (디바운스)",
          h0["gtx"] + h0["alt"] + h0["mem"] == 0 and ko0 == "", {"hits": h0, "ko": ko0})

    # 450ms 넘게 그대로 → 그때 한 번만
    await page.wait_for_timeout(900)
    st = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      return { ko: r.querySelector('.ko').textContent, orig: r.querySelector('.orig').textContent,
               tag: r.querySelector('.tag').textContent };
    }""")
    check("450ms 넘게 그대로인 문장은 그때 한 번 번역해 채운다", st["ko"].strip() == "안녕 거기 친구", st)
    check("문장마다 요청은 하나 (429·백업 합쳐 1회)", hits["gtx"] == 1 and hits["alt"] == 1, dict(hits))
    check("실시간 CC임을 카드 제목에 보인다", st["tag"].startswith("이중 자막") and "실시간 CC" in st["tag"], st["tag"])

    # 끝맺음 기호가 오면 기다리지 않는다
    await page.evaluate("window.__st.t = 2")
    await page.evaluate(*cap("Second line."))
    await page.wait_for_timeout(350)
    st2 = await page.evaluate("document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.ko').textContent")
    check("끝맺음 기호(.)가 오면 기다리지 않고 바로 번역한다", st2.strip() == "둘째 줄.", st2)

    # 다시 — 지금 문장 처음으로
    rep = await page.evaluate("""() => {
      window.__st.t = 9;
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('button')).find(x => x.textContent === '다시').click();
      return { t: window.__st.t };
    }""")
    check("실시간 CC에서도 '다시'가 그 문장 처음으로 되돌린다", abs(rep["t"] - 2.02) < 0.2, rep)

    # 이전 — 지나간 문장의 시각으로 되돌아간다
    await page.evaluate("window.__st.t = 9")
    prev = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('button')).find(x => x.textContent === '이전').click();
      return { t: window.__st.t, seeks: window.__st.seeks || 0 };
    }""")
    check("실시간 CC에서도 '이전'이 지나간 문장 시각으로 되돌린다", prev["t"] < 1 and prev["seeks"] >= 1, prev)

    # 한 문장씩 — 새 문장이 올라오면 멈춘다
    pause = await page.evaluate("""async () => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('button')).find(x => x.textContent === '한 문장씩').click();
      window.__st.paused = false;
      window.__st.t = 20;
      document.querySelector('.ytp-caption-segment').textContent = 'Third line.';
      await new Promise(r => setTimeout(r, 400));
      return { paused: !!window.__st.paused, ko: r.querySelector('.ko').textContent };
    }""")
    check("실시간 CC에서도 '한 문장씩'이 새 문장에서 멈춘다", pause["paused"], pause)
    check("멈춘 문장도 한글로 채워져 있다", pause["ko"].strip() == "셋째 줄.", pause)
    check("스크립트 오류 0건 (실시간 CC)", not errs, errs)
    await ctx.close()


# ------------------------------------------------------------------ Trusted Types — 남은 두 곳 (2.0.29)

TT_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><p id=p>This is the first sentence. And here is another one for the test.</p>
<video id=v src="/v.webm" muted playsinline style="width:320px;height:180px"></video>
<div style="height:1500px"></div></body></html>"""


async def test_trusted_types_sinks(browser):
    log("영상 화질 개선·번역 강조 — 유튜브 Trusted Types에서도 innerHTML 없이 그린다 (2.0.29)")
    ctx, page = await new_page(browser, {"youtube.com": TT_PAGE}, headers=YT_LR_CSP)
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    enforced = await page.evaluate("""() => {
      try { const d = document.createElement('div'); d.innerHTML = '<i></i>'; return false; }
      catch (e) { return String(e).indexOf('TrustedHTML') >= 0; }
    }""")
    check("흉내 페이지가 innerHTML을 막는다 (유튜브와 같은 Trusted Types 환경)", enforced, enforced)
    # 겹친 층 경로(강조 기능이 없는 웹뷰)를 타게 만든다
    await page.evaluate("""() => { try { delete window.Highlight; } catch (e) {}
      try { Object.defineProperty(window, 'Highlight', { value: undefined }); } catch (e) {} }
      """)
    await page.evaluate("""() => { window.__viol = [];
      document.addEventListener('securitypolicyviolation', e => window.__viol.push(e.effectiveDirective + ':' + (e.sample || ''))); }""")
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))

    await page.evaluate("document.getElementById('v').play()")
    await page.wait_for_timeout(200)
    await page.evaluate(js("video_fx.js") + "__mybFx({on:1,sp:40})")
    await page.wait_for_timeout(400)
    fx = await page.evaluate("""() => {
      const svg = document.querySelector('svg');
      const m = document.querySelector('feConvolveMatrix');
      return { svg: !!document.getElementById('myb-fx-sharp'), conv: !!m,
               ns: m ? m.namespaceURI : '', kernel: m ? m.getAttribute('kernelMatrix') : '',
               filter: document.getElementById('v').style.filter };
    }""")
    check("선명하게 — SVG 필터를 createElementNS(SVG)로 만든다",
          fx["svg"] and fx["conv"] and fx["ns"] == "http://www.w3.org/2000/svg"
          and fx["kernel"].startswith("0 -") and "url(" in fx["filter"], fx)

    await page.evaluate(js("translate_pick.js") + "__mybTr(true, 'en,ko')")
    await page.wait_for_timeout(400)
    tp = await page.evaluate("""() => {
      const l = document.getElementById('__myb_tr_layer');
      return { hl: !!(window.CSS && CSS.highlights && window.Highlight), n: window.__mybTr(true, 'en,ko'),
               layer: !!l, kids: l ? l.children.length : -1, tag: l && l.firstChild ? l.firstChild.tagName : '',
               style: l && l.firstChild ? l.firstChild.getAttribute('style') : '' };
    }""")
    check("번역 강조 — 겹친 층을 createElement + appendChild로 그린다 (강조 API가 없을 때)",
          (not tp["hl"]) and tp["layer"] and tp["kids"] > 0 and tp["tag"] == "DIV"
          and "position: absolute" in (tp["style"] or "") and "border-bottom" in (tp["style"] or ""), tp)
    viol = await page.evaluate("window.__viol || []")
    check("두 스크립트가 Trusted Types 위반·콘솔 오류를 만들지 않는다", (not viol) and (not errs),
          {"violations": viol, "pageerrors": errs})
    await page.evaluate("window.__mybFx({on:0}); __mybTr(false)")
    await ctx.close()


# ------------------------------------------------------------------ 자막 문장 🔊 · 한 번 톡으로 재생 (2.0.38)

async def test_ext_yt_lr_say(browser):
    log("유튜브 이중 자막 — 자막 문장 🔊(구글 TTS) · 카드 바깥 한 번 톡으로 재생 (2.0.38)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_PAGE})
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    # 앱 브리지를 흉내 — speak(구글 TTS), ytDictClose(전체화면 사전 박스)
    await page.evaluate("""() => {
      window.__spoke = []; window.__dictClosed = 0;
      window.MyBrowser = { speak: (w) => window.__spoke.push(w),
                           ytDictClose: () => { window.__dictClosed++; } };
    }""")
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)
    await page.evaluate("(function(){" + FAKE_VIDEO_JS + """
      const v = document.querySelector('video');
      window.__st = fakeVideo(v, {t: 0.5, d: 60, paused: false});
      v.pause = function () { window.__st.paused = true; window.__st.pauses = (window.__st.pauses || 0) + 1; };
      v.play = function () { window.__st.paused = false; window.__st.plays = (window.__st.plays || 0) + 1; return Promise.resolve(); };
    })()""")

    btn = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const btns = Array.from(r.querySelectorAll('.ctrls button'));
      const say = btns.find(b => b.textContent === '🔊');
      return { order: btns.map(b => b.textContent), title: say ? say.title : '',
               aria: say ? say.getAttribute('aria-label') : '', orig: r.querySelector('.orig').textContent };
    }""")
    check("제어 줄 순서가 이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기 (2.0.39)",
          btn["order"] == ["이전", "다음", "다시", "한 문장씩", "한글", "🔊", "접기"], btn["order"])
    check("🔊 버튼의 이름이 '자막 문장 발음 듣기' (title·aria-label)",
          btn["title"] == "자막 문장 발음 듣기" and btn["aria"] == "자막 문장 발음 듣기", btn)

    # 자막이 아직 없을 때(안내 문구)에는 읽지도, 멈추지도 않는다
    guide = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(b => b.textContent === '🔊').click();
      return { spoke: window.__spoke.slice(), paused: !!window.__st.paused, orig: r.querySelector('.orig').textContent };
    }""")
    check("안내 문구('자막을 불러오는 중…' 등)는 읽지 않는다", guide["spoke"] == [] and guide["paused"] is False, guide)

    # 실제 자막이 올라오면 그 문장을 읽는다
    line = await page.evaluate("""async (xml) => {
      window.__mybYtCaptionCb('https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en&fmt=srv3', xml);
      await new Promise(r => setTimeout(r, 600));
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      window.__st.paused = false;
      Array.from(r.querySelectorAll('.ctrls button')).find(b => b.textContent === '🔊').click();
      return { orig: r.querySelector('.orig').textContent, spoke: window.__spoke.slice(),
               paused: !!window.__st.paused };
    }""", YT_LR_SRV3)
    check("🔊은 지금 자막 문장을 그대로 읽어 준다 (앱의 구글 TTS)", line["spoke"] == ["Hello there & you"], line)
    check("🔊을 누르면 재생 중이던 영상이 멈춘다 (읽는 동안)", line["paused"] is True, line)

    # 카드 바깥 한 번 톡 → 바로 재생
    resume = await page.evaluate("window.__st.plays || 0")
    await page.mouse.click(200, 120)
    await page.wait_for_timeout(200)
    st = await page.evaluate("(p => ({paused: !!window.__st.paused, plays: window.__st.plays || 0}))(0)")
    check("카드 바깥을 한 번 톡 치면 곧바로 재생한다 (▶ 두 번 터치 없음)",
          st["paused"] is False and st["plays"] > resume, {"before": resume, "after": st})

    # 단어를 눌러 사전을 열면 멈추고, 카드 바깥 톡으로 재생 + 사전 카드 닫힘
    word = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      window.__st.paused = false;
      Array.from(r.querySelectorAll('.w')).find(x => x.textContent === 'Hello').click();
      return { paused: !!window.__st.paused, dict: getComputedStyle(r.querySelector('.dict')).display };
    }""")
    check("단어를 누르면 영상이 멈추고 사전 카드가 열린다", word["paused"] is True and word["dict"] == "block", word)

    await page.mouse.click(200, 120)
    await page.wait_for_timeout(200)
    back = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      return { paused: !!window.__st.paused, dict: getComputedStyle(r.querySelector('.dict')).display,
               closed: window.__dictClosed };
    }""")
    check("한 번 톡으로 재생하면서 사전 카드도 함께 닫는다",
          back["paused"] is False and back["dict"] == "none", back)
    check("전체화면 네이티브 사전 박스(fsDictBox)도 닫으라고 앱에 알린다", back["closed"] >= 2, back)

    # 스크롤·끌기는 재생이 아니다 (이동 12px 이상)
    await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      window.__st.paused = false;
      Array.from(r.querySelectorAll('.ctrls button')).find(b => b.textContent === '🔊').click();
    }""")
    before_drag = await page.evaluate("window.__st.plays || 0")
    await page.mouse.move(150, 100)
    await page.mouse.down()
    await page.mouse.move(150, 190, steps=6)
    await page.mouse.up()
    await page.wait_for_timeout(150)
    drag = await page.evaluate("(p => ({paused: !!window.__st.paused, plays: window.__st.plays || 0}))(0)")
    check("카드 바깥을 끌면(스크롤) 재생하지 않는다",
          drag["paused"] is True and drag["plays"] == before_drag, {"before": before_drag, "after": drag})

    # 카드 안을 누르면 당연히 그대로 (버튼·카드 조작)
    tag = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const b = r.querySelector('.tag').getBoundingClientRect();
      return { x: b.x + 8, y: b.y + b.height / 2 };
    }""")
    await page.mouse.click(tag["x"], tag["y"])
    await page.wait_for_timeout(150)
    inside = await page.evaluate("(p => ({paused: !!window.__st.paused, plays: window.__st.plays || 0}))(0)")
    check("카드 안을 눌렀을 때는 재생하지 않는다",
          inside["paused"] is True and inside["plays"] == before_drag, inside)

    # 전체화면 네이티브 오버레이의 🔊 문장 → cmdYt('playLine')
    native = await page.evaluate("""() => {
      window.__st.paused = false;
      window.__spoke.length = 0;
      window.__mybExtCmd_yt_lr('playLine', null);
      return { spoke: window.__spoke.slice(), paused: !!window.__st.paused };
    }""")
    check("전체화면 오버레이의 '🔊 문장'(playLine)도 같은 문장을 읽고 영상을 멈춘다",
          native["spoke"] == ["Hello there & you"] and native["paused"] is True, native)

    # 사용자가 스스로 재생하면 '우리가 멈춤'은 끝난다 → 바깥 톡이 영상을 건드리지 않는다
    user = await page.evaluate("""() => {
      document.querySelector('video').dispatchEvent(new Event('play'));
      return true;
    }""")
    before_user = await page.evaluate("window.__st.plays || 0")
    await page.mouse.click(200, 120)
    await page.wait_for_timeout(150)
    userst = await page.evaluate("(p => ({paused: !!window.__st.paused, plays: window.__st.plays || 0}))(0)")
    check("사용자가 재생한 뒤에는 바깥 톡이 영상을 건드리지 않는다",
          user and userst["paused"] is True and userst["plays"] == before_user, userst)

    # 이미 멈춰 있던(사용자가 멈춘) 영상은 '우리가 멈춤'으로 세지 않는다
    already = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(b => b.textContent === '🔊').click();
      window.__st.plays = 0;
      return { paused: !!window.__st.paused, spoke: window.__spoke.slice() };
    }""")
    await page.mouse.click(200, 120)
    await page.wait_for_timeout(150)
    alst = await page.evaluate("(p => ({paused: !!window.__st.paused, plays: window.__st.plays || 0}))(0)")
    check("이미 멈춰 있던 영상은 바깥 톡으로도 그대로 (사용자가 멈춘 것을 건드리지 않음)",
          already["spoke"] and alst["paused"] is True and alst["plays"] == 0, alst)

    # 끄면 리스너를 정리 — 그 뒤 바깥 톡은 아무것도 하지 않는다
    off = await page.evaluate("""() => {
      window.__st.paused = false;
      window.__mybExtCmd_yt_lr('playLine', null);   // 우리가 멈춤
      const paused = !!window.__st.paused;
      window.__mybExtOff_yt_lr();
      window.__st.plays = 0;
      return { paused: paused, host: !!document.getElementById('__myb-ext-yt-lr') };
    }""")
    await page.mouse.click(200, 120)
    await page.wait_for_timeout(150)
    offst = await page.evaluate("(p => ({paused: !!window.__st.paused, plays: window.__st.plays || 0, host: !!document.getElementById('__myb-ext-yt-lr')}))(0)")
    check("끄면 pointer·play 리스너까지 정리된다 (그 뒤 바깥 톡은 조용함)",
          off["paused"] and (not offst["host"]) and offst["paused"] is True and offst["plays"] == 0, offst)
    check("스크립트 오류 0건 (문장 🔊·한 번 톡)", not errs, errs)
    await ctx.close()


# ------------------------------------------------------------------ 사전 뜻 3개 · 박스 내부 스크롤 · 다음 (2.0.39)

DICT3_JSON = [{
    "word": "hello",
    "phonetic": "/həˈloʊ/",
    "phonetics": [
        {"text": "/həˈloʊ/", "audio": ""},
        {"text": "", "audio": "https://api.dictionaryapi.dev/media/pronunciations/en/hello-us.mp3"},
    ],
    "meanings": [
        {"partOfSpeech": "noun",
         "definitions": [{"definition": "an utterance of hello, used as a greeting or to begin a telephone conversation",
                          "example": "he said hello to everyone in the room before the meeting started"}]},
        {"partOfSpeech": "verb",
         "definitions": [{"definition": "to say hello to someone, especially in a friendly way when you meet them",
                          "example": "she helloed the new neighbors cheerfully from the doorway"}]},
        {"partOfSpeech": "interjection",
         "definitions": [{"definition": "used as a greeting when you meet someone or answer the telephone",
                          "example": "hello, is there anyone there at all"}]},
        {"partOfSpeech": "adverb",
         "definitions": [{"definition": "the fourth meaning must not show up"}]},
    ],
}]

# 단어·문장 번역 답 (같은 주소를 쓰므로 q로 갈라 준다) — dt=bd면 품사별 뜻도 함께
KO3 = {
    "hello": ("안녕하세요", [["명사", ["안녕", "인사"]], ["동사", ["인사하다"]]]),
    "an utterance of hello, used as a greeting or to begin a telephone conversation": ("안녕이라고 말하는 것", None),
}


def _routes_239(hits):
    async def gtx(route):
        hits["gtx"] += 1
        url = route.request.url
        q = unquote(url.split("q=")[-1])
        ko, senses = KO3.get(q.lower(), (q, None))
        body = [[[ko, q, None, None, 10]]]
        if "dt=bd" in url and senses:
            body.append([[pos, terms] for pos, terms in senses])
        await route.fulfill(body=json.dumps(body, ensure_ascii=False), content_type="application/json")

    async def dic(route):
        hits["dict"] += 1
        await route.fulfill(body=json.dumps(DICT3_JSON), content_type="application/json")

    return [("**/translate.googleapis.com/**", gtx), ("**/api.dictionaryapi.dev/**", dic)]


async def test_ext_yt_lr_239(browser):
    log("유튜브 이중 자막 — 사전 뜻 3개 · 영영 풀이 한글 해석 · 박스 내부 스크롤 · 다음 (2.0.39)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_PAGE})
    hits = {"gtx": 0, "dict": 0}
    for pattern, fn in _routes_239(hits):
        await page.route(pattern, fn)
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)
    await page.evaluate("(function(){" + FAKE_VIDEO_JS + """
      const v = document.querySelector('video');
      window.__st = fakeVideo(v, {t: 0.5, d: 60});
      v.pause = function () { window.__st.paused = true; };
      v.play = function () { window.__st.paused = false; return Promise.resolve(); };
    })()""")

    # 제어 줄 — 이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기
    row = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      return Array.from(r.querySelectorAll('.ctrls button')).map(b => b.textContent);
    }""")
    check("카드 제어 줄이 이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기 (7개)",
          row == ["이전", "다음", "다시", "한 문장씩", "한글", "🔊", "접기"], row)

    await page.evaluate("""async (xml) => {
      window.__mybYtCaptionCb('https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en&fmt=srv3', xml);
      await new Promise(r => setTimeout(r, 400));
    }""", YT_LR_SRV3)
    await page.wait_for_timeout(400)

    # 단어 사전 — 뜻 3개 + 한글 해석 + 발음 mp3
    await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.w')).find(x => x.textContent === 'Hello').click();
    }""")
    await page.wait_for_timeout(1500)
    d = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const b = r.querySelector('.dbody');
      const cs = getComputedStyle(b);
      const deEl = r.querySelector('.de');
      return {
        shown: getComputedStyle(r.querySelector('.dict')).display,
        ko: r.querySelector('.dm').textContent, lines: r.querySelectorAll('.dml').length,
        en: deEl.textContent, enShown: getComputedStyle(deEl).display, white: getComputedStyle(deEl.querySelector('span')).whiteSpace,
        dk: r.querySelector('.dk').textContent, dkShown: getComputedStyle(r.querySelector('.dk')).display,
        overflow: cs.overflowY, maxH: cs.maxHeight, overscroll: cs.overscrollBehavior, touch: cs.touchAction,
        scrollH: b.scrollHeight, clientH: b.clientHeight, inBody: !!b.querySelector('.dm') && !!b.querySelector('.de'),
        naverOut: r.querySelector('.df').parentNode === r.querySelector('.dict'),
      };
    }""")
    check("사전 카드가 열리고 한글 뜻을 한 줄씩 (최대 4개)", d["shown"] == "block" and d["lines"] == 2
          and "[명사] 안녕, 인사" in d["ko"] and "[동사] 인사하다" in d["ko"], d["ko"])
    check("영영 풀이를 3개까지 번호·품사·예문으로 (4번째 뜻은 안 보임)",
          d["enShown"] == "flex" and d["en"].count("예: ") == 3
          and "1. [noun] an utterance of hello" in d["en"]
          and "2. [verb] to say hello to someone" in d["en"]
          and "3. [interjection] used as a greeting" in d["en"]
          and "fourth" not in d["en"], d["en"])
    check("영영 풀이의 줄바꿈이 살아 있다 (de span은 pre-wrap)", d["white"] == "pre-wrap", d["white"])
    check("첫 영영 풀이의 한글 해석이 붙는다", d["dk"].strip() == "영영 뜻 해석: 안녕이라고 말하는 것"
          and d["dkShown"] != "none", d["dk"])
    check("사전 본문은 박스 안에서만 스크롤 (overflow-y auto · max-height · overscroll contain · pan-y)",
          d["overflow"] == "auto" and d["maxH"] == "156px" and d["overscroll"] == "contain"
          and "pan-y" in d["touch"], {k: d[k] for k in ("overflow", "maxH", "overscroll", "touch")})
    check("뜻이 길면 본문이 넘쳐 스크롤된다 (카드가 화면을 덮지 않는다)",
          d["scrollH"] > d["clientH"] and d["inBody"] and d["naverOut"], (d["scrollH"], d["clientH"]))

    # 박스 안에서 굴려도 뒤 유튜브 페이지는 꿈쩍도 안 한다
    box = await page.evaluate("""() => {
      const b = document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.dbody');
      b.scrollTop = 0;
      const x = b.getBoundingClientRect();
      return { x: x.x + x.width / 2, y: x.y + x.height / 2, pageY: window.scrollY };
    }""")
    await page.mouse.move(box["x"], box["y"])
    await page.mouse.wheel(0, 140)
    await page.wait_for_timeout(250)
    iso = await page.evaluate("""() => {
      const b = document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.dbody');
      return { inner: Math.round(b.scrollTop), page: Math.round(window.scrollY) };
    }""")
    check("박스 안에서 굴리면 본문만 스크롤되고 뒤 페이지는 그대로", iso["inner"] > 0 and iso["page"] == box["pageY"], iso)

    # '다음' — 큐 모드는 다음 큐로, 마지막 큐면 끝 유지
    await page.evaluate("window.__st.t = 0.5")
    await page.wait_for_timeout(250)
    nxt = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(x => x.textContent === '다음').click();
      return { t: window.__st.t };
    }""")
    check("큐 모드 '다음'이 다음 자막 시작으로 간다", abs(nxt["t"] - 2.52) < 0.2, nxt)
    await page.wait_for_timeout(300)   # tick이 지금 큐를 마지막 큐로 알아챌 때까지
    last = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(x => x.textContent === '다음').click();
      return { t: window.__st.t };
    }""")
    check("마지막 큐에서는 '다음'이 끝을 넘어가지 않는다", abs(last["t"] - nxt["t"]) < 0.01, last)

    # 폴드8 커버(344dp)에서도 버튼 7개가 한 줄에 들어간다
    await page.set_viewport_size({"width": 344, "height": 700})
    await page.wait_for_timeout(300)
    fit = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const c = r.querySelector('.card').getBoundingClientRect();
      const btns = Array.from(r.querySelectorAll('.ctrls button')).map(b => {
        const x = b.getBoundingClientRect();
        return { t: b.textContent, w: Math.round(x.width), h: Math.round(x.height), right: Math.round(x.right) };
      });
      return { cardRight: Math.round(c.right), btns,
               tagW: Math.round(r.querySelector('.tag').getBoundingClientRect().width) };
    }""")
    check("폴드 커버 344dp에서도 버튼 7개가 카드 안에 한 줄로 들어간다",
          len(fit["btns"]) == 7 and fit["btns"][-1]["right"] <= fit["cardRight"] + 1
          and all(b["w"] >= 25 and b["h"] >= 26 for b in fit["btns"]), fit)
    check("좁은 화면에서도 카드 제목 자리가 남아 있다", fit["tagW"] >= 40, fit["tagW"])
    await ctx.close()

    # ---- 실시간 CC의 '다음' — '이전'으로 되감았던 문장으로 한 칸
    ctx2, page2 = await new_page(browser, {"youtube.com": YT_LR_LIVE_PAGE})
    hits2 = {"gtx": 0, "dict": 0}
    for pattern, fn in _routes_239(hits2):
        await page2.route(pattern, fn)
    await page2.goto("https://m.youtube.com/watch?v=abcdefghijk")
    errs2 = []
    page2.on("pageerror", lambda e: errs2.append(str(e)))
    await page2.evaluate(js("ext_yt_lr.js"))
    await page2.wait_for_timeout(700)
    await page2.evaluate("(function(){" + FAKE_VIDEO_JS + """
      const v = document.querySelector('video');
      window.__st = fakeVideo(v, {t: 0, d: 60});
      v.pause = function () { window.__st.paused = true; };
      v.play = function () { window.__st.paused = false; return Promise.resolve(); };
    })()""")

    def cap(text):
        return ("(t) => { document.querySelector('.ytp-caption-segment').textContent = t; }", text)

    for t, line in ((0, "First line."), (5, "Second line."), (9, "Third line.")):
        await page2.evaluate(f"window.__st.t = {t}")
        await page2.evaluate(*cap(line))
        await page2.wait_for_timeout(320)
    shown = await page2.evaluate(
        "document.getElementById('__myb-ext-yt-lr').shadowRoot.querySelector('.orig').textContent")
    check("실시간 CC 세 문장이 차례로 카드에 올라온다", shown.strip() == "Third line.", shown)

    await page2.evaluate(*cap("Second line."))   # 되감으면 플레이어가 그 문장을 다시 보여 준다
    prev = await page2.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(x => x.textContent === '이전').click();
      return { t: window.__st.t, shown: r.querySelector('.orig').textContent };
    }""")
    check("실시간 CC '이전'이 지난 문장 시각으로 되감는다", abs(prev["t"] - 5.02) < 0.2, prev)
    await page2.wait_for_timeout(700)   # 되감은 문장이 다시 올라온다
    nxt2 = await page2.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(x => x.textContent === '다음').click();
      return { t: window.__st.t, shown: r.querySelector('.orig').textContent };
    }""")
    check("실시간 CC '다음'이 되감았던 문장으로 한 칸 앞으로 간다", abs(nxt2["t"] - 9.02) < 0.2, nxt2)
    far = await page2.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.ctrls button')).find(x => x.textContent === '다음').click();
      return { t: window.__st.t };
    }""")
    check("이미 최신 문장이면 '다음'은 영상만 3초 앞으로 간다", abs(far["t"] - 12.02) < 0.3, far)
    check("스크립트 오류 0건 (2.0.39)", not errs and not errs2, (errs, errs2))
    await ctx2.close()


# ------------------------------------------------------------------ 전체화면 기본 자막 겹침 · 단어 색칠 · 단어장 (2.0.40)

async def test_ext_yt_lr_240(browser):
    log("유튜브 이중 자막 — 전체화면 기본 자막 겹침 · 단어 즐겨찾기 색칠 · 단어장 (2.0.40)")
    ctx, page = await new_page(browser, {"youtube.com": YT_LR_PAGE})
    hits = {"gtx": 0, "dict": 0}
    for pattern, fn in _routes_239(hits):
        await page.route(pattern, fn)
    await page.goto("https://m.youtube.com/watch?v=abcdefghijk")
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    # 앱 브리지를 흉내 — 단어장 저장은 앱(SharedPreferences "myb_ext_vocab")이 한다
    await page.evaluate("""() => {
      window.__toggled = []; window.__saved = false; window.__open = 0;
      window.MyBrowser = {
        speak: () => {},
        ytSub: () => {}, ytDict: () => {}, ytDictClose: () => {},
        vocabKeys: () => (window.__saved ? '["hello"]' : '[]'),
        vocabToggle: (w, p, k, ek, e) => {
          window.__toggled.push([w, p, k, ek, e]);
          window.__saved = !window.__saved;
          return window.__saved ? '1' : '0';
        },
        vocabRemove: () => {}, vocabOpen: () => { window.__open++; }, vocabQuiz: () => {}
      };
    }""")
    await page.evaluate(js("ext_yt_lr.js"))
    await page.wait_for_timeout(700)
    await page.evaluate("(function(){" + FAKE_VIDEO_JS + """
      const v = document.querySelector('video');
      window.__st = fakeVideo(v, {t: 0.5, d: 60});
      v.pause = function () { window.__st.paused = true; };
      v.play = function () { window.__st.paused = false; return Promise.resolve(); };
    })()""")
    await page.evaluate("""async (xml) => {
      window.__mybYtCaptionCb('https://www.youtube.com/api/timedtext?v=abcdefghijk&lang=en&fmt=srv3', xml);
      await new Promise(r => setTimeout(r, 500));
    }""", YT_LR_SRV3)

    def css():
        return ("document.getElementById('__myb-ext-yt-lr-layout').textContent")

    # ---- ① 카드가 떠 있을 때는 예전처럼 숨긴다
    card = await page.evaluate(css())
    check("카드가 자막을 보여 줄 때 유튜브 기본 자막을 숨긴다", "visibility:hidden" in card, card[:120])
    check("display:none은 쓰지 않는다 (실시간 CC 글자를 계속 읽어야 한다)", "display:none" not in card, card[:120])
    check("자막 창·조각·모바일 렌더러까지 덮는다",
          ".ytp-caption-window-container" in card and ".ytp-caption-segment" in card
          and "ytm-closed-caption-renderer" in card, card[:200])

    # ---- ② 전체화면에서도 숨김이 유지된다 (버그 A — 뒤로 겹쳐 보이던 것)
    fs = await page.evaluate("""() => {
      Object.defineProperty(document, 'fullscreenElement',
        { get: () => document.documentElement, configurable: true });
      document.dispatchEvent(new Event('fullscreenchange'));
      return { host: document.getElementById('__myb-ext-yt-lr').style.display,
               css: document.getElementById('__myb-ext-yt-lr-layout').textContent };
    }""")
    check("전체화면으로 들어가면 카드는 숨고(앱 오버레이가 그린다) 기본 자막 숨김은 그대로다",
          "visibility:hidden" in fs["css"], fs)
    await page.wait_for_timeout(300)   # tick이 host를 display:none으로 내린 뒤에도
    fs2 = await page.evaluate("""() => ({ host: document.getElementById('__myb-ext-yt-lr').style.display,
                                         css: document.getElementById('__myb-ext-yt-lr-layout').textContent })""")
    check("전체화면에서 카드가 사라진 뒤에도 기본 자막은 계속 숨겨져 있다 (두 겹으로 안 보인다)",
          fs2["host"] == "none" and "visibility:hidden" in fs2["css"], fs2)

    # ---- ③ 앱이 '전체화면 자막 바를 껐다'고 하면 기본 자막을 되살린다 (자막이 아예 안 보이면 안 되니까)
    off = await page.evaluate("""() => {
      window.__mybExtFsSub(0);
      return document.getElementById('__myb-ext-yt-lr-layout').textContent;
    }""")
    check("앱의 전체화면 자막 바가 꺼져 있으면 기본 자막을 그대로 둔다", off.strip() == "", off)
    on = await page.evaluate("""() => {
      window.__mybExtFsSub(1);
      return document.getElementById('__myb-ext-yt-lr-layout').textContent;
    }""")
    check("자막 바를 다시 켜면 곧바로 숨김 규칙이 돌아온다", "visibility:hidden" in on, on)
    await page.evaluate("""() => { delete document.fullscreenElement;
      document.dispatchEvent(new Event('fullscreenchange')); }""")
    await page.wait_for_timeout(300)

    # ---- ④ 단어 즐겨찾기 (☆ → ★) · 자막 색칠
    await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.w')).find(x => x.textContent === 'Hello').click();
    }""")
    await page.wait_for_timeout(1500)
    star0 = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      const b = r.querySelector('.df .star');
      return { text: b ? b.textContent : '', aria: b ? b.getAttribute('aria-label') : '',
               sv: r.querySelectorAll('.w.sv').length,
               vocabBtn: !!Array.from(r.querySelectorAll('.df button')).find(x => x.textContent === '⭐ 단어장') };
    }""")
    check("사전 카드 아래에 ☆ 즐겨찾기 버튼이 있다 (아직 담기지 않은 단어)", star0["text"] == "☆ 즐겨찾기", star0)
    check("사전 카드 아래에 ⭐ 단어장 버튼도 있다", star0["vocabBtn"], star0)
    check("담기 전에는 자막에 색칠이 없다", star0["sv"] == 0, star0)

    star1 = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      r.querySelector('.df .star').click();
      const b = r.querySelector('.df .star');
      const sv = Array.from(r.querySelectorAll('.w.sv')).map(x => x.textContent);
      return { text: b.textContent, cls: b.className, sv, args: window.__toggled[0] || [],
               has: window.__mybExtVocabHas('Hello'), has2: window.__mybExtVocabHas('there') };
    }""")
    check("☆을 누르면 ★ 저장됨으로 바뀐다", star1["text"] == "★ 저장됨" and "on" in star1["cls"], star1)
    check("앱에 단어·발음기호·한글 뜻·영영 해석을 그대로 넘긴다",
          star1["args"][:2] == ["Hello", "/həˈloʊ/"] and "[명사] 안녕, 인사" in star1["args"][2]
          and "[noun] an utterance of hello" in star1["args"][4], star1["args"])
    check("담은 단어가 자막 문장에서 금빛으로 색칠된다 (.w.sv)", star1["sv"] == ["Hello"], star1["sv"])
    check("전체화면 사전 박스(Java)가 물어보는 __mybExtVocabHas도 맞다",
          star1["has"] == 1 and star1["has2"] == 0, star1)

    star2 = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      r.querySelector('.df .star').click();
      return { text: r.querySelector('.df .star').textContent,
               sv: r.querySelectorAll('.w.sv').length, saved: window.__saved,
               has: window.__mybExtVocabHas('Hello') };
    }""")
    check("★을 다시 누르면 저장이 풀리고 색칠도 즉시 사라진다",
          star2["text"] == "☆ 즐겨찾기" and star2["sv"] == 0 and star2["has"] == 0, star2)

    sync = await page.evaluate("""() => {
      window.__mybExtVocabSync('["hello"]');   // 앱(단어장 화면)에서 담은 것을 알려 온 경우
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      return Array.from(r.querySelectorAll('.w.sv')).map(x => x.textContent);
    }""")
    check("앱 단어장이 바뀌면(__mybExtVocabSync) 색칠도 따라 바뀐다", sync == ["Hello"], sync)

    opened = await page.evaluate("""() => {
      const r = document.getElementById('__myb-ext-yt-lr').shadowRoot;
      Array.from(r.querySelectorAll('.df button')).find(x => x.textContent === '⭐ 단어장').click();
      return window.__open;
    }""")
    check("⭐ 단어장을 누르면 앱에 단어장을 열라고 알린다", opened == 1, opened)

    check("스크립트 오류 0건 (2.0.40)", not errs, errs)
    await ctx.close()


# ------------------------------------------------------------------ 유튜브 광고 스크럽 + 즉시 넘기기 (yt_ad_scrub.js, 1.0.3)

# 유튜브 흉내: 가짜 video(duration·currentTime 제어) + 광고 클래스/덮개/건너뛰기·닫기 단추.
# 앱처럼 유튜브 페이지에 yt_ad_scrub.js 를 넣는다.
YT_SCRUB_HEAD = """<!doctype html><html><head><meta name=viewport content="width=device-width"><style>
body{margin:0}#movie_player{position:relative;width:360px;height:200px;background:#000}
#movie_player video{width:360px;height:200px}
#movie_player button{position:absolute;left:8px;bottom:8px;width:120px;height:32px}
</style></head><body><div id="movie_player" class="html5-video-player">
<video id="vid" style="width:360px;height:200px"></video>
<button id="skip" class="ytp-ad-skip-button" style="display:none">건너뛰기</button>
<button id="modern" class="ytp-ad-skip-button-modern" style="display:none">건너뛰기</button>
<button id="flag" class="ytp-skip-ad-button" style="display:none">건너뛰기</button>
<button id="close" class="ytp-ad-overlay-close-button" style="display:none">닫기</button>
</div><script>
var Q = new URLSearchParams(location.search);
var V = document.getElementById('vid');
window.__clicks = [];
['skip','modern','flag','close'].forEach(function (id) {
  document.getElementById(id).addEventListener('click', function () { window.__clicks.push(id); });
});
var st = window.__st = { t: 0, d: 10 };
V.muted = Q.get('muted') === '1';
Object.defineProperty(V, 'duration', { get: function () { return st.d; } });
Object.defineProperty(V, 'currentTime', { get: function () { return st.t; },
  set: function (x) { st.t = x; } });
window.__startAd = function (mode) {
  var p = document.getElementById('movie_player');
  p.classList.add(mode === 'interrupting' ? 'ad-interrupting' : 'ad-showing');
  var d = document.createElement('div'); d.id = 'ov'; d.className = 'ytp-ad-player-overlay';
  d.style.cssText = 'position:absolute;left:0;top:0;width:300px;height:40px'; p.appendChild(d);
};
window.__startOverlay = function (hidden) {
  var p = document.getElementById('movie_player');
  var d = document.createElement('div'); d.id = 'ov'; d.className = 'ytp-ad-player-overlay';
  d.style.cssText = 'position:absolute;left:0;top:0;width:300px;height:40px' + (hidden ? ';display:none' : '');
  p.appendChild(d);
};
window.__stopAd = function () {
  var p = document.getElementById('movie_player');
  p.classList.remove('ad-showing'); p.classList.remove('ad-interrupting');
  var o = document.getElementById('ov'); if (o) o.parentNode.removeChild(o);
  ['skip','modern','flag','close'].forEach(function (id) { document.getElementById(id).style.display = 'none'; });
};
window.__show = function (id) { document.getElementById(id).style.display = 'inline-block'; };
window.__state = function () { return { muted: V.muted, t: st.t, d: st.d, clicks: window.__clicks.slice() }; };
</script>"""
YT_SCRUB_PAGE = YT_SCRUB_HEAD + "<script>" + js("yt_ad_scrub.js") + "</script></body></html>"

SCRUB_PLAYER_JSON = json.dumps({
    "playabilityStatus": {"status": "OK"},
    "videoDetails": {"videoId": "TESTVID1234", "title": "테스트 영상"},
    "streamingData": {"formats": [{"itag": 18}]},
    "adPlacements": [{"adPlacementRenderer": {}}],
    "playerAds": [{"playerLegacyDesktopWatchAdsRenderer": {}}],
    "adSlots": [{"adSlotRenderer": {}}],
    "adBreakHeartbeatParams": "SECRET",
    "adBreakParams": {"x": 1},
}, ensure_ascii=False)
SCRUB_WATCH_JSON = json.dumps({
    "responseContext": {"ok": 1},
    "playerResponse": {
        "videoDetails": {"videoId": "NEXTVID1234", "title": "다음 영상"},
        "adPlacements": [{"a": 1}], "playerAds": [{"b": 2}], "adBreakParams": {"x": 1},
    },
    "watchNextResponse": {"contents": {"x": 1}, "adSlots": [{"c": 3}]},
}, ensure_ascii=False)
SCRUB_NEXT_JSON = json.dumps({"contents": {"x": 1}, "adSlots": [{"keep": 1}]}, ensure_ascii=False)
# 1.0.7 — 이미 빈 배열인 칸은 그대로 두고 세지 않는다 · 배열이 아닌 값(null)은 [] 로 바꾼다
SCRUB_EMPTY_JSON = json.dumps({
    "videoDetails": {"title": "빈 칸 테스트"},
    "adPlacements": [], "playerAds": [{"b": 1}], "adSlots": None, "adBreakHeartbeatParams": "KEEP",
}, ensure_ascii=False)
SCRUB_ALL_EMPTY_JSON = json.dumps({
    "videoDetails": {"title": "이미 다 빈 배열"},
    "adPlacements": [], "playerAds": [], "adSlots": [], "adBreakParams": {"y": 2},
}, ensure_ascii=False)


async def test_yt_ad_scrub_data(browser):
    log("유튜브 광고 데이터 스크럽 — fetch·XMLHttpRequest (yt_ad_scrub.js · 1.0.3)")
    pages = {"/youtubei/v1/player": SCRUB_PLAYER_JSON, "/youtubei/v1/get_watch": SCRUB_WATCH_JSON,
             "/youtubei/v1/next": SCRUB_NEXT_JSON, "youtube.com": YT_SCRUB_PAGE}
    ctx, page = await new_page(browser, pages)
    errs = []
    page.on("pageerror", lambda e: errs.append(str(e)))
    await page.goto("https://m.youtube.com/watch?v=TESTVID1234")
    info0 = await page.evaluate("__mybYtAdScrubInfo()")
    check("스크립트가 유튜브에서 활성 (active·host)", info0["active"] and info0["host"] == "m.youtube.com", info0)

    r = await page.evaluate("""async () => {
      const res = await fetch('/youtubei/v1/player?prettyPrint=false', {method: 'POST', body: '{}'});
      const j = await res.json();
      const empty = k => Array.isArray(j[k]) && j[k].length === 0;
      return { status: res.status, ok: res.ok, type: res.headers.get('content-type'),
        cl: res.headers.get('content-length'), url: res.url,
        title: j.videoDetails && j.videoDetails.title, hasStreaming: !!j.streamingData,
        emptied: ['adPlacements','playerAds','adSlots'].filter(empty),
        present: ['adPlacements','playerAds','adSlots'].filter(k => Object.prototype.hasOwnProperty.call(j, k)),
        keepHb: j.adBreakHeartbeatParams, keepBp: j.adBreakParams };
    }""")
    check("fetch /youtubei/v1/player (1.0.7): adPlacements·playerAds·adSlots 는 빈 배열 [] · 정상 메타 유지 · 200 OK",
          r["status"] == 200 and r["ok"] and r["emptied"] == ["adPlacements", "playerAds", "adSlots"]
          and r["present"] == ["adPlacements", "playerAds", "adSlots"]
          and r["title"] == "테스트 영상" and r["hasStreaming"], r)
    check("fetch /youtubei/v1/player (1.0.7): adBreakHeartbeatParams·adBreakParams 는 지우지 않고 그대로",
          r["keepHb"] == "SECRET" and r["keepBp"] == {"x": 1}, r)
    check("fetch 새 응답: content-length 지움 · url 유지",
          r["cl"] is None and r["url"] == "https://m.youtube.com/youtubei/v1/player?prettyPrint=false", r)

    g = await page.evaluate("""async () => {
      const res = await fetch('https://m.youtube.com/youtubei/v1/get_watch?prettyPrint=false');
      const j = await res.json(); const pr = j.playerResponse || {}; const wn = j.watchNextResponse || {};
      const empty = (o, k) => Array.isArray(o[k]) && o[k].length === 0;
      return { prEmpty: ['adPlacements','playerAds'].filter(k => empty(pr, k)),
        prBp: pr.adBreakParams,
        wnSlots: wn.adSlots, wnHasSlots: Object.prototype.hasOwnProperty.call(wn, 'adSlots'),
        title: pr.videoDetails && pr.videoDetails.title,
        id: pr.videoDetails && pr.videoDetails.videoId, nextOk: wn.contents && wn.contents.x };
    }""")
    check("fetch /get_watch (1.0.7): 중첩 playerResponse·watchNextResponse 광고 목록 칸까지 빈 배열 [] · 정상 메타 유지",
          g["prEmpty"] == ["adPlacements", "playerAds"] and g["prBp"] == {"x": 1}
          and g["wnSlots"] == [] and g["wnHasSlots"]
          and g["title"] == "다음 영상" and g["id"] == "NEXTVID1234" and g["nextOk"] == 1, g)

    n = await page.evaluate("""async () => {
      const res = await fetch('/youtubei/v1/next?prettyPrint=false'); const j = await res.json();
      return Array.isArray(j.adSlots) ? j.adSlots.length : -1;
    }""")
    check("fetch /youtubei/v1/next (대상 아님): 광고 칸을 건드리지 않고 그대로 (빈 배열로도 안 바뀜)", n == 1, n)

    x = await page.evaluate("""() => new Promise(resolve => {
      const x = new XMLHttpRequest();
      x.open('GET', '/youtubei/v1/player?xhr=1');
      x.onload = () => {
        let j = {}; try { j = JSON.parse(x.responseText); } catch (e) {}
        resolve({ status: x.status, title: j.videoDetails && j.videoDetails.title, len: x.responseText.length,
          emptied: ['adPlacements','playerAds','adSlots'].filter(k => Array.isArray(j[k]) && j[k].length === 0),
          hasHb: x.responseText.indexOf('"adBreakHeartbeatParams":"SECRET"') >= 0,
          hasBp: x.responseText.indexOf('"adBreakParams":{"x":1}') >= 0 });
      };
      x.onerror = () => resolve({ err: 'xhr error' });
      x.send();
    })""")
    check("XHR responseText (1.0.7): 광고 목록 칸은 [] · adBreakHeartbeatParams·adBreakParams 글 그대로 · 정상 메타 유지",
          x.get("emptied") == ["adPlacements", "playerAds", "adSlots"] and x.get("hasHb") is True
          and x.get("hasBp") is True and x.get("title") == "테스트 영상" and x.get("status") == 200, x)

    xj = await page.evaluate("""() => new Promise(resolve => {
      const x = new XMLHttpRequest(); x.open('GET', '/youtubei/v1/get_watch?xhr=json'); x.responseType = 'json';
      x.onload = () => {
        const r = x.response || {}; const pr = r.playerResponse || {};
        const empty = (o, k) => Array.isArray(o[k]) && o[k].length === 0;
        resolve({ prEmpty: ['adPlacements','playerAds'].filter(k => empty(pr, k)),
          prBp: pr.adBreakParams, title: pr.videoDetails && pr.videoDetails.title,
          wnSlots: r.watchNextResponse && r.watchNextResponse.adSlots });
      };
      x.onerror = () => resolve({ err: 'xhr error' }); x.send();
    })""")
    check("XHR responseType=json (1.0.7): playerResponse·watchNextResponse 광고 목록 칸 빈 배열 · adBreakParams 그대로",
          xj.get("prEmpty") == ["adPlacements", "playerAds"] and xj.get("prBp") == {"x": 1}
          and xj.get("wnSlots") == [] and xj.get("title") == "다음 영상", xj)

    xn = await page.evaluate("""() => new Promise(resolve => {
      const x = new XMLHttpRequest(); x.open('GET', '/youtubei/v1/next?xhr=1');
      x.onload = () => { let ok = false; try { ok = Array.isArray(JSON.parse(x.responseText).adSlots); } catch (e) {} resolve(ok); };
      x.send();
    })""")
    check("XHR 대상 아님: 광고 칸 그대로 통과", xn is True, xn)

    before = await page.evaluate("__mybYtAdScrubInfo()")
    await page.evaluate(js("yt_ad_scrub.js"))
    dbl = await page.evaluate("""async () => {
      const b = __mybYtAdScrubInfo().fetch; await fetch('/youtubei/v1/player?again=1');
      return __mybYtAdScrubInfo().fetch - b;
    }""")
    after = await page.evaluate("__mybYtAdScrubInfo()")
    check("두 번 넣어도 한 번만 돎 (가드 __mybYtAdScrub · fetch 한 번만 셈)",
          after["fetch"] - before["fetch"] == 1 and dbl == 1 and after["scrubbed"] - before["scrubbed"] == 1,
          (before, after, dbl))
    check("스크럽 횟수·칸 수 기록 (1.0.7: 빈 배열로 바꾼 칸만 셈 — 5번 · 15칸)",
          after["scrubbed"] == 5 and after["fields"] == 15, after)
    tm = await page.evaluate("__mybYtAdScrubInfo().timings")
    check("지연 계측 timings (1.0.6): fetch 성공마다 kind·at·wall·netMs·textMs·scrubMs·bytes·fields",
          len(tm) == 3 and all(set(("kind", "at", "wall", "netMs", "textMs", "scrubMs", "bytes", "fields")) <= set(x)
                               for x in tm)
          and [x["kind"] for x in tm] == ["player", "get_watch", "player"]
          and [x["fields"] for x in tm] == [3, 3, 3] and all(x["bytes"] > 0 for x in tm), tm)
    check("지연 계측 timings (1.0.6): 구간 시간은 0 이상 정수 ms · at 은 performance.now · wall 은 Date.now",
          all(isinstance(x["netMs"], int) and isinstance(x["textMs"], int) and isinstance(x["scrubMs"], int)
              and x["netMs"] >= 0 and x["textMs"] >= 0 and x["scrubMs"] >= 0
              and isinstance(x["at"], int) and x["at"] >= 0 and x["wall"] > 1500000000000 for x in tm), tm)
    capinfo = await page.evaluate("""async () => {
      for (let i = 0; i < 25; i++) await fetch('/youtubei/v1/player?cap=' + i);
      const t = __mybYtAdScrubInfo().timings;
      return { n: t.length, kinds: t.map(x => x.kind), fields: t[t.length - 1].fields };
    }""")
    check("지연 계측 timings (1.0.6): 링 버퍼는 최근 20건만 남김",
          capinfo["n"] == 20 and all(k == "player" for k in capinfo["kinds"]) and capinfo["fields"] == 3, capinfo)
    check("스크립트 오류 0건", not errs, errs)
    await ctx.close()

    # 1.0.7 — 이미 빈 배열인 칸은 세지 않는다 · 배열이 아닌 값(null)은 [] 로 바꾼다 · 바꿀 칸이 없으면 원본 그대로
    ctx3, page3 = await new_page(browser, {"/youtubei/v1/player": SCRUB_EMPTY_JSON,
                                           "/youtubei/v1/get_watch": SCRUB_ALL_EMPTY_JSON, "youtube.com": YT_SCRUB_PAGE})
    await page3.goto("https://m.youtube.com/watch?v=EMPTYVID1234")
    e = await page3.evaluate("""async () => {
      const j1 = await (await fetch('/youtubei/v1/player?e=1')).json();
      const i1 = __mybYtAdScrubInfo();
      const j2 = await (await fetch('/youtubei/v1/get_watch?e=2')).json();
      const i2 = __mybYtAdScrubInfo();
      return { a: j1.adPlacements, b: j1.playerAds, c: j1.adSlots, hb: j1.adBreakHeartbeatParams,
        fields1: i1.timings[0].fields, scrubbed1: i1.scrubbed,
        fields2: i2.timings[1].fields, scrubbed2: i2.scrubbed,
        keep2: { a: j2.adPlacements, b: j2.playerAds, c: j2.adSlots, bp: j2.adBreakParams } };
    }""")
    check("1.0.7: 이미 빈 배열(adPlacements)은 그대로 두고 세지 않음 · null(adSlots)은 [] 로 · playerAds 도 []",
          e["a"] == [] and e["b"] == [] and e["c"] == [] and e["hb"] == "KEEP" and e["fields1"] == 2, e)
    check("1.0.7: 바꿀 칸이 없으면(이미 다 빈 배열) 원본 그대로 — scrubbed 안 늚 · adBreakParams 보존 · fields 0",
          e["keep2"] == {"a": [], "b": [], "c": [], "bp": {"y": 2}} and e["fields2"] == 0
          and e["scrubbed1"] == 1 and e["scrubbed2"] == 1, e)
    await ctx3.close()

    # 다른 사이트에서는 아예 돌지 않는다 (호스트 확인)
    ctx2, page2 = await new_page(browser, {"example.com": YT_SCRUB_PAGE})
    await page2.goto("https://example.com/watch?v=X")
    t = await page2.evaluate("typeof window.__mybYtAdScrubInfo")
    check("다른 사이트(example.com)에서는 활성화되지 않음", t == "undefined", t)
    await ctx2.close()


async def test_yt_ad_scrub_dom(browser):
    log("유튜브 광고 순간 즉시 넘기기 — 음소거·끝으로·건너뛰기 (yt_ad_scrub.js · 1.0.3)")
    ctx, page = await new_page(browser, {"youtube.com": YT_SCRUB_PAGE})
    await page.goto("https://m.youtube.com/watch?v=DOMVID12345")
    await page.wait_for_timeout(300)
    s = await page.evaluate("__state()")
    i = await page.evaluate("__mybYtAdScrubInfo()")
    check("광고가 없으면 음소거·이동·클릭 없음 · 200ms 간격도 안 돎",
          s["muted"] is False and s["t"] == 0 and s["clicks"] == [] and i["timer"] is False and i["adNow"] is False, (s, i))
    check("지연 계측 videoEvents (1.0.6): 처음엔 비어 있음", i.get("videoEvents") == [], i.get("videoEvents"))

    await page.evaluate("""() => {
      const v = document.getElementById('vid');
      ['loadstart', 'loadedmetadata', 'canplay', 'playing', 'waiting', 'stalled', 'emptied']
        .forEach(t => v.dispatchEvent(new Event(t)));
    }""")
    ve = await page.evaluate("__mybYtAdScrubInfo().videoEvents")
    check("지연 계측 videoEvents (1.0.6): <video> 수명주기 7종을 document 캡처 패시브 리스너로 기록",
          [x["kind"] for x in ve] == ["video:loadstart", "video:loadedmetadata", "video:canplay", "video:playing",
                                       "video:waiting", "video:stalled", "video:emptied"]
          and all(set(("kind", "at", "rs", "ns", "ct", "dur", "paused", "muted")) <= set(x) for x in ve)
          and ve[0]["dur"] == 10 and ve[0]["ct"] == 0 and ve[0]["paused"] is True and ve[0]["muted"] is False
          and isinstance(ve[0]["at"], int), ve)
    await page.evaluate("""() => {
      const v = document.getElementById('vid');
      for (let i = 0; i < 5; i++) v.dispatchEvent(new Event('playing'));
    }""")
    ve2 = await page.evaluate("__mybYtAdScrubInfo().videoEvents")
    check("지연 계측 videoEvents (1.0.6): playing 몰림은 250ms 안 중복을 거름", len(ve2) == 7, ve2)

    await page.evaluate("__startAd('showing'); __show('skip');")
    await page.wait_for_timeout(350)
    s = await page.evaluate("__state()")
    i = await page.evaluate("__mybYtAdScrubInfo()")
    check("광고(.ad-showing): 음소거 + duration 으로 이동 + 건너뛰기 클릭 + 광고 중에만 간격",
          s["muted"] is True and s["t"] == 10 and "skip" in s["clicks"] and i["timer"] is True and i["adNow"] is True,
          (s, i))
    await page.evaluate("__stopAd()")
    await page.wait_for_timeout(400)
    s = await page.evaluate("__state()")
    i = await page.evaluate("__mybYtAdScrubInfo()")
    check("광고가 끝나면 원래 muted(false)로 되돌림 · 간격 멈춤",
          s["muted"] is False and i["timer"] is False and i["adNow"] is False, (s, i))
    await ctx.close()

    # .ad-interrupting + 원래 음소거였던 경우 — 광고 끝나도 음소거 유지
    ctx2, page2 = await new_page(browser, {"youtube.com": YT_SCRUB_PAGE})
    await page2.goto("https://m.youtube.com/watch?v=DOMVID22222&muted=1")
    await page2.wait_for_timeout(200)
    await page2.evaluate("__startAd('interrupting'); __show('close');")
    await page2.wait_for_timeout(350)
    s2 = await page2.evaluate("__state()")
    check(".ad-interrupting + 원래 음소거: 음소거 유지 + 닫기 단추 클릭 + 이동",
          s2["muted"] is True and "close" in s2["clicks"] and s2["t"] == 10, s2)
    await page2.evaluate("__stopAd()")
    await page2.wait_for_timeout(400)
    m2 = await page2.evaluate("document.getElementById('vid').muted")
    check("원래 음소거였으면 광고 뒤에도 음소거 유지", m2 is True, m2)
    await ctx2.close()

    # 보이는 .ytp-ad-player-overlay 만 있어도 광고 · display:none 덮개는 아님
    ctx3, page3 = await new_page(browser, {"youtube.com": YT_SCRUB_PAGE})
    await page3.goto("https://m.youtube.com/watch?v=DOMVID33333")
    await page3.wait_for_timeout(200)
    await page3.evaluate("__startOverlay(false)")
    await page3.wait_for_timeout(350)
    s3 = await page3.evaluate("__state()")
    check("보이는 .ytp-ad-player-overlay 만 있어도 광고로 봄 (음소거·이동)",
          s3["muted"] is True and s3["t"] == 10, s3)
    await page3.evaluate("__stopAd()")
    await page3.wait_for_timeout(400)
    await page3.evaluate("window.__st.t = 0; __startOverlay(true)")
    await page3.wait_for_timeout(300)
    s3b = await page3.evaluate("__state()")
    check("보이지 않는(display:none) 덮개는 광고 아님",
          s3b["muted"] is False and s3b["t"] == 0, s3b)
    await ctx3.close()

    # duration 이 무한대(라이브 등)면 currentTime 은 건드리지 않는다
    ctx4, page4 = await new_page(browser, {"youtube.com": YT_SCRUB_PAGE})
    await page4.goto("https://m.youtube.com/watch?v=DOMVID44444")
    await page4.wait_for_timeout(200)
    await page4.evaluate("window.__st.d = Infinity; __startAd('showing');")
    await page4.wait_for_timeout(350)
    s4 = await page4.evaluate("__state()")
    check("duration 이 유한하지 않으면 이동하지 않음 (음소거는 함)",
          s4["muted"] is True and s4["t"] == 0, s4)
    await ctx4.close()


# 이 묶음의 테스트 (원래 순서)
TESTS = [test_yt_ad_reload_no_fx, test_yt_ad_reload_detect,
         test_yt_ad_scrub_data, test_yt_ad_scrub_dom,
         test_shorts, test_quality, test_video_speed, test_video_speed_idle, test_yt_resume,
         test_yt_ad_reload, test_yt_ad_notice, test_yt_ad_fullscreen_skip, test_yt_ad_skip_panel_and_bg, test_yt_ad_reload_per_video, test_yt_ad_reload_shorts,
         test_yt_ad_reload_guard, test_yt_unmute, test_yt_unmute_volume0, test_yt_unmute_shorts,
         test_yt_unmute_user_mute, test_yt_unmute_window, test_yt_unmute_stuck, test_yt_unmute_guard,
         test_ext_yt_lr_card, test_ext_yt_lr_239, test_ext_yt_lr_csp,
         test_ext_yt_lr_backup, test_ext_yt_lr_live, test_ext_yt_lr_say, test_ext_yt_lr_240,
         test_trusted_types_sinks]
