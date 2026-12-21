"""웹페이지 스크립트 테스트 — 인스타그램·SNS (영상 확대·여러 장·프로필 넘겨보기). 진입점: python3 tests/run_tests.py instagram"""
from common import *  # noqa: F401,F403 (js·check·log·new_page·FAKE_VIDEO_JS 등)


# ------------------------------------------------------------------ 영상 옆 회색 '영상 확대' 버튼 (video_zoom.js)

FEED_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><header style="position:fixed;top:0;left:0;right:0;height:50px;background:#fff;z-index:100">헤더</header>
<main id=feed style="position:relative;z-index:1;transform:translateZ(0);padding-top:60px">
<article><video id=a src="/v.webm" muted loop playsinline style="width:260px;height:400px;display:block"></video></article>
<div style="height:300px"></div>
<article id=post-b style="transform:translateX(0);overflow:hidden">
<video id=b src="/v.webm" muted loop playsinline style="width:260px;height:400px;display:block"></video></article>
<div style="height:3000px"></div></main>
<div id=cover style="position:fixed;bottom:0;left:0;right:0;height:120px;background:#eee;z-index:500">메시지</div>
<script>window.zoomCalls=[];window.MyBrowser={videoZoom:function(on){zoomCalls.push(on);}};</script>
</body></html>"""

BTN_RECT = "(()=>{var h=document.getElementById('myb-zoom-btn');if(!h||getComputedStyle(h).display==='none')return null;" \
           "var r=h.getBoundingClientRect();return [Math.round(r.left),Math.round(r.top)]})()"
BTN_AWAKE = "(()=>{var h=document.getElementById('myb-zoom-btn');var c=getComputedStyle(h);" \
            "return c.display!=='none'&&c.visibility!=='hidden'&&c.pointerEvents!=='none'})()"
RECT = "(id=>{var r=document.getElementById(id).getBoundingClientRect();" \
       "return [Math.round(r.left),Math.round(r.top),Math.round(r.width),Math.round(r.height)]})"


async def test_video_zoom(browser):
    log("영상 옆 회색 확대 버튼 (인스타그램 피드 흉내)")
    ctx, page = await new_page(browser, {"instagram.com": FEED_PAGE})
    await page.goto("https://www.instagram.com/")
    await page.evaluate("document.getElementById('a').play()")  # 첫 영상은 계속 재생 중
    await page.evaluate("window.scrollTo(0, 600)")  # b가 화면 가운데
    await page.evaluate(js("video_zoom.js"))
    await page.wait_for_timeout(700)
    b = await page.evaluate(RECT + "('b')")
    btn = await page.evaluate(BTN_RECT)
    check("보고 있는 영상(b) 오른쪽 옆에 버튼", btn is not None and btn[0] >= b[0] + b[2] and b[1] <= btn[1] <= b[1] + b[3],
          [btn, b])
    await page.locator("#myb-zoom-btn").locator("button").click()
    await page.wait_for_timeout(400)
    check("누르면 b가 들어 올려짐 (첫 영상 아님)",
          await page.evaluate("[...document.querySelectorAll('video[data-myb-lift]')].map(v=>v.id)") == ["b"])
    r = await page.evaluate(RECT + "('b')")
    check("b가 화면 가득", r == [0, 0, 400, 700], r)
    top = await page.evaluate("[document.elementFromPoint(200,25).id,document.elementFromPoint(200,350).id,"
                              "document.elementFromPoint(200,650).id]")
    check("헤더·아래 메시지 띠보다 위에 보임", top == ["b", "b", "b"], top)
    check("앱에 '확대 시작' 알림 (주소창·메뉴 숨기기)", await page.evaluate("zoomCalls") == [True])
    check("확대 중엔 버튼 숨김", await page.evaluate(BTN_RECT) is None)
    await page.evaluate(js("aspect.js") + "__mybPos(50,50,1);__mybAR(1);")
    await page.evaluate("var a=document.getElementById('a');a.pause();a.currentTime=0;a.play()")
    await page.wait_for_timeout(1200)
    got = await page.evaluate("[...document.querySelectorAll('video[data-myb-ar]')].map(v=>v.id)")
    check("확대 중 다른 영상이 재생돼도 비율 조절은 b에만", got == ["b"], got)
    r = await page.evaluate(RECT + "('b')")
    check("확대 중 비율(꽉 채우기)도 화면 가득", r == [0, 0, 400, 700], r)
    await page.evaluate("__mybPos(50,50,1);__mybAR(0);__mybLift(false)")
    await page.wait_for_timeout(300)
    r = await page.evaluate(RECT + "('b')")
    check("끝내면 원래 크기로", r[2:] == [260, 400], r)
    check("감쌌던 요소들 원래대로", await page.evaluate(
        "document.getElementById('feed').getAttribute('style')==="
        "'position:relative;z-index:1;transform:translateZ(0);padding-top:60px'&&"
        "document.getElementById('post-b').getAttribute('style')==='transform:translateX(0);overflow:hidden'&&"
        "!document.documentElement.getAttribute('style')"))
    check("끝내면 버튼 다시 보임", await page.evaluate(BTN_RECT) is not None)
    await page.evaluate("window.scrollTo(0, 3000)")
    await page.wait_for_timeout(700)
    check("보이는 영상이 없으면 버튼 숨김", await page.evaluate(BTN_RECT) is None)
    await page.evaluate("document.getElementById('b').style.width='390px';window.scrollTo(0,600)")
    await page.wait_for_timeout(700)
    btn = await page.evaluate(BTN_RECT)
    b = await page.evaluate(RECT + "('b')")
    check("옆에 자리가 없으면 영상 안 오른쪽 위", btn is not None and btn[0] < b[0] + b[2] and btn[1] <= b[1] + 30,
          [btn, b])
    check("버튼은 반투명 회색 (파란색 아님)", await page.evaluate(
        "getComputedStyle(document.getElementById('myb-zoom-btn').shadowRoot.querySelector('button')).backgroundColor")
          == "rgba(40, 40, 40, 0.42)")
    check("처음엔 보임", await page.evaluate(BTN_AWAKE))
    await page.wait_for_timeout(3600)
    check("3초 동안 안 누르면 사라짐", not await page.evaluate(BTN_AWAKE))
    await page.evaluate("document.body.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true}))")
    await page.wait_for_timeout(100)
    check("화면을 만지면 다시 나타남", await page.evaluate(BTN_AWAKE))
    await page.wait_for_timeout(3600)
    await page.evaluate("window.scrollTo(0,0)")
    await page.wait_for_timeout(700)
    check("다른 영상으로 넘어가면 다시 나타남", await page.evaluate(BTN_AWAKE))
    await ctx.close()


# 여러 장 게시물: 1장 사진, 2장 영상. 넘김 칸(ul)이 transform으로 옆으로 밀려 있고,
# 인스타그램처럼 영상 칸(li)이 화면에서 안 보이면 영상을 멈춤
CAROUSEL_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width"></head>
<body style="margin:0"><div style="height:80px"></div>
<div id=box style="width:300px;overflow:hidden"><ul id=ul style="display:flex;gap:20px;margin:0;padding:0;list-style:none;transform:translateX(-320px)">
<li style="flex:0 0 300px"><div style="width:300px;height:400px;background:#c96"></div></li>
<li id=li2 style="flex:0 0 300px"><video id=cv src="/v.webm" muted loop playsinline style="width:300px;height:400px;display:block"></video></li>
</ul></div><div style="height:2000px"></div>
<script>window.MyBrowser={videoZoom:function(){}};var cv=document.getElementById('cv');cv.play();
new IntersectionObserver(function(es){es.forEach(function(e){if(!e.isIntersecting)cv.pause();else cv.play();});})
.observe(document.getElementById('li2'));
// 인스타그램처럼 자주(0.1초마다) 영상 칸이 넘김 상자 안에 보이는지 확인해 안 보이면 멈춤 → 멈춤·재생 반복이면 느리게 보임
window.pauses=0;cv.addEventListener('pause',function(){pauses++;});
setInterval(function(){var a=document.getElementById('li2').getBoundingClientRect(),b=document.getElementById('box').getBoundingClientRect();
if(a.right<=b.left+1||a.left>=b.right-1)cv.pause();},100);</script></body></html>"""


