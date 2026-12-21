# 마이브라우저 안티 (com.hsh.mybrowser.antigravity) — 작업 기준

**모든 AI(Claude·Antigravity/Gemini·그 밖)가 이 파일 하나를 기준으로 고친다.** `AGENTS.md`·`GEMINI.md`는 여기로 안내만 한다.
사용자는 한국어를 쓰고 갤럭시 폴드 8(안드로이드 16)을 쓴다. **답변·커밋 메시지·코드 주석은 한국어.**
이 파일은 규칙만 — 파일 지도 [docs/MAP.md](docs/MAP.md), 기능별 설계·함정 `docs/features/기능.md`(고치기 전에 먼저 읽기), 변경 이력 [docs/VERSIONS.md](docs/VERSIONS.md), **예약한 기능 [docs/BACKLOG.md](docs/BACKLOG.md)**(사용자가 "나중에"라고 남긴 것).
**사이트별 규칙 [docs/sites/](docs/sites/README.md)** — 인스타그램·유튜브·네이버·구글·다음·SNS에서 도는 코드를 고치기 전에 그 사이트 파일을 먼저 읽는다(바른 화면 기준·사고 이력이 있다).

## 지금 상태

- 안드로이드 전용, 순수 Java(외부 라이브러리 없음), compileSdk/targetSdk 36, minSdk 26. 아이폰은 `archive/ios` 브랜치(중단).
- **2.0.79 — 두뇌 일부는 Rust**(`rust/myb-engine` → `app/src/main/jniLibs/arm64-v8a/libmybengine.so`). 표의 원본은 자바, 엔진이 없으면 자바로 돈다 → [rust-engine](docs/features/rust-engine.md)
- **버전 = `2.0.` + 빌드 번호 + `-ag`** (`app/build.gradle`). 커밋 제목 맨 앞에 그 코드가 들어갈 버전 `2.0.N`.
- 빌드 봇이 `MyBrowser-Anti.apk`를 커밋하고 `apk-N` 태그를 붙인다. 사용자는 덮어 설치해 확인 → 끝나면 그 APK를 보내 준다.
- 릴리스 빌드는 **R8 축소 + assets 압축(minifyWebAssets)을 쓴다.** 문서의 "R8 off"는 본家 앱 이야기 — 기준은 `app/build.gradle`.

## 수정 원칙 (가장 중요)

1. **요청한 것만 고친다.** 요청에 없는 동작·디자인 변경, "겸사겸사 정리"는 하지 않는다. 필요해 보이면 먼저 묻는다.
2. **잘 되던 것을 바꾸지 않는다.** 화면 모양·버튼 순서·기본값을 바꿔야 하면 사용자에게 먼저 확인한다.
3. **저절로 새로고침·이동하는 기능은 설정 스위치 + 횟수 제한 필수.** (2.0.41 스폰서 배너 새로고침이 영상마다 자막 카드를 초기화해 2.0.44에서 뺐다.)
4. **되돌리기는 좁게.** "예전이 나았다"면 `git diff apk-이전 apk-지금 -- 관련 파일`로 실제 바뀐 곳을 찾아 **그 변경만** 되돌린다. 통째·추측 되돌리기 금지. 이유는 VERSIONS에.
5. **원인을 모르면 고치기 전에 확인한다.** 앱이 꺼지면 다음 실행 때 뜨는 "지난번에 앱이 꺼졌어요" 카드(`CrashLog`)의 [복사] 내용을 사용자에게 받는다. 추측으로 여러 곳을 한꺼번에 바꾸지 않는다.
6. **기존 코드 모양을 따른다.** 한 줄에 몰아 쓴 코드 금지 — 들여쓰기·줄바꿈 유지, 주석은 한국어로 *왜* + `(2.0.N)`. 영어 한 줄 커밋 금지.
7. **사용자가 뺀 것은 다시 넣지 않는다** (아래 '뺀 것').
8. **한 번에 하나.** 기능 하나 = 커밋 하나. 고친 이유·확인 방법을 커밋 본문과 VERSIONS 맨 위 한 줄(짧게)에 남긴다.

## push 전 필수 (어기면 빌드가 깨진다 — #41·#42가 문법 오류로 실패)

