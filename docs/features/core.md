# 앱 뼈대·공통 (MainActivity·Feature·Bridge·Prefs·Js·테스트)

> CLAUDE.md에서 옮겨 온 원래 설명. 기능별 문서에 속하지 않는 공통 파일들.

## 관련 파일

- `MainActivity.java`, `BrowserBars.java`, `BrowserWebView.java`, `ThemeHelper.java`, `PlaybackHelper.java`, `Feature.java`, `Bridge.java`, `Prefs.java`, `Js.java`, `ReadAloud.java`, `VoiceCommand.java`, `AdBlock.java`
- `HomeUrl.java`(홈 판별 한 곳) · `BackOrder.java`(뒤로 가기 단계) — 1.0.130 코드 감사 정리, 안드로이드 없이 도는 순수 클래스
- `app/src/main/assets/js/*.js`, `app/src/main/assets/home.html`
- `app/build.gradle`, `app/proguard-rules.pro`(1.0.120 R8 — 1.0.121에서 off), `app/src/main/res/drawable/ic_launcher_bg.xml`·`ic_launcher_fg.xml`(1.0.121 벡터 아이콘), `tools/make_app_icon.py`(예전 PNG/WebP 아이콘 도구 — 1.0.121부터 쓰지 않음)
- `tests/run_tests.py`(진입점: 묶음 지정·`--changed`·`--list`·`-j`), `tests/static_checks.py`, `tests/web/common.py`, `tests/web/test_<묶음>.py`, `tools/check_compile.sh`, `tests/*Check.java`

## 파일별 설명

- `app/src/main/java/com/hsh/mybrowser/MainActivity.java` — 앱 뼈대: 생명주기, 기능 목록 `features`(순서 = 알림 순서)에 알림, 공통 UI 부품(barItem·iconButton·색 토큰), 바로가기 추가, 백그라운드 재생 정적 입구
- `BrowserBars.java` — 화면 막대: 상단 주소 알약 세 모양(`applyBarMode`)·하단 7칸 만들기(build), 주소 이동(go·goAi·goHome·searchUrl), 방패 배지·키보드 숨기기. 기능이 아니다(features 목록에 넣지 않음)
- `BrowserWebView.java` — 웹 화면: WebView 설정(setup)·Client/Chrome·페이지 알림(onPageStarted·onPageFinished·doUpdateVisitedHistory), 길게 누르기·글자 선택 메뉴, BgWebView. 기능이 아니다
- `ThemeHelper.java` — 테마(`UiTheme` 목록 — 화이트·다크·누아르, 누아르면 가죽결 바) 칠하기(`applyTheme`)와 시스템 바: edge-to-edge inset·layoutForInsets·**시스템 바 단일 관문 `syncSystemBars()`**(1.0.129 — `setLightNavBar`는 그 껍데기). 기능이 아니다
- `PlaybackHelper.java` — 백그라운드 재생 알림: PlaybackService update·send·stop, 알림 권한·알림 꺼짐 안내, 알림창 명령(control). 기능이 아니다
- `Feature.java` — 기능 도우미가 받는 알림(전부 default 빈 구현 — 필요한 것만 구현). 아래 체크리스트 1번. **1.0.130: `backStage()`** — 뒤로 가기를 어느 단계에서 물을지(기본 `BackOrder.PANEL` = 열린 창·목록, 화면 모드만 `SCREEN`)
- `Bridge.java` — **웹페이지 → 앱 연결** (`window.MyBrowser.함수()`). assets/js와 home.html이 부르는 함수 전부. 설정을 바꾸는 함수는 **홈 화면에서만** 동작(`isHome`) — 1.0.130부터 예외 없음(유튜브 칩 줄의 `setPlaySpeed`를 없앴다). `isHome`은 `HomeUrl.isHome`(정확한 홈 주소)
- `Prefs.java` — **저장되는 설정 이름·기본값 전부.** 여러 파일에서 읽는 설정은 읽기 함수(`Prefs.textZoom(prefs)` 등)로 — 기본값이 파일마다 달라지지 않게
- `ReadAloud.java` — 읽어주기 (TTS: 속도·목소리·선택 글) — 1.0.88부터 하단 칸 없이 더보기 › 읽어주기로 연다
- `VoiceCommand.java` — 하단 🎤 말로 이동·명령 (음성 인식 → 사전·다음 검색 → "~로 이동하시겠습니까?") → [voice-command](voice-command.md)
- `AdBlock.java` — 광고 차단 목록(`assets/adblock.txt`)과 막은 개수
- `TapHighlight.java` — **사진 글 터치 번쩍임 제거** (2.0.25) — `Js.TAP_HIGHLIGHT`(`assets/js/tap_highlight.js`)를 홈이 아닌 페이지마다 넣는다. `img`·`picture`·`video`·`canvas`와 **이미지 링크**(`a img`, `a:has(img)`)에만 `-webkit-tap-highlight-color: transparent` — 전체 요소(`*`)가 아니라서 일반 글 링크의 눌림 표시는 그대로다. `a:has(…)`를 지원하지 않는 웹뷰에서도 첫 규칙이 살아 있게 **규칙을 둘로 나눠** 넣는다
- `Js.java` — `assets/js/*.js`를 앱 시작 때 읽어 둠 (`Js.ASPECT` 등). 새 JS 파일은 여기에 꼭 등록 (테스트가 확인함)
- `app/src/main/assets/js/*.js` — **웹페이지에 넣는 스크립트 전부** (자바 안에 긴 JS 문자열을 쓰지 말 것). 파일 맨 위 주석에 용도. `media_control.js` = 알림창 재생/일시정지, `has_video.js` = 화면에 영상이 있는지(true/false를 돌려주는 식)
- `app/src/main/assets/home.html` — 홈 화면 1.0.80 초슬림 (바로가기/폴더 타일 + 광고 차단 한 줄. 시계·검색 카드 없음 — 검색은 앱 주소창). 다크는 `prefers-color-scheme` + 앱이 고른 테마(`Bridge.getDark()` → `data-theme`) 둘 다 대응