async def test_video_zoom_csp(browser):
    """2.0.48 — 인스타그램이 Trusted Types CSP를 걸어도 확대 버튼이 뜬다 (예전엔 root.innerHTML에서 TypeError로 멈춤)"""
    log("영상 확대 버튼 — require-trusted-types-for 'script' CSP (2.0.48)")
    ctx, page = await new_page(browser, {"instagram.com": FEED_PAGE},
                               headers={"Content-Security-Policy": "require-trusted-types-for 'script'"})
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    await page.goto("https://www.instagram.com/")
    tt = await page.evaluate("(()=>{try{document.createElement('div').innerHTML='<b>x</b>';return false}catch(e){return true}})()")
    check("흉내 페이지에 Trusted Types가 실제로 걸려 있다 (innerHTML 문자열이 막힘)", tt is True, tt)
    await page.evaluate("window.scrollTo(0, 600)")
    await page.evaluate(js("video_zoom.js"))
    await page.wait_for_timeout(700)
    check("스크립트 오류 없음", not [e for e in errors if "TrustedHTML" in e or "TypeError" in e], errors)
    check("CSP 아래에서도 버튼이 보인다", await page.evaluate(BTN_RECT) is not None)
    shape = await page.evaluate("(()=>{var r=document.getElementById('myb-zoom-btn').shadowRoot;"
                                "var b=r.querySelector('button');return [!!r.querySelector('style'),"
                                "b.getAttribute('aria-label'),!!b.querySelector('svg path')]})()")
    check("버튼 모양(스타일·이름·아이콘) 그대로", shape == [True, "영상 확대", True], shape)
    await page.locator("#myb-zoom-btn").locator("button").click()
    await page.wait_for_timeout(400)
    check("누르면 영상이 들어 올려진다",
          await page.evaluate("[...document.querySelectorAll('video[data-myb-lift]')].map(v=>v.id)") == ["b"])
    await ctx.close()


IG_VIEWPORT_PAGE = """<!doctype html><html><head><meta name=viewport content="width=device-width, initial-scale=1"></head>
<body>ig</body></html>"""


