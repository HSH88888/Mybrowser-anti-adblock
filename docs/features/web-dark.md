# 🌙 웹페이지 다크 모드 (1.0.106 · 테마 연동 1.0.110 · 양방향 1.0.114)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. **켜는 방법이 두 가지**이고, 그 둘을 같이 쓰면 이중으로 어두워진다.
> 그리고 **테마 ↔ 웹 다크 연동(1.0.110·1.0.114)은 양방향**이다 — 어느 쪽을 먼저 만져도 다른 쪽이 따라온다.

## 관련 파일

- `WebDarkMode.java` — 이 기능 전체 (Feature 하나 = 파일 하나: 버튼·저장·방식 고르기·페이지 반영)
- `assets/js/web_dark.js` — CSS 필터 (화이트 테마·안드로이드 12 이하에서 쓰는 방식)
- `res/drawable/ic_dark_mode.xml` — 🌙 아이콘
- `Prefs.java` — `WEB_DARK`(boolean, 기본 `false`) + 읽기 함수 `Prefs.webDark`
- `Js.java` — `Js.WEB_DARK`(web_dark.js를 시작 때 읽어 둠)
- `BrowserBars.java` — 상단 줄에 `a.webDark.buildTopButton()`을 넣는 곳 (알약과 ⇊ 사이), `applyBarMode`에서 `a.webDark.updateButton()`
- `TopBarFit.java` — 상단 줄 폭 상수 (`WEB_DARK_DP` 36 · `AUTO_DP` 36 · `FS_DP` 36)
- `MenuDialogs.java`(+`BrowserMenu.M_WEB_DARK`) — 더보기 › 앱 설정의 `웹페이지 다크 모드` 토글 (같은 값) · **테마 카드의 `웹페이지 다크 모드 연동` 스위치**(1.0.110)
- `Prefs.THEME_LINK_WEB_DARK`(`themeLinkWebDark`) — 테마와 이어서 켜고 끌지 (기본 `false`, 1.0.110)
- `MainActivity.java` — 필드 한 줄 + `features` 한 줄 (맨 뒤)
- 테스트: `tests/WebDarkCheck.java`(방식 고르기·테마 연동 판단 — 양방향 모두, 일반 자바), `tests/TopBarFitCheck.java`(상단 줄 폭),
  `tests/web/test_misc.py`의 `test_web_dark` (페이지 안 동작), `tests/static_checks.py`의 `check_web_dark_1106`·`check_theme_link_1110`·`check_theme_link_1114`

## 무엇을 하나

보고 있는 **웹페이지만** 어둡게/밝게 바꾼다. 상단 오른쪽 `🌙`(주소 알약과 ⇊ 사이)을 누르면 켜짐/꺼짐이
바뀌고 토스트로 알린다. 켜짐 여부는 `webDark`에 저장되어 앱을 다시 열어도 그대로다.
꺼짐은 보조 회색, 켜짐은 강조색(파랑) 아이콘 — 한눈에 켜짐을 알 수 있게. **홈 화면은 자체 테마**라 넣지 않는다.

## 테마 연동 스위치 (1.0.110) → 양방향 (1.0.114) → 테마 목록 (2.0.72)

> **2.0.72:** 테마가 셋 이상(`UiTheme`)이라 "켬 = 다크 · 끔 = 화이트"로 고정하지 않는다. 어두운 바탕 테마(다크·누아르)는 웹 다크 켬과 짝. 누아르에서 🌙를 켜면 **누아르 그대로**(`themeFollow`가 false), 끄면 화이트, 화이트에서 다시 켜면 **마지막으로 고른 어두운 테마**(`Prefs.UI_THEME_NIGHT`, 기록 없으면 다크) — `UiTheme.forWebDark`, 흉내는 `UiThemeCheck`.

더보기 › 앱 설정 › `테마` 카드의 `화이트 / 다크` **아래 구분선 + `웹페이지 다크 모드 연동` 스위치**
(부제: "웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다" — 1.0.114에서 양방향을 드러나게 다듬음). 저장값은
`Prefs.THEME_LINK_WEB_DARK` = `themeLinkWebDark`, **기본 꺼짐** — 예전처럼 🌙로 따로 켜고 끈다.