## 웹 화면 엔진이 죽어도 앱은 살린다 (2.0.44)

웹뷰는 페이지를 그리는 엔진(렌더러)을 따로 돌린다. 메모리가 모자라 안드로이드가 엔진을 끄거나 엔진이 스스로 죽으면
`WebViewClient.onRenderProcessGone`이 오는데, 받지 않으면(기본 false) **앱 전체가 강제 종료**된다.
`RenderRecovery.onGone`이 true를 돌려 앱을 살리고, 테마 바꿀 때와 같은 길(`RELOAD_URL` + `recreate()`)로 화면을 다시 만든다.

- **두 곳 모두 받는다** — 본 화면(`BrowserWebView.Client`)과 번역 창(`Translate`의 `aiWeb`)은 같은 엔진이라 어느 쪽이 먼저 받든
  앱이 꺼진다. 처리는 `a.renderGone`으로 **한 번만**.
- **죽은 웹뷰는 다시 쓸 수 없다** — 화면에서 떼고(destroy는 `onDestroy`), `onSaveInstanceState`는 `renderGone`이면 `saveState`를
  건너뛴다(복원이 그 페이지를 또 열면 아래 판단을 건너뛴다).
- **연달아 죽으면 홈** — 20초 안에 또 죽으면(`Prefs.RENDER_GONE_AT`, `Pure.repeated`) 그 페이지 대신 홈. http(s)가 아닌 주소도 홈.
  홈은 `RELOAD_URL`에 홈 주소를 넣어 연다 — 비워 두면 처음 실행할 때 받은 링크(intent)를 또 열 수 있다.
- 판단은 `RenderRecovery.Pure` (`tests/RenderRecoveryCheck.java`). 기능(Feature)이 아님 — MainActivity 필드 없음.

## 앱이 꺼진 이유 기록 (2.0.47)

`CrashLog.install(this)`(`MainActivity.onCreate` 맨 앞)이 프로세스에 **한 번만** 기본 오류 처리기를 건다 — 잡히지 않은 오류로
앱이 꺼지면 시각·버전·스레드·오류 줄(최대 6000자)을 `Prefs.LAST_CRASH`에 **`commit`**(곧 프로세스가 끝남)으로 남기고 원래 처리기로 넘긴다.
다음 실행 `onResume`에 "지난번에 앱이 꺼졌어요" 카드 — 요약(원인 + `com.hsh.mybrowser` 첫 위치) · [복사](클립보드) — 를 한 번 띄우고 지운다.