1. 시작할 때 `git fetch`로 최신에 맞춘다. **여러 AI가 같은 `main`을 동시에 고친다.** push 직전 다시 fetch·rebase, 충돌은 양쪽을 살려 합치고 다시 검증.
2. `bash tools/check_compile.sh` → "컴파일 성공" + `*Check` 전부 통과.
3. `python3 tests/run_tests.py`(인자 없이 전부, 약 45초) → 마지막 줄 `N/N 통과`. FAIL이 한 줄이라도 있으면 push 금지.
4. JS를 고치면 `tests/web/`에 흉내 페이지 테스트, 자바 순수 로직은 `tests/*Check.java`에 확인을 더한다.
5. 코드 커밋만 push(문서 `[skip ci]` 커밋을 같은 push에 붙이면 워크플로가 통째로 안 돈다) → `gh run list -L 3`로 성공 확인 → `git pull` → APK 전달.
6. 빌드가 `Could not find …`(maven 내려받기)로 깨지면 코드 문제가 아님 → `gh run rerun <id>`.

## 앱 구조 한눈에

- `MainActivity` = 뼈대(생명주기·`features` 알림). 조율 도우미 4개(`BrowserBars`·`BrowserWebView`·`ThemeHelper`·`PlaybackHelper`)는 기능이 아니다.
- **기능 하나 = 파일 하나** (`implements Feature`) + MainActivity 맨 위 필드 한 줄 + `features` 목록 한 줄. **목록 순서 = 알림 순서**(주석의 순서를 깨지 말 것). 알림 지점(onResume·onPageStarted·injectScripts·handleBack 등)에 도우미를 직접 끼워 넣으면 `static_checks`가 잡는다.
- 페이지 안 일 = `assets/js/파일.js` + `Js.java` 등록. 페이지 → 앱 = `Bridge.java`(@JavascriptInterface, public 클래스, 화면 일은 `a.runOnUiThread`).
- 설정 = `Prefs.java` (**이름은 한 번 정하면 바꾸지 말 것** — 폰에 저장된 설정이 사라짐). 메뉴 번호 = `BrowserMenu` 한 곳, 동작 = `MenuDialogs.handle`.
- 창 = **`SheetUi.cardDialog` 둥근 카드만** (폭 `min(화면폭−32dp, 380dp)`, 폴드 커버 약 344dp). 색은 `a.accent()`·`onAccent()`·`a.color(R.color.*)` 토큰만.
- 유튜브 이중 자막 = **확장**(`ExtensionHub` + `ext_yt_lr.js` + `YtVocab*`) — 브라우저 본체와 별개 구조, 저장소도 별개 파일.
- 안전장치: `RenderRecovery`(웹 엔진이 죽어도 앱 유지) · `CrashLog`(꺼진 이유 기록) · `LinkRouter.askDownload`(다운로드 확인 카드).
- 문서: 기능 설명·함정은 `docs/features/`, 새 파일은 `docs/MAP.md`에 한 줄, 사용자용 한 줄은 README.

## 코드 함정 (실제로 사고 난 것)

