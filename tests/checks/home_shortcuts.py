"""정적 검사 모듈: home_shortcuts (5개 검사)."""
import re
import shutil
import subprocess
from pathlib import Path

from checks._common import ROOT, JS_DIR, check, log, method_body, _vector_xml, _aapt2_icon_compile, js_guard_names


def check_home():
    """홈 화면(1.0.80 초슬림): 시계·날짜·인사·가운데 검색창 없이 맨 위부터 바로가기, 광고 차단 한 줄 카드,
    1.0.82: 어느 폭에서나 6열 + `+ 추가` 옆 `🎤 말로 추가` 타일(창 없이 바로 음성 인식) + 키보드가 올라와도 창 위가 안 잘리게"""
    log("홈 화면 (home.html)")
    src = (ROOT / "app/src/main/assets/home.html").read_text(encoding="utf-8")
    check("시계·날짜·인사말 없음", not re.search(r'id="(clock|date|hello)"|class="top"', src))
    check("가운데 검색창·AI 카드 없음", not re.search(r'class="search"|id="sform"|id="q"|id="aiBtn"', src))
    check("맨 위부터 바로가기 머리 (그 위에 아무것도 없음)",
          re.search(r"<body>\s*<div class=\"section\">", src) is not None
          and src.index('class="section"') < src.index('id="grid"'))
    check("광고 차단 한 줄 카드 있음", 'id="statsRow"' in src and '지금까지 광고' in src)
    # 1.0.82: 전면 커버·펼친 세로·펼친 가로 모두 6열 고정 (사용자: 폭마다 열 수가 바뀌면 헷갈림)
    check("어느 화면 폭에서도 6열 고정",
          src.count("repeat(6, minmax(0, 1fr))") == 1
          and "repeat(4, minmax(0, 1fr))" not in src and "repeat(5, minmax(0, 1fr))" not in src)
    check("좁은 폭(전면 커버)에서는 여백·아이콘만 줄여 6칸이 안 겹치게",
          re.search(r"@media \(max-width: 639px\)[\s\S]*?\.grid \{[^}]*padding: 0 12px", src) is not None
          and re.search(r"@media \(max-width: 639px\)[\s\S]*?\.icon \{[^}]*width: 46px", src) is not None)
    check("타일 아이콘은 넓은 화면 54px 그대로 (좁은 폭에서만 46px)",
          bool(re.search(r"\.icon\s*\{[^}]*width:\s*54px", src)))
    check("화면 높이가 바뀌면 맨 위로 (topAlign)",
          "function topAlign" in src and "window.addEventListener('resize'" in src)
    check("높이 변경에 스크롤이 따라 움직이지 않게 (overflow-anchor: none)", "overflow-anchor: none" in src)
    # 1.0.82: 🎤 말로 추가를 추가 창에서 빼고, 홈 그리드 `+ 추가` 바로 옆 타일로 (창을 거치지 않고 바로 음성 인식)
    check("추가 창에는 🎤 버튼이 없음 (이름·주소·넣을 곳만)",
          'id="micBtn"' not in src and 'class="mic"' not in src)
    r = src[src.index("function render()"):]
    r = r[:r.index("window.refreshDials")] if "window.refreshDials" in r else r
    check("홈 그리드 `+ 추가` 바로 다음 칸이 `말로 추가` 타일",
          "'add')" in r and "'add voice'" in r and r.index("'add')") < r.index("'add voice'")
          and '<div class="name">말로 추가</div>' in r)
    check("`말로 추가` 타일은 창을 거치지 않고 곧바로 음성 인식 (B.voiceShortcut)",
          "B.voiceShortcut()" in r and "closeModal(); B.voiceShortcut" not in src)
    check("두 타일은 같은 점선 규격 (.add · .voice 공용)", ".add .icon, .voice .icon" in src)
    check("편집 중에는 `말로 추가` 타일을 감춤", "body.edit .voice" in src)
    # 키보드가 올라와 화면이 좁아져도 창 맨 위(제목·이름 칸)가 위로 잘리지 않게
    check("추가 창은 넘치면 스크롤 (overflow-y: auto)",
          re.search(r"\.modal\s*\{[^}]*overflow-y:\s*auto", src) is not None)
    # 1.0.90: 아래에서 올라오는 시트 → 화면 가운데 둥근 카드 (margin: auto 로 가운데·넘치면 위부터 스크롤)
    check("추가 창은 가운데 둥근 카드 (max-width 360px · 모서리 24px)",
          re.search(r"\.sheet\s*\{[^}]*max-width:\s*360px", src) is not None
          and re.search(r"\.sheet\s*\{[^}]*border-radius:\s*24px", src) is not None)
    check("추가 창은 넘치면 위부터 보이게 (sheet margin: auto, 아래 붙임 고정 아님)",
          re.search(r"\.sheet\s*\{[^}]*margin:\s*auto", src) is not None
          and "align-items: flex-end" not in src)