- R8이 이름을 바꾸면 기록을 못 읽는다 → `proguard-rules.pro`에 `-keepattributes SourceFile,LineNumberTable` · `-keepnames class com.hsh.mybrowser.** { *; }`(축소는 그대로).
- 웹 화면 엔진이 죽는 것은 오류가 아니라 `RenderRecovery`가 받으므로 여기 남지 않는다.
- 판단은 `CrashLog.Pure.format`·`summary` (`tests/CrashLogCheck.java`).

## 다운로드는 확인 카드부터 (2.0.44)

영상이 아닌 파일은 묻지 않고 바로 받던 것을 `LinkRouter.askDownload` 둥근 카드(`SheetUi.cardDialog`)로 — 파일 이름·크기·보낸 곳,
**APK(`.apk`·`.apks`·`.xapk`·APK MIME)면 경고 한 줄**. [받기]만 `download()`, [취소]·바깥 터치·뒤로 가기는 받지 않음.
카드는 한 번에 하나(`dlAsk`, 떠 있으면 새 요청은 토스트만). 영상 파일은 예전 `여기서 보기 / 다운로드` 창 그대로.
판단은 `LinkRouter.Pure.isApk`·`sizeText`·`dlMessage` (`tests/LinkRouterCheck.java`).

## 페이지의 alert·confirm은 우리 둥근 카드로 (2.0.25)

`BrowserWebView.Chrome.onJsAlert`·`onJsConfirm`이 `jsDialog(...)`로 넘겨 시스템 `AlertDialog` 대신
**`SheetUi.cardDialog` 둥근 카드**로 띄운다 — 제목 = 사이트 주소, 긴 글은 카드 안에서 스크롤(`SheetUi.capCard`),
폭은 `SheetUi.cardWidth`(화면폭−32dp)라 폴드8 전면 344dp에서도 `확인` 버튼이 잘리지 않는다(엠엘비파크 등).

- **답은 반드시 한 번** — 버튼·바깥 터치·뒤로 가기 어느 쪽으로 닫혀도 `answerJs`가 `result.confirm()`/`result.cancel()`을
  **한 번만** 부른다(두 번 답하면 `IllegalStateException`으로 페이지가 멈춘다). 닫기만 하면 `cancel`(confirm은 false).
- 카드가 뜨는 동안에도 웹페이지는 그대로 서 있고, 닫히면 바로 이어진다.

## 화면 구성 (2026-11-21 개편 — 사용자 요청)

- **상단 막대 — 세 모양 (`BrowserBars.applyBarMode`):**
  - **홈 · 누르지 않음 = 미니 알약:** 왼쪽 `🔍` 돋보기 + `검색 또는 주소 입력` 알약 하나, 바깥 오른쪽에 `⛶` 하나. 방패·☆·⟳·⇊·→ 는 숨김.
  - **웹페이지 · 누르지 않음 = 지금까지 모양:** `[방패 · 주소 · ☆ · ⟳ · →]` 알약 + 바깥에 `⇊`(자동 스크롤) → `⛶`.
  - **주소창을 누름(홈·웹 모두) = 확장:** 주변 버튼(방패·☆·⟳·⇊·⛶·쇼츠 칩)을 접고 알약이 상단 전체 폭으로 퍼짐 + 강조색 테두리 + 입력칸 오른쪽에 `✦ AI` 칩과 파란 `→`. AI 칩 = `goAi(입력한 말)`(빈 채면 AI 검색 첫 화면), `→`·엔터 = `go()`. 포커스를 않거나 이동하면 `updateUrlBar`·포커스 리스너가 `applyBarMode()`로 돌림.
  - **주변 버튼의 보임/숨김은 각자 도우미가 정한다:** `AutoScroll.updateButton`(⇊ — 홈·포커스 때 숨김) · `ShortcutFolderSheet.refreshStar`(☆ — 홈·포커스 때 숨김) · `VideoControls.updateFab`(⛶ — 포커스 때만 숨김, 홈에서도 보임) · `YouTubeTools.updateShortsButtons`(쇼츠 칩). `applyBarMode`가 그들을 다시 부르는 쪽이고, 도우미가 `applyBarMode`를 부르지는 않는다.