- **페이지 JS에 HTML 문자열 대입 금지** — `innerHTML`·`outerHTML`·`insertAdjacentHTML`·`DOMParser`·`eval`. 유튜브·인스타그램은 Trusted Types CSP라 그 줄에서 스크립트 전체가 멈춘다(2.0.28 유튜브 자막, 2.0.48 인스타 확대 버튼). `createElement`·`textContent`·`createElementNS`만. 테스트는 `new_page(…, headers={CSP})`.
- **assets 압축** — 릴리스 빌드는 JS·HTML 각 줄의 앞뒤 공백을 지우고 `//`로 시작하는 줄을 지운다. 여러 줄 문자열·템플릿 안에서 줄이 `//`로 시작하게 쓰지 말 것. 의심되면 압축본을 `node --check`.
- **Bridge는 모든 사이트(광고 iframe 포함)가 부를 수 있다** → 설정을 바꾸는 함수는 `isHome`, 확장 함수는 확장 켜짐 + 유튜브(`vocabOk`) 같은 관문 필수. 새 함수를 넣으면 정적 검사의 Bridge 개수(지금 28)도 고친다. R8 keep 규칙은 `proguard-rules.pro`.
- **이미 부모가 있는 뷰를 `addView`하면 앱이 꺼진다**(2.0.46 자막 ON 종료). 다시 배치할 때는 예전 부모에서 `removeView` 먼저.
- **새 WebView를 만들면** `onRenderProcessGone` → `RenderRecovery.onGone` 필수 — 하나라도 빠지면 엔진이 죽을 때 앱이 꺼진다.
- targetSdk 36 = edge-to-edge 강제 → inset은 `setupEdgeToEdge()`/`layoutForInsets()`, 뒤로 가기는 `OnBackInvokedCallback`.
- 테마는 `UiTheme` 목록(화이트·다크·누아르) — 번호·이름을 직접 가정하지 말 것. 누아르 = 다크 자원 + `color()` 색표 + `a.noir()` 장식. `setUiTheme`이 `recreate()`로 다시 읽는다(`applyOverrideConfiguration` 금지).
- 폴드 접기·펴기는 화면을 다시 만들지 않는다(configChanges) → 크기로 정한 값은 `onScreenChanged`에서 다시 계산.
- `tests/*Check.java`는 JDK로 돈다 → 확인할 static 함수는 안드로이드 클래스가 없는 `Pure` 클래스에 둔다(아니면 `ClassFormatError`).
- 이 환경은 유튜브·인스타·네이버를 직접 못 연다 → 흉내 페이지로 테스트. 실제 사이트에서만 안 되면 사이트 쪽 변화(CSP·DOM·주소)부터 의심.
- 인스타 넘겨보기는 **프로필에서 연 게시물만**(설계) — 안 넘어간다는 제보는 먼저 어디서 열었는지 묻는다.
- `python3 tests/static_checks.py`만 따로 돌려도 FAIL이 있으면 종료 코드 1. CLAUDE.md는 12KB 이하.

## 뺀 것 (다시 넣지 말 것)

- 삼성 플레이어 연동 (2026-11 — 영상은 앱 안에서 재생, `page_hook.js`는 재생 상태 알림만)
- 아이폰 버전 (중단 — `archive/ios`)
- 유튜브 스폰서 배너 자동 새로고침 (2.0.44 — 영상마다 자막 카드 초기화)

## 빌드 환경 메모

- 이 환경은 구글 maven 접속이 안 돼 gradle 빌드를 못 한다 → 빌드는 GitHub Actions(ubuntu-24.04).
- 서명 키 `app/mybrowser.jks`(비밀번호 mybrowser)가 저장소에 있다. **바꾸면 사용자가 앱을 지우고 다시 깔아야 한다** → 사용자 확인 없이 바꾸지 말 것. 저장소를 공개로 돌리면 위험.
- 태그 push는 프록시가 막는다 → 태그는 빌드 워크플로가 붙인다.

## 기능 문서 (docs/features/)

| 주제 | 문서 |
|---|---|
| 뼈대·메뉴 | [core](docs/features/core.md) · [menu](docs/features/menu.md) · [shortcuts-folders](docs/features/shortcuts-folders.md) |
| 화면·영상·소리 | [edge-swipe](docs/features/edge-swipe.md) · [fullscreen-bar](docs/features/fullscreen-bar.md) · [video-fullscreen](docs/features/video-fullscreen.md) · [auto-scroll](docs/features/auto-scroll.md) · [web-dark](docs/features/web-dark.md) · [youtube](docs/features/youtube.md) · [video-fx](docs/features/video-fx.md) · [background-play](docs/features/background-play.md) · [av-sync](docs/features/av-sync.md) · [load-meter](docs/features/load-meter.md) · [sound-fx](docs/features/sound-fx.md) |
| 글자·번역·인스타 | [text-zoom](docs/features/text-zoom.md) · [translate](docs/features/translate.md) · [instagram](docs/features/instagram.md) · [image-search](docs/features/image-search.md) |
| 권한·말 | [mic](docs/features/mic.md) · [location](docs/features/location.md) · [voice-shortcut](docs/features/voice-shortcut.md) · [voice-command](docs/features/voice-command.md) |
| 두뇌(Rust) | [rust-engine](docs/features/rust-engine.md) — 광고 차단·말 매칭·자막 사전을 `libmybengine.so`가 맡는다 (없으면 자바로) |
