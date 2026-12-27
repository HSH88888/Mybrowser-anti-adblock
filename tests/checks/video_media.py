"""정적 검사 모듈: video_media (12개 검사)."""
import re
import shutil
import subprocess
from pathlib import Path

from checks._common import ROOT, JS_DIR, check, log, method_body, _vector_xml, _aapt2_icon_compile, js_guard_names


def check_yt_ad_reload():
    """1.0.89 → 1.0.5: 유튜브 영상 광고 자동 새로고침(yt_ad_reload.js 주입)을 꺼 둔다.

    사용자 요청(v1.0.5): "첫 영상이라 새로고침 없애줘. 그래야 광고 제거되는지 알 수 있을듯" → "응 꺼줘"
    — 페이지 새로고침 트릭 없이 순수 adblock-rust + YtAdBlock 서로게이트 + yt_ad_scrub.js 만으로
    어디까지 막히는지 보려는 것. `AdBlock.pageScript` 는 유튜브 호스트에 `yt_ad_scrub.js` 만 넣고
    `base` 를 그대로 돌려준다(yt_ad_reload.js·__mybYtAdReload·__mybYtAdLimit 주입 없음).
    - 자산 `yt_ad_reload.js` 와 `Js.YT_AD_RELOAD` 읽기는 그대로 둔다(나중에 다시 켤 때용).
    - `applyAdLimit()`·`tellBg()` 는 스크립트가 없어도 안전한 no-op 그대로(`window.__mybYtAd* && …`).
    - MainActivity는 건드리지 않는다 (기능 목록·알림 그대로)."""
    log("유튜브 광고 자동 새로고침 꺼짐 — 페이지 새로고침 없는 순수 차단 (1.0.5)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    ad = (jd / "AdBlock.java").read_text(encoding="utf-8")
    body = method_body(ad, "pageScript") or ""
    check("광고 차단이 꺼져 있으면 아무것도 안 넣음", 'if (!a.adblockOn) return "";' in body, body[:150])
    # 1.0.5: 유튜브 호스트에는 yt_ad_scrub.js 만 붙이고(base) 자동 새로고침(yt_ad_reload)은 넣지 않는다
    check("유튜브 호스트에 yt_ad_scrub.js만 넣고 base를 그대로 돌려준다 (YT_AD_RELOAD 주입 없음)",
          "String base = Js.AD_HIDE + cosmetic;" in body
          and "if (YtAdBlock.isYoutubePage(url)) base += Js.YT_AD_SCRUB;" in body
          and body.rstrip().endswith("return base;")
          and "Js.YT_AD_RELOAD" not in body and "__mybYtAdReload" not in body
          and "__mybYtAdLimit" not in body and "ytVideoPage(url)" not in body, body[-300:])
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    check("2.0.80 — 횟수 제한 설정(YT_AD_LIMIT 기본 꺼짐)과 applyAdLimit은 남기되 스크립트가 없으면 no-op",
          'static final String YT_AD_LIMIT = "ytAdLimit";' in prefs
          and "return p.getBoolean(YT_AD_LIMIT, false);" in prefs
          and "void applyAdLimit()" in ad
          and 'window.__mybYtAdLimit&&__mybYtAdLimit(' in ad)
    check("tellBg도 스크립트가 없으면 no-op (window.__mybYtAdBg&&)",
          'window.__mybYtAdBg&&__mybYtAdBg(' in ad)
    check("yt_ad_reload.js 자산과 Js.YT_AD_RELOAD 읽기는 남겨 둔다 (주입만 끔)",
          (ROOT / "app/src/main/assets/js/yt_ad_reload.js").exists()
          and 'read(c, "yt_ad_reload.js")' in (jd / "Js.java").read_text(encoding="utf-8"))
    # 1.0.116: 주소 판단은 순수 자바 AdBlock.Pure.ytVideoPage 한 곳 (AdBlock.ytVideoPage는 그곳에 넘김)
    check("영상 페이지 판단은 순수 자바(AdBlock.Pure.ytVideoPage)로 위임 — 음소거 해제가 씀",
          "return Pure.ytVideoPage(url);" in (method_body(ad, "ytVideoPage") or ""))
    check("첫 영상 1회 새로고침 자리(Pure.ytWatchPage)는 제거됨", "ytWatchPage" not in ad)
    yt = method_body(ad[ad.index("static final class Pure"):], "ytVideoPage") or ""
    check("유튜브 호스트(youtube.com·그 하위)만 — youtu.be·다른 사이트 제외",
          'h.equals("youtube.com") || h.endsWith(".youtube.com")' in yt)
    check("/watch?v=·/shorts/ 영상 주소만",
          'path.equals("/watch")' in yt and 'hasParam(q < 0 ? "" : pq.substring(q + 1), "v")' in yt
          and 'startsWith("/shorts/")' in yt)
    js = (ROOT / "app/src/main/assets/js/yt_ad_reload.js").read_text(encoding="utf-8")
    check("페이지 안에서도 유튜브 호스트를 확인", r"/(^|\.)youtube\.com$/.test(location.hostname)" in js)
    check("영상 ID별로 sessionStorage에 {count, lastAt}",
          "sessionStorage" in js and "count" in js and "lastAt" in js and "videoId()" in js)
    check("같은 영상 횟수는 세고(MAX = 5), 제한을 켰을 때만 MAX에서 그만", "MAX = 5" in js and ">= MAX" in js)
    check("4초 쿨다운 (lastAt)", "COOLDOWN = 4000" in js and "lastAt" in js)
    check("광고 표시(#movie_player.ad-showing·.ad-interrupting·.ytp-ad-player-overlay)만 감지",
          "ad-showing" in js and "ad-interrupting" in js and "ytp-ad-player-overlay" in js)
    check("1초 넘게 이어질 때만 인정 (일반 재생 오작동 방지)", "CONFIRM = 1000" in js)
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    check("MainActivity는 건드리지 않음 (새 기능 도우미·알림 없음)", "YtAdReload" not in main and "yt_ad_reload" not in main)


def check_av_sync_1091():
    """1.0.91: 🎧 싱크 조절을 -500ms ~ +500ms 1ms 단위 양방향으로
    - `AvSync.Pure`: MIN -500 · MAX 500 · STEP 1 · 블루투스 기본 DEFAULT_BT(-300), 10ms 반올림 없음
    - 조절 창은 시스템 AlertDialog가 아니라 `SheetUi.cardDialog` 둥근 카드(폭 화면폭-32dp·최대 360dp)
      + 슬라이더 max 1000·progress = ms+500 + [-10][-1][0][+1][+10] 칩 + [닫기][저장]
    - 앱은 **음수도 페이지로 보낸다** (ms != 0) — 1.0.90까지의 'ms > 0' 조건이 음수를 막았다
    - 페이지(av_sync.js): ms>0 소리 DelayNode / ms<0 영상 프레임(rVFC + createImageBitmap 링 버퍼 + 캔버스) / ms==0 전부 정리"""
    log("🎧 싱크 조절 -500~+500ms 양방향 (1.0.91)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    av = (jd / "AvSync.java").read_text(encoding="utf-8")
    pure = av[av.index("static final class Pure"):]
    check("범위 -800 ~ +500 · 1ms 단위 (2.0.76 왼쪽만 -800)",
          "static final int MIN = -800, MAX = 500, STEP = 1;" in pure)
    check("10ms 반올림 제거 (clamp가 1ms 그대로)",
          "Math.round(ms / (float) STEP)" not in pure and "if (ms < MIN) return MIN;" in pure)
    check("블루투스 기본값 -300 (DEFAULT_BT)",
          "static final int DEFAULT_BT = -300;" in pure
          and "return isBtKey(key) ? DEFAULT_BT : 0;" in pure)
    check("저장한 값(0 포함)이 기본값보다 우선 (containsKey 기준)",
          "Integer v = m == null ? null : m.get(key);" in pure and "if (v != null) return clamp(v);" in pure)
    check("음수 저장·복원 (withValue가 LastBt에도 음수)",
          "r.put(LAST_BT, clamp(ms));" in pure)
    check("방향 안내 문구 세 가지 (2.0.81 부호 없이 앞서게/뒤로)",
          '"영상보다 음성을 " + Math.abs(ms) + "ms 앞서게"' in pure
          and '"영상과 음성 그대로 (0ms)"' in pure
          and '"영상보다 음성을 " + ms + "ms 뒤로"' in pure)
    check("방향 안내 문구에 부호(+/-)를 다시 넣지 않음",
          '"소리 앞당기기: "' not in pure and '"소리 늦추기: +"' not in pure
          and '"ms (영상을 늦춤)"' not in pure)
    check("슬라이더 양쪽 끝 라벨 (음성 앞서게 / 음성 뒤로)",
          '"◀ 음성 앞서게"' in av and '"음성 뒤로 ▶"' in av)

    check("조절 창은 시스템 AlertDialog가 아님",
          "AlertDialog" not in av and "import android.app.AlertDialog;" not in av)
    check("조절 창은 SheetUi.cardDialog 둥근 카드 (최대 360dp)",
          "SheetUi.cardDialog(a, card, CARD_MAX_DP)" in av and "CARD_MAX_DP = 360f" in av)
    check("카드는 화면폭-32dp 규칙을 그대로 씀 (창 폭을 직접 잡지 않음)",
          "getWindow()" not in av and ".setLayout(" not in av)
    check("슬라이더 max = MAX−MIN (2.0.76: 1300) · progress = ms − MIN",
          "bar.setMax(Pure.MAX - Pure.MIN);" in av and "bar.setProgress(start - Pure.MIN);" in av
          and "editing = Pure.MIN + p;" in av)
    for c in ('"-10", "-1", "0", "+1", "+10"', '"저장"', '"닫기"'):
        check("칩·버튼 '" + c + "'", c in av)
    check("음수도 페이지로 보냄 (ms != 0) — 공유 소리 통로를 먼저 (2.0.75)",
          "ms != 0 ? Js.AUDIO_HUB + Js.AV_SYNC" in av and '"__mybAvSync(" + ms + ");"' in av)
    check("폴드를 펴고 접으면 카드 폭을 다시", "SheetUi.relayout(dlg, a, CARD_MAX_DP)" in av)

    js = (ROOT / "app/src/main/assets/js/av_sync.js").read_text(encoding="utf-8")
    check("페이지: -500 ~ +500로 자름", "var LIMIT = 500;" in js)
    check("페이지: 음수 = 영상 프레임 늦추기 (requestVideoFrameCallback)",
          "requestVideoFrameCallback" in js and "createImageBitmap(v)" in js)
    check("페이지: 링 버퍼 프레임은 반드시 close()", js.count(".bmp.close()") + js.count("bmp.close()") >= 3)
    check("페이지: 캔버스는 터치를 막지 않고 영상 위에 (pointer-events:none)",
          "pointer-events:none" in js and "data-myb-avcanvas" in js and "objectFit" in js)
    check("페이지: 프레임이 쌓이기 전엔 캔버스를 보이지 않음 (까만 화면 방지)",
          "if (!pick) return;" in js)
    check("페이지: 미지원·보안 오류는 skipped에 남기고 원본 영상 유지",
          "skipped['영상 늦추기 미지원" in js and "skipped['영상 늦추기 실패: " in js)
    check("페이지: 일시정지·종료·ms>=0·DOM 이탈에서 정리",
          "['pause', 'ended', 'emptied']" in js and "stopVideo(vids[j])" in js and "isConnected" in js)
    check("페이지: 사용자 터치에서 AudioContext resume + scan",
          "['touchend', 'click', 'pointerdown']" in js and "passive: true" in js)
    check("웹 테스트가 영상 늦추기·미지원을 확인함",
          "test_av_sync_neg" in (ROOT / "tests/web/test_video.py").read_text(encoding="utf-8"))
    check("AvSyncCheck가 음수·1ms·기본값을 확인함",
          "DEFAULT_BT" in (ROOT / "tests/AvSyncCheck.java").read_text(encoding="utf-8"))

    # 1.0.92: 켜기/끄기 (기본 꺼짐 — 끄면 페이지에 아무것도 안 넣음)
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    check("Prefs.AV_SYNC_ON 이름 그대로 (저장된 설정을 잃지 않게, 기본값은 Pure.ON_BY_DEFAULT 한 곳)",
          'static final String AV_SYNC_ON = "avSyncOn";' in prefs
          and "static boolean avSyncOn(" not in prefs)   # 1.0.97: 한 곳(AvSync)만 쓰던 읽기 함수를 없앴다
    check("싱크 보정 기본값은 꺼짐 (Pure.ON_BY_DEFAULT = false)",
          "static final boolean ON_BY_DEFAULT = false;" in pure
          and "return on ? clamp(ms) : 0;" in pure)
    check("꺼져 있으면 current()가 0 (pageScript·push가 아무것도 안 넣음)",
          "return Pure.applied(enabled(), stored());" in av
          and "return a.prefs.getBoolean(Prefs.AV_SYNC_ON, Pure.ON_BY_DEFAULT);" in av)
    check("카드 상단에 싱크 보정 사용 스위치",
          '"싱크 보정 사용"' in av and "SheetUi.toggle(a, on[0])" in av)
    check("스위치는 즉시 저장 + 즉시 적용 (켜면 값, 끄면 0)",
          "putBoolean(Prefs.AV_SYNC_ON, on[0])" in av and "push(on[0] ? stored() : 0);" in av)
    check("꺼져 있으면 슬라이더·칩 미리보기도 안 넣음",
          "push(on[0] ? editing : 0);" in av and "bar.setEnabled(v);" in av)
    check("메뉴 제목은 꺼짐/켜짐을 구분 (Pure.menuTitle)",
          '"🎧 싱크 조절 (꺼짐)"' in pure and "Pure.menuTitle(enabled(), outLabel()," in av)
    check("AvSyncCheck가 ON/OFF 기본 꺼짐을 확인함",
          "ON_BY_DEFAULT" in (ROOT / "tests/AvSyncCheck.java").read_text(encoding="utf-8"))

def check_fullscreen_bar_and_swipe_1096():
    """1.0.96 → 1.0.98: ⛶ 전체 페이지의 상·하단 막대(스크롤로 내리고 올림) + 좌·우 가장자리 스와이프(뒤로/앞으로)
    - 기능 하나 = 파일 하나: `FullscreenBar`·`EdgeSwipe` (Feature) + MainActivity 필드·목록 한 줄씩
    - ⛶ 막대(1.0.98에서 상단 주소창까지): 상단 주소창(Gravity.TOP)과 하단 7칸(Gravity.BOTTOM)을 mainView → rootView
      (화면 위 층)로 옮겨 translationY 180ms로 **함께** 내리고 올린다. 상단은 −높이(위로), 하단은 +높이(아래로).
      ⛶ 전체 페이지일 때만(진짜 전체화면 영상·영상 확대·일반 화면은 그대로), 나가면 둘 다 원래 자리·translationY 0으로 복원.
      주소창이 내려와 있는 동안 제어창(비율·회전·나가기 ✕)은 그 높이만큼 아래로 내려 겹치지 않는다.
    - 가장자리 스와이프: 감지 폭 72dp(1.0.98 — 시스템 제스처 영역 약 24dp 안쪽까지). 웹뷰 자신의 dispatchTouchEvent 훅
      (부모 onIntercept는 웹뷰의 disallow-intercept에 막힘). DOWN은 웹뷰에 그대로, 스와이프 판정 뒤에만 가져가고 그때 웹뷰에 ACTION_CANCEL."""
    log("⛶ 상·하단 막대 · 가장자리 스와이프 (1.0.98)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    ma = (jd / "MainActivity.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    es = (jd / "EdgeSwipe.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")

    # ---- ⛶ 하단 툴바
    check("FullscreenBar는 Feature 구현 (파일 하나가 기능 하나)",
          "final class FullscreenBar implements Feature {" in fb)
    check("내리고 올리는 시간 180ms", "static final int ANIM_MS = 180;" in fb)
    check("위로 24dp = 올림 · 아래로 12dp = 내림 (작은 움직임은 그대로)",
          "static final int SHOW_UP_DP = 24;" in fb and "static final int HIDE_DOWN_DP = 12;" in fb)
    check("나타내기는 페이지를 위로 스크롤하는 제스처(손가락은 아래로)에만 — 탭·클릭으로는 안 나온다 (1.0.100)",
          "static boolean showOnGesture(boolean touching, float draggedDownPx, int downPx) {" in fb
          and "return touching && draggedDownPx >= Math.max(1, downPx);" in fb
          and "static boolean hideOnScroll(int dy, int downPx) {" in fb
          and "return dy >= Math.max(1, downPx);" in fb)
    check("웹 화면 터치를 함께 봄 (내려놓은 자리에서 아래로 끈 거리 = 페이지를 위로 스크롤)",
          "void onWebTouch(MotionEvent e) {" in fb and "MotionEvent.ACTION_DOWN" in fb
          and "onDrag(e.getX(), y);" in fb
          and "Pure.showOnGesture(touching, y - downY, a.dp(Pure.SHOW_UP_DP))" in fb)
    check("웹 화면 손가락은 웹뷰 dispatchTouchEvent가 넘김 (1.0.122 — OnTouchListener는 영상 SurfaceView에 막혔다)",
          "a.fullscreenBar.onWebTouch(ev);" in bw and "a.web.setOnTouchListener((v, e) -> {" not in fb)
    check("⛶ 전체 페이지일 때만 (진짜 전체화면 영상·영상 확대 제외) — 판단은 Pure.active 한 곳",
          "static boolean active(boolean immersive, boolean customView, boolean lifted) {" in fb
          and "return immersive && !customView && !lifted;" in fb)
    # 2.0.25: 숨김 거리는 상단(상태바 띠 밑으로) · 하단(막대 높이만큼) 두 함수 한 곳
    check("숨김 거리 = 상단 topHiddenY(상태바만큼 덜) · 하단 bottomHiddenY(막대 높이)",
          "static int topHiddenY(int barHeightPx, int sysTopPx) {" in fb
          and "return -Math.max(1, Math.max(0, barHeightPx) - Math.max(0, sysTopPx));" in fb
          and "static int bottomHiddenY(int barHeightPx) {" in fb
          and "return Math.max(1, barHeightPx);" in fb
          and "private int barHeight(View bar, int fallbackDp) {" in fb)
    check("스크롤은 웹뷰 OnScrollChangeListener (새 페이지·onResume에서 한 번만 붙임)",
          "a.web.setOnScrollChangeListener((v, x, y, oldX, oldY) -> onScroll(y - oldY));" in fb
          and "private void attach() {" in fb and "listenerOn" in fb)
    check("상단 주소창·하단 7칸을 mainView → rootView(화면 위 층)로 옮김 (페이지 높이 안 줄어듦)",
          "a.mainView.removeView(bottom);" in fb and "a.mainView.removeView(top);" in fb
          and "a.rootView.addView(top," in fb and "a.rootView.addView(bottom," in fb
          and "Gravity.TOP)" in fb and "Gravity.BOTTOM)" in fb)
    check("상단은 상태바 띠 밑으로(음수) · 하단은 아래로(양수) 숨김 — 진행도로 잇는다",
          "topHiddenPx = Pure.topHiddenY(topH, sysTop);" in fb
          and "bottomHiddenPx = Pure.bottomHiddenY(bottomH);" in fb
          and "int tyTop = Pure.slideY(q, topHiddenPx);" in fb
          and "int tyBottom = Pure.slideY(q, bottomHiddenPx);" in fb)
    check("떠 있는 동안만 그림자", "top.setElevation(a.dp(8));" in fb and "bottom.setElevation(a.dp(8));" in fb
          and "bar.setElevation(0);" in fb)
    check("올림·내림은 translationY만 (레이아웃·웹뷰 크기 불변 · 두 막대 함께)",
          "a.topBar.setTranslationY(tyTop);" in fb and "a.bottomBar.setTranslationY(tyBottom);" in fb
          and "a.web.setTranslationY" not in fb and "setNormalMargins" not in fb)
    check("숨김이 끝나면 INVISIBLE (터치가 새지 않게)",
          "a.topBar.setVisibility(vis ? View.VISIBLE : View.INVISIBLE);" in fb
          and "a.bottomBar.setVisibility(vis ? View.VISIBLE : View.INVISIBLE);" in fb)
    check("막대를 원래 자리로 돌릴 때 translationY 0·LayoutParams·자식 번호까지 복원",
          "bar.setTranslationY(0);" in fb and "restore(a.bottomBar, savedIndex, savedLp, true);" in fb
          and "restore(a.topBar, topIndex, topLp, true);" in fb
          and "a.mainView.addView(bar, index, lp);" in fb
          and "savedLp = bottom.getLayoutParams();" in fb and "topLp = top.getLayoutParams();" in fb)
    check("주소창이 내려와 있는 동안 제어창을 그 높이만큼 내려 겹치지 않게 (겹침 0)",
          "a.video.setBarShownInFullscreen(Math.round(-topHiddenPx * (1000 - q) / 1000f));" in fb
          and "void setBarShownInFullscreen(int px) {" in vc
          and "int want = a.dp(CONTROLS_TOP_DP) + barShownPx;" in vc)
    check("VideoControls는 FullscreenBar를 직접 부르지 않음 (a.onVideoUiChanged 알림만)",
          "fullscreenBar" not in vc and "onVideoUiChanged()" in vc)
    check("⛶에 진입하면 둘 다 숨은 채로 시작 (1.0.99 — 진입 직후 올라와 보이지 않는다)",
          "shown = want != Pure.MODE_IMMERSIVE;" in fb and "p = shown ? 0f : 1f;" in fb
          and "a.ui.post(" not in fb)

    # ---- 가장자리 스와이프
    check("EdgeSwipe는 Feature 구현 (파일 하나가 기능 하나)",
          "final class EdgeSwipe implements Feature {" in es)
    check("가장자리 72dp(1.0.98) · 임계 72dp · slop 12dp · 비율 1.5배",
          "static final int EDGE_DP = 72;" in es and "static final int TRIGGER_DP = 72;" in es
          and "static final int SLOP_DP = 12;" in es and "static final float RATIO = 1.5f;" in es)
    check("가로가 세로보다 1.5배 넘게 + 그 가장자리 방향일 때만",
          "if (ax <= ay * RATIO) return false;" in es
          and "return dir == BACK ? dx > 0 : dx < 0;" in es)
    check("왼쪽=뒤로(BACK) · 오른쪽=앞으로(FORWARD), 판단은 Pure",
          "static int edgeAt(float x, float width, int edgePx) {" in es
          and "static boolean commits(int dir, float dx, int triggerPx) {" in es)
    check("홈·뒤로/앞으로 갈 페이지가 없으면 시작 안 함",
          "MainActivity.isHome(a.currentUrl)" in es and "!a.web.canGoBack()" in es
          and "!a.web.canGoForward()" in es)
    check("웹뷰 자신의 dispatchTouchEvent 훅 (부모 intercept 아님)",
          "int swipe = a.edgeSwipe.onTouch(ev);" in bw and "swipe != EdgeSwipe.PASS" in bw
          and "boolean onInterceptTouchEvent(MotionEvent" not in es)
    check("가져갈 때 웹뷰에 ACTION_CANCEL 을 보냄", "cancel.setAction(MotionEvent.ACTION_CANCEL);" in bw)
    check("DOWN은 늘 웹뷰에 (가장자리 탭이 살아 있게)", "start(ev);\n                return PASS;" in es)
    check("두 손가락이면 가로채지 않음", "ev.getPointerCount() > 1" in es)
    check("뱃지 ← / → · 임계를 넘기면 강조색 + 햅틱",
          'return dir == BACK ? "←" : dir == FORWARD ? "→" : "";' in es
          and "performHapticFeedback" in es and "HapticFeedbackConstants.CLOCK_TICK" in es)
    check("뱃지는 루트 위에 얹고 터치를 가로채지 않음",
          "a.rootView.addView(badge, new FrameLayout.LayoutParams(s, s));" in es
          and "badge.setClickable(false);" in es)

    # ---- 연결·테스트·문서
    check("MainActivity에는 필드·features 한 줄씩만",
          "    final EdgeSwipe edgeSwipe = new EdgeSwipe(this);" in ma
          and "    final FullscreenBar fullscreenBar = new FullscreenBar(this);" in ma
          and "    final WebDarkMode webDark = new WebDarkMode(this);" in ma
          and "edgeSwipe, fullscreenBar, webDark, tapHighlight" in ma)   # 2.0.47: 뒤에 crashLog
    check("순수 로직 확인 (EdgeSwipeCheck·FullscreenBarCheck)",
          "EdgeSwipe.Pure" in (ROOT / "tests/EdgeSwipeCheck.java").read_text(encoding="utf-8")
          and "FullscreenBar.Pure" in (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8"))
    check("기능 문서 두 개 + CLAUDE.md 링크",
          (ROOT / "docs/features/edge-swipe.md").exists()
          and (ROOT / "docs/features/fullscreen-bar.md").exists()
          and "docs/features/edge-swipe.md" in (ROOT / "CLAUDE.md").read_text(encoding="utf-8")
          and "docs/features/fullscreen-bar.md" in (ROOT / "CLAUDE.md").read_text(encoding="utf-8"))

def check_fullscreen_1099():
    """1.0.99 (폴드8 실기기 피드백 2건)
    ① 전체 페이지 중에도 상단 오른쪽 ⛶가 늘 보이고, **누르면 나간다**
       - 예전에는 `updateFab`이 `!videoUiActive()`로 전체 페이지 동안 버튼을 GONE으로 만들었다 → 나갈 곳이 뒤로 가기·나가기 ✕뿐
       - `toggleVideoMode`(들어가기/나가기) · `전체화면 해제` 설명 · 전체 페이지 동안 강조색
       - 좁은 폭(폴드 전면 커버 344dp)에서도 잘리지 않게 `urlBar.setMinWidth(0)` + `TopBarFit`(dp 한 곳)
    ② 전체 페이지에서는 탭으로 바가 안 나오고, **페이지를 위로 스크롤할 때(손가락을 아래로)** 만 나온다
       - FullscreenBar는 손가락이 닿은 제스처에서 `y - downY`(손가락이 아래로) 24dp 넘게일 때만 `applyShown(true)`
         (1.0.99는 부호가 반대여서 페이지를 아래로 내릴 때 나왔다 — 1.0.100에서 고침)
       - ※ 제어창(fsControls)은 1.0.117에서 사용자 요청으로 바뀌었다 — 페이지 탭이 아니라 **영상 화면의 위쪽 100dp**를
         눌렀을 때만 뜬다(`check_video_controls_1117`). 막대(topBar·bottomBar)는 지금도 손가락 제스처만이다.
    """
    log("⛶ 버튼 복원·스크롤 올릴 때만 (1.0.99)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    fit = (jd / "TopBarFit.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    # ---- ① ⛶ 버튼이 전체 페이지 중에도 보이고, 누르면 나간다
    fab = method_body(vc, "updateFab") or ""
    check("⛶ 버튼은 전체 페이지 중에도 보임 (videoUiActive로 숨기지 않음)",
          "a.fsFab.setVisibility(!a.urlBar.hasFocus() ? View.VISIBLE : View.GONE);" in fab
          and "!videoUiActive()" not in fab, fab[:200])
    check("⛶ 버튼 설명·색이 상태를 따름 ('전체화면 해제' · 강조색)",
          '"전체화면 해제"' in fab and '"전체화면으로 보기"' in fab
          and "a.fsFab.setColorFilter(immersive ? a.accent()" in fab)
    check("⛶ 버튼은 누르면 들어가기/나가기를 오감 (toggleVideoMode)",
          "v -> a.video.toggleVideoMode()" in bars
          and "void toggleVideoMode() {" in vc and "if (immersive) exitVideoMode();" in vc
          and "else enterVideoMode();" in vc)
    check("테마를 바꿔도 ⛶ 색은 updateFab 한 곳에서 칠함 (따로 칠하지 않음)",
          "a.video.updateFab();" in (jd / "ThemeHelper.java").read_text(encoding="utf-8")
          and "a.fsFab.setColorFilter(variant)" not in (jd / "ThemeHelper.java").read_text(encoding="utf-8"))

    # ---- ①-2 좁은 폭에서도 오른쪽 ⛶가 잘리지 않게
    check("주소창은 모자라면 0까지 줄어든다 (minWidth 0 + weight 1)",
          "a.urlBar.setMinWidth(0);" in bars
          and "new LinearLayout.LayoutParams(0, a.dp(44), 1f)" in bars)
    check("상단 줄 폭 상수는 TopBarFit 한 곳 (Bars가 그 값을 씀 · 2.0.25: 방패 칸 없음)",
          "static final int STAR_DP = 34, RELOAD_DP = 34, AUTO_DP = 34, FS_DP = 34, GO_DP = 34;" in fit
          and all(x in bars for x in ("a.dp(TopBarFit.STAR_DP)",
                                      "a.dp(TopBarFit.RELOAD_DP)", "a.dp(TopBarFit.GO_DP)",
                                      "a.dp(TopBarFit.AUTO_DP)", "a.dp(TopBarFit.FS_DP)"))
          and "SHIELD_DP" not in fit and "SHIELD_DP" not in bars)
    check("폴드 전면 커버 344dp에서 아이콘이 모두 들어감 — ⛶가 잘리지 않음 (TopBarFit.fits)",
          "static boolean fits(int screenDp, boolean shortsChip) {" in fit
          and "static boolean comfortable(int screenDp, boolean shortsChip) {" in fit
          and "NARROW_SCREEN_DP = 344" in fit)
    check("순수 확인 TopBarFitCheck가 폭 계산을 확인함",
          (ROOT / "tests/TopBarFitCheck.java").exists()
          and "TopBarFit.fits" in (ROOT / "tests/TopBarFitCheck.java").read_text(encoding="utf-8"))

    # ---- ② 전체 페이지에서는 탭으로 아무것도 안 띄운다
    touch = method_body(vc, "touchShowsControls") or ""
    check("제어창 터치는 판단 한 곳 (1.0.117 — 위쪽 띠 전용, 1.0.122에서 150dp·1.0.123에서 가로 가운데 40% · 1.0.99의 fullPage면 false를 대신함)",
          "Pure.touchShowsControls(videoUiActive(), customView != null || lifted || a.mediaPlaying," in touch
          and "a.dp(Pure.TOUCH_TOP_DP)" in touch and "if (fullPage()) return false;" not in touch, touch[:200])
    check("fullPage 판단이 한 곳 (진짜 전체화면·영상 확대 제외 — Pure.active와 같은 규칙)",
          "boolean fullPage() {" in vc
          and "return immersive && customView == null && !lifted;" in vc)
    check("탭 처리는 새 이름 그대로 (BrowserBars가 touchShowsControls로 물음)",
          "a.video.touchShowsControls(ev.getX(), ev.getY(), getWidth())" in bars)

    # ---- ②-2 페이지를 위로 스크롤할 때만 나온다 (FullscreenBar)
    on = method_body(fb, "onDrag") or ""
    check("나타내기는 손가락 제스처에서만 — y - downY(아래로) 24dp (onDrag → showOnGesture)",
          "Pure.showOnGesture(touching, y - downY, a.dp(Pure.SHOW_UP_DP))" in on
          and "downY - y" not in on
          and "if (!floating) return;" in on)
    scroll = method_body(fb, "onScroll") or ""
    check("⛶ 스크롤은 내리기만 (아래로 12dp, 관성 스크롤 포함 — 올리기는 손가락만)",
          "if (!floating || dy == 0) return;" in scroll
          and "if (!shown) return;" in scroll
          and "Pure.hideOnScroll(dy, a.dp(Pure.HIDE_DOWN_DP))" in scroll)
    check("진입·나가기에서 손가락 상태를 비움",
          fb.count("touching = false;") >= 3 and fb.count("downY = 0f;") >= 2)

    # ---- 문서·안내
    check("기능 문서가 1.0.99 규칙을 적음 (진입 숨김·페이지를 위로 스크롤할 때만·⛶로 나가기)",
          "1.0.99" in docs and "페이지를 위로" in docs and "손가락을 아래로" in docs and "⛶" in docs
          and ("탭" in docs or "클릭" in docs))
    check("README의 전체 페이지 설명이 탭⇒스크롤로 바뀜",
          "위로 스크롤" in readme and "탭해서는 나오지 않고" in readme)

def check_fullscreen_direction_1100():
    """1.0.100: ⛶ 막대 제스처 방향 부호 수정 (폴드8 실기기 피드백)
    - 1.0.99까지 `onDrag`가 `downY - y`(손가락을 위로)를 넘겨 **페이지를 아래로 내릴 때 막대가 나오고,
      페이지를 위로 스크롤해도 나오지 않았다** — 1.0.100에서 `y - downY`(손가락을 아래로 = 페이지를 위로 알림)로 바로잡음.
    - 방향이 또 뒤집히지 않도록: 나타내기는 `y - downY`(> 0 = 페이지 위로), 숨기기는 `dy = y - oldY`(> 0 = 페이지 아래로).
    - FullscreenBarCheck가 "아래로 24dp = 나타남 / 위로 끈 것(−40) = 안 나타남"을 둘 다 확인한다."""
    log("⛶ 막대 제스처 방향 부호 (1.0.100 — 페이지를 위로 스크롤할 때만)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    chk = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")

    on = method_body(fb, "onDrag") or ""
    check("나타내기 부호 = y - downY (손가락 아래로 = 페이지를 위로 스크롤)",
          "Pure.showOnGesture(touching, y - downY, a.dp(Pure.SHOW_UP_DP))" in on
          and "downY - y" not in fb)
    check("파라미터 이름이 방향을 그대로 말함 (draggedDownPx·downPx)",
          "static boolean showOnGesture(boolean touching, float draggedDownPx, int downPx) {" in fb)
    check("숨기기는 스크롤 dy 그대로 (페이지를 아래로 = y - oldY > 0)",
          "a.web.setOnScrollChangeListener((v, x, y, oldX, oldY) -> onScroll(y - oldY));" in fb
          and "Pure.hideOnScroll(dy, a.dp(Pure.HIDE_DOWN_DP))" in fb)
    check("순수 테스트가 양쪽 방향을 확인 (아래로 24 = 나타남 · 위로 −40 = 안 나타남)",
          "showOnGesture(true, 24f" in chk and "showOnGesture(true, -40f" in chk)
    check("기능 문서가 손가락 방향과 페이지 스크롤 방향이 반대임을 적음",
          "손가락을 아래로" in docs and "페이지를 위로" in docs and "y - downY" in docs)

def check_yt_unmute_1105():
    """1.0.105: 유튜브 새로고침(↻·광고 자동 새로고침) 뒤 영상이 음소거(`🔇 탭하여 음소거 해제`)로 시작하는 것을 풀어 준다.
    - 앱은 **유튜브 영상·쇼츠 페이지에만** 넣는다 — 영상 페이지 판단은 광고 자동 새로고침과 같은 한 곳
      (`AdBlock.ytVideoPage`)을 쓰고, 페이지 안에서도 호스트·주소를 다시 확인한다(다른 사이트 무영향).
    - 첫 6초(광고·가려진 시간 제외) 동안만: `muted=false`·`volume` 0이면 1·음소거 해제 버튼 클릭.
    - **사용자가 직접 소리 버튼을 누르면 그 뒤로는 안 건드린다** (isTrusted로 우리 클릭과 구분).
    - MainActivity는 건드리지 않는다 (YouTubeTools의 pageScript·onUrlChanged로만 연결).
    """
    log("유튜브 새로고침 뒤 자동 음소거 해제 (1.0.105)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    yt = (jd / "YouTubeTools.java").read_text(encoding="utf-8")
    js_src = (ROOT / "app/src/main/assets/js/yt_unmute.js").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")

    page_script = method_body(yt, "pageScript") or ""
    check("영상·쇼츠 페이지에만 넣음 (AdBlock.ytVideoPage 한 곳의 규칙)",
          "AdBlock.ytVideoPage(url)" in page_script and "Js.YT_UNMUTE" in page_script
          and "__mybYtUnmute(true)" in page_script, page_script[:160])
    url_changed = method_body(yt, "onUrlChanged") or ""
    check("유튜브 SPA(주소만 바뀜)로 영상 페이지에 들어와도 켬 — 이미 켜져 있으면 안 겹침",
          "AdBlock.ytVideoPage(url)" in url_changed and "if(!window.__mybYtUnmute)" in url_changed, url_changed[:160])
    check("Js.java가 yt_unmute.js를 읽음", 'read(c, "yt_unmute.js")' in js_java and "YT_UNMUTE" in js_java)
    check("MainActivity는 건드리지 않음 (새 기능 도우미·알림 없음)",
          "Unmute" not in main and "unmute" not in main and "yt_unmute" not in main)

    check("페이지 안에서도 유튜브 호스트를 확인 (다른 사이트 무영향)",
          r"/(^|\.)youtube\.com$/.test(location.hostname)" in js_src)
    check("유튜브 영상·쇼츠 주소만 (/watch?v=·/shorts/)",
          "p === '/watch'" in js_src and "v=[\\w-]{6,20}" in js_src
          and "p.indexOf('/shorts/') !== 0" in js_src)
    check("첫 6초만 개입 (WINDOW_MS = 6000 · 광고·가려진 시간은 안 셈)",
          "WINDOW_MS = 6000" in js_src and "document.hidden" in js_src and "adShowing()" in js_src)
    check("음소거를 푸는 세 가지: muted=false · volume 0이면 1 · 음소거 해제 버튼 클릭",
          "v.muted = false" in js_src and "v.volume = 1" in js_src and "b.click()" in js_src)
    check("음소거 해제 버튼을 .ytp-unmute·aria-label(음소거 해제/unmute)·글자로 찾음",
          ".ytp-unmute" in js_src and "음소거\\s*해제" in js_src and "unmute" in js_src
          and "탭하여" in js_src)
    check("사용자가 직접 누른 소리 버튼은 e.isTrusted로 구분해 그 뒤로 안 건드림",
          "e.isTrusted" in js_src and "userTakeover" in js_src and "ytp-mute-button" in js_src)
    check("클릭·시도를 반복하지 않음 (MAX_FIX = 10 · CLICK_GAP)",
          "MAX_FIX = 10" in js_src and "CLICK_GAP = 400" in js_src)
    check("두 번 넣어도 하나만 돎", "if (window.__mybYtUnmute) return;" in js_src)

def check_fullscreen_autohide_1112():
    """1.0.112 (사용자 제보): ⛶ 전체 페이지의 상·하단 막대를 **3초 뒤 스스로 숨김**.
    - 스크롤로만 내리고 올리던 때는 **스크롤할 수 없는 짧은 페이지**에서 아래로 12dp 스크롤할 일이 없어
      바가 영영 나와 있었다. `FullscreenBar`에 `AUTO_HIDE_MS = 3000` 타이머를 붙여 `shown`이면 `applyShown(false)`.
    - 막대(와 그 안의 버튼)를 만지거나 페이지를 다시 만지면(`onWebTouch` DOWN)·위로 다시 스크롤하면(`onDrag`)
      3초를 다시 센다(`resetAutoHide`).
    - **주소창 입력(`a.urlBar.isFocused()`)·더보기 메뉴(`a.menu.isOpen()`)·AI·번역 창(`a.translator.panelOpen()`)** 동안은
      숨기지 않고 `BUSY_POLL_MS`(500ms)마다 다시 본다(`Pure.holdOpen`·`Pure.autoHideDue`) — 창이 닫히면 바로 내린다.
    - 판단은 `Pure`(안드로이드 없이 `tests/FullscreenBarCheck`가 확인), MainActivity는 0줄.
    """
    log("⛶ 상·하단 막대 3초 자동 숨김 (1.0.112)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    check("자동 숨김 2초(2.0.26에서 3초 → 2초) · 다시 보는 간격 500ms (Pure 한 곳)",
          "static final int AUTO_HIDE_MS = 2000;" in fb and "static final int BUSY_POLL_MS = 500;" in fb)
    check("내려도 되는지 = 보이고 있으면서 조작 중이 아닐 때 (Pure.autoHideDue)",
          "static boolean autoHideDue(boolean shown, boolean addressFocused, boolean menuOpen, boolean panelOpen) {" in fb
          and "return shown && !holdOpen(addressFocused, menuOpen, panelOpen);" in fb)
    check("조작 중 판단 = 주소 입력·더보기·AI/번역 창 (Pure.holdOpen)",
          "static boolean holdOpen(boolean addressFocused, boolean menuOpen, boolean panelOpen) {" in fb
          and "return addressFocused || menuOpen || panelOpen;" in fb)
    hide = method_body(fb, "onAutoHide") or ""
    check("타이머가 끝나면 animateShown(false)로 내린다", "animateShown(false);" in hide, hide[:200])
    check("조작 중이면 조금 있다 다시 본다 (postDelayed BUSY_POLL_MS)",
          "a.ui.postDelayed(autoHide, Pure.BUSY_POLL_MS);" in hide)
    check("3초 다시 세기 = a.ui.removeCallbacks + postDelayed AUTO_HIDE_MS",
          "a.ui.removeCallbacks(autoHide);" in fb
          and "a.ui.postDelayed(autoHide, Pure.AUTO_HIDE_MS);" in fb)
    check("막대가 보이면 타이머 시작·숨기면 멈춤 (전환이 끝날 때)",
          "if (shown) resetAutoHide(); else stopAutoHide();" in fb)
    check("막대와 그 안의 버튼을 만지면 3초를 다시 셈 (watchTouches → ACTION_DOWN)",
          "watchTouches(top);" in fb and "watchTouches(bottom);" in fb
          and "if (e.getActionMasked() == MotionEvent.ACTION_DOWN) resetAutoHide();" in fb)
    down = method_body(fb, "onWebTouch") or ""
    check("페이지를 다시 만지면 3초를 다시 셈 (onWebTouch DOWN)", "if (floating && shown) resetAutoHide();" in down, down[:300])
    drag = method_body(fb, "onDrag") or ""
    check("이미 나와 있는데 위로 다시 스크롤하면 3초를 다시 셈 (한 제스처에 한 번)",
          "if (shown) {" in drag and "if (!dragReset) {" in drag and "resetAutoHide();" in drag, drag[:300])
    check("주소창 입력 중·더보기·AI/번역 창을 실제로 봄",
          "a.urlBar.isFocused()" in fb and "a.menu.isOpen()" in fb and "a.translator.panelOpen()" in fb)
    check("⛶에 들어가고 나갈 때 타이머를 정리", fb.count("stopAutoHide();") >= 3)
    check("MainActivity는 그대로 (타이머는 FullscreenBar 안)",
          "autoHide" not in main and "AUTO_HIDE" not in main)

    check("순수 확인 FullscreenBarCheck가 자동 숨김을 확인",
          "자동 숨김 = 2초" in chk and "보임 · 주소창 입력 중 = 미룸" in chk
          and "보임 · 더보기 메뉴 열림 = 미룸" in chk and "보임 · AI/번역 창 열림 = 미룸" in chk)
    check("기능 문서가 1.0.112 자동 숨김을 적음",
          "1.0.112" in docs and "3초" in docs and "holdOpen" in docs and "짧은 페이지" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.112"]
    check("VERSIONS 1.0.112 행에 3초 자동 숨김을 적음",
          bool(row) and "3초" in row[0][1] and "자동 숨김" in row[0][1],
          row[0][0] if row else "표 없음")
    check("README·파일 지도가 자동 숨김을 적음 (2.0.26에서 3초 → 2초)",
          "2초 뒤 스스로" in readme and "3초 자동 숨김" in map_md)

def check_video_auto_aspect_1116():
    """1.0.116 (사용자 제보 45552): ⛶ 전체 페이지로 유튜브 홈 피드(`m.youtube.com/`)·검색 결과를 볼 때,
    예전에 고른 비율·확대가 저절로 걸려 피드에서 자동 재생되는 가로 영상이 화면 전체 높이로 강제 확대됐다.
    - 원인: `VideoControls.autoAspectOk()`가 `customView != null || lifted || LinkRouter.isYouTube(a.currentUrl)`라
      **/watch·/shorts가 아닌 유튜브 홈·검색·채널**에서도 `showVideoControls`의 자동 적용(`aspectMode`·`posChanged`)이 걸렸다.
    - 고침: 판단을 `VideoControls.Pure.autoAspectOk(fullscreen, lifted, url)`로 옮겨
      ① 진짜 전체화면 ② 영상 확대 ③ 유튜브 **영상 페이지**(`AdBlock.ytVideoPage` = `/watch?v=…`·`/shorts/…`)에서만 true.
      자동으로 거는 곳은 `showVideoControls` 한 곳뿐이고, 사용자가 직접 `비율`·`위치 조절`을 누르는
      수동 적용(`setAspect` → `applyAspect`)은 이 판단을 거치지 않아 그대로다. `MainActivity.java` 변경 0줄.
    - `tests/VideoControlsCheck.java`가 주소 25개로 확인 (`tools/check_compile.sh`가 돌림).
    """
    log("⛶ 유튜브 홈 피드에서 가로 영상 강제 확대 고치기 (1.0.116)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    ad = (jd / "AdBlock.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/VideoControlsCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    check("자동 적용 판단(autoAspectOk)은 1.0.128에서 없앰 — 진입할 때 걸 곳이 없다",
          ("static boolean autoAspectOk" not in vc and "return Pure.autoAspectOk(" not in vc
           and method_body(vc, "applySavedAspect") is None))
    check("유튜브를 통째로 보던 LinkRouter.isYouTube(a.currentUrl)는 없앰",
          "LinkRouter.isYouTube(a.currentUrl)" not in vc)
    check("진입 비율은 Pure.ENTRY_ASPECT = 0 한 곳 (1.0.128)",
          "static final int ENTRY_ASPECT = 0;" in vc[vc.index("static final class Pure"):])
    check("영상 페이지 판단은 AdBlock 한 곳 (홈·검색·채널은 false)",
          "return Pure.ytVideoPage(url);" in (method_body(ad, "ytVideoPage") or ""))

    # 1.0.117: 진입할 때 제어창을 띄우지 않게 되면서 자동 적용은 applySavedAspect로 나왔다
    # 1.0.128: 그 자동 적용 자체를 없앴다 — 진입은 영상을 덮지 않고 맞춤에서 시작한다 (check_aspect_entry_128)
    shown = method_body(vc, "showVideoControls") or ""
    check("자동으로 거는 곳은 없다 — showVideoControls는 제어창만 띄움",
          "applyAspect(" not in shown and "applyPos(" not in shown, shown[:200])
    check("수동 적용(setAspect → applyAspect)은 그대로",
          "applyAspect(mode);" in (method_body(vc, "setAspect") or "")
          and len(re.findall(r"applyAspect\(", vc)) == 2)
    check("MainActivity 변경 0줄", "autoAspectOk" not in main and "VideoControls.Pure" not in main)

    check("순수 확인 VideoControlsCheck가 유튜브 영상 페이지·홈·쇼츠 주소를 확인",
          "AdBlock.Pure.ytVideoPage" in chk and '"https://m.youtube.com/"' in chk
          and "https://m.youtube.com/results?search_query=a" in chk and "https://m.youtube.com/watch?v=abc" in chk
          and "https://m.youtube.com/shorts/xyz" in chk)

    check("기능 문서가 1.0.116 자동 적용 범위를 적음",
          "1.0.116" in docs and "45552" in docs and "autoAspectOk" in docs and "홈 피드" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.116"]
    check("VERSIONS 1.0.116 행에 45552·autoAspectOk를 적음",
          bool(row) and "45552" in row[0][1] and "autoAspectOk" in row[0][1], row[0][0] if row else "표 없음")
    check("README·파일 지도가 유튜브 홈 피드에서 저절로 커지지 않는다고 적음",
          "1.0.116" in readme and "홈 피드" in readme and "1.0.116" in map_md)

def check_video_controls_1117():
    """1.0.117 (사용자 요청 2건)
    ① 제어창(fsControls: 비율·위치·회전·배속·나가기 ✕)은 **진입할 때 뜨지 않고 영상 화면 위쪽 100dp 터치 전용**
       - `showCustomView`·`enterVideoMode`·`onMediaState`에서 `showControls()` 자동 호출을 없앴다.
       - 기억한 비율·위치 적용은 `applySavedAspect()`로 분리 — 제어창 없이 진입할 때 조용히 (`showVideoControls`는
         이제 `showControls()`만 부른다).
       - 터치 판단은 `Pure.touchShowsControls(active, hasVideo, y, topDpPx)` 한 곳 — 100dp(1.0.116까지 130dp).
    ② 폴드8 펼침·화면 회전 때 전체화면이 풀리지 않게
       - `VideoControls.onScreenChanged` = `enterImmersive()` + 150ms 뒤 한 번 더, 진짜 전체화면·영상 확대는
         `topBar`·`progress`·`divider`·`bottomBar`를 다시 GONE으로 잠금 (⛶ 전체 페이지는 FullscreenBar가 맡는다).
       - `FullscreenBar.remeasure`는 숨은 상태에서 높이가 바뀌면 `animate().cancel()` 후 새 숨김 자리로 바로 잠금.
    ③ `MainActivity.java` 변경 0줄.
    """
    log("제어창 상단 터치 전용·폴드 펼침 전체화면 유지 (1.0.117)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/VideoControlsCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    docs_fb = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 진입할 때 제어창을 띄우지 않는다
    scv = method_body(vc, "showCustomView") or ""
    evm = method_body(vc, "enterVideoMode") or ""
    oms = method_body(vc, "onMediaState") or ""
    check("진입(showCustomView·enterVideoMode)은 제어창을 저절로 띄우지 않음",
          scv and evm and "showControls" not in scv and "showControls" not in evm, (scv + evm)[:200])
    check("진입할 때 저장한 비율을 걸지 않음 — 1.0.117의 applySavedAspect는 1.0.128에서 없앰",
          "applySavedAspect" not in scv and "applySavedAspect" not in evm
          and "applyAspect(" not in scv and "applyAspect(" not in evm)
    check("재생 시작(onMediaState)은 제어창을 띄우지 않음", oms and "showControls" not in oms)
    check("제어창을 띄우는 showVideoControls는 showControls 한 곳으로 (비율은 직접 누를 때만)",
          (method_body(vc, "showVideoControls") or "").strip() == "showControls();")
    check("위쪽 터치로 띄울 때도 글자·나가기 상태를 맞춤 (showControls → refreshControlLabels)",
          "refreshControlLabels();" in (method_body(vc, "showControls") or "")
          and "exitBtn.setVisibility(" in (method_body(vc, "refreshControlLabels") or ""))
    touch = method_body(vc, "touchShowsControls") or ""
    pure = vc[vc.index("static final class Pure"):]
    check("touchShowsControls = 영상 화면·영상 있음·위쪽 띠·가로 가운데 40% (fullPage 예외 없음)",
          "Pure.touchShowsControls(videoUiActive(), customView != null || lifted || a.mediaPlaying," in touch
          and "a.dp(Pure.TOUCH_TOP_DP)" in touch and "if (fullPage()) return false;" not in touch, touch[:300])
    check("Pure.touchShowsControls는 안드로이드 없이 도는 순수 메서드 (위쪽 범위 상수 한 곳 — 1.0.123에서 110dp)",
          "static final int TOUCH_TOP_DP = " in pure
          and "static boolean touchShowsControls(boolean active, boolean hasVideo, float x, float y, int widthPx," in pure
          and "return active && hasVideo && y < Math.max(1, topDpPx) && inMiddleBand(x, widthPx);" in pure)
    check("탭은 루트가 받아 touchShowsControls로만 물음 (BrowserBars.dispatchTouchEvent)",
          "a.video.touchShowsControls(ev.getX(), ev.getY(), getWidth())" in bars
          and "a.video.showControls()" in bars and "a.dp(100)" not in bars and "a.dp(130)" not in bars)

    # ---- ② 폴드 펼침·회전에서 전체화면 유지
    osc = method_body(vc, "onScreenChanged") or ""
    check("onScreenChanged에서 시스템 바를 바로 다시 숨김 (enterImmersive)",
          "if (!videoUiActive()) return;" in osc and "enterImmersive();" in osc, osc[:200])
    check("폴드 펼친 직후 안드로이드가 다시 띄우는 바를 한 박자(150ms) 뒤 한 번 더 막음 (1.0.122는 400ms도)",
          "rehideBars();" in osc and "static final int REHIDE_MS = 150, REHIDE_AGAIN_MS = 400;" in vc)
    lock = all(x in osc for x in ("a.topBar.setVisibility(View.GONE);", "a.progress.setVisibility(View.GONE);",
                                  "a.divider.setVisibility(View.GONE);", "a.bottomBar.setVisibility(View.GONE);"))
    check("진짜 전체화면·영상 확대는 앱 막대 4개를 GONE으로 다시 잠금",
          "if (customView != null || lifted) {" in osc and lock)
    check("⛶ 전체 페이지는 FullscreenBar가 막대를 맡기므로 GONE으로 만들지 않음 (조건이 customView·lifted뿐)",
          "if (fullPage())" not in osc and "if (!fullPage())" not in osc)
    rem = method_body(fb, "remeasure") or ""
    # 2.0.25: 덮기에서는 크기를 안 바꾸므로 '잠그기'가 필요 없다 — 폴드 펼침·회전은 숨김 거리만 다시 재고
    # 그 자리에서 바로 다시 적용한다(`remeasure` → `applyP`, 애니메이션은 취소하지 않고 이어 간다).
    check("폴드 펼침·회전에서는 숨김 거리를 다시 재 바로 적용 (잠그기 없음)",
          "private void remeasure() {" in fb and "applyP();" in rem and "lockHidden" not in fb)

    # ---- ③ MainActivity는 그대로
    check("MainActivity 변경 0줄 (알림은 Feature.onScreenChanged 하나로)",
          "applySavedAspect" not in main and "touchShowsControls" not in main
          and "video.onScreenChanged" not in main and "a.video.showControls" not in main)

    # ---- 순수 확인·문서
    check("VideoControlsCheck가 위쪽 160dp 경계·가로 18~78%·영상 없음·일반 화면을 확인",
          "VideoControls.Pure.touchShowsControls" in chk and "160dp 경계" in chk
          and "YouTube 로고 자리" in chk
          and "전체 페이지 + 영상 없음" in chk and "일반 화면: 위쪽" in chk)
    check("기능 문서가 1.0.117 두 가지를 적음",
          "1.0.117" in docs and "100dp" in docs and "폴드" in docs and "applySavedAspect" in docs)
    check("전체 페이지 문서도 제어창 100dp 규칙을 적음",
          "1.0.117" in docs_fb and "100dp" in docs_fb)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.117"]
    check("VERSIONS 1.0.117 행에 100dp·폴드 펼침을 적음",
          bool(row) and "100dp" in row[0][1] and "폴드" in row[0][1], row[0][0] if row else "표 없음")
    check("README·파일 지도가 1.0.117을 적음",
          "1.0.117" in readme and "위쪽" in readme and "1.0.117" in map_md)

def check_fullscreen_122():
    """1.0.122 (사용자 제보 45578 — 유튜브 전체화면 로직이 깨졌다: 시스템 바가 영상 위에 남고 앱 메뉴·제어창이 안 뜸)

    ① **시스템 바(상태바·태스크바)가 전체화면 위에 남던 버그**
       - 회전·폴드 펼치기 → `MainActivity.onConfigurationChanged` → `applyTheme` → `setLightNavBar`의
         `systemBars().show()`가 숨겨 둔 바를 다시 띄웠다 → `setLightNavBar` **맨 앞**에서
         `if (a.video.videoUiActive()) return;` (다시 숨기는 일은 VideoControls만).
       - `VideoControls.onResume`(앱 복귀)·`showCustomView`·`enterVideoMode`·`onScreenChanged` 뒤
         `rehideBars()`가 **150ms·400ms**에 한 번씩 더 숨긴다(안드로이드가 한 박자 늦게 다시 띄우는 기기).
    ② **유튜브 ⛶에서 아래로 끌어도 앱 메뉴·제어창이 안 뜨던 버그**
       - 손가락을 `a.web.setOnTouchListener`에만 맡기지 않고 `BgWebView.dispatchTouchEvent`가
         `a.fullscreenBar.onWebTouch(ev)`를 **먼저** 부른다 — 웹뷰 안 영상 SurfaceView가 DOWN을 잡으면
         OnTouchListener로 MOVE가 오지 않았다. EdgeSwipe가 GRAB하면 `cancelTouch()`, 두 손가락은 `Pure.twoFingers`.
       - ⛶ 전체 페이지(`fullPage()`)에서는 `enterVideoMode`가 topBar·bottomBar를 GONE으로 만들지 않는다 —
         보임/숨김은 FullscreenBar 전담(INVISIBLE + translationY).
       - 제어창 터치 범위 **100dp → 150dp**(`Pure.TOUCH_TOP_DP`).
    """
    log("전체화면 시스템 바 재잠금 · ⛶ 막대 터치 연결 · 제어창 150dp (1.0.122)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    th = (jd / "ThemeHelper.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    chk_v = (ROOT / "tests/VideoControlsCheck.java").read_text(encoding="utf-8")
    chk_f = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    docs_fb = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 전체화면 중에는 시스템 바를 다시 띄우지 않는다
    nav = method_body(th, "setLightNavBar") or ""
    check("시스템 바는 ThemeHelper.syncSystemBars() 한 곳에서만 켜고 끔 (1.0.129)",
          "void syncSystemBars() {" in th
          and th.count("c.hide(WindowInsets.Type.systemBars());") == 1
          and th.count("c.show(WindowInsets.Type.systemBars());") == 1
          and "void setLightNavBar() {\n        syncSystemBars();" in th, th[:0])
    res = method_body(vc, "onResume") or ""
    check("VideoControls.onResume — 앱으로 돌아오면 전체화면이면 다시 숨김이",
          "if (!videoUiActive()) return;" in res and "enterImmersive();" in res and "rehideBars();" in res, res[:200])
    check("재잠금 간격 150ms·400ms는 한 곳 (REHIDE_MS·REHIDE_AGAIN_MS → rehideBars → enterImmersive)",
          "static final int REHIDE_MS = 150, REHIDE_AGAIN_MS = 400;" in vc
          and "a.ui.postDelayed(this::rehideNow, REHIDE_MS);" in vc
          and "a.ui.postDelayed(this::rehideNow, REHIDE_AGAIN_MS);" in vc
          and "if (videoUiActive()) enterImmersive();" in (method_body(vc, "rehideNow") or ""))
    scv = method_body(vc, "showCustomView") or ""
    evm = method_body(vc, "enterVideoMode") or ""
    osc = method_body(vc, "onScreenChanged") or ""
    check("진입·회전·복귀 세 곳이 모두 rehideBars를 부름",
          all("rehideBars();" in b for b in (scv, evm, osc)))

    # ---- ② ⛶ 막대 터치는 웹뷰 dispatchTouchEvent가 직접 넘긴다
    dt = method_body(bw, "dispatchTouchEvent") or ""
    check("BgWebView.dispatchTouchEvent가 fullscreenBar.onWebTouch(ev)를 가장자리 스와이프보다 먼저 부름",
          "a.fullscreenBar.onWebTouch(ev);" in dt and "int swipe = a.edgeSwipe.onTouch(ev);" in dt
          and dt.index("a.fullscreenBar.onWebTouch(ev);") < dt.index("int swipe = a.edgeSwipe.onTouch(ev);"),
          dt[:200])
    check("가장자리 스와이프가 가져가면 막대 제스처를 버림 (cancelTouch)",
          "a.fullscreenBar.cancelTouch();" in dt and "void cancelTouch() {" in fb)
    check("웹뷰 OnTouchListener에만 맡기지 않음 (1.0.122에서 뺌 — 스크롤만 남김)",
          "a.web.setOnTouchListener((v, e) -> {" not in fb
          and "a.web.setOnScrollChangeListener((v, x, y, oldX, oldY) -> onScroll(y - oldY));" in fb)
    wt = method_body(fb, "onWebTouch") or ""
    check("두 손가락(확대·축소)은 막대 제스처가 아님 (Pure.twoFingers)",
          "Pure.twoFingers(e.getPointerCount())" in wt and "touching = false;" in wt)
    check("onWebTouch는 패키지 안에서 부를 수 있음 (private 아님)",
          "private void onWebTouch(" not in fb and "void onWebTouch(MotionEvent e) {" in fb)
    check("⛶ 전체 페이지에서는 enterVideoMode가 topBar·bottomBar를 GONE으로 만들지 않음",
          "if (!fullPage()) {" in evm and evm.count("a.topBar.setVisibility(View.GONE);") == 1
          and evm.index("if (!fullPage()) {") < evm.index("a.topBar.setVisibility(View.GONE);"),
          evm[:220])
    check("제어창 터치 범위 = 위쪽 160dp · 가로 18~78% (Pure 한 곳, a.dp(100) 없음)",
          "static final int TOUCH_TOP_DP = 160;" in vc and "a.dp(Pure.TOUCH_TOP_DP)" in vc
          and "static final float TOUCH_MID_FROM = 0.18f, TOUCH_MID_TO = 0.78f;" in vc
          and "static boolean inMiddleBand(float x, int widthPx) {" in vc
          and "return x >= widthPx * TOUCH_MID_FROM && x <= widthPx * TOUCH_MID_TO;" in vc
          and "a.dp(100)" not in vc)
    check("제어창 터치는 x·y·폭을 함께 봄 (BrowserBars가 ev.getX()·ev.getY()·getWidth()를 넘김)",
          "a.video.touchShowsControls(ev.getX(), ev.getY(), getWidth())" in bars,
          (method_body(bars, "dispatchTouchEvent") or "")[:200])

    # ---- 순수 확인·문서
    check("VideoControlsCheck가 160dp 경계와 가로 18%/78% 경계를 확인",
          "static final int TOP = 480, W = 1080;" in chk_v and "160dp 경계(480px) = 안 뜸" in chk_v
          and "18% 바로 바깥(193px) = 안 뜸" in chk_v and "78% 바로 바깥(843px) = 안 뜸" in chk_v)
    check("FullscreenBarCheck가 두 손가락을 확인", "FullscreenBar.Pure.twoFingers" in chk_f)
    check("기능 문서가 1.0.122(시스템 바 재잠금·150dp·onWebTouch)·1.0.123(160dp·가로 18~78%)을 적음",
          "1.0.122" in docs and "150dp" in docs and "onWebTouch" in docs
          and "1.0.123" in docs and "160dp" in docs and "18~78%" in docs)
    check("전체 페이지 문서가 1.0.122(dispatchTouchEvent)·1.0.123(가로 18~78%)을 적음",
          "1.0.122" in docs_fb and "dispatchTouchEvent" in docs_fb
          and "1.0.123" in docs_fb and "18~78%" in docs_fb)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.122"]
    check("VERSIONS 1.0.122 행에 시스템 바·150dp·onWebTouch를 적음",
          bool(row) and "시스템 바" in row[0][1] and "150dp" in row[0][1] and "onWebTouch" in row[0][1],
          row[0][1][:80] if row else "표 없음")
    check("README·파일 지도가 1.0.122를 적음",
          "1.0.122" in readme and "1.0.123" in map_md)
    row1 = [r for r in rows if r[0] == "1.0.123"]
    check("VERSIONS 1.0.123 행에 가로 18~78%·160dp를 적음",
          bool(row1) and "18~78%" in row1[0][1] and "160dp" in row1[0][1],
          row1[0][1][:80] if row1 else "표 없음")
    check("README도 1.0.123 제어창 터치 범위를 적음",
          "1.0.123" in readme and "18~78%" in readme)

def check_video_quality_124():
    """1.0.124 (사용자 제보·요청 — 스크린샷 45572)
    ① ⛶ 전체 페이지에서 유튜브 전체화면을 켰다가 줄이면 ⛶가 풀리고 여백이 어그러지던 것
       - `showCustomView`가 켜기 전 상태를 `returnToImmersive`에 **exitVideoMode() 앞에서** 기억하고,
         `exitFullscreen`이 `enterVideoMode()`로 되돌린다(아니면 `setLightNavBar`·`layoutForInsets`로 여백만 복구).
    ② 제어창 2줄에 **화질 알약** — 지금 해상도를 보여 주고 누르면 자동/해상도를 고른다
       - 독립 모듈 `VideoQuality`(+`Pure`), 페이지 스크립트 `assets/js/video_quality.js`.
       - `VideoControls.videoOnlyButtons()`에 들어가 영상 있을 때만 보이고, `showControls`가 글자를 맞춘다.
       - `MainActivity` 0줄.
    """
    log("⛶ 전체화면 복귀 · 제어창 화질 알약 (1.0.124)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    vq = (jd / "VideoQuality.java").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    js = (JS_DIR / "video_quality.js").read_text(encoding="utf-8")
    chk = (ROOT / "tests/VideoQualityCheck.java").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_video.py").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① ⛶ 전체 페이지로 되돌아오기
    scv = method_body(vc, "showCustomView") or ""
    efs = method_body(vc, "exitFullscreen") or ""
    check("returnToImmersive를 두고 showCustomView가 켜기 전 ⛶ 상태를 기억",
          "boolean returnToImmersive = false;" in vc
          and "if (immersive) {" in scv and "returnToImmersive = true;" in scv
          and scv.index("returnToImmersive = true;") < scv.index("exitVideoMode();"), scv[:260])
    check("exitFullscreen이 기억했으면 ⛶로 되돌림 (enterVideoMode)",
          "if (returnToImmersive) {" in efs and "returnToImmersive = false;" in efs
          and "enterVideoMode();" in efs)
    check("아닐 때도 여백을 되살림 (setLightNavBar + layoutForInsets)",
          "} else {" in efs and "a.theme.setLightNavBar();" in efs and "a.theme.layoutForInsets();" in efs)
    check("수동 exitVideoMode는 returnToImmersive를 건드리지 않음 (사용자 ⛶ 해제는 그대로 나감)",
          "returnToImmersive" not in (method_body(vc, "exitVideoMode") or "x")
          and "returnToImmersive" not in (method_body(vc, "toggleVideoMode") or "x"))

    # ---- ② 화질 알약 (독립 모듈)
    check("화질은 독립 모듈 VideoQuality(+Pure) — MainActivity 변경 0줄",
          "final class VideoQuality {" in vq and "static final class Pure {" in vq
          and "VideoQuality" not in main and "quality." not in main)
    check("제어창 2줄(row2) 맨 끝에 화질 알약", "quality.build()" in vc
          and "row2 = row(seekBackBtn, a.speed.buildPill(), seekFwdBtn, a.yt.buildPill(), quality.build());" in vc)   # 2.0.58: row2는 필드(잠금 때 숨김)
    check("영상 있을 때만 보이는 버튼 목록에 들어감 (videoOnlyButtons)",
          "View[] videoOnlyButtons() {" in vc
          and "return new View[]{aspectBtn, posBtn, seekBackBtn, a.speed.pill, seekFwdBtn, quality.pill};" in vc)
    check("제어창이 뜰 때마다 지금 해상도를 읽어 글자에 (showControls → quality.refresh)",
          "quality.refresh();" in (method_body(vc, "showControls") or ""))
    check("알약은 제어창과 같은 모양 (VideoControls.pill을 씀 · 5자 이하 글자)",
          'pill = vc.pill(Pure.DEFAULT_PILL);' in vq and 'static final String DEFAULT_PILL = "화질";' in vq)
    # 1.0.130: 목록 카드는 PillMenu 한 곳으로 모았다(비율·배속·화질이 같은 카드) — 화질은 그 카드에 넣기만 한다
    pm = (jd / "PillMenu.java").read_text(encoding="utf-8")
    check("누르면 둥근 카드로 자동 + 해상도 목록 (PillMenu의 SheetUi.cardDialog·cardChoice), 유튜브 아니면 안내만",
          "SheetUi.cardDialog(a, card)" in pm and "SheetUi.cardChoice(" in pm
          and "vc.list.show(" in vq and "vc.list.showInfo(" in vq
          and "Pure.genericHint(" in vq and "Pure.isYouTube(report)" in vq)
    check("고르면 setPlaybackQuality 계열로 바꾸고 알약 글자를 다시 읽음",
          "__mybQualitySet('" in vq and "void pick(String id, String name) {" in vq
          and "refresh();" in (method_body(vq, "pick") or ""))

    # ---- 페이지 스크립트
    check("페이지 스크립트가 지금 해상도를 읽음 (getPlaybackQualityLabel → videoHeight 폴백)",
          "getPlaybackQualityLabel" in js and "videoHeight" in js and "getAvailableQualityLevels" in js)
    check("고르기는 setPlaybackQualityRange + setPlaybackQuality (자동은 default)",
          "setPlaybackQualityRange" in js and "setPlaybackQuality" in js and "'default'" in js)
    check("앱의 자동 화질 반복과 부딪히지 않게 이 페이지에서만 __mybQ를 끔",
          "window.__mybQ = 0;" in js)
    check("Js.java가 video_quality.js를 읽음", 'VIDEO_QUALITY = read(c, "video_quality.js");' in js_java)

    # ---- 확인·문서
    check("VideoQualityCheck가 보고 해석·알약 글자·목록·✓를 확인",
          "VideoQuality.Pure" in chk and "1080p60 → 1080p" in chk and "hd1080에 ✓" in chk)
    check("웹 테스트 test_video_quality가 유튜브·일반 사이트·영상 없음을 확인",
          "async def test_video_quality(browser):" in web and "1|1080p60|hd1080:1080p" in web
          and "test_video_quality]" in web)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.124"]
    check("VERSIONS 1.0.124 행에 전체화면 복귀·화질 알약을 적음",
          bool(row) and "화질" in row[0][1] and "returnToImmersive" in row[0][1], row[0][1][:80] if row else "표 없음")
    check("기능 문서가 1.0.124(복귀·화질 알약)를 적음",
          "1.0.124" in docs and "returnToImmersive" in docs and "화질" in docs and "video_quality.js" in docs)
    check("README·파일 지도가 1.0.124를 적음",
          "1.0.124" in readme and "화질" in readme and "1.0.124" in map_md and "VideoQuality" in map_md)

def check_aspect_entry_128():
    """1.0.128 (사용자 요청 — 녹화 45612): 전체화면에 들어갈 때 저장한 비율(`꽉 채우기` 등)을 저절로 걸지 않는다

    ⛶(앱 전체 페이지)·유튜브 `⛶` 전체화면에 들어갈 때마다 1.0.117~1.0.127은 저장해 둔 `aspectMode`·위치를
    `applySavedAspect()`로 조용히 걸었다. 그래서 한 번 `꽉 채우기`를 골라 두면 `aspect.js`가 `<video>`를
    `100vw × 100vh`로 늘려 유튜브 상단 바 위까지 덮어 화면이 겹치고 깨졌다(사용자 녹화 45612).

    ① `enterVideoMode()`는 영상 크기·비율을 건드리지 않고 막대·시스템 바만 숨긴다(페이지에 스크립트 0줄).
    ② `showCustomView()`·`enterVideoMode()`는 `resetAspectForEntry()`로 **맞춤(0)** 에서 시작한다 — 저장값
       (`Prefs.ASPECT`)은 지우지 않고 제어창 글자만 맞춘다(이 메서드는 영상에 아무것도 보내지 않는다).
    ③ 비율은 제어창 `비율` 버튼을 직접 눌렀을 때만(`setAspect` → `applyAspect`) 바뀐다 — 저장은 그 한 곳.
    ④ `MainActivity` 0줄, `SelfCheck`의 전체화면 규칙도 새 규칙을 본다.
    """
    log("전체화면 진입은 맞춤(0)에서 시작 — 저장한 비율 자동 적용 없앰 (1.0.128)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    sc = (jd / "SelfCheck.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/VideoControlsCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    scv = method_body(vc, "showCustomView") or ""
    evm = method_body(vc, "enterVideoMode") or ""
    entry = method_body(vc, "resetAspectForEntry") or ""
    set_aspect = method_body(vc, "setAspect") or ""
    pure = vc[vc.index("static final class Pure"):]

    # ---- ① 진입은 화면만 크게 — 영상에 스크립트를 보내지 않는다
    sends_video = ("applyAspect(", "applyPos(", "__mybAR", "__mybPos", "clearAspect(",
                   "evaluateJavascript", "withVideo(")
    for name, body in (("showCustomView", scv), ("enterVideoMode", evm)):
        check(name + "은 영상 크기·비율을 건드리지 않음 (스크립트·applyAspect·applyPos 0)",
              body and not any(x in body for x in sends_video),
              "".join(["[" + x + "] " for x in sends_video if x in body]) + body[:200])
    check("진입 두 곳이 맞춤에서 시작하는 resetAspectForEntry를 부름",
          "resetAspectForEntry();" in scv and "resetAspectForEntry();" in evm)
    check("enterVideoMode는 막대·시스템 바만 숨김 (화면만 크게)",
          "enterImmersive();" in evm and "rehideBars();" in evm and "a.onVideoUiChanged();" in evm)

    # ---- ② 맞춤(0)에서 시작 — 저장값은 지우지 않고 글자만 맞춤
    check("진입 비율은 Pure.ENTRY_ASPECT = 0 한 곳", "static final int ENTRY_ASPECT = 0;" in pure)
    check("resetAspectForEntry = aspectMode를 ENTRY_ASPECT로, 위치·배율도 가운데 1배로",
          "aspectMode = Pure.ENTRY_ASPECT;" in entry and "posX = 50f;" in entry
          and "posZ = 1f;" in entry)
    check("resetAspectForEntry는 저장값을 건드리지 않고 영상에도 손대지 않음",
          entry and "prefs" not in entry and "evaluateJavascript" not in entry
          and "applyAspect(" not in entry and "applyPos(" not in entry)
    check("제어창 비율 글자를 맞춤으로 (비율: 맞춤)",
          'aspectBtn.setText("비율: " + ASPECT_SHORT[aspectMode]);' in entry)
    check("비율 이름표·목록의 첫 값이 맞춤 (진입 글자와 짝)",
          '"맞춤", "꽉 채우기", "4:3", "16:9", "늘리기"};' in vc
          and '"맞춤 (원본 그대로)",' in vc)

    # ---- ③ 비율은 직접 눌렀을 때만 — 저장은 setAspect 한 곳
    check("비율 버튼이 부르는 setAspect가 저장하고 그때만 적용",
          "aspectMode = mode;" in set_aspect
          and "a.prefs.edit().putInt(Prefs.ASPECT, mode).apply();" in set_aspect
          and "applyAspect(mode);" in set_aspect)
    check("Prefs.ASPECT를 쓰는 곳은 setAspect 하나", vc.count("putInt(Prefs.ASPECT") == 1)
    check("저장값을 진입에 다시 거는 메서드는 없앰 (applySavedAspect·autoAspectOk·posChanged)",
          method_body(vc, "applySavedAspect") is None and "static boolean autoAspectOk" not in vc
          and method_body(vc, "posChanged") is None)

    # ---- ④ MainActivity 0줄 · 자가 점검 · 테스트 · 문서
    check("MainActivity 변경 0줄",
          "resetAspectForEntry" not in main and "ENTRY_ASPECT" not in main)
    check("앱 내 자가 점검(④ 전체화면)도 새 규칙을 봄 (ENTRY_ASPECT 검사, autoAspectOk 없음)",
          "VideoControls.Pure.ENTRY_ASPECT != 0" in sc and "autoAspectOk" not in sc)
    check("VideoControlsCheck가 ENTRY_ASPECT·맞춤 이름표를 확인",
          "VideoControls.Pure.ENTRY_ASPECT" in chk and "1.0.128" in chk
          and "진입 비율 = 맞춤(0)" in chk)
    check("기능 문서가 1.0.128(진입은 맞춤에서 시작)을 적음",
          "1.0.128" in docs and "resetAspectForEntry" in docs and "45612" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.128"]
    check("VERSIONS 1.0.128 행에 45612·맞춤·ENTRY_ASPECT을 적음",
          bool(row) and "45612" in row[0][1] and "맞춤" in row[0][1] and "ENTRY_ASPECT" in row[0][1],
          row[0][1][:80] if row else "표 없음")
    check("VERSIONS 머리말·구조 요약이 1.0.130을 가리킴",
          "1.0.94 ~ 1.0.130" in vers and "지금 구조 한눈에 (1.0.130)" in vers)
    check("README·파일 지도가 1.0.128을 적음", "1.0.128" in readme and "1.0.128" in map_md)


def check_normal_bar_hide_22():
    """2.0.22 → 2.0.25: **일반 화면(비전체화면)에서도 스크롤하면 상·하단 바가 숨는다**

    2.0.22에서 새로 붙인 기능. 2.0.25는 숨기는 **구조**만 바꿨다(음수 마진 → 덮기) — 규칙은 그대로다:
    ① 기본값 **켜짐** + 끄고 켜는 스위치(`Prefs.BAR_HIDE_SCROLL` → 더보기 › 앱 설정 `M_BAR_HIDE`)
    ② 홈·assets 화면은 늘 표시, 주소창 입력·더보기·AI/번역 창(`Pure.holdOpen`) 동안은 숨기지 않음
    ③ 3초 자동 숨김은 **⛶에서만** (`Pure.autoHideApplies`)
    ④ 페이지 맨 위(`scrollY <= 0`)로 올라오면 다시 보임 (`Pure.atPageTop`)
    ⑤ 새 페이지는 막대를 보인 채로 시작 (`onUrlChanged`)
    ⑥ 폴드·회전·insets 변화에서 숨김 거리를 다시 잼 (`onScreenChanged`·`onInsets` → `sync`)
    """
    log("일반 화면 스크롤 바 숨김 (2.0.22 → 2.0.25)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    pr = (jd / "Prefs.java").read_text(encoding="utf-8")
    md = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    bm = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    th = (jd / "ThemeHelper.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 설정 키(2.0.26부터 기본 꺼짐 = 고정) + 스위치
    check("Prefs에 일반 화면 바 숨김 키와 '기본 꺼짐(고정)' 읽기 함수 (2.0.26)",
          'static final String BAR_HIDE_SCROLL = "barHideScroll";' in pr
          and "static boolean barHideOnScroll(SharedPreferences p) {" in pr
          and "return p.getBoolean(BAR_HIDE_SCROLL, false);" in pr)
    check("스위치는 앱 설정에 있고 값은 Prefs 한 곳 (기본값을 화면 코드에 박지 않음)",
          "BrowserMenu.M_BAR_HIDE, R.drawable.ic_fullscreen, \"스크롤하면 위·아래 바 숨기기\"" in md
          and "Prefs.barHideOnScroll(a.prefs)" in md)
    check("스위치 처리 — 저장하고 FullscreenBar에 알린다 (끄면 바로 자리 차지 모드로)",
          "case BrowserMenu.M_BAR_HIDE:" in md
          and "putBoolean(Prefs.BAR_HIDE_SCROLL, on)" in md
          and "a.fullscreenBar.onPrefChanged();" in md)
    check("메뉴 번호는 BrowserMenu 한 곳 (M_BAR_HIDE = 38)", "M_BAR_HIDE = 38" in bm)

    # ---- ② 순수 판단 (FullscreenBar.Pure 한 곳)
    check("일반 모드(덮기) 판단 = ⛶·진짜 전체화면·영상 확대·홈 제외 + 설정 켜짐",
          "static boolean normalActive(boolean immersive, boolean customView, boolean lifted, boolean home, boolean prefOn) {" in fb
          and "return !immersive && !customView && !lifted && !home && prefOn;" in fb)
    check("모드 판단은 Pure.mode 한 곳 (NONE·NORMAL·IMMERSIVE · 2.0.26에서 ⛶ 설정 인자 추가)",
          "static int mode(boolean immersive, boolean customView, boolean lifted, boolean home," in fb
          and "boolean normalPrefOn, boolean immersivePrefOn) {" in fb
          and "if (immersiveActive(immersive, customView, lifted, immersivePrefOn)) return MODE_IMMERSIVE;" in fb
          and "if (normalActive(immersive, customView, lifted, home, normalPrefOn)) return MODE_NORMAL;" in fb
          and "return MODE_NONE;" in fb)
    check("페이지 맨 위에서 다시 보임 (atPageTop → animateShown(true))",
          "static boolean atPageTop(int scrollY) {" in fb
          and "return scrollY <= 0;" in fb
          and "Pure.atPageTop(a.web == null ? 0 : a.web.getScrollY())" in fb
          and "if (!shown) animateShown(true);" in fb)
    check("3초 자동 숨김은 ⛶에서만 (일반 화면은 Pure.autoHideApplies가 false)",
          "static boolean autoHideApplies(boolean immersive) {" in fb
          and "return immersive;" in fb
          and "Pure.autoHideApplies(mode == Pure.MODE_IMMERSIVE)" in fb)
    check("조작 중(주소창·더보기·AI/번역)에는 숨기지 않음 (Pure.canHide → holdOpen)",
          "static boolean canHide(boolean addressFocused, boolean menuOpen, boolean panelOpen) {" in fb
          and "return !holdOpen(addressFocused, menuOpen, panelOpen);" in fb
          and "return !Pure.canHide(addressFocused(), menuOpen(), panelOpen());" in fb
          and "a.urlBar.isFocused()" in fb and "a.menu.isOpen()" in fb and "a.translator.panelOpen()" in fb)
    check("홈·assets 화면(주소 없음 포함)은 숨기지 않음 (HomeUrl.isHome·isAsset)",
          "MainActivity.isHome(url) || HomeUrl.isAsset(url)" in fb
          and "url == null || url.isEmpty()" in fb)

    # ---- ③ 구조 — 자리를 차지하지 않는 덮기 (2.0.25)
    check("모드가 바뀔 때만 뷰 트리를 만진다 (sync → enterMode → floatBars/unfloat)",
          "private void sync() {" in fb and "private void enterMode(int want) {" in fb
          and "private void floatBars() {" in fb and "private void unfloat() {" in fb)
    check("덮기 = 막대를 rootView 화면 위 층으로 (페이지 높이 안 바뀜)",
          "a.rootView.addView(top, new FrameLayout.LayoutParams(" in fb
          and "a.rootView.addView(bottom, new FrameLayout.LayoutParams(" in fb
          and "Gravity.BOTTOM));" in fb)
    check("자리를 비우는 음수 마진은 없앴다 (2.0.22~2.0.24 방식 제거)",
          "setNormalMargins" not in fb and "topMargin" not in fb and "bottomMargin" not in fb)
    check("웹뷰는 절대 움직이지 않는다 (translationY·마진 없음 — 화면 떨림의 원인 제거)",
          "a.web.setTranslationY" not in fb and "a.web.setLayoutParams" not in fb)
    enter = method_body(fb, "enterMode") or ""
    check("⛶로 들어가기 전에 일반 화면 상태를 그대로 이어 간다 (뷰 트리를 다시 옮기지 않음)",
          "if (!floating) floatBars();" in enter and "mode = want;" in enter)
    url_changed = method_body(fb, "onUrlChanged") or ""
    check("새 페이지는 막대를 보인 채로 시작 (onUrlChanged → shown = true)",
          "if (mode == Pure.MODE_NORMAL && !shown) {" in url_changed and "shown = true;" in url_changed)
    check("폴드·회전·insets 변화에서 숨김 거리를 다시 잼",
          "sync();" in (method_body(fb, "onScreenChanged") or "")
          and "sync();" in (method_body(fb, "onInsets") or "")
          and "a.fullscreenBar.onInsets();" in th)
    check("MainActivity 변경 0줄", "normalActive" not in main and "BAR_HIDE_SCROLL" not in main
          and "floatBars" not in main)

    # ---- ④ 순수 확인·문서
    check("FullscreenBarCheck가 일반 화면 규칙을 확인 (2.0.22 · 2.0.24 · 2.0.25)",
          "2.0.22" in chk and "2.0.24" in chk and "2.0.25" in chk
          and "FullscreenBar.Pure.normalActive" in chk
          and "FullscreenBar.Pure.autoHideApplies" in chk
          and "FullscreenBar.Pure.atPageTop" in chk and "FullscreenBar.Pure.canHide" in chk)
    check("기능 문서가 2.0.22 일반 화면 숨김(3초 미적용·홈 제외)과 2.0.25 덮기를 적음",
          "2.0.22" in docs and "2.0.25" in docs and "일반 화면" in docs
          and "autoHideApplies" in docs and "BAR_HIDE_SCROLL" in docs)
    rows = re.findall(r"^\| \*\*([\d.]+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "2.0.22"]
    check("VERSIONS 2.0.22 행에 일반 화면 숨김·기본 켜짐을 적음",
          bool(row) and "일반 화면" in row[0][1] and "켜짐" in row[0][1],
          row[0][1][:80] if row else "표 없음")
    check("README·파일 지도가 일반 화면 바 숨김을 적음",
          "스크롤하면 위·아래 바" in readme and "2.0.22" in map_md)


def check_bar_224():
    """2.0.24 → 2.0.25: 일반 화면 바를 **두 상태·한 번에 하나**로 (규칙은 2.0.24 그대로, 구조만 덮기)

    ① **데드존 26dp**(`Pure.DEADZONE_DP`, 사용자 요청 24~28dp) — 손가락이 한 방향으로 그만큼 넘었을 때만
       보임(0) ↔ 숨김(1)을 `NORMAL_MS`(190ms) 한 번에 옮긴다(`animateShown`).
    ② **한 번에 하나** — 도는 중에는 새 전환을 받지 않는다(`animating`). 2.0.25는 웹뷰를 다시 그리지 않으므로
       되먹임(SETTLE_MS)이 필요 없다 — 그 장치와 1px 추적은 없앴다.
    ③ **가로 스와이프 제외**(`Pure.horizontal`, 가로 12dp 이상 + |dx| >= |dy|).
    ④ **전환은 translationY만** — `applyP`가 `Pure.slideY`로 잇는다.
    """
    log("일반 화면 바 두 상태·한 번에 하나 (2.0.24 → 2.0.25)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")

    # ---- ① 데드존·방향·한 번에 하나
    check("데드존 26dp = Pure.DEADZONE_DP (24~28dp)",
          "static final int DEADZONE_DP = 26;" in fb)
    check("한 방향으로 넘었을 때만 방향을 낸다 (Pure.dragDir — 손가락 기준 부호)",
          "static int dragDir(float fingerDy, int deadPx) {" in fb
          and "if (fingerDy >= d) return 1;" in fb and "if (fingerDy <= -d) return -1;" in fb)
    check("이미 그 상태면 바꾸지 않는다 (Pure.shouldToggle)",
          "static boolean shouldToggle(int dir, boolean shown) {" in fb
          and "if (dir > 0) return !shown;" in fb and "if (dir < 0) return shown;" in fb
          and "Pure.shouldToggle(dir, shown)" in fb)
    check("가로 스와이프는 이 제스처 전체를 무시 (Pure.horizontal + HORIZONTAL_DP 12dp)",
          "static final int HORIZONTAL_DP = 12;" in fb
          and "static boolean horizontal(float dx, float dy, int minPx) {" in fb
          and "Math.abs(dx) >= Math.max(1, minPx) && Math.abs(dx) >= Math.abs(dy)" in fb
          and "horizontal = true;" in fb)
    check("1px 추적·0.5 스냅·되먹임 대기는 없앴다",
          all(x not in fb for x in ("trackProgress", "snapTarget", "SNAP_MS", "SETTLE_MS",
                                     "normalLayout", "normalSliding", "normalGeom")))
    anim = method_body(fb, "animateShown") or ""
    check("전환은 한 번에 하나 — 도는 중이면 받지 않는다",
          "if (animating || shown == show) return;" in anim and "toP = show ? 0f : 1f;" in anim)
    check("전환 시간은 190ms (180~200ms 요청)", "static final int NORMAL_MS = 190;" in fb)
    check("감속 곡선으로 한 번에 (중간에서 멈추지 않는다)",
          "float e = 1f - (1f - t) * (1f - t);" in fb and "a.ui.postDelayed(step, STEP_MS);" in fb)
    check("MainActivity 변경 0줄 (2.0.24·2.0.25 — FullscreenBar 안에서 끝냄)",
          "DEADZONE_DP" not in main and "animateShown" not in main)

    # ---- ② 확인·문서
    check("FullscreenBarCheck가 데드존·방향·가로 제외를 확인",
          "2.0.24" in chk and "FullscreenBar.Pure.dragDir" in chk
          and "FullscreenBar.Pure.shouldToggle" in chk and "FullscreenBar.Pure.horizontal" in chk
          and "FullscreenBar.Pure.DEADZONE_DP" in chk and "FullscreenBar.NORMAL_MS" in chk)
    check("기능 문서가 데드존·가로 제외를 적음",
          "DEADZONE_DP" in docs and "가로 스와이프" in docs)
    rows = re.findall(r"^\| \*\*([\d.]+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "2.0.24"]
    check("VERSIONS 2.0.24 행에 두 상태·데드존을 적음",
          bool(row) and "26dp" in row[0][1], row[0][1][:80] if row else "표 없음")


def check_bar_225():
    """2.0.25 (사용자 녹화 45726): 기본화면도 `⛶`처럼 **웹 화면을 덮는** 막대로

    ① **웹 화면 크기 고정** — 음수 마진으로 웹뷰 높이를 바꾸던 구조를 없애고, 막대만 translationY로 오르내린다.
       화면 떨림·하단 바가 위에서 튀어 내려오던 것·페이지 아래 메뉴가 들썩이던 것이 구조적으로 사라진다.
    ② **상태바 보호** — 상단 막대는 `Pure.topHiddenY`(막대높이 − 상태바높이)만큼만 올라가 띠 밑으로 들어가고,
       그 띠는 `statusGuard`(불투명)가 덮으며 막대보다 **위**(bringToFront)에 있다. 페이지도 상태바 아래에서 시작한다.
    ③ **하단 바 높이 낮추기** — 하단 막대 아래 여백은 `sysInsets[3]`(내비게이션 바 바로 위)뿐이고,
       `⛶`의 `navReserve`도 **지금 보이는 높이**만 쓴다(1.0.129의 '보였을 때의 높이' 예약 제거 — 검은 여백 원인).
    ④ **전환** — 일반 화면 ↔ `⛶`는 모드만 바뀌고 뷰 트리는 그대로다(`enterMode`). 홈·설정 끔이면 원래 자리로 돌아간다.
    """
    log("기본화면 덮기(오버레이) · 하단 바 높이 (2.0.25)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    th = (jd / "ThemeHelper.java").read_text(encoding="utf-8")
    tr = (jd / "Translate.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    docs_vf = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 덮기 구조
    check("막대·진행 막대를 화면 위 층으로 옮긴다 (floatBars)",
          "private void floatBars() {" in fb and "a.mainView.removeView(top);" in fb
          and "a.progress.getParent() == a.rootView" in fb)
    check("보임/숨김은 translationY 하나로 (applyP · Pure.slideY)",
          "private void applyP() {" in fb and "a.topBar.setTranslationY(tyTop);" in fb
          and "a.bottomBar.setTranslationY(tyBottom);" in fb and "int tyTop = Pure.slideY(q, topHiddenPx);" in fb)
    check("웹 화면에는 손대지 않는다 (translationY·마진·크기 변화 없음)",
          "a.web.setTranslationY" not in fb and "a.web.setLayoutParams" not in fb)
    check("모드는 Pure.mode 한 곳 + ThemeHelper가 덮기 여백을 잡는다",
          "static int mode(boolean immersive" in fb
          and "boolean overlayMode() {" in fb
          and "if (a.fullscreenBar != null && a.fullscreenBar.overlayMode()) {" in th)

    # ---- ② 상태바 보호
    check("상단 숨김 거리는 상태바 높이만큼 덜 (시계·배터리 위로 안 나온다)",
          "static int topHiddenY(int barHeightPx, int sysTopPx) {" in fb
          and "return -Math.max(1, Math.max(0, barHeightPx) - Math.max(0, sysTopPx));" in fb)
    check("상태바 띠는 막대보다 위에 (bringToFront)", "statusGuard.bringToFront();" in fb)
    check("덮기에서는 페이지가 상태바 아래에서 시작한다 (mainView 위 여백 = sysInsets[1])",
          "a.mainView.setPadding(a.sysInsets[0], a.sysInsets[1], a.sysInsets[2], a.sysInsets[3]);" in th)

    # ---- ③ 하단 바 높이 (녹화 45726 — 검은 여백)
    check("덮기의 하단 막대 아래 여백 = 내비게이션 바 높이 그대로 (키보드 높이는 제외)",
          "a.bottomBar.setPadding(a.sysInsets[0], 0, a.sysInsets[2], navBarInset);" in th)
    check("⛶의 navReserve는 지금 보이는 높이만 (1.0.129의 '보였을 때' 예약 제거)",
          "static int navReserve(int visibleBottomPx) {" in fb
          and "return Math.max(0, visibleBottomPx);" in fb
          and "navBarInset = FullscreenBar.Pure.navReserve(sys.bottom);" in th
          and "insets.getInsetsIgnoringVisibility(" not in th)
    check("AI·번역 창·읽어주기 줄은 하단 막대 높이만큼 비워 가리지 않게 (setBottomInset)",
          "void setBottomInset(int px) {" in tr
          and "void setBottomInset(int px) {" in (jd / "ReadAloud.java").read_text(encoding="utf-8")
          and "a.translator.setBottomInset(inset);" in fb and "a.reader.setBottomInset(inset);" in fb
          and "int inset = mode == Pure.MODE_NORMAL ? bottomH : 0;" in fb)

    # ---- ④ 전환·확인·문서
    enter = method_body(fb, "enterMode") or ""
    check("일반 화면 ↔ ⛶는 모드만 바꾼다 (뷰 트리는 그대로 · 홈이면 원래 자리로)",
          "if (want == Pure.MODE_NONE) {" in enter and "if (floating) unfloat();" in enter
          and "if (!floating) floatBars();" in enter)
    check("FullscreenBarCheck가 덮기 규칙을 확인 (모드·숨김 거리·상태바)",
          "FullscreenBar.Pure.mode" in chk and "FullscreenBar.Pure.topHiddenY" in chk
          and "FullscreenBar.Pure.bottomHiddenY" in chk and "FullscreenBar.Pure.slideY" in chk
          and "FullscreenBar.Pure.navReserve" in chk)
    check("기능 문서가 2.0.25 덮기·상태바 보호·하단 높이를 적음",
          "2.0.25" in docs and "덮" in docs and "topHiddenY" in docs and "overlayMode" in docs
          and "navReserve" in docs)
    check("video-fullscreen 문서도 2.0.25를 적음", "2.0.25" in docs_vf)
    rows = re.findall(r"^\| \*\*([\d.]+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "2.0.25"]
    check("VERSIONS 2.0.25 행에 덮기·하단 높이·상단 바 개편·광고 스킵을 적음",
          bool(row) and "덮" in row[0][1] and "45726" in row[0][1] and "방패" in row[0][1]
          and "광고" in row[0][1], row[0][1][:100] if row else "표 없음")
    check("README·파일 지도가 2.0.25를 적음", "2.0.25" in readme and "2.0.25" in map_md)
    check("MainActivity 변경 0줄 (2.0.25 덮기는 FullscreenBar·ThemeHelper 안에서)",
          "overlayMode" not in main and "topHiddenY" not in main and "setBottomInset" not in main)




def check_bar_226():
    """2.0.26 (사용자 확정 2·3·4번): ⛶ 자동 숨김 3초→2초 · 일반 화면 숨김 기본 고정 · ⛶ 숨김 토글

    ① `Pure.AUTO_HIDE_MS` 3000 → **2000**
    ② `Prefs.BAR_HIDE_SCROLL` 기본값 **true → false** ("기본은 고정, 더보기에 설정 토글")
    ③ `Prefs.IMMERSIVE_BAR_HIDE`(기본 true) + `더보기 › 앱 설정 › 전체화면에서 위·아래 바 숨기기`(`M_IMM_BAR_HIDE`=39)
       — 끄면 `Pure.mode`가 `MODE_NONE`(자리 차지 고정). 시스템 바 숨김은 `ThemeHelper.syncSystemBars()`가 그대로.
    ④ 하단 바가 지금 보이는 높이를 확장 카드에 알린다(`Pure.bottomVisiblePx` → `ExtensionHub.setBottomInset`).
    """
    log("⛶ 2초 자동 숨김 · 일반 화면 기본 고정 · 전체화면 숨김 토글 (2.0.26)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    pr = (jd / "Prefs.java").read_text(encoding="utf-8")
    md = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    bm = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    th = (jd / "ThemeHelper.java").read_text(encoding="utf-8")
    sc = (jd / "SelfCheck.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① ⛶ 자동 숨김 2초
    check("⛶ 자동 숨김 = 2초 (Pure.AUTO_HIDE_MS = 2000)", "static final int AUTO_HIDE_MS = 2000;" in fb)
    check("FullscreenBarCheck도 2초를 확인", "자동 숨김 = 2초" in chk and "2000, FullscreenBar.Pure.AUTO_HIDE_MS" in chk)

    # ---- ② 일반 화면 숨김 기본 고정
    check("일반 화면 숨김 기본값 = 꺼짐 (Prefs.barHideOnScroll false)",
          "static boolean barHideOnScroll(SharedPreferences p) {" in pr
          and "return p.getBoolean(BAR_HIDE_SCROLL, false);" in pr)
    check("스위치는 그대로 앱 설정에 (기본값을 화면 코드에 박지 않음)",
          "BrowserMenu.M_BAR_HIDE, R.drawable.ic_fullscreen, \"스크롤하면 위·아래 바 숨기기\"" in md
          and "Prefs.barHideOnScroll(a.prefs)" in md)

    # ---- ③ ⛶ 숨김 토글
    check("Prefs에 전체화면 바 숨김 키 + 기본 켜짐 읽기 함수",
          'static final String IMMERSIVE_BAR_HIDE = "immersiveBarHide";' in pr
          and "static boolean immersiveBarHide(SharedPreferences p) {" in pr
          and "return p.getBoolean(IMMERSIVE_BAR_HIDE, true);" in pr)
    check("메뉴 번호는 BrowserMenu 한 곳 (M_IMM_BAR_HIDE = 39)",
          "M_IMM_BAR_HIDE = 39" in bm)
    check("앱 설정에서 두 스위치가 나란히 (일반 화면 바로 아래 전체화면)",
          md.index("M_BAR_HIDE, R.drawable.ic_fullscreen, \"스크롤하면 위·아래 바 숨기기\"")
          < md.index("M_IMM_BAR_HIDE, R.drawable.ic_fullscreen, \"전체화면에서 위·아래 바 숨기기\"")
          and "Prefs.immersiveBarHide(a.prefs)" in md)
    toggle = method_body(md, "handle") or ""
    check("스위치 처리 — 저장하고 FullscreenBar에 알린다 (그 자리에서 다시 정함)",
          "case BrowserMenu.M_IMM_BAR_HIDE:" in toggle
          and "putBoolean(Prefs.IMMERSIVE_BAR_HIDE, on)" in toggle
          and "a.fullscreenBar.onPrefChanged();" in toggle)
    check("⛶여도 설정을 끄면 막대가 자리를 차지한다 (Pure.immersiveActive = ⛶ && 설정)",
          "static boolean immersiveActive(boolean immersive, boolean customView, boolean lifted, boolean prefOn) {" in fb
          and "return active(immersive, customView, lifted) && prefOn;" in fb
          and "if (immersiveActive(immersive, customView, lifted, immersivePrefOn)) return MODE_IMMERSIVE;" in fb)
    check("sync가 두 설정을 함께 넘긴다 (일반 화면·전체화면)",
          "Prefs.barHideOnScroll(a.prefs)," in fb and "Prefs.immersiveBarHide(a.prefs));" in fb)
    check("시스템 바 숨김은 토글과 무관하게 그대로 (ThemeHelper가 video.immersive를 봄)",
          "syncSystemBars()" in th and "videoUiActive()" in th
          and "IMMERSIVE_BAR_HIDE" not in th)

    # ---- ④ 하단 바가 보이는 높이 → 확장 카드
    check("하단 막대가 보이는 높이는 Pure.bottomVisiblePx 한 곳",
          "static int bottomVisiblePx(int barHeightPx, int progress1000) {" in fb
          and "return Math.max(0, h - slideY(progress1000, bottomHiddenY(h)));" in fb)
    check("applyP가 그 값을 확장에 알린다 (값이 바뀔 때만 JS)",
          "pushExtBottom(Pure.bottomVisiblePx(bottomH, q));" in fb
          and "void setBottomInset(int px) {" in (jd / "ExtensionHub.java").read_text(encoding="utf-8")
          and "if (v == bottomPx) return;" in (jd / "ExtensionHub.java").read_text(encoding="utf-8"))
    enter = method_body(fb, "enterMode") or ""
    check("자리를 차지하는 모드로 돌아가면 확장은 0(맨 아래) · ⛶ 제어창 여백도 0으로 되돌린다",
          "pushExtBottom(0);" in enter and "setBarShownInFullscreen(0);" in enter)

    # ---- ⑤ 자가 점검·확인·문서
    check("자가 점검 ④가 새 규칙을 확인 (⛶ 토글·확장 카드 높이)",
          "FullscreenBar.Pure.mode(true, false, false, false, true, false) != FullscreenBar.Pure.MODE_NONE" in sc
          and "FullscreenBar.Pure.bottomVisiblePx(104, 1000) != 0" in sc)
    check("FullscreenBarCheck가 2.0.26을 확인 (토글·보이는 높이)",
          "2.0.26" in chk and "FullscreenBar.Pure.immersiveActive" in chk
          and "FullscreenBar.Pure.bottomVisiblePx" in chk)
    check("MainActivity 변경 0줄 (2.0.26 — FullscreenBar·ExtensionHub 안에서)",
          "IMMERSIVE_BAR_HIDE" not in main and "bottomVisiblePx" not in main)
    check("기능 문서가 2.0.26(2초·기본 고정·토글)을 적음",
          "2.0.26" in docs and "AUTO_HIDE_MS" in docs and "IMMERSIVE_BAR_HIDE" in docs
          and "기본 꺼짐" in docs)
    check("VERSIONS 2.0.26 행에 2초·기본 고정·토글을 적음",
          bool(re.findall(r"^\| \*\*2\.0\.26\*\* \| (.+?) \| ", vers, re.M))
          and "2000" in re.findall(r"^\| \*\*2\.0\.26\*\* \| (.+?) \| ", vers, re.M)[0]
          and "IMMERSIVE_BAR_HIDE" in re.findall(r"^\| \*\*2\.0\.26\*\* \| (.+?) \| ", vers, re.M)[0])
    check("README·파일 지도가 2.0.26을 적음", "2.0.26" in readme and "2.0.26" in map_md)


def check_ext_ytlr_226():
    """2.0.26 (사용자 확정 1번): 유튜브 이중 자막 — 상단 도킹 바 → **하단 툴바 위 카드**(기본) ↔ **떠 있는 팝업**(토글)

    - 페이지를 밀어 내던 옛 CSS(`html{padding-top}`·`#header-bar{top}`)를 없앴다 — 2.0.25의 오버레이 상단 바에 가려졌다.
    - 자리는 앱이 넣는다: `FullscreenBar.applyP` → `ExtensionHub.setBottomInset` → `window.__mybExtBottomPx` → CSS `--dock`.
    - 팝업 토글: `Prefs.EXT_POPUP_PREFIX` + id(기본 꺼짐) → `ExtensionHub.setPopup` → `window.__mybExtPopup_yt_lr`.
    - 접기는 오른쪽 아래 작은 알약, 끄면 `window.__mybExtOff_yt_lr()`가 새 입구까지 정리.
    - 색·모서리·테두리는 앱 토큰(surface·outline·accent…)과 SheetUi(카드 16dp·버튼 14dp)에 맞춘다.
    """
    log("유튜브 이중 자막 카드 — 하단 툴바 위 고정 ↔ 떠 있는 팝업 (2.0.26)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    src = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    pr = (jd / "Prefs.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    # ---- ① 옛 도킹 CSS 제거 · 새 카드
    check("페이지를 밀어 내던 도킹 CSS를 없앴다 (html padding-top · #header-bar top)",
          "padding-top:' + h" not in src and "#header-bar,ytm-mobile-topbar-renderer" not in src
          and "layoutStyle.textContent =\n      (h > 0" not in src)
    check("카드는 화면 위에 떠 있는 둥근 카드 (fixed · 16px · 1px 테두리 · max-width 440)",
          ".card{position:fixed;left:10px;right:10px;bottom:calc(var(--dock) + 8px);max-width:440px;margin:0 auto;" in src
          and "border-radius:16px;" in src and "border:1px solid var(--line);" in src)
    check("자리는 앱이 알려 준다 (__mybExtBottomPx → --dock)",
          "host.style.setProperty('--dock', v + 'px');" in src
          and "window.__mybExtBottomPx = setDock;" in src
          and "bottom:calc(var(--dock) + 8px)" in src)
    check("페이지를 열 때 시작값을 심는다 (__mybExtDock)", "window.__mybExtDock" in src)

    # ---- ② 떠 있는 팝업 토글
    check("팝업 전환 입구 (window.__mybExtPopup_yt_lr)", "window.__mybExtPopup_yt_lr = setPopup;" in src)
    check("팝업일 때만 끌기 손잡이·pointer 이벤트 (화면 밖으로는 안 나감)",
          ".card.pop .grab{display:flex;}" in src and "grab.addEventListener('pointerdown'" in src
          and "function place(x, y) {" in src and "clampNo(" in src)
    check("켜는 순간 지금 자리에서 떼어 낸다 (detachDock · 튀지 않게)", "function detachDock() {" in src
          and "if (onScreen()) detachDock();" in src)
    check("끄면 CSS 고정 자리로 되돌린다 (attachDock)", "function attachDock() {" in src
          and "attachDock();" in src)
    check("ExtensionHub에 팝업 스위치 (기본 꺼짐 · Prefs 저장)",
          'static final String POPUP_TITLE = "떠 있는 팝업으로 보기";' in hub
          and "static String popupKey(String id) {" in hub
          and "Prefs.EXT_POPUP_PREFIX" in hub
          and "getBoolean(Pure.popupKey(id), false)" in hub)
    check("Prefs에 확장 팝업 키 접두어가 있다", 'static final String EXT_POPUP_PREFIX = "ext_popup_";' in pr)
    check("스위치 → 페이지 반영 (setPopup → __mybExtPopup_yt_lr)",
          "void setPopup(String id, boolean on) {" in hub and "Pure.popupJs(id, on)" in hub
          and "window.__mybExtPopup_" in hub)
    check("페이지를 열 때 팝업 여부도 심는다 (__mybExtPopup)", '"window.__mybExtPopup=" + (isPopup(id) ? "1" : "0")' in hub)

    # ---- ③ 접기 · 정리
    check("접기는 오른쪽 아래 작은 알약 (유튜브 이중 자막 · 펼치기)",
          "'유튜브 이중 자막 · 펼치기'" in src and ".mini{position:fixed;right:10px;" in src)
    check("끄면 새 입구까지 정리한다 (teardown)",
          "window.__mybExtPopup_yt_lr = null;" in src and "window.__mybExtBottomPx = null;" in src)

    # ---- ④ 앱 UI와 같은 색·모양
    check("카드 색은 앱 토큰 그대로 (surface·surface_container)",
          "--card:#FFFFFF;--alt:#F6F8FB;" in src and "--card:#12151B;--alt:#191D24;" in src)
    check("테두리·글자·강조색도 앱 토큰 (outline·on_surface·accent)",
          "--line:#E3E7ED;--ink:#101318;--sub:#5F6875;--acc:#1667D9;--accSoft:#E8F0FE;" in src
          and "--line:#2E343D;--ink:#E7EAF0;--sub:#AFB8C6;--acc:#8AB4F8;--accSoft:#223A5E;" in src)
    check("버튼은 14px 알약 (SheetUi.button과 같은 모서리)",
          "border-radius:14px;border:1px solid transparent;background:var(--pill);" in src)

    # ---- ⑤ 앱 쪽 연결·확인·문서
    check("ExtensionHub가 하단 바 높이를 값이 바뀔 때만 넣는다",
          "void setBottomInset(int px) {" in hub and "a.web.evaluateJavascript(js, null);" in hub)
    check("FullscreenBar가 지금 보이는 하단 바 높이를 넘긴다",
          "pushExtBottom(Pure.bottomVisiblePx(bottomH, q));" in fb
          and "a.extensions.setBottomInset(px)" in fb)
    check("MainActivity 변경 0줄", "setBottomInset" not in main and "extPopup" not in main)
    check("웹 테스트가 카드·팝업·접기·정리를 확인 (test_ext_yt_lr_card)",
          "test_ext_yt_lr_card" in web and "ext_yt_lr.js" in web and "__mybExtBottomPx" in web
          and "__mybExtPopup_yt_lr" in web)
    check("기능 문서(youtube)가 2.0.26 카드·팝업을 적음",
          "2.0.26" in docs and "하단 툴바" in docs and "떠 있는 팝업" in docs and "ext_yt_lr.js" in docs)


def _js_code_only(src):
    """JS에서 주석(// … · /* … */)을 뺀 나머지 — 주석에 적힌 'innerHTML 금지' 같은 말에 걸리지 않게."""
    src = re.sub(r'/\*[\s\S]*?\*/', '', src)
    out = []
    for line in src.split('\n'):
        q = None
        cut = len(line)
        i = 0
        while i < len(line):
            ch = line[i]
            if q:
                if ch == '\\':
                    i += 2
                    continue
                if ch == q:
                    q = None
            elif ch in ('"', "'"):
                q = ch
            elif ch == '/' and i + 1 < len(line) and line[i + 1] == '/':
                cut = i
                break
            i += 1
        out.append(line[:cut])
    return '\n'.join(out)


def check_ext_ytlr_228():
    """2.0.28 (사용자 녹화: 유튜브 이중 자막이 실제로 안 뜸): 유튜브의 `require-trusted-types-for 'script'`에서 카드가 살아남게

    m3.youtube.com이 거는 CSP에서 `innerHTML` 대입은 TypeError로 죽고, 그 순간 스크립트 전체가 멈춰
    `host`가 DOM에도 붙기 전에 끝났다(카드가 아예 안 보임). `DOMParser.parseFromString`도 형식과 무관하게
    TrustedHTML 싱크라 XML 자막(srv1) 파싱이 늘 빈 목록이었다.

    - `grab`·`mini`는 `createElement` + `textContent`, 자막 엔티티 복원은 `decodeEntities` 정규식
    - timedtext XML은 DOMParser 없이 태그·속성을 정규식으로 읽는다
    - `ext_yt_lr.js`의 HTML 대입 싱크(innerHTML·outerHTML·insertAdjacentHTML·document.write) 0건,
      DOMParser·createContextualFragment 0건 — HTML 주석은 빼고 본다
    - 웹 테스트 `test_ext_yt_lr_csp`가 CSP 흉내 페이지에서 카드·자막·접기를 확인
    """
    log("유튜브 이중 자막 — Trusted Types에서도 뜨고 자막을 읽는다 (2.0.28)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    src = _js_code_only(raw)
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    common = (ROOT / "tests/web/common.py").read_text(encoding="utf-8")

    # ---- ① HTML 대입 싱크 0건 (주석 제외, 진짜 코드만)
    sinks = [p for p in (r"\.innerHTML\s*=", r"\.outerHTML\s*=", r"insertAdjacentHTML\s*\(",
                         r"document\.write\s*\(", r"DOMParser", r"createContextualFragment",
                         r"\.srcdoc\s*=", r"\beval\s*\(", r"new\s+Function\s*\(")
             if re.search(p, src)]
    check("ext_yt_lr.js에 HTML 대입·DOMParser·eval 싱크가 0건 (유튜브 Trusted Types)", not sinks, sinks)
    check("예전 범인 3곳이 없어졌다 (grab.innerHTML · mini.innerHTML · textarea.innerHTML)",
          "innerHTML" not in src and "textarea" not in src)
    check("파일 머리말에 이 함정을 적어 둔다 (다음 작업자가 다시 넣지 않게)",
          "2.0.28" in raw and "Trusted Types" in raw and "require-trusted-types-for" in raw)

    # ---- ② createElement + textContent 로 바꾼 모양 그대로
    check("끌기 손잡이는 createElement('i')를 appendChild",
          "grab.appendChild(document.createElement('i'));" in src)
    check("접기 알약은 span·b를 createElement + textContent로",
          "var miniTxt = document.createElement('span');" in src and "miniTxt.textContent = '유튜브 이중 자막 · 펼치기';" in src
          and "var miniArrow = document.createElement('b');" in src and "miniArrow.textContent = '▴';" in src
          and "mini.appendChild(miniTxt);" in src and "mini.appendChild(miniArrow);" in src)

    # ---- ③ 엔티티 복원은 순수 함수 (정규식)
    check("엔티티 복원 함수 decodeEntities가 이름 엔티티·10진·16진을 모두 안다",
          "function decodeEntities(text) {" in src and "amp: '&', lt: '<', gt: '>'" in src
          and "#x[0-9a-fA-F]+|#[0-9]+" in src and "String.fromCodePoint" in src)
    check("자막 XML은 DOMParser 없이 정규식으로 읽는다 (srv3 <p> · srv1 <text> 둘 다)",
          "/<p\\b[^>]*>[\\s\\S]*?<\\/p>/g" in src
          and "/<text\\b[^>]*>[\\s\\S]*?<\\/text>/g" in src and "querySelectorAll('text[start]')" not in src)
    check("srv1은 원래처럼 엔티티를 두 번 푼다 (textContent + textarea.innerHTML 대신)",
          "decodeEntities(decodeEntities(stripTags(ts[j])))" in src)

    # ---- ④ 웹 테스트 · 하네스 · 문서
    check("웹 테스트가 진짜 CSP 헤더로 확인한다 (test_ext_yt_lr_csp)",
          "async def test_ext_yt_lr_csp(" in web and "require-trusted-types-for 'script'" in web
          and "test_ext_yt_lr_csp" in web)
    check("흉내 페이지 하네스가 응답 헤더를 붙일 수 있다 (new_page headers · 1.0.9 sent 로 보낸 요청 기록)",
          "async def new_page(browser, pages, headers=None, sent=None):" in common
          and "headers=extra" in common and "sent.append(" in common)
    check("테스트가 CSP가 정말 걸렸는지부터 확인한다 (innerHTML이 막히는지)",
          "TrustedHTML" in web and "enforced" in web)
    check("테스트가 srv3·srv1 자막 줄과 접기·정리를 확인한다",
          "YT_LR_SRV3" in web and "YT_LR_SRV1" in web and "__mybYtCaptionCb" in web)
    check("테스트가 우리 스크립트의 Trusted Types 위반 0건을 확인한다",
          "securitypolicyviolation" in web and "__viol" in web)

    # ---- ⑤ 앱 쪽 변화 없음 · 문서
    check("앱 자바 변화 0줄 (ExtensionHub·MainActivity 그대로 — 페이지 스크립트만)",
          "ext_yt_lr" not in main and "innerHTML" not in hub)
    check("기능 문서(youtube)가 2.0.28 Trusted Types 수정을 적는다",
          "2.0.28" in docs and "Trusted Types" in docs and "require-trusted-types-for" in docs)


def check_ext_ytlr_229():
    """2.0.29 (실기기: 유튜브 이중 자막의 한글·단어 뜻이 429로 빔): 번역 백업 · 🔊 발음 · 실시간 CC 이전/다시 · 남은 TrustedHTML 2곳

    - 번역: 실시간 CC 디바운스(450ms·끝맺음) + 캐시 + 하나씩 220ms, 미리 번역(idx+1·idx+2) 없음
    - 429면 3분 쿨다운 뒤 clients5(clients5.google.com/translate_a/t) → MyMemory 순서로 백업
    - 유튜브 한국어 트랙(tlang=ko)이 있으면 우선, 비면 두 번 더
    - 사전 카드 🔊: phonetics[].audio(mp3) → 기기 TTS(Bridge/ExtensionHub.speak, 확장 켜짐+유튜브일 때만) → speechSynthesis
    - 실시간 CC의 이전·다시·한 문장씩은 liveHistory(문장 + 처음 보인 currentTime)로
    - video_fx.js(svg.innerHTML)·translate_pick.js(layer.innerHTML)를 DOM API로 — 두 파일 HTML 대입 싱크 0건
    """
    log("유튜브 이중 자막 — 번역 429 백업 · 🔊 발음 · 실시간 CC 이전/다시 · TrustedHTML 남은 2곳 (2.0.29)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    src = _js_code_only(raw)
    fx_raw = (JS_DIR / "video_fx.js").read_text(encoding="utf-8")
    fx = _js_code_only(fx_raw)
    tp_raw = (JS_DIR / "translate_pick.js").read_text(encoding="utf-8")
    tp = _js_code_only(tp_raw)
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    bridge = (jd / "Bridge.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    fx_docs = (ROOT / "docs/features/video-fx.md").read_text(encoding="utf-8")
    tp_docs = (ROOT / "docs/features/translate.md").read_text(encoding="utf-8")
    versions = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    # ---- ① 429를 줄인다 (디바운스 · 캐시 · 한 번에 하나)
    check("실시간 CC는 450ms 그대로이거나 끝맺음 기호일 때만 번역한다 (디바운스)",
          "var LIVE_HOLD_MS = 450;" in src and "nowMs() - liveSeenAt >= LIVE_HOLD_MS" in src
          and "SENT_END.test(live.trim())" in src)
    check("미리 번역(idx+1·idx+2)을 없앴다 (429의 큰 몫)",
          "origCues[idx + 1]" not in src and "origCues[idx + 2]" not in src)
    check("같은 문장은 캐시로 다시 부르지 않는다 (transCache·lineCache)",
          "if (transCache[key]) return Promise.resolve(transCache[key]);" in src
          and "if (lineCache[text]) {" in src and "if (linePending[text]) return;" in src)
    check("번역 요청은 한 번에 하나씩 220ms 간격 (queueTrans·TRANS_GAP_MS)",
          "var TRANS_GAP_MS = 220;" in src and "function queueTrans(run) {" in src
          and "Math.max(0, TRANS_GAP_MS - (nowMs() - lastTransAt))" in src)
    check("6초 넘으면 포기한다 (429·먹통에서 카드가 '찾는 중'에 갇히지 않게)",
          "reject(new Error('timeout'))" in src and "window.AbortController" in src)

    # ---- ② 429면 백업 번역 (clients5 → MyMemory), 쿨다운
    alt = src.find("https://clients5.google.com/translate_a/t?client=dict-chrome-ex")
    mem = src.find("https://api.mymemory.translated.net/get?q=")
    check("primary(translate_a/single) 외에 백업 두 곳이 있다 (clients5 · MyMemory)",
          alt > 0 and mem > 0 and alt < mem, (alt, mem))
    check("429면 primary를 3분 쉬고 백업으로 간다 (gtxDownUntil 쿨다운)",
          "var GTX_COOLDOWN_MS = 180000;" in src and "if (t >= gtxDownUntil) {" in src
          and "gtxDownUntil = nowMs() + GTX_COOLDOWN_MS" in src)
    check("순서대로 시도하고 하나라도 되면 쓴다 (runTrans → next)",
          "function runTrans(text, withSenses) {" in src and "if (i < tries.length) return next();" in src)
    check("유튜브 한국어 트랙(tlang=ko)이 1순위 · 비면 2초·4초 간격으로 두 번 더",
          "u.searchParams.set('tlang', 'ko');" in src
          and "if (n < 3) setTimeout(function () { attempt(n + 1); }, 2000 * n);" in src
          and "if (vid !== curVid || koCues.length) return;" in src)
    check("카드 제목이 상태와 곁들임을 나눠 보인다 (statusBase·statusExtra)",
          "var statusBase = '자막';" in src and "if (res.backup) setStatus(null, '백업 번역');" in src)

    # ---- ③ 사전 카드 🔊 발음
    check("dictionaryapi.dev의 phonetics[].audio(mp3)를 함께 저장한다",
          "if (!it.audio) continue;" in src and "/\\.mp3(\\?|$)/i.test(it.audio)" in src
          and "var got = { phonetic: ph, en: def, audio: audio, meanings: meanings };" in src)
    check("사전 카드 발음기호 옆에 🔊 버튼이 있다",
          "var dSay = mkBtn('🔊'" in src and "dTitle.appendChild(dSay);" in src
          and "dSay.title = '발음 듣기';" in src and "dSayAudio = r.audio || '';" in src)
    check("🔊은 mp3 → 구글 번역 TTS → 기기 TTS → speechSynthesis",
          "pronAudio = new Audio(url);" in src and "if (p && p.catch) p.catch(fail);" in src
          and "playGoogleTts" in src and "window.MyBrowser.speak" in src
          and "new SpeechSynthesisUtterance(w)" in src and "u.lang = 'en-US';" in src)
    check("Bridge.speak는 확장이 켜져 있고 유튜브일 때만 통과한다 (격리)",
          "public void speak(final String word)" in bridge
          and "if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;" in bridge
          and "ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)" in bridge)
    check("ExtensionHub가 기기 TTS를 한 번만 만들어 재사용한다",
          "void speak(String word) {" in hub and "new TextToSpeech(a, status ->" in hub
          and "tts.setLanguage(Locale.US);" in hub and "tts.shutdown();" in hub)
    check("MainActivity 0줄 (확장 안에서 끝난다)", "speak" not in main)

    # ---- ④ 실시간 CC 이전·다시·한 문장씩
    check("지나간 실시간 문장과 그 시각을 liveHistory에 남긴다",
          "var liveHistory = [];" in src and "liveHistory.push({ t: text, s: Math.max(0, atSec || 0) });" in src)
    check("'이전'·'다시'가 origCues 없이도 liveHistory로 되돌아간다 (seekTo 한 곳)",
          "function seekTo(sec) {" in src and "function liveIndexFor(text) {" in src
          and "liveHistory.length = i + 1;" in src and "seekTo(liveHistory[i].s);" in src
          and "seekTo(liveHistory[k].s);" in src)
    check("'한 문장씩'이 실시간 CC에서도 문장 끝에서 멈춘다",
          "if (autoPause && v && !v.paused) {" in src and "v.pause();" in src)
    check("영상이 바뀌면 실시간 기록도 새로 시작한다 (loadTracksFor)",
          "liveHistory.length = 0;" in src and "liveShown = '';" in src)

    # ---- ⑤ 남은 TrustedHTML 2곳 (주석 빼고 본다)
    sinks = [p for p in (r"\.innerHTML\s*=", r"\.outerHTML\s*=", r"insertAdjacentHTML\s*\(",
                         r"document\.write\s*\(", r"DOMParser", r"createContextualFragment", r"\.srcdoc\s*=")
             if re.search(p, fx) or re.search(p, tp)]
    check("video_fx.js·translate_pick.js에 HTML 대입·DOMParser 싱크가 0건", not sinks, sinks)
    # 2.0.63: 색감 조절로 바뀌며 SVG 노드는 svgEl(createElementNS 한 곳)로 만든다 — 선명도·그레이드 필터 둘 다
    check("선명도·그레이드 필터는 SVG 네임스페이스 createElementNS로 만든다",
          "var NS = 'http://www.w3.org/2000/svg';" in fx and "document.createElementNS(NS, tag)" in fx
          and "svgEl('feConvolveMatrix'" in fx and "svgEl('feComponentTransfer'" in fx
          and "svg.appendChild(sharp);" in fx and "svg.appendChild(grade);" in fx)
    check("겹친 강조 층은 createDocumentFragment + appendChild로 그린다",
          "document.createDocumentFragment()" in tp and "frag.appendChild(box);" in tp
          and "while (layer.firstChild) layer.removeChild(layer.firstChild);" in tp)

    # ---- ⑥ 웹 테스트 · 문서
    check("웹 테스트 세 가지가 있다 (백업 번역·실시간 CC·Trusted Types)",
          "async def test_ext_yt_lr_backup(" in web and "async def test_ext_yt_lr_live(" in web
          and "async def test_trusted_types_sinks(" in web and "test_ext_yt_lr_backup, test_ext_yt_lr_live," in web
          and "test_ext_yt_lr_say," in web and "test_trusted_types_sinks]" in web)
    check("웹 테스트가 진짜 429를 흉내 내고 clients5 백업을 살려 둔다",
          "status=429" in web and "clients5.google.com" in web and "api.mymemory.translated.net" in web)
    check("기능 문서(youtube)가 2.0.29 429·백업·🔊·liveHistory를 적는다",
          "2.0.29" in docs and "429" in docs and "clients5.google.com" in docs
          and "liveHistory" in docs and "🔊" in docs)
    check("문서가 남은 두 곳(video_fx·translate_pick)을 적는다",
          "2.0.29" in fx_docs and "createElementNS" in fx_docs
          and "2.0.29" in tp_docs and "createDocumentFragment" in tp_docs)
    check("VERSIONS.md에 2.0.29 행이 있다", "2.0.29" in versions and "clients5" in versions)


def check_ext_ytlr_238():
    """2.0.38 (사용자 요청 "유튜브 이중 자막 기능만"): 자막 문장 🔊(앱의 구글 TTS) + 카드 바깥 한 번 톡으로 재생

    - 카드 제어 줄: `이전 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기` — `btnSay`(title·aria-label `자막 문장 발음 듣기`)
    - 🔊은 지금 자막 문장을 `playText` → `MyBrowser.speak` → `ExtensionHub.fetchGtts`(Referer 없는 mp3)로 읽고,
      안내 문구('자막을 불러오는 중…'·'영상의 CC 버튼을 켜면…'·'이 영상에는 자막(CC)이 없어요')는 읽지 않는다
    - 전체화면 네이티브 오버레이 상단 줄 `🔊 문장` → `cmdYt("playLine")` → 같은 길
    - 단어 사전·문장 🔊이 **우리가** 멈춘 영상만 `pausedByExt` — 이미 멈춰 있던 영상은 세우지 않는다
    - `pausedByExt`일 때 카드 바깥 짧은 탭(이동 12px 미만)이면 `v.play()` + `hideDict()` + `ytDictClose`
    - teardown(`__mybExtOff_yt_lr`)이 pointerdown·pointerup·pointercancel·play 리스너를 지운다
    - 손대지 않기로 한 파일(ig_fit·force_zoom·BrowserBars·ThemeHelper·FullscreenBar·VideoControls·
      BrowserWebView·MainActivity)에 2.0.38 흔적이 없다
    """
    log("유튜브 이중 자막 — 자막 문장 🔊 · 카드 바깥 한 번 톡으로 재생 (2.0.38)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    src = _js_code_only(raw)          # 주석은 빼고 본다 (설명 문구에 걸리지 않게)
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    bridge = (jd / "Bridge.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    versions = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    # ---- ① 카드 제어 줄의 🔊
    check("제어 줄 순서 — 이전 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기",
          "ctrls.appendChild(btnKo);" in src and "ctrls.appendChild(btnSay);" in src
          and src.find("ctrls.appendChild(btnKo);") < src.find("ctrls.appendChild(btnSay);")
          < src.find("ctrls.appendChild(btnFold);"))
    check("🔊 버튼은 '자막 문장 발음 듣기' (title·aria-label)",
          "var btnSay = mkBtn('🔊', function () { playLine(); });" in src
          and "btnSay.title = '자막 문장 발음 듣기';" in src
          and "btnSay.setAttribute('aria-label', '자막 문장 발음 듣기');" in src)
    line_body = src.split("function playLine() {")[1].split("\n  }")[0] if "function playLine() {" in src else ""
    check("🔊은 지금 자막 문장을 앱의 구글 TTS로 읽는다 (currentLine → playText)",
          "function currentLine() {" in src and "function playLine() {" in src
          and "pauseForRead();" in line_body and "playText(t);" in line_body)
    check("안내 문구 세 가지는 자막이 아니다 (읽지 않는다)",
          "'자막을 불러오는 중…'" in src and "'영상의 CC 버튼을 켜면 자막이 바로 연동돼요'" in src
          and "'이 영상에는 자막(CC)이 없어요'" in src and "function isGuideLine(t) {" in src
          and "return isGuideLine(t) ? '' : t;" in src)
    check("전체화면 오버레이의 '🔊 문장' → cmdYt(\"playLine\")",
          'bar.addView(fsPill("🔊 문장", v -> cmdYt("playLine", null)));' in hub
          and "else if (cmd === 'playLine') {" in src and src.count("playLine();") >= 2)
    check("단어 🔊(dSay)·영영 풀이 🔊(dSayEn)는 그대로 앱의 구글 TTS로 (playWord·playText)",
          "var dSay = mkBtn('🔊', function () { playWord(dw.textContent, dSayAudio); });" in src
          and "var dSayEn = mkBtn('🔊', function () { playText(de.textContent); });" in src
          and "if (window.MyBrowser && typeof window.MyBrowser.speak === 'function') { speakWord(q); return; }" in src)

    # ---- ② 우리가 멈춘 영상만 pausedByExt
    check("우리가 멈춤 표시는 pausedByExt 한 곳 (이미 멈춰 있으면 세우지 않는다)",
          "var pausedByExt = false;" in src and "function pauseForRead() {" in src
          and "if (v && !v.paused) {" in src and "pausedByExt = true;" in src)
    render = src.split("function renderOrigWords(sentence) {")[1].split("var lastBridgeSub")[0]
    look_cmd = src.split("cmd === 'lookup'")[1].split("cmd === 'playLine'")[0]
    check("단어 클릭·전체화면 단어 터치가 pauseForRead를 쓴다 (예전 v.pause() 직접 호출 없음)",
          src.count("pauseForRead();") >= 3 and "pauseForRead();" in render and "pauseForRead();" in look_cmd
          and "if (v && !v.paused) v.pause();" not in src)
    check("사용자가 스스로 재생하면(play 이벤트) '우리가 멈춤'은 끝난다",
          "function onDocPlay(e) {" in src and "document.addEventListener('play', onDocPlay, true);" in src
          and "pausedByExt = false;" in src.split("function onDocPlay(e) {")[1].split("}")[0])
    check("우리가 멈춤을 푸는 자리가 모두 있다 (톡·영상 변경·이전/다시·사용자 재생·teardown)",
          src.count("pausedByExt = false;") >= 5)

    # ---- ③ 카드 바깥 한 번 톡 → 바로 재생
    check("짧은 탭 판정 — 이동 12px 미만(TAP_SLOP)만 재생",
          "var TAP_SLOP = 12;" in src and "function onDocDown(e) {" in src and "function onDocUp(e) {" in src
          and "Math.abs(e.clientX - s.x) >= TAP_SLOP || Math.abs(e.clientY - s.y) >= TAP_SLOP" in src)
    check("카드·접기 알약 안쪽 터치는 제외 (composedPath·host 거슬러 보기)",
          "function insideUi(e) {" in src and "e.composedPath ? e.composedPath() : []" in src
          and "if (insideUi(e)) return;" in src)
    check("한 번 톡이면 v.play()로 곧바로 재생 (▶ 두 번 터치 없음)하고 사전 카드도 닫는다",
          "if (v && v.paused) v.play().catch(function () {});" in src
          and "hideDict();\n    closeFsDict();" in src)
    check("전체화면 네이티브 사전 박스도 함께 닫는다 (ytDictClose → ExtensionHub.closeFsDict)",
          "window.MyBrowser.ytDictClose" in src and "void closeFsDict() {" in hub
          and "if (fsDictBox != null) fsDictBox.setVisibility(View.GONE);" in hub
          and "public void ytDictClose() {" in bridge
          and "a.extensions.closeFsDict();" in bridge)
    guard = bridge.split("public void ytDictClose() {")[1].split("}")[0] if "public void ytDictClose() {" in bridge else ""
    check("Bridge.ytDictClose도 확장 켜짐 + 유튜브일 때만 (격리)",
          guard.count("if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;") == 1
          and "matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)" in guard)
    check("닫은 사전 카드는 늦게 온 뜻이 다시 열지 않는다 (dictWanted)",
          "var dictWanted = false;" in src and "dictWanted = false;" in src and "dictWanted = true;" in src
          and "if (dictWanted && dw.textContent === word) showDictResult(word, out);" in src)

    # ---- ④ 끄면 리스너 정리
    check("끄면 pointerdown·pointerup·pointercancel·play 리스너를 모두 지운다",
          "document.removeEventListener('pointerdown', onDocDown, true);" in src
          and "document.removeEventListener('pointerup', onDocUp, true);" in src
          and "document.removeEventListener('pointercancel', onDocCancel, true);" in src
          and "document.removeEventListener('play', onDocPlay, true);" in src)

    # ---- ⑤ 손대지 않기로 한 파일 (2.0.38 흔적 0)
    untouched = ["BrowserBars.java", "ThemeHelper.java", "FullscreenBar.java", "VideoControls.java",
                 "BrowserWebView.java"]
    marks = [f for f in untouched if "2.0.38" in (jd / f).read_text(encoding="utf-8")]
    check("이중 자막 밖 파일(BrowserBars·ThemeHelper·FullscreenBar·VideoControls·BrowserWebView)에 2.0.38 흔적 0",
          not marks, marks)
    check("MainActivity 0줄 (ytDictClose·pausedByExt 없음)",
          "ytDictClose" not in main and "pausedByExt" not in main)
    for name in ("ig_fit.js", "force_zoom.js"):
        check(f"{name}에는 2.0.38 흔적 0 (손대지 않기로 한 파일)",
              "2.0.38" not in (JS_DIR / name).read_text(encoding="utf-8"))

    # ---- ⑥ 웹 테스트 · 문서
    check("웹 테스트가 문장 🔊·한 번 톡을 확인 (test_ext_yt_lr_say)",
          "async def test_ext_yt_lr_say(" in web and "test_ext_yt_lr_say," in web
          and "자막 문장 발음 듣기" in web and "카드 바깥을 한 번 톡 치면 곧바로 재생한다" in web)
    check("VERSIONS에 2.0.38 행이 있다 (문장 🔊·한 번 톡)",
          "2.0.38" in versions and "한 번 톡" in versions and "자막 문장" in versions)
    check("youtube 기능 문서가 2.0.38을 적는다",
          "2.0.38" in docs and "pausedByExt" in docs and "🔊" in docs)


def check_ext_ytlr_239():
    """2.0.39 (사용자 요청 — 추천 묶음 3번·1번·4번 + 자막 버튼): 단어 뜻 3개 · 영영 풀이 한글 해석 · 사전 박스 내부 스크롤 · `다음`

    - 사전: dictionaryapi.dev meanings를 **최대 3개**(품사 + 영영 풀이 + 예문)로, 첫 풀이에는 한글 해석 1줄(`translateText`)
    - 한글 단어 뜻(senses)은 **최대 4개**까지 한 줄에 하나씩(`koSenseList`·`.dml`)
    - 사전 본문(`.dbody`)은 `max-height:156px` · `overflow-y:auto` · `overscroll-behavior:contain` · `touch-action:pan-y`
      — 박스 안 스크롤이 유튜브 페이지로 새지 않고, '한 번 톡' 판정(insideUi)도 그대로다
    - 제어 줄은 `이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기`(7개) — 폴드 커버 344dp용 `@media(max-width:360px)`
    - `다음`: 큐 모드 `origCues[idx + 1]`(마지막 큐는 그대로), 실시간 CC는 `liveFuture`를 한 칸(최신이면 3초 앞)
    - 전체화면 네이티브 오버레이에도 `다음`(`cmdYt("next")`) · 사전 본문은 `fsDictScroll`(최대 116dp) 안에서 스크롤
    - 손대지 않기로 한 파일에 2.0.39 흔적 0 · `MainActivity` 0줄
    """
    log("유튜브 이중 자막 — 단어 뜻 3개 · 영영 풀이 한글 해석 · 사전 박스 스크롤 · 다음 버튼 (2.0.39)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    src = _js_code_only(raw)
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    bridge = (jd / "Bridge.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    versions = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    # ---- ① 단어 뜻 3개 + 영영 풀이 한글 해석
    check("영영 풀이를 최대 3개까지 뽑는다 (품사·풀이·예문)", "meanings.length < 3" in src
          and "meanings.push({ pos: di === 0 ? pos : '', def: one, ex: String(d0.example || '').trim() });" in src
          and "var def = enMeaningText(meanings);" in src)
    check("영영 풀이는 줄바꿈으로 (품사·번호·예문) — de는 pre-wrap(예문 들여쓰기 유지)", "function enMeaningText(list) {" in src
          and "de.style.whiteSpace = 'pre-wrap';" in src and "'   예: ' + m.ex" in src)
    check("한글 단어 뜻은 최대 4개까지 한 줄씩 (koSenseList·.dml)", "function koSenseList(r) {" in src
          and "r.koList.slice(0, 4)" in src and ".dml{font-size:13.5px;" in src
          and "line.className = 'dml';" in src)
    check("첫 영영 풀이의 한글 해석 1줄을 붙인다 (translateText 한 번 · 캐시)", "out.enKo = tr.ko;" in src
          and "translateText(meanings[0].def, false)" in src
          and "dk.textContent = r.enKo ? '영영 뜻 해석: ' + r.enKo : '';" in src)
    check("gtx 단어 뜻은 품사별 최대 3개 (문자열·객체 둘 다)", "Math.min(3, d[1].length)" in src
          and "typeof raw[k] === 'string'" in src and "raw[k].word" in src)

    # ---- ② 사전 박스 내부 스크롤 (뒤 페이지로 새지 않게)
    check("사전 본문(.dbody)에 max-height·overflow-y·overscroll-behavior·touch-action", "'.dbody{margin-top:5px;max-height:156px;overflow-y:auto;overscroll-behavior:contain;'" in src
          and "'-webkit-overflow-scrolling:touch;touch-action:pan-y;}'" in src
          and "'@media(max-height:520px){.dbody{max-height:78px;}}'" in src)
    check("제목·닫기·네이버 사전은 스크롤 밖에 둔다 (dh·df는 dict 직속)", "dict.appendChild(dh);\n  dict.appendChild(dbody);\n  dict.appendChild(df);" in src)
    check("새 단어를 열면 스크롤은 처음부터 (같은 단어 2단계 갱신엔 그대로)", "var sameWord = dw.textContent === word;" in src
          and "if (!sameWord) dbody.scrollTop = 0;" in src)

    # ---- ③ 제어 줄 7개 · 좁은 화면
    check("제어 줄은 이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기", "var btnNext = mkBtn('다음', function () {" in src
          and src.find("ctrls.appendChild(btnPrev);") < src.find("ctrls.appendChild(btnNext);")
          < src.find("ctrls.appendChild(btnRep);") < src.find("ctrls.appendChild(btnPause);"))
    check("폴드 커버(344dp)용 좁은 화면 규칙이 있다 (@media(max-width:360px))",
          "'@media(max-width:360px){'" in src and "'.ctrls{gap:3px;}'" in src
          and "'button,a.pill{padding:0 5px;font-size:10.5px;}'" in src
          and "'button,a.pill{height:28px;padding:0 7px;border-radius:14px;border:1px solid transparent;background:var(--pill);'" in src)

    # ---- ④ 다음 동작 (큐 · 실시간 CC)
    nxt = src.split("var btnNext = mkBtn('다음'")[1].split("var btnRep")[0]
    check("큐 모드: 다음 큐로 (마지막 큐면 그대로)", "seekTo(origCues[nextIdx].s);" in nxt
          and "var nextIdx = idx + 1;" in nxt and "if (idx >= origCues.length - 1) return;" in nxt)
    check("실시간 CC: '이전'으로 되감은 문장(liveFuture)을 한 칸, 최신이면 3초 앞",
          "if (liveFuture.length) {" in nxt and "var nx = liveFuture.shift();" in nxt
          and "var to = v.currentTime + 3;" in nxt and "if (isFinite(v.duration)" in nxt)
    check("'이전'이 잘라 낸 뒤쪽 문장을 liveFuture에 남긴다", "liveFuture = liveHistory.slice(i + 1).concat(liveFuture);" in src)
    check("다시 들은 문장은 liveFuture에서 뺀다 (중복 없음)", "if (liveFuture.length && liveFuture[0].t === text) liveFuture.shift();" in src)
    check("전체화면 명령에 next가 있다 (cmdYt → 다음)", "else if (cmd === 'next') { btnNext.click(); pushNativeSub(); }" in src
          and 'bar.addView(fsPill("다음", v -> cmdYt("next", null)));' in hub)
    check("영상이 바뀌면 liveFuture도 비운다", src.count("liveFuture.length = 0;") >= 2)

    # ---- ⑤ 전체화면 사전도 같은 데이터 (칼로 자르지 않고 스크롤)
    check("전체화면 사전 본문은 fsDictScroll(최대 116dp) 안에서 스크롤", "private ScrollView fsDictScroll;" in hub
          and "fsDictScroll = new ScrollView(a);" in hub and "fsDictBody.setMaxLines(24);" in hub
          and "private void capDictScroll() {" in hub and "int cap = a.dp(116);" in hub)
    check("전체화면 사전도 한글 뜻·영영 풀이를 줄바꿈 그대로 받는다", "String body = (ko == null || ko.isEmpty() ? \"뜻을 찾지 못했어요\" : ko)" in hub
          and "capDictScroll();" in hub)
    check("Bridge.ytDict 서명은 그대로 (앱 경계 변경 없음)", "public void ytDict(final String word, final String phonetic, final String ko, final String en) {" in bridge)

    # ---- ⑥ 손대지 않은 파일 · 문서 · 테스트
    untouched = ["ig_fit.js", "force_zoom.js"]
    marks = [f for f in untouched if "2.0.39" in (JS_DIR / f).read_text(encoding="utf-8")]
    jmarks = [f for f in ("BrowserBars.java", "ThemeHelper.java", "FullscreenBar.java",
                          "VideoControls.java", "BrowserWebView.java")
              if "2.0.39" in (jd / f).read_text(encoding="utf-8")]
    check("이중 자막 밖 파일에 2.0.39 흔적 0 (안티의 다른 기능 그대로)", not marks and not jmarks, (marks, jmarks))
    check("MainActivity 0줄 (btnNext·enKo·fsDictScroll 없음)",
          "fsDictScroll" not in main and "enMeaningText" not in main)
    check("웹 테스트가 사전 3뜻·스크롤·다음·좁은 화면을 확인 (test_ext_yt_lr_239)",
          "async def test_ext_yt_lr_239(" in web and "test_ext_yt_lr_239" in web)
    check("VERSIONS에 2.0.39 행이 있다 (뜻 3개·내부 스크롤·다음)", "2.0.39" in versions
          and ("dbody" in versions or "내부 스크롤" in versions) and "다음" in versions)
    check("youtube 기능 문서가 2.0.39를 적는다", "2.0.39" in docs and ".dbody" in docs
          and "liveFuture" in docs and "btnNext" in docs)


def check_fs_bg_254():
    """2.0.54 — 전체화면인 채로 앱을 나가면 백그라운드 재생이 멈추던 것: 전체화면 틀도 '보이는 중'으로 속인다"""
    log("전체화면에서 나가도 백그라운드 재생 (2.0.54)")
    src = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoControls.java").read_text(encoding="utf-8")
    m = re.search(r"fullscreen = new FrameLayout\(a\) \{(.*?)\n        \};", src, re.S)
    body = m.group(1) if m else ""
    check("전체화면 틀이 dispatchWindowVisibilityChanged를 바꿔 백그라운드 재생 중엔 VISIBLE로 넘긴다",
          "dispatchWindowVisibilityChanged" in body and "a.bgPlayOn && a.bgAudible()" in body
          and "super.dispatchWindowVisibilityChanged(View.VISIBLE)" in body)


def check_fs_lock_259():
    """2.0.59 — 열쇠를 1초 눌러 잠그는 순간 앱이 꺼지던 것(StackOverflowError): 묶음 옮기기 ↔ 터치 취소 무한 반복"""
    log("화면 잠금 순간 무한 반복 방지 (2.0.59)")
    lock = (ROOT / "app/src/main/java/com/hsh/mybrowser/FsLock.java").read_text(encoding="utf-8")
    lv = (ROOT / "app/src/main/java/com/hsh/mybrowser/FsLevels.java").read_text(encoding="utf-8")
    m = re.search(r"key\.setOnTouchListener\(\(v, e\) -> \{(.*?)\n        \}\);", lock, re.S)
    body = m.group(1) if m else ""
    check("열쇠 터치 처리 안에서 showControls를 바로 부르지 않는다 (다음 차례로 미룸)",
          body != "" and "vc.showControls();" not in body and "a.ui.post(vc::showControls)" in body)
    check("FsLevels.place는 다시 들어오면 건너뛴다 (placing)",
          "if (group == null || placing) return;" in lv and "placing = false;" in lv)
    check("FsLevels.place는 이미 그 자리면 떼지 않는다",
          "if (group.getParent() == target) {" in lv)


def check_fs_lock_260():
    """2.0.60 — 잠금은 열쇠로 풀 때까지 유지, 잠긴 동안 화면 회전도 고정"""
    log("화면 잠금 유지·회전 고정 (2.0.60)")
    vc = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoControls.java").read_text(encoding="utf-8")
    lock = (ROOT / "app/src/main/java/com/hsh/mybrowser/FsLock.java").read_text(encoding="utf-8")
    check("주소가 바뀌어도(다음 영상) 잠금을 풀지 않는다", "lock.onUrlChanged" not in vc and "sameVideo" not in lock)
    check("영상 화면이 남는 나가기(⛶로 복귀)는 잠금 유지",
          vc.count("if (!returnToImmersive) lock.unlock();") == 1 and "if (!(restoreFullPage && immersive)) lock.unlock();" in vc)
    check("안전망: 영상 화면이 없는데 잠금이 남았으면 풀고 터치를 돌려준다 (갇힘 방지)",
          "if (!vc.videoUiActive()) {" in lock)
    check("잠그면 지금 방향으로 고정, 풀면 잠그기 전 방향",
          "SCREEN_ORIENTATION_LOCKED" in lock and "a.setRequestedOrientation(savedOrientation);" in lock)
    check("나가기의 방향 되돌리기는 잠긴 동안 고정을 깨지 않는다 (wantOrientation)",
          "a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER)" not in vc
          and vc.count("lock.wantOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER)") == 3)


def check_fs_reveal_264():
    """2.0.64 (예약 2번) — 숨은 제어창 자리를 눌러도 버튼이 실행되지 않고, 떼면 보이게만"""
    log("숨은 제어창 버튼이 첫 터치에 눌리지 않게 (2.0.64)")
    bars = (ROOT / "app/src/main/java/com/hsh/mybrowser/BrowserBars.java").read_text(encoding="utf-8")
    vc = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoControls.java").read_text(encoding="utf-8")
    check("숨어 있으면 누를 때 보이게 하지 않고 떼는 순간 보이게만 (revealOnUp)",
          "if (a.video.controlsShown()) a.video.showControls();" in bars and "else revealOnUp = true;" in bars
          and "} else if (act == MotionEvent.ACTION_UP && revealOnUp) {" in bars)
    check("보이는지 판단은 VideoControls.controlsShown 한 곳", "boolean controlsShown() {" in vc)
    check("잠금 손가락 판정(lockConsumes)은 그 뒤에 그대로", bars.index("revealOnUp = true;") < bars.index("a.video.lockConsumes(ev)"))


def check_fs_exit_row_266():
    """2.0.66 — `나가기 ✕`는 제어창 맨 아래 셋째 줄에 혼자 (사용자: 가운데 끼어 엉뚱한 자리)"""
    log("나가기 단추 셋째 줄 혼자 (2.0.66)")
    vc = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoControls.java").read_text(encoding="utf-8")
    lv = (ROOT / "app/src/main/java/com/hsh/mybrowser/FsLevels.java").read_text(encoding="utf-8")
    check("1줄에 나가기가 없다", "row1 = row(aspectBtn, posBtn, rotateBtn);" in vc and "rotateBtn, exitBtn)" not in vc)
    check("셋째 줄 = 나가기 혼자, row2 뒤에 붙임", "exitRow = row(exitBtn);" in vc
          and vc.index("fsControls.addView(row2, r2);") < vc.index("fsControls.addView(exitRow, r3);"))
    check("소리·밝기 묶음이 새 줄로 가면 나가기 줄 위에 끼운다 (나가기는 늘 맨 아래)",
          "levels.place(row1, fsControls, lk, exitRow);" in vc and "controls.indexOfChild(last)" in lv)
    check("잠금 중에는 나가기 줄도 숨김", "exitRow.setVisibility(lk ||" in vc)


def check_fx_save_button_270():
    """2.0.70 — 색감 창 '저장하기'는 늘 붙어 있고 보이기만 바꾼다 (붙였다 뗐다 하면 앱이 꺼진 사고: 2.0.46·2.0.58)"""
    log("색감 창 '저장하기' 버튼 (2.0.70)")
    fx = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoFx.java").read_text(encoding="utf-8")
    check("저장하기는 창을 만들 때 한 번만 붙인다", fx.count("foot.addView(saveBtn") == 1)
    check("떼어 내지 않는다 (removeView 없음)", "removeView(saveBtn" not in fx)
    check("보이기·숨기기는 updateSaveBtn 한 곳에서, 바뀔 때만", "if (saveBtn.getVisibility() != want) saveBtn.setVisibility(want);" in fx)
    check("누를 때 다시 확인 (그사이 지운 칸에 쓰지 않음)", "if (!Pure.saveVisible(lastSlot, slotV, v)) {" in fx)
    check("창이 닫히면 버튼·칸 참조를 놓는다", "saveBtn = null;" in fx and "refreshSlots = null;" in fx)


def check_load_meter_274():
    """2.0.74 — 📊 부하 표시: 기본 꺼짐, 영상 재생 중·앱이 앞일 때만 재고, 글자 뷰는 한 번만 붙인다"""
    log("부하 표시 (2.0.74)")
    lm = (ROOT / "app/src/main/java/com/hsh/mybrowser/LoadMeter.java").read_text(encoding="utf-8")
    ma = (ROOT / "app/src/main/java/com/hsh/mybrowser/MainActivity.java").read_text(encoding="utf-8")
    mg = (ROOT / "app/src/main/java/com/hsh/mybrowser/MenuGrid.java").read_text(encoding="utf-8")
    check("기본 꺼짐", "getBoolean(Prefs.LOAD_METER, false)" in lm)
    check("보일 때 = 켜짐 + 재생 중 + 앞에 있음", "Pure.shown(isOn(), a.mediaPlaying, resumed)" in lm)
    check("뒤로 가면 멈춤 (onPause → stop)", "resumed = false;\n        stop();" in lm)
    check("글자 뷰는 부모가 없을 때만 붙인다 (다시 붙이면 꺼짐 — 2.0.46)",
          "if (label.getParent() == null && a.rootView != null)" in lm and lm.count("rootView.addView(label") == 1
          and "removeView(label" not in lm)
    check("누를 수 없는 글자 (터치는 아래로)", "label.setClickable(false);" in lm)
    check("느린 Debug.getPss 대신 /proc/self/statm", "Debug.getPss()" not in lm and "getProcessMemoryInfo" not in lm and "/proc/self/statm" in lm)
    check("기능 목록에 loadMeter (crashLog 앞)", "tapHighlight, loadMeter, crashLog" in ma)
    check("더보기 바둑판 영상 구역에 '부하 표시' 칸", 'M_LOAD_METER, R.drawable.ic_meter, "부하 표시"' in mg)



def check_sound_fx_275():
    """2.0.75 — 🎵 음장 효과: 공유 소리 통로(audio_hub.js)로 싱크와 충돌 없이, 떼어 내기 쉬운 묶음, 기본 꺼짐"""
    log("음장 효과 + 소리 통로 (2.0.75)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    jsd = ROOT / "app/src/main/assets/js"
    hub = (jsd / "audio_hub.js").read_text(encoding="utf-8")
    sfx = (jsd / "sound_fx.js").read_text(encoding="utf-8")
    avs = (jsd / "av_sync.js").read_text(encoding="utf-8")
    sf = (jd / "SoundFx.java").read_text(encoding="utf-8")
    check("영상 소리를 잡는 곳은 통로 하나뿐 (createMediaElementSource — 두 번 잡으면 오류)",
          hub.count("createMediaElementSource(") == 1 and "createMediaElementSource(" not in avs
          and "createMediaElementSource(" not in sfx)
    check("싱크는 통로의 delay만 쓰고, 통로가 생기면 adopt (누가 먼저 잡든)",
          "A.onLink(adopt)" in avs and "delay: ch.delay" in avs and "A.link(m)" in avs)
    check("음장은 끼움 자리에만 (setInsert), 끄면 null로 빼서 그냥 통과",
          "A.setInsert(chn, g.inG, g.outG)" in sfx and "A.setInsert(chn, null, null)" in sfx)
    check("통로 없이 들어온 음장은 아무것도 안 함 (if (!A) return false)", "if (!A) return false;" in sfx)
    check("무음 방지 safeSrc가 통로에", "function safeSrc(m)" in hub and "skipped[m.currentSrc.slice(0, 80)] = 1" in hub)
    check("기본 꺼짐: 꺼져 있으면 pageScript가 빈 글자",
          'Pure.active(p, k, e) ? Js.AUDIO_HUB + Js.SOUND_FX + Pure.call(p, k, e) : ""' in sf
          and "a.prefs.getInt(Prefs.SOUND_FX, 0)" in sf)
    check("페이지 JS에 HTML 문자열 대입 없음 (Trusted Types)",
          not any(x in hub + sfx for x in ("innerHTML", "outerHTML", "insertAdjacentHTML", "DOMParser", "eval(")))
    for f in ("audio_hub.js", "sound_fx.js"):
        body = (jsd / f).read_text(encoding="utf-8")
        mini = "\n".join(l.strip() for l in body.split("\n") if not l.strip().startswith("//"))
        check(f + " 압축(줄 앞뒤 공백·// 줄 지움) 뒤에도 문법이 그대로 — 여러 줄 문자열 없음", "`" not in body and mini.count("{") == mini.count("}"))
    # 떼어 내기 쉬운 묶음 — SoundFx를 부르는 곳이 정해진 자리뿐
    users = sorted(p.name for p in jd.glob("*.java") if p.name != "SoundFx.java" and "soundFx" in p.read_text(encoding="utf-8"))
    check("SoundFx를 부르는 곳은 MainActivity·VideoControls·MenuGrid·MenuDialogs 뿐 + Prefs 이름 (빼기 쉽게)",
          users == ["MainActivity.java", "MenuDialogs.java", "MenuGrid.java", "Prefs.java", "VideoControls.java"], users)
    check("Js에 통로·음장 등록", 'AUDIO_HUB = read(c, "audio_hub.js")' in (jd / "Js.java").read_text(encoding="utf-8")
          and 'SOUND_FX = read(c, "sound_fx.js")' in (jd / "Js.java").read_text(encoding="utf-8"))



def check_pos_block_sync_278():
    """2.0.78 — 싱크 영상 늦추기 중에는 위치 조절을 막고(안내만), 켜질 때 위치를 원래대로"""
    log("싱크 중 위치 조절 막기 (2.0.78)")
    vc = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoControls.java").read_text(encoding="utf-8")
    av = (ROOT / "app/src/main/java/com/hsh/mybrowser/AvSync.java").read_text(encoding="utf-8")
    check("위치 조절 버튼: 영상 늦추기 중이면 안내만 (열지 않음)",
          "else if (Pure.posBlocked(a.avSync.current())) a.toast(Pure.POS_BLOCKED_MSG);" in vc)
    check("막는 조건은 음수(영상 늦추기)만", "return syncMs < 0;" in vc)
    check("싱크가 영상 늦추기를 보내면 위치를 원래대로 (resetPosForSync)",
          "if (VideoControls.Pure.posBlocked(ms)) a.video.resetPosForSync();" in av)
    body = vc[vc.index("void resetPosForSync()"):vc.index("void applyPos()")]
    check("되돌리기: 위치 조절 닫고 가운데·1배, 이미 기본이면 아무것도 안 보냄 · 비율은 그대로",
          "if (panning) stopPan();" in body and "if (Pure.posDefault(posX, posY, posZ)) return;" in body
          and "aspectMode" not in body and "__mybAR" not in body)