- **하단 막대 8칸(균등, 2.0.30 — 사용자 지시 순서):** 뒤로 · 앞으로 · **이중 자막** · 홈 · 마이크(🎤) · AI(✦) · 번역(文) · 더보기(⋮).
  (1.0.88에서 8칸→7칸이었다가, 2.0.30에서 '이중 자막' 칸이 들어와 다시 8칸.)
  - **뒤로·앞으로·홈·마이크는 글자 없이 아이콘만** (`labelShown=false` → 라벨 TextView를 아예 만들지 않아 폭을 남긴다) — "뒤로 앞으로에 글자를 지우고 … 홈 버튼이랑 마이크는 그냥 아이콘만".
  - **이중 자막** = `a.extensions.buildBottomItem()` — 왼쪽 `ic_subtitles`(자막 CC) 아이콘 + 오른쪽 **두 줄** `이중` / `자막`. 누르면 `ExtensionHub.setOn(EXT_YT_LR, !isOn)`으로 켜고 끄며, 켜짐은 다른 토글 칸과 같게 강조색 + 옅은 알약 바탕. 저장값은 `ext_on_yt_lr` 하나(확장 기능 창 스위치와 공유, 기본 꺼짐). 페이지 이동·복귀·테마에서 `refreshBarItem()`이 저장값을 다시 읽는다. 두 줄이라 라벨 폭이 두 글자뿐이라 좁은 화면에서도 칸이 남는다(`TopBarFit.labelDp`가 가장 긴 줄로 잰다). → [youtube](youtube.md)
  - `마이크` = `a.voiceCmd.buildBottomItem()` (말로 이동·명령 → [voice-command](voice-command.md)), `AI` = `a.aiAsk.buildBottomItem()`, `번역` = `a.translator.buildBottomItem()` — 각자 아래 바 칸을 만들어 켜짐(강조색)을 `refresh`에서 바꿈.
  - `더보기`는 `a.menu.showMenu(v)` — 아래 시트가 아니라 **우측 하단 팝업 카드** ([menu](menu.md)).
  - **읽어주기(🔊)와 예전 '도구' 칸은 하단에서 빠졌다** — 기능은 그대로 더보기 카드 안으로 옮겼고, 1.0.101부터는 첫 화면의 `도구` 한 줄 안에 읽어주기·번역·AI 질문·자동 스크롤·데스크톱 사이트·글자 크기·도구 설정이 모두 모여 있다 ([menu](menu.md)). `reader.buildBottomItem()`·옛 `tools.buildButton()`을 다시 넣지 말 것 (`static_checks.py`의 '하단 7칸' 검사) — 그 두 함수는 1.0.97에서 아예 지웠다.
  - 칸 만들기는 `a.bars.barItem(...)` → `BarItem`(view·icon·label, `setTint(on, accent, normal)`). 본체는 `BrowserBars.cell(...)` 하나이고, 글자 없는 칸은 `barItem(..., labelShown=false, ...)`, 두 줄 라벨은 `twoLineItem(...)`(2.0.30). `bottomItem(...)`은 그 겉포장. 새 도구 칸도 이걸 쓸 것 (직접 칸을 만들면 알약 표시가 빠진다).
  - **폭 판단은 칸마다** — `applyNavLayout`이 라벨을 가진 칸마다 `TopBarFit.navLabelFits(화면 폭, 그 라벨)`으로 접을지 정한다('이중/자막'은 두 글자, '더보기'는 세 글자).
  - **켜짐 표시는 알약 바탕 + 강조색 (1.0.83):** `BarItem.setTint(on, …)`가 켜지면 `BrowserBars.barPill(accent)` — 옅은 강조색(`accent_soft`) 둥근 알약 + 1dp 강조색 테두리를 아이콘·이름 뒤에 깔고, 아이콘·이름을 강조색으로 바꾼다 (누르는 물결은 `RippleDrawable`로 유지). 예전에는 아이콘 색만 바뀌어 사용자가 "AI·번역을 눌러도 눌린 건지 모르겠다"고 했다. 새 도구 칸도 `a.bars.barItem(...)`을 쓸 것 (1.0.88부터 하단 칸은 마이크·AI·번역뿐 — 직접 칸을 만들면 알약 표시가 빠진다).

## 테마 — 목록 `UiTheme` (화이트 · 다크 · 누아르, 2.0.72)

