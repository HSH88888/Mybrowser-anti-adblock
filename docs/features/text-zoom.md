# 글자 크기 (사이트별·모든 사이트 기본) · 손가락 확대

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `SiteTextZoom.java`, `tests/SiteTextZoomCheck.java`
- `BrowserMenu.java`(번호 300~342·`M_ZOOM`) · `MenuDialogs.java`(글자 크기 시트·`onTextZoomItem` — 1.0.97에서 BrowserMenu에서 갈라짐)
- `ForceZoom.java`, `assets/js/force_zoom.js`
- `BrowserWebView.setup` (setTextZoom)
- `Translate.java` (번역 창은 모든 사이트 기본)
- 테스트: `tests/web/test_misc.py`의 `test_force_zoom` — `python3 tests/run_tests.py misc` (글자 크기는 `tests/SiteTextZoomCheck.java`)

## 파일별 설명

- `SiteTextZoom.java` — 사이트별 글자 크기 (`Prefs.SITE_TEXT_ZOOM` JSON). 사이트 이름·찾기는 안드로이드 없는 static 함수(`siteKey`·`lookup`) → `tests/SiteTextZoomCheck.java`가 확인
- `ForceZoom.java` — 손가락 확대 항상 허용: pageScript로 `force_zoom.js` (켜져 있고 유튜브 아닐 때). 켜기/끄기는 메뉴 `M_ZOOM`

## 함정·설계 메모

- **유튜브 글자 잘림:** 휴대폰 글꼴 크기가 웹에 그대로 먹지 않게 `setTextZoom`(기본 100%).
- **글자 크기는 사이트별 + 모든 사이트 기본 두 가지.** `Prefs.TEXT_ZOOM`(textZoom) = 모든 사이트 기본, `Prefs.SITE_TEXT_ZOOM`(siteTextZoom) = 사이트별 JSON `{"instagram.com":120}` (한 번도 안 바꿨으면 이 값이 처음 값, 바꾼 뒤엔 저장된 그대로). 사이트 이름은 www.·m.·mobile.을 뗀 호스트, 하위 도메인은 상위 이름 값을 따름(music.youtube.com → youtube.com). 적용은 주소가 바뀔 때마다 `SiteTextZoom.apply` (`onPageStarted`·`doUpdateVisitedHistory` — 유튜브·인스타그램은 주소만 바뀜), 값이 같으면 다시 설정하지 않음. 홈 화면·번역 창(aiWeb)은 늘 '모든 사이트 기본'. 메뉴 `글자 크기` 안에 '이 사이트만'·'모든 사이트 기본' 두 칸(메뉴는 한 단계만 들어갈 수 있어서), 번호 300+i·320+i·340(지우기). JSON이 망가져도 처음 값으로.
- **손가락 확대:** `force_zoom.js`가 viewport의 user-scalable=no·maximum-scale을 풀고 감시함 (prefs `forceZoom`, 기본 켬, 유튜브 제외 — 두 번 톡 이동과 겹침).
- **force_zoom과 축소 맞춤 (#71):** 확대를 막아 둔 페이지(user-scalable=no·maximum-scale≤1)의 막기를 풀 때 minimum-scale이 없으면 initial-scale(없으면 1)로 넣음 — 안 넣으면 넓은 요소가 하나만 생겨도 화면 전체가 저절로 작아짐(흉내 테스트로 재현). 처음부터 확대를 허용하던 페이지는 그대로. 인스타그램 폴드 문제 전체는 [instagram.md](instagram.md).