async def test_ig_fit_burst(browser):
    """2.0.49/2.0.51 — 인스타그램이 0.5초 안에 viewport를 여러 번 다시 써도 휴대폰 폭(720)으로 돌아온다
    (11/24 잠금만 있을 때는 device-width로 남아 폴드 펼친 화면에서 게시물 팝업이 찌그러졌다 — 스크린샷 45852)"""
    log("인스타그램 화면 폭 — viewport를 연달아 다시 써도 휴대폰 모양으로 (2.0.49)")
    ctx, page = await new_page(browser, {"instagram.com": IG_VIEWPORT_PAGE})
    await page.goto("https://www.instagram.com/u/")
    await page.evaluate(js("force_zoom.js"))
    await page.evaluate(js("ig_fit.js"))
    await page.evaluate("__mybIgFit(880, true, 736, 720)")
    await page.wait_for_timeout(100)
    vp = "document.querySelector('meta[name=viewport]').content"
    check("처음엔 폭 720", "width=720" in await page.evaluate(vp), await page.evaluate(vp))
    await page.evaluate("""(async()=>{var m=document.querySelector('meta[name=viewport]');
      for(var i=0;i<8;i++){m.setAttribute('content','width=device-width, initial-scale=1');
      await new Promise(r=>setTimeout(r,50));}})()""")
    await page.wait_for_timeout(1500)
    got = await page.evaluate(vp)
    check("0.4초 안에 8번 다시 써도 1.5초 뒤엔 폭 720으로 돌아옴", "width=720" in got and "maximum-scale=10" in got, got)
    await page.evaluate("""(async()=>{var m=document.querySelector('meta[name=viewport]');
      for(var i=0;i<60;i++){m.setAttribute('content','width=device-width, initial-scale=1');
      await new Promise(r=>setTimeout(r,20));}})()""")
    await page.wait_for_timeout(1500)
    got = await page.evaluate(vp)
    check("1.2초 내내 다시 써도(싸움) 멈추지 않고 끝나면 폭 720", "width=720" in got, got)
    await ctx.close()


IG_BLOCKED_VP = """<!doctype html><html><head><meta name=viewport content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"></head><body>ig</body></html>"""


async def test_ig_fit_no_loop(browser):
    """2.0.51 — 잠금 없이도 멈추지 않는다: ig_fit·force_zoom이 viewport를 고친 뒤 서로 다시 고치는 무한 반복이 없다
    (11/24 잠금은 '손가락으로 축소'와의 다툼 때문 — 그 기능은 50c10ec에서 지웠다)"""
    log("인스타그램 화면 폭 — 잠금 없이 무한 반복 없음 (2.0.51)")
    for w, want in ((880, "width=720"), (344, "width=device-width")):
        ctx, page = await new_page(browser, {"instagram.com": IG_BLOCKED_VP})
        await page.goto("https://www.instagram.com/u/")
        await page.evaluate("window.__cnt=0;new MutationObserver(function(l){__cnt+=l.length}).observe("
                            "document.documentElement,{subtree:true,attributes:true,attributeFilter:['content']})")
        await page.evaluate(js("force_zoom.js"))
        await page.evaluate(js("ig_fit.js"))
        await page.evaluate(f"__mybIgFit({w}, true, 736, 720)")
        await page.evaluate("""(async()=>{var m=document.querySelector('meta[name=viewport]');for(var i=0;i<30;i++){
          m.setAttribute('content','width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no');
          await new Promise(r=>setTimeout(r,30));}})()""")
        await page.wait_for_timeout(300)
        c1 = await page.evaluate("__cnt")
        await page.wait_for_timeout(1500)
        c2 = await page.evaluate("__cnt")
        vp = await page.evaluate("document.querySelector('meta[name=viewport]').content")
        check(f"폭 {w}: 30번 다시 써도 끝나면 더 바뀌지 않음(멈춤 없음) · {want}",
              c2 == c1 and want in vp and "maximum-scale=10" in vp, [c2 - c1, vp])
        await ctx.close()


async def test_video_zoom_carousel(browser):
    log("여러 장 게시물(사진→영상)에서 영상 확대")
    ctx, page = await new_page(browser, {"instagram.com": CAROUSEL_PAGE})
    await page.goto("https://www.instagram.com/p/x/")
    await page.wait_for_timeout(500)
    await page.evaluate(js("video_zoom.js"))
    await page.wait_for_timeout(600)
    check("확대 전 영상 재생 중", not await page.evaluate("cv.paused"))
    await page.locator("#myb-zoom-btn").locator("button").click()
    await page.wait_for_timeout(300)
    t0 = await page.evaluate("[cv.currentTime, performance.now(), pauses]")
    await page.wait_for_timeout(2000)
    t1 = await page.evaluate("[cv.currentTime, performance.now(), pauses]")
    # 영상(v.webm)이 짧아 반복(loop)될 수 있으므로 멈춤 횟수로 판단 + 재생 위치가 움직였는지
    check("확대 중 멈춤·재생 반복 없음 (느리게 보이지 않음)", t1[2] == t0[2], [t0, t1])
    check("영상 칸이 넘김 상자 안 원래 자리에 그대로", await page.evaluate(
        "(()=>{var a=document.getElementById('li2').getBoundingClientRect(),b=document.getElementById('box').getBoundingClientRect();"
        "return Math.round(a.left)===Math.round(b.left)})()"))
    check("확대해도 영상이 멈추지 않음", await page.evaluate("[...document.querySelectorAll('video[data-myb-lift]')].map(v=>v.id)")
          == ["cv"] and not await page.evaluate("cv.paused"))
    await page.evaluate("document.body.dispatchEvent(new PointerEvent('pointerdown',{bubbles:true}));cv.pause()")
    await page.wait_for_timeout(400)
    check("확대 중 사용자가 직접 멈추면 그대로 멈춤", await page.evaluate("cv.paused"))
    await page.evaluate("__mybLift(false)")
    check("끝내면 넘김 칸 style 원래대로", await page.evaluate(
        "document.getElementById('ul').getAttribute('style')==="
        "'display:flex;gap:20px;margin:0;padding:0;list-style:none;transform:translateX(-320px)'"))
    await ctx.close()


# ------------------------------------------------------------------ 인스타그램 프로필 넘겨보기 (ig_next.js)