- **2.0.72부터 테마는 `UiTheme` 표 한 곳**(이름 `NAMES` · 홈 이름표 `KEYS` · 어두운 바탕 `NIGHT`). 저장 번호(0 화이트·1 다크·2 누아르)는 폰에 저장되는 값이라 **순서를 바꾸지 말 것**, 새 테마는 세 배열 끝에 한 칸씩. 모르는 값(예전·다음 APK)은 꺼지지 않고 휴대폰 설정/화이트로(`valid`·`name`·`pick`).
- **지금 테마 = 화면을 만들 때 읽은 값** (`MainActivity.themeBuilt` → `uiTheme()`). `isNight()`만 보면 누아르가 다크로 읽힌다. 장식 여부는 `a.noir()`.
- **누아르 = 다크 + 장식:** `attachBaseContext`가 시스템에는 다크로 알려 values-night 자원·웹 `prefers-color-scheme`·웹 다크 연동이 다크와 똑같이 돈다. 색은 `color()` 한 곳이 `UiTheme.NOIR_COLORS`(흑백, 이름 = colors.xml)로 바꾼다 — 그래서 색은 꼭 `a.color(R.color.*)`/`accent()`로만. 장식: `Leather`(코드로 그린 가죽결, 96dp 조각 한 장을 반복) — `ThemeHelper.applyTheme`(상단·하단 바·창 바탕), `SheetUi.card`·`BrowserMenu.cardBackground`(가죽결 + 은색 테두리, 모서리 2dp), `MenuGrid.Tile.paintNoir`(각진 테두리 · 켜짐 = 은백색 면 + 검은 글자). 홈은 `Bridge.getUiTheme()` → `data-theme="noir"`(가죽결 줄무늬 + 바로가기 칸 바깥 은색 고리 `box-shadow` — 파비콘 그림·모양은 그대로). 자간·크기·버튼 순서는 그대로(글자 잘림 방지).
- **앱 아이콘·사이트 아이콘은 테마로 바꾸지 않는다** (사용자 지시 2.0.72).
- **스티치(바느질 선, 2.0.73):** `Leather.Stitch` — 누아르 + `Prefs.NOIR_STITCH`(기본 켬)일 때만 `withStitch`가 바탕 위에 얹는다. 넣는 곳: 카드(`card` 은테 안쪽 6dp · 더보기 카드 4dp — 바둑판 칸이 가장자리 8dp라), 주소창 알약(`applyBarMode`, 누르는 중에는 빼고 강조 테두리만), 상단 바 아래 끝·하단 바 위 끝(가로 한 줄). 바둑판 칸·홈 바로가기·영상 조절 창에는 넣지 않는다. 스위치는 테마 카드 맨 아래 — 누르면 `applyTheme()`으로 바·주소창 즉시, 카드는 다음에 열 때부터.

### 예전 기록 — 화이트 · 다크 두 가지 (1.0.83)

