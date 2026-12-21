"""정적 검사 모듈: ui_theme (14개 검사)."""
import re
import shutil
import subprocess
from pathlib import Path

from checks._common import ROOT, JS_DIR, check, log, method_body, _vector_xml, _aapt2_icon_compile, js_guard_names


def check_address_bar():
    """주소창 세 모양(1.0.80): 홈 미니 ↔ 웹 일반 ↔ 누르면 전체 폭 확장 + ✦ AI · →"""
    log("주소창 모양 (미니·일반·확장)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    # 주소 알약 만들기·모양은 BrowserBars로 나갔다 (1.0.87) — 검사는 그 파일에서
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    body = method_body(bars, "applyBarMode")
    check("applyBarMode가 있음", body is not None)
    body = body or ""
    # 누르면: 돋보기·AI 칩·→ 가 보이고 주변 버튼(방패·☆·⟳)은 접힘
    # 2.0.25: 방패를 상단 바에서 뺐다 — 알약 왼쪽은 누를 때·홈에서만 돋보기
    check("누르면 왼쪽이 돋보기 (방패 없음 — 2.0.25)",
          "searchIcon.setVisibility(focus || home" in body
          and "shieldBox" not in bars and "SHIELD_DP" not in bars)
    check("누르면 ✦ AI 칩이 나타남", "aiChip.setVisibility(focus ? View.VISIBLE : View.GONE)" in body)
    check("누르면 ⟳ 은 접힘", "reloadBtn.setVisibility(focus ? View.GONE : View.VISIBLE)" in body)
    check("누르면 알약에 강조색 테두리",
          re.search(r"pill\.setStroke\((?:a\.)?dp\(2\), (?:a\.)?accent\(\)\)", body) is not None)
    check("누르면 ⇊·쇼츠 칩·⛶·☆ 도 다시 배치",
          all(x in body for x in ("autoScroll.updateButton()", "yt.updateShortsButtons()",
                                  "video.updateFab()", "shortcuts.refreshStar()")))
    # 누를 때/풀 때 알약 모양을 다시 잡는 곳
    i = bars.find("setOnFocusChangeListener")
    seg = (bars[i:i + 700].split("});")[0] if i >= 0 else "")
    check("주소창 포커스가 바뀌면 applyBarMode", "applyBarMode()" in seg, seg[:120])
    check("페이지가 바뀌면 applyBarMode (홈 ↔ 웹)",
          "applyBarMode();" in (method_body(bars, "updateUrlBar") or ""))
    # 홈에서는 ⛶ 가 보이고(시안), ⇊·☆ 는 숨김
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    fab = method_body(vc, "updateFab") or ""
    check("⛶ 는 홈에서도 보임 (주소창 누를 때만 접힘)",
          "!a.urlBar.hasFocus()" in fab and "isHome" not in fab)
    asrc = (jd / "AutoScroll.java").read_text(encoding="utf-8")
    check("⇊ 는 홈·주소창 누를 때 숨김", "isHome(a.currentUrl) || a.urlBar.hasFocus()" in asrc)
    sf = (jd / "ShortcutFolderSheet.java").read_text(encoding="utf-8")
    check("☆ 는 홈·주소창 누를 때 숨김", "home || a.urlBar.hasFocus()" in sf)

def check_theme():
    """테마는 화이트·다크 두 가지 (1.0.83) + 켜짐 표시 알약 + AI/번역 활성 표시
    색 6가지를 없애고 포인트 색을 하나로 통일했으니, 대비가 테마마다 달라지는 곳이 없어야 한다."""
    log("테마 (화이트·다크) · 켜짐 표시")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    ma = (jd / "MainActivity.java").read_text(encoding="utf-8")
    check("테마 색 6가지 코드는 없다", "THEME_COLORS" not in ma and "static final String[] THEME_NAMES" not in ma)
    # 2.0.72: 테마 목록은 UiTheme 한 곳 (화이트·다크·누아르) — 두 개뿐이라는 가정을 없앴다
    ut = (jd / "UiTheme.java").read_text(encoding="utf-8")
    check("테마 목록은 UiTheme 한 곳 (화이트·다크·누아르, 2.0.72)",
          'NAMES = {"화이트", "다크", "누아르"}' in ut and "UI_THEME_NAMES = UiTheme.NAMES;" in ma
          and "LIGHT = 0, DARK = 1, NOIR = 2" in ut)
    check("이름표를 번호로 바로 꺼내는 곳이 없다 (UI_THEME_NAMES[ — 범위 밖이면 꺼짐)",
          not any("UI_THEME_NAMES[" in f.read_text(encoding="utf-8") for f in jd.glob("*.java")))
    check("저장값이 0/1이라고 가정하지 않는다 (attachBaseContext·onConfigurationChanged는 UiTheme.valid/night)",
          "UiTheme.night(t)" in (method_body(ma, "attachBaseContext") or "")
          and "UiTheme.valid(forced) && isNight() != UiTheme.night(forced)" in ma
          and "t != UI_LIGHT && t != UI_DARK" not in ma)
    check("setUiTheme은 고른 번호 그대로 (다크가 아니면 화이트 분기 없음)",
          "int want = UiTheme.pick(idx);" in (method_body(ma, "setUiTheme") or "")
          and "idx == UI_DARK ? UI_DARK : UI_LIGHT" not in ma)
    check("지금 테마는 화면을 만들 때 읽은 값 (isNight만 보면 누아르가 다크로 읽힘)",
          "UiTheme.current(themeBuilt, isNight())" in (method_body(ma, "uiTheme") or ""))
    check("모든 색은 color() 하나를 지나고, 누아르는 거기서 색표로 바꾼다",
          "UiTheme.noirColor(getResources().getResourceEntryName(res))" in (method_body(ma, "color") or ""))
    colors_xml = (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
    names = re.findall(r'\{"(\w+)", "#[0-9A-F]{6}"\}', ut)
    check("누아르 색표의 이름이 모두 colors.xml에 있다 (오타면 그 색만 다크로 남음)",
          bool(names) and all(f'name="{n}"' in colors_xml for n in names), names)
    # 2.0.73 누아르 스티치 — 누아르 + 스위치일 때만, 화이트·다크는 바탕 그대로
    lt = (jd / "Leather.java").read_text(encoding="utf-8")
    check("스티치는 누아르 + 스위치(기본 켬)일 때만 (2.0.73)",
          "return a.noir() && a.prefs.getBoolean(Prefs.NOIR_STITCH, true);" in lt
          and "if (!stitchOn(a)) return base;" in lt)
    check("스티치 넣는 곳: 카드 · 더보기 카드 · 바 가장자리 · 주소창 알약 (2.0.73)",
          "STITCH_RECT, stitchInsetDp, 4)" in lt
          and "Leather.card(a, 4)" in (jd / "BrowserMenu.java").read_text(encoding="utf-8")
          and "Leather.STITCH_BOTTOM" in (jd / "ThemeHelper.java").read_text(encoding="utf-8")
          and "Leather.STITCH_TOP" in (jd / "ThemeHelper.java").read_text(encoding="utf-8")
          and "Leather.withStitch(a, pill, Leather.STITCH_RECT" in (jd / "BrowserBars.java").read_text(encoding="utf-8"))
    md = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    check("테마 카드에 '스티치 선' 스위치 — 누르면 저장 + 바로 다시 칠함 (2.0.73)",
          '"스티치 선"' in md and "putBoolean(Prefs.NOIR_STITCH, on)" in md and "a.applyTheme();" in md)
    check("스티치 그리기는 크기를 그릴 때 잰다 (폴드 접기·펴기) · 작으면 안 그림",
          "Rect b = getBounds();" in lt and "b.width() <= 2 * inset" in lt)
    check("앱 설정에서 고른 uiMode로 자원을 감쌈 (화이트/다크 강제)",
          "base.createConfigurationContext(c)" in (method_body(ma, "attachBaseContext") or ""))
    check("테마를 바꾸면 화면을 다시 만들고 보던 페이지는 RELOAD_URL로 잇기",
          "this::recreate" in ma and "Prefs.RELOAD_URL" in ma)
    check("다크도 밝은 강조색 하나로 (섞어 보정 안 함)",
          "int accent() {\n        return color(R.color.accent);" in ma)
    # colors.xml: 두 테마에 같은 이름의 강조색 토큰이 있고, 다크 값이 밝은 파랑
    light = (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
    dark = (ROOT / "app/src/main/res/values-night/colors.xml").read_text(encoding="utf-8")
    check("화이트 강조색 #1667D9 · 다크 강조색 #8AB4F8",
          '<color name="accent">#1667D9</color>' in light and '<color name="accent">#8AB4F8</color>' in dark)
    check("켜짐 바탕(accent_soft)·강조색 위 글자(on_accent) 토큰",
          all(f'name="{n}"' in light and f'name="{n}"' in dark for n in ("accent_soft", "on_accent")))
    # 하단 바: 켜지면 옅은 알약 + 강조색 (아이콘만 바뀌면 다크에서 안 보임) — 칸 만들기는 BrowserBars로 나갔다 (1.0.87)
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    bt = bars[bars.index("static final class BarItem"):]
    bt = bt[:bt.index("BarItem barItem(View icon")] if "BarItem barItem(View icon" in bt else bt[:2000]
    check("하단 바 켜짐 = 알약 바탕 (setTint가 배경을 바꿈)",
          re.search(r"view\.setBackground\((?:a\.)?(?:bars\.)?barPill\(accent\)\)", bt) is not None)
    check("알약은 옅은 강조색 바탕 + 1dp 강조색 테두리",
          "g.setColor(a.color(R.color.accent_soft))" in (method_body(bars, "barPill") or ""))
    # 유튜브 쇼츠 칩(자동/반복): 어두운 테마 색 글자가 바탕에 묻히던 곳
    yt = (jd / "YouTubeTools.java").read_text(encoding="utf-8")
    check("쇼츠 '자동' 칩 켜짐은 옅은 강조색 바탕 + 강조색 글자",
          "shortsNextOn ? a.accentSoft()" in yt and "shortsNextOn ? a.accent()" in yt)
    # AI 질문 모드: 번역과 다른 AI 색 + 페이지 문장 언어별 색
    ai = (jd / "AiAsk.java").read_text(encoding="utf-8")
    check("AI 버튼 켜짐은 AI 색 (번역 파랑과 구분)", "barItem.setTint(on, a.aiAccent()" in ai)
    tr = (jd / "Translate.java").read_text(encoding="utf-8")
    check("AI 질문 창은 손잡이 줄까지 AI 색", "aiPanel ? a.aiSoft()" in tr)
    js = (ROOT / "app/src/main/assets/js/translate_pick.js").read_text(encoding="utf-8")
    check("AI 질문 모드도 문장에 언어별 색을 칠함", "AI_COLORS" in js and "pal = MODE === 'ask' ? AI_COLORS : COLORS" in js)
    check("테마를 바꾸면 AI·번역 버튼도 다시 칠함", "refreshPanel()" in (method_body(tr, "onThemeChanged") or ""))

def check_bottom_bar_and_more():
    """1.0.88: 하단 칸 + 크롬식 더보기 팝업 + 말로 이동(VoiceCommand)
    - 하단에서 읽어주기·도구 칸을 빼고 그 기능은 더보기 팝업 안으로 옮겼다 → 빠뜨리면 안 됨
    - 2.0.30: 8칸 — 뒤로·앞으로·**이중 자막**·홈·마이크·AI·번역·더보기 (사용자 지시 순서)
    - 더보기는 아래 시트가 아니라 화면 우측 하단 카드(PopupWindow): 파비콘·제목·도메인·공유 + 점선 구획 + 스크롤
    - 마이크는 말을 알아들어 '이동하시겠습니까?' 확인 뒤 옮긴다 (말한 것만으로 페이지를 옮기지 않음)"""
    log("하단 8칸 · 더보기 팝업 · 말로 이동 (2.0.30)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    flat = re.sub(r"\s+", " ", bars)
    m = re.search(r"View\[\] items = \{([^}]*)\}", flat)
    names = [x.strip() for x in m.group(1).split(",")] if m else []
    check("하단은 8칸", len(names) == 8, names)
    check("하단 순서 = 뒤로·앞으로·이중 자막·홈·마이크·AI·번역·더보기",
          names[:3] == ["a.backItem", "a.fwdItem", "subItem"]
          and names[3:] == ["homeItem", "a.voiceCmd.buildBottomItem()", "a.aiAsk.buildBottomItem()",
                            "a.translator.buildBottomItem()", "moreItem"], names)
    check("읽어주기·도구 칸은 하단에서 뺐다",
          "reader.buildBottomItem()" not in bars and "tools.buildButton()" not in bars)
    check("더보기 칸은 팝업을 연다", "a.menu.showMenu(v)" in bars)

    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    vc = (jd / "VoiceCommand.java").read_text(encoding="utf-8")
    check("마이크 칸은 VoiceCommand가 만든다 (ic_mic · '마이크')",
          'barItem(R.drawable.ic_mic, "마이크"' in vc)
    check("MainActivity는 필드·features·onActivityResult 한 줄만 (최소 연결)",
          "final VoiceCommand voiceCmd = new VoiceCommand(this);" in main
          and "voice, voiceCmd, geo" in main and "voiceCmd.onResult(requestCode" in main)
    check("마이크는 시스템 음성 인식 창을 연다",
          "RecognizerIntent.ACTION_RECOGNIZE_SPEECH" in vc and "REQ_VOICE = 13" in vc)
    check("말한 사이트는 확인 창을 거쳐 이동 ([취소] [이동])",
          "SheetUi.confirmSite(" in vc and '"이동"' in vc and "siteQuestion(" in vc
          and '"취소"' in (jd / "SheetUi.java").read_text(encoding="utf-8"))
    check("사전에 없으면 무료 검색 → 못 찾으면 검색 확인",
          ("a.voice.findOnWeb(" in vc or "a.voice.findAllOnWeb(" in vc) and '"검색"' in vc and "searchUrl(" in vc)
    check("브라우저 명령(뒤로·앞으로·홈·새로고침·읽어·번역·AI·자동 스크롤·더보기)",
          all("Pure." + k in vc for k in
              ("BACK", "FORWARD", "HOME", "RELOAD", "READ", "TRANSLATE", "ASK", "SCROLL", "MORE")))
    check("이동은 주소창·링크 규칙을 거친다 (a.bars.go)", "a.bars.go(" in vc)

    # 1.0.97: BrowserMenu(963줄)를 팝업 카드(BrowserMenu)와 창들(MenuDialogs)로 나눴다 —
    # 메뉴의 화면·번호는 BrowserMenu, 카드 안 목록 내용·고르기 카드·안내 카드는 MenuDialogs.
    # 1.0.101: 아래 시트를 없애고 카드 안 전환(드릴다운) — 아래 검사는 두 파일을 함께 본다.
    menu = ((jd / "BrowserMenu.java").read_text(encoding="utf-8")
            + (jd / "MenuDialogs.java").read_text(encoding="utf-8"))
    check("더보기는 우측 하단 팝업 카드 (PopupWindow · BOTTOM | END)",
          "new PopupWindow(" in menu and "Gravity.BOTTOM | Gravity.END" in menu)
    check("카드는 둥근 모서리 + 얇은 테두리",
          "setCornerRadius(a.dp(20))" in menu and "setStroke(" in menu)
    check("머리: 파비콘(없으면 첫 글자) + 제목·도메인 + 공유",
          "webView.favicon()" in menu and "firstLetter()" in menu
          and "ic_share" in menu and 'setContentDescription("공유")' in menu)
    check("홈 화면이면 홈 표시 (공유 없음)", 'if (home) return "홈";' in menu
          and "if (!home) {" in menu)
    check("목록은 스크롤되고 화면 위쪽 여백까지만 쓴다",
          "SheetUi.scroll(a, body)" in menu and "popupMaxHeight()" in menu
          and "MeasureSpec.AT_MOST" in menu)
    check("구획은 점선", "DashPathEffect" in menu and "dottedLine()" in menu)
    for name, needle in [
            ("주소창 숨김(전체화면)", "M_IMMERSIVE"), ("도구", "M_TOOL_SET"), ("영상", "M_VIDEO"),
            ("페이지 설정", "M_PAGE"), ("광고 차단", "M_ADBLOCK"),
            ("백그라운드 재생", "M_BGPLAY"), ("앱 설정", "M_APP"),
            ("테마(앱 설정 안)", "M_THEME"), ("방문기록·쿠키 지우기(앱 설정 안)", "M_CLEAR"),
            ("링크 공유", "M_SHARE"), ("링크 복사", "M_COPY"), ("이 페이지 바로가기", "bookmarkRow()")]:
        check("더보기에 '" + name + "' 줄이 있다", needle in menu)
    tools = (jd / "ToolsSheet.java").read_text(encoding="utf-8")
    dialogs_src = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    check("도구 4가지(읽어주기·번역·AI 질문·자동 스크롤)가 도구 목록에 남아 있다",
          'NAMES = {"읽어주기", "번역", "AI 질문", "자동 스크롤"}' in tools
          and all("ToolsSheet." + k in dialogs_src for k in ("READ", "TRANSLATE", "ASK", "SCROLL")))
    check("도구별 설정(번역 언어·AI 설정·자동 스크롤 속도·읽기 설정)이 도구 목록 안에 있다",
          all("M_" + k in dialogs_src for k in ("TR_LANG", "ASK_TAIL", "SCROLL_SPEED", "READ_SET")))
    check("예전 도구 팝오버(PopupWindow)는 없다", "PopupWindow" not in tools)

def check_ui_cards_1090():
    """1.0.90: 폴드8 전면 커버(약 344dp) 잘림 근본 해결 + 둥근 카드 UI + 갤럭시식 폴더
    - 모든 커스텀 창은 SheetUi.cardDialog (폭 = min(화면폭−32dp, 360~380dp)) — 폭을 직접 정하지 않는다
    - 바로가기 폴더는 아래 시트가 아니라 **화면 가운데 둥근 카드**(26dp) + 3열 아이콘 격자
    - 홈의 폴더 타일 = 반투명 둥근 네모 안에 파비콘 2×2 (갤럭시·iOS 홈 스타일)
    - 말로 추가·말로 이동 확인 창도 같은 둥근 카드 (시스템 AlertDialog 아님)"""
    log("커버 화면 잘림·둥근 카드·폴더 UI (1.0.90)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    sheet = (jd / "SheetUi.java").read_text(encoding="utf-8")
    check("카드 창 폭 = min(화면폭 − 32dp, 최대 dp)",
          re.search(r"return Math\.min\(screen - a\.dp\(32\), a\.dp\(maxDp\)\)", sheet) is not None)
    check("카드 창은 화면 가운데 + 폭 계산값",
          "w.setGravity(Gravity.CENTER)" in sheet and "w.setLayout(cardWidth(a, maxDp) + a.dp(20)" in sheet)
    check("폴드 펴기·접기에서 카드 폭을 다시 잡음", "static void relayout(" in sheet)
    check("카드 안 목록은 화면 높이의 76%까지만 (넘으면 카드 안 스크롤)", "static void capCard(" in sheet)
    check("카드: 둥근 모서리 + 테두리 + 그림자 + 넉넉한 패딩",
          "static LinearLayout card(MainActivity a, float radiusDp)" in sheet
          and "g.setCornerRadius(a.dp(radiusDp))" in sheet and "box.setElevation(a.dp(14))" in sheet)
    check("카드 버튼은 [취소][확인] 50:50 (가중치 1)",
          "static LinearLayout buttons(" in sheet and sheet.count("0, a.dp(BUTTON_H), 1f") == 2)
    check("사이트 배지: 파비콘 또는 첫 글자", "static FrameLayout badge(" in sheet
          and "loadFavicon(" in sheet and "ShortcutFolderStore.Pure.initial(name, url)" in sheet)
    check("확인 카드는 SheetUi.confirmSite 하나로 (말로 추가·말로 이동 공용)",
          "static Dialog confirmSite(" in sheet and "SheetUi.confirmSite(" in
          (jd / "VoiceShortcutAdd.java").read_text(encoding="utf-8")
          and "SheetUi.confirmSite(" in (jd / "VoiceCommand.java").read_text(encoding="utf-8"))
    vs = (jd / "VoiceShortcutAdd.java").read_text(encoding="utf-8")
    vc = (jd / "VoiceCommand.java").read_text(encoding="utf-8")
    check("말로 추가 확인 창은 시스템 AlertDialog가 아님",
          "AlertDialog.Builder" not in vs and "import android.app.AlertDialog;" not in vs)
    check("말로 이동 확인 창도 시스템 AlertDialog가 아님",
          "AlertDialog.Builder" not in vc and "import android.app.AlertDialog;" not in vc)

    sf = (jd / "ShortcutFolderSheet.java").read_text(encoding="utf-8")
    check("열린 폴더는 화면 가운데 둥근 카드 (아래 시트 아님)",
          "SheetUi.card(a, 26)" in sf and "SheetUi.cardDialog(a, card, CARD_MAX_DP)" in sf
          and "SheetUi.dialog(" not in sf)
    check("폴더 카드 모서리 26dp · 폭 화면폭−32dp 최대 360dp",
          "static final float CARD_MAX_DP = 360f" in sf and "SheetUi.card(a, 26)" in sf)
    check("머리: 폴더 이름(누르면 이름 수정) + + 추가·🎤·⋮·✕ 아이콘 버튼",
          "ic_plus" in sf and "ic_mic" in sf and "ic_menu" in sf and "ic_close" in sf
          and "askFolderName(filter)" in sf and "askAddSite()" in sf and "voiceAdd()" in sf)
    check("본문은 3열 아이콘 격자 (홈과 같은 둥근 아이콘 + 이름)",
          "i % 3 == 0" in sf and "SheetUi.badge(a, 52" in sf and "setOnLongClickListener" in sf)
    check("폴더가 여러 개면 칩으로 전환 (전체·홈·폴더·+ 폴더)", "chip(\"전체\"" in sf
          and "chip(\"홈\"" in sf and "+ 폴더" in sf)
    check("폴더 카드 안 목록은 스크롤 (항목이 많아도)", "SheetUi.capCard(a, card, scroll)" in sf)

    home = (ROOT / "app/src/main/assets/home.html").read_text(encoding="utf-8")
    check("홈 폴더 타일: 반투명 둥근 네모 (.icon.dir + --folder)",
          ".icon.dir { background: var(--folder); }" in home and "--folder:" in home)
    check("폴더 타일 안에 파비콘 2×2 미니 격자",
          ".icon .mini" in home and "grid-template-columns: 1fr 1fr" in home
          and "grid-template-rows: 1fr 1fr" in home)
    check("폴더 타일은 최대 4개 파비콘", ".slice(0, 4)" in home)
    check("추가 창의 넣을 곳은 select가 아니라 칩", 'id="fFolderChips"' in home
          and "fillFolderChips" in home and 'id="fFolder"' not in home)

def check_menu_1101():
    """1.0.101 (폴드8 실기기 피드백): 더보기 카드 세 가지 개편
    ① 카드가 하단 7칸·시스템 내비게이션 바를 덮지 않는다 — 하단 바의 **실제 화면 위치**와 내비 인셋을 보고
       아래로 8dp, 위로는 상태바 아래 8dp에서 멈춘다 (`MenuLayout` · `tests/MenuLayoutCheck`).
       창 높이는 한 번만 잡고 카드는 창 아래에 붙여, 목록을 바꿔도 자리가 흔들리지 않는다.
    ② 첫 화면을 여덟 줄로 압축: 읽어주기·번역·AI 질문·자동 스크롤·데스크톱 사이트·글자 크기·도구 설정을
       `도구` 한 줄로 모으고, 테마·방문기록 지우기는 `앱 설정` 안에만 둔다.
    ③ 아래에서 올라오던 박스 시트를 없앴다 — 목록은 같은 카드 안에서 전환(← 머리·뒤로 가기·토글은 그 자리),
       고르기·안내 창은 `SheetUi.cardDialog` 둥근 카드. MainActivity는 그대로(0줄).
    """
    log("더보기 카드 자리·도구 통합·드릴다운 (1.0.101)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    dial = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    lay = (jd / "MenuLayout.java").read_text(encoding="utf-8")
    sheet = (jd / "SheetUi.java").read_text(encoding="utf-8")
    main_src = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/MenuLayoutCheck.java").read_text(encoding="utf-8")

    # ---- ① 하단 바·내비게이션 바를 덮지 않는다
    bottom = method_body(menu, "cardBottomY") or ""
    check("카드 아래 끝 = 하단 바 실제 위치·내비 인셋 + 여유 8dp (MenuLayout 한 곳)",
          "MenuLayout.cardBottomY(screenHeight(), a.sysInsets[3]," in bottom
          and "shown ? bottomBarTopY() : -1" in bottom
          and "a.dp(MenuLayout.GAP_DP)" in bottom)
    maxh = method_body(menu, "popupMaxHeight") or ""
    check("카드 최대 높이 = 상태바 아래 8dp ~ 카드 아래 끝 (작은 화면에서도 최소값으로 넘기지 않음)",
          "MenuLayout.maxHeight(a.sysInsets[1], cardBottomY(), a.dp(MenuLayout.GAP_DP))" in maxh
          and "Math.max(a.dp(" not in maxh)
    check("창 y 오프셋도 같은 계산 (MenuLayout.bottomOffset)",
          "MenuLayout.bottomOffset(screenHeight(), cardBottomY())" in (method_body(menu, "popupBottomOffset") or ""))
    barty = method_body(menu, "bottomBarTopY") or ""
    check("하단 바는 실제 배치 위치(getLocationInWindow)로 보고, 안 보이면 내비 바 위를 쓴다",
          "getLocationInWindow" in barty and "return -1" in barty)
    check("하단 바 높이를 못 쟀으면 56dp로 어림 (0을 쓰지 않음)", "MenuLayout.BAR_MIN_DP" in menu)
    check("창 높이는 한 번만 잡고 카드는 창 아래에 붙임 (목록을 바꿔도 자리가 안 흔들림)",
          "Gravity.BOTTOM));" in menu and "popCard.measure(" in menu
          and "pop.update(" not in menu)
    check("MenuLayout 계산 함수 넷 (카드 아래 끝·최대 높이·y 오프셋·목록 높이)",
          all(("static int " + n) in lay for n in
              ("cardBottomY(", "maxHeight(", "bottomOffset(", "bodyHeight(")))
    check("순수 확인 MenuLayoutCheck가 전면 커버·펼친 세로·가로를 확인함",
          "MenuLayout.cardBottomY(" in chk and "MenuLayout.maxHeight(" in chk
          and "882" in chk and "690" in chk)
    check("check_compile이 MenuLayoutCheck를 돌림", (ROOT / "tests/MenuLayoutCheck.java").exists())

    # ---- ② 첫 화면은 여덟 줄 (도구·영상·페이지 설정·앱 설정 + 토글 둘)
    main = method_body(menu, "buildMain") or ""
    check("첫 화면 줄: 주소창 숨김·도구·영상·페이지 설정·광고 차단·백그라운드 재생·앱 설정",
          all(('"' + x + '"') in main for x in
              ("주소창 숨김", "도구", "영상", "페이지 설정", "광고 차단", "백그라운드 재생", "앱 설정")))
    check("첫 화면에서 읽어주기·AI·자동 스크롤·데스크톱·글자 크기·도구 설정을 뺐다",
          all(x not in main for x in
              ("읽어주기", "AI 질문", "자동 스크롤", "데스크톱 사이트", "글자 크기",
               "M_TEXT", "M_TR_LANG")))
    check("첫 화면 순서: 도구 → 영상 → 페이지 설정 → 광고 차단 → 백그라운드 재생 → 앱 설정",
          main.index('"도구"') < main.index('"영상"') < main.index('"페이지 설정"')
          and main.index('"페이지 설정"') < main.index('"광고 차단"')
          and main.index('"광고 차단"') < main.index('"백그라운드 재생"')
          and main.index('"백그라운드 재생"') < main.index('"앱 설정"'))
    check("테마·방문기록 지우기는 첫 화면에 없다 (앱 설정 안에만)",
          '"테마"' not in main and '"방문기록·쿠키 지우기"' not in main
          and '"테마"' in (method_body(dial, "appBody") or ""))
    tools_body = method_body(dial, "toolsBody") or ""
    check("도구 목록 = 읽어주기·번역·AI·자동 스크롤 + 데스크톱 사이트·글자 크기 + 도구 설정 넷",
          all(x in tools_body for x in
              ("ToolsSheet.READ", "ToolsSheet.TRANSLATE", "ToolsSheet.ASK", "ToolsSheet.SCROLL",
               "M_DESKTOP", "M_TEXT", "M_TR_LANG", "M_ASK_TAIL", "M_SCROLL_SPEED", "M_READ_SET")))

    # ---- ③ 드릴다운 (같은 카드 안 전환) · 토글은 그 자리 · 고르기는 둥근 카드
    check("목록 페이지 번호 → 카드 안 전환 (pageOf)",
          "static int pageOf(int id)" in menu
          and all(('case M_' + k) in menu for k in ("TOOL_SET", "VIDEO", "PAGE", "APP")))
    pick = method_body(dial, "pick") or ""
    check("목록 페이지를 누르면 팝업을 닫지 않고 카드만 전환 (showPage)",
          "menu.showPage(p)" in pick and "menu.hide();" in pick
          and pick.index("menu.showPage(p)") < pick.index("menu.hide();"))
    check("카드 내용만 갈아 끼운다 (showPage → render, 팝업 유지)",
          "render();" in (method_body(menu, "showPage") or "")
          and "pop.isShowing()" in (method_body(menu, "showPage") or ""))
    check("하위 목록 머리 = ← + 이름 + ✕",
          "drillHeader()" in menu and "ic_back" in menu and "ic_close" in menu
          and "pageTitle()" in menu)
    check("뒤로 가기는 하위 목록 → 첫 화면 → 닫기",
          "backToMain()" in (method_body(menu, "onBack") or "")
          and "backToMain()" in (method_body(menu, "drillHeader") or ""))
    check("드릴 페이지 목록은 MenuDialogs.pageBody (역할 분담 유지)",
          "LinearLayout pageBody(int page)" in dial
          and all(("case BrowserMenu.PAGE_" + k) in dial for k in ("TOOLS", "VIDEO", "PAGE", "APP")))
    tog = method_body(menu, "toggleRow") or ""
    check("토글 줄은 카드 안에서 그 자리에서 켜고 끈다 (닫지 않음)",
          "dialogs.handle(id);" in tog and "hide()" not in tog and "summaryOf(" in tog)
    check("도구 토글도 그 자리에서 (번역·AI·자동 스크롤)",
          "a.tools.run(tool);" in (method_body(dial, "toolToggleRow") or ""))
    check("페이지 설정 안에 바로가기·링크 공유·링크 복사",
          all(x in (method_body(dial, "pageSettingsBody") or "") for x in
              ("bookmarkRow()", "M_SHARE", "M_COPY")))

    # 아래 시트 제거 — 화면 전체가 같은 둥근 카드
    desktop = ((jd / "BrowserMenu.java").read_text(encoding="utf-8")
               + dial + sheet)
    check("아래에서 올라오는 박스 시트는 없다 (SheetUi.dialog·choices·column·head·cap)",
          "SheetUi.dialog(" not in desktop and "SheetUi.choices(" not in desktop
          and "showSheet(" not in desktop and "SheetUi.column(" not in desktop
          and "SheetUi.head(" not in desktop and "SheetUi.cap(" not in desktop
          and "static Dialog dialog(MainActivity" not in sheet
          and "static Dialog choices(" not in sheet)
    check("고르기 창은 둥근 카드 (cardDialog + cardChoice)",
          "SheetUi.cardDialog(" in dial and "SheetUi.cardChoice(" in dial
          and "static LinearLayout cardChoice(" in sheet)
    check("안내 창(광고 차단·방문기록 지우기)도 둥근 카드 — 시스템 AlertDialog 없음",
          "import android.app.AlertDialog;" not in dial and ".setPositiveButton(" not in dial
          and "SheetUi.confirm(" in dial)
    check("MainActivity는 그대로 (메뉴 개편으로 바뀐 줄 없음)",
          "final BrowserMenu menu = new BrowserMenu(this);" in main_src
          and "MenuLayout" not in main_src)

def check_web_dark_1106():
    """1.0.106: 상단 🌙 웹페이지 다크 모드 버튼 + 두 가지 방식
    ① 버튼 자리: `[주소창 알약] [🌙] [⇊] [⛶]` — 좁은 폭(폴드 전면 커버 344dp)에도 셋이 다 들어가게
       🌙·⇊·⛶를 36dp로 맞춤 (`TopBarFit.WEB_DARK_DP`, 쇼츠 칩까지 있어도 fits(344, true)).
       꺼짐 = `on_surface_variant`, 켜짐 = `a.accent()`. 홈·주소창 누를 때는 숨김.
    ② 방식: 앱이 다크 + API 33+ = 웹뷰 `setAlgorithmicDarkeningAllowed`만 (사진·영상 왜곡 없음),
       화이트 테마이거나 API < 33 = `web_dark.js`의 CSS 필터. **둘이 겹치지 않는다** (`Pure` 한 곳에서 판단).
    ③ 저장값 `Prefs.WEB_DARK`(기본 false), 홈에는 적용하지 않음, 메뉴 앱 설정에도 같은 값의 토글.
    """
    log("🌙 웹페이지 다크 모드 (1.0.106)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    dark = (jd / "WebDarkMode.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    fit = (jd / "TopBarFit.java").read_text(encoding="utf-8")
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    js_java = (jd / "Js.java").read_text(encoding="utf-8")
    dial = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    js_src = (ROOT / "app/src/main/assets/js/web_dark.js").read_text(encoding="utf-8")
    misc = (ROOT / "tests/web/test_misc.py").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/web-dark.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 버튼 자리·상태
    # 2.0.25: ⇊·⛶는 알약 안으로 들어가고 🌙만 알약 밖 오른쪽 끝에 남는다
    check("🌙 버튼은 알약 밖 오른쪽 끝 (TopBarFit.WEB_DARK_DP)",
          "a.topBar.addView(a.webDark.buildTopButton(), new LinearLayout.LayoutParams(a.dp(TopBarFit.WEB_DARK_DP), a.dp(44)));" in bars
          and "a.topBar.addView(a.autoScroll.buildTopButton()" not in bars
          and "a.urlPill.addView(a.autoScroll.buildTopButton()" in bars
          and "a.urlPill.addView(a.fsFab," in bars,
          (bars.find("a.webDark.buildTopButton()"), bars.find("a.urlPill.addView(a.autoScroll.buildTopButton()")))
    check("벡터 아이콘 ic_dark_mode + 설명 '웹페이지 다크 모드'",
          (ROOT / "app/src/main/res/drawable/ic_dark_mode.xml").exists()
          and "a.iconButton(R.drawable.ic_dark_mode" in dark
          and 'setContentDescription("웹페이지 다크 모드")' in dark)
    upd = method_body(dark, "updateButton") or ""
    check("꺼짐 = 보조 회색, 켜짐 = 강조색 (한눈에 켜짐/꺼짐)",
          "btn.setColorFilter(isOn() ? a.accent() : a.color(R.color.on_surface_variant));" in upd, upd[:200])
    check("홈·주소창 누를 때는 숨김 (⇊·⛶와 같은 규칙)",
          "MainActivity.isHome(a.currentUrl)" in upd and "a.urlBar.hasFocus()" in upd
          and "View.GONE" in upd)
    check("상단 줄 폭 상수에 🌙 34dp가 들어가고 344dp에서 다 들어감",
          "static final int WEB_DARK_DP = 34;" in fit and "+ WEB_DARK_DP" in fit
          and "static final int STAR_DP = 34, RELOAD_DP = 34, AUTO_DP = 34, FS_DP = 34, GO_DP = 34;" in fit)
    check("순수 폭 확인이 344dp·쇼츠 칩까지·세 버튼 34dp를 확인함",
          "TopBarFit.fits(narrow, true)" in (ROOT / "tests/TopBarFitCheck.java").read_text(encoding="utf-8")
          and "TopBarFit.WEB_DARK_DP == 34" in (ROOT / "tests/TopBarFitCheck.java").read_text(encoding="utf-8"))

    # ---- ② 방식 고르기 (Pure) — 둘이 겹치지 않아야 한다
    pure = method_body(dark, "nativeDark") or ""
    check("알고리즘 다크는 '켬 + 다크 테마 + API 33+'일 때만",
          "return on && night && newWebView;" in pure, pure[:160])
    css = method_body(dark, "cssFilter") or ""
    check("CSS 필터는 알고리즘 다크를 못 쓸 때만 (겹치면 이중으로 어두워짐)",
          "return on && !nativeDark(on, night, newWebView);" in css, css[:160])
    check("CSS 판단에 홈 화면 제외",
          "return !home && cssFilter(on, night, newWebView);" in (method_body(dark, "cssForPage") or ""))
    check("알고리즘 다크 호출은 API 33 분기 안에서만",
          "setAlgorithmicDarkeningAllowed" in dark and "Build.VERSION.SDK_INT >= ALGORITHMIC_SDK" in dark
          and "ALGORITHMIC_SDK = 33" in dark and "@SuppressLint(\"NewApi\")" in dark)
    check("web_dark.js를 Js가 읽음 (WEB_DARK)",
          'read(c, "web_dark.js")' in js_java and "WEB_DARK" in js_java)

    # ---- ③ 저장·토스트·즉시 반영·다른 입구
    check("저장값 Prefs.WEB_DARK (기본 false)",
          'static final String WEB_DARK = "webDark";' in prefs
          and "return p.getBoolean(WEB_DARK, false);" in prefs)
    check("누르면 저장하고 바로 반영 + 토스트 '켜짐/꺼짐'",
          "putBoolean(Prefs.WEB_DARK, on)" in dark
          and '"웹페이지 다크 모드 켜짐"' in dark and '"웹페이지 다크 모드 꺼짐"' in dark
          and "applyPage();" in dark)
    check("새 페이지는 pageScript로 (홈에는 안 넣음)",
          "public String pageScript(String url)" in dark and "MainActivity.isHome(url)" in dark
          and "Js.WEB_DARK + \"__mybWebDark(true);\"" in dark)
    check("테마가 바뀌면 방식도 다시 맞춤 (onThemeChanged)",
          "public void onThemeChanged()" in dark and "applySettings();" in dark)
    check("더보기 › 앱 설정에 같은 값의 토글 (M_WEB_DARK)",
          "M_WEB_DARK" in menu and "menu.toggleRow(BrowserMenu.M_WEB_DARK" in dial
          and "case BrowserMenu.M_WEB_DARK:" in dial and "a.webDark.set(!a.webDark.isOn(), true);" in dial)

    # ---- 페이지 안 스크립트 (web_dark.js)
    check("html을 거꾸로 (invert 0.92 + hue-rotate)",
          "html{filter:invert(0.92) hue-rotate(180deg)!important;}" in js_src)
    check("사진·영상·캔버스·SVG는 되돌림 (원래 색)",
          "html img,html video,html picture,html canvas,html svg" in js_src
          and "filter:invert(1) hue-rotate(180deg)!important;" in js_src)
    check("끄면 넣었던 스타일만 지움 (페이지를 다시 읽지 않음)",
          "removeChild(st)" in js_src and "if (window.__mybWebDark) return;" in js_src)
    check("페이지 안 동작을 흉내 페이지로 확인 (test_web_dark)",
          "async def test_web_dark(browser)" in misc
          and re.search(r"TESTS = \[[^\]]*test_web_dark", misc) is not None)

    # ---- 순수 확인·문서
    check("순수 확인 WebDarkCheck가 방식을 확인함",
          (ROOT / "tests/WebDarkCheck.java").exists()
          and "WebDarkMode.Pure.cssForPage" in (ROOT / "tests/WebDarkCheck.java").read_text(encoding="utf-8"))
    check("기능 문서가 두 방식을 적음",
          "알고리즘 다크" in docs and "CSS 필터" in docs and "겹치" in docs and "1.0.106" in docs)
    check("VERSIONS에 1.0.106 항목", "| **1.0.106** |" in vers and "🌙" in vers)
    check("README가 🌙 줄을 적음", "🌙 웹페이지 다크 모드" in readme)
    check("파일 지도에 WebDarkMode 한 줄", "`WebDarkMode.java`" in map_md)

def check_theme_link_1110():
    """1.0.110 (사용자 요청): 앱 테마(화이트·다크)와 🌙 웹페이지 다크 모드를 잇는 스위치
    ① 저장 `Prefs.THEME_LINK_WEB_DARK`(`themeLinkWebDark`, **기본 false** — 기존 사용자 동작 그대로)
    ② 더보기 › 앱 설정 › 테마 카드 = 화이트·다크 고르기 + 구분선 + `웹페이지 다크 모드 연동` 스위치(부제)
    ③ 켜는 순간 지금 테마에 맞춰 `WEB_DARK`를 맞추고(`WebDarkMode.followTheme(a.isNight())`),
       화이트·다크를 고를 때도 연동이 켜져 있으면 함께 바꾼다 — **`setUiTheme`(recreate) 전에 저장**해야
       새 화면이 그 값으로 시작한다. 연동이 꺼져 있으면 상단 🌙·앱 설정의 수동 전환을 건드리지 않는다
       (`WebDarkMode.Pure.changes` 한 곳에서 판단 — `tests/WebDarkCheck.java`). MainActivity는 0줄.
    """
    log("테마 ↔ 웹 다크 모드 연동 스위치 (1.0.110)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    dark = (jd / "WebDarkMode.java").read_text(encoding="utf-8")
    dial = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    main_src = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/WebDarkCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/web-dark.md").read_text(encoding="utf-8")
    menu_doc = (ROOT / "docs/features/menu.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    # ---- ① 저장값
    check("저장값 Prefs.THEME_LINK_WEB_DARK (themeLinkWebDark · 기본 꺼짐)",
          'static final String THEME_LINK_WEB_DARK = "themeLinkWebDark";' in prefs
          and "return p.getBoolean(THEME_LINK_WEB_DARK, false);" in prefs)

    # ---- ② 테마 카드 = 화이트·다크 + 구분선 + 연동 스위치
    theme = method_body(dial, "showThemeChoices") or ""
    check("테마 카드가 테마 목록(UiTheme)대로 칸을 직접 그린다 (showChoices 아님, 2.0.72)",
          "UiTheme.count()" in theme and "SheetUi.cardChoice(a, UiTheme.name(i)" in theme
          and "handle(BrowserMenu.ID_THEME + idx)" in theme, theme[:200])
    check("화이트·다크 아래 구분선 + `웹페이지 다크 모드 연동` 스위치",
          "SheetUi.line(a)" in theme and '"웹페이지 다크 모드 연동"' in theme
          and "SheetUi.toggle(a, Prefs.themeLinkWebDark(a.prefs))" in theme
          and theme.index("SheetUi.line(a)") < theme.index("웹페이지 다크 모드 연동"), theme[:300])
    check("부제 '웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다' (1.0.114 양방향)",
          "웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다" in theme)
    check("스위치를 켜는 순간 지금 테마에 맞춰 바로 (followTheme(a.isNight()))",
          "if (on) a.webDark.followTheme(a.isNight());" in theme
          and "putBoolean(Prefs.THEME_LINK_WEB_DARK, on)" in theme)

    # ---- ③ 테마를 고를 때 함께 + recreate 전에 저장
    handle = method_body(dial, "handle") or ""
    check("화이트·다크를 고르면 연동된 웹 다크도 함께 (followTheme)",
          "a.webDark.followTheme(night);" in handle, handle[:200])
    check("저장을 setUiTheme(recreate)보다 먼저 — 새 화면이 그 값으로 시작",
          handle.find("a.webDark.followTheme(night);") >= 0
          and handle.find("a.webDark.followTheme(night);") < handle.find("a.setUiTheme("),
          (handle.find("a.webDark.followTheme(night);"), handle.find("a.setUiTheme(")))
    check("한 곳의 apply()로 저장·버튼·웹뷰·지금 페이지를 함께 맞춤 (테마 쪽은 앱 테마를 안 건드림)",
          "boolean followTheme(boolean night) {" in dark
          and "if (!Pure.changes(Prefs.themeLinkWebDark(a.prefs), night, isOn())) return false;" in dark
          and "apply(night);" in dark
          and "setUiTheme" not in (method_body(dark, "followTheme") or "setUiTheme"))
    check("연동 판단은 Pure 한 곳 (연동이 꺼져 있으면 수동 상태 그대로)",
          "static boolean changes(boolean linked, boolean night, boolean on) {" in dark
          and "return linked && on != night;" in dark)
    check("앱 설정의 웹페이지 다크 모드 줄에 '· 테마 연동' 표시",
          '" · 테마 연동"' in (method_body(dial, "appBody") or ""))
    check("MainActivity는 그대로 (연동 설정을 읽지 않음)",
          "themeLinkWebDark" not in main_src and "THEME_LINK" not in main_src)

    # ---- 순수 확인·문서
    check("순수 확인 WebDarkCheck가 Pure.changes를 확인", "WebDarkMode.Pure.changes" in chk)
    check("기능 문서가 연동 스위치를 적음",
          "1.0.110" in docs and "themeLinkWebDark" in docs and "웹페이지 다크 모드 연동" in docs
          and "followTheme" in docs and "수동" in docs)
    check("메뉴 문서가 테마 카드의 연동 스위치를 적음", "웹페이지 다크 모드 연동" in menu_doc)
    check("VERSIONS에 1.0.110 항목", "| **1.0.110** |" in vers and "themeLinkWebDark" in vers)
    check("파일 지도·README가 테마 연동을 적음",
          "테마 연동" in map_md and "웹페이지 다크 모드 연동" in readme)

def check_theme_link_1114():
    """1.0.114 (사용자 제보 45549): 테마 연동을 **양방향**으로.
    ① `WebDarkMode.Pure.themeFollow(linked, on, night)` = `linked && night != on` — 1.0.110 `changes`의 반대쪽
       (앱은 안드로이드 없이 `tests/WebDarkCheck.java`가 본다).
    ② `set(on, announce)`(수동: 상단 🌙·앱 설정 줄) = `apply(on)` + `followAppTheme(on)`.
       `followAppTheme`은 `willChangeTheme`일 때만 `a.setUiTheme(on ? UI_DARK : UI_LIGHT)` — 이미 같은 테마면 recreate 없음,
       바꾸면 `setUiTheme`이 `RELOAD_URL`에 지금 주소를 넣어 보던 페이지가 그대로 이어진다.
       테마까지 바뀌면 `set`의 "웹페이지 다크 모드 켜짐/꺼짐" 토스트는 생략(테마 토스트와 겹치지 않게).
    ③ `followTheme`(테마 → 웹 다크)은 `apply(night)`만 — 앱 테마를 다시 건드리면 recreate가 두 번 걸린다.
    ④ `MenuDialogs`의 웹 다크 줄은 `willChangeTheme`일 때 카드를 먼저 닫고(`menu.hide()`) 바꾼다.
       테마 카드 부제는 양방향이 보이게 "웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다".
    ⑤ 연동이 꺼져 있으면 🌙은 웹 다크만 바꿈(예전 그대로). MainActivity 변경 0줄.
    """
    log("테마 ↔ 웹 다크 양방향 연동 (1.0.114)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    dark = (jd / "WebDarkMode.java").read_text(encoding="utf-8")
    dial = (jd / "MenuDialogs.java").read_text(encoding="utf-8")
    main_src = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/WebDarkCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/web-dark.md").read_text(encoding="utf-8")
    menu_doc = (ROOT / "docs/features/menu.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 반대 방향 판단 (Pure 한 곳)
    check("Pure.themeFollow = 연동 중이고 지금 테마가 on과 다를 때만 (changes의 반대쪽)",
          "static boolean themeFollow(boolean linked, boolean on, boolean night) {" in dark
          and "return linked && night != on;" in dark)
    check("순수 확인 WebDarkCheck가 양방향을 확인 (켬/끔·이미 같은 테마·연동 꺼짐)",
          "WebDarkMode.Pure.themeFollow" in chk
          and "이미 같은 값(켬·다크) → 테마는 그대로" in chk
          and "연동 꺼짐 · 웹 다크 켬" in chk)

    # ---- ② 수동 전환 = 웹 다크 + 앱 테마
    body = method_body(dark, "set") or ""
    check("set() = apply(on) + followAppTheme(on) (테마까지 바뀌면 토스트는 테마 쪽 한 번만)",
          "apply(on);" in body and "followAppTheme(on)" in body
          and "boolean themed = followAppTheme(on);" in body, body[:300])
    app = method_body(dark, "followAppTheme") or ""
    check("연동 중이고 테마가 다를 때만 setUiTheme — 켜면 마지막 어두운 테마(누아르 유지), 끄면 화이트 (2.0.72)",
          "if (!willChangeTheme(on)) return false;" in app
          and "UiTheme.forWebDark(a.uiTheme(), on," in app and "Prefs.UI_THEME_NIGHT" in app, app[:300])
    will = method_body(dark, "willChangeTheme") or ""
    check("willChangeTheme = Pure.themeFollow(연동, on, a.isNight())",
          "Pure.themeFollow(Prefs.themeLinkWebDark(a.prefs), on, a.isNight())" in will, will[:200])
    one = method_body(dark, "apply") or ""
    check("apply()는 저장·버튼 색·웹뷰·지금 페이지만 (앱 테마는 안 건드림)",
          "putBoolean(Prefs.WEB_DARK, on)" in one and "updateButton();" in one
          and "applySettings();" in one and "applyPage();" in one
          and "setUiTheme" not in one, one[:200])

    # ---- ③ 테마 → 웹 다크는 그대로, 앱 테마를 다시 건드리지 않음
    ft = method_body(dark, "followTheme") or ""
    check("followTheme은 apply(night)만 — 앱 테마를 다시 바꿔 recreate가 두 번 걸리지 않게",
          "apply(night);" in ft and "setUiTheme" not in ft and "followAppTheme" not in ft, ft[:300])
    check("연동 꺼짐이면 🌙은 웹 다크만 (예전 동작 그대로)",
          "static boolean themeFollow(boolean linked, boolean on, boolean night) {" in dark
          and "linked && night != on" in dark)

    # ---- ④ 더보기 카드·부제
    check("더보기 웹 다크 줄은 테마까지 바뀌면 카드를 먼저 닫음 (recreate 전에 menu.hide)",
          "case BrowserMenu.M_WEB_DARK:" in dial
          and "if (a.webDark.willChangeTheme(!a.webDark.isOn())) menu.hide();" in dial
          and dial.index("if (a.webDark.willChangeTheme(") < dial.index("a.webDark.set(!a.webDark.isOn(), true);"),)
    theme = method_body(dial, "showThemeChoices") or ""
    check("테마 카드 부제가 양방향을 드러냄 — '웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다'",
          "웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다" in theme and "1.0.114" in dial, theme[:300])
    check("MainActivity는 그대로 (양방향 판단은 WebDarkMode 안)",
          "themeFollow" not in main_src and "followAppTheme" not in main_src
          and "willChangeTheme" not in main_src)

    # ---- 문서
    check("기능 문서가 1.0.114 양방향을 적음",
          "1.0.114" in docs and "양방향" in docs and "themeFollow" in docs
          and "willChangeTheme" in docs and "followAppTheme" in docs)
    check("메뉴 문서가 양방향(🌙로도 테마가 따라옴)을 적음", "양방향" in menu_doc)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.114"]
    check("VERSIONS 1.0.114 행에 양방향·themeFollow·45549를 적음",
          bool(row) and "양방향" in row[0][1] and "themeFollow" in row[0][1] and "45549" in row[0][1],
          row[0][0] if row else "표 없음")
    check("README·파일 지도가 양방향 연동을 적음",
          "양방향" in readme and "1.0.114" in map_md and "themeFollow" in map_md)

def check_app_icon_1118():
    """1.0.118 — 앱 아이콘을 사용자가 준 그림으로 교체한 계보(세라믹 화이트 + 코발트 글래스 삼각형).
    1.0.121부터 그림은 벡터 XML 2장(1.0.119 그림)이므로, 지금도 참인 것만 본다:
    ① adaptive icon 이 `@drawable/ic_launcher_bg`·`fg` 두 겹을 가리킨다.
    ② 앱 이름(`내 브라우저`)·manifest 아이콘은 그대로 — 아이콘 교체는 앱 정체성을 건드리지 않는다.
    ③ PNG/WebP 아이콘을 다시 만들 때 쓰는 도구는 저장소에 남아 있고, 지금은 쓰지 않는다고 적혀 있다.
    """
    log("앱 아이콘 (1.0.118 계보)")
    res = ROOT / "app/src/main/res"
    adap = (res / "mipmap-anydpi-v26/ic_launcher.xml").read_text(encoding="utf-8")
    check("adaptive icon 이 바탕·앞면 그림을 가리킴",
          "@drawable/ic_launcher_bg" in adap and "@drawable/ic_launcher_fg" in adap, adap.strip()[:120])

    man = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    strings = (res / "values/strings.xml").read_text(encoding="utf-8")
    check("manifest 는 그대로 @mipmap/ic_launcher (roundIcon 포함)",
          'android:icon="@mipmap/ic_launcher"' in man and 'android:roundIcon="@mipmap/ic_launcher"' in man)
    check("앱 이름이 `MyBrowser Anti AdBlock`", "<string name=\"app_name\">MyBrowser Anti AdBlock</string>" in strings)

    tool = (ROOT / "tools/make_app_icon.py").read_text(encoding="utf-8")
    check("아이콘 생성 도구가 저장소에 있음(1.0.118~1.0.120 PNG/WebP 를 다시 만들 때)",
          (ROOT / "tools/make_app_icon.py").exists())
    check("도구가 '1.0.121부터 쓰지 않음'을 적음 (지금 돌리면 벡터를 가리는 WebP 가 생긴다)",
          "1.0.121" in tool and "쓰지 않는다" in tool)

    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    check("VERSIONS 에 1.0.118 항목", "| **1.0.118** |" in vers and "아이콘" in vers)

def check_app_icon_1119():
    """1.0.119 — 아이콘 그림(블루 글래스 지구본 · 샴페인 링)이 지금 벡터 XML 의 원본이다.
    ① 그 그림·안전 영역(66dp) 기록이 VERSIONS 에 남아 있다.
    ② 앱 이름은 그대로.
    """
    log("앱 아이콘 (1.0.119 — 지구본 + 샴페인 링)")
    res = ROOT / "app/src/main/res"
    strings = (res / "values/strings.xml").read_text(encoding="utf-8")
    check("앱 이름이 `MyBrowser Anti AdBlock` — 1.0.0",
          "<string name=\"app_name\">MyBrowser Anti AdBlock</string>" in strings)

    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.119"]
    check("VERSIONS 1.0.119 행에 아이콘·지구본·링·안전 영역을 적음",
          bool(row) and "아이콘" in row[0][1] and "지구본" in row[0][1]
          and "샴페인 링" in row[0][1] and "66dp" in row[0][1],
          row[0][1][:80] if row else "표 없음")

def check_webp_and_r8_1120():
    """1.0.120 — ① 아이콘 PNG 15장 → WebP ② release R8(코드·리소스 축소).
    1.0.121 에서 둘 다 되돌렸으므로(벡터 XML · R8 off) **역사와 보험만** 본다:
    ① VERSIONS 1.0.120 행에 그때 한 일(WebP·R8·용량)이 남아 있다.
    ② R8 keep 규칙 파일은 지우지 않았다 — 다시 켜는 날 `@JavascriptInterface` 이름을 또 잃지 않게.
    ③ 그 규칙이 지키는 `Bridge` 의 웹뷰 함수는 2.0.40에서 27개다(1.0.130 칩 줄의 setPlaySpeed 삭제 뒤 18개 + 2.0.29 `speak` + 전체화면 `ytSub`·`ytDict` + 2.0.38 `ytDictClose` + 2.0.40 단어장 `vocabToggle`·`vocabKeys`·`vocabRemove`·`vocabOpen`·`vocabQuiz`).
    """
    log("용량 (1.0.120 기록 — 아이콘 WebP · R8)")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.120"]
    check("VERSIONS 1.0.120 행에 WebP·R8·용량을 적음",
          bool(row) and "WebP" in row[0][1] and "R8" in row[0][1] and "용량" in row[0][1],
          row[0][1][:80] if row else "표 없음")

    pg = ROOT / "app/proguard-rules.pro"
    rules = pg.read_text(encoding="utf-8") if pg.exists() else ""
    check("R8 규칙 파일이 남아 있음 (app/proguard-rules.pro)", pg.exists())
    check("@JavascriptInterface 애노테이션을 dex 에 남김 (-keepattributes *Annotation*)",
          "-keepattributes *Annotation*" in rules, rules[:120])
    check("@JavascriptInterface 메서드 이름을 지킴 (keepclassmembers)",
          re.search(r"-keepclassmembers\s+class\s+\*\s*\{\s*@android\.webkit\.JavascriptInterface\s+<methods>;\s*\}",
                    rules) is not None)
    check("Bridge 클래스·메서드를 통째로 지킴", re.search(
        r"-keep\s+class\s+com\.hsh\.mybrowser\.Bridge\s*\{\s*\*\s*;\s*\}", rules) is not None)

    bridge = (ROOT / "app/src/main/java/com/hsh/mybrowser/Bridge.java").read_text(encoding="utf-8")
    js = re.findall(r"@JavascriptInterface\s+public\s+[\w<>\[\], ]+?\s+(\w+)\s*\(", bridge)
    check("Bridge 의 웹뷰 함수 29개를 모두 찾음 (2.0.72 getUiTheme · 2.0.48 ytAdEvent · keep 규칙이 지키는 대상 — 2.0.29 speak · 전체화면 이중 자막 ytSub·ytDict · 2.0.38 ytDictClose · 2.0.40 단어장 vocabToggle·vocabKeys·vocabRemove·vocabOpen·vocabQuiz)", len(js) == 29, len(js))

def check_vector_icons_1121():
    """1.0.0 (MyBrowser Anti AdBlock) — 사용자가 고른 아이콘 3안(검은 타일 + 흰 지구본 + 빨간 방패)으로 교체.
    ① adaptive icon: 검은 바탕 벡터(ic_launcher_bg.xml) + 앞면 PNG(drawable-nodpi/ic_launcher_fg.png).
    ② 레거시 mipmap PNG(mdpi~xxxhdpi) ic_launcher.png·ic_launcher_round.png.
    ③ manifest 아이콘·R8 설정 유지, 앱 이름 MyBrowser Anti AdBlock.
    """
    log("앱 아이콘 (1.0.0 — 3안 검은 타일·지구본·빨간 방패)")
    res = ROOT / "app/src/main/res"
    adap = (res / "mipmap-anydpi-v26/ic_launcher.xml").read_text(encoding="utf-8")
    check("adaptive icon 이 바탕(벡터)·앞면(PNG)을 가리킴",
          "@drawable/ic_launcher_bg" in adap and "@drawable/ic_launcher_fg" in adap)
    bg = res / "drawable/ic_launcher_bg.xml"
    fg = res / "drawable-nodpi/ic_launcher_fg.png"
    check("바탕 = 검은색 벡터 XML", bg.exists() and "#FF000000" in bg.read_text(encoding="utf-8"))
    check("앞면 PNG 있음 (drawable-nodpi/ic_launcher_fg.png)", fg.exists() and fg.stat().st_size > 1000)
    dens = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]
    ok = all((res / f"mipmap-{d}/ic_launcher.png").exists()
             and (res / f"mipmap-{d}/ic_launcher_round.png").exists() for d in dens)
    check("레거시 mipmap PNG 5해상도 (ic_launcher·ic_launcher_round)", ok)

    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    m = re.search(r"minSdk\s+(\d+)", gradle)
    check("minSdk 26 이상", bool(m) and int(m.group(1)) >= 26, m.group(1) if m else "없음")
    rel = re.search(r"buildTypes\s*\{.*?release\s*\{(.*?)\n        \}", gradle, re.S)
    body = rel.group(1) if rel else ""
    check("release R8 유지 (minifyEnabled true · shrinkResources true · proguard-rules.pro)",
          re.search(r"minifyEnabled\s+true", body) is not None
          and re.search(r"shrinkResources\s+true", body) is not None
          and "proguard-rules.pro" in body)

    man = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    strings = (res / "values/strings.xml").read_text(encoding="utf-8")
    check("앱 이름 MyBrowser Anti AdBlock · manifest 아이콘 그대로",
          "<string name=\"app_name\">MyBrowser Anti AdBlock</string>" in strings
          and 'android:icon="@mipmap/ic_launcher"' in man
          and 'android:roundIcon="@mipmap/ic_launcher"' in man)


def check_exit_button_126():
    """1.0.126 (사용자 요청) — 제어창 `나가기 ✕`이 진짜 전체화면에서도 보이고 그 전체화면을 닫는다

    1.0.125까지는 `refreshControlLabels`가 `immersive`만 봐서(`exitBtn.setVisibility(immersive ? …)`),
    유튜브 `⛶`로 올라간 **진짜 전체화면**(`customView != null`)에서는 이 버튼이 숨었다. 게다가 누르면
    늘 `exitVideoMode()`였는데 그 안의 `if (!immersive) return;`에 걸려 아무 일도 없었다 — 나갈 길이
    뒤로 가기와 (막대를 끌어 내린) ⛶뿐이었다.

    ① 보임: `Pure.showExit(fullscreen, immersive)` = `fullscreen || immersive` (진짜 전체화면 포함)
    ② 누름: `onBack()` — 진짜 전체화면이면 `exitFullscreen()`(⛶에서 올라왔으면 그 ⛶로 복귀),
       ⛶ 전체 페이지면 `exitVideoMode()`. 뒤로 가기와 같은 순서 한 곳.
    ③ `MainActivity` 0줄, 앱 이름·아이콘·R8·Play Console 그대로.
    """
    log("제어창 나가기 ✕ — 진짜 전체화면에서도 보이고 즉시 나감 (1.0.126)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/VideoControlsCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    rcl = method_body(vc, "refreshControlLabels") or ""
    pure = vc[vc.index("static final class Pure"):]
    ob = method_body(vc, "onBack") or ""

    # ---- ① 진짜 전체화면에서도 보인다
    check("보임 판단을 Pure.showExit(fullscreen, immersive) 한 곳으로 (customView != null 포함)",
          "static boolean showExit(boolean fullscreen, boolean immersive) {" in pure
          and "return fullscreen || immersive;" in pure, pure[-400:])
    check("refreshControlLabels가 그 판단으로 나가기 ✕를 보임/숨김",
          "exitBtn.setVisibility(Pure.showExit(customView != null, immersive) ? View.VISIBLE : View.GONE);" in rcl,
          rcl[-300:])
    check("예전처럼 immersive만 보지 않음 (진짜 전체화면에서 숨던 1.0.125 규칙 제거)",
          "immersive ? View.VISIBLE : View.GONE" not in vc)

    # ---- ② 누르면 뒤로 가기와 같은 순서로 나간다
    check("나가기 ✕ 클릭 = onBack() (진짜 전체화면이면 exitFullscreen 경로)",
          "exitBtn.setOnClickListener(v -> onBack());" in vc
          and "exitBtn.setOnClickListener(v -> exitVideoMode())" not in vc)
    check("onBack: Pure.backStep의 단계대로 — 열린 목록 → 진짜 전체화면(exitFullscreen) → ⛶ 전체 페이지(exitVideoMode)",
          "Pure.backStep(listOpen(), customView != null, immersive)" in ob
          and ob.index("case Pure.BACK_LIST:") < ob.index("case Pure.BACK_FULLSCREEN:")
          and ob.index("case Pure.BACK_FULLSCREEN:") < ob.index("case Pure.BACK_IMMERSIVE:")
          and ob.index("exitFullscreen();") < ob.index("exitVideoMode();"), ob[:300])
    check("Pure.backStep: 목록이 열려 있으면 목록부터, 아니면 전체화면 → ⛶ (1.0.130)",
          "static int backStep(boolean listOpen, boolean fullscreen, boolean immersive) {" in pure
          and "if (listOpen) return BACK_LIST;" in pure
          and "if (fullscreen) return BACK_FULLSCREEN;" in pure
          and "if (immersive) return BACK_IMMERSIVE;" in pure
          and "return BACK_NONE;" in pure)
    check("VideoControlsCheck가 backStep 4가지를 확인", "Pure.backStep" in chk
          and "목록이 열려 있으면 목록부터" in chk)
    check("exitFullscreen은 customView를 실제로 내리고, ⛶에서 올라왔으면 그 ⛶로 되돌림 (1.0.124 유지)",
          "fullscreen.removeView(customView);" in (method_body(vc, "exitFullscreen") or "")
          and "if (returnToImmersive) {" in (method_body(vc, "exitFullscreen") or ""))

    # ---- ③ MainActivity 0줄·검사·문서
    check("MainActivity 0줄 (제어창은 VideoControls가 혼자 맡는다)", "exitBtn" not in main)
    check("VideoControlsCheck가 나가기 ✕ 보임 판단 4가지를 확인 (진짜 전체화면 포함 — 1.0.126)",
          "VideoControls.Pure.showExit" in chk and "1.0.126" in chk
          and "진짜 전체화면(immersive 아님) = 보임" in chk
          and chk.count("VideoControls.Pure.showExit") >= 4)
    check("기능 문서가 1.0.126(나가기 ✕이 진짜 전체화면에서도 보이고 즉시 나감)을 적음",
          "1.0.126" in docs and "나가기 ✕" in docs and "showExit" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.126"]
    check("VERSIONS 1.0.126 행에 나가기 ✕ 수정을 적음",
          bool(row) and "나가기" in row[0][1] and "전체화면" in row[0][1], row[0][1][:80] if row else "표 없음")
    check("VERSIONS 머리말·구조 요약이 1.0.130을 가리킴",
          "1.0.94 ~ 1.0.130" in vers and "지금 구조 한눈에 (1.0.130)" in vers
          and "1.0.126" in vers.split("## 버전 표")[0])
    check("README·파일 지도가 1.0.126을 적음", "1.0.126" in readme and "1.0.126" in map_md)

def check_systembars_129():
    """1.0.129 (사용자 요청 — 녹화 45616 + 코드 감사): 전체화면 시스템 바를 단일 관문으로

    ① `ThemeHelper.syncSystemBars()` 한 곳만 `insetsController.hide()/show()`를 부른다 — 전체화면이면
       hide + `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, 아니면 show + `setSystemBarsAppearance`.
       `setLightNavBar`·`VideoControls.hideBars`·`PlaybackSpeed`는 그 관문을 부르는 얇은 길이다.
    ② insets 리스너가 **전체화면인데 시스템 바가 보이면 즉시 다시 잠근다** (키보드 IME 동안은 제외, `relocking`으로 재진입 방지).
       `MainActivity.onWindowFocusChanged`도 포커스 복귀 때 관문을 부른다(알림창·다른 앱 복귀).
    ③ 하단 막대의 내비게이션 바 여백은 `getInsetsIgnoringVisibility`(보였을 때의 높이)까지 보는
       `FullscreenBar.Pure.navReserve` — 스와이프로 바가 잠깐 내려와도 하단 메뉴가 반쯤 잘리지 않는다.
    """
    log("시스템 바 단일 관문 · insets 즉시 재잠금 · 하단 막대 여백 (1.0.129)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    th = (jd / "ThemeHelper.java").read_text(encoding="utf-8")
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    ps = (jd / "PlaybackSpeed.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    tr = (jd / "Translate.java").read_text(encoding="utf-8")
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    chk_f = (ROOT / "tests/FullscreenBarCheck.java").read_text(encoding="utf-8")
    docs_fb = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    docs_vf = (ROOT / "docs/features/video-fullscreen.md").read_text(encoding="utf-8")
    docs_core = (ROOT / "docs/features/core.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① 단일 관문
    sync = method_body(th, "syncSystemBars") or ""
    check("syncSystemBars 한 곳이 hide/show·행동·아이콘 밝기를 모두 정함",
          "c.hide(WindowInsets.Type.systemBars());" in sync
          and "c.show(WindowInsets.Type.systemBars());" in sync
          and "BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE" in sync
          and "setSystemBarsAppearance(want, mask);" in sync, sync[:240])
    check("전체화면 판단은 video.videoUiActive()",
          "boolean full = a.video != null && a.video.videoUiActive();" in sync)
    check("setLightNavBar는 관문 + 여백 재계산만 (직접 show/hide 없음)",
          (method_body(th, "setLightNavBar") or "").strip() == "syncSystemBars();\n        layoutForInsets();")
    check("insetsController를 만지는 곳은 ThemeHelper 한 곳",
          th.count(".getInsetsController()") == 1
          and all(".getInsetsController()" not in s for s in (vc, ps, main, tr, bars)))
    check("VideoControls.hideBars는 관문을 부르기만",
          (method_body(vc, "hideBars") or "").strip() == "a.theme.syncSystemBars();")
    check("enterImmersive = hideBars + layoutForInsets (길은 하나)",
          (method_body(vc, "enterImmersive") or "").strip() == "hideBars();\n        a.theme.layoutForInsets();")
    check("PlaybackSpeed도 관문으로 (enterImmersive 직접 호출 없앰)",
          "a.theme.syncSystemBars();" in ps and "a.video.enterImmersive();" not in ps)
    check("VideoControls가 setSystemUiVisibility를 직접 부르지 않음",
          "setSystemUiVisibility" not in vc)

    # ---- ② insets 리스너·포커스 복귀에서 재잠금 (2.0.23 — 콜백 안 동기 호출 금지, 다음 프레임으로)
    setup = method_body(th, "setupEdgeToEdge") or ""
    check("insets 리스너가 전체화면 + 시스템 바 보임이면 재잠금을 예약한다 (2.0.23)",
          "a.video.videoUiActive()" in setup
          and "insets.isVisible(WindowInsets.Type.systemBars())" in setup
          and "postRelock();" in setup
          and "syncSystemBars();" not in setup   # 콜백 안에서 동기 호출하지 않는다
          and setup.index("postRelock();") < setup.index("return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED"))
    check("키보드(IME) 동안은 재잠금 제외 + 바가 숨으면 예약 취소",
          "boolean imeVisible = false;" in setup and "insets.isVisible(WindowInsets.Type.ime())" in setup
          and "imeVisible = insets.isVisible(WindowInsets.Type.ime());" in setup
          and "imeVisible || !insets.isVisible(WindowInsets.Type.systemBars())" in setup
          and "cancelRelock();" in setup)
    check("MainActivity.onWindowFocusChanged가 포커스 복귀 때 관문 호출 (그 외 변경 없음)",
          "public void onWindowFocusChanged(boolean hasFocus) {" in main
          and "if (hasFocus && theme != null) theme.syncSystemBars();" in main
          and main.count("theme.syncSystemBars();") == 1)

    # ---- ③ 하단 막대 내비게이션 바 여백 (2.0.25 — 지금 보이는 높이만)
    check("navBarInset = 지금 보이는 내비게이션 바 높이 (2.0.25 — '보였을 때' 예약 제거)",
          "navBarInset = FullscreenBar.Pure.navReserve(sys.bottom);" in th
          and "insets.getInsetsIgnoringVisibility(" not in th)
    check("navReserve = 지금 높이 (음수는 0)",
          "static int navReserve(int visibleBottomPx) {" in fb
          and "return Math.max(0, visibleBottomPx);" in fb)
    check("그 여백이 전체화면 하단 막대 패딩으로 들어감",
          "a.bottomBar.setPadding(a.sysInsets[0], 0, a.sysInsets[2], navBarInset);" in (method_body(th, "layoutForInsets") or ""))
    check("FullscreenBarCheck가 navReserve를 3건 이상 확인",
          chk_f.count("FullscreenBar.Pure.navReserve") >= 3 and "2.0.25" in chk_f)

    # ---- 테스트·문서
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.129"]
    check("VERSIONS 1.0.129 행에 단일 관문·재잠금·여백·권한·저장을 적음",
          bool(row) and "syncSystemBars" in row[0][1] and "navReserve" in row[0][1]
          and "sameScope" in row[0][1] and "saveQuiet" in row[0][1], row[0][1][:80] if row else "표 없음")
    check("VERSIONS 머리말·구조 요약이 지금 버전(1.0.130)을 가리킴",
          "1.0.94 ~ 1.0.130" in vers and "지금 구조 한눈에 (1.0.130)" in vers)
    check("기능 문서 fullscreen-bar·video-fullscreen·core가 1.0.129를 적음",
          "1.0.129" in docs_fb and "syncSystemBars" in docs_fb and "navReserve" in docs_fb
          and "1.0.129" in docs_vf and "syncSystemBars" in docs_vf
          and "syncSystemBars" in docs_core)
    check("README·파일 지도가 1.0.129 시스템 바를 적음",
          "1.0.129" in readme and "syncSystemBars" in readme
          and "1.0.129" in map_md and "syncSystemBars" in map_md)


def check_bottom_bar_224():
    """2.0.24 (사용자 요청 — 스크린샷 2026-11-24 "하단바 글자도 옆으로 이동해서 두께 상부툴바랑 동일하게"):
    하단 7칸을 **한 줄**로 얇게.

    ① 아이콘 위·글자 아래(2줄, 56dp) → **가로 한 줄** [아이콘 · 글자], 두께는 상단 주소 알약과 같은 44dp
       (`TopBarFit.NAV_ROW_DP`, `BrowserBars.barItem`이 `LinearLayout.HORIZONTAL`로 만든다).
    ② 넓은 화면(≥ `TopBarFit.NAV_WIDE_DP` 520dp — 폴드 펼침 840dp)은 글자까지, 좁은 전면(344dp)은 7칸이 49dp뿐이라
       **글자를 접고** 아이콘 24dp만 — `TopBarFit.navWithLabel`·`navLabelFits`가 폭으로 계산한다.
    ③ 폭이 바뀌면(폴드 펴기·접기·회전) `bottomBar`의 레이아웃 리스너가 `BrowserBars.applyNavLayout`을 불러 다시 맞춘다.
    """
    log("하단 7칸 한 줄·반응형 (2.0.24)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bars = (jd / "BrowserBars.java").read_text(encoding="utf-8")
    topfit = (jd / "TopBarFit.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/TopBarFitCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    bar = method_body(bars, "cell") or ""   # 2.0.30: 칸 만들기 본체는 cell (barItem은 얇은 껍데기)

    check("하단 칸은 가로 한 줄 (아이콘 옆에 글자)", "item.setOrientation(LinearLayout.HORIZONTAL);" in bar)
    check("두 줄(VERTICAL)로 되돌리지 않았다", "LinearLayout.VERTICAL" not in bar)
    check("두께는 상단 주소 알약과 같은 44dp",
          "static final int NAV_ROW_DP = 44;" in topfit
          and "item.setMinimumHeight(a.dp(TopBarFit.NAV_ROW_DP));" in bar)
    check("글자는 아이콘 오른쪽 5dp (한 줄이라 위아래 여백 없음)",
          "tlp.leftMargin = a.dp(TopBarFit.NAV_GAP_DP);" in bar
          and "static final int NAV_GAP_DP = 5;" in topfit)
    check("폭에 따라 글자를 접는다 (applyNavLayout — 라벨을 가진 칸마다)",
          "void applyNavLayout(int widthPx) {" in bars
          and "TopBarFit.navWithLabel(widthDp)" in bars
          and "b.label.setVisibility(show ? View.VISIBLE : View.GONE);" in bars)
    check("폴드 펴기·접기·회전에서 다시 맞춘다 (bottomBar 폭이 바뀌면)",
          "a.bottomBar.addOnLayoutChangeListener" in bars and "applyNavLayout(r - l);" in bars)
    check("좁은 전면(344dp)은 아이콘만 24dp · 넓은 화면 경계 520dp",
          "static final int NAV_WIDE_DP = 520;" in topfit
          and "static final int NAV_ICON_NARROW_DP = 24;" in topfit
          and "static final int NAV_ICON_WIDE_DP = 20;" in topfit)
    check("한 칸에 [아이콘 글자]가 들어가는지 폭으로 판단한다 (라벨마다 폭이 다르다, 2.0.30)",
          "static boolean navLabelFits(int screenDp, String label) {" in topfit)
    check("TopBarFitCheck가 하단 칸 폭을 확인",
          "2.0.24" in chk and "TopBarFit.navWithLabel" in chk
          and "TopBarFit.navLabelFits" in chk and "TopBarFit.navCellDp" in chk)
    rows = re.findall(r"^\| \*\*([\d.]+)\*\* \| (.+?) \| ", docs, re.M)
    row = [r for r in rows if r[0] == "2.0.24"]
    check("VERSIONS 2.0.24 행에 하단 7칸 한 줄을 적음",
          bool(row) and "하단 7칸" in row[0][1] and "44dp" in row[0][1], row[0][1][:80] if row else "표 없음")
    check("파일 지도·README가 하단 칸 모양을 적음",
          "applyNavLayout" in map_md and "한 줄" in readme)


def check_update_285():
    """2.0.85 (사용자 스크린샷 — 더보기 첫 화면 맨 아래 `내 브라우저 2.0.82-ag` 줄을 빨갛게 표시
    "업데이트 확인하기 쉽도록 여기에다 표시하는 건 어떨까?"):
    더보기 하단 버전 줄을 `[업데이트 확인]` 할 수 있게 하고 update-list(versions.json)와 연동.

    - BrowserMenu.versionLine(): `내 브라우저 2.0.N-ag` + 누를 수 있는 `업데이트 확인` 칩(옅은 강조색 바탕),
      줄 아무 곳이나 누르면 더보기 카드를 닫고 UpdateChecker.check() (목록형·바둑판형 모두 이 줄).
    - 새 독립 모듈 UpdateChecker.java (Feature 아님 · MainActivity 0줄): versions.json 의
      `id = "my-browser"`(패키지 `com.hsh.mybrowser.antigravity`, 예전 `mybrowser-anti`도) 항목을
      백그라운드 스레드의 HttpURLConnection + org.json 으로 읽는다.
    - 순수 계산 `UpdateChecker.Pure`(isNewer·compareVersion·reason·fileNameFor)는 안드로이드 없이 돈다 →
      tests/UpdateCheckerCheck.java.
    """
    log("더보기 하단 [업데이트 확인] (2.0.85)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    menu = (jd / "BrowserMenu.java").read_text(encoding="utf-8")
    updater = (jd / "UpdateChecker.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/UpdateCheckerCheck.java").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/menu.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    vl = method_body(menu, "versionLine") or ""
    check("2.0.85: 버전 줄이 가로 줄 — 버전 글자 + 누를 수 있는 업데이트 확인 칩",
          "LinearLayout.HORIZONTAL" in vl and '"내 브라우저 " + versionName()' in vl
          and "UpdateChecker.Pure.UPDATE_LABEL" in vl)
    check("2.0.85: 칩은 옅은 강조색 바탕 + 강조색 글자 (색 토큰만)",
          "a.accentSoft()" in vl and "a.accent()" in vl and "Typeface.DEFAULT_BOLD" in vl)
    check("2.0.85: 줄 전체·칩 모두 탭 가능 → 더보기 카드를 닫고 update.check()",
          "View.OnClickListener go = v -> {" in vl and "hide();" in vl and "update.check();" in vl
          and "row.setOnClickListener(go);" in vl and "chip.setOnClickListener(go);" in vl)
    check("2.0.85: 목록형·바둑판형 모두 같은 versionLine() 을 쓴다",
          "View ver = versionLine();" in menu and "popCard.addView(ver);" in menu
          and "gridOn() ? grid.build(" in menu)
    check("2.0.85: BrowserMenu 가 UpdateChecker 를 들고 닫힘·열림 판단에 포함",
          "final UpdateChecker update;" in menu and "this.update = new UpdateChecker(a);" in menu
          and "|| update.isShowing();" in (method_body(menu, "isOpen") or "")
          and "update.close();" in (method_body(menu, "hide") or ""))
    check("2.0.85: 버전 줄은 시스템바·영상 도우미를 부르지 않음",
          "a.theme." not in vl and "a.fullscreenBar." not in vl and "a.video." not in vl)

    check("UpdateChecker 는 독립 모듈(Feature 아님 · MainActivity 0줄)",
          "final class UpdateChecker {" in updater and "implements Feature" not in updater
          and "UpdateChecker" not in main)
    check("update-list 주소·키: versions.json 의 id mybrowser-anti-adblock · 패키지",
          'static final String URL = "https://raw.githubusercontent.com/HSH88888/update-list/main/versions.json";' in updater
          and 'static final String APP_ID = "mybrowser-anti-adblock";' in updater
          and 'static final String PACKAGE = "com.hsh.mybrowser.adblock";' in updater)
    check("apps[] 에서 id(mybrowser-anti-adblock) 우선, 없으면 패키지명으로 찾음",
          "static JSONObject findApp(JSONArray apps)" in updater
          and 'APP_ID.equals(id)' in updater
          and "PACKAGE.equals(o.optString(\"package\", \"\"))" in updater)
    check("백그라운드 스레드 + HttpURLConnection + org.json (외부 라이브러리 없음)",
          "new Thread(() -> {" in updater and "t.setDaemon(true);" in updater
          and "a.ui.post(() -> {" in updater and "HttpURLConnection" in updater
          and "new JSONObject(text)" in updater and "org.json.JSONArray" in updater
          and "c.setConnectTimeout(CONNECT_TIMEOUT_MS);" in updater
          and "c.setReadTimeout(READ_TIMEOUT_MS);" in updater)
    check("최신이면 토스트 · 새 버전이면 카드(변경사항 notes + [닫기][다운로드])",
          "a.toast(Pure.latestMessage(r.localVersion));" in updater
          and "showNewerCard(r);" in updater and "SheetUi.cardDialog(a, card)" in updater
          and 'SheetUi.buttons(a, "닫기"' in updater and '"다운로드"' in updater
          and "SheetUi.askText(a, r.notes)" in updater and "SheetUi.capCard(a, card, notesScroll)" in updater)
    check("다운로드: 시스템 DownloadManager → 공용 Downloads · APK MIME · 알림, 실패 시 브라우저 폴백",
          "new DownloadManager.Request(Uri.parse(url))" in updater
          and "req.setMimeType(APK_MIME);" in updater
          and "VISIBILITY_VISIBLE_NOTIFY_COMPLETED" in updater
          and "req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);" in updater
          and "dm.enqueue(req);" in updater and "openUrl(url);" in updater
          and "new Intent(Intent.ACTION_VIEW, Uri.parse(url))" in updater)
    check("오프라인·오류는 크래시 없이 깔끔한 안내 (Result.error + Pure.reason)",
          "r = Result.error(\"확인하지 못했어요 — \" + Pure.reason(e));" in updater
          and "if (r.failed) {" in updater and "a.toast(r.message);" in updater
          and "if (a.isFinishing() || a.isDestroyed()) return;" in updater)
    check("순수 계산 Pure — isNewer·compareVersion·versionParts·reason·fileNameFor",
          all(s in updater for s in ("static boolean isNewer(", "static int compareVersion(",
                                     "static int[] versionParts(", "static String reason(",
                                     "static String fileNameFor(")))
    pure_body = updater[updater.index("static final class Pure"):]
    check("Pure 안에는 android·org.json 참조가 없음 (JDK 테스트에서 돎)",
          "android." not in pure_body and "org.json" not in pure_body)
    check("2.0.85: UpdateCheckerCheck 가 견주기·까닭·파일 이름을 확인",
          "UpdateChecker.Pure.isNewer" in chk and "UpdateChecker.Pure.compareVersion" in chk
          and "UpdateChecker.Pure.reason" in chk and "UpdateChecker.Pure.fileNameFor" in chk
          and "2.0.85" in chk)
    check("2.0.85: 버전 기록·메뉴 문서·파일 지도·README 에 반영",
          "2.0.85" in vers and "UpdateChecker.java" in vers
          and "2.0.85" in docs and "UpdateChecker.java" in docs
          and "UpdateChecker.java" in map_md
          and "업데이트 확인" in readme)