### ① 테마 → 웹 다크 (1.0.110)

- **켜는 순간** 지금 앱 테마에 맞춰 웹 다크 모드를 맞춘다 — `a.webDark.followTheme(a.isNight())`
  (다크 테마 → 켬, 화이트 테마 → 끔). 저장·버튼 색·웹뷰 방식·지금 페이지까지 `apply` 한 번으로 맞춘다.
- **화이트·다크를 고를 때** 연동이 켜져 있으면 `WEB_DARK`도 함께 `false`/`true`가 된다 —
  `MenuDialogs.handle(ID_THEME_*)`가 `a.webDark.followTheme(night)`를 **`setUiTheme`보다 먼저** 부른다.
  `setUiTheme`은 `recreate()`로 화면을 다시 만들기 때문에, 저장이 먼저여야 새 화면이 그 값으로 시작한다.
  같은 테마를 골라 다시 만들지 않을 때는 `apply(night)`가 지금 페이지에 바로 반영된다.
- 판단은 `WebDarkMode.Pure.changes(linked, night, on)` 한 곳(= `linked && on != night`) — 연동이 꺼져 있으면
  아무것도 바꾸지 않는다(`tests/WebDarkCheck.java`).

### ② 웹 다크 → 테마 (1.0.114)

- **상단 🌙** 또는 **더보기 › 앱 설정 › `웹페이지 다크 모드` 줄**로 웹 다크를 켜고 끌 때(`WebDarkMode.set`),
  연동이 켜져 있으면 **앱 테마도 그 값에 맞춰** 다크/화이트로 함께 바뀐다 — `on == true` → 다크, `on == false` → 화이트.
- 지금 테마(`a.isNight()`)와 다를 때만 `a.setUiTheme(...)`를 부른다(`Pure.themeFollow`) — 이미 같은 테마면
  `recreate()`를 하지 않는다. `setUiTheme`은 다시 만들기 전에 `Prefs.RELOAD_URL`에 `a.currentUrl`을 저장하므로
  **보던 페이지가 그대로 유지된 채** 앱 테마와 웹 다크가 동시에 바뀐다.
- 테마까지 바뀌는 경우에는 `set`의 "웹페이지 다크 모드 켜짐/꺼짐" 토스트를 생략한다 — `setUiTheme`이
  "… 테마로 바꿨어요"를 띄우므로 두 개가 줄줄이 뜨지 않게 한다.
- 더보기 카드에서 이 줄을 누르면 `willChangeTheme(on)`을 먼저 물어 카드를 닫고(`menu.hide()`) 바꾼다 —
  다시 만든 화면 위에 카드가 남지 않게.
- `followTheme`(① 방향)은 `apply(night)`만 부른다 — 앱 테마는 부른 쪽(`setUiTheme`)이 바꾸므로 여기서 다시
  부르면 `recreate`가 두 번 걸린다.

### 공통

- **연동이 꺼져 있으면 🌙·앱 설정의 수동 전환은 웹 다크만 바꾼다** (앱 테마 그대로) — 예전 동작 그대로.
- 연동 중에는 앱 설정의 `웹페이지 다크 모드` 줄 요약에 `· 테마 연동`이 붙어 지금 연동 중인지 보인다.
- 연동이 보는 것은 **테마 카드에서 고른 테마**뿐이다. 휴대폰 설정을 따라가는 중(`UI_FOLLOW`, 테마를 고른 적 없음)에
  시스템 다크/라이트가 바뀌는 것은 "테마를 고른 것"이 아니므로 웹 다크 모드를 건드리지 않는다 (그때는 🌙로 직접).

## 켜는 방법 두 가지 (같이 쓰면 안 됨)