# 흉내 인스타그램: 한 페이지 앱(SPA). 프로필 /u/ 에 게시물 칸 4개(A 사진, B 영상, C 여러 장 사진, D 영상),
# 끝까지 내리면 E(사진)를 더 불러옴. 칸을 누르면 history.pushState로 게시물 화면, 뒤로 가기(popstate)로 프로필.
IG_APP = """<!doctype html><html><head><meta name=viewport content="width=device-width"><style>
body{margin:0;background:#fff}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:2px}.grid a{display:block;height:180px;background:#ccc}
#media{width:400px;height:500px;position:relative;overflow:hidden}#media img,#media video{width:400px;height:500px;display:block;object-fit:cover;flex:0 0 400px}
</style></head><body><div id=app></div><script>
var POSTS=[['p','A','img'],['reel','B','vid'],['p','C','car'],['reel','D','vid'],['p','E','img']];
var shown=4;window.profY=0;window.renders=0;
function nav(u){history.pushState({},'',u);render();}
window.addEventListener('popstate',render);
function render(){renders++;var p=location.pathname,app=document.getElementById('app');var m=/\\/(p|reel)\\/(\\w+)/.exec(p);
 if(!m){var h='<div style="height:300px">프로필 u</div><div class=grid>';
  for(var i=0;i<shown;i++){var x=POSTS[i];h+='<a href="/u/'+x[0]+'/'+x[1]+'/">'+x[1]+'</a>';}
  h+='</div><div style="height:500px"></div>';app.innerHTML=h;
  app.querySelectorAll('.grid a').forEach(function(a){a.addEventListener('click',function(e){e.preventDefault();nav(a.getAttribute('href'));});});
  window.scrollTo(0,profY);
 }else{var x=POSTS.filter(function(q){return q[1]===m[2];})[0];
  var h='<div style="height:60px">게시물 '+m[2]+'</div><div id=media>';
  if(x[2]==='img')h+='<img src="/a.png">';
  else if(x[2]==='vid')h+='<video id=vd src="/v.webm" muted loop playsinline></video>';
  else h+='<div id=track style="display:flex"><img src="/c1.png"><img src="/c2.png"></div><button aria-label="다음" id=nb style="position:absolute;right:5px;top:240px">&gt;</button>';
  h+='</div><div style="height:1500px">댓글</div>';app.innerHTML=h;window.scrollTo(0,0);
  if(x[2]==='car'){window.slide=0;document.getElementById('nb').onclick=function(){slide++;document.getElementById('track').style.transform='translateX(-'+(400*slide)+'px)';this.remove();};}
  var v=document.getElementById('vd');if(v)v.play();
 }}
window.addEventListener('scroll',function(){if(/\\/(p|reel)\\//.test(location.pathname))return;profY=scrollY;
 if(innerHeight+scrollY>=document.documentElement.scrollHeight-5&&shown<POSTS.length){setTimeout(function(){shown=POSTS.length;render();},300);}});
render();
</script></body></html>"""

SWIPE = """((dy, x, y) => { x = x || 200; y = y || 300;
  var el = document.elementFromPoint(x, y) || document.body;
  function T(yy) { return new Touch({identifier: 1, target: el, clientX: x, clientY: yy}); }
  function ev(type, yy) { var t = T(yy); el.dispatchEvent(new TouchEvent(type, {bubbles: true, cancelable: true,
    touches: type === 'touchend' ? [] : [t], targetTouches: type === 'touchend' ? [] : [t], changedTouches: [t]})); }
  ev('touchstart', y); ev('touchmove', y + dy / 3); ev('touchmove', y + dy * 2 / 3); ev('touchmove', y + dy); ev('touchend', y + dy);
})"""


async def ig_path(page):
    return await page.evaluate("location.pathname")


