"""정적 검사 모듈: ai_voice_security (7개 검사)."""
import re
import shutil
import subprocess
from pathlib import Path

from checks._common import ROOT, JS_DIR, check, log, method_body, _vector_xml, _aapt2_icon_compile, js_guard_names


def check_sns_app_jump_1090():
    """1.0.90 (사용자 요청): 틱톡 바로가기를 눌러도 틱톡 **앱**으로 넘어가지 않게
    - 홈의 바로가기를 누르면 화면은 아직 home.html — view.getUrl()만 보면 SNS 호스트를 못 알아본다
      → a.currentUrl도 보고, 주소 자체가 SNS 앱 스킴(snssdk1233://·tiktok://·musically://)이면 같이 막는다
    - 홈 바로가기를 만진 것(lastWebTouch 10초 유예)으로 다른 앱이 열리지 않게 isHome도 조건에 둔다"""
    log("틱톡 앱 자동 연결 막기 (1.0.90)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    body = method_body(bw, "shouldOverrideUrlLoading") or ""
    check("SNS 호스트를 지금 페이지와 a.currentUrl 둘 다에서 봄",
          "LinkRouter.isSnsHost(page)" in body and "LinkRouter.isSnsHost(a.currentUrl)" in body)
    check("SNS 앱 스킴(틱톡 등)은 주소로도 막음", "LinkRouter.isSnsAppLink(u)" in body)
    check("막을 때는 앱으로 넘기지 않고 blockAppJump (브라우저에서 계속)",
          "a.links.blockAppJump(u, page)" in body and "return true;" in body)
    check("홈 바로가기를 만진 유예로 외부 앱을 열지 않음 (isHome 조건)",
          "MainActivity.isHome(page)" in body)
    lr = (jd / "LinkRouter.java").read_text(encoding="utf-8")
    pure = lr[lr.index("static final class Pure"):]
    check("LinkRouter.Pure.isSnsAppLink가 있음 (안드로이드 없이 확인)",
          "static boolean isSnsAppLink(String url)" in pure and "static String schemeOf(String url)" in pure)
    for scheme in ("snssdk", "tiktok", "musically", "instagram", "barcelona", "threads"):
        check("SNS 앱 스킴 '" + scheme + "'", '"' + scheme + '"' in pure)
    check("intent:// 안의 SNS 패키지도 봄",
          "com.zhiliaoapp.musically" in pure and "com.instagram.android" in pure
          and "scheme=" in pure)
    check("LinkRouterCheck가 SNS 앱 링크를 확인함",
          "isSnsAppLink" in (ROOT / "tests/LinkRouterCheck.java").read_text(encoding="utf-8"))

def check_geo_permission_1094():
    """1.0.94: 웹 지도 '현재 위치' — GPS 위치 권한
    - 웹뷰는 `onGeolocationPermissionsShowPrompt`를 비워 두면 거절 → `GeoPermission`(Feature)로 넘긴다
    - 앱이 이미 위치 권한을 갖고 있어도 **매번 둥근 카드로 묻는다** (어느 사이트인지 + 기기 안에서만 쓴다는 안내 —
      플레이 스토어·사용자 안내용 문구가 바뀌면 스토어 개인정보처리방침과 어긋나므로 문구를 고정한다)
    - [거부]·창 닫기·새 요청·onDestroy에서 기다리던 콜백을 false로 정리 (누수 방지, retain=false)
    - 정확·대략 중 하나만 허용해도 페이지에는 허용(true)"""
    log("웹 지도 위치 권한 (1.0.94)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    man = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    check("Manifest: 정확한 위치 권한", 'android:name="android.permission.ACCESS_FINE_LOCATION"' in man)
    check("Manifest: 대략 위치 권한", 'android:name="android.permission.ACCESS_COARSE_LOCATION"' in man)
    check("Manifest: GPS 없는 기기에서도 설치되게 uses-feature required=false",
          re.search(r'<uses-feature\s+android:name="android\.hardware\.location\.gps"\s+android:required="false"\s*/>', man)
          is not None)

    jd_geo = (jd / "GeoPermission.java").read_text(encoding="utf-8")
    pure = jd_geo[jd_geo.index("static final class Pure"):]
    check("GeoPermission은 Feature 구현 (MainActivity 비대해지지 않게 파일 하나)",
          "final class GeoPermission implements Feature" in jd_geo)
    check("안내 카드 제목", 'static final String TITLE = "📍 위치 정보 사용";' in pure)
    check("본문: {호스트}에서 현재 위치를 요청합니다", '"에서 현재 위치를 요청합니다.\\n\\n"' in pure)
    check("본문: 사이트에 전달된다는 안내 (1.0.129)",
          "허용하면 이 사이트에 현재 위치가 전달됩니다." in pure)
    check("본문: 앱은 별도로 수집·저장하지 않는다는 안내 (1.0.129)",
          "브라우저 앱은 위치 정보를 별도로 수집·저장하지 않습니다." in pure)
    check("예전의 '이 기기 안에서만' 문구는 없음 (사이트가 받는다는 사실을 흐림)",
          "이 기기 안에서만" not in jd_geo)
    check("호스트를 모르면 '이 사이트'", 'static final String NO_HOST = "이 사이트";' in pure)
    check("안내 창은 시스템 AlertDialog가 아니라 SheetUi 둥근 카드",
          "SheetUi.card(a, 24)" in jd_geo and "AlertDialog" not in jd_geo)
    check("카드 창 폭은 SheetUi.cardDialog(최대 360dp) — 폭을 직접 잡지 않음",
          "SheetUi.cardDialog(a, box, CARD_MAX_DP)" in jd_geo
          and "static final float CARD_MAX_DP = 360f;" in jd_geo and ".setLayout(" not in jd_geo)
    check("[거부] [허용] 50:50 나란히", 'SheetUi.buttons(a, "거부"' in jd_geo and '"허용", a.accent()' in jd_geo)
    check("허용·거부 모두 retain=false로 답함", "cb.invoke(origin, granted, false);" in jd_geo)
    check("거부·창 닫기·새 요청·onDestroy에서 false로 정리",
          "if (!allowing && Pure.sameScope(t, token)) answer(false);" in jd_geo
          and "public void onDestroy()" in jd_geo and jd_geo.count("reset();") >= 2)
    # 1.0.129 — 요청 번호: 늦게 도착한 옛 요청의 답이 새 요청에 가지 않게
    check("요청 번호(token·permToken)를 매겨 같은 요청에만 답함 (1.0.129)",
          "int token = 0;" in jd_geo and "int permToken = 0;" in jd_geo
          and "static boolean sameScope(int askToken, int currentToken) {" in pure
          and "return askToken != 0 && askToken == currentToken;" in pure)
    check("권한 결과·카드 닫힘이 지금 요청인지 먼저 확인 (1.0.129)",
          "if (!Pure.sameScope(t, token)) return;" in (method_body(jd_geo, "onPermissionResult") or "x")
          and "if (!allowing && Pure.sameScope(t, token)) answer(false);" in jd_geo
          and "void askAndroidPermission(int t)" in jd_geo)
    check("reset·answer가 번호를 비워 두 번 답하지 않음 (1.0.129)",
          (method_body(jd_geo, "answer") or "").count("token = 0;") == 1
          and (method_body(jd_geo, "answer") or "").count("permToken = 0;") == 1
          and (method_body(jd_geo, "reset") or "").count("token = 0;") == 1)
    check("안드로이드 권한은 정확·대략을 함께 물음 (12+ '대략' 선택)",
          "a.requestPermissions(new String[]{FINE, COARSE}, REQ_LOCATION);" in jd_geo)
    check("정확·대략 중 하나만 허용해도 허용",
          "static boolean hasAnyLocationGrant(int[] grantResults)" in pure
          and "for (int r : grantResults) if (r == GRANTED) return true;" in pure)
    check("MainActivity에는 필드·features·권한 결과 1~2줄만",
          "    final GeoPermission geo = new GeoPermission(this);" in
          (jd / "MainActivity.java").read_text(encoding="utf-8")
          and "voice, voiceCmd, geo" in (jd / "MainActivity.java").read_text(encoding="utf-8")
          and "if (requestCode == GeoPermission.REQ_LOCATION) geo.onPermissionResult(grantResults);" in
          (jd / "MainActivity.java").read_text(encoding="utf-8"))
    check("요청 번호는 마이크(31)와 겹치지 않게", "static final int REQ_LOCATION = 32;" in jd_geo
          and "REQ_RECORD_AUDIO = 31" in (jd / "MicPermission.java").read_text(encoding="utf-8"))

    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    check("WebChromeClient가 위치 요청을 GeoPermission으로 넘김",
          "public void onGeolocationPermissionsShowPrompt(String origin," in bw
          and "a.geo.onPrompt(origin, callback);" in bw)
    check("웹뷰 위치 기능을 켬", "s.setGeolocationEnabled(true);" in bw)

    check("GeoPermissionCheck가 문구·권한 결과를 확인함",
          "GeoPermission.Pure.bodyText" in (ROOT / "tests/GeoPermissionCheck.java").read_text(encoding="utf-8")
          and "hasAnyLocationGrant" in (ROOT / "tests/GeoPermissionCheck.java").read_text(encoding="utf-8")
          and "GeoPermission.Pure.sameScope" in (ROOT / "tests/GeoPermissionCheck.java").read_text(encoding="utf-8"))
    check("기능 문서 location.md + CLAUDE.md 링크",
          (ROOT / "docs/features/location.md").exists()
          and "docs/features/location.md" in (ROOT / "CLAUDE.md").read_text(encoding="utf-8"))

def check_image_search_1103():
    """1.0.103 (폴드8 실기기 확인): 사진 → 구글 렌즈가 '컬렉션에 추가'로 열리던 문제
    - 원인: 최신 안드로이드·갤럭시에는 단독 렌즈 패키지가 없고, 구글 앱(`googlequicksearchbox`)에
      `ACTION_SEND`하면 렌즈가 아니라 '저장됨·컬렉션에 추가' 시트가 열린다.
    - 1.0.103: **구글 앱에 ACTION_SEND하는 코드를 완전히 없앴다**(상수·`<queries>`까지).
      http(s) 사진은 ① 렌즈 앱(`com.google.ar.lens`)이 있으면 사진을 받아 그쪽으로 ② 없으면(대부분의 최신 폰)
      사진을 받지도 않고 곧바로 `Pure.lensWebUrl`(lens.google.com/uploadbyurl?url=인코딩)을 `a.web.loadUrl`로 연다.
      `data:` 사진만 캐시 저장 뒤 렌즈 앱·공유 창.
    """
    log("사진 → 구글 렌즈 연결 (1.0.103 — 구글 앱 공유 제거)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    src = (jd / "ImageSearch.java").read_text(encoding="utf-8")
    man = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    chk = (ROOT / "tests/ImageSearchCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/image-search.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    def code_only(text):
        """주석을 빼고 코드만 (설명에는 패키지 이름을 적어도 되고, 보내는 코드가 있으면 안 되므로)"""
        text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
        text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
        return re.sub(r"//[^\n]*", "", text)

    check("구글 앱(googlequicksearchbox)에 보내는 코드·상수가 없다 (주석 제외)",
          "googlequicksearchbox" not in code_only(src) and "GOOGLE_APP" not in code_only(src))
    check("manifest <queries>에도 구글 앱 패키지를 두지 않는다 (주석 제외)",
          "googlequicksearchbox" not in code_only(man))
    check("manifest <queries>에 렌즈 앱은 있음 (패키지 가시성)",
          '<package android:name="com.google.ar.lens" />' in man)
    check("렌즈 앱 패키지 상수와 렌즈 웹 주소 상수",
          'LENS_APP = "com.google.ar.lens"' in src and "searchbyimage?image_url=" in src)

    search = method_body(src, "search") or ""
    check("보내는 길은 Pure.route(imageUrl, isInstalled(LENS_APP)) 한 곳",
          "Pure.route(imageUrl, isInstalled(LENS_APP))" in search)
    web = search.find('a.toast("구글 렌즈로 검색 중…")')
    check("렌즈 앱이 없으면 사진을 받기 전에 곧바로 렌즈 웹",
          web >= 0 and web < search.find("new Thread(") and "openLensWeb(imageUrl)" in search[web:])
    check("사진을 받는 길은 data: 사진과 렌즈 앱이 있을 때뿐",
          '"data".equals(k)' in search and "new Thread(" in search
          and search.find("new Thread(") > search.find("if (busy)"))

    send = method_body(src, "send") or ""
    order = [send.find("isInstalled(LENS_APP)"), send.find("openLensWeb(imageUrl)"),
             send.find("Intent.createChooser(send")]
    check("보내기 순서: 렌즈 앱 → 렌즈 웹 → 공유 창 (구글 앱 없음)",
          all(i >= 0 for i in order) and order == sorted(order))
    check("렌즈 앱은 설치 확인(isInstalled) + trySend로만 보낸다",
          "getPackageInfo(pkg, 0)" in (method_body(src, "isInstalled") or "")
          and "catch (ActivityNotFoundException | SecurityException" in (method_body(src, "trySend") or ""))
    check("받을 수 있는지 확인하던 canReceive는 목적을 잃어 없앴다", "canReceive" not in src)

    route = method_body(src, "route") or ""
    check("Pure.route: 받을 수 없는 주소는 none, http(s)+렌즈 앱 없음은 web, 나머지는 send",
          '"none"' in route and '"web"' in route and '"send"' in route
          and '!lensApp' in route and "android." not in route)
    check("렌즈 웹은 브라우저(웹뷰)로 연다", "a.web.loadUrl(web)" in (method_body(src, "openLensWeb") or ""))
    lens = method_body(src, "lensWebUrl") or ""
    check("Pure.lensWebUrl은 http·https만 (data:·blob:는 null), UTF-8로 통째 인코딩",
          '!"http".equals(kind(imageUrl))' in lens and 'URLEncoder.encode(imageUrl.trim(), "UTF-8")' in lens
          and "android." not in lens)
    check("순수 확인이 보내는 길·렌즈 웹 주소를 확인함 (ImageSearchCheck)",
          "lensWebUrl(" in chk and "searchbyimage" in chk and 'Pure.route(' in chk)

    check("기능 문서가 구글 앱 제거·직행을 적음",
          "com.google.ar.lens" in docs and "lensWebUrl" in docs and "searchbyimage" in docs
          and "googlequicksearchbox" in docs and "컬렉션" in docs)
    lens_line = next((l for l in readme.splitlines() if "구글 렌즈로 사진 검색" in l), "")
    check("README 렌즈 줄이 렌즈 앱·브라우저 직행을 적고 구글 앱을 말하지 않음",
          "렌즈 앱" in lens_line and "브라우저" in lens_line and "구글 앱" not in lens_line)

def check_image_search_1104():
    """1.0.104 (실기기 영상 + curl 실측): 사진 → 구글 렌즈가 `404. 오류가 발생했습니다`로 열리던 문제
    - 원인: 1.0.103까지 쓰던 `https://lens.google.com/uploadbyurl?url=…`는 웹뷰·curl 모두 구글 서버가 404.
    - 1.0.104: `https://www.google.com/searchbyimage?image_url=`로 바꿨다 — 구글 서버가
      `303 → https://www.google.com/search?vsrid=…&udm=26`(렌즈 결과)로 넘겨 주고 200으로 열린다.
      http(s)만 받고 UTF-8로 통째 인코딩하는 규칙(`Pure.lensWebUrl`)은 그대로다.
    """
    log("사진 → 구글 렌즈 웹 주소 (1.0.104 — 404 나던 uploadbyurl → searchbyimage)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    src = (jd / "ImageSearch.java").read_text(encoding="utf-8")
    chk = (ROOT / "tests/ImageSearchCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/image-search.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")

    # 주소는 문자열 안에 `//`가 있어 주석 지우기로는 잘리므로 상수 줄을 그대로 본다
    m = re.search(r'static final String LENS_WEB = "([^"\n]*)";', src)
    check("렌즈 웹 상수는 구글 이미지 검색(searchbyimage) 주소",
          m is not None and m.group(1) == "https://www.google.com/searchbyimage?image_url=",
          m.group(1) if m else "LENS_WEB 없음")
    urls = re.findall(r'"([^"\n]*)"', src)   # 코드 안 문자열 (주석은 문자열이 아니라 안 걸림)
    check("404를 돌려주던 lens.google.com/uploadbyurl을 코드 문자열로 쓰지 않는다",
          not any("uploadbyurl" in u for u in urls))
    lens = method_body(src, "lensWebUrl") or ""
    check("lensWebUrl은 상수(LENS_WEB) + UTF-8 통째 인코딩 그대로",
          'LENS_WEB + URLEncoder.encode(imageUrl.trim(), "UTF-8")' in lens
          and '!"http".equals(kind(imageUrl))' in lens)
    chk_urls = re.findall(r'"([^"\n]*https?://[^"\n]*)"', chk)
    check("순수 확인(ImageSearchCheck)이 searchbyimage 주소를 기대하고 uploadbyurl은 안 씀",
          any("www.google.com/searchbyimage?image_url=" in u for u in chk_urls)
          and not any("uploadbyurl" in u for u in chk_urls))
    check("기능 문서가 404 원인과 새 주소를 적음",
          "searchbyimage" in docs and "404" in docs and "1.0.104" in docs)
    check("VERSIONS에 1.0.104 항목", "| **1.0.104** |" in vers and "searchbyimage" in vers)

def check_ai_panel_1107():
    """1.0.108 (폴드8 실기기 제보 45521 + 사용자 요청 3건)
    ① AI 질문 모드(✦)도 밑줄·강조 색을 고를 수 있다 — `Prefs.AI_COLOR`(`aiColor`, 빈 값 = 언어별 기본 색),
       `AiAsk.Pure.color`(형식 검사)·`Pure.colorsArg`(여덟 언어 + x) → `__mybTr(true,'',색,'ask')`,
       `translate_pick.js`의 `applyAiColors`가 `AI_DEFAULT`로 되돌린 뒤 덮음, 색을 바꾸면 켜져 있을 때 바로 다시 칠함.
       고르는 곳 = AI 버튼 길게 누르기 = 더보기 › 도구 › AI 질문 설정(`showTailDialog`) 둥근 카드(`SheetUi.cardDialog`)
       — 붙일 말 + '언어별 기본 색' +번역과 같은 12색(`Translate.PALETTE`).
    ② 아래 창 UI 통일: 둥근 카드(위 두 모서리 20dp·outline·elevation) + 가운데 손잡이 막대 36×4dp + ✕ 아이콘,
       `크게/작게` 버튼 없음. 머리를 위아래로 끌면 높이가 따라오고(`onHeadTouch` → `Pure.dragHeight`), 25~90%,
       22% 이하거나 아래로 900px/s 넘게 튕기면 닫음(`Pure.closeOnRelease`), AI 입력줄은 둥근 알약 + 둥근 보내기.
    ③ ⛶ 전체 페이지에서 창을 닫으면 상단이 내려오고 하단이 반쯤 잘리던 버그:
       `VideoControls.hideBars` + `Translate.restoreFullscreenBars`(다시 숨김·350ms 뒤 한 번 더)
       + `ThemeHelper.layoutForInsets`(전체화면에서도 topBar 상태바 여백·bottomBar `navBarInset`)
       + `FullscreenBar.onInsets`/`bottomLayout`(높이가 바뀌면 숨김 거리 다시 잼).
    """
    log("AI 색·아래 창·⛶ 막대 자리 (1.0.108)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    ai = (jd / "AiAsk.java").read_text(encoding="utf-8")
    tr = (jd / "Translate.java").read_text(encoding="utf-8")
    th = (jd / "ThemeHelper.java").read_text(encoding="utf-8")
    fb = (jd / "FullscreenBar.java").read_text(encoding="utf-8")
    vc = (jd / "VideoControls.java").read_text(encoding="utf-8")
    js = (ROOT / "app/src/main/assets/js/translate_pick.js").read_text(encoding="utf-8")
    tchk = (ROOT / "tests/TranslateCheck.java").read_text(encoding="utf-8")
    achk = (ROOT / "tests/AiAskCheck.java").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_translate.py").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/translate.md").read_text(encoding="utf-8")
    fdoc = (ROOT / "docs/features/fullscreen-bar.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    # ---- ① AI 밑줄·강조 색
    check("저장값 Prefs.AI_COLOR (aiColor, 빈 값 = 언어별 기본 색)",
          'static final String AI_COLOR = "aiColor";' in prefs
          and 'a.prefs.getString(Prefs.AI_COLOR, "")' in ai)
    check("색은 #rrggbb만 받고 잘못된 값은 빈 값(=기본)",
          'return c.matches("#[0-9a-f]{6}") ? c : DEFAULT_COLOR;' in ai)
    check("JS 색 인자 = 언어별 쌍 (en:#…,ko:#…) — 1.0.109에서 언어별 색으로",
          'b.append(code).append(\':\').append(hex);' in ai and "for (String code : LANGS)" in ai)
    js_call = "__mybTr(true,'" + '"' + " + langs() + " + '"' + "','" + '"' + " + colorsArg()"
    check("AI 모드 시작 스크립트가 언어·색을 넘김 (__mybTr(true,언어,색,'ask'), 1.0.109)",
          "private String startJs()" in ai and js_call in ai
          and "'ask')" in ai, (method_body(ai, "startJs") or "")[:200])
    check("설정을 바꾸면 AI 모드가 켜져 있을 때 지금 페이지에 바로 다시 칠함",
          "private void applyLook()" in ai and "if (on && a.web != null) a.web.evaluateJavascript(startJs(), null);" in ai)
    check("색 고르기 창은 둥근 카드 (SheetUi.cardDialog)",
          "SheetUi.cardDialog(a, card)" in (method_body(ai, "showTailDialog") or "")
          and 'SheetUi.heading(a, "AI 질문 설정", 17)' in ai)
    check("카드에 붙일 말 목록 + 색 고르기(12색 팔레트)",
          "fillTailList" in ai and "fillLangList" in ai and "pickLangColor" in ai
          and "Translate.PALETTE" in ai and 'a.translator.paintSwatch(t, hex);' in ai
          and '"AI 기본 색으로"' in ai)
    check("더보기 › 도구 › AI 질문 설정도 같은 창",
          "a.aiAsk.showTailDialog()" in (jd / "ToolsSheet.java").read_text(encoding="utf-8"))
    check("translate_pick.js: ask 모드도 색 인자를 쓴다 (기본으로 되돌린 뒤 덮음)",
          "function applyAiColors(str)" in js and "AI_DEFAULT" in js
          and "if (askMode) {" in js and "applyAiColors(colors);" in js
          and js.index("applyAiColors(colors);") < js.index("if (on && ON) return draw();"))
    check("웹 테스트가 고른 색·기본으로 되돌리기를 확인 (test_ai_colors)",
          "async def test_ai_colors(browser)" in web and "test_ai_colors" in web[web.index("TESTS = "):])
    check("순수 확인 AiAskCheck가 색 저장값·색 인자를 확인",
          "AiAsk.Pure.color" in achk and "AiAsk.Pure.colorsArg" in achk)

    # ---- ② 아래 창 UI 통일·스와이프 높이
    check("크게/작게 버튼을 없앴다 (sizeBtn·setBig 없음)",
          "sizeBtn" not in tr and "setBig(" not in tr and '"크게"' not in tr)
    check("위 두 모서리만 20dp 둥근 카드 + outline 테두리 + 그림자",
          "bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});" in tr
          and "bg.setStroke(Math.max(1, a.dp(1)), a.color(R.color.outline));" in tr
          and "panel.setElevation(a.dp(16));" in tr and "CORNER_DP = 20" in tr)
    check("머리 = 가운데 손잡이 막대 36×4dp + 제목 + ✕ 아이콘",
          "GRIP_W_DP = 36, GRIP_H_DP = 4" in tr
          and "a.iconButton(R.drawable.ic_close" in tr
          and "gripRow.setGravity(Gravity.CENTER);" in tr)
    check("머리를 끌면 높이가 따라온다 (onHeadTouch → Pure.dragHeight)",
          "panelHead.setOnTouchListener((v, e) -> onHeadTouch(e));" in tr
          and "setPanelPx(Pure.dragHeight(dragStartPx + Math.round(up), screenH(), a.dp(Pure.DRAG_FLOOR_DP)));" in tr)
    check("손을 뗀 순간 판단: 22% 이하·아래로 900px/s = 닫기, 아니면 25~90%",
          "if (Pure.closeOnRelease(panelPx(), screenH(), vy)) closePanel();" in tr
          and "else setPanelPx(Pure.settleHeight(panelPx(), screenH()));" in tr
          and "static boolean closeOnRelease(int px, int screenH, float velocityY) {" in tr
          and "CLOSE_FRAC = 0.22f" in tr and "FLING_DOWN = 900f" in tr
          and "velocity.getYVelocity()" in tr)
    check("처음 45% · 폴드·회전에도 비율 유지",
          "DEFAULT_FRAC = 0.45f" in tr and "MIN_FRAC = 0.25f" in tr and "MAX_FRAC = 0.90f" in tr
          and "setPanelPx(Pure.settleHeight(Math.round(screenH() * panelFrac), screenH()));" in tr)
    check("새로 열 때는 45%에서 시작 (닫았던 높이를 기억하지 않음)",
          "boolean was = panelOpen();" in tr and "panelFrac = Pure.DEFAULT_FRAC;" in tr)
    check("AI 입력줄 = 둥근 알약 + 둥근 보내기",
          "input.setBackground(SheetUi.round(a, a.color(R.color.surface_variant), 20));" in ai
          and "sendBtn.setBackground(SheetUi.round(a, a.aiAccent(), 18));" in ai)
    check("순수 확인 TranslateCheck가 높이 규칙을 확인",
          "Translate.Pure.dragHeight" in tchk and "Translate.Pure.closeOnRelease" in tchk
          and "Translate.Pure.settleHeight" in tchk)

    # ---- ③ ⛶에서 창을 닫을 때 막대 자리
    check("시스템 바 숨기기를 따로 (VideoControls.hideBars) — enterImmersive가 부름",
          "void hideBars() {" in vc and "void enterImmersive() {\n        hideBars();" in vc)
    check("창을 닫으면 전체 페이지에서 다시 숨김 (restoreFullscreenBars)",
          "private void restoreFullscreenBars() {" in tr and "a.video.hideBars();" in tr
          and "if (!a.video.fullPage()) return;" in tr and "restoreFullscreenBars();" in (method_body(tr, "closePanel") or ""))
    check("키보드가 다 내려간 뒤 한 번 더 (350ms)",
          "BARS_RECHECK_MS = 350" in tr and "a.ui.postDelayed" in tr)
    check("전체화면에서도 막대에 상태바·내비 여백 + 다시 재기 (ThemeHelper)",
          "a.dp(6) + a.sysInsets[1]" in (method_body(th, "layoutForInsets") or "")
          and "a.bottomBar.setPadding(a.sysInsets[0], 0, a.sysInsets[2], navBarInset);" in (method_body(th, "layoutForInsets") or "")
          and "a.fullscreenBar.onInsets();" in (method_body(th, "layoutForInsets") or "")
          and "int navBarInset = 0;" in th
          and "navBarInset = FullscreenBar.Pure.navReserve(sys.bottom);" in th)
    check("전체화면을 나가면 막대 여백을 되돌림",
          "a.bottomBar.setPadding(0, 0, 0, 0);   // 전체화면에서 넣은 여백을 되돌림" in th)
    check("FullscreenBar.onInsets가 숨김 거리를 다시 잼 (하단 높이 변화도 감시)",
          "void onInsets() {" in fb and "bottomLayout" in fb
          and "bottom.addOnLayoutChangeListener(bottomLayout);" in fb
          and "a.bottomBar.removeOnLayoutChangeListener(bottomLayout);" in fb)
    check("VideoControls는 FullscreenBar를 직접 부르지 않음 (그대로)",
          "fullscreenBar" not in vc)

    # ---- 문서
    check("기능 문서가 1.0.108 색·손잡이·전체화면 복구를 적음",
          "1.0.108" in docs and "aiColor" in docs and "onHeadTouch" in docs and "restoreFullscreenBars" in docs)
    check("전체 페이지 문서가 시스템 바를 다시 숨기는 규칙을 적음",
          "1.0.108" in fdoc and "hideBars" in fdoc and "onInsets" in fdoc and "45521" in fdoc)
    check("README가 AI 색·손잡이를 적음",
          "밑줄·강조 색" in readme and "손잡이를 위아래로" in readme)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row108 = next((r[1] for r in rows if r[0] == "1.0.108"), "")
    check("VERSIONS 1.0.108 항목 (AI 색·아래 창·전체화면 복구)",
          "applyAiColors" in row108 and "restoreFullscreenBars" in row108,
          "1.0.108" if row108 else "표 없음")
    check("파일 지도가 번역·AI 줄에 1.0.108을 적음",
          "손잡이 끌어 높이 조절(1.0.108)" in map_md)

def check_ai_langs_1109():
    """1.0.109 (사용자 요청 — 文의 `언어 표시 설정`처럼 AI 질문 모드도 언어별 체크·색)
    ① 저장: `Prefs.AI_LANGS`(`aiLangs`, 기본 여덟 언어, 빈 값 = 색 없음·문장 질문은 그대로 — `trLangs`와 같은 규약)
       · `Prefs.AI_COLORS`(`aiColors`, 언어별 `#rrggbb`). 1.0.108의 한 색 `aiColor`는 `migrateColor()`가 한 번만 옮긴다.
    ② `AiAsk.Pure.langs`·`colorsArg`(형식 검사·모르는 코드 버림) + `AiAsk.langs()`·`colorsArg()`
       → `__mybTr(true, 언어, 색, 'ask')`. `Pure`는 안드로이드 클래스를 못 써 `Pure.LANGS`를 따로 둔다(Translate와 같은지 확인).
    ③ `translate_pick.js` `shownLang` — 체크한 언어만 칠하고, 체크를 뺀 언어도 눌러서 질문(문장 찾기는 그대로).
       언어를 못 알아낸 문장(`x`)은 하나도 안 켰으면 안 칠함.
    ④ UI: AI 질문 설정 둥근 카드에 언어별 체크박스 + 색 알약(12색·'AI 기본 색으로') + 「색 처음대로」·「색 모두 끄기」,
       바꾸면 `applyLook()`으로 지금 페이지에 바로 다시 칠함. MainActivity 변경 0줄.
    """
    log("AI 질문 언어별 표시·색 (1.0.109)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    ai = (jd / "AiAsk.java").read_text(encoding="utf-8")
    tr = (jd / "Translate.java").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    js = (ROOT / "app/src/main/assets/js/translate_pick.js").read_text(encoding="utf-8")
    achk = (ROOT / "tests/AiAskCheck.java").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_translate.py").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/translate.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")

    def codes(array_name, src):
        m = re.search(r"static final String\[\] " + array_name + r" = \{([^}]*)\}", src)
        return re.findall(r'"([a-z]+)"', m.group(1)) if m else []

    check("저장값 Prefs.AI_LANGS·AI_COLORS (trLangs·trColors와 같은 규약)",
          'static final String AI_LANGS = "aiLangs";' in prefs and 'static final String AI_COLORS = "aiColors";' in prefs
          and 'a.prefs.getString(Prefs.AI_LANGS, Pure.defaultLangs())' in ai
          and 'a.prefs.getString(Prefs.AI_COLORS, "")' in ai)
    check("Pure.LANGS가 Translate.LANG_CODES와 같음 (Pure는 안드로이드 클래스 못 씀)",
          codes("LANGS", ai) == codes("LANG_CODES", tr) and len(codes("LANGS", ai)) == 8,
          (codes("LANGS", ai), codes("LANG_CODES", tr)))
    check("처음엔 여덟 언어 전부 (defaultLangs = LANGS 조인)", 'return String.join(",", LANGS);' in ai)
    check("빈 값이면 색 없음 · 문장 질문은 그대로 (Pure.langs)",
          "static String langs(String saved)" in ai and "if (!c.isEmpty()) on.add(c);" in ai
          and "for (String code : LANGS)" in ai)
    check("언어별 색 저장값 → 색 인자·색 배열 (틀린 값은 버림)",
          "static String colorsArg(String saved)" in ai and "static String[] langColors(String saved)" in ai
          and "static String colorsString(String[] c)" in ai and "if (hex.isEmpty()) continue;" in ai)
    check("1.0.108의 한 색은 한 번만 여덟 언어 색으로 옮긴다",
          "private void migrateColor()" in ai and "a.prefs.contains(Prefs.AI_COLORS)" in ai
          and 'Pure.migrate(a.prefs.getString(Prefs.AI_COLOR, ""))' in ai and "putString(Prefs.AI_COLORS, moved == null ? \"\" : moved)" in ai
          and ".remove(Prefs.AI_COLOR).apply();" in ai
          and 'static String migrate(String oldColor)' in ai)
    check("언어별 줄 = 체크박스 + 색 알약, 바꾸면 바로 저장·다시 칠함",
          "android.widget.CheckBox cb = new android.widget.CheckBox(a);" in ai
          and "cb.setOnCheckedChangeListener((v, checked) -> saveLangs(checkedLangs(list)));" in ai
          and "paintLangSwatch(sw, colors[idx], idx);" in ai
          and "private void saveLangs(String langs)" in ai and "private void saveColors(String[] colors)" in ai)
    check("색 알약을 누르면 12색 둥근 카드 (AI 기본 색으로)",
          "private void pickLangColor(" in ai and "SheetUi.cardDialog(a, card)" in (method_body(ai, "pickLangColor") or "")
          and "Translate.PALETTE" in (method_body(ai, "pickLangColor") or "")
          and '"AI 기본 색으로"' in ai)
    check("「색 처음대로」·「색 모두 끄기」", '"색 처음대로"' in ai and '"색 모두 끄기"' in ai
          and "saveLangs(\"\")" in ai)
    check("translate_pick.js: shownLang 하나로 판단 (ask도 체크한 언어만)",
          "function shownLang(l)" in js and "return l === 'xx' ? shownAny : !!shown[l];" in js
          and "if (shownLang(sents[i].lang)) (byLang[sents[i].lang] || byX).add(sents[i].range);" in js
          and "} else if (byLang[sents[i].lang] && shownLang(sents[i].lang)) {" in js
          and "if (!hl && !shownLang(sents[i].lang)) continue;" in js)
    check("AI 질문 모드도 언어 인자를 받는다 (askMode로 갈라 두지 않음)",
          "if (typeof langs === 'string') {" in js and "!askMode && typeof langs" not in js
          and "shownAny = Object.keys(shown).length > 0;" in js)
    check("웹 테스트 test_ai_langs (체크한 언어만·색 없이도 질문·색 모두 끄기)",
          "async def test_ai_langs(browser)" in web and "test_ai_langs" in web[web.index("TESTS = "):]
          and "체크를 뺀 언어는 색만 안 보임" in web and "색 모두 끄면 강조가 하나도 없음" in web)
    check("순수 확인 AiAskCheck가 Pure.langs·colorsArg·migrate를 확인",
          "AiAsk.Pure.langs" in achk and "AiAsk.Pure.colorsArg" in achk and "AiAsk.Pure.migrate" in achk
          and "AiAsk.Pure.langColors" in achk)
    check("MainActivity는 건드리지 않음 (설정 읽기·그리기는 AiAsk 안에서)",
          "aiLangs" not in main and "AI_LANGS" not in main and "AI_COLORS" not in main)

    # ---- 문서
    check("기능 문서가 1.0.109 언어별 표시·색을 적음",
          "1.0.109" in docs and "aiLangs" in docs and "aiColors" in docs
          and "shownLang" in docs and "migrateColor" in docs)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row_109 = [r for r in rows if r[0] == "1.0.109"]
    check("VERSIONS 1.0.109 행에 AI 언어별 표시·색을 적음",
          bool(row_109) and "shownLang" in row_109[0][1] and "aiLangs" in row_109[0][1],
          rows[0][0] if rows else "표 없음")
    check("파일 지도·README가 AI 언어별 표시·색을 적음",
          "1.0.109" in map_md and "aiLangs" in map_md and "언어별 색·표시" in readme)

def check_mic_129():
    """1.0.129 (코드 감사): 마이크 권한 — 기억 시점·https·취소 정리

    ① `remember(site)`를 안내 창 [허용] 순간이 아니라 **앱 RECORD_AUDIO까지 실제 허용된 뒤**에만
       (`grantWithAppPermission`·`onAppPermissionResult`) — 거절해도 사이트가 기억되던 것.
    ② `Pure.trusted`·`Pure.remembered`는 **https**만 (www./m./mobile. 정규화는 유지).
    ③ `onPermissionRequestCanceled`가 본 화면·번역 창 웹뷰에 있고 `mic.onCanceled`로 그 요청만 정리.
    """
    log("마이크 권한 — 기억 시점·https·취소 정리 (1.0.129)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    mic = (jd / "MicPermission.java").read_text(encoding="utf-8")
    bw = (jd / "BrowserWebView.java").read_text(encoding="utf-8")
    tr = (jd / "Translate.java").read_text(encoding="utf-8")
    pure = mic[mic.index("static final class Pure"):]
    chk = (ROOT / "tests/MicPermissionCheck.java").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/mic.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    vers = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")

    handle = method_body(mic, "handle") or ""
    grant = method_body(mic, "grantWithAppPermission") or ""
    result = method_body(mic, "onAppPermissionResult") or ""
    check("안내 창 [허용]에서 기억하지 않음 (handle에 remember 없음)",
          handle and "remember(" not in handle, handle[:160])
    check("앱 권한이 이미 있을 때만 grant 안에서 기억", "remember(site, scheme);" in grant)
    check("안드로이드 권한 창에서 허용된 뒤(onAppPermissionResult)에야 기억",
          "remember(site, scheme);" in result and "PERMISSION_GRANTED" in result)
    check("기다리는 요청의 사이트·스킴을 함께 보관",
          "pendingSite = site;" in grant and "pendingScheme = scheme;" in grant
          and "String pendingScheme = \"\";" in mic)
    check("자동 허용·기억 사이트는 https만",
          pure.count('"https".equals(scheme)') >= 2
          and "static boolean trusted(String scheme, String host) {" in pure
          and "static boolean remembered(String list, String host, String scheme) {" in pure)
    check("www./m./mobile. 정규화는 그대로",
          'for (String p : new String[]{"www.", "m.", "mobile."})' in pure)
    check("취소된 요청 정리 (onCanceled — pending·안내 창만)",
          "void onCanceled(PermissionRequest req) {" in mic
          and "if (pending == req) {" in (method_body(mic, "onCanceled") or "x")
          and "if (asking == req) {" in (method_body(mic, "onCanceled") or "x"))
    check("본 화면·번역 창 웹뷰가 onPermissionRequestCanceled를 mic.onCanceled로 넘김",
          bw.count("public void onPermissionRequestCanceled(android.webkit.PermissionRequest request)") == 1
          and "a.mic.onCanceled(request);" in bw
          and tr.count("public void onPermissionRequestCanceled(android.webkit.PermissionRequest request)") == 1
          and "a.mic.onCanceled(request);" in tr)
    check("취소·페이지 이탈 뒤 답해도 앱이 죽지 않음 (safeDeny·safeGrant)",
          "static void safeDeny(PermissionRequest req) {" in mic
          and "static void safeGrant(PermissionRequest req) {" in mic)
    check("tests/MicPermissionCheck.java가 정규화·https·기억 목록을 확인",
          "MicPermission.Pure.trusted" in chk and "MicPermission.Pure.remember" in chk
          and "http 로 내려간 같은 사이트는 자동 허용 아님" in chk)
    check("기능 문서 mic.md가 1.0.129를 적음",
          "1.0.129" in docs and "remember(site" in docs and "onPermissionRequestCanceled" in docs)
    check("README가 1.0.129 마이크 수정을 적음",
          "1.0.129" in readme and "앱 마이크 권한까지 실제로 허용된 뒤" in readme)
    check("파일 지도가 MicPermission 1.0.129를 적음", "1.0.129" in map_md and "MicPermission.java" in map_md)
    rows = re.findall(r"^\| \*\*(1\.0\.\d+)\*\* \| (.+?) \| ", vers, re.M)
    row = [r for r in rows if r[0] == "1.0.129"]
    check("VERSIONS 1.0.129 행에 마이크 기억 시점·https를 적음",
          bool(row) and "RECORD_AUDIO" in row[0][1] and "https" in row[0][1],
          row[0][1][:80] if row else "표 없음")