| 상황 | 방식 | 사진·영상 |
|---|---|---|
| 앱 테마 **다크** · 안드로이드 13(API 33)+ | 웹뷰 **알고리즘 다크** — `WebSettings.setAlgorithmicDarkeningAllowed(true)` | 그대로 (Chromium이 흰 바탕·어두운 글자만 어둡게) |
| 앱 테마 **화이트** 이거나 API < 33 | **CSS 필터** — `web_dark.js`가 `html{filter:invert(0.92) hue-rotate(180deg)}` + `img·video·picture·canvas·svg`는 `invert(1)`로 되돌림 | 되돌려서 원래 색 |

판단은 `WebDarkMode.Pure` 한 곳에서만 (`nativeDark`·`cssFilter`·`cssForPage`) — `tests/WebDarkCheck.java`가 확인한다.
- `nativeDark(on, night, newWebView)` = `on && night && API 33+`
- `cssFilter` = `on && !nativeDark(...)` → **두 방식이 절대 겹치지 않는다** (겹치면 이중으로 어두워짐)
- `cssForPage` = `cssFilter && 홈 아님`

## 함정·설계 메모

- **알고리즘 다크는 테마가 다크일 때만 동작한다** (`isLightTheme`). 앱이 화이트 테마면 `setAlgorithmicDarkeningAllowed(true)`를
  켜도 아무 일이 없으므로, 그때는 CSS 필터가 맡는다. 그래서 화이트 테마에서 🌙을 켜면 사진이 살짝 어긋나 보일 수 있다
  (되돌리는 규칙이 `img`·`video`·`picture`·`canvas`·`svg` + 인라인 `background-image`까지라, CSS로 그린 사진·복잡한 그라데이션은 어긋날 수 있음).
- **테마를 바꾸면 방식도 바뀐다** — `onThemeChanged`에서 `applySettings()`(웹뷰 설정) + `applyPage()`(지금 페이지)를 다시 부른다.
  `applyTheme`은 `bars.applyBarMode()`를 거쳐 `updateButton()`도 부르므로 버튼 색도 함께 맞는다.
- **페이지를 다시 읽지 않는다.** 끄면 `web_dark.js`가 넣었던 `<style id="myb-web-dark-style">`만 지워 바로 풀린다.
  켤 때 그 페이지에 스크립트가 아직 없으면(주소창으로 막 들어온 페이지 등) `Js.WEB_DARK + "__mybWebDark(true);"`를 그대로 보내 넣는다 (두 번 넣어도 하나만 돎).
- **새 페이지는 `pageScript`가 넣는다** — 켜져 있을 때만 스크립트를 보내고(꺼져 있으면 빈 문자열), 홈에는 넣지 않는다.
  `onPageFinished`에서 넣으므로 **CSS 방식은 페이지가 뜬 뒤 아주 잠깐 흰 화면이 보일 수 있다** (알고리즘 다크 방식은 없다).
- **`html`에 필터를 걸면 그 안의 `position: fixed`가 그 요소 기준이 된다** — CSS 방식의 알려진 한계(사이트마다 고정 머리글이 살짝 움직일 수 있음).
  그래서 안드로이드 13+·다크 테마에서는 CSS 대신 알고리즘 다크를 쓴다.
- **버튼 자리**: `[주소창 알약] [🌙] [⇊] [⛶]` — 폴드8 전면 커버(약 344dp)에도 셋이 다 들어가도록 1.0.106에서
  🌙·⇊·⛶를 모두 36dp로 맞췄다(`TopBarFit`, 쇼츠 칩까지 있어도 344dp에 들어감 — `tests/TopBarFitCheck`).
  홈·주소창을 누른 동안은 숨김(⇊·⛶와 같은 규칙).
- **두 입구가 같은 값**: 상단 🌙 버튼과 더보기 › 앱 설정 토글은 둘 다 `WebDarkMode.set(...)`을 쓴다 (따로 저장하지 않음).
- **양방향 연동에서 조심할 것 (1.0.114):** `set`은 `apply`(저장·반영) + `followAppTheme`(앱 테마)로 나뉘고,
  `followTheme`(테마 → 웹 다크)은 `apply`만 쓴다. 두 방향이 서로를 다시 부르면 `recreate`가 두 번 걸리거나
  방금 고른 테마가 되돌아가므로, **앱 테마를 바꾸는 곳은 `set`(수동 전환) 한 곳뿐**이다.