async def wait_path(page, want, ms=6000):
    for _ in range(ms // 100):
        if await ig_path(page) == want and not await page.evaluate("document.getElementById('myb-ig-cover')"):
            return True
        await page.wait_for_timeout(100)
    return False


async def test_ig_next(browser):
    log("인스타그램 프로필 넘겨보기 (흉내 인스타그램)")
    ctx, page = await new_page(browser, {"instagram.com": IG_APP})
    await page.goto("https://www.instagram.com/u/")
    await page.evaluate(js("ig_next.js"))
    # 게시물 주소로 바로 연 경우(프로필에서 안 누름)는 넘기지 않음
    await page.evaluate("history.pushState({},'','/u/p/A/');render()")
    check("프로필에서 안 연 게시물은 넘겨보기 아님", not (await page.evaluate("__mybIg()"))["active"])
    await page.evaluate(SWIPE + "(-200)")
    await page.wait_for_timeout(500)
    check("(2.0.48) 그때 사진 위를 쓸면 넘기지 않고 이유를 알려 준다",
          await ig_path(page) == "/u/p/A/" and await page.evaluate(
              "(document.getElementById('myb-ig-toast')||{}).textContent") == "프로필에서 연 게시물만 위아래로 넘길 수 있어요",
          await ig_path(page))
    await page.evaluate("history.back()")
    await page.wait_for_timeout(300)

    await page.click("a[href='/u/reel/B/']")
    await page.wait_for_timeout(300)
    info = await page.evaluate("__mybIg()")
    check("프로필에서 누른 게시물: 순서 기억 (B = 2번째, 4개)", info["active"] and info["index"] == 1 and info["count"] == 4, info)
    await page.evaluate(SWIPE + "(-200)")
    check("사진·영상 위를 위로 쓸면 다음(아래) 게시물 C", await wait_path(page, "/u/p/C/"), await ig_path(page))
    await page.evaluate(SWIPE + "(200)")
    check("아래로 쓸면 이전(위) 게시물 B", await wait_path(page, "/u/reel/B/"), await ig_path(page))
    await page.evaluate(SWIPE + "(200)")
    await wait_path(page, "/u/p/A/")
    await page.evaluate(SWIPE + "(200)")
    await page.wait_for_timeout(800)
    check("첫 게시물에서 이전 → 그대로 + 안내", await ig_path(page) == "/u/p/A/" and
          await page.evaluate("(document.getElementById('myb-ig-toast')||{}).textContent") == "첫 게시물이에요")
    y0 = await page.evaluate("scrollY")
    await page.evaluate(SWIPE + "(-200, 200, 650)")  # 사진 아래(댓글)를 쓸면 넘기지 않음
    await page.wait_for_timeout(800)
    check("사진·영상 밖을 쓸면 넘기지 않음", await ig_path(page) == "/u/p/A/", await ig_path(page))
    await page.evaluate(SWIPE + "(-30)")
    await page.wait_for_timeout(800)
    check("살짝(60px 미만) 쓸면 넘기지 않음", await ig_path(page) == "/u/p/A/")
    # D(4번째, 지금 보이는 마지막) → 프로필 끝까지 내려 E를 더 불러와서 열기
    for want in ("/u/reel/B/", "/u/p/C/", "/u/reel/D/"):
        await page.evaluate(SWIPE + "(-200)")
        await wait_path(page, want)
    await page.evaluate(SWIPE + "(-200)")
    check("목록 끝이면 프로필을 더 불러와 다음(E) 게시물", await wait_path(page, "/u/p/E/", 8000), await ig_path(page))
    check("더 불러온 것까지 기억 (5개)", (await page.evaluate("__mybIg()"))["count"] == 5)
    await page.evaluate(SWIPE + "(-200)")
    seen = False
    for _ in range(70):
        await page.wait_for_timeout(100)
        if await page.evaluate("(document.getElementById('myb-ig-toast')||{}).isConnected&&"
                               "document.getElementById('myb-ig-toast').textContent") == "마지막 게시물이에요":
            seen = True
            break
    check("진짜 마지막에서 다음 → 안내 + 그 게시물로 돌아옴", seen and await wait_path(page, "/u/p/E/", 3000),
          [seen, await ig_path(page)])

    # ⇊ 자동: 사진은 정한 시간 뒤, 영상은 끝나면(반복 재생으로 처음에 돌아가면), 여러 장 사진은 첫 장만, 마지막 뒤엔 처음으로
    await page.evaluate(SWIPE + "(200)")
    await wait_path(page, "/u/reel/D/")
    await page.evaluate(js("auto_scroll.js") + "__mybIgPhotoMs(1200);__mybAutoScroll(true, 90)")
    y1 = await page.evaluate("scrollY")
    await page.wait_for_timeout(1500)
    check("게시물 화면에서는 자동 스크롤이 내리지 않음 (넘겨보기가 맡음)", await page.evaluate("scrollY") == y1)
    check("영상(3초)이 끝나면 다음 게시물 E", await wait_path(page, "/u/p/E/", 6000), await ig_path(page))
    check("마지막(E) 다음은 첫 게시물 A로 (반복)", await wait_path(page, "/u/p/A/", 9000), await ig_path(page))
    check("사진(A)은 정한 시간 뒤 다음 B", await wait_path(page, "/u/reel/B/", 4000), await ig_path(page))
    check("영상(B) 끝나면 C", await wait_path(page, "/u/p/C/", 6000), await ig_path(page))
    check("여러 장 사진 게시물(C)은 나머지 장을 안 보고 바로 다음 게시물 D", await wait_path(page, "/u/reel/D/", 4000)
          and await page.evaluate("window.slide") == 0, [await page.evaluate("window.slide"), await ig_path(page)])
    # 만지는 동안은 넘기지 않음
    await page.evaluate("history.back()")
    await page.wait_for_timeout(500)
    await page.click("a[href='/u/p/A/']")
    await wait_path(page, "/u/p/A/")
    await page.evaluate("window.dispatchEvent(new TouchEvent('touchstart',{touches:[new Touch({identifier:2,target:document.body,clientX:10,clientY:10})]}))")
    await page.wait_for_timeout(2500)
    check("화면을 만지는 동안은 넘기지 않음", await ig_path(page) == "/u/p/A/")
    await page.evaluate("window.dispatchEvent(new TouchEvent('touchend',{changedTouches:[new Touch({identifier:2,target:document.body,clientX:10,clientY:10})]}))")
    check("손을 떼면 잠시 뒤 다시 넘김", await wait_path(page, "/u/reel/B/", 6000), await ig_path(page))
    await page.evaluate("__mybAutoScroll(false)")
    # 프로필 화면에서는 자동 스크롤이 평소처럼 내려감
    await page.evaluate("history.back()")
    await page.wait_for_timeout(500)
    await page.evaluate("window.scrollTo(0,0);__mybAutoScroll(true, 300)")
    await page.wait_for_timeout(1000)
    check("프로필 화면에서는 자동 스크롤이 평소처럼 내려감", await page.evaluate("scrollY") > 100, await page.evaluate("scrollY"))
    await page.evaluate("__mybAutoScroll(false)")
    # 넓은 화면(폴드 펼침): 게시물이 프로필 위 팝업(role=dialog)으로 뜨면 팝업 안 사진을 고름
    await page.click("a[href='/u/p/A/']")
    await wait_path(page, "/u/p/A/")
    await page.evaluate("document.getElementById('media').style.cssText='width:300px;height:300px';"
                        "var bg=document.createElement('img');bg.style.cssText='position:fixed;left:0;top:0;width:400px;height:700px;z-index:0';"
                        "document.body.prepend(bg);var dl=document.createElement('div');dl.setAttribute('role','dialog');"
                        "dl.style.cssText='position:fixed;left:50px;top:200px;z-index:5;background:#fff';"
                        "dl.appendChild(document.getElementById('media'));document.body.appendChild(dl)")
    await page.evaluate(SWIPE + "(-200, 20, 100)")
    await page.wait_for_timeout(800)
    check("팝업 뒤 프로필 사진 위를 쓸면 넘기지 않음", await ig_path(page) == "/u/p/A/", await ig_path(page))
    await page.evaluate(SWIPE + "(-200, 200, 350)")
    check("팝업으로 뜬 게시물도 팝업 사진 위를 쓸면 넘김", await wait_path(page, "/u/reel/B/"), await ig_path(page))
    await ctx.close()



async def test_ig_next_idle(browser):
    log("인스타그램 넘겨보기 타이머 (넘길 때·⇊ 켤 때만)")
    ctx, page = await new_page(browser, {"instagram.com": IG_APP})
    await page.goto("https://www.instagram.com/u/")
    await page.evaluate(TICK_COUNTER + js("ig_next.js"))
    await page.click("a[href='/u/reel/B/']")
    await page.wait_for_timeout(1500)
    info = await page.evaluate("__mybIg()")
    n = await page.evaluate("[" + TICKS + "(150), " + TICKS + "(250)]")
    check("가만히 보는 동안(⇊ 꺼짐) 150ms·250ms 감시가 안 돎", n == [0, 0] and not info["navTimer"]
          and not info["autoTimer"] and info["active"], (n, info))
    await page.evaluate(SWIPE + "(-200)")
    await page.wait_for_timeout(50)
    during = (await page.evaluate("__mybIg()"))["navTimer"]
    ok = await wait_path(page, "/u/p/C/")
    await page.wait_for_timeout(500)
    after = await page.evaluate("__mybIg()")
    check("쓸어 넘기는 동안만 넘김 감시가 돌고, 다음 게시물에 닿으면 멈춤", during and ok and not after["navTimer"],
          (during, ok, after))
    await page.evaluate(js("auto_scroll.js") + "__mybIgPhotoMs(60000);__mybAutoScroll(true, 90)")
    await page.wait_for_timeout(700)
    on = await page.evaluate("[__mybIg().autoTimer, " + TICKS + "(250)]")
    check("⇊를 켜면 자동 넘김 감시가 깨어남", on[0] and on[1] >= 1, on)
    await page.evaluate("__mybAutoScroll(false)")
    n1 = await page.evaluate(TICKS + "(250)")
    await page.wait_for_timeout(800)
    check("⇊를 끄면 다시 쉼", not (await page.evaluate("__mybIg()"))["autoTimer"]
          and await page.evaluate(TICKS + "(250)") == n1)
    await ctx.close()

    # ⇊가 이미 켜진 페이지에 넣어도 바로 깨어남 (넣는 순서가 바뀌어도)
    ctx, page = await new_page(browser, {"instagram.com": IG_APP})
    await page.goto("https://www.instagram.com/u/")
    await page.evaluate(js("auto_scroll.js") + "__mybAutoScroll(true, 90);" + js("ig_next.js"))
    check("⇊가 먼저 켜져 있어도 자동 넘김 감시가 돎", (await page.evaluate("__mybIg()"))["autoTimer"])
    await page.evaluate("__mybAutoScroll(false)")
    await ctx.close()


# ------------------------------------------------------------------ 폴드 접기·펴기: 인스타그램 화면 모양 고정 (ig_fit.js)

IG_WIDE = """<!doctype html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover">
<style>body{margin:0;font:14px sans-serif}.nav{position:fixed;left:0;right:0;bottom:0;height:50px;background:#eee}
@media (min-width:736px){.nav{top:0;right:auto;width:72px;height:auto}body{padding-left:72px}}</style></head>
<body><div class=nav></div><p>피드</p><script>window.rewrite=function(){document.querySelector('meta[name=viewport]')
.setAttribute('content','width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover');};
</script></body></html>"""
IG_STATE = ("({wide: matchMedia('(min-width:736px)').matches, iw: innerWidth, "
            "scale: Math.round(visualViewport.scale*100)/100, meta: document.querySelector('meta[name=viewport]').content})")


async def ig_wide_page(browser, w):
    ctx = await browser.new_context(viewport={"width": w, "height": 820}, device_scale_factor=2.625, is_mobile=True, has_touch=True)
    page = await ctx.new_page()

    async def h(route):
        await route.fulfill(body=IG_WIDE, content_type="text/html; charset=utf-8")
    await page.route("**/*", h)
    await page.goto("https://www.instagram.com/")
    return ctx, page


async def test_ig_fit(browser):
    log("인스타그램 화면 모양 고정 (폴드 접기·펴기)")
    # 고치기 전: 앞화면(412)은 휴대폰 모양, 펼친 화면(750·832)은 넓은 모양 → 접고 펼 때마다 모양·크기가 바뀜
    seen = {}
    for w in (412, 750, 832):
        ctx, page = await ig_wide_page(browser, w)
        seen[w] = (await page.evaluate(IG_STATE))["wide"]
        await ctx.close()
    check("(재현) 그대로 두면 펼친 화면에서만 넓은 모양", seen == {412: False, 750: True, 832: True}, seen)
    for w, scale in ((412, 1), (750, 1.04), (832, 1.16)):
        ctx, page = await ig_wide_page(browser, w)
        await page.evaluate(js("force_zoom.js") + js("ig_fit.js") + f"__mybIgFit({w}, true, 736, 720);")
        await page.wait_for_timeout(100)
        st = await page.evaluate(IG_STATE)
        want_iw = w if w < 736 else 720
        check(f"{w}폭: 늘 휴대폰 모양 (폭 {want_iw}, 배율 {scale})", not st["wide"] and st["iw"] == want_iw
              and abs(st["scale"] - scale) < 0.02, st)
        await page.evaluate("rewrite()")
        await page.wait_for_timeout(100)
        st2 = await page.evaluate(IG_STATE)
        check(f"{w}폭: 인스타그램이 viewport를 다시 써도 그대로 (손가락 확대도 유지)", not st2["wide"] and st2["iw"] == want_iw
              and "user-scalable=yes" in st2["meta"] and "maximum-scale=10" in st2["meta"], st2)
        await ctx.close()
    # 같은 페이지에서 폭이 바뀜(접기·펴기 — 앱이 새 폭을 보냄)
    ctx, page = await ig_wide_page(browser, 750)
    await page.evaluate("window.__n=0;new MutationObserver(function(){__n++}).observe(document.head,{subtree:true,attributes:true})")
    await page.evaluate(js("force_zoom.js") + js("ig_fit.js") + "__mybIgFit(750, true, 736, 720);")
    await page.wait_for_timeout(100)
    n = await page.evaluate("__n")
    check("force_zoom과 같이 써도 viewport 고치기가 끝없이 돌지 않음", n <= 4, n)
    await page.set_viewport_size({"width": 412, "height": 820})
    await page.evaluate("__mybIgFit(412, true, 736, 720)")
    await page.wait_for_timeout(100)
    st = await page.evaluate(IG_STATE)
    check("접으면(412) device-width로 돌아옴", not st["wide"] and st["iw"] == 412 and "width=device-width" in st["meta"], st)
    await page.evaluate("__mybIgFit(750, false, 736, 720)")
    await page.set_viewport_size({"width": 750, "height": 820})
    await page.wait_for_timeout(100)
    st = await page.evaluate(IG_STATE)
    check("설정을 끄면 인스타그램이 정한 대로 (펼친 화면 = 넓은 모양)", st["wide"] and st["iw"] == 750, st)
    await page.evaluate(js("ig_fit.js") + "__mybIgFit(750, true, 736, 720);")
    check("두 번 넣어도 하나 (켜면 다시 고정)", (await page.evaluate(IG_STATE))["iw"] == 720)
    await ctx.close()


# ------------------------------------------------------------------ 돋보기 격자 1:1 칸 (ig_explore.js, 2.0.56)

TALL_IMG = "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='100' height='200'%3E%3Crect width='100' height='200' fill='%23c33'/%3E%3C/svg%3E"


def explore_tile(i, kind="p"):
    # 인스타 탐색 칸 흉내: 칸 > 링크 > 비율 상자(padding-bottom 200% = 1:2) > 사진(가득·cover) + 오른쪽 위 아이콘
    return ('<div class=tile style="flex:1 1 0;min-width:0;margin:1px"><a href="/%s/ID%d/" style="display:block">'
            '<div class=ratio style="position:relative;padding-bottom:200%%">'
            '<img id=img%d src="%s" style="position:absolute;top:0;left:0;width:100%%;height:100%%;object-fit:cover">'
            '<span class=icon style="position:absolute;top:4px;right:4px;width:12px;height:12px;background:#fff"></span>'
            '<video class=pv style="display:none"></video>'
            '</div></a></div>') % (kind, i, i, TALL_IMG)


def explore_rows(start, n):
    out = ""
    for r in range(n):
        out += '<div class=row style="display:flex">' + "".join(
            explore_tile(start + r * 3 + c, "reel" if c == 1 else "p") for c in range(3)) + "</div>"
    return out


EXPLORE_PAGE = ("<!doctype html><html><head><meta name=viewport content='width=device-width'></head>"
                "<body style='margin:0'><main id=grid>" + explore_rows(0, 3) + "</main>"
                "<div id=other><a href='/p/OTHER/'><div style='padding-bottom:200%'></div></a></div></body></html>")

TILE_STATE = """(id => { var m = document.getElementById(id), t = m.closest('.tile'), r = t.getBoundingClientRect(),
  q = m.getBoundingClientRect();
  return {w: Math.round(r.width), h: Math.round(r.height), inside: q.top >= r.top - 1 && q.bottom <= r.bottom + 1 &&
          q.left >= r.left - 1 && q.right <= r.right + 1, fit: getComputedStyle(m).objectFit,
          icon: !!t.querySelector('.icon') && t.querySelector('.icon').getBoundingClientRect().top < r.top + 20}; })"""


async def test_ig_explore(browser):
    """2.0.56 — 돋보기 격자의 세로로 긴 칸을 1:1로, 사진은 자르지 않고(contain) 통째로. Trusted Types CSP 아래에서."""
    log("인스타 돋보기 1:1 칸 (2.0.56 · ig_explore.js)")
    ctx, page = await new_page(browser, {"instagram.com": EXPLORE_PAGE},
                               headers={"Content-Security-Policy": "require-trusted-types-for 'script'"})
    await page.goto("https://www.instagram.com/explore/")
    before = await page.evaluate(TILE_STATE + "('img0')")
    check("흉내 칸은 처음에 세로로 길다 (1:2)", before["h"] > before["w"] * 1.8, before)
    await page.evaluate("window.__tpl = document.querySelector('#grid .row').cloneNode(true)")
    # 2.0.69: 기본은 꽉 채우기(cover) — 여기서는 '전체 보이기'(contain) 쪽을 먼저 확인
    await page.evaluate(js("ig_explore.js") + "__mybIgExplore(true, false);")
    await page.wait_for_timeout(400)
    for i in (0, 1, 2, 4, 8):
        st = await page.evaluate(TILE_STATE + "('img%d')" % i)
        check("칸 %d: 정사각형 (높이 = 폭)" % i, abs(st["h"] - st["w"]) <= 1 and st["w"] > 100, st)
        check("칸 %d: 사진이 칸 안에 통째로 (contain, 안 잘림)" % i, st["inside"] and st["fit"] == "contain", st)
    check("오른쪽 위 아이콘은 칸 안 위쪽에 그대로", (await page.evaluate(TILE_STATE + "('img1')"))["icon"])
    pv = await page.evaluate("[getComputedStyle(document.querySelector('.pv')).display, document.querySelector('.pv').style.width]")
    check("칸 안 숨은 영상은 건드리지 않음 (회색 ▶가 썸네일을 덮던 것, 2.0.69)", pv == ["none", ""], pv)
    # 스크롤해서 더 불러온 칸 — 켜기 전에 떠 둔 원래 줄을 DOM API로 붙인다 (innerHTML 금지 CSP)
    await page.evaluate("""(() => { var row = window.__tpl.cloneNode(true);
      row.querySelectorAll('img').forEach((m, k) => { m.id = 'new' + k; });
      document.getElementById('grid').appendChild(row); })()""")
    await page.wait_for_timeout(400)
    st = await page.evaluate(TILE_STATE + "('new0')")
    check("나중에 붙은 칸도 1:1", abs(st["h"] - st["w"]) <= 1, st)
    # 폭이 바뀌면(폴드 펴기) 다시 정사각형
    await page.set_viewport_size({"width": 700, "height": 800})
    await page.wait_for_timeout(500)
    st = await page.evaluate(TILE_STATE + "('img0')")
    check("화면 폭이 바뀌면 새 폭으로 다시 1:1", abs(st["h"] - st["w"]) <= 1 and st["w"] > 200, st)
    # 끄면 원래대로
    await page.evaluate("__mybIgExplore(false)")
    await page.wait_for_timeout(200)
    st = await page.evaluate(TILE_STATE + "('img0')")
    check("끄면 원래 긴 칸 (cover)", st["h"] > st["w"] * 1.8 and st["fit"] == "cover", st)
    check("끄면 바꾼 표시도 지움", await page.evaluate("document.querySelectorAll('[data-myb-sq]').length") == 0)
    await page.evaluate(js("ig_explore.js") + "__mybIgExplore(true, false);")
    await page.wait_for_timeout(400)
    st = await page.evaluate(TILE_STATE + "('img0')")
    check("두 번 넣어도 하나 · 다시 켜면 1:1", abs(st["h"] - st["w"]) <= 1, st)
    # 2.0.69: 꽉 채우기(cover)로 바꾸면 그 자리에서 사진이 칸을 꽉 (1:1은 그대로)
    await page.evaluate("__mybIgExplore(true, true)")
    await page.wait_for_timeout(400)
    st = await page.evaluate(TILE_STATE + "('img0')")
    check("꽉 채우기(cover, 2.0.69 기본): 1:1 칸에 사진이 꽉", abs(st["h"] - st["w"]) <= 1 and st["fit"] == "cover", st)
    await ctx.close()

    log("돋보기가 아닌 주소(프로필)는 그대로")
    ctx, page = await new_page(browser, {"instagram.com": EXPLORE_PAGE})
    await page.goto("https://www.instagram.com/someone/")
    await page.evaluate(js("ig_explore.js") + "__mybIgExplore(true);")
    await page.wait_for_timeout(400)
    st = await page.evaluate(TILE_STATE + "('img0')")
    check("프로필 격자는 건드리지 않음", st["h"] > st["w"] * 1.8 and st["fit"] == "cover", st)
    await ctx.close()


# ------------------------------------------------------------------ 영상 전체 보이기 (ig_full.js, 2.0.66)

REEL_PAGE = ("<!doctype html><html><head><meta name=viewport content='width=device-width'>"
             "<style>.box{width:360px;height:200px;overflow:hidden}video{width:100%;height:100%;object-fit:cover}</style>"
             "</head><body style='margin:0'><div class=box><video id=v muted playsinline></video></div>"
             "<img id=g style='width:100px;height:100px;object-fit:cover' alt=''></body></html>")


async def test_ig_full(browser):
    """2.0.66 — 인스타 영상이 칸에 꽉 채워져 위아래가 잘리던 것: 켜면 contain(전체), 끄면 원래(cover). 사진은 그대로. CSP."""
    log("인스타 영상 전체 보이기 (2.0.66 · ig_full.js)")
    ctx, page = await new_page(browser, {"instagram.com": REEL_PAGE},
                               headers={"Content-Security-Policy": "require-trusted-types-for 'script'"})
    await page.goto("https://www.instagram.com/reels/ABC/")
    fit = "getComputedStyle(document.getElementById('v')).objectFit"
    check("처음엔 인스타 원래대로 꽉 채우기(cover)", await page.evaluate(fit) == "cover")
    await page.evaluate(js("ig_full.js") + "__mybIgFull(true);")
    check("켜면 영상 전체 보이기(contain)", await page.evaluate(fit) == "contain")
    check("사진(img)은 건드리지 않음", await page.evaluate("getComputedStyle(document.getElementById('g')).objectFit") == "cover")
    await page.evaluate(js("ig_full.js") + "__mybIgFull(true);")
    check("두 번 넣어도 style 하나", await page.evaluate("document.querySelectorAll('#__mybIgFull').length") == 1)
    await page.evaluate("__mybIgFull(false)")
    check("끄면 원래(cover)로", await page.evaluate(fit) == "cover"
          and await page.evaluate("document.querySelectorAll('#__mybIgFull').length") == 0)
    await ctx.close()

# 이 묶음의 테스트 (원래 순서)
TESTS = [test_video_zoom, test_video_zoom_csp, test_ig_fit_burst, test_ig_fit_no_loop, test_video_zoom_carousel, test_ig_next, test_ig_next_idle, test_ig_fit, test_ig_explore, test_ig_full]