def check_shortcut_drag():
    """1.0.85: 홈에서 끌어 순서 이동 · 겹쳐서 폴더 (화면 JS + 저장은 자바 Pure)
    - 끌기 시작: 편집 모드에서 바로 / 평소에는 450ms 꾹 누르기, 8px 움직이면 취소 (탭·스크롤과 안 겹침)
    - 놓을 곳 표시: 끼워 넣기 막대(ins-) · 폴더 미리보기(drop-)
    - 저장은 Bridge가 화면 스레드 밖에서 하니까 store.saveQuiet (refreshHome을 부르면 안 됨)"""
    log("바로가기 끌기·겹쳐서 폴더 (home.html · Bridge · ShortcutFolderStore)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    home = (ROOT / "app/src/main/assets/home.html").read_text(encoding="utf-8")
    br = (jd / "Bridge.java").read_text(encoding="utf-8")
    st = (jd / "ShortcutFolderStore.java").read_text(encoding="utf-8")
    sf = (jd / "ShortcutFolderSheet.java").read_text(encoding="utf-8")
    check("홈에는 바깥 타입만 그리기 (폴더 안 사이트는 폴더에서)",
          "dials.filter(function (d) { return !d.f; })" in home)
    check("편집 중에는 바로, 평소에는 450ms 꾹 눌러 끌기 시작",
          "LONG_PRESS_MS = 450" in home and "contains('edit') ? 'edit' : 'tap'" in home)
    check("꾹 누르기 전에 8px 넘게 움직이면 끌기가 아님 (스크롤·탭)",
          "MOVE_CANCEL = 8" in home and "pending.mode !== 'edit'" in home)
    check("`-`·`+ 추가`·`말로 추가`는 끌기 제외",
          "closest('.del')" in home and "isAddTile(t)" in home and "isAddTile(el)" in home)
    check("대상 아이콘 가운데(폭의 0.5)에서만 겹쳐 놓기, 폴더는 겹쳐 놓기 없음",
          "GROUP_RATIO = 0.5" in home and "if (!drag.dir)" in home)
    check("놓을 자리(ins-)·폴더 미리보기(drop-group/drop-into) 표시",
          "ins-before" in home and "drop-group" in home and "drop-into" in home)
    check("순서 바꾸기는 reorderDials, 겹쳐 놓기는 groupDials로 저장 요청",
          "B.reorderDials(d.key, d.insertAt)" in home and "B.groupDials(d.key, ontoKey)" in home)
    check("폴더를 홈에서 지우면 안 사이트를 홈으로 내림",
          "isDir && x.f === d.n ? { n: x.n, u: x.u } : x" in home)
    check("Bridge에 reorderDials·groupDials가 있고 홈에서만 받음",
          "public String reorderDials(" in br and "public String groupDials(" in br
          and br.count("if (!MainActivity.isHome(a.currentUrl)) return \"\";") >= 2)
    check("Bridge는 화면 스레드 밖 → saveQuiet (refreshHome 안 부름)",
          "store.saveQuiet(next)" in br and "void refreshHome" in st)
    check("겹쳐 놓기 규칙: 새 폴더 이름·기존 폴더에 넣기·폴더는 대상 아님",
          "static List<Item> group(" in st and "static String newFolderName(" in st
          and "from == null || from.dir || !from.folder.isEmpty()" in st)
    check("폴더 안 순서(위/아래)·홈으로 꺼내기", "reorderIn(" in st and "moveInFolder(" in st
          and "\"위로 이동\"" in sf and "\"아래로 이동\"" in sf and "\"홈으로 꺼내기\"" in sf)

def check_home_long_press_1093():
    """1.0.93 (폴드8 실기기 피드백 2건)
    ① 홈 바로가기를 꾹 누르면 뜨던 웹뷰 이미지 메뉴(구글 렌즈·이미지 저장·이미지 주소 복사·이미지만 크게 보기)
       를 홈에서는 절대 띄우지 않는다 — 두 그물: `BgWebView.showContextMenu`가 false(super 안 부름),
       `BrowserWebView.onCreateContextMenu`가 `menu.clear()`. 판단은 `HomePress`(안드로이드 없이 확인).
    ② `+ 추가` 창은 더 컴팩트(패딩 14px 16px)하고, 화면이 짧아지면(`max-height: 520px`) 가운데가 아니라
       위(8px)에 붙어 [취소][추가]가 스크롤 없이 다 보인다 (웹 테스트 `test_home_modal_1093`).
    """
    log("홈 길게 누르기 메뉴 막기 · 추가 창 컴팩트 (1.0.93)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    hp = (jd / "HomePress.java").read_text(encoding="utf-8")
    ma = (jd / "MainActivity.java").read_text(encoding="utf-8")
    home = (ROOT / "app/src/main/assets/home.html").read_text(encoding="utf-8")
    misc = (ROOT / "tests/web/test_misc.py").read_text(encoding="utf-8")

    show = method_body(bw, "showContextMenu") or ""
    check("홈에서는 웹뷰 길게 누르기 메뉴를 열지 않음 (showContextMenu → false)",
          "if (homePressBlocked()) return false;" in show and "super.showContextMenu()" in show, show[:200])
    ccm = method_body(bw, "onCreateContextMenu") or ""
    check("두 번째 그물: 홈이면 메뉴 항목을 하나도 넣지 않음 (menu.clear)",
          "if (homePressBlocked()) {" in ccm and "menu.clear();" in ccm
          and ccm.index("menu.clear()") < ccm.index("getHitTestResult"), ccm[:200])
    blocked = method_body(bw, "homePressBlocked") or ""
    check("판단은 HomePress 한 곳에 (웹뷰 주소·현재 주소 둘 다 봄)",
          "HomePress.hidesLongPressMenu(" in blocked and "a.currentUrl" in blocked
          and "getUrl()" in blocked, blocked)
    check("홈 판정 규칙은 HomeUrl 한 곳 (1.0.130 — MainActivity.isHome·HomePress.isAsset이 그리로)",
          "return HomeUrl.isAsset(url);" in hp and "return HomeUrl.isHome(url);" in ma, hp[:200])
    hpc = (ROOT / "tests/HomePressCheck.java").read_text(encoding="utf-8")
    check("HomePressCheck가 홈·웹·null 판단을 확인함",
          "HomePress.hidesLongPressMenu(" in hpc and "isAsset" in hpc)
    check("타일 그림은 손가락을 받지 않음 (.icon img: pointer-events·user-drag·touch-callout none)",
          all(re.search(r"\.icon img \{[^}]*" + p + r":\s*none", home) is not None
              for p in ("pointer-events", "-webkit-user-drag", "-webkit-touch-callout")))

    check("추가 창 카드는 컴팩트 (패딩 14px 16px)",
          re.search(r"\.sheet \{[^}]*padding: 14px 16px", home) is not None)
    check("짧은 화면(키보드)에서는 카드를 위에 붙임 (max-height 520px · flex-start · 위 8px)",
          re.search(r"@media \(max-height: 520px\) \{[\s\S]*?align-items: flex-start", home) is not None
          and re.search(r"@media \(max-height: 520px\) \{[\s\S]*?padding: 16px; padding-top: 8px;",
                        home) is not None)
    check("카드 높이를 화면−16px로 묶고 넘칠 때만 카드 안 스크롤",
          "max-height: calc(100vh - 16px); max-height: calc(100dvh - 16px)" in home
          and re.search(r"\.sheet \{\s*margin: 0 auto;\s*max-height", home) is not None
          and "overflow-y: auto" in home)
    check("웹 테스트가 360×260·360×300에서 [취소][추가]가 다 보이는지 확인",
          "async def test_home_modal_1093" in misc and "(360, 260)" in misc
          and "(360, 300)" in misc and "test_home_modal_1093" in misc[misc.index("TESTS = ["):])
    check("웹 테스트가 타일 그림의 손가락 규칙을 확인", "async def test_home_long_press_1093" in misc
          and "test_home_long_press_1093" in misc[misc.index("TESTS = ["):])

def check_home_dials_restore_1113():
    """1.0.113 (사용자 제보 45544): 앱을 다시 열면 홈 바로가기가 텅 빈 화면.
    - 원인: 홈은 첫 스크립트에서 `Bridge.getDials()`를 부르는데, 그 함수는 `MainActivity.isHome(a.currentUrl)`일 때만
      바로가기를 돌려준다. `web.restoreState`로 홈을 복원하거나 `RELOAD_URL`로 홈을 다시 열면 **페이지가 먼저 뜨고
      `currentUrl`은 아직 `""`**라 `[]`가 그려졌다.
    - 고침 ① `MainActivity.onCreate`: 복원 직후 `currentUrl = HomeRestore.adopt(web.getUrl(), currentUrl)`,
      홈이면 `bars.updateUrlBar`·`updateNav`까지. `again`(RELOAD_URL)이 홈이면 `HomeRestore.reopenHome` → `bars.goHome()`.
    - 고침 ② `BrowserWebView.onPageFinished`: 홈이면 `a.currentUrl = url` + `HomeRestore.REDRAW_JS`(타일이 하나도
      없을 때만 `refreshDials()`) — 캐시에서 되살아나 onPageStarted가 안 와도 채워진다.
    - 판단은 `HomeRestore`(안드로이드 없이 `tests/HomeRestoreCheck`가 확인), 홈 쪽은 `test_misc.test_home_dials_restore_1113`.
    """
    log("앱 복원 뒤 홈 바로가기 빈 화면 고치기 (1.0.113)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    hr = (jd / "HomeRestore.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    st = (jd / "ShortcutFolderStore.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/HomeRestoreCheck.java").read_text(encoding="utf-8")
    misc = (ROOT / "tests/web/test_misc.py").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/shortcuts-folders.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    check("HomeRestore는 순수 판단 (안드로이드 import 없음)",
          "import android" not in hr and "static String adopt(String restored, String current)" in hr
          and "static boolean reopenHome(String again)" in hr)
    check("빈 값이면 지금 currentUrl을 그대로 둠", "return t.isEmpty() ? current : t;" in hr)
    check("RELOAD_URL의 홈 판단은 한 곳(HomeUrl.isHome — 1.0.130)", "return HomeUrl.isHome(again);" in hr)
    check("홈 다시 그리기 스크립트는 타일이 없을 때만", "if(window.refreshDials" in hr
          and "#grid .tile:not(.add)" in hr and "refreshDials();" in hr)

    restore = method_body(main, "onCreate") or ""
    check("복원 직후 복원된 주소로 currentUrl을 맞춤",
          "web.restoreState(savedInstanceState) != null" in restore
          and "currentUrl = HomeRestore.adopt(web.getUrl(), currentUrl);" in restore, restore[:400])
    check("홈이면 상단 바도 홈 모양으로 (updateUrlBar·updateNav)",
          "if (MainActivity.isHome(currentUrl)) {" in restore and "bars.updateUrlBar(currentUrl);" in restore
          and "bars.updateNav();" in restore)
    check("RELOAD_URL이 홈이면 goHome으로 연다 (currentUrl 먼저)",
          "currentUrl = again;" in restore and "if (HomeRestore.reopenHome(again)) bars.goHome(); else web.loadUrl(again);"
          in restore)
    check("MainActivity는 그 4~6줄만 (재그리기·타이머 없음)",
          "refreshDials" not in main and "REDRAW" not in main)

    fin = method_body(bw, "onPageFinished") or ""
    check("홈이면 onPageFinished에서 currentUrl을 맞춤", "if (MainActivity.isHome(url)) {" in fin
          and "a.currentUrl = url;" in fin, fin[-400:])
    check("홈이면 HomeRestore.REDRAW_JS를 보냄", "view.evaluateJavascript(HomeRestore.REDRAW_JS, null);" in fin)
    check("onPageStarted의 currentUrl 갱신은 그대로", "a.currentUrl = url;" in (method_body(bw, "onPageStarted") or ""))
    check("저장 뒤 홈 다시 그리기는 지금도 refreshDials (함수 이름 같음)",
          "window.refreshDials && refreshDials()" in st)

    check("순수 확인 HomeRestoreCheck가 복원·재열기·재그리기를 확인",
          "HomeRestore.adopt" in chk and "HomeRestore.reopenHome" in chk and "HomeRestore.REDRAW_JS" in chk)
    check("홈 테스트 test_home_dials_restore_1113이 misc에 있음",
          "test_home_dials_restore_1113" in misc and "test_home_dials_restore_1113]" in misc)
    check("홈 테스트가 문제를 그대로 재현 (currentUrl 빈 동안 [])",
          "window.__appHome" in misc and "'[]'" in misc)

    check("기능 문서가 1.0.113 복원 문제를 적음",
          "1.0.113" in docs and "currentUrl" in docs and "refreshDials" in docs and "restoreState" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.113"]
    check("VERSIONS 1.0.113 행에 바로가기·복원을 적음",
          bool(row) and "바로가기" in row[0][1] and "currentUrl" in row[0][1], row[0][0] if row else "표 없음")
    check("README·파일 지도가 앱을 다시 열어도 바로가기가 남는다고 적음",
          "다시 열어도" in readme and "1.0.113" in map_md)

def check_dials_save_129():
    """1.0.129 (코드 감사): 바로가기 저장 실패를 성공처럼 돌려주지 않는다

    `Bridge.reorderDials`·`groupDials`가 `saveQuiet`의 true/false를 보고, 실패면 `""` — home.html은
    `""`를 받으면 지금 모습을 그대로 다시 그린다(기존 규약: `if (!json) { render(); return; }`).
    """
    log("바로가기 저장 실패 처리 (1.0.129)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    br = (jd / "Bridge.java").read_text(encoding="utf-8")
    home = (ROOT / "app/src/main/assets/home.html").read_text(encoding="utf-8")
    chk = (ROOT / "tests/ShortcutFolderCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/shortcuts-folders.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")

    check("reorderDials·groupDials가 저장 실패면 \"\" 반환 (2곳)",
          br.count('if (!a.shortcuts.store.saveQuiet(next)) return "";') == 2)
    check("저장 성공 때만 새 목록 JSON을 돌려줌",
          br.count("return ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.clean(next));") == 2)
    check("home.html은 빈 응답이면 지금 모습을 다시 그림 (기존 규약)",
          "if (!json) { render(); return; }" in home and "if (j) { try { dials = JSON.parse(j) || dials; } catch (e) {} }" in home)
    check("ShortcutFolderCheck가 저장 형식·순서를 확인",
          "1.0.129" in chk and "저장 형식이 새 순서 그대로" in chk)
    check("기능 문서 shortcuts-folders가 저장 실패를 적음",
          "1.0.129" in docs and "saveQuiet" in docs and "저장 실패" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.129"]
    check("VERSIONS 1.0.129 행에 바로가기 저장 실패를 적음",
          bool(row) and "reorderDials" in row[0][1] and "saveQuiet" in row[0][1],
          row[0][1][:80] if row else "표 없음")

def check_address_drop_282():
    """2.0.82: 주소창 즐겨찾기 드롭다운 (삼성 인터넷 스타일 · 무제한 · 1,000개 이상 스크롤)

    독립 모듈 AddressShortcutDrop(Feature) — MainActivity 필드·features 한 줄, BrowserBars 훅 두 줄만 연결.
    외부 라이브러리 없이 GridView + ViewHolder 재활용, Dialog가 아니라 rootView 겹침 뷰(주소창 포커스 유지).
    """
    log("주소창 즐겨찾기 드롭다운 (2.0.82)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    drop = (jd / "AddressShortcutDrop.java").read_text(encoding="utf-8")
    ma = (jd / "MainActivity.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    sheet = (jd / "SheetUi.java").read_text(encoding="utf-8")
    store = (jd / "ShortcutFolderStore.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/AddressShortcutDropCheck.java").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/shortcuts-folders.md").read_text(encoding="utf-8")

    check("AddressShortcutDrop은 독립 Feature 모듈", "final class AddressShortcutDrop implements Feature" in drop)
    check("MainActivity 필드 + features 목록에 있음 (shortcuts 바로 뒤)",
          "final AddressShortcutDrop shortcutDrop = new AddressShortcutDrop(this);" in ma
          and "shortcuts, shortcutDrop, menu" in ma)
    check("BrowserBars 연결은 포커스·텍스트 훅 두 곳만",
          "a.shortcutDrop.onAddressFocus(hasFocus);" in bars
          and "a.shortcutDrop.onAddressTextChanged(s == null ? \"\" : s.toString());" in bars)
    check("브라우저 바 모양 적용 전에 드롭다운 훅이 불림 (applyBarMode 순서 유지)",
          bars.index("a.shortcutDrop.onAddressFocus(hasFocus);") < bars.index("applyBarMode();", bars.index("setOnFocusChangeListener")))
    check("시스템바·핵심 파일 무수정 — 드롭다운은 그 조율 도우미를 부르지 않음",
          "a.theme." not in drop and "a.fullscreenBar." not in drop and "a.video." not in drop
          and "a.bars." in drop and "a.shortcuts." in drop)
    check("Dialog가 아니라 rootView 겹침 뷰",
          "new Dialog(" not in drop and "a.rootView.addView(" in drop and "a.rootView.removeView(" in drop)
    check("GridView + ViewHolder 재활용 (외부 라이브러리 없음)",
          "new GridView(a)" in drop and "extends BaseAdapter" in drop
          and "convertView == null" in drop and "getTag()" in drop and "RecyclerView" not in drop)
    check("열 수: 폰 세로 4~5열, 600dp 이상 6~8열",
          "if (widthDp >= 600)" in drop and "return widthDp >= 360 ? 5 : 4;" in drop
          and "if (widthDp >= 960) return 8;" in drop and "if (widthDp >= 780) return 7;" in drop)
    check("높이 제한이 62~70% (66%)", "MAX_PANEL_FRACTION = 0.66f" in drop)
    check("폴더 들어가기 + ← 전체로 돌아오기", "browseFolder = it.name;" in drop and "\"← 전체\"" in drop
          and "browseFolder = \"\";" in drop)
    check("입력 실시간 필터 · 매칭 0개면 패널만 숨김",
          "query = Pure.queryFor(baseline, text);" in drop and "if (list.isEmpty()) {" in drop
          and "hidePanelOnly();" in drop)
    check("바깥 스크림 택 → 드롭다운만 닫힘 · 뒤로 가기는 BackOrder.PANEL(onBack)",
          "scrim.setOnClickListener(v -> hidePanelOnly());" in drop
          and "public boolean onBack() {" in drop and "hidePanelOnly();   // 드롭다운만 닫힘" in drop)
    check("바로가기 탭 → 이동 + 패널 닫힘 + 키보드 내림",
          "hidePanel();" in drop and "a.urlBar.clearFocus();" in drop and "a.bars.hideKeyboard();" in drop
          and "a.web.loadUrl(url);" in drop)
    check("편집 버튼 → 격자 그대로 편집 모드 (2.0.83에서 기존 시트 대신)",
          "SheetUi.button(a, \"편집\"" in drop and "editMode = !editMode;" in drop
          and "a.shortcuts.showFolder(" not in drop and "a.shortcuts.show();" not in drop)
    check("파비콘은 SheetUi 캐시 공유 + 재활용 칸 태그 보호",
          "SheetUi.cachedIcon(host)" in drop and "SheetUi.fetchIconFor(host)" in drop
          and "if (!host.equals(v.getTag())) return;" in drop
          and "static Bitmap cachedIcon(String host)" in sheet and "static Bitmap fetchIconFor(String host)" in sheet)
    check("Pure에 안드로이드 import 없음", "android." not in drop[drop.index("static final class Pure"):])
    check("1,200개 무제한 수용 확인 테스트", "AddressShortcutDrop.Pure" in chk and "1,200개" in chk
          and "1202" in chk and "columns(" in chk)
    check("저장소 clean이 HashSet으로 빠르게 (1,000개 이상)",
          "java.util.HashSet<String> urls = new java.util.HashSet<>();" in store)
    check("파일 지도·기능 문서·버전 기록에 2.0.82", "AddressShortcutDrop.java" in map_md
          and "2.0.82" in docs and "AddressShortcutDrop.java" in docs
          and "2.0.82" in vers and "AddressShortcutDrop.java" in vers)


def check_address_drop_283():
    """2.0.83: 주소창 즐겨찾기 드롭다운 마지막 줄 잘림 수정 + 격자 그대로 편집 모드(✕ 배지 즉시 삭제).

    - 칸 높이 104dp 이상, 이름 글자 dp 고정(시스템 글자 크기 무관), 격자 위아래 패딩을 높이 계산에 포함
    - 편집 버튼 → editMode 토글(편집/완료), 제목 "즐겨찾기 편집"·"폴더명 · 편집", 담기 버튼 숨김
    - 편집 중 빨간 ✕ 배지: 바로가기·폴더 즉시 삭제(store.remove / store.removeFolder) + 별·목록 갱신
    - 편집 중 폴더 타일 본체를 누르면 폴더 안으로, 뒤로 가기는 편집만 먼저 해제
    """
    log("주소창 즐겨찾기 드롭다운 잘림 수정 + 편집 모드 (2.0.83)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    drop = (jd / "AddressShortcutDrop.java").read_text(encoding="utf-8")
    store = (jd / "ShortcutFolderStore.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/AddressShortcutDropCheck.java").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/shortcuts-folders.md").read_text(encoding="utf-8")

    m = re.search(r"static final int ROW_H_DP = (\d+);", drop)
    check("2.0.83: 칸 높이 ROW_H_DP 104 이상", bool(m) and int(m.group(1)) >= 104)
    m = re.search(r"static final int NAME_H_DP = (\d+);", drop)
    check("2.0.83: 이름 두 줄 영역 NAME_H_DP 30 이상", bool(m) and int(m.group(1)) >= 30)
    check("2.0.83: 이름 글자를 dp 고정 + includeFontPadding 끔 (시스템 글자 크기 무관)",
          "name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);" in drop
          and "name.setIncludeFontPadding(false);" in drop)
    check("2.0.83: 이름 2줄 말줄임 유지", "name.setMaxLines(2);" in drop
          and "TextUtils.TruncateAt.END" in drop and "name.setSingleLine(false);" in drop)
    check("2.0.83: 격자 높이 계산에 위아래 패딩 포함", "static final int GRID_PAD_DP = 2;" in drop
          and "a.dp(GRID_PAD_DP), maxGrid);" in drop and "grid.setPadding(0, a.dp(GRID_PAD_DP), 0, a.dp(GRID_PAD_DP));" in drop
          and "(long) Math.max(0, padPx) * 2" in drop)

    check("2.0.83: 편집 상태 필드 + 닫을 때 초기화", "private boolean editMode = false;" in drop
          and "open = false;\n        editMode = false;" in drop)
    check("2.0.83: 편집 버튼은 편집↔완료 토글", "editMode = !editMode;" in drop
          and "editBtn.setText(Pure.editLabel(editMode));" in drop
          and 'return editMode ? "완료" : "편집";' in drop)
    check("2.0.83: 편집 중 제목 — 즐겨찾기 편집 / 폴더명 · 편집",
          "Pure.titleText(filtering, inFolder, browseFolder, editMode)" in drop
          and 'return editMode ? "즐겨찾기 편집" : "즐겨찾기";' in drop
          and 'editMode ? folder + " · 편집" : folder;' in drop)
    check("2.0.83: 편집 중 + 현재 페이지 추가 숨김", "addBtn.setVisibility(canAdd && !editMode ? View.VISIBLE : View.GONE);" in drop)
    check("2.0.83: 편집 중 뒤로 가기는 편집만 먼저 해제",
          "// 2.0.83: 편집 중 뒤로 가기는 패널을 닫기 전에 편집만 먼저 끝낸다" in drop
          and drop.index("private boolean editMode") < drop.index("editMode = false;\n            render();\n            return true;"))

    check("2.0.83: 셀마다 빨간 원형 ✕ 배지 (아이콘 오른쪽 위, 편집 중에만 보임)",
          'deleteBadge.setText("✕");' in drop and "badgeBg.setColor(0xFFE53935);" in drop
          and "Gravity.TOP | Gravity.END" in drop
          and "deleteBadge.setVisibility(editMode ? View.VISIBLE : View.GONE);" in drop
          and "deleteBadge.setOnClickListener(v -> deleteByBadge(it));" in drop)
    check("2.0.83: 배지 — 바로가기 remove(url)·폴더 removeFolder(name)",
          "boolean remove(String url)" in store and "boolean removeFolder(String name)" in store
          and "store.removeFolder(it.name);" in drop and "store.remove(it.url);" in drop)
    check("2.0.83: 삭제 뒤 별·목록·화면 바로 갱신", "a.shortcuts.refreshStar();" in drop
          and "refreshAll();\n        render();" in drop)
    check("2.0.84: 편집 중 삭제·토글은 보던 스크롤 자리 유지", "private boolean keepScroll = false;" in drop
          and "grid.setSelectionFromTop(keepFirst, keepTop);" in drop
          and "if (keepScroll) {" in drop and "keepScroll = true;" in drop
          and "2.0.84" in vers)
    check("2.0.83: 편집 중 바로가기 타일 누르면 삭제(이동 안 함)·폴더 타일 누르면 폴더 안으로",
          "if (editMode) {\n            // 2.0.83: 편집 중 폴더 타일은 안으로 들어가" in drop
          and "deleteShortcut(it);" in drop and "browseFolder = it.name;" in drop)
    check("2.0.83: 편집 모드는 시스템바 관련 조율 도우미를 부르지 않음",
          "a.theme." not in drop and "a.fullscreenBar." not in drop and "a.video." not in drop)
    check("2.0.83: 자바 확인 테스트에 편집 문구·칸 높이 확인", "AddressShortcutDrop.ROW_H_DP >= 104" in chk
          and "titleText" in chk and "editLabel" in chk and "gridHeight(15, 5, 104, 4, 2, 2000)" in chk)
    check("2.0.83: 버전 기록·기능 문서에 2.0.83", "2.0.83" in vers and "2.0.83" in docs)
