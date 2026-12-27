"""정적 검사 모듈: core (9개 검사)."""
import re
import shutil
import subprocess
from pathlib import Path

from checks._common import ROOT, JS_DIR, check, log, method_body, _vector_xml, _aapt2_icon_compile, js_guard_names


def check_js_files():
    """Js.java가 읽는 파일이 모두 있고, assets/js의 파일을 모두 읽는지 (없으면 앱에서 조용히 기능이 빠짐)"""
    log("스크립트 파일 목록 (Js.java ↔ assets/js)")
    src = (ROOT / "app/src/main/java/com/hsh/mybrowser/Js.java").read_text(encoding="utf-8")
    loaded = set(re.findall(r'read\(c, "([^"]+)"\)', src))
    files = {f.name for f in JS_DIR.glob("*.js")}
    check("Js.java가 읽는 파일이 모두 있음", loaded <= files, sorted(loaded - files))
    check("assets/js 파일을 모두 Js.java가 읽음", files <= loaded, sorted(files - loaded))

def check_feature_wiring():
    """기능 연결은 MainActivity.features 목록 + Feature 알림으로만 (알림 지점에 도우미를 직접 끼워 넣지 않게)

    큰 파일을 역할별로 나눈 뒤(1.0.87): 화면 조율 도우미(BrowserBars·BrowserWebView·ThemeHelper·PlaybackHelper)는
    기능이 아니므로 features 목록에 없다 (MainActivity가 직접 부름). 페이지 알림 지점은 웹뷰 클라이언트와 함께
    BrowserWebView로 옮겼으므로 두 파일을 함께 검사한다 — 알림 지점의 규칙은 그대로다."""
    log("기능 연결 (Feature 목록)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    ma = (jd / "MainActivity.java").read_text(encoding="utf-8")
    # 화면을 맡는 조율 도우미 (기능 알림을 받지 않는 파일 — MainActivity가 직접 부름)
    collaborators = {"BrowserBars", "BrowserWebView", "ThemeHelper", "PlaybackHelper"}
    # 도우미 = MainActivity 맨 위 필드 "final 클래스 이름 = new 클래스(this);" (들여쓰기 4칸 — 함수 안 지역 변수 제외)
    fields = dict(re.findall(r"^    final (\w+) (\w+) = new \1\(this\);", ma, re.M))  # 클래스 → 이름
    missing = sorted(collaborators - set(fields))
    check("조율 도우미가 모두 MainActivity 필드로 있음", not missing, missing)
    wrong = [c for c in collaborators if "implements Feature" in (jd / (c + ".java")).read_text(encoding="utf-8")]
    check("조율 도우미는 Feature를 구현하지 않음 (알림 목록과 섞이지 않게)", not wrong, wrong)
    helpers = {c: n for c, n in fields.items() if c not in collaborators}
    names = set(helpers.values())
    m = re.search(r"features = Collections\.unmodifiableList\(Arrays\.asList\(([^;]*?)\)\);", ma, re.S)
    listed = [x.strip() for x in m.group(1).split(",")] if m else []
    check("모든 기능 도우미가 features 목록에 있음", names == set(listed) and len(listed) == len(set(listed)),
          sorted(names ^ set(listed)))
    not_impl = [c for c in helpers if "implements Feature" not in (jd / (c + ".java")).read_text(encoding="utf-8")]
    check("모든 기능 도우미가 Feature를 구현함", not not_impl, not_impl)
    # 알림 지점: 목록을 돌며 알림만 (아래 허용 목록 말고는 도우미 직접 부르기 금지)
    allowed = {"onPageStarted": ["reader.ttsActive("], "onMediaState": ["reader.ttsActive("],
               "onShowCustomView": ["video.showCustomView("]}
    points = {
        "MainActivity.java": ["onResume", "onPause", "onConfigurationChanged", "onDestroy", "handleBack",
                              "applyTheme", "injectScripts", "onMediaState", "onVideoUiChanged"],
        "BrowserWebView.java": ["onPageStarted", "onPageFinished", "doUpdateVisitedHistory", "onShowCustomView"],
    }
    bad = []
    for file, ps in points.items():
        src = ma if file == "MainActivity.java" else (jd / file).read_text(encoding="utf-8")
        for p in ps:
            body = method_body(src, p)
            if body is None:
                bad.append(file + ":" + p + ": 함수를 못 찾음")
                continue
            for ok in allowed.get(p, []):
                body = body.replace(ok, "")
            for n in names:
                if re.search(r"(?<![\w.])(?:a\.)?" + n + r"\.", body):
                    bad.append(file + ":" + p + " → " + n)
    check("알림 지점에서 도우미를 직접 부르지 않음", not bad, bad)
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    direct = re.findall(r"a\.(autoScroll)\.", vc)
    check("VideoControls는 다른 기능에 직접 알리지 않음 (a.onVideoUiChanged)", not direct, direct)

def check_docs():
    """작업 안내서: CLAUDE.md는 짧게(12KB 이하), 거기서 건 docs 링크는 실제로 있어야 함, 기능 문서마다 '관련 파일'"""
    log("작업 안내서 (CLAUDE.md · docs/features)")
    md = ROOT / "CLAUDE.md"
    size = len(md.read_bytes())
    check("CLAUDE.md가 12KB 이하 (기능별 내용은 docs/features/로)", size <= 12 * 1024, f"{size} bytes")
    text = md.read_text(encoding="utf-8")
    links = re.findall(r"\]\((docs/[^)#]+)\)", text)
    missing = sorted({l for l in links if not (ROOT / l).exists()})
    check("CLAUDE.md의 docs 링크가 모두 있음", links and not missing, missing)
    feats = sorted((ROOT / "docs/features").glob("*.md"))
    no_rel = [f.name for f in feats if "## 관련 파일" not in f.read_text(encoding="utf-8")]
    check("기능 문서마다 '관련 파일' 목록이 있음", feats and not no_rel, no_rel)
    unlinked = [f.name for f in feats if "docs/features/" + f.name not in text]
    check("기능 문서가 모두 CLAUDE.md에서 링크됨", not unlinked, unlinked)

def check_130():
    """1.0.130 (사용자 요청 — 묶음 업데이트 · 코드 감사 남은 2건)

    ① **음성 검색 사이트명 오인식** — "유튜브에서 넷플릭스 검색해 줘"가 사이트 지정 검색이 아니게 되고
       지금 사이트(유튜브)에서 '유튜브에서 넷플릭스'를 검색하는 확인 창이 떴다. 앞쪽에서 사이트 이름+조사를
       떼어낸 뒤의 검색어에 `isOnlySite`를 걸었기 때문 — `headSite`·`siteSearch`에서는 그 검사를 빼고
       (`q == null || q.isEmpty()`만 막는다) `fill`에는 그대로 둔다.
    ② **제어창 `비율`·`배속`도 선택 목록** — 화질 알약처럼 `PillMenu` 카드 하나에서 한 번에 고른다.
       세 부작용 방지: 목록이 열려 있는 동안 3초 자동 숨김 멈춤(`holdListForList`/`releaseListAfterList`),
       높이 제한·스크롤(`Pure.listHeight` — 화면의 62%, 최소 120dp), 뒤로 가기는 목록부터(`Pure.backStep`).
    ③ **유튜브 간이 바(`yt_bar.js`) 완전 제거** — 파일·`Js.YT_BAR`·`YouTubeBar`·`features` 항목·
       `MainActivity.onVideoControlBar`·`Bridge.setPlaySpeed`·웹 테스트·자가 점검 목록까지.
    ④ **코드 감사 남은 2건** — `isHome`은 정확한 홈 주소(`HomeUrl`), `handleBack`은 단계 순서(`BackOrder`).
    """
    log("1.0.130 묶음 — 음성 검색·제어창 목록·yt_bar 제거·홈/뒤로가기 정리")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc_src = (jd / "VoiceCommand.java").read_text(encoding="utf-8")
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    vq = (jd / "VideoQuality.java").read_text(encoding="utf-8")
    pm = (jd / "PillMenu.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    feat = (jd / "Feature.java").read_text(encoding="utf-8")
    hu = (jd / "HomeUrl.java").read_text(encoding="utf-8")
    bo = (jd / "BackOrder.java").read_text(encoding="utf-8")
    bridge = (jd / "Bridge.java").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    sc = (jd / "SelfCheck.java").read_text(encoding="utf-8")
    hp = (jd / "HomePress.java").read_text(encoding="utf-8")
    hr = (jd / "HomeRestore.java").read_text(encoding="utf-8")
    ps = (jd / "PlaybackSpeed.java").read_text(encoding="utf-8")
    chk_v = (ROOT / "tests/VoiceCommandCheck.java").read_text(encoding="utf-8")
    chk_h = (ROOT / "tests/HomeUrlCheck.java").read_text(encoding="utf-8")
    chk_b = (ROOT / "tests/BackOrderCheck.java").read_text(encoding="utf-8")
    chk_p = (ROOT / "tests/PillMenuCheck.java").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    runner = (ROOT / "tests/run_tests.py").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/features/voice-command.md").read_text(encoding="utf-8")
    docs_y = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    docs_c = (ROOT / "docs/features/core.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 음성 검색: 뒤쪽 검색어에 isOnlySite를 걸지 않는다
    pure = vc_src[vc_src.index("static final class Pure"):]
    head = method_body(pure, "headSite") or ""
    site = method_body(pure, "siteSearch") or ""
    fill = method_body(pure, "fill") or ""
    head_code = re.sub(r"//[^\n]*", "", head)   # 주석에 적힌 설명은 빼고 코드만 본다
    check("headSite는 뒤 검색어에 isOnlySite를 걸지 않는다 (1.0.130)",
          "isOnlySite" not in head_code and "!q.isEmpty()" in head_code, head_code[:300])
    site_code = re.sub(r"//[^\n]*", "", site)
    check("siteSearch도 isOnlySite를 걸지 않는다 — 빈 검색어만 막는다",
          "isOnlySite" not in site_code and "if (q == null || q.isEmpty()) return null;" in site_code,
          site_code[:400])
    check("fill은 그대로 — '네이버에서 검색해 줘'(사이트 이름뿐)는 여전히 검색어 없음",
          "isOnlySite(q)" in fill)
    check("isOnlySite는 남아 있다 (fill·검색어 판단에 쓰임)", "static boolean isOnlySite(String q)" in pure)
    check("VoiceCommandCheck에 회귀 테스트가 있다 (유튜브에서 넷플릭스 검색해 줘)",
          "유튜브에서 넷플릭스 검색해 줘" in chk_v and '"넷플릭스"' in chk_v
          and "네이버에서 다음 검색해 줘" in chk_v)

    # ---- ② 제어창 목록: 비율·배속·화질이 같은 카드 하나
    check("비율 알약은 순환 토글이 아니라 목록을 연다 (openAspectList)",
          'aspectBtn.setOnClickListener(v -> openAspectList());' in vc
          and 'setAspect((aspectMode + 1) % ASPECT_NAMES.length)' not in vc
          and "showAspectDialog" not in vc and "setOnLongClickListener" not in vc)
    check("배속 알약은 목록을 연다 (PlaybackSpeed → a.video.showSpeedList)",
          "pill.setOnClickListener(v -> a.video.showSpeedList());" in ps
          and "Pure.next(current())" not in ps and "setOnLongClickListener" not in ps)
    check("화질도 같은 목록을 쓴다 (vc.list.show / showInfo)",
          "vc.list.show(" in vq and "vc.list.showInfo(" in vq and "SheetUi.cardDialog" not in vq)
    check("목록 카드는 PillMenu 한 곳 (SheetUi.card + cardChoice + scroll)",
          "final class PillMenu {" in pm and "SheetUi.card(a, 24)" in pm
          and "SheetUi.cardChoice(" in pm and "SheetUi.scroll(a, body)" in pm
          and "SheetUi.cardDialog(a, card)" in pm)
    check("목록 이름표는 폴드 전면에서도 한 줄 (ASPECT_LIST·짧은 꼬리)",
          "static final String[] ASPECT_LIST" in vc and "꽉 채우기 · 끝 잘림" in vc
          and "ASPECT_SHORT[aspectMode]" in vc)
    check("세 목록이 만드는 자리: VideoControls.list 하나 (MainActivity 0줄)",
          "final PillMenu list;" in vc and "new PillMenu(a, this::holdListForList, this::releaseListAfterList)" in vc
          and "PillMenu" not in main)
    # ②-1 3초 자동 숨김 멈춤·재시작
    hold = method_body(vc, "holdListForList") or ""
    rel = method_body(vc, "releaseListAfterList") or ""
    check("목록이 열리면 3초 타이머를 멈춘다 (removeCallbacks(hideControls))",
          "a.ui.removeCallbacks(hideControls);" in hold and "listHold = true;" in hold)
    check("목록이 닫히면 3초 타이머를 다시 시작한다 (showControls)",
          "listHold = false;" in rel and "showControls();" in rel)
    check("PillMenu가 열림/닫힘을 그 두 곳으로 알린다 (onOpen·onDismiss → onClose)",
          "if (onOpen != null) onOpen.run();" in pm
          and "d.setOnDismissListener(" in pm and "if (onClose != null) onClose.run();" in pm)
    check("제어창·목록을 통째로 숨길 때는 조용히 닫는다 (closeQuietly — 다시 띄우지 않음)",
          "list.closeQuietly();" in (method_body(vc, "hideVideoControls") or "")
          and "list.closeQuietly();" in (method_body(vc, "hideControlsQuietly") or "")
          and "void closeQuietly() {" in pm and "silent = true;" in pm)
    # ②-2 높이 제한·스크롤
    check("목록 높이는 화면의 62%까지만 · 최소 120dp (Pure.listHeight)",
          "static final float MAX_FRAC = 0.62f;" in pm and "static final int MIN_DP = 120;" in pm
          and "static int listHeight(int contentPx, int fixedPx, int screenPx, int minPx) {" in pm)
    check("높이를 실제로 잡는다 (capHeight → 목록 ScrollView 높이)",
          "if (list != null) capHeight(card, list, 0);" in pm
          and "int want = Pure.listHeight(content, fixed, screen, a.dp(Pure.MIN_DP));" in pm
          and "list.setLayoutParams(lp);" in pm)
    check("폭은 SheetUi.cardDialog(폭 = 화면폭−32dp, 최대 380dp) — 폴드 전면 344dp에서도 안 잘림",
          "Dialog d = SheetUi.cardDialog(a, card);" in pm and "new FrameLayout.LayoutParams(" not in pm)
    check("PillMenuCheck가 높이·✓ 자리를 확인", "PillMenu.Pure.listHeight" in chk_p
          and "가로 화면에서도 최소 120dp" in chk_p)
    # ②-3 뒤로 가기는 목록부터
    check("뒤로 가기: 목록이 열려 있으면 목록부터 닫는다 (Pure.backStep → Pure.BACK_LIST)",
          "static int backStep(boolean listOpen, boolean fullscreen, boolean immersive) {" in vc
          and "if (listOpen) return BACK_LIST;" in vc
          and "case Pure.BACK_LIST:" in (method_body(vc, "onBack") or "")
          and "list.close();" in (method_body(vc, "onBack") or ""))
    check("목록이 떠 있는지 = 타이머를 멈춘 상태이거나 창이 떠 있음 (listOpen)",
          "return listHold || list.open();" in (method_body(vc, "listOpen") or ""))

    # ---- ③ 유튜브 간이 바 완전 제거
    gone = [f for f in ("yt_bar.js",) if (ROOT / "app/src/main/assets/js" / f).exists()]
    check("assets/js/yt_bar.js 없음", not gone, gone)
    check("YouTubeBar.java 없음", not (jd / "YouTubeBar.java").exists())
    check("Js에 YT_BAR 없음 (읽지도 않음)", "YT_BAR" not in js_java and "yt_bar" not in js_java)
    check("MainActivity에 YouTubeBar·ytBar·onVideoControlBar 없음",
          "YouTubeBar" not in main and "ytBar" not in main and "onVideoControlBar" not in main)
    check("features 목록에 ytBar 없음", "ytBar" not in main.split("features = Collections")[1][:800])
    check("VideoControls가 onVideoControlBar를 부르지 않음", "a.onVideoControlBar(" not in vc)
    check("Bridge.setPlaySpeed 없음 (칩 줄의 1×가 없어져 쓰는 곳이 없다)",
          "void setPlaySpeed" not in bridge
          and "setPlaySpeed" not in re.sub(r"//[^\n]*|/\*.*?\*/", "", ps, flags=re.S))
    check("PlaybackSpeed.set이 ytBar를 부르지 않음", "ytBar" not in ps)
    check("자가 점검 핵심 스크립트 목록에 yt_bar 없음",
          '"yt_bar.js"' not in sc and "Js.YT_BAR" not in sc and "CORE_JS.length" in sc)
    check("웹 테스트에서 test_yt_bar·test_yt_bar_inline 삭제",
          "test_yt_bar" not in web and "YT_BAR_PAGE" not in web and "__mybYtBar" not in web)
    check("run_tests.py의 JAVA_GROUPS에 YouTubeBar 없음", "YouTubeBar.java" not in runner)
    check("video_seek.js는 남아 있다 (제어창 −10초·+10초가 쓴다)",
          (JS_DIR / "video_seek.js").exists() and "Js.VIDEO_SEEK" in vc and "VIDEO_SEEK" in js_java)

    # ---- ④ 홈 판별은 정확한 주소 (HomeUrl)
    check("HomeUrl: 정확히 home.html + 쿼리·앵커만 허용 (startsWith 아님)",
          'static final String HOME = "file:///android_asset/home.html";' in hu
          and "return s.substring(0, cut).equals(HOME);" in hu)
    check("MainActivity.isHome은 HomeUrl.isHome 한 줄", (method_body(main, "isHome") or "").strip()
          == "return HomeUrl.isHome(url);")
    check("HOME_URL도 HomeUrl.HOME 한 곳", "static final String HOME_URL = HomeUrl.HOME;" in main)
    check("HomePress.isAsset은 HomeUrl로 (느슨한 검사를 한 곳에만)",
          "return HomeUrl.isAsset(url);" in hp and "startsWith(\"file:///android_asset/\")" not in hp)
    check("HomeRestore.reopenHome은 정확한 홈 주소", "return HomeUrl.isHome(again);" in hr)
    check("HomeUrlCheck가 쿼리·앵커·비슷한 이름·다른 asset을 확인",
          "HomeUrl.isHome" in chk_h and "settings.html" in chk_h and "#grid" in chk_h)
    # ---- ④ 뒤로 가기는 단계 순서 (BackOrder)
    check("Feature에 backStage 기본값 = PANEL", "default int backStage() {" in feat
          and "return BackOrder.PANEL;" in feat)
    check("BackOrder: PANEL → SCREEN 순서 한 곳", "static final int[] STAGES = {PANEL, SCREEN};" in bo
          and "static int[] order(java.util.List<Feature> features) {" in bo)
    check("handleBack은 BackOrder.order(features) 순서대로 묻는다 (창 먼저 → 화면 모드)",
          "for (int i : BackOrder.order(features)) {" in (method_body(main, "handleBack") or "")
          and "if (features.get(i).onBack()) return;" in (method_body(main, "handleBack") or ""))
    check("handleBack 순서: 기능 → 주소창 → 웹 뒤로 가기 → 종료",
          (lambda b: b.index("BackOrder.order(features)") < b.index("urlBar.hasFocus()")
           < b.index("web.canGoBack()") < b.index("finish()"))(method_body(main, "handleBack") or "x"))
    check("화면 모드(VideoControls)만 SCREEN 단계", "public int backStage() {" in vc
          and "return BackOrder.SCREEN;" in vc)
    check("BackOrderCheck가 순서·창 먼저 닫힘을 확인", "BackOrder.order" in chk_b
          and "카드부터 닫힌다" in chk_b)
    check("run_tests.py 표에 새 순수 클래스 셋 (--changed가 정적 검사만 돌리게)",
          all(n in runner for n in ('"HomeUrl.java"', '"BackOrder.java"', '"PillMenu.java"')))

    # ---- 문서
    check("VERSIONS 머리말·구조 요약이 1.0.130을 가리킴",
          "1.0.94 ~ 1.0.130" in vers and "지금 구조 한눈에 (1.0.130)" in vers
          and "1.0.130" in vers.split("## 버전 표")[0])
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.130"]
    check("VERSIONS 1.0.130 행에 네 가지를 적음",
          bool(row) and "isOnlySite" in row[0][1] and "PillMenu" in row[0][1]
          and "yt_bar" in row[0][1] and "HomeUrl" in row[0][1] and "BackOrder" in row[0][1],
          row[0][1][:120] if row else "표 없음")
    check("기능 문서 video-fullscreen이 1.0.130 목록을 적음",
          "1.0.130" in docs and "PillMenu" in docs and "listHeight" in docs and "backStep" in docs)
    check("기능 문서 voice-command가 검색어 오인식 수정을 적음",
          "1.0.130" in docs_v and "isOnlySite" in docs_v and "넷플릭스" in docs_v)
    check("기능 문서 youtube가 칩 줄(yt_bar)을 없앤 것을 적고, 관련 파일·테스트 목록에서도 뺐다",
          "1.0.130" in docs_y and "없앴다" in docs_y
          and "- `YouTubeBar.java`" not in docs_y and "- `assets/js/yt_bar.js`" not in docs_y
          and "test_yt_bar" not in docs_y)
    check("기능 문서 core가 HomeUrl·BackOrder를 적음", "HomeUrl" in docs_c and "BackOrder" in docs_c)
    check("README·파일 지도가 1.0.130을 적음", "1.0.130" in readme and "1.0.130" in map_md)
    check("파일 지도에 PillMenu·HomeUrl·BackOrder 한 줄씩",
          all(("`" + n + ".java`") in map_md for n in ("PillMenu", "HomeUrl", "BackOrder")))
    check("파일 지도에 YouTubeBar가 없다", "YouTubeBar" not in map_md)
    check("README에 유튜브 칩 줄 설명이 없다 (없앤 기능)", "__mybYtBar" not in readme
          and "영상 위쪽 띠(맨 위 30%" not in readme)

def check_stability_4():
    """안정성 4건 (사용자 요청 — 탭 스크롤 복원 · 카드 닫기 터치 · 음성 검색어 · R8 설명)

    ① 탭 전환 스크롤 복원은 **요청한 탭 id + 전체 주소(쿼리·프래그먼트 포함)** 가 모두 같을 때만 한다.
       예전 `onPageFinished`는 `Pure.siteKey`만 비교해 같은 사이트의 **다른** 주소로 리다이렉트돼도
       엉뚱한 위치로 튀었다. 예약(220ms)과 실제 `scrollTo` 직전에 두 번 확인하고, 탭 닫기·새 창·홈에서
       예약을 지운다 — 늦게 살아난 옛 콜백은 단조 증가 번호로 죽는다(`TabManager.Pure.ScrollRestore`).
    ② 열린 탭 카드의 닫기(✕)는 **보이는 아이콘 22dp 그대로**, 손가락이 닿는 영역만 48dp(`CLOSE_HIT_DP`).
       넓힌 곳도 그 탭만 닫고 카드의 나머지는 탭을 바꾸며, 접근성 이름은 "탭 닫기".
    ③ 음성 검색은 동사 뒤 꼬리를 **공손·청유 어미 목록**(`POLITE_ENDINGS`)으로만 자른다. 예전의
       '24자 이내 + 허용 글자 집합'은 "검색어"의 `어`를 어미로 봐서 "서울시 검색어"를 "서울시"로 잘랐다.
    ④ R8 주석이 지금 설정(`minifyEnabled true`·`shrinkResources true`)과 맞는다 — '지금은 쓰지 않는다'가 아니다.
    """
    log("안정성 4건 — 탭 스크롤 복원·카드 닫기 터치·음성 검색어·R8 설명")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    tm = (jd / "TabManager.java").read_text(encoding="utf-8")
    vc = (jd / "VoiceCommand.java").read_text(encoding="utf-8")
    pg = (ROOT / "app/proguard-rules.pro").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    chk_t = (ROOT / "tests/TabManagerCheck.java").read_text(encoding="utf-8")
    chk_v = (ROOT / "tests/VoiceCommandCheck.java").read_text(encoding="utf-8")

    # ---- ① 탭 전환 스크롤 복원: 탭 id + 전체 주소가 모두 같을 때만
    no_c = lambda s: re.sub(r"//[^\n]*", "", s)          # 주석은 코드가 아니다
    check("스크롤 복원 상태는 Pure.ScrollRestore 한 곳", "static final class ScrollRestore" in tm
          and "private final Pure.ScrollRestore scrollRestore" in tm)
    fin = no_c(method_body(tm, "onPageFinished") or "")
    check("onPageFinished는 siteKey가 아니라 탭·전체 주소로 예약한다 (scrollRestore.schedule)",
          "siteKey" not in fin and "scrollRestore.schedule(activeId, url)" in fin, fin[:200])
    sched = no_c(method_body(tm, "schedule") or "")
    apply = no_c(method_body(tm, "apply") or "")
    check("예약할 때 탭 id·전체 주소를 모두 비교한다",
          "pageTabId != reqTab" in sched and "sameUrl(pageUrl, reqUrl)" in sched)
    check("지연 실행 직전에 탭 id·전체 주소를 다시 확인한다",
          "nowTabId == tab" in apply and "sameUrl(nowUrl, url)" in apply)
    check("복원 예약은 전용 scrollTask 하나 (removeCallbacks + postDelayed)",
          "private final Runnable scrollTask = this::applyScrollRestore" in tm
          and "postDelayed(scrollTask, SCROLL_RESTORE_DELAY_MS)" in tm
          and "removeCallbacks(scrollTask)" in tm)
    for m, why in (("newTab", "새 창"), ("closeAll", "모두 닫기")):
        check(f"{why}에서 복원 예약을 지운다", "cancelScrollRestore()" in (method_body(tm, m) or ""))
    close = method_body(tm, "closeTab") or ""
    check("탭을 닫으면 그 탭의 복원 예약을 지운다", "cancelScrollRestore()" in close)
    check("TabManagerCheck가 ① 같은 URL ② 리다이렉트 ③ 전환·닫기 세 경우를 확인",
          "다른 URL" in chk_t and "탭을 바꾸면" in chk_t and "탭을 닫으면" in chk_t)

    # ---- ② 카드 닫기 터치 영역 48dp (보이는 아이콘은 22dp 그대로)
    check("닫기 손가락 영역 48dp·보이는 아이콘 22dp 상수",
          "CLOSE_HIT_DP = 48" in tm and "CLOSE_ICON_DP = 22" in tm
          and "a.dp(CLOSE_HIT_DP)" in tm and "a.dp(CLOSE_ICON_DP)" in tm)
    check("넓힌 영역이 그 탭만 닫는다 (닫기 판에 onClick, 아이콘은 클릭 없음)",
          "xHit.setOnClickListener(v -> closeTab(t.id))" in tm and "xBtn.setClickable(false)" in tm)
    check("닫기 접근성 이름 '탭 닫기'", 'setContentDescription("탭 닫기")' in tm)

    # ---- ③ 음성 검색어: 어미는 목록으로만 판정
    pure_v = vc[vc.index("static final class Pure"):]
    polite = no_c(method_body(pure_v, "isPoliteEnding") or "")
    check("어미 판정은 글자 집합이 아니라 목록 (POLITE_ENDINGS)",
          "POLITE_ENDINGS" in pure_v and "POLITE_ENDINGS" in polite and "allowed" not in polite, polite[:200])
    check("허용 글자 집합 꼬리가 되돌아오지 않았다 (\"어\"·\"창\"을 어미로 보지 않음)",
          "indexOf(tail.charAt" not in vc)
    check("VoiceCommandCheck가 '서울시 검색어' 회귀를 확인",
          "서울시 검색어" in chk_v and "서울시 검색어 검색해 줘" in chk_v and "아이유 검색해 줘" in chk_v)

    # ---- ④ R8 설명은 지금 설정과 맞는다
    head = pg.split("-keepattributes")[0]
    check("R8 주석이 '적용 중' + minifyEnabled true 를 적는다",
          "적용 중" in head and "minifyEnabled true" in head, head[:160])
    check("R8 주석이 '지금은 쓰지 않는다'고 하지 않는다", "지금은 쓰지 않는다" not in pg)
    check("build.gradle release는 minifyEnabled·shrinkResources true (주석 근거)",
          re.search(r"minifyEnabled\s+true", gradle) is not None
          and re.search(r"shrinkResources\s+true", gradle) is not None)
    check("R8 보호 규칙은 그대로 (Bridge·@JavascriptInterface·진입점)",
          "-keep class com.hsh.mybrowser.Bridge { *; }" in pg
          and "@android.webkit.JavascriptInterface <methods>;" in pg
          and "-keep class com.hsh.mybrowser.MainActivity" in pg)


def check_237():
    """2.0.37 — 2.0.35(0b9fc6a)로 되돌리고 **두 가지만** 얹었다.
    ① 하단 8칸의 '이중 자막' 토글 칸 (사용자 지시 — 콘트롤 판넬 버튼만 유지)
    ② 구글 TTS 404 수정 — 앱(Java)이 Referer 없이 받아 MediaPlayer로 재생, 실패하면 기기 TTS 0.9배속.
    ※ 2.0.36에 함께 들어갔던 영상 전환(loadingVid)·teardown 정리·캐시 상한·BrowserWebView try/catch·
      document.hidden은 사용자 지시로 **전부 되돌렸다** — 되살아나지 않았는지도 여기서 확인한다.
    ※ 시스템 바·막대 숨김(ThemeHelper·FullscreenBar·VideoControls)은 손대지 않았다.
    """
    log("2.0.37 — 2.0.35 되돌림 + 하단 8칸 '이중 자막' 칸 + 구글 TTS 404 수정")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    src = "\n".join(l for l in raw.splitlines() if not l.strip().startswith("//"))
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    vc = (jd / "VoiceCommand.java").read_text(encoding="utf-8")
    fit = (jd / "TopBarFit.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    chk_top = (ROOT / "tests/TopBarFitCheck.java").read_text(encoding="utf-8")
    versions = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    yt_docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    core_docs = (ROOT / "docs/features/core.md").read_text(encoding="utf-8")
    mp = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ⓪ 2.0.36 변경은 되돌렸다 (사용자 지시 "너가 수정한 부분 다 삭제")
    check("영상 전환·teardown·캐시 상한·document.hidden은 되돌렸다 (2.0.35 그대로)",
          "var loading = false;" in src and "loadingVid" not in src and "capCache" not in src
          and "document.hidden" not in src and "clearTimers" not in src)
    check("BrowserWebView는 2.0.35 그대로 (dlg.show() 감싸지 않음)",
          "dlg.show();" in bw and "BadTokenException" not in bw)
    check("읽어주기 일시정지(reader.ttsPause)도 넣지 않았다", "ttsPause()" not in hub)

    # ---- ① 하단 8칸의 '이중 자막' 칸
    flat = re.sub(r"\s+", " ", bars)
    m = re.search(r"View\[\] items = \{([^}]*)\}", flat)
    names = [x.strip() for x in m.group(1).split(",")] if m else []
    check("하단 8칸 — 3번째가 '이중 자막' 칸(`a.extensions.buildBottomItem()`)",
          names[:3] == ["a.backItem", "a.fwdItem", "subItem"] and len(names) == 8, names)
    check("뒤로·앞으로·홈은 글자 없이 아이콘만 (labelShown=false)",
          'bottomItem(a.backBtn, "뒤로", false,' in bars
          and 'bottomItem(a.fwdBtn, "앞으로", false,' in bars
          and 'bottomItem(a.homeBtn, "홈", false,' in bars)
    check("마이크도 글자 없이 아이콘만 (VoiceCommand)",
          'a.bars.barItem(R.drawable.ic_mic, "마이크", false,' in vc)
    check("'이중 자막' 칸 = 자막 아이콘 + 두 줄 라벨 (누르면 켜기/끄기)",
          'a.bars.twoLineItem(R.drawable.ic_subtitles, "이중\\n자막", v -> toggleFromBar())' in hub)
    check("두 줄 라벨은 가운데 정렬·2줄 (setMaxLines(2), singleLine 아님)",
          "t.setMaxLines(2);" in bars and "t.setLineSpacing(0, 0.95f);" in bars)
    check("접근성은 라벨 글자 그대로 ('이중 자막') — 줄바꿈은 띄어쓰기로",
          'label.replace("\\n", " ")' in bars)
    check("켜짐/꺼짐 색은 다른 토글 칸과 같다 (BarItem.setTint → barPill·accent)",
          "barItem.setTint(isOn(Pure.EXT_YT_LR), a.accent(), a.color(R.color.on_surface_variant));" in hub)
    check("토글은 확장과 같은 저장값(setOn/isOn) — 확장 기능 창 스위치와 한 곳",
          "setOn(Pure.EXT_YT_LR, on);" in hub and "refreshBarItem();" in hub
          and "refreshBarItem();   // 하단 '이중 자막' 칸과 같은 저장값" in hub)
    check("페이지 이동·복귀·테마에서 칸 색을 저장값에서 다시 읽는다 (onUrlChanged·onResume·onThemeChanged)",
          "public void onUrlChanged(String url) {" in hub and "public void onResume() {" in hub
          and "refreshBarItem();   // ThemeHelper가 라벨 색을 다시 칠한 뒤라" in hub)
    check("아이콘은 새 벡터 하나 (ic_subtitles.xml — 다른 칸 아이콘을 돌려 쓰지 않는다)",
          (ROOT / "app/src/main/res/drawable/ic_subtitles.xml").is_file()
          and 'R.drawable.ic_subtitles' in hub and 'R.drawable.ic_translate' not in hub)
    check("하단 칸 수 8 · 라벨 폭은 칸마다 (TopBarFit)",
          "static final int NAV_COUNT = 8;" in fit and "static boolean navLabelFits(int screenDp, String label) {" in fit
          and 'longest = Math.max(longest, line.length());' in fit)
    check("TopBarFitCheck가 8칸·두 줄 라벨 폭을 확인한다",
          "하단은 8칸" in chk_top and "\"이중\\n자막\"" in chk_top and "두 줄이 30dp 아낀다" in chk_top)
    check("MainActivity 변경 0줄 (칸은 BrowserBars·ExtensionHub 안에서 끝난다)",
          "a.extensions.buildBottomItem()" in bars and "extensions.buildBottomItem()" not in main)

    # ---- ② 구글 TTS 404 수정 (앱이 Referer 없이 받아 MediaPlayer로 재생)
    check("앱이 구글 번역 TTS 주소를 직접 받는다 (translate_tts · GTTS_URL)",
          "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=en&q=" in hub
          and "new URL(GTTS_URL + URLEncoder.encode(w, \"UTF-8\"))" in hub)
    check("Referer를 보내지 않는다 (붙이면 구글 TTS가 404 — User-Agent만)",
          'setRequestProperty("User-Agent"' in hub and '"Referer"' not in hub)
    check("타임아웃 connect 3초 · read 4초 · HTTP 200 아님이면 실패 처리",
          "conn.setConnectTimeout(3000);" in hub and "conn.setReadTimeout(4000);" in hub
          and 'if (code != 200) throw new IOException("HTTP " + code);' in hub)
    check("받은 mp3는 캐시 폴더 임시 파일로 쓰고 짧은 응답(404 본문)은 버린다",
          'new File(a.getCacheDir(), "ytlr_tts_" + seq + ".mp3")' in hub
          and "if (total < 512) throw new IOException(\"too short\");" in hub)
    check("MediaPlayer(prepareAsync)로 재생", "mp.prepareAsync();" in hub
          and "mp.setDataSource(f.getAbsolutePath());" in hub
          and "AudioAttributes.CONTENT_TYPE_SPEECH" in hub)
    check("실패하면 기기 TTS 0.9배속으로 폴백한다 (말을 잃지 않음)",
          "private void fallbackToDeviceTts(int seq) {" in hub and "speakDevice(w);" in hub
          and "tts.setSpeechRate(0.9f);" in hub and "new TextToSpeech(a, status ->" in hub)
    check("새 발음이 오면 이전 다운로드·재생을 즉시 정리한다 (speakSeq)",
          "final int seq = ++speakSeq;" in hub and "cancelGtts();" in hub
          and "if (gttsConn != null) {" in hub and "mp.release();" in hub)
    check("onDestroy에서도 MediaPlayer·임시 파일을 정리한다",
          "public void onDestroy() {" in hub and "cancelGtts();" in hub
          and "tts.shutdown();" in hub)
    check("Bridge.speak 격리 가드는 그대로 (확장 켜짐 + 유튜브일 때만)",
          "if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;" in
          (jd / "Bridge.java").read_text(encoding="utf-8"))
    check("JS는 앱이 있으면 웹뷰 <audio>를 거치지 않고 speakWord(q)로 간다 (playGoogleTts만 수정)",
          "if (window.MyBrowser && typeof window.MyBrowser.speak === 'function') { speakWord(q); return; }" in src
          and "playAudioUrl(gUrl, onFail);" in src)
    check("앱 브리지가 없는 웹 테스트 환경은 예전 <audio> 경로 그대로 (test_ext_yt_lr_backup이 본다)",
          "var gUrl = 'https://translate.google.com/translate_tts" in src
          and "async def test_ext_yt_lr_backup(" in web)

    # ---- 문서
    check("VERSIONS에 2.0.37 행(되돌림 + 두 가지만)이 있다",
          "2.0.37" in versions and "하단 8칸" in versions and "translate_tts" in versions)
    check("youtube 문서가 2.0.37 TTS 수정·칸을 적는다", "2.0.37" in yt_docs and "이중 자막" in yt_docs)
    check("core 문서·파일 지도가 8칸을 적는다",
          "8칸" in core_docs and "8칸" in mp)


def check_syntax():
    """assets/js 문법 검사 (node가 있을 때)"""
    log("문법 검사")
    node = shutil.which("node")
    for f in sorted(JS_DIR.glob("*.js")):
        if node:
            r = subprocess.run([node, "--check", str(f)], capture_output=True, text=True)
            check(f.name, r.returncode == 0, r.stderr.strip()[:200])

def check_cleanup_1097():
    """1.0.97: 구조 정리(다이어트) — 기능·동작은 그대로, 자리만 바뀌었다
    - `BrowserMenu`(963줄) → 팝업 카드·번호 표(BrowserMenu) + 창들·항목 처리(MenuDialogs).
      창 만드는 코드가 다시 BrowserMenu로 돌아가면 둘 다 다시 비대해진다.
    - 검색 주소 만들기는 `SearchUrls.Pure` 한 곳 — 주소창(BrowserBars)·말로 검색(VoiceCommand)·
      말로 추가(VoiceShortcutAdd)가 저마다 문자열을 들고 있지 않다.
    - 한 번도 안 읽던 죽은 코드는 없다(AiAsk.buildButton·ToolsSheet.anyOn·SheetUi.grip)."""
    log("구조 정리 (1.0.97 — BrowserMenu 분리·검색 주소 한 곳·죽은 코드)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    dial = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    check("메뉴 창은 MenuDialogs 한 파일 (BrowserMenu는 카드·번호 표·알림만)",
          "final class MenuDialogs {" in dial and "implements Feature" not in dial
          and "LinearLayout pageBody(" in dial and "private void showChoices(" in dial
          and "LinearLayout pageBody(" not in menu and "showChoices(" not in menu
          and "final MenuDialogs dialogs;" in menu)
    check("항목 처리(handle)는 MenuDialogs — BrowserMenu는 dialogs.handle로 부름",
          "boolean handle(int id)" in dial and "dialogs.handle(id)" in menu
          and "boolean handle(int id)" not in menu)

    s = (jd / "SearchUrls.java").read_text(encoding="utf-8")
    bb = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    vc = (jd / "VoiceCommand.java").read_text(encoding="utf-8")
    vs = (jd / "VoiceShortcutAdd.java").read_text(encoding="utf-8")
    check("검색 주소는 SearchUrls.Pure 한 곳 (주소창·말로 검색·말로 추가가 같은 표를 씀)",
          "static String byEngine(" in s and "static String siteSearch(" in s
          and "static String daumFree(" in s
          and "return SearchUrls.Pure.byEngine(a.engineKey(), q);" in bb
          and "SearchUrls.Pure.siteSearch(" in vc and "SEARCH_URLS" not in vc
          and "SearchUrls.Pure.daumFree(" in vs and "DAUM_SEARCH" not in vs)
    check("순수 확인 SearchUrlsCheck (옛 주소 문자열 그대로)",
          "SearchUrls.Pure.byEngine" in (ROOT / "tests/SearchUrlsCheck.java").read_text(encoding="utf-8"))

    ai = (jd / "AiAsk.java").read_text(encoding="utf-8")
    tools = (jd / "ToolsSheet.java").read_text(encoding="utf-8")
    sheet = (jd / "SheetUi.java").read_text(encoding="utf-8")
    check("죽은 코드 없음 (buildButton·anyOn·grip)",
          "buildButton(" not in ai and "anyOn(" not in tools and "static LinearLayout grip(" not in sheet)
    check("한 번도 안 쓰던 리소스 없음 (ic_folder_add · ic_bg · primary_container)",
          not (ROOT / "app/src/main/res/drawable/ic_folder_add.xml").exists()
          and "ic_bg" not in (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
          and "primary_container" not in (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
          and "primary_container" not in (ROOT / "app/src/main/res/values-night/colors.xml").read_text(encoding="utf-8"))

def check_js_guards_125():
    """1.0.125 (사용자 제보): 유튜브에서 제어창 화질 알약이 '화질'에서 안 바뀐다

    `video_quality.js`의 가드가 `window.__mybQi`였는데, 앱은 유튜브 페이지마다 `yt_quality.js`를
    먼저 넣고(onPageFinished → YouTubeTools) 그 파일이 같은 `__mybQi`를 1로 세운다 → 화질 알약
    스크립트는 `if (window.__mybQi) return;`에서 통째로 건너뛰어져 `__mybQuality`·`__mybQualitySet`가
    아예 정의되지 않았다(유튜브가 아닌 사이트는 yt_quality가 유튜브가 아니라 먼저 return 해서 무사).
    가드를 `__mybVqi`로 옮기고, assets/js 전체에서 가드 이름이 겹치지 않게 회귀 검사를 둔다.
    """
    log("중복 실행 방지 변수(가드) 이름 충돌 (1.0.125)")
    guards = js_guard_names()
    by = {}
    for f, names in guards.items():
        for n in names:
            by.setdefault(n, []).append(f)
    dup = {n: fs for n, fs in by.items() if len(fs) > 1}
    check("가드를 쓰는 스크립트를 다 찾음 (검사가 헛돌지 않게 15개 이상)", len(guards) >= 15, len(guards))
    check("assets/js에서 가드 변수 이름이 파일마다 다름 (겹치면 뒤 스크립트가 통째로 안 돎)", not dup,
          dict(sorted(dup.items())))

    vq = (JS_DIR / "video_quality.js").read_text(encoding="utf-8")
    yq = (JS_DIR / "yt_quality.js").read_text(encoding="utf-8")
    # 주석에는 사고 설명으로 __mybQi가 나오므로 코드만 본다 (// 와 /* */ 주석을 뺀 나머지)
    vq_code = re.sub(r"/\*.*?\*/|//[^\n]*", "", vq, flags=re.S)
    check("video_quality.js 가드는 __mybVqi (yt_quality.js의 __mybQi와 다른 이름)",
          "if (window.__mybVqi) return;" in vq_code and "window.__mybVqi = 1;" in vq_code
          and "__mybQi" not in vq_code)
    check("yt_quality.js는 자기 가드 __mybQi를 그대로 씀 (이름을 바꾸지 않음 — 폰에 남은 상태와 무관하게 안전)",
          "window.__mybQi" in yq and "__mybVqi" not in yq)
    check("화질 알약은 여전히 __mybQuality·__mybQualitySet를 내놓음",
          "window.__mybQuality = report;" in vq and "window.__mybQualitySet = set;" in vq)

    # 앱이 두 스크립트를 넣는 자리: 유튜브 화질 자동 적용(onPageFinished)이 화질 알약보다 먼저다
    yt = (ROOT / "app/src/main/java/com/hsh/mybrowser/YouTubeTools.java").read_text(encoding="utf-8")
    vqual = (ROOT / "app/src/main/java/com/hsh/mybrowser/VideoQuality.java").read_text(encoding="utf-8")
    check("앱은 유튜브 페이지마다 yt_quality.js를 먼저 넣고, 화질 알약은 그 뒤에 넣는다 (충돌이 났던 순서)",
          "Js.YT_QUALITY" in yt and "Js.VIDEO_QUALITY" in vqual)

    # 확인·문서
    web = (ROOT / "tests/web/test_video.py").read_text(encoding="utf-8")
    check("웹 테스트가 yt_quality.js 먼저 → video_quality.js 순서로 넣어 보고 __mybQuality를 확인 (1.0.125)",
          'both = js("yt_quality.js") + Q' in web and "1.0.125" in web and "[1, 1]" in web)
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.125"]
    check("VERSIONS 1.0.125 행에 가드 충돌 수정을 적음",
          bool(row) and "__mybVqi" in row[0][1] and "__mybQi" in row[0][1], row[0][1][:80] if row else "표 없음")
    check("기능 문서가 1.0.125(가드 이름 충돌)를 적음",
          "1.0.125" in docs and "__mybVqi" in docs and "__mybQi" in docs)

def check_self_check_127():
    """1.0.127 (사용자 요청) — 더보기 › 앱 설정 › 자가 점검

    앱 안에서 바로 다섯 가지(+화면 레이아웃)를 점검해 둥근 카드에 `✓/✕`와 `N/6 통과`로 보여 준다.
    ① 홈 바로가기·Bridge ② 핵심 JS 자산·웹뷰 응답 ③ 테마·웹 다크(임시 토글 후 즉시 원복)
    ④ 전체화면 ⛶ 판별·층 참조 ⑤ JS 가드 겹침 ⑥ 화면 레이아웃 맞춤 — 사용자 추가 요청으로
    지금 화면의 실제 widthDp×heightDp·화면 구분(전면/펼친 세로/펼친 가로)과 상단 줄·카드 폭 여유.

    ※ 점검 중 설정을 바꾸는 곳은 웹 다크 저장값 하나뿐이고 같은 함수 안에서 `commit()`으로 되돌린다.
    ※ `MainActivity` 0줄 — `MenuDialogs`가 `SelfCheck.show(a)`를 부르고 결과 카드를 `track`한다.
    """
    log("앱 내 자가 점검 (1.0.127)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    sc = (jd / "SelfCheck.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    dial = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/SelfCheckCheck.java").read_text(encoding="utf-8")
    runner = (ROOT / "tests/run_tests.py").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    menu_doc = (ROOT / "docs/features/menu.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    # ---- ① 앱 설정 맨 아래 줄 → 둥근 카드
    app_body = method_body(dial, "appBody") or ""
    check("앱 설정 목록 맨 아래에 '자가 점검' 줄", "\"자가 점검\"" in app_body
          and app_body.index("\"방문기록·쿠키 지우기\"") < app_body.index("\"자가 점검\""),
          app_body[-300:])
    check("그 줄이 M_SELF_CHECK를 부르고, 번호는 BrowserMenu 한 곳에",
          "BrowserMenu.M_SELF_CHECK" in app_body and "M_SELF_CHECK = 37" in menu)
    handle = method_body(dial, "handle") or ""
    check("handle(M_SELF_CHECK)이 SelfCheck.show(a)를 띄우고 track으로 함께 닫음",
          "case BrowserMenu.M_SELF_CHECK:" in handle and "track(SelfCheck.show(a))" in handle)
    check("결과 카드는 SheetUi.cardDialog 둥근 카드", "SheetUi.cardDialog(a, card)" in sc)
    check("MainActivity 0줄 (기능 목록에도 넣지 않음 — Feature 아님)",
          "SelfCheck" not in main and "implements Feature" not in sc)

    # ---- ② 여섯 항목 + 웹뷰 응답 기다리기 + 임시 토글 원복
    names_body = sc[sc.index("static final String[] NAMES"):]
    names_body = names_body[:names_body.index("};")]
    items = re.findall(r'"([^"]+)"', names_body)
    check("점검 항목 여덟 가지 (기본 여섯 + 탭·확장 + 현재 페이지 실시간 진단)",
          len(items) == 8 and items[0] == "홈 바로가기 · Bridge"
          and items[1] == "핵심 JS 자산 · 웹뷰 실행" and items[2] == "테마 · 웹 다크 모드 연동"
          and items[3] == "전체화면 ⛶ 제어 · 복구" and items[4] == "JS 가드 충돌 점검"
          and items[5] == "화면 레이아웃 맞춤"
          and items[6] == "열린 탭 · 확장 허브"
          and items[7] == "현재 페이지 실시간 진단", items)
    check("핵심 스크립트 5개를 Js가 읽은 글자와 짝지어 확인 (1.0.130: yt_bar.js 제거)",
          all(n in sc for n in ("web_dark.js", "video_quality.js",
                                "yt_unmute.js", "translate_pick.js", "video_speed.js"))
          and all(n in sc for n in ("Js.WEB_DARK", "Js.VIDEO_QUALITY",
                                    "Js.YT_UNMUTE", "Js.TRANSLATE", "Js.VIDEO_SPEED"))
          and '"yt_bar.js"' not in sc and "Js.YT_BAR" not in sc)
    check("웹뷰가 응답하지 않으면 실패로 마무리 (PROBE_TIMEOUT_MS·postDelayed)",
          "PROBE_TIMEOUT_MS = 2500" in sc and "a.ui.postDelayed(" in sc
          and "evaluateJavascript(Pure.PROBE_JS" in sc and "웹뷰 응답 없음" in sc)
    check("웹 다크는 저장값만 잠깐 뒤집었다가 commit으로 즉시 원복 (WebDarkMode.set을 부르지 않음)",
          "putBoolean(Prefs.WEB_DARK, !on).commit()" in sc
          and "putBoolean(Prefs.WEB_DARK, on).commit()" in sc
          and "a.webDark.set(" not in sc and "a.webDark.apply" not in sc)
    check("전체화면 항목은 실제 Pure 규칙 + 지금 층 참조를 봄",
          "fullscreenRules()" in sc and "a.overlay" in sc and "a.topBar" in sc and "a.bottomBar" in sc)

    # ---- ③ 화면 레이아웃 맞춤 (사용자 추가 요청)
    check("지금 화면의 실제 widthDp×heightDp를 잰다 (DisplayMetrics·density)",
          "getDisplayMetrics()" in sc and "m.widthPixels / m.density" in sc
          and "m.heightPixels / m.density" in sc)
    pure = sc[sc.index("static final class Pure {"):]
    check("화면 구분: 전면(좁은 화면)·전면 가로·펼친 세로·펼친 가로",
          all(k in pure for k in ("전면(좁은 화면)", "전면 가로", "펼친 세로", "펼친 가로"))
          and "static String screenKind(int widthDp, int heightDp)" in pure
          and "Math.min(widthDp, heightDp) < WIDE_DP" in pure)
    check("상단 줄은 TopBarFit, 카드 폭은 SheetUi.cardWidth 규칙으로 확인",
          "TopBarFit.fits(screenDp, true)" in pure and "static boolean topBarFits(int screenDp)" in pure
          and "SheetUi.cardWidth(a)" in sc and "static int sheetWidthDp(int screenDp)" in pure
          and "static boolean sheetFits(int screenDp)" in pure)
    check("가장 좁은 폴드 전면 344dp도 함께 본다", "narrowestFits()" in pure
          and "TopBarFit.NARROW_SCREEN_DP" in pure and "Pure.narrowestFits()" in sc)
    check("화면 항목이 카드에 실제 dp 값과 카드 폭을 보여 줌",
          '"×" + h + "dp' in sc and '· 카드 "' in sc)
    check("항목 목록은 카드 안 스크롤 + capCard (전면 가로처럼 짧은 화면에서도 닫기 버튼이 남음)",
          "SheetUi.scroll(a, list)" in sc and "SheetUi.capCard(a, card, listScroll)" in sc)

    # ---- ④ Pure는 안드로이드 없이 돈다 (ClassFormatError 방지)
    check("Pure 안에는 안드로이드 클래스·MainActivity가 없음",
          not re.search(r"android\.|JSONArray|MainActivity|a\.prefs|a\.web\b", pure))

    # ---- ⑤ 테스트·문서
    check("tests/SelfCheckCheck.java가 Pure를 확인", "SelfCheck.Pure" in chk and "1.0.127" in chk
          and "screenKind" in chk and "narrowestFits" in chk)
    check("run_tests.py가 SelfCheck.java를 정적 검사 파일로 알고 있음",
          '"SelfCheck.java"' in runner)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.127"]
    check("VERSIONS 1.0.127 행에 자가 점검·화면 맞춤을 적음",
          bool(row) and "자가 점검" in row[0][1] and "화면" in row[0][1], row[0][1][:80] if row else "표 없음")
    check("VERSIONS 머리말이 1.0.130을 가리킴",
          "1.0.94 ~ 1.0.130" in vers and "지금 구조 한눈에 (1.0.130)" in vers)
    check("파일 지도에 SelfCheck.java 한 줄", "`SelfCheck.java`" in map_md and "1.0.127" in map_md)
    check("기능 문서(menu.md)에 자가 점검 절과 관련 파일", "1.0.127" in menu_doc
          and "자가 점검" in menu_doc and "`SelfCheck.java`" in menu_doc)
    check("README에 자가 점검 한 줄", "자가 점검" in readme and "1.0.127" in readme)


def check_225():
    """2.0.25 (사용자 요청 — 녹화 45726 + "5번도 같이 진행"): 상단 바 개편 · 유튜브 광고 2단계 · 사진 글 터치 번쩍임 · 웹 alert 카드 · 화질 720p 제한

    ① **상단 바**: 방패(🛡)를 빼고 `⇊`·`⛶`를 알약 안 `↻`·`→` 사이로 — `[탭 · 주소 … · ☆ · ↻ · ⇊ · ⛶ · →] · 🌙`.
       광고 차단은 `더보기 › 광고 차단`(M_ADBLOCK)에 그대로. `TopBarFit.fixedDp` = 250dp(방패 34dp가 주소창 몫).
    ② **유튜브 광고 2단계**: 감지 보강(`ytm-ad-overlay` 태그·클래스, `.ytp-ad-module`, 건너뛰기 버튼 — 플레이어 안만,
       피드·홈 제외) + 2회까지 새로고침 → 그 뒤에는 **음소거 + 16배속 + 자동 건너뛰기**, 끝나면 원래 muted·rate 복원.
    ③ **사진 글 터치 번쩍임**: `tap_highlight.js`(새 Feature `TapHighlight`) — 이미지·이미지 링크에만, 전체 요소 아님.
    ④ **웹 alert·confirm**: `BrowserWebView.Chrome`이 `SheetUi.cardDialog` 둥근 카드로, 어떻게 닫혀도 `result` 한 번.
    ⑤ **화질 720p 제한**(2.0.25) — 2.0.63 '화질 색감 조절'로 바꾸며 뺐다(남아 있지 않은지 확인).
    """
    log("2.0.25 묶음 — 상단 바 개편·유튜브 광고 2단계·터치 번쩍임·alert 카드·화질 720p")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    fit = (jd / "TopBarFit.java").read_text(encoding="utf-8")
    ad = (jd / "AdBlock.java").read_text(encoding="utf-8")
    yt_js = (JS_DIR / "yt_ad_reload.js").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    fx = (jd / "VideoFx.java").read_text(encoding="utf-8")
    fx_js = (JS_DIR / "video_fx.js").read_text(encoding="utf-8")
    pr = (jd / "Prefs.java").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    tap = (jd / "TapHighlight.java").read_text(encoding="utf-8")
    tap_js = (JS_DIR / "tap_highlight.js").read_text(encoding="utf-8")
    chk_top = (ROOT / "tests/TopBarFitCheck.java").read_text(encoding="utf-8")
    chk_fx = (ROOT / "tests/VideoFxCheck.java").read_text(encoding="utf-8")
    web_yt = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    web_fx = (ROOT / "tests/web/test_video_fx.py").read_text(encoding="utf-8")
    web_misc = (ROOT / "tests/web/test_misc.py").read_text(encoding="utf-8")
    docs_yt = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    docs_fx = (ROOT / "docs/features/video-fx.md").read_text(encoding="utf-8")
    docs_core = (ROOT / "docs/features/core.md").read_text(encoding="utf-8")
    docs_fb = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")

    # ---- ① 상단 바 개편 (방패 제거 + ⇊·⛶ 알약 안으로)
    check("상단 바에서 방패를 뺐다 (뷰·갱신 함수·배지 모두 없음)",
          "shieldBox" not in bars and "shieldIcon" not in bars and "shieldBadge" not in bars
          and "shieldBox" not in main and "updateShield" not in bars)
    check("광고 차단 기능은 더보기 안에 그대로 (M_ADBLOCK + 방패 창)",
          "M_ADBLOCK = 10" in menu and "toggleRow(M_ADBLOCK, R.drawable.ic_shield" in menu
          and "void showShieldDialog() {" in menu and "case BrowserMenu.M_ADBLOCK:" in (jd / "MenuDialogs.java").read_text(encoding="utf-8"))
    chk = bars[bars.index("a.starBtn = a.shortcuts.buildStarButton();"):]
    order = [chk.find(x) for x in ("a.starBtn", "a.reloadBtn", "a.autoScroll.buildTopButton()",
                                   "a.urlPill.addView(a.fsFab,", "a.urlPill.addView(a.goBox,")]
    check("알약 안 순서 = ☆ · ↻ · ⇊ · ⛶ · → (모두 -1 아님 · 차례대로)",
          all(i >= 0 for i in order) and order == sorted(order), order)
    check("🌙만 알약 밖 (topBar에 webDark)", "a.topBar.addView(a.webDark.buildTopButton()" in bars
          and "a.topBar.addView(a.autoScroll.buildTopButton()" not in bars)
    check("TopBarFit 고정 폭 = 250dp (방패 칸 없음)", "static int fixedDp(boolean shortsChip) {" in fit
          and "SHIELD_DP" not in fit and "AUTO_MARGIN_DP" not in fit)
    check("TopBarFitCheck가 250dp·344dp 주소창 94dp를 확인",
          "TopBarFit.fixedDp(false)" in chk_top and "344 - 250" in chk_top)
    check("applyBarMode가 방패를 만지지 않는다", "shieldBox" not in (method_body(bars, "applyBarMode") or ""))

    # ---- ② 유튜브 광고 새로고침 전용 (2단계 16배속·음소거 제거 — 사용자 요청)
    check("감지 보강 — 모바일 광고 덮개·광고 모듈·건너뛰기 버튼", "ytm-ad-overlay, .ytm-ad-overlay" in yt_js
          and ".ytp-ad-module" in yt_js and ".ytp-skip-ad-button" in yt_js)
    check("플레이어 안 광고만 · 피드/홈은 제외 (태그·클래스 둘 다)",
          "el.closest('.html5-video-player, #movie_player, .html5-video-container')" in yt_js
          and "FEED_NAMES.map(function (n) { return '.' + n; }).join(',')" in yt_js
          and "if (inFeed(el)) continue;" in yt_js)
    check("새로고침 전용 (기본 무제한 · 옵션 켜면 MAX 5 · CONFIRM 1초 · 16배속/음소거 없음)",
          "MAX = 5" in yt_js and "CONFIRM = 1000" in yt_js and "var limitOn = false" in yt_js
          and "if (limitOn && (e.count || 0) >= MAX) {" in yt_js and "notice('limit', e.count || 0); }" in yt_js   # 2.0.80: 제한을 켰을 때만 5번에서 멈춤
          and "window.__mybYtAdLimit = function (x)" in yt_js
          and "playbackRate = SPEED" not in yt_js and "startFx" not in yt_js)
    check("웹 테스트가 감지·새로고침 전용을 확인 (test_yt_ad_reload_no_fx·detect)",
          "test_yt_ad_reload_no_fx" in web_yt and "test_yt_ad_reload_detect" in web_yt)

    # ---- ③ 사진 글 터치 번쩍임
    check("tap_highlight.js가 있고 Js가 읽는다", (JS_DIR / "tap_highlight.js").exists()
          and 'read(c, "tap_highlight.js")' in js_java and "TAP_HIGHLIGHT" in js_java)
    check("TapHighlight는 Feature (파일 하나 = 기능 하나) + features 목록",
          "final class TapHighlight implements Feature {" in tap
          and "final TapHighlight tapHighlight = new TapHighlight(this);" in main
          and "webDark, tapHighlight" in main)   # 2.0.47: 뒤에 crashLog가 붙는다
    check("홈에는 넣지 않는다", "MainActivity.isHome(url) ? \"\" : Js.TAP_HIGHLIGHT" in tap)
    check("이미지·이미지 링크에만 (전체 요소 * 아님) · 규칙 둘로 나눠 :has 무시 대비",
          "-webkit-tap-highlight-color:transparent !important" in tap_js
          and "img,picture,video,canvas,a img" in tap_js and "a:has(img)" in tap_js
          and "*{" not in tap_js)
    check("웹 테스트가 이미지 투명·글 링크 그대로를 확인", "test_tap_highlight" in web_misc
          and "일반 글 링크의 눌림 표시는 그대로" in web_misc)
    check("기능 문서 core가 터치 번쩍임을 적음", "2.0.25" in docs_core and "tap_highlight" in docs_core)

    # ---- ④ 웹 alert·confirm → 둥근 카드
    check("onJsAlert·onJsConfirm을 우리 카드로 (true를 돌려 시스템 창을 막는다)",
          "public boolean onJsAlert(WebView view, String url, String message, JsResult result) {" in bw
          and "public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {" in bw
          and "jsDialog(url, message, false, result);" in bw and "jsDialog(url, message, true, result);" in bw)
    jsd = method_body(bw, "jsDialog") or ""
    check("카드는 SheetUi.cardDialog (폴드 전면에서도 안 잘림)", "SheetUi.cardDialog(a, card)" in jsd
          and "SheetUi.capCard(a, card, sv);" in jsd)
    check("어떻게 닫혀도 result에 한 번만 (answerJs + setOnDismissListener)",
          "private static void answerJs(boolean[] done, JsResult result, boolean ok) {" in bw
          and "if (done[0]) return;" in bw
          and "dlg.setOnDismissListener(x -> answerJs(done, result, false));" in jsd)
    check("확인/취소 버튼이 있다 (confirm = [취소] [확인])",
          "SheetUi.buttons(a, \"취소\", no, \"확인\"" in jsd and "SheetUi.button(a, \"확인\"" in jsd)
    check("기능 문서 core가 alert 카드를 적음", "onJsAlert" in docs_core and "answerJs" in docs_core)

    # ---- ⑤ (2.0.63) 화질 개선의 720p 제한은 '화질 색감 조절'로 바뀌며 뺐다 (사용자: 색감 조절엔 필요 없음)
    check("720p 제한이 남아 있지 않다 (설정·창·JS 모두)", "max720" not in fx and "720p 이하" not in fx
          and "max720" not in fx_js and "function fit(v)" not in fx_js)
    check("VideoFxCheck·웹 테스트가 새 막대(감마·색온도·노이즈)를 확인", "gm" in chk_fx and "test_video_fx_grade" in web_fx)

    # ---- 문서
    check("fullscreen-bar 문서가 2.0.25 덮기를 적음", "2.0.25" in docs_fb and "overlayMode" in docs_fb
          and "topHiddenY" in docs_fb and "navReserve" in docs_fb)


def check_adblock_thread_101():
    """1.0.1 — shouldInterceptRequest(Chrome_IOThread) 스레드 크래시 핫픽스 회귀 감시.

    웹뷰 IO 스레드에서 불리는 shouldInterceptRequest 안에서 view.getUrl() 같은 WebView 메서드를
    부르면 \"A WebView method was called on thread 'Chrome_IOThread'\" 예외로 실행 직후 죽는다.
    발생 페이지는 Referer 헤더 → UI 스레드가 갱신하는 volatile currentUrl 순서로만 얻고,
    백그라운드 광고 목록 적재도 미리 잡은 AssetManager만 쓴다.
    """
    log("1.0.1 광고 차단 웹뷰 스레드 안전성")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    ad = (jd / "AdBlock.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    eng = (jd / "Engine.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    lib_rs = (ROOT / "rust/myb-engine/src/lib.rs").read_text(encoding="utf-8")
    cargo = (ROOT / "rust/myb-engine/Cargo.toml").read_text(encoding="utf-8")
    chk = (ROOT / "tests/AdBlockCheck.java").read_text(encoding="utf-8")

    body = method_body(bw, "shouldInterceptRequest") or ""
    # 주석에 적은 설명("view.getUrl()을 불렀다")은 빼고 실제 코드만 본다
    code = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
    code = re.sub(r"//[^\n]*", "", code)
    check("shouldInterceptRequest가 있다", bool(body))
    check("shouldInterceptRequest 안에서 WebView 인스턴스 메서드를 부르지 않는다 (view. 없음)",
          re.search(r"\bview\s*\.", code) is None,
          re.findall(r".{0,30}\bview\s*\..{0,30}", code)[:3])
    check("발생 페이지는 Referer 헤더 → volatile currentUrl 순서 (view.getUrl() 대체)",
          "request.getRequestHeaders()" in body
          and "AdBlock.Pure.referer(headers)" in body
          and "page = a.currentUrl" in body
          and body.index("AdBlock.Pure.referer") < body.index("a.currentUrl"))
    check("AdBlock.Pure.referer가 Referer/referer 헤더를 대소문자 무시로 읽는다",
          "static String referer(Map<String, String> headers)" in ad
          and 'equalsIgnoreCase("Referer")' in ad
          and "AdBlock.Pure.referer(" in chk)
    check("currentUrl·adblockOn·Engine.state는 volatile",
          re.search(r"\bvolatile\s+String\s+currentUrl\b", main) is not None
          and re.search(r"\bvolatile\s+boolean\s+adblockOn\b", main) is not None
          and re.search(r"\bprivate\s+static\s+volatile\s+int\s+state\b", eng) is not None)
    check("막은 개수는 AtomicInteger (IO 스레드에서 증가해도 안전)",
          "final AtomicInteger blockedOnPage" in ad and "final AtomicInteger blockedTotal" in ad
          and "blockedOnPage.incrementAndGet()" in body and "blockedTotal.incrementAndGet()" in body)
    check("광고 목록 백그라운드 스레드는 미리 잡은 AssetManager만 쓴다 (Activity 닫혀도 안전)",
          "final AssetManager assets = a.getApplicationContext().getAssets();" in ad
          and 'readAsset(assets, "adblock_easylist.txt")' in ad
          and 'readAsset(assets, "list_kr.txt")' in ad
          and "private static String readAsset(AssetManager assets, String name)" in ad)
    check("Rust JNI는 panic을 catch_unwind로 잡고 panic=abort를 쓰지 않는다",
          "catch_unwind" in lib_rs and 'panic = "abort"' not in cargo)
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)


def check_ad_debug_export_102():
    """1.0.2 — 사용자 요청 「광고 데이터 추출」 버튼 회귀 감시.

    광고가 뜰 때 한 번 눌러 ① 기본 정보 ② 최근 요청 300건 링 버퍼 ③ 페이지 DOM 광고 의심 요소를
    한 글(.txt)로 뽑아 클립보드 복사 + 파일 공유. 요청 기록은 shouldInterceptRequest(IO 스레드)가 남기므로
    거기서 WebView 메서드를 부르면 안 되고(1.0.1 핫픽스 유지), 헤더(쿠키·Authorization)는 기록하지 않는다.
    """
    log("1.0.2 광고 데이터 추출 (AdDebugLog·AdDebugExport)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    log_src = (jd / "AdDebugLog.java").read_text(encoding="utf-8")
    exp = (jd / "AdDebugExport.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    dialogs = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    grid = (jd / "MenuGrid.java").read_text(encoding="utf-8")
    img = (jd / "ImageSearch.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/AdDebugCheck.java").read_text(encoding="utf-8")

    body = method_body(bw, "shouldInterceptRequest") or ""
    body_code = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
    body_code = re.sub(r"//[^\n]*", "", body_code)
    log_code = re.sub(r"/\*.*?\*/", "", log_src, flags=re.S)
    log_code = re.sub(r"//[^\n]*", "", log_code)
    exp_code = re.sub(r"/\*.*?\*/", "", exp, flags=re.S)
    exp_code = re.sub(r"//[^\n]*", "", exp_code)
    check("shouldInterceptRequest가 AdDebugLog.record로 모든 요청을 남긴다",
          "AdDebugLog.record(blocked, type, url, host, page, reason);" in body)
    check("shouldInterceptRequest에 view. 메서드가 없고 Referer → currentUrl 순서 그대로",
          re.search(r"\bview\s*\.", body_code) is None
          and "AdBlock.Pure.referer(headers)" in body and "page = a.currentUrl" in body)
    check("광고 차단이 꺼져 있어도 통과로 기록한다", '"광고 차단 꺼짐"' in body and "blocked = false" in body)

    check("AdDebugLog: 링 버퍼 CAP 300 · 잠금(안전) · 헤더 없음",
          "static final int CAP = 300;" in log_src and "synchronized (LOCK)" in log_src
          and "ArrayDeque" in log_src and "if (blocked) blockedCount++;" in log_src)
    check("AdDebugLog.Pure.cleanUrl이 쿼리 값·#조각·아이디:비밀번호를 지운다",
          "static String cleanUrl(String url)" in log_src and "authority.substring(at + 1)" in log_src
          and "query.split(\"&\")" in log_src and "u.indexOf('#')" in log_src)
    check("보고서에 [1] 기본 정보 · [2] 최근 네트워크 요청 · [3] DOM 광고 의심 요소가 있다",
          "[1] 기본 정보" in log_src and "[2] 최근 네트워크 요청" in log_src and "[3] 페이지 DOM 광고 의심 요소" in log_src)
    check("AdDebugLog.Pure에 광고 패턴 판정이 있다 (ad·ads·banner·sponsor·coupang·kakao·adsbygoogle·taboola·criteo·adfit…)",
          "static boolean isAdSuspect(" in log_src and '"adsbygoogle"' in log_src and '"taboola"' in log_src
          and '"adfit"' in log_src and '"coupang"' in log_src and '"googlesyndication"' in log_src)

    check("AdDebugExport: evaluateJavascript로 DOM 스냅샷을 받고 1.5초 뒤에도 그래도 내보낸다",
          "a.web.evaluateJavascript(SNAPSHOT_JS" in exp and "TIMEOUT_MS = 1500" in exp
          and "JSON.stringify(out,null,1)" in exp)
    check("스냅샷은 iframe src·id·class·크기·보임 + 의심 요소 + myb-adblock-css를 담고 80개로 제한",
          "document.getElementsByTagName('iframe')" in exp and "myb-adblock-css" in exp
          and "var MAX=80" in exp and "out.iframes.length<30" in exp
          and "querySelectorAll('script,img,a,div,ins,aside')" in exp)
    check("스냅샷 주소도 값·#조각·아이디:비밀번호를 지운다 (cu())", "function cu(u){" in exp
          and "auth.slice(at+1)" in exp and "u.slice(0,h)" in exp)
    check("내보낼 때 클립보드 복사 + [클립보드 복사]·[파일 저장/공유] 버튼 카드",
          "setPrimaryClip" in exp and '"클립보드 복사"' in exp and '"파일 저장/공유"' in exp
          and "SheetUi.cardDialog" in exp)
    check("파일 공유는 ShareProvider content:// + ACTION_SEND + 읽기 허용",
          "ShareProvider.authority(a)" in exp and "Intent.ACTION_SEND" in exp
          and "FLAG_GRANT_READ_URI_PERMISSION" in exp and "ad-debug-" in exp)
    check("ShareProvider가 .txt를 text/plain으로 내준다", 'case "txt": return "text/plain";' in img)
    check("헤더·쿠키·Authorization을 기록하지 않는다",
          "Authorization" not in log_code and "Cookie" not in log_code and "getRequestHeaders" not in exp_code)

    check("버튼: 더보기 첫 화면 광고 차단 바로 아래 + 바둑판 자주 쓰는 것 + M_ADBLOCK_EXPORT",
          "M_ADBLOCK_EXPORT = 55" in menu
          and "광고 데이터 추출" in menu and "dialogs.pick(M_ADBLOCK_EXPORT)" in menu
          and ("case BrowserMenu.M_ADBLOCK_EXPORT:" in dialogs and "AdDebugExport.start(a);" in dialogs)
          and "open(BrowserMenu.M_ADBLOCK_EXPORT" in grid)
    check("AdDebugCheck 시험 파일이 있다 (링 버퍼·스레드·가림·글 모양)",
          "AdDebugLog.size()" in chk and "AdDebugLog.Pure.cleanUrl" in chk
          and "AdDebugLog.buildReport" in chk)


def check_yt_adblock_103():
    """1.0.3 — 유튜브 자체 광고 경로 차단 · ad.js 빈 스크립트 대체 · yt_ad_scrub.js 회귀 감시.

    2026-12-27 사용자 로그(광고 차단 켜짐)에서 통과하던 유튜브 자체 광고 요청:
      /api/stats/ads · /ytcs/adview · /ytcs/adinteraction · /pagead/ · /s/player/.../ad.js
    광고 차단이 켜져 있을 때만 YtAdBlock(순수 판단)이 막고, ad.js 는 200 OK 빈 JS 스텁으로
    돌려준다(플레이어가 로드를 기다리다 깨지지 않게). 유튜브 페이지에는 yt_ad_scrub.js 를
    따로 넣어 /youtubei/v1/player · get_watch 응답의 광고 칸을 지우고, 광고가 보이는 순간
    음소거·끝으로 이동·건너뛰기/닫기 클릭을 한다. shouldInterceptRequest 에 view. 는 여전히 없다.
    """
    log("1.0.3 유튜브 광고 경로 차단 · ad.js 스텁 · yt_ad_scrub.js")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    yt = (jd / "YtAdBlock.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    ad = (jd / "AdBlock.java").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    exp = (jd / "AdDebugExport.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    scrub = (JS_DIR / "yt_ad_scrub.js").read_text(encoding="utf-8")
    scrub_code = "\n".join(l for l in scrub.split("\n") if not l.strip().startswith("//"))
    chk = (ROOT / "tests/YtAdBlockCheck.java").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    runner = (ROOT / "tests/run_tests.py").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    # ---- YtAdBlock 규칙
    for rule in ["||youtube.com/api/stats/ads", "||youtube.com/ytcs/adview",
                 "||youtube.com/ytcs/adinteraction", "||youtube.com/pagead/"]:
        check("YtAdBlock 규칙 " + rule, rule in yt)
    check("YtAdBlock (1.0.8): ad.js 빈 스텁 제거 (STUB_JS·stubScriptResponse·KIND_AD_SCRIPT 없음)",
          "STUB_JS" not in yt and "stubScriptResponse" not in yt and "KIND_AD_SCRIPT" not in yt
          and 'REASON_AD_SCRIPT_PASS = "통과 · 유튜브 ad.js 원본"' in yt)
    check("YtAdBlock (1.0.8): 서로게이트 200 OK 응답 그대로 (ad_status.js·pagead/id) · youtube.com 하위 도메인만 · /s/player/.../ad.js 판정은 통과용",
          'MIME_JS = "application/javascript"' in yt and '200, "OK"' in yt
          and "WebResourceResponse" in yt and "ByteArrayInputStream" in yt
          and 'h.equals("youtube.com") || h.endsWith(".youtube.com")' in yt
          and 'path.startsWith("/s/player/") && path.endsWith("/ad.js")' in yt)

    # ---- BrowserWebView 배선 (광고 차단 켜짐 + kind 분기 + 스텁 응답 · view. 없음)
    body = method_body(bw, "shouldInterceptRequest") or ""
    code = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
    code = re.sub(r"//[^\n]*", "", code)
    check("shouldInterceptRequest: 광고 차단 켜짐일 때만 YtAdBlock.kind(url)",
          "if (a.adblockOn) {" in body and "int ytKind = YtAdBlock.kind(url);" in body)
    check("shouldInterceptRequest (1.0.8): 광고 경로 차단은 그대로 · ad.js 는 막지 않고 원본 통과 (스텁 없음)",
          "ytKind == YtAdBlock.KIND_AD_PATH" in body
          and "KIND_AD_SCRIPT" not in body and "stubScriptResponse" not in body
          and "else if (YtAdBlock.isPlayerAdScript(url)) {" in body
          and "reason = YtAdBlock.REASON_AD_SCRIPT_PASS;" in body
          and body.index("YtAdBlock.isPlayerAdScript(url)") < body.index("a.adblock.shouldBlock(url, page, type, host)")
          and "if (ytSurrogate != null) return ytSurrogate;" in body
          and 'return new WebResourceResponse("text/plain", "utf-8",' in body)
    check("shouldInterceptRequest에 view. 없음 · Referer → currentUrl 순서 그대로",
          re.search(r"\bview\s*\.", code) is None
          and "AdBlock.Pure.referer(headers)" in body and "page = a.currentUrl" in body)
    check("차단 이유(reason)가 광고 데이터 추출 로그에 남는다",
          "YtAdBlock.REASON_AD_PATH" in body and "YtAdBlock.REASON_AD_SCRIPT_PASS" in body
          and "AdDebugLog.record(blocked, type, url, host, page, reason);" in body)

    # ---- pageScript 주입: 광고 차단 켜짐 + 유튜브 호스트에서만
    ps = method_body(ad, "pageScript") or ""
    check("AdBlock.pageScript: 광고 차단 꺼짐이면 빈 글", 'if (!a.adblockOn) return "";' in ps)
    check("AdBlock.pageScript: 유튜브 호스트일 때만 Js.YT_AD_SCRUB",
          "if (YtAdBlock.isYoutubePage(url)) base += Js.YT_AD_SCRUB;" in ps)
    check("Js.java 가 yt_ad_scrub.js 를 읽는다",
          'YT_AD_SCRUB = read(c, "yt_ad_scrub.js");' in js_java)
    check("광고 데이터 추출 스냅샷이 스크럽 상태(__mybYtAdScrubInfo)를 적는다",
          "__mybYtAdScrubInfo" in exp)

    # ---- yt_ad_scrub.js: 가드·호스트·JSON 스크럽·fetch/XHR·DOM 즉시 넘기기
    check("yt_ad_scrub.js: 중복 주입 가드 + 유튜브 호스트 확인",
          "if (window.__mybYtAdScrub) return;" in scrub and "window.__mybYtAdScrub = 1;" in scrub
          and r"if (!/(^|\.)youtube\.com$/.test(location.hostname)) return;" in scrub)
    check("yt_ad_scrub.js (1.0.9): 요청 레벨 — contentPlaybackContext 요청에 params eAFgAQ · appInstallData 삭제 · lactMilliseconds 보존",
          "var SCRUB_MODE = 'proactive-request+no_ads';" in scrub_code
          and "var ADS_PARAMS = 'eAFgAQ';" in scrub_code
          and "text.indexOf('contentPlaybackContext') < 0" in scrub_code
          and "root.params = ADS_PARAMS;" in scrub_code
          and "root.playerRequest.params = ADS_PARAMS;" in scrub_code
          and "o.playbackContext.params = ADS_PARAMS;" in scrub_code
          and "delete o.context.client.configInfo.appInstallData;" in scrub_code
          and "lactMilliseconds" not in scrub_code)
    check("yt_ad_scrub.js (1.0.9): 응답 키 이름만 치환(no_ads·no_ads_slots·no_ads_player) · adBreak* 보존 · 새 Response 헤더 삭제 · 실패 시 원본",
          '.replace(/"adPlacements"\\s*:/g' in scrub_code and "return '\"no_ads\":';" in scrub_code
          and '.replace(/"adSlots"\\s*:/g' in scrub_code and "return '\"no_ads_slots\":';" in scrub_code
          and '.replace(/"playerAds"\\s*:/g' in scrub_code and "return '\"no_ads_player\":';" in scrub_code
          and "adBreak" not in scrub_code
          and "res.clone().text()" in scrub_code and "new Headers(res.headers)" in scrub_code
          and "h.delete('content-length');" in scrub_code and "h.delete('content-encoding');" in scrub_code
          and "h.delete('transfer-encoding');" in scrub_code
          and "new Response(cleaned.text, { status: res.status, statusText: res.statusText, headers: h })" in scrub_code
          and "if (!cleaned) return res;" in scrub_code
          and ".catch(function () { finish(); return res; });" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): XHR responseText·response 게터(키 이름만) · TextEncoder 훅 · ytInitialPlayerResponse 정리",
          "XMLHttpRequest" in scrub_code and "Object.defineProperty(xhr, 'responseText'" in scrub_code
          and "Object.defineProperty(xhr, 'response'" in scrub_code
          and "attachXhr" in scrub_code and "xhrText" in scrub_code
          and "var nb = patchReqBody(args[0], this.__mybYtAdUrl);" in scrub_code
          and "TextEncoder.prototype.encode = function (str)" in scrub_code
          and "Object.defineProperty(window, 'ytInitialPlayerResponse', {" in scrub_code
          and "function pruneInitial(o, depth)" in scrub_code)
    check("yt_ad_scrub.js: 광고 순간 음소거(원래 muted 복원)·끝 직전(d-0.1) 이동·임시 16배속·건너뛰기/닫기 클릭",
          "ad-showing" in scrub and "ad-interrupting" in scrub and ".ytp-ad-player-overlay" in scrub
          and "restoreMuted()" in scrub and "var target = Math.max(0, d - 0.1);" in scrub
          and "v.currentTime = target;" in scrub and "v.playbackRate = AD_RATE" in scrub
          and "saved[i].video.playbackRate = saved[i].rate" in scrub
          and ".ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-overlay-close-button" in scrub
          and "el.click()" in scrub)
    check("yt_ad_scrub.js: MutationObserver + 광고 중에만 100ms 간격",
          "new MutationObserver(scheduleCheck)" in scrub
          and "var POLL_MS = 100;" in scrub
          and "if (!adTimer) adTimer = setInterval(evaluate, POLL_MS);" in scrub
          and "if (adTimer) { clearInterval(adTimer); adTimer = 0; }" in scrub)
    check("yt_ad_scrub.js: __mybYtAdScrubInfo (다음 로그용)",
          "window.__mybYtAdScrubInfo = function ()" in scrub and "timer: !!adTimer" in scrub)

    # ---- 테스트·버전·문서
    check("YtAdBlockCheck 시험 파일 (4규칙·ad.js 원본 통과 판정·호스트 경계)",
          "YtAdBlock.matchAdPath" in chk and "YtAdBlock.isPlayerAdScript" in chk
          and "||youtube.com/api/stats/ads" in chk and "||youtube.com/pagead/" in chk
          and "YtAdBlock.REASON_AD_SCRIPT_PASS" in chk)
    check("웹 테스트 test_youtube.py 가 yt_ad_scrub.js 를 확인",
          'js("yt_ad_scrub.js")' in web and "test_yt_ad_scrub" in web)
    check("run_tests.py STATIC_ONLY_JAVA 에 YtAdBlock.java", '"YtAdBlock.java"' in runner)
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README 에 1.0.3 설명", "1.0.3" in readme)


def check_yt_adblock_104():
    """1.0.4 — doubleclick 200 OK 서로게이트(ad_status.js·pagead/id) + measurement/follow_on/ 회귀 감시.

    사용자 로그(2026-12-27, m.youtube.com)에서 광고 차단은 100% 동작했지만
    static.doubleclick.net/instream/ad_status.js · googleads.g.doubleclick.net/pagead/id 가
    빈 text/plain 으로 막혀 영상 시작이 4~6초 늦었다(Brave는 지연 없음).
    광고 차단이 켜져 있을 때만, adblock-rust 판정보다 먼저, 200 OK 서로게이트로 돌려준다.
    """
    log("1.0.4 doubleclick 서로게이트(ad_status.js·pagead/id) · measurement/follow_on/")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    yt = (jd / "YtAdBlock.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    chk = (ROOT / "tests/YtAdBlockCheck.java").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs_map = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- YtAdBlock 서로게이트 판정·본문·MIME·헤더
    check("YtAdBlock: 서로게이트 종류 상수 KIND_AD_STATUS·KIND_PAGEAD_ID",
          "static final int KIND_AD_STATUS = 3;" in yt and "static final int KIND_PAGEAD_ID = 4;" in yt)
    check("YtAdBlock: ad_status.js 본문 window.google_ad_status = 1;",
          'static final String AD_STATUS_JS = "window.google_ad_status = 1;\\n";' in yt)
    check("YtAdBlock: pagead/id 본문 {} · application/json",
          'static final String PAGEAD_ID_JSON = "{}";' in yt and 'MIME_JSON = "application/json"' in yt)
    check("YtAdBlock: doubleclick.net 하위 도메인만 (isDoubleclickHost)",
          'h.equals("doubleclick.net") || h.endsWith(".doubleclick.net")' in yt
          and "static boolean isDoubleclickHost(String host)" in yt)
    check("YtAdBlock: /instream/ad_status.js · /pagead/id 판정",
          'equalsOrChild(pathOf(url), "/instream/ad_status.js")' in yt
          and 'equalsOrChild(pathOf(url), "/pagead/id")' in yt
          and "static boolean isAdStatus(String url)" in yt
          and "static boolean isPageadId(String url)" in yt)
    check("YtAdBlock: kind() 가 서로게이트를 광고 경로·ad.js 보다 먼저 본다",
          yt.index("if (isAdStatus(url)) return KIND_AD_STATUS;") < yt.index("if (matchAdPath(url) != null) return KIND_AD_PATH;") if "if (isAdStatus(url)) return KIND_AD_STATUS;" in yt else False)
    check("YtAdBlock: 서로게이트 200 OK 응답 · CORS 헤더(Access-Control-Allow-Origin * · Cache-Control no-store)",
          'new WebResourceResponse(mime, "utf-8", 200, "OK", corsHeaders(), new ByteArrayInputStream(bytes))' in yt
          and 'headers.put("Access-Control-Allow-Origin", "*")' in yt
          and 'headers.put("Cache-Control", "no-store")' in yt
          and "static WebResourceResponse surrogateResponse(int kind)" in yt)
    check("YtAdBlock 차단 이유: 서로게이트 ad_status.js (200 OK) · 서로게이트 pagead/id (200 OK)",
          'REASON_AD_STATUS = "서로게이트 ad_status.js (200 OK)"' in yt
          and 'REASON_PAGEAD_ID = "서로게이트 pagead/id (200 OK)"' in yt)
    check("YtAdBlock: ||youtube.com/measurement/follow_on/ 규칙",
          'if (path.startsWith("/measurement/follow_on/")) return "||youtube.com/measurement/follow_on/";' in yt)

    # ---- BrowserWebView: 광고 차단 켜짐 + kind 먼저 + adblock-rust 보다 앞 + 서로게이트 반환 · view. 없음
    body = method_body(bw, "shouldInterceptRequest") or ""
    code = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
    code = re.sub(r"//[^\n]*", "", code)
    check("shouldInterceptRequest: KIND_AD_STATUS·KIND_PAGEAD_ID 분기 + surrogateResponse",
          "ytKind == YtAdBlock.KIND_AD_STATUS" in body
          and "ytKind == YtAdBlock.KIND_PAGEAD_ID" in body
          and "ytSurrogate = YtAdBlock.surrogateResponse(ytKind);" in body)
    check("shouldInterceptRequest: YtAdBlock.kind 가 a.adblock.shouldBlock(adblock-rust) 보다 먼저",
          "if (a.adblockOn) {" in body and "int ytKind = YtAdBlock.kind(url);" in body
          and "a.adblock.shouldBlock(url, page, type, host)" in body
          and body.index("YtAdBlock.kind(url)") < body.index("a.adblock.shouldBlock(url, page, type, host)"))
    check("shouldInterceptRequest: 서로게이트 응답 반환 + 이유 기록",
          "if (ytSurrogate != null) return ytSurrogate;" in body
          and "AdDebugLog.record(blocked, type, url, host, page, reason);" in body
          and "YtAdBlock.REASON_AD_STATUS" in body and "YtAdBlock.REASON_PAGEAD_ID" in body)
    check("shouldInterceptRequest에 view. 없음 · Referer → currentUrl 순서 그대로",
          re.search(r"\bview\s*\.", code) is None
          and "AdBlock.Pure.referer(headers)" in body and "page = a.currentUrl" in body)

    # ---- 테스트·버전·문서
    check("YtAdBlockCheck 가 서로게이트 판정·본문·헤더·measurement 를 확인",
          "YtAdBlock.isAdStatus" in chk and "YtAdBlock.isPageadId" in chk
          and "YtAdBlock.AD_STATUS_JS" in chk and "YtAdBlock.PAGEAD_ID_JSON" in chk
          and "YtAdBlock.corsHeaders" in chk and "measurement/follow_on/" in chk)
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README·VERSIONS·MAP 에 1.0.4 서로게이트 설명",
          "1.0.4" in readme and "ad_status.js" in readme and "서로게이트" in readme
          and "| **1.0.4** |" in docs_v and "1.0.4" in docs_map and "isAdStatus" in docs_map)


def check_yt_adblock_105():
    """1.0.5 — 첫 영상 1회 새로고침 제거 + yt_ad_reload.js 자동 새로고침 끔 (순수 차단 확인).

    사용자 요청: "첫 영상이라 새로고침 없애줘. 그래야 광고 제거되는지 알 수 있을듯" → "응 꺼줘".
    페이지를 새로고침하는 옛 트릭 두 가지를 모두 없애, adblock-rust + YtAdBlock 서로게이트 +
    yt_ad_scrub.js 만으로 어디까지 막히는지 보게 한다.
    - YouTubeTools: maybeFirstReload·firstReloadDone 제거, onUrlChanged는 음소거 해제만.
    - Prefs: YT_FIRST_RELOAD·ytFirstReload 제거 · BrowserMenu/MenuDialogs/MenuGrid: M_YT_FIRST_RELOAD 제거.
    - AdBlock.pageScript: YT_AD_RELOAD·__mybYtAdReload·__mybYtAdLimit 주입 제거, base 그대로 반환.
      (적용 한도·bg 알림은 window.__mybYtAd*&& 가드로 안전한 no-op 유지)
    - AdBlock.Pure.ytWatchPage 제거.
    - yt_ad_reload.js 자산·Js.YT_AD_RELOAD 읽기는 보존(주입만 끔).
    """
    log("1.0.5 첫 영상 새로고침 제거 · yt_ad_reload 자동 새로고침 끔")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    yt = (jd / "YouTubeTools.java").read_text(encoding="utf-8")
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    dialogs = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    grid = (jd / "MenuGrid.java").read_text(encoding="utf-8")
    ad = (jd / "AdBlock.java").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs_map = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    chk_v = (ROOT / "tests/VideoControlsCheck.java").read_text(encoding="utf-8")

    check("YouTubeTools: 첫 영상 자동 새로고침 제거 (maybeFirstReload·firstReloadDone·reload 없음)",
          "maybeFirstReload" not in yt and "firstReloadDone" not in yt
          and ".reload()" not in yt and "첫 영상이라" not in yt)
    url_changed = method_body(yt, "onUrlChanged") or ""
    check("YouTubeTools.onUrlChanged: 음소거 해제만 남음 (AdBlock.ytVideoPage · __mybYtUnmute)",
          "AdBlock.ytVideoPage(url)" in url_changed and "__mybYtUnmute" in url_changed)
    check("Prefs: YT_FIRST_RELOAD·ytFirstReload 제거", "YT_FIRST_RELOAD" not in prefs and "ytFirstReload" not in prefs)
    check("메뉴에서 '첫 영상 새로고침' 줄·항목 제거 (BrowserMenu·MenuDialogs·MenuGrid)",
          "M_YT_FIRST_RELOAD" not in menu and "M_YT_FIRST_RELOAD" not in dialogs
          and "M_YT_FIRST_RELOAD" not in grid and "첫 영상 새로고침" not in dialogs
          and "첫 영상 새로고침" not in grid and "첫 영상 한 번 새로고침" not in dialogs)
    ps = method_body(ad, "pageScript") or ""
    check("AdBlock.pageScript: 자동 새로고침 주입 없음 (YT_AD_RELOAD·__mybYtAdReload·__mybYtAdLimit 없음)",
          "Js.YT_AD_RELOAD" not in ps and "__mybYtAdReload" not in ps and "__mybYtAdLimit" not in ps
          and "ytVideoPage(url)" not in ps)
    check("AdBlock.pageScript: 유튜브 호스트엔 YT_AD_SCRUB만, 그 뒤 base 반환",
          "String base = Js.AD_HIDE + cosmetic;" in ps
          and "if (YtAdBlock.isYoutubePage(url)) base += Js.YT_AD_SCRUB;" in ps
          and ps.rstrip().endswith("return base;"))
    check("AdBlock.applyAdLimit·tellBg는 스크립트가 없어도 안전한 no-op (window.__mybYtAd*&&)",
          "void applyAdLimit()" in ad and "window.__mybYtAdLimit&&__mybYtAdLimit(" in ad
          and "window.__mybYtAdBg&&__mybYtAdBg(" in ad)
    check("AdBlock.Pure.ytWatchPage 제거 · VideoControlsCheck에서도 제거",
          "ytWatchPage" not in ad and "ytWatchPage" not in chk_v)
    check("yt_ad_reload.js 자산·Js.YT_AD_RELOAD 읽기는 보존 (주입만 끔)",
          (ROOT / "app/src/main/assets/js/yt_ad_reload.js").exists()
          and 'read(c, "yt_ad_reload.js")' in js_java and "YT_AD_RELOAD" in js_java)
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README·VERSIONS·MAP 에 1.0.5 (첫 영상·yt_ad_reload 자동 새로고침 끔) 설명",
          "1.0.5" in readme and "yt_ad_reload" in readme and "| **1.0.5** |" in docs_v
          and "1.0.5" in docs_map)


def check_yt_adblock_106():
    """1.0.6 — 지연 계측 (yt_ad_scrub.js timings · videoEvents → 광고 데이터 추출 ytAd).

    m.youtube.com 영상 시작 전 4~5초 스피너가 어디서 오는지 가리려고, 차단·스크럽·재생 동작은 그대로
    두고 시간만 잰다.
    ① /youtubei/v1/player·get_watch fetch 한 건마다 { kind, at, wall, netMs, textMs, scrubMs, bytes, fields }를
       최근 20건 링 버퍼(timings)에 남긴다 — t0=fetch() 호출 순간 · tNet=응답 promise · tText=text() 끝 ·
       tScrub=scrubText() 끝.
    ② <video> 수명주기 7종(loadstart·loadedmetadata·canplay·playing·waiting·stalled·emptied)을 document
       캡처 패시브 리스너로 듣고 { kind: 'video:'+type, at, rs, ns, ct, dur, paused, muted }를 최근 25건
       (videoEvents)에 남긴다 — waiting·playing·stalled 몰림은 250ms 안 중복만 거름.
    ③ __mybYtAdScrubInfo() 가 기존 필드를 그대로 두고 timings · videoEvents 를 더한다.
    ④ AdDebugExport 는 out.ytAd=window.__mybYtAdScrubInfo() 를 잘라내지 않고 그대로 직렬화한다.
    """
    log("1.0.6 지연 계측 (yt_ad_scrub.js timings · videoEvents)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    scrub = (JS_DIR / "yt_ad_scrub.js").read_text(encoding="utf-8")
    exp = (jd / "AdDebugExport.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs_map = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    check("yt_ad_scrub.js: 링 버퍼 — timings 최근 20건 · videoEvents 최근 25건",
          "var TIMING_CAP = 20, VIDEO_CAP = 25;" in scrub and "var timings = [], videoEvents = [];" in scrub
          and "if (arr.length > cap) arr.shift();" in scrub)
    check("yt_ad_scrub.js: Math.round(performance.now()) · Date.now() 시계",
          "Math.round(performance.now())" in scrub and "wall: Date.now()" in scrub)
    check("yt_ad_scrub.js: fetch 한 건마다 kind·at·netMs·textMs·scrubMs·bytes·fields (1.0.9: 본문을 다시 읽어 키 이름을 바꾸므로 textMs·scrubMs·bytes·fields 를 잼)",
          "netMs: -1, textMs: -1, scrubMs: -1, bytes: 0, fields: 0" in scrub
          and "rec.netMs = Math.max(0, tNet - t0);" in scrub
          and "rec.textMs = Math.max(0, tText - tNet);" in scrub
          and "rec.scrubMs = Math.max(0, tScrub - tText);" in scrub
          and "rec.bytes = text.length;" in scrub
          and "pushRing(timings, TIMING_CAP, rec);" in scrub
          and "kind: urlKind(u)" in scrub and "'get_watch' : 'player'" in scrub)
    check("yt_ad_scrub.js: t0는 fetch() 호출 순간 · 성공은 tNet-t0 · 실패도 netMs 기록 (성공·실패 모두)",
          "var t0 = nowMs();" in scrub
          and "rec.netMs = Math.max(0, tNet - t0);" in scrub
          and scrub.count("rec.netMs = Math.max(0, nowMs() - t0);") == 1
          and "stats.fetch++;" in scrub)
    check("yt_ad_scrub.js: <video> 7종 document 캡처 패시브 리스너",
          "['loadstart', 'loadedmetadata', 'canplay', 'playing', 'waiting', 'stalled', 'emptied']" in scrub
          and "{ capture: true, passive: true }" in scrub and "listenVideoEvents();" in scrub)
    check("yt_ad_scrub.js: video 이벤트 { kind: 'video:'+type, at, rs, ns, ct, dur, paused, muted } · 몰림 거름",
          "'video:' + type" in scrub and "rs: v.readyState, ns: v.networkState" in scrub
          and "ct: +(Number(v.currentTime) || 0).toFixed(2)" in scrub
          and "? +d.toFixed(1) : -1" in scrub and "paused: !!v.paused, muted: !!v.muted" in scrub
          and "at - (vLastAt[type] || -1e9) < 250" in scrub)
    check("yt_ad_scrub.js: __mybYtAdScrubInfo 에 timings·videoEvents 추가 · 기존 필드 그대로 (1.0.8: scrubMode·adSkipCount 추가)",
          "timings: timings.slice(), videoEvents: videoEvents.slice()" in scrub
          and "fetch: stats.fetch, xhr: stats.xhr, scrubbed: stats.scrubbed, fields: stats.fields," in scrub
          and "skips: stats.skips, adSkipCount: stats.skips, seeks: stats.seeks, mutes: stats.mutes," in scrub
          and "timer: !!adTimer, adNow: adActive()" in scrub)
    check("AdDebugExport: out.ytAd=window.__mybYtAdScrubInfo() 그대로 직렬화 (timings 잘라내지 않음)",
          "out.ytAd=window.__mybYtAdScrubInfo();" in exp and "JSON.stringify(out,null,1)" in exp)
    check("웹 테스트가 timings·videoEvents 기록을 확인",
          "__mybYtAdScrubInfo().timings" in web and "videoEvents" in web)
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README·VERSIONS·MAP 에 1.0.6 지연 계측(timings) 설명",
          "1.0.6" in readme and "timings" in readme and "| **1.0.6** |" in docs_v
          and "1.0.6" in docs_map and "timings" in docs_map)


def check_yt_adblock_107():
    """1.0.7 → 1.0.8 → 1.0.9 — 유튜브 광고 칸 변조 이력 회귀 감시.

    1.0.7: adPlacements·playerAds·adSlots → 빈 배열 [] (adBreak* 보존) — 17초 멈춤.
    1.0.8 (2안): 응답 무변조(skip-only) + ad.js 원본 통과.
    1.0.9: 응답 JSON 글에서 광고 목록 키 "이름만" no_ads·no_ads_slots·no_ads_player 로 바꾼다
    (uBO trusted-replace-fetch-response 방식 · JSON.parse 없음) — [] 치환·필드 삭제는 쓰지 않고
    adBreakHeartbeatParams·adBreakParams 는 건드리지 않는다. ad.js 원본 통과·서로게이트·광고 경로 차단·
    shouldInterceptRequest view. 0건·빈 메뉴 토글 M_YT_AD_NOTICE·M_YT_AD_LIMIT 는 그대로.
    """
    log("1.0.9 유튜브 응답 no_ads 키 이름 치환 · ad.js 원본 통과 · adBreak* 보존")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    scrub = (JS_DIR / "yt_ad_scrub.js").read_text(encoding="utf-8")
    yt = (jd / "YtAdBlock.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    check("yt_ad_scrub.js (1.0.9): 빈 배열 [] 치환·필드 삭제 없음 (AD_EMPTY_KEYS·AD_KEEP_KEYS·isEmptyArray·o[k] = [] 없음)",
          "AD_EMPTY_KEYS" not in scrub and "AD_KEEP_KEYS" not in scrub
          and "isEmptyArray" not in scrub and "o[k] = []" not in scrub
          and "delete o[k]" not in scrub)
    check("yt_ad_scrub.js (1.0.9): scrubMode proactive-request+no_ads · reqPatched·reqErrors·initialPruned·scrubbed·fields 를 __mybYtAdScrubInfo 에 표시",
          "var SCRUB_MODE = 'proactive-request+no_ads';" in scrub and "scrubMode: SCRUB_MODE," in scrub
          and "reqPatched: stats.reqPatched, reqErrors: stats.reqErrors, initialPruned: stats.initialPruned," in scrub
          and "var stats = { fetch: 0, xhr: 0, scrubbed: 0, fields: 0, reqPatched: 0, reqErrors: 0, initialPruned: 0, skips: 0, seeks: 0, mutes: 0, muteCleared: 0 };" in scrub)
    check("yt_ad_scrub.js (1.0.9): 1.0.6 지연 계측(timings·videoEvents) 유지",
          "var TIMING_CAP = 20, VIDEO_CAP = 25;" in scrub
          and "timings: timings.slice(), videoEvents: videoEvents.slice()" in scrub)
    check("YtAdBlock (1.0.9): ad.js 스텁 없음 · 서로게이트(ad_status.js·pagead/id)·measurement/follow_on/·광고 경로 차단은 그대로",
          "KIND_AD_SCRIPT" not in yt and "STUB_JS" not in yt and "stubScriptResponse" not in yt
          and 'AD_STATUS_JS = "window.google_ad_status = 1;\\n"' in yt
          and 'PAGEAD_ID_JSON = "{}"' in yt and "measurement/follow_on/" in yt
          and "||youtube.com/api/stats/ads" in yt and "||youtube.com/ytcs/adview" in yt
          and "||youtube.com/ytcs/adinteraction" in yt and "||youtube.com/pagead/" in yt)
    body = method_body(bw, "shouldInterceptRequest") or ""
    code = re.sub(r"/\*.*?\*/", "", body, flags=re.S)
    code = re.sub(r"//[^\n]*", "", code)
    check("shouldInterceptRequest view. 0건 유지 · ad.js 는 통과 이유만 남기고 막지 않음",
          re.search(r"\bview\s*\.", code) is None
          and "YtAdBlock.REASON_AD_SCRIPT_PASS" in body and "blocked = true;" not in body.split("isPlayerAdScript(url)")[1].split("}")[0])
    check("빈 메뉴 토글 M_YT_AD_NOTICE·M_YT_AD_LIMIT 유지 (범위 밖)",
          "M_YT_AD_NOTICE" in menu and "M_YT_AD_LIMIT" in menu)
    check("웹 테스트가 1.0.9 no_ads 키 이름 치환(원본 글에서 키만 바뀐 글)을 확인",
          "1.0.9" in web and "no_ads" in web and "SCRUB_PLAYER_JSON" in web
          and "_scrub_expected(SCRUB_PLAYER_JSON)" in web and "_scrub_expected(SCRUB_WATCH_JSON)" in web)
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("VERSIONS 에 1.0.7·1.0.8·1.0.9 이력", "| **1.0.7** |" in docs_v and "| **1.0.8** |" in docs_v and "| **1.0.9** |" in docs_v)


def check_yt_adblock_108():
    """1.0.8 (2안) — get_watch·player 응답 무변조 + ad.js 원본 통과 + .ad-showing 즉시 넘기기 강화.

    사용자 확정(2안): "get_watch와 ad.js를 원본대로 두고, .ad-showing 즉시 음소거+끝 이동+스킵만 동작하게".
    - yt_ad_scrub.js: .ad-showing/.ad-interrupting/보이는 .ytp-ad-player-overlay 감지 →
      즉시 <video> 음소거(끝나면 원래 muted 복원) · currentTime = Math.max(0, duration - 0.1) ·
      playbackRate 임시 16배속(끝나면 원래 값 복원) · 스킵 버튼 발견 즉시 클릭(같은 단추만 400ms 잠금) ·
      MutationObserver + 광고 중에만 100ms 폴링 · 이동 직전 adActive() 재확인(본 영상 건너뛰기 방지).
    - __mybYtAdScrubInfo: scrubMode "skip-only" · adSkipCount · adNow · timings · videoEvents.
    - YtAdBlock.isPlayerAdScript 로 ad.js 를 adblock-rust 필터에서도 막지 않고 원본 통과(REASON_AD_SCRIPT_PASS).
    - versionName 1.0.8 · versionCode 9 · 문서(README/VERSIONS/MAP/features/sites) 갱신.
    """
    log("1.0.8 (2안) .ad-showing 즉시 음소거·끝 직전 이동·임시 16배속·스킵 · ad.js 원본 통과")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    scrub = (JS_DIR / "yt_ad_scrub.js").read_text(encoding="utf-8")
    yt = (jd / "YtAdBlock.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    exp = (jd / "AdDebugExport.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs_map = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    feat = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    site = (ROOT / "docs/sites/youtube.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    chk = (ROOT / "tests/YtAdBlockCheck.java").read_text(encoding="utf-8")
    runner = (ROOT / "tests/run_tests.py").read_text(encoding="utf-8")
    static = (ROOT / "tests/static_checks.py").read_text(encoding="utf-8")

    # ---- yt_ad_scrub.js: 광고 감지 · 음소거/배속 기억·복원 · 끝 직전 이동 · 100ms 폴링 · 안전장치
    check("yt_ad_scrub.js (1.0.8): .ad-showing · .ad-interrupting · 보이는 .ytp-ad-player-overlay 감지",
          "var AD_ACTIVE_SEL = '.ad-showing, .ad-interrupting';" in scrub
          and "var AD_OVERLAY_SEL = '.ytp-ad-player-overlay, ytm-ad-overlay, .ytm-ad-overlay';" in scrub
          and "function shown(el)" in scrub and "function adActive()" in scrub)
    check("yt_ad_scrub.js (1.0.8): 광고 전 원래 muted·playbackRate 기억 → 끝나면 둘 다 복원",
          "var saved = [];" in scrub
          and "try { entry = { video: v, muted: !!v.muted, rate: v.playbackRate }; }" in scrub
          and "function rememberVideo(v)" in scrub
          and "saved[i].video.muted = saved[i].muted;" in scrub
          and "saved[i].video.playbackRate = saved[i].rate;" in scrub
          and "if (saved.length) restoreMuted();" in scrub)
    check("yt_ad_scrub.js (1.0.8): 끝 직전 이동(Math.max(0, d - 0.1)) · 유한한 duration 만 · 이미 끝이면 다시 안 옮김",
          "var target = Math.max(0, d - 0.1);" in scrub
          and "if (Math.abs(target - v.currentTime) > 0.05) {" in scrub
          and "v.currentTime = target;" in scrub
          and "typeof d === 'number' && isFinite(d) && d > 0" in scrub)
    check("yt_ad_scrub.js (1.0.8): 광고 동안만 임시 16배속(AD_RATE) · 이동 직전 adActive() 재확인(본 영상 보호)",
          "var AD_RATE = 16;" in scrub
          and "if (v.playbackRate < AD_RATE) v.playbackRate = AD_RATE;" in scrub
          and scrub.count("if (!adActive()) return;") >= 1
          and "if (!v.muted) { v.muted = true; stats.mutes++; }" in scrub)
    check("yt_ad_scrub.js (1.0.8): 스킵 버튼 발견 즉시 클릭 · 같은 단추만 400ms 잠금 · 다른 단추는 바로",
          "var SKIP_GAP = 400;" in scrub
          and "if (el === lastSkipEl && now - lastSkipAt < SKIP_GAP) continue;" in scrub
          and "lastSkipEl = el;" in scrub and "el.click();" in scrub
          and "if (!adTimer) adTimer = setInterval(evaluate, POLL_MS);" in scrub)
    check("yt_ad_scrub.js (1.0.8): __mybYtAdScrubInfo — scrubMode skip-only · adSkipCount · adNow · adSkipCount=skips",
          "scrubMode: SCRUB_MODE," in scrub and "adSkipCount: stats.skips," in scrub
          and "timer: !!adTimer, adNow: adActive()," in scrub
          and "window.__mybYtAdScrubInfo = function ()" in scrub)
    check("AdDebugExport 가 __mybYtAdScrubInfo 를 그대로 직렬화 (out.ytAd)",
          "out.ytAd=window.__mybYtAdScrubInfo();" in exp and "JSON.stringify(out,null,1)" in exp)

    # ---- YtAdBlock · BrowserWebView: ad.js 원본 통과
    check("YtAdBlock (1.0.8): isPlayerAdScript 는 통과 판정용 · REASON_AD_SCRIPT_PASS",
          "static boolean isPlayerAdScript(String url)" in yt
          and 'REASON_AD_SCRIPT_PASS = "통과 · 유튜브 ad.js 원본";' in yt
          and "KIND_AD_SCRIPT" not in yt and "STUB_JS" not in yt)
    body = method_body(bw, "shouldInterceptRequest") or ""
    check("shouldInterceptRequest (1.0.8): ad.js 는 adblock-rust 판정 전에 bypass 로 통과 · block 아님 · view. 0건",
          "else if (YtAdBlock.isPlayerAdScript(url)) {" in body
          and "reason = YtAdBlock.REASON_AD_SCRIPT_PASS;" in body
          and body.index("YtAdBlock.isPlayerAdScript(url)") < body.index("a.adblock.shouldBlock(url, page, type, host)")
          and re.search(r"\bview\s*\.", re.sub(r"//[^\n]*", "", re.sub(r"/\*.*?\*/", "", body, flags=re.S))) is None)

    # ---- 테스트
    check("YtAdBlockCheck (1.0.8): ad.js 는 KIND_NONE · isPlayerAdScript 통과 판정 · 스텁 상수 참조 없음",
          "YtAdBlock.KIND_NONE" in chk and "YtAdBlock.isPlayerAdScript" in chk
          and "KIND_AD_SCRIPT" not in chk and "STUB_JS" not in chk
          and "YtAdBlock.REASON_AD_SCRIPT_PASS" in chk)
    check("웹 테스트 (1.0.8): 150ms 반응·d-0.1(9.9)·16배속·복원·다른 단추·폴링을 확인",
          "s[\"t\"] == 9.9 and s[\"rate\"] == 16" in web and "s2b[\"rate\"] == 2" in web
          and "s[\"clicks\"] == [\"skip\"]" in web and "100ms 폴링으로 바로 누른다" in web
          and "s[\"rate\"] == 1 and s[\"t\"] == 0" in web)
    check("정적 검사 check_yt_adblock_108 등록 · run_tests STATIC_ONLY_JAVA YtAdBlock",
          "core.check_yt_adblock_108()" in static and '"YtAdBlock.java"' in runner)

    # ---- 버전·문서
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README·VERSIONS·MAP·features·sites 에 1.0.8(2안) 설명",
          "1.0.8" in readme and "| **1.0.8** |" in docs_v and "1.0.8" in docs_map
          and "1.0.8" in feat and "1.0.8" in site)


def check_yt_adblock_109():
    """1.0.9 — 브레이브·애드가드식 근본 무광고: 요청 레벨 광고 미배정 + 응답 no_ads 키 이름 치환 + ytInitialPlayerResponse 정리.

    사용자 확정: "MyBrowser Anti AdBlock v1.0.9로 요청 레벨 광고 미배정(params: eAFgAQ + appInstallData 제거)
    + 응답 no_ads 치환 + ytInitialPlayerResponse 정리 방식으로 바꿔 줘. 스킵은 최후 안전망으로만 남겨 줘."
    ① 요청(Request) 레벨 — /youtubei/v1/player·/get_watch 요청 본문(문자열·Uint8Array·ArrayBuffer·new Request·
       XHR.send, gzip 은 TextEncoder.prototype.encode 훅)에 contentPlaybackContext 가 있는 일반 영상 요청
       (쇼츠 제외)이면 params = "eAFgAQ" 를 최상위·playerRequest·playbackContext 쪽에 걸고
       context.client.configInfo.appInstallData 를 지운다. lactMilliseconds 등 기존 필드는 건드리지 않는다.
       reqPatched·reqErrors 계측 · 실패 시 원본 본문 그대로(fail-safe).
    ② 응답(Response) 레벨 — /youtubei/v1/player·/get_watch 응답 JSON 글에서 키 이름만
       "adPlacements"→"no_ads" · "adSlots"→"no_ads_slots" · "playerAds"→"no_ads_player"
       (uBO trusted-replace-fetch-response 방식). adBreakHeartbeatParams·adBreakParams 보존 ·
       fetch 새 Response 는 content-length·content-encoding·transfer-encoding 삭제 · 에러 시 원본 응답.
       XHR responseText·response(responseType=json 포함).
    ③ ytInitialPlayerResponse — 초기 객체 + Object.defineProperty setter 로 들어오는 객체에서
       adPlacements·playerAds·adSlots = undefined (initialPruned).
    ④ 스킵(.ad-showing 즉시 음소거·끝 직전 이동·16배속·스킵 클릭 100ms)은 최후 안전망으로만 유지.
    ⑤ __mybYtAdScrubInfo: scrubMode "proactive-request+no_ads" · reqPatched · reqErrors · scrubbed · fields ·
       initialPruned · adSkipCount · adNow · timings · videoEvents.
    ⑥ YtAdBlock ad.js 원본 통과(REASON_AD_SCRIPT_PASS)·서로게이트·차단 그대로 · shouldInterceptRequest view. 0건 ·
       빈 메뉴 토글 M_YT_AD_NOTICE·M_YT_AD_LIMIT 유지 · versionName 1.0.9 · versionCode 10.
    """
    log("1.0.9 요청 레벨 광고 미배정(params eAFgAQ·appInstallData) + 응답 no_ads 키 치환 + ytInitialPlayerResponse 정리")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    scrub = (JS_DIR / "yt_ad_scrub.js").read_text(encoding="utf-8")
    scrub_code = "\n".join(l for l in scrub.split("\n") if not l.strip().startswith("//"))
    yt = (jd / "YtAdBlock.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    exp = (jd / "AdDebugExport.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs_map = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    feat = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    site = (ROOT / "docs/sites/youtube.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    statics = (ROOT / "tests/static_checks.py").read_text(encoding="utf-8")

    # ---- ① 요청(Request) 레벨
    check("yt_ad_scrub.js (1.0.9): 상수 — scrubMode proactive-request+no_ads · ADS_PARAMS eAFgAQ · reqPatched·reqErrors·initialPruned",
          "var SCRUB_MODE = 'proactive-request+no_ads';" in scrub_code
          and "var ADS_PARAMS = 'eAFgAQ';" in scrub_code
          and "reqPatched: 0, reqErrors: 0, initialPruned: 0" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): contentPlaybackContext 가 있는 요청만 — 쇼츠(URL·isShorts·videoId 맥락)는 수정하지 않는다",
          "if (text.indexOf('contentPlaybackContext') < 0) return null;" in scrub_code
          and "function isShortsReq(url, text)" in scrub_code
          and "if (isShortsReq(url, text)) return null;" in scrub_code
          and '"isShorts"\\s*:\\s*true' in scrub_code
          and "/^\\/shorts(?:\\/|$)/" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): params = eAFgAQ — 최상위 body.params · body.playerRequest.params · playbackContext.params (기존 필드 유지)",
          "root.params = ADS_PARAMS;" in scrub_code
          and "root.playerRequest.params = ADS_PARAMS;" in scrub_code
          and "o.playbackContext.params = ADS_PARAMS;" in scrub_code
          and "hasOwn(o, 'contentPlaybackContext') && o.params !== ADS_PARAMS" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): context.client.configInfo.appInstallData 삭제 · lactMilliseconds 등 기존 필드는 건드리지 않는다",
          "delete o.context.client.configInfo.appInstallData;" in scrub_code
          and "lactMilliseconds" not in scrub_code)
    check("yt_ad_scrub.js (1.0.9): 요청 본문 종류 — 문자열 · Uint8Array/ArrayBuffer(TextDecoder/TextEncoder) · new Request · XHR.send · TextEncoder.prototype.encode 훅(gzip)",
          "if (typeof body === 'string') return patchReqText(body, url);" in scrub_code
          and "ArrayBuffer.isView(body)" in scrub_code
          and "new TextDecoder('utf-8').decode(bytes)" in scrub_code
          and "function wrapRequest()" in scrub_code
          and "function WrappedRequest(input, init)" in scrub_code
          and "var nb = patchReqBody(args[0], this.__mybYtAdUrl);" in scrub_code
          and "TextEncoder.prototype.encode = function (str)" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): reqPatched·reqErrors 계측 · 실패하면 원본 본문 그대로 (fail-safe)",
          "stats.reqPatched++;" in scrub_code and "stats.reqErrors++;" in scrub_code
          and "} catch (e) { stats.reqErrors++; return null; }" in scrub_code
          and "if (nb === null) return null;" in scrub_code)

    # ---- ② 응답 no_ads 키 이름 치환
    check("yt_ad_scrub.js (1.0.9): 응답 키 이름만 치환 — \"adPlacements\"→\"no_ads\" · \"adSlots\"→\"no_ads_slots\" · \"playerAds\"→\"no_ads_player\" (JSON.parse 없음)",
          '.replace(/"adPlacements"\\s*:/g' in scrub_code and "return '\"no_ads\":';" in scrub_code
          and '.replace(/"adSlots"\\s*:/g' in scrub_code and "return '\"no_ads_slots\":';" in scrub_code
          and '.replace(/"playerAds"\\s*:/g' in scrub_code and "return '\"no_ads_player\":';" in scrub_code
          and "JSON.parse(text)" not in scrub_code)
    check("yt_ad_scrub.js (1.0.9): adBreakHeartbeatParams·adBreakParams 는 건드리지 않는다 (코드에 없음) · [] 치환·필드 삭제 없음",
          "adBreak" not in scrub_code and "AD_EMPTY_KEYS" not in scrub_code and "AD_KEEP_KEYS" not in scrub_code
          and "o[k] = []" not in scrub_code and "isEmptyArray" not in scrub_code)
    check("yt_ad_scrub.js (1.0.9): fetch 새 Response 는 content-length·content-encoding·transfer-encoding 삭제 · 에러 시 원본 응답",
          "res.clone().text()" in scrub_code and "new Headers(res.headers)" in scrub_code
          and "h.delete('content-length');" in scrub_code and "h.delete('content-encoding');" in scrub_code
          and "h.delete('transfer-encoding');" in scrub_code
          and "new Response(cleaned.text, { status: res.status, statusText: res.statusText, headers: h })" in scrub_code
          and "if (!cleaned) return res;" in scrub_code
          and ".catch(function () { finish(); return res; });" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): XHR responseText·response(responseType=json 은 scrubObject 로 키만 옮김) 게터",
          "Object.defineProperty(xhr, 'responseText'" in scrub_code
          and "Object.defineProperty(xhr, 'response'" in scrub_code
          and "rt === 'json' && raw && typeof raw === 'object'" in scrub_code
          and "function scrubObject(o, depth)" in scrub_code
          and "o[OBJ_RENAME[i][1]] = o[OBJ_RENAME[i][0]]; delete o[OBJ_RENAME[i][0]];" in scrub_code)

    # ---- ③ ytInitialPlayerResponse
    check("yt_ad_scrub.js (1.0.9): ytInitialPlayerResponse 초기 객체 + defineProperty setter — adPlacements·playerAds·adSlots = undefined",
          "function pruneInitial(o, depth)" in scrub_code and "o[k] = undefined; n++;" in scrub_code
          and "Object.defineProperty(window, 'ytInitialPlayerResponse', {" in scrub_code
          and "set: function (v) {" in scrub_code
          and "var AD_KEYS = ['adPlacements', 'playerAds', 'adSlots'];" in scrub_code)
    check("yt_ad_scrub.js (1.0.9): initialPruned 계측 · __mybYtAdScrubInfo 에 scrubMode proactive-request+no_ads · reqPatched · reqErrors · initialPruned · adSkipCount · adNow",
          "stats.initialPruned += pruneInitial(cur, 0);" in scrub_code
          and "stats.initialPruned += pruneInitial(v, 0);" in scrub_code
          and "scrubMode: SCRUB_MODE," in scrub_code
          and "reqPatched: stats.reqPatched, reqErrors: stats.reqErrors, initialPruned: stats.initialPruned," in scrub_code
          and "adSkipCount: stats.skips," in scrub_code
          and "timer: !!adTimer, adNow: adActive()," in scrub_code)

    # ---- ④ 스킵은 최후 안전망 (1.0.8 DOM 로직 그대로) · ⑤ YtAdBlock ad.js 원본 통과
    check("yt_ad_scrub.js (1.0.9): 스킵 안전망 유지 — .ad-showing/.ad-interrupting/overlay · d-0.1 · 16배속 · 스킵 클릭 · 100ms",
          "var AD_ACTIVE_SEL = '.ad-showing, .ad-interrupting';" in scrub
          and "var target = Math.max(0, d - 0.1);" in scrub
          and "var AD_RATE = 16;" in scrub and "var POLL_MS = 100;" in scrub
          and "if (!adTimer) adTimer = setInterval(evaluate, POLL_MS);" in scrub
          and "el.click();" in scrub)
    check("YtAdBlock (1.0.9): ad.js 는 원본 통과(REASON_AD_SCRIPT_PASS) 그대로 · 서로게이트·광고 경로 차단 그대로",
          'REASON_AD_SCRIPT_PASS = "통과 · 유튜브 ad.js 원본";' in yt
          and "static boolean isPlayerAdScript(String url)" in yt
          and 'AD_STATUS_JS = "window.google_ad_status = 1;\\n"' in yt
          and 'PAGEAD_ID_JSON = "{}"' in yt
          and "||youtube.com/api/stats/ads" in yt and "||youtube.com/measurement/follow_on/" in yt)
    body = method_body(bw, "shouldInterceptRequest") or ""
    check("shouldInterceptRequest (1.0.9): view. 0건 · ad.js 통과 이유만 남기고 막지 않음 · 빈 메뉴 토글 유지",
          re.search(r"\bview\s*\.", re.sub(r"//[^\n]*", "", re.sub(r"/\*.*?\*/", "", body, flags=re.S))) is None
          and "YtAdBlock.REASON_AD_SCRIPT_PASS" in body
          and "M_YT_AD_NOTICE" in menu and "M_YT_AD_LIMIT" in menu)
    check("AdDebugExport 가 __mybYtAdScrubInfo 를 그대로 직렬화 (out.ytAd · reqPatched·initialPruned 까지)",
          "out.ytAd=window.__mybYtAdScrubInfo();" in exp and "JSON.stringify(out,null,1)" in exp)

    # ---- 웹 테스트
    check("웹 테스트 1.0.9 — params eAFgAQ·appInstallData 삭제·lactMilliseconds 보존·쇼츠 미수정·no_ads 키 치환·adBreak 보존·ytInitialPlayerResponse 정리·스킵 안전망·fail-safe",
          "test_yt_ad_scrub_request" in web and 'j.get("params") == "eAFgAQ"' in web
          and 'j["contentPlaybackContext"]["lactMilliseconds"] == "123456"' in web
          and "appInstallData" in web and "쇼츠 URL(/shorts/SHORTSVID01)" in web
          and "_scrub_expected" in web and '"no_ads_slots"' in web
          and "adBreakHeartbeatParams" in web and "adBreakParams" in web
          and "ytInitialPlayerResponse 초기 객체" in web
          and "fail-safe" in web and "TextEncoder.prototype.encode 훅" in web and "gzip 요청" in web
          and "test_yt_ad_scrub_dom" in web)
    check("정적 검사 check_yt_adblock_109 등록", "core.check_yt_adblock_109()" in statics)

    # ---- 버전·문서
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README·VERSIONS·MAP·features·sites 에 1.0.9 설명",
          "1.0.9" in readme and "| **1.0.9** |" in docs_v and "1.0.9" in docs_map
          and "1.0.9" in feat and "1.0.9" in site and "eAFgAQ" in readme and "no_ads" in docs_v)


def check_yt_adblock_110():
    """1.0.10 — 소리 복원: eAFgAQ 무음 미리보기 컨텍스트가 남긴 muteOnStart:true 를 패치한 영상만 되돌린다.

    1.0.9 실기기 로그(2026-12-27): 광고 0건(ad.js·api/stats/ads·ytcs/adview 0건) · 1번 영상 0.19초 /
    2번 영상 0.09초 즉시 재생 성공 · 단 2번째 영상부터 video:loadstart→playing 내내 muted:true.
    원인: params eAFgAQ 는 유튜브가 무음 미리보기에도 쓰는 무광고 컨텍스트라 서버가 응답의
    playerConfig.audioConfig.muteOnStart: true 를 내려보낸다(brave-youtube-fix 문서와 일치).
    ① 패치한 videoId 기억 — params eAFgAQ 를 건 요청 본문의 videoId(최상위 videoId 또는 playerRequest.videoId)를
       최근 30개 링 버퍼(patchedVids)에 기록.
    ② muteOnStart: true → false (patchedVids 에 있는 영상만) — /youtubei/v1/player·/get_watch 응답 글에서 응답 안
       videoDetails.videoId 가 patchedVids 와 맞을 때만 "muteOnStart": true → "muteOnStart":false.
       응답 객체(XHR responseType=json · JSON.parse 훅 · ytInitialPlayerResponse)도 같은 조건으로
       playerConfig.audioConfig.muteOnStart = false. patchedVids 에 없는 미리보기·호버 프리뷰 영상은 그대로.
       실패하면 원본 그대로(fail-safe).
    ③ 계측 — stats.muteCleared → __mybYtAdScrubInfo().muteCleared · patchedVidCount.
    ④ 1.0.9 기능(요청 eAFgAQ·appInstallData 삭제·lactMilliseconds 보존·쇼츠 제외·no_ads 키 치환·adBreak* 보존·
       ytInitialPlayerResponse 정리·스킵 최후 안전망·Java 무변경)은 그대로 · versionName 1.0.10 · versionCode 11.
    """
    log("1.0.10 소리 복원 — patchedVids 최근 30개 · muteOnStart:true→false(패치한 영상만) · JSON.parse 훅 · muteCleared 계측")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    scrub = (JS_DIR / "yt_ad_scrub.js").read_text(encoding="utf-8")
    scrub_code = "\n".join(l for l in scrub.split("\n") if not l.strip().startswith("//"))
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    exp = (jd / "AdDebugExport.java").read_text(encoding="utf-8")
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    docs_v = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs_map = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    feat = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    site = (ROOT / "docs/sites/youtube.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    statics = (ROOT / "tests/static_checks.py").read_text(encoding="utf-8")

    # ---- ① 패치한 videoId 기억 (최근 30개)
    check("yt_ad_scrub.js (1.0.10): patchedVids 최근 30개 링 버퍼 · reqVideoId(최상위 videoId 또는 playerRequest.videoId)",
          "var PATCHED_VID_CAP = 30, patchedVids = [];" in scrub_code
          and "function reqVideoId(o)" in scrub_code
          and "if (typeof o.videoId === 'string' && o.videoId) return o.videoId;" in scrub_code
          and "typeof o.playerRequest.videoId === 'string' && o.playerRequest.videoId" in scrub_code
          and "function rememberPatchedVid(vid)" in scrub_code
          and "if (patchedVids.length > PATCHED_VID_CAP) patchedVids.shift();" in scrub_code
          and "function isPatchedVid(vid)" in scrub_code)
    check("yt_ad_scrub.js (1.0.10): 요청을 실제로 바꾼 뒤(n>0)에만 rememberPatchedVid — 쇼츠·미패치 요청은 기록 안 함",
          "if (!n) return null;\n    try { rememberPatchedVid(reqVideoId(o)); } catch (e) {}" in scrub_code
          and scrub_code.count("rememberPatchedVid(") == 2)

    # ---- ② muteOnStart: true → false (패치한 영상만)
    check("yt_ad_scrub.js (1.0.10): 응답 글에서 videoDetails.videoId 가 patchedVids 와 맞을 때만 \"muteOnStart\": true → false",
          "function responseVideoIds(text)" in scrub_code
          and "function textHasPatchedVid(text)" in scrub_code
          and "function fixMuteText(text)" in scrub_code
          and 'if (!/"muteOnStart"\\s*:\\s*true/.test(text)) return null;' in scrub_code
          and "text.replace(/\"muteOnStart\"\\s*:\\s*true/g, function () { n++; return '\"muteOnStart\":false'; })" in scrub_code
          and "if (!textHasPatchedVid(text)) return null;" in scrub_code
          and "stats.muteCleared += n;" in scrub_code)
    check("yt_ad_scrub.js (1.0.10): scrubText 가 no_ads 키 치환과 함께 fixMuteText 를 적용 · 바꾼 것이 없으면 null(fail-safe)",
          "try { mute = fixMuteText(out); } catch (e) { mute = null; }" in scrub_code
          and "if (mute) out = mute.text;" in scrub_code
          and "if (!n && !mute) return null;" in scrub_code
          and "if (n) { stats.scrubbed++; stats.fields += n; }" in scrub_code)
    check("yt_ad_scrub.js (1.0.10): 객체 경로 — fixMutePlayerObject(videoDetails.videoId 가 patchedVids · audioConfig.muteOnStart===true → false)",
          "function fixMutePlayerObject(p)" in scrub_code
          and "vd && typeof vd === 'object' && isPatchedVid(vd.videoId)" in scrub_code
          and "ac && typeof ac === 'object' && ac.muteOnStart === true" in scrub_code
          and "ac.muteOnStart = false;" in scrub_code
          and "function fixMuteObject(o, depth)" in scrub_code)
    check("yt_ad_scrub.js (1.0.10): XHR responseType=json · ytInitialPlayerResponse(pruneInitial) · JSON.parse 훅 세 경로 모두 같은 조건",
          "var m = fixMuteObject(raw, 0);" in scrub_code
          and "if (m) stats.muteCleared += m;" in scrub_code
          and "try { var mc = fixMutePlayerObject(o); if (mc) stats.muteCleared += mc; } catch (e) {}" in scrub_code
          and "function looksLikePlayerResponse(o)" in scrub_code
          and "function wrapJsonParse()" in scrub_code
          and "window.JSON.parse = function (str, reviver)" in scrub_code
          and "if (patchedVids.length && looksLikePlayerResponse(out))" in scrub_code
          and "wrapJsonParse();" in scrub_code)
    check("yt_ad_scrub.js (1.0.10): 미리보기·호버 프리뷰 영상은 patchedVids 에 없으므로 그대로 (isPatchedVid 체크 없이는 절대 안 바꿈)",
          "if (typeof vid !== 'string' || !vid) return false;" in scrub_code
          and scrub_code.count("isPatchedVid(") >= 3)

    # ---- ③ 계측
    check("yt_ad_scrub.js (1.0.10): stats.muteCleared · __mybYtAdScrubInfo().muteCleared · patchedVidCount (AdDebugExport 가 그대로 직렬화)",
          "muteCleared: 0 };" in scrub_code
          and "muteCleared: stats.muteCleared, patchedVidCount: patchedVids.length," in scrub_code
          and "out.ytAd=window.__mybYtAdScrubInfo();" in exp)

    # ---- ④ 1.0.9 보존 확인 (상세는 103·106·107·109)
    check("yt_ad_scrub.js (1.0.10): 1.0.9 요청 eAFgAQ·appInstallData 삭제·lactMilliseconds 미수정·no_ads 키 치환·adBreak* 보존 그대로",
          "var SCRUB_MODE = 'proactive-request+no_ads';" in scrub_code
          and "var ADS_PARAMS = 'eAFgAQ';" in scrub_code
          and "delete o.context.client.configInfo.appInstallData;" in scrub_code
          and "lactMilliseconds" not in scrub_code
          and "adBreak" not in scrub_code
          and "JSON.parse(text)" not in scrub_code
          and "ad-showing" in scrub and "var target = Math.max(0, d - 0.1);" in scrub)
    body = method_body(bw, "shouldInterceptRequest") or ""
    check("1.0.10 Java 무변경 확인 — shouldInterceptRequest view. 0건 · M_YT_AD_NOTICE·M_YT_AD_LIMIT 유지",
          re.search(r"\bview\s*\.", re.sub(r"//[^\n]*", "", re.sub(r"/\*.*?\*/", "", body, flags=re.S))) is None
          and "YtAdBlock.REASON_AD_SCRIPT_PASS" in body
          and "M_YT_AD_NOTICE" in menu and "M_YT_AD_LIMIT" in menu)

    # ---- 웹 테스트
    check("웹 테스트 1.0.10 — patchedVids 기록 · 패치한 영상 muteOnStart:true→false · 미패치 미리보기 보존 · get_watch/JSON.parse/XHR json 경로 · 링 30개",
          "test_yt_ad_scrub_unmute" in web and '"muteOnStart"' in web and "muteCleared" in web
          and "patchedVidCount" in web and "MUTEPLAY01" in web and "PREVIEW001" in web
          and "RINGVID" in web and "JSON.parse" in web)
    check("정적 검사 check_yt_adblock_110 등록", "core.check_yt_adblock_110()" in statics)

    # ---- 버전·문서
    check("버전 1.0.10 · versionCode 11", 'versionName "1.0.10"' in gradle
          and re.search(r"\bversionCode\s+11\b", gradle) is not None)
    check("README·VERSIONS·MAP·features·sites 에 1.0.10 소리 복원(muteOnStart·muteCleared) 설명",
          "1.0.10" in readme and "| **1.0.10** |" in docs_v and "1.0.10" in docs_map
          and "1.0.10" in feat and "1.0.10" in site
          and "muteOnStart" in readme and "muteCleared" in readme
          and "muteOnStart" in docs_v and "muteOnStart" in docs_map
          and "muteOnStart" in feat and "muteOnStart" in site)