- **색 6가지(블루·그린·퍼플·오렌지·핑크·차콜)를 없앴다** (사용자 요청: "테마가 너무 많으면 부담"). 테마마다 대비가 달라져 '차콜'에서 켜짐 표시가 안 보이는 버그가 있었다. `THEME_COLORS`·`THEME_NAMES`·옛 `Prefs.THEME`(int)은 **다시 넣지 말 것** — 폰에 남은 `theme` 값은 읽지 않는다.
- **고르기:** 더보기 › 앱 설정 › 테마 (`MenuDialogs.showThemeChoices` — 둥근 카드, 1.0.101 — 1.0.97 전 이름 `BrowserMenu.showThemeChoices`, 번호 `ID_THEME_LIGHT`=200·`ID_THEME_DARK`=201) → `Prefs.UI_THEME`(0 화이트 · 1 다크). 고른 적이 없으면(`UI_FOLLOW`=-1) 휴대폰 다크 모드를 따른다 — 기존 사용자가 깨지지 않게.
- **적용 방법:** `MainActivity.attachBaseContext`에서 `Configuration.uiMode`만 바꾼 설정으로 감싼 바탕 Context(`base.createConfigurationContext(c)`)를 붙이고, `values` / `values-night` 자원을 고른다 → WebView의 `prefers-color-scheme`과 홈(HTML)도 같이 바뀐다. 테마를 바꾸면 `setUiTheme`이 `recreate()`로 화면을 다시 만들고, 보던 페이지는 `Prefs.RELOAD_URL`로 이어 연다(웹 상태 복원이 되면 그대로). 런타임에 색만 갈아끼우는 방식이 아니다 — `values-night`를 읽으려면 화면을 다시 만들어야 한다.
- **강조색은 하나:** `accent()` = 화이트 `#1667D9`(흰 바탕 5.3:1 · 옅은 알약 위 4.6:1) / 다크 `#8AB4F8`(어두운 바탕 9:1). 강조색을 바탕으로 칠한 곳의 글자·아이콘은 `onAccent()`, 켜짐 칩·알약 바탕은 `accentSoft()`. **`themeColor()`는 없어졌다 — 새 코드는 `accent()`를 쓸 것.**
- **AI 질문 모드 색은 따로:** `aiAccent()`/`aiSoft()`/`aiOnAccent()` (화이트 `#6A3DE8` / 다크 `#C6B4FF`). 번역(파랑)과 한눈에 구분되게 쓰는 색 — AI 버튼 알약·아래 창 손잡이 줄·보내기 버튼·페이지 문장 색에 쓴다.
- **색을 직접 쓰지 말 것:** 화면 코드는 `a.color(R.color.*)` 또는 위 함수만. `0xFF222222` 같은 값을 쓰면 다크 테마의 대화상자에서 글자가 사라진다(1.0.83에서 전부 걷어냄 — 예외는 영상 위 검은 제어창뿐).
- **시스템 다크/라이트가 바뀔 때:** manifest에 `uiMode`가 configChanges로 있어 `onConfigurationChanged` → `applyTheme()` → 기능들 `onThemeChanged()`로 다시 칠한다. 강제 테마(화이트/다크)를 골랐으면 override가 유지되어 시스템 변경을 무시한다.

## 홈 화면 (home.html) 함정

- **1.0.80 초슬림 홈 (사용자 시안 승인):** 시계·날짜·인사말(`.top`)과 가운데 검색 카드(`.search`)를 **완전히 없앴다.** 맨 위부터 `바로가기 · 편집` 머리 + 타일 그리드, 아래에 `지금까지 광고 N개를 막았어요 >` 한 줄. 검색은 위 앱 주소창 하나로 (홈에서는 미니 알약 → 누르면 확장). 그래서 `body`의 첫 요소가 `.section`이어야 한다(정적 검사 `check_home`이 확인). 홈의 검색 입력창·AI 버튼을 다시 넣지 말 것.
- **바로가기 칸은 어느 폭에서나 6열 (1.0.82 사용자 요청):** 전면 커버(≈560px)·펼친 세로(≈830px)·펼친 가로(≈1070px) 모두 `repeat(6, minmax(0, 1fr))` — 폭마다 열 수가 바뀌면 헷갈린다는 피드백. 4열/5열 분기를 다시 넣지 말 것(`check_home`이 확인). 좁은 폭(`max-width: 639px`)에서만 6칸이 안 겹치게 좌우 패딩 12px·gap 14px 5px·아이콘 46px·이름 11px로 줄인다(넓은 화면은 아이콘 54px 그대로, 내용 폭 780px로 묶어 가운데로). 미디어 쿼리는 반드시 `<style>` 맨 뒤에 둘 것 — `.name`·`.stats`가 뒤에 있어서 앞에 두면 덮어써진다.
- **화면 높이가 바뀔 때(폴드 펴기·접기, 상태바 인셋):** 예전엔 이것 때문에 날짜·시계가 웹뷰 위로 잘렸다(1.0.77 신고). 시계는 없어졌지만 같은 이유로 스크롤이 남지 않게 그대로 유지: `html { overflow-anchor: none }` + `topAlign()`(`load`·`pageshow`·`resize`·`orientationchange`에서 `window.scrollTo(0,0)`, `history.scrollRestoration='manual'`) + 앱 쪽 `BrowserBars.scrollHomeToTop()`(홈 `onPageFinished`·`onConfigurationChanged`).
- **추가 창이 키보드에 잘리지 않게 (1.0.82, 폴드8 신고):** `.modal`을 `align-items: flex-end`로 아래에 붙여 두면, `+ 추가`를 눌러 키보드가 올라와 웹뷰가 줄었을 때 창이 뷰포트보다 높아져 **맨 위 제목·이름 칸이 주소창 뒤로 넘어가 안 보인다.** 지금은 `.modal { overflow-y: auto }` + `.sheet { margin-top: auto }` — 짧으면 아래에 붙고, 넘치면 맨 위부터 보이며 스크롤된다. `align-items: flex-end`로 되돌리지 말 것 (정적 검사 `check_home`이 확인).
- **🎤 말로 추가는 홈 타일로 (1.0.82):** 추가 창 안에 또 버튼을 두지 않고 홈 그리드 `+ 추가` 바로 옆에 같은 점선 규격 타일(`.add .voice`)을 둔다 — 누르면 창 없이 곧바로 `B.voiceShortcut()`. 편집(`body.edit`) 중에는 `visibility: hidden`으로 감추되 자리는 남겨 레이아웃이 흐트러지지 않게.
- `tests/run_tests.py` — assets/js 자동 테스트 (가짜 유튜브·네이버 페이지로 확인)
  - (테스트 나누기 뒤) 진입점만 남고, 정적 검사는 `tests/static_checks.py`, 웹 테스트는 `tests/web/test_<묶음>.py`(묶음: youtube·video·instagram·translate·auto_scroll·video_fx·misc). 브라우저 한 번만 띄우고 테스트마다 창을 따로 열어 동시에(`-j 8`) 돌림 — 출력은 테스트마다 모았다 한 번에. `--changed`는 바뀐 파일 → 묶음 표(`run_tests.py`의 `JAVA_GROUPS`·`STATIC_ONLY_*`, JS는 묶음 소스의 `js("…")`에서 저절로), 표에 없는 파일이면 전부.
- `tools/check_compile.sh` — SDK 없이 자바 컴파일만 빠르게 확인 + `tests/*Check.java`(안드로이드 없이 도는 자바 로직 확인) 실행

도우미 클래스는 `final MainActivity a`를 들고 있고, 서로는 `a.video`, `a.yt`, `a.reader`, `a.links`, `a.adblock`, `a.menu`, `a.translator`, `a.siteZoom`, `a.imageSearch`, `a.mic`, `a.autoScroll`, `a.videoFx`, `a.speed`, `a.ytResume`, `a.igNext`, `a.forceZoom`, `a.tools`, `a.voice`, `a.voiceCmd`, `a.shortcuts`으로 부름 (화면 만들기·메뉴 같은 직접 일). 생명주기·페이지 알림은 직접 부르지 말고 `Feature`로.

## 빌드·용량 (1.0.121)

> **이 저장소(antigravity, 2.0.N-ag)는 다르다:** `minifyEnabled true`·`shrinkResources true` + assets 압축(`minifyWebAssets`) + `-keepnames com.hsh.mybrowser.**`(CrashLog용). 아래는 본家 1.0.121 기록 — 기준은 늘 `app/build.gradle`.

- `app/build.gradle` — `release` 에 **`minifyEnabled false`·`shrinkResources false`** (1.0.121에서 R8 을 다시 껐다 — 1.0.120의 축소를 취소). `proguardFiles` 도 걸지 않는다.
- `app/proguard-rules.pro` — **지금은 쓰지 않지만 지우지 않는다**(다시 R8 을 켜는 날 그대로 쓰는 규칙). 지켜야 하는 것 셋. ① `-keepattributes *Annotation*`: `@JavascriptInterface` 애노테이션이 dex 에 남아야 WebView 가 그 메서드를 JS 에 노출한다. ② `-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }`: 애노테이션 붙은 메서드는 이름을 바꾸지 않는다. ③ `-keep class com.hsh.mybrowser.Bridge { *; }`: 홈·`assets/js` 가 `window.MyBrowser.함수()` 로 부르는 **19개 메서드 이름**. R8 이 이름을 바꾸면 **오류 없이 기능만 조용히 죽는다**(홈 바로가기·폴더·번역·AI·재생 속도). manifest 진입점(`MainActivity`·`ShareProvider`·`PlaybackService`)은 AGP 가 자동으로 keep 하고 규칙에도 한 번 더 적어 두었다.
- 아이콘은 **벡터 XML 2장**(1.0.121) — `res/drawable/ic_launcher_bg.xml`(753바이트, 세로 그라데이션 매트 세라믹 면 path 1개)과 `res/drawable/ic_launcher_fg.xml`(4,851바이트, 지구본·링·메리디안·광택·삼각형·그림자 path 11개 + `aapt:attr` 인라인 그라데이션 5개). `mipmap-anydpi-v26/ic_launcher.xml` 이 둘을 가리키고 minSdk 26 이라 레거시 `mipmap-*` 폴백은 없다 — `drawable-*`/`mipmap-*` 그림 15장은 지웠다. APK 안 아이콘은 8,932바이트(압축 3,576). 1.0.118~1.0.120 의 PNG·WebP 아이콘은 `tools/make_app_icon.py` 로 다시 만들 수 있지만, 지금 돌리면 벡터를 가리는 같은 이름의 WebP 가 생기므로 쓰지 않는다.
- 회귀 방지: `static_checks.check_vector_icons_1121`(그림 파일 0장·벡터 구조·aapt2 실제 컴파일·minSdk 26·R8 off·문서), `check_webp_and_r8_1120`(VERSIONS 1.0.120 기록 + R8 keep 규칙 3종·Bridge 19개 보존).
- 효과(APK #120 → #121): 482,326 → 약 283,200 → **287,818바이트** — `classes.dex` 179,338→121,305→**179,332**(R8 off), 아이콘은 PNG 197,986 → WebP 54,568 → **벡터 8,932바이트(압축 3,576)**, `assets/`(html·js 29개)는 1.0.119 이후 바이트 단위로 그대로.

## 기능 연결 (Feature) — 예전 체크리스트 원문

1. 기능 하나 = 파일 하나: 새 도우미 클래스(`final MainActivity a`)가 **`implements Feature`** 하고, MainActivity 맨 위에 필드 한 줄 + **`features` 목록에 한 줄**. 버튼·창도 그 파일 안에서 만들고(`buildXxx`) MainActivity는 붙이기만.
   - 알림(필요한 것만 `@Override public`): `onUrlChanged(url)`(onPageStarted·doUpdateVisitedHistory 둘 다) · `onPageStarted(url)` · `onPageFinished(url)` · `pageScript(url)`(새 페이지마다 넣을 JS, 없으면 "") · `onResume()` · `onPause()` · `onDestroy()` · `onThemeChanged()` · `onScreenChanged()`(폴드·회전) · `onMediaState(playing)` · `onVideoUiChanged()`(⛶·진짜 전체화면·영상 확대 상태 바뀜 — VideoControls는 `a.onVideoUiChanged()`만 부름) · `boolean onBack()`(true = 처리함).
   - **목록 순서 = 알림 순서.** pageScript 이어 붙이는 순서와 onBack 우선순위가 여기서 정해짐 — `features` 주석의 순서를 깨지 말 것.
   - MainActivity의 알림 지점(onResume·onPause·injectScripts·handleBack, BrowserWebView의 onPageStarted 등)에 도우미를 직접 끼워 넣지 말 것 — `run_tests.py`의 '기능 연결' 검사가 잡음 (여러 창이 같은 줄을 고치다 충돌했던 #54).
2. 페이지 안에서 하는 일은 `assets/js/새파일.js` + `Js.java` 등록 + `tests/run_tests.py`에 흉내 페이지 테스트.
3. 페이지가 앱을 불러야 하면 `Bridge.java`에 함수 추가 (화면 일은 `a.runOnUiThread`).
4. 저장할 설정은 `Prefs.java`에 이름 추가 (이미 있는 이름은 바꾸지 말 것 — 사용자 설정이 사라짐).
5. 더보기 항목은 `MenuDialogs.handle(int)`(번호 표는 `BrowserMenu`) — 카드 안 목록에 줄을 더할 때는 `MenuDialogs.pageBody`, 뒤로 가기로 닫혀야 하면 `Feature.onBack`.
6. 폴드 펴기·접기/회전에 반응해야 하면 `MainActivity.onConfigurationChanged` (화면을 다시 만들지 않음 — manifest configChanges).
7. README 기능 목록, 프로젝트의 「버전별 기능 정리」에 한 줄.

> 지금은 5번의 '뒤로 가기로 닫혀야 하면'은 `Feature.onBack`, 6번은 `Feature.onScreenChanged` 알림으로 함 (MainActivity를 직접 고치지 않음). 7번의 「버전별 기능 정리」는 총괄이 기록.
