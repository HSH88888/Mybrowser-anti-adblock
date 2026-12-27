# 파일 지도 (`app/src/main/java/com/hsh/mybrowser/`)

> 1.0.97에서 `CLAUDE.md`(12KB 한도)의 상세 파일 지도를 이 문서로 옮겼다.
> 작업 규칙·빌드/테스트 방법은 [CLAUDE.md](../CLAUDE.md), 기능별 설계·함정은 `docs/features/기능.md`.

새 기능은 **파일 하나가 기능 하나** (`implements Feature`) — 그 파일을 아래 표에 한 줄 더한다.
표의 `→ 이름` 은 그 기능의 설계·함정 문서(`docs/features/이름.md`)다. 기능을 고치기 전에 먼저 읽을 것.

## 뼈대 — 기능이 아닌 조율 도우미

| 파일 | 하는 일 |
|---|---|
| `MainActivity.java` | 뼈대: 생명주기, `features` 알림, 공통 UI 부품(`barItem`·`iconButton`·색 토큰), 바로가기 추가. **1.0.129: `onWindowFocusChanged`가 포커스 복귀 때 `theme.syncSystemBars()`** · **1.0.130: `isHome`은 `HomeUrl.isHome`(정확한 홈 주소), `handleBack`은 `BackOrder.order(features)` 단계 순서**(열린 창·목록 → 전체화면·⛶ → 주소창 → 웹 → 종료), 유튜브 칩 줄의 `onVideoControlBar` 삭제 → [core](features/core.md) |
| `BrowserBars.java` | 화면 막대: 상단 주소 알약 세 모양(applyBarMode: 미니·일반·확장), 하단 8칸(build — **2.0.30: 뒤로·앞으로·이중 자막·홈·마이크·AI·번역·더보기, 뒤로/앞으로/홈/마이크는 아이콘만** · 2.0.24: 한 줄 [아이콘·글자], 두께 `TopBarFit.NAV_ROW_DP` 44dp, 폭이 바뀌면 `applyNavLayout`이 칸마다 `navLabelFits`로 글자를 접어 잘리지 않게), 주소 이동(go·goAi·searchUrl), 루트 `dispatchTouchEvent`에서 제어창 터치(`a.video.touchShowsControls(ev.getX(), ev.getY(), getWidth())`, 1.0.123). **기능 아님** — features에 넣지 않음 |
| `BrowserWebView.java` | 웹 화면: WebView 설정(setup)·Client/Chrome·페이지 알림, 길게 누르기·글자 선택 메뉴, BgWebView(**dispatchTouchEvent에서 `a.fullscreenBar.onWebTouch(ev)` — 1.0.122**), **2.0.25: `onJsAlert`·`onJsConfirm` → `jsDialog` 둥근 카드(`result` 한 번 답)**. **기능 아님** |
| `ThemeHelper.java` | **2.0.25: `layoutForInsets`에 덮기(오버레이) 가지** — `overlayMode()`면 페이지는 상태바 아래·내비게이션 바 위, 하단 막대 아래 여백은 `sysInsets[3]`(바로 위에 딱). 화이트·다크 테마 칠하기(applyTheme)·edge-to-edge inset(layoutForInsets — 전체화면에서도 막대 여백·`fullscreenBar.onInsets`)·상태바(**1.0.129: 시스템 바 표시/숨김은 `syncSystemBars()` 한 곳** — 전체화면 hide + 스와이프로만 잠깐, 아니면 show + 아이콘 밝기. `setLightNavBar`는 그 관문을 부르는 껍데기, insets 리스너가 전체화면인데 바가 보이면 **2.0.23부터 `postRelock()`으로 다음 프레임(+120ms)에 재잠금** — 콜백 안 동기 `hide()`는 One UI(안드로이드 15/16)가 무시한다, `navBarInset`은 `FullscreenBar.Pure.navReserve`). **기능 아님** |
| `PlaybackHelper.java` | 백그라운드 재생 알림(PlaybackService)·알림 권한·알림창 명령. **기능 아님** |
| `Feature.java` | 기능 도우미가 받는 알림 (CLAUDE.md 체크리스트 1번). **1.0.130: `backStage()`** — 뒤로 가기 단계(기본 `BackOrder.PANEL`, 화면 모드만 `SCREEN`) |
| `Engine.java` | **두뇌 엔진 문** (2.0.79) — `libmybengine.so`(Rust, `rust/myb-engine`)를 열고 광고 차단·말 매칭·자막 사전을 부른다. 표의 원본은 자바(`VoiceShortcutAdd.Pure.engineSites`·`VoiceCommand.Pure.engineRules`)이고, `.so`가 없거나 부르다 실패하면 자바 코드로 계속(`-1`/`null`). **기능 아님** → [rust-engine](features/rust-engine.md) |
| `CrashLog.java` | **앱이 꺼진 이유 기록** (2.0.47) — `onCreate` 맨 앞 `install`이 기본 오류 처리기를 한 번 걸어 `Prefs.LAST_CRASH`에 남기고, 다음 `onResume`에 요약·[복사] 카드로 한 번 보여 준다. 판단 `Pure` (`tests/CrashLogCheck.java`). 기능(Feature) 하나 → [core](features/core.md) |
| `RenderRecovery.java` | **웹 화면 엔진이 죽어도 앱을 살린다** (2.0.44) — 본 화면·번역 창의 `onRenderProcessGone`이 부름, `RELOAD_URL` + `recreate()`로 다시 열고 20초 안에 또 죽으면 홈. **순수** 판단 `Pure` (`tests/RenderRecoveryCheck.java`), 기능 아님 → [core](features/core.md) |
| `HomeUrl.java` | **홈 화면 판별 한 곳** (1.0.130) — 정확히 `file:///android_asset/home.html`(+쿼리·앵커)만 홈, `isAsset`은 길게 누르기 메뉴 판단용. **순수** (`tests/HomeUrlCheck.java`), 기능 아님 |
| `BackOrder.java` | **뒤로 가기 단계·순서** (1.0.130) — `PANEL`(열린 창·목록) → `SCREEN`(진짜 전체화면 → ⛶), `order(features)`. **순수** (`tests/BackOrderCheck.java`), 기능 아님 |
| `TapHighlight.java` | **사진 글 터치 번쩍임 제거** (2.0.25) — `Js.TAP_HIGHLIGHT`(`assets/js/tap_highlight.js`)를 홈이 아닌 페이지마다 넣어 이미지·이미지 링크에만 `-webkit-tap-highlight-color: transparent`. 기능(Feature) 하나 |
| `YtVocabStore.java` | **유튜브 이중 자막 단어장 저장소** (2.0.40) — 사용자 지시 "확장으로 브라우저와 별개의 구조": `SharedPreferences("myb_ext_vocab")`(`Prefs`·`dials`와 다른 파일)의 `items` JSON 배열 `{word,key,phonetic,ko,enKo,en,savedAt}`. 담기/빼기(`toggle`)·상한 500·키 목록(`writeKeys`)·4지선다 보기(`choices`)·`quizOrder`·`score`. `Pure`는 org.json 없이 손으로 JSON을 읽고 쓴다(JDK 테스트 `tests/YtVocabCheck.java` — android.jar의 org.json은 껍데기) |
| `YtVocabUi.java` | **단어장 · 단어 맞추기 창** (2.0.40) — 두 탭: 목록(단어·발음기호·한글 뜻·영영 해석 + 🔊·✕)과 맞추기(4지선다, 담은 단어가 4개 미만이면 카드 뒤집기). `ExtensionHub`가 들고 있으며(`Feature` 아님 → `MainActivity` 0줄) `더보기 › 확장 기능 › ⭐ 단어장`·사전 카드·전체화면 사전 박스에서 연다 |
| `ExtensionHub.java` | **확장(유튜브 이중 자막) 허브** (2.0.26) — `더보기 › 확장 기능` 카드에서 켜고 끄고, 켜져 있을 때만 `assets/js/ext_yt_lr.js`를 넣는다(끄면 `window.__mybExtOff_yt_lr()`로 즉시 정리). 카드 자리는 **하단 툴바 바로 위** — `setBottomInset`이 `window.__mybExtBottomPx`로 지금 보이는 바 높이를 넣고(`FullscreenBar.applyP` → `Pure.bottomVisiblePx`), `떠 있는 팝업으로 보기` 스위치(`Pure.popupKey` = `ext_popup_yt_lr`, 기본 꺼짐)면 `window.__mybExtPopup_yt_lr`로 끌어 옮기는 팝업이 된다. **2.0.40: 전체화면 자막 바 상태를 `window.__mybExtFsSub`로 알리고(기본 자막 겹침 방지), 제어 줄을 `flowFsCtrl`로 1~2줄로 나누며 카드를 하단 가운데에 앉힌다. 단어장(`YtVocabStore`·`YtVocabUi`)도 여기서 연다.** 기능(Feature) 하나 |
| `PillMenu.java` | **제어창 알약의 선택 목록** (1.0.130 — 비율·배속·화질이 같이 씀) — 둥근 카드·✓·높이 제한(`Pure.listHeight` = 화면 62%·최소 120dp)·3초 자동 숨김 멈춤(`onOpen`/`onClose`)·뒤로 가기용 `open()`. **순수 판단은 `tests/PillMenuCheck.java`**, 기능 아님 |

이 네 개(`BrowserBars`·`BrowserWebView`·`ThemeHelper`·`PlaybackHelper`)는 기능이 아닌 조율 도우미다 —
`features`에 넣지 않고 MainActivity가 `a.bars.`·`a.webView.`·`a.theme.`·`a.playback.`으로 부른다 (static_checks가 확인).

## 메뉴 — 더보기(⋮)

| 파일 | 하는 일 |
|---|---|
| `BrowserMenu.java` | 더보기(⋮) 팝업 카드(화면·머리·**카드 안 전환(드릴다운)**·목록 줄) + 메뉴 번호 표(`M_*`·`ID_*`·`PAGE_*`) + Feature 알림. 항목을 고칠 때는 `MenuDialogs.handle(int)` → [menu](features/menu.md) |
| `MenuDialogs.java` | 더보기 카드의 **목록 내용**(도구·영상·페이지 설정·앱 설정 = `pageBody`) · **둥근 카드 창**(고르기: 재생 속도·유튜브 화질·검색엔진·테마(+웹 다크 연동 스위치, 1.0.110 · 1.0.114 양방향)·글자 크기 / 안내: 광고 차단·방문기록 지우기) + `handle(int)` (1.0.97에서 BrowserMenu에서 갈라짐). **Feature 아님** |
| `VideoFilter.java` | 화질 필터(2.0.61) — 80년대 비디오·필름·폴라로이드·노을·청록·흑백. 그림 6장 고르는 창, 제어창 `필터` 알약, 끌 때까지 유지(`Prefs.VIDEO_FILTER`). **Feature** + `assets/js/video_filter.js` → [video-fx](features/video-fx.md) |
| `FsLock.java` | ⛶ 제어창 화면 잠금 열쇠(2.0.58) — 1초 눌러 잠금·해제, 잠긴 동안 열쇠 말고 터치·뒤로 가기 막음, 그 영상만. `VideoControls`가 쥠, **Feature 아님** → [video-fullscreen](features/video-fullscreen.md) |
| `FsLevels.java` | ⛶ 제어창의 동그란 🔊 소리·☀ 밝기 단추 + 세로 막대(2.0.57). 소리 = 미디어 볼륨, 밝기 = 앱 창만(나가면 원래대로). `VideoControls`가 쥠, **Feature 아님** → [video-fullscreen](features/video-fullscreen.md) |
| `MenuGrid.java` | 더보기 **바둑판 모양** 첫 화면(2.0.55) — 구역별 칸, 칸마다 목록과 같은 `MenuDialogs` 동작을 부른다(겉모습만). `Prefs.MENU_GRID`로 켜고 끔. **Feature 아님** → [menu](features/menu.md) |
| `MenuLayout.java` | 더보기 카드 자리·높이 계산 — 하단 바 실제 위치 + 내비 인셋 + 8dp, 상태바 아래 8dp (**순수**, `tests/MenuLayoutCheck.java`) → [menu](features/menu.md) |
| `UpdateChecker.java` | 더보기 버전 줄 **`[업데이트 확인]`**(2.0.85, Feature 아님 — `BrowserMenu`가 들고 씀, MainActivity 0줄) — `HSH88888/update-list` `versions.json`(`id = "my-browser"`)을 백그라운드 `HttpURLConnection`으로 읽어 `Pure.isNewer`로 견주고, 최신 토스트·새 버전 카드(`notes`·`[다운로드]`)·시스템 `DownloadManager` 다운로드(+브라우저 폴백). `Pure` — `tests/UpdateCheckerCheck.java` → [menu](features/menu.md) |
| `ToolsSheet.java` | 도구 네 가지(읽어주기·번역·AI·자동 스크롤)의 상태·실행·설정 창·요약 (목록 줄은 `MenuDialogs.toolsBody`) → [menu](features/menu.md) |
| `SheetUi.java` | 둥근 카드 창(`cardDialog` — 폭 화면폭−32dp·최대 380dp)과 그 안의 줄·버튼·배지 공통 (기능 아님 — MainActivity에 필드로 두지 말 것) |
| `UiTheme.java` | 앱 테마 **목록과 규칙** (2.0.72 — 화이트·다크·누아르): 저장 번호·이름·홈 이름표·어두운 바탕 여부, 웹 다크 연동 때 갈 테마(`forWebDark`), 누아르 흑백 색표(`NOIR_COLORS`). 안드로이드 없는 순수 클래스 (`tests/UiThemeCheck.java`) |
| `Leather.java` | 누아르 테마의 **가죽결 바탕** (2.0.72) — 그림 파일 없이 코드로 96dp 조각을 한 번 그려 반복(`background`), 카드용 은색 테두리(`card`). Feature 아님 — 누아르일 때만 `ThemeHelper`·`SheetUi`·`BrowserMenu`가 부름 |
| `LoadMeter.java` | 📊 **부하 표시** (2.0.74, Feature) — 켜 두면 영상 재생 중에만 왼쪽 위에 `CPU · RAM · 앱 · 끊김` 한 줄, 1초마다. 기본 꺼짐 → [load-meter](features/load-meter.md) |
| `SoundFx.java` | 🎵 **음장 효과 + 7밴드 이퀄라이저** (2.0.75, Feature) — 효과 7가지·강도·EQ, 아래 띠 창, 제어창 `음장` 알약. 페이지는 `sound_fx.js`, 소리는 공유 통로 `audio_hub.js`(싱크와 같이 씀). 떼어 내기 쉬운 묶음 → [sound-fx](features/sound-fx.md) |
| `SelfCheck.java` | 더보기 › 앱 설정 › **자가 점검** (1.0.127, 1.0.130에서 핵심 스크립트 6→5개) — 홈 바로가기·Bridge, 핵심 JS 자산·웹뷰 응답, 테마·웹 다크(임시 토글 후 즉시 원복), 전체화면 ⛶ 판별·층 참조, JS 가드 겹침, **화면 레이아웃 맞춤**(지금 `widthDp×heightDp`·화면 구분·상단 줄·카드 폭 여유)을 폰에서 확인해 둥근 카드에 `N/6 통과` (`Pure` — `tests/SelfCheckCheck.java`). **Feature 아님** — `MenuDialogs`가 `show(a)`를 부르고 결과 카드를 `track`한다 (MainActivity 0줄) |

## 기능 도우미 (`implements Feature`)

| 파일 | 하는 일 |
|---|---|
| `ShortcutFolderSheet.java` · `ShortcutFolderStore.java` | ☆ 바로가기 + 폴더 (가운데 카드 · 저장 · 끌어서 순서/폴더 규칙) → [shortcuts-folders](features/shortcuts-folders.md) |
| `AddressShortcutDrop.java` | **주소창 즐겨찾기 드롭다운** (2.0.82, Feature) — 주소창을 누르면 바로 아래에 둥근 카드 격자(개수 제한 없음 · `GridView`+ViewHolder 재활용으로 1,000개 이상 스크롤 · 폰 4~5열/넓은 화면 6~8열 · 높이 66% · 폴더 들어가기/`← 전체` · 입력 실시간 필터(0개면 숨김) · `편집` → `ShortcutFolderSheet`). 연결: MainActivity 필드·features 한 줄, BrowserBars 포커스/텍스트 훅 두 줄. 순수 로직 `Pure` (`tests/AddressShortcutDropCheck.java`) → [shortcuts-folders](features/shortcuts-folders.md) |
| `VoiceShortcutAdd.java` | 🎤 말로 바로가기 추가 (음성 인식 → 사전 80여 곳 → Daum 무료 검색 → 담기) → [voice-shortcut](features/voice-shortcut.md) |
| `VoiceCommand.java` | 🎤 말로 이동·명령·검색·입력 (하단 마이크, 1.0.95) → [voice-command](features/voice-command.md) |
| `SearchUrls.java` | 검색 주소를 만드는 **한 곳**(`SearchUrls.Pure`) — 주소창 검색엔진·말로 검색 9곳·말로 추가의 Daum 무료 검색. **Feature 아님** |
| `Bridge.java` | 웹페이지 → 앱 (`window.MyBrowser.함수()`). 설정을 바꾸는 함수는 홈 화면에서만 — **1.0.130부터 예외 없음**(유튜브 칩 줄의 `setPlaySpeed` 삭제). **끌기 저장(`reorderDials`·`groupDials`)이 실패하면 `""`** (1.0.129). **public 클래스** |
| `Prefs.java` | 저장 설정 이름·기본값 전부. 여러 파일이 읽는 건 읽기 함수로 |
| `LinkRouter.java` | 링크·intent·다운로드(**2.0.44: 영상 아닌 파일은 `askDownload` 확인 카드, APK 경고**), SNS 앱 강제 이동 막기, 사이트 구분(`isYouTube`·`isSnsHost`·`isInstagram` — 새로 만들지 말 것) → [instagram](features/instagram.md) |
| `VideoControls.java` | ⛶ 전체 페이지·진짜 전체화면, 비율·위치, 10초, 두 줄 제어창 — **1.0.124: `returnToImmersive`(⛶에서 올라온 전체화면을 줄이면 ⛶로 복귀)·2줄 화질 알약(`quality`)** — 기억해 둔 비율·위치는 **진입할 때 걸지 않는다**(1.0.128 — 1.0.116의 `Pure.autoAspectOk` 자동 적용은 `applySavedAspect`와 함께 삭제, 진입은 `Pure.ENTRY_ASPECT = 0` 맞춤에서 시작하고 영상에는 스크립트를 안 보냄). **제어창은 진입할 때 뜨지 않고 화면 위쪽 160dp·가로 18~78% 터치 전용**(`Pure.touchShowsControls`·`Pure.inMiddleBand`, 1.0.117의 100dp → 1.0.122 150dp → 1.0.123 위쪽 160dp·가로 18~78% — 유튜브 로고·검색 아이콘 오터치 방지, 비율은 `비율`을 직접 눌렀을 때만 — 1.0.128), **폴드를 펴도 `onScreenChanged`·`rehideBars`(150ms·400ms)가 시스템 바·앱 막대를 다시 잠금**(1.0.117 → 1.0.122), **전체화면 중 `onResume`으로 돌아와도 재잠금**(1.0.122), **제어창 `나가기 ✕`은 진짜 전체화면에서도 보이고(`Pure.showExit`) 누르면 `onBack()`으로 그 전체화면을 먼저 닫음**(1.0.126) · **1.0.130: `비율`·`배속` 알약도 `PillMenu` 목록**(`openAspectList`·`showSpeedList`), 뒤로 가기는 `Pure.backStep`으로 목록 → 전체화면 → ⛶, 제어창 `onDestroy`에서 목록 정리 → [video-fullscreen](features/video-fullscreen.md) |
| `VideoQuality.java` | ⛶ 제어창 화질 알약 (1.0.124) — 지금 해상도 표시·`자동`/해상도 고르기(**1.0.130부터 `VideoControls.list`(PillMenu) 카드**), 유튜브 외는 안내만. 페이지 스크립트 `assets/js/video_quality.js`(가드는 `__mybVqi` — 1.0.125에서 `yt_quality.js`의 `__mybQi`와 겹쳐 유튜브에서 통째로 건너뛰어지던 것), `MainActivity` 0줄 → [video-fullscreen](features/video-fullscreen.md) |
| `EdgeSwipe.java` · `FullscreenBar.java` | 좌·우 가장자리 72dp 스와이프(뒤로/앞으로, 1.0.98에 24→72dp) · ⛶ 상단 주소창·하단 7칸을 스크롤로 함께 내리고 올림(1.0.98) + **3초 자동 숨김**(1.0.112 → **2.0.26에서 2초**, 주소 입력·더보기·AI/번역 창 동안은 미룸) + **폴드를 펴도 숨은 막대를 바로 잠금**(`lockHidden`, 1.0.117) + **손가락은 `BgWebView.dispatchTouchEvent`가 `onWebTouch`로 넘김**(1.0.122 — OnTouchListener는 영상 SurfaceView에 막혔다, EdgeSwipe GRAB이면 `cancelTouch`, 두 손가락은 `Pure.twoFingers`) + **전체화면 하단 막대는 내비게이션 바 자리를 늘 비워 둔다**(`Pure.navReserve`, 1.0.129 — 녹화 45616) + **일반 화면에서도 아래로 스크롤하면 숨김**(2.0.22 — **2.0.26부터 기본 꺼짐 = 고정** `Prefs.BAR_HIDE_SCROLL`, 자리는 음수 마진으로 한 번에 비우고 움직임은 `translationY`로, 계산은 `Pure.topTarget`·`bottomTarget`·`pageTarget`·`Pure.normalActive`·`Pure.autoHideApplies`(3초는 ⛶만)) + **두 상태·한 번에 하나**(2.0.24 — 데드존 `Pure.DEADZONE_DP` 26dp를 한 방향으로 넘었을 때만 `NORMAL_MS` 190ms에 한 번(`animateNormal`), 전환 중·뒤 `SETTLE_MS` 350ms는 쉼, 가로 스와이프 `Pure.horizontal` 제외, 자리 위치는 `topLay`·`boxLay`·`bottomLay`로 직접 계산, 상태바 띠 `statusGuard`가 시계·배터리 위를 덮음 — 2.0.23의 `trackProgress`·`snapTarget`은 없앴다) → [edge-swipe](features/edge-swipe.md) · [fullscreen-bar](features/fullscreen-bar.md) |
| `YouTubeTools.java` · `PlaybackSpeed.java` · `YouTubeResume.java` | 쇼츠 자동 넘김·화질 / 재생 속도(**1.0.130: `1×` 알약이 `PillMenu` 목록**) / 이어보기 / 새로고침 뒤 자동 음소거 해제(`yt_unmute.js`, 1.0.105) / **1.0.5 첫 영상 1회 새로고침(`maybeFirstReload`) 제거** → [youtube](features/youtube.md) |
| `ReadAloud.java` | 읽어주기 (TTS) |
| `Translate.java` · `AiAsk.java` | 번역 모드 (文) · AI 질문 모드 (AI 버튼, 같은 아래 창) — 아래 창은 둥근 카드·손잡이 끌어 높이 조절(1.0.108), AI는 붙일 말 + **언어별 표시·색**(`aiLangs`·`aiColors`, 1.0.109) → [translate](features/translate.md) |
| `IgNext.java` · `IgLayout.java` | 인스타그램 프로필 넘겨보기 (`ig_next.js`) · 폴드에서 화면 모양 고정·배율 되돌리기 (`ig_fit.js`) · 돋보기 1:1 칸 (`ig_explore.js`, 2.0.56) · 영상 전체 보이기 (`ig_full.js`, 2.0.66) → [instagram](features/instagram.md) |
| `AdBlock.java` | 광고 차단 목록(`assets/adblock.txt`)·막은 개수 · 1.0.2 필터 상태 문구(debugFilterStatus/debugCosmeticStatus) · **1.0.3 유튜브 호스트면 `pageScript`에 `Js.YT_AD_SCRUB`(`assets/js/yt_ad_scrub.js`) 추가** · **1.0.5부터 `pageScript`가 유튜브 자동 새로고침(`Js.YT_AD_RELOAD`)·`__mybYtAdReload`·`__mybYtAdLimit`을 넣지 않고 `base`를 그대로 반환**(첫 영상 1회 새로고침 `Pure.ytWatchPage` 삭제, `applyAdLimit`·`tellBg`는 `window.__mybYtAd*&&` 안전 no-op 유지) |
| `YtAdBlock.java` | **1.0.3 유튜브 자체 광고 경로 / 1.0.4 doubleclick 서로게이트 / 1.0.8 (2안) ad.js 원본 통과** — `||youtube.com/api/stats/ads`·`||youtube.com/ytcs/adview`·`||youtube.com/ytcs/adinteraction`·`||youtube.com/pagead/`·`||youtube.com/measurement/follow_on/` 경로 판정(`matchAdPath`)과 `/s/player/.../ad.js` 판정(`isPlayerAdScript`). **1.0.4**: `static.doubleclick.net/instream/ad_status.js` → 200 OK `window.google_ad_status = 1;`(`application/javascript`), `googleads.g.doubleclick.net/pagead/id` → 200 OK `{}`(`application/json`) 서로게이트(`isAdStatus`·`isPageadId`·`surrogateResponse`·CORS 헤더). **1.0.8 (2안)**: ad.js 스텁(`KIND_AD_SCRIPT`·`STUB_JS`·`stubScriptResponse`)을 없애고 `isPlayerAdScript` 판정으로 `shouldInterceptRequest`가 adblock-rust 판정 전에 원본을 그대로 통과시킨다(`REASON_AD_SCRIPT_PASS` "통과 · 유튜브 ad.js 원본"). 광고 차단 켜짐일 때만 `shouldInterceptRequest`가 **adblock-rust 판정보다 먼저** 부른다. **1.0.6 지연 계측(timings·videoEvents)·1.0.8 응답 무변조(scrubMode skip-only·scrubbed 0·adSkipCount·adNow)·즉시 넘기기(음소거/끝 직전 duration-0.1/임시 16배속/스킵 클릭 100ms 폴링)는 `yt_ad_scrub.js` 몫** — 자바 변경은 ad.js 통과뿐. 순수 판단 `tests/YtAdBlockCheck.java` **1.0.9 근본 무광고는 `yt_ad_scrub.js` 몫**: 요청 레벨 `params: eAFgAQ`·`appInstallData` 삭제·`lactMilliseconds` 보존·쇼츠 제외(`reqPatched`·`reqErrors`), 응답 `no_ads` 키 이름 치환(`adPlacements`→`no_ads` · `adSlots`→`no_ads_slots` · `playerAds`→`no_ads_player` · `adBreak*` 보존), `ytInitialPlayerResponse` 초기 정리(`initialPruned`), 스킵은 최후 안전망 — 자바 변경 없음. **1.0.10 소리 복원도 `yt_ad_scrub.js` 몫**: 패치한 요청의 videoId 최근 30개(`patchedVids`)를 기억해, 응답 글·XHR json·`JSON.parse` 훅·`ytInitialPlayerResponse`에서 응답의 `videoDetails.videoId`가 `patchedVids`에 있는 영상만 `playerConfig.audioConfig.muteOnStart: true` → `false`(`muteOnStart` · `muteCleared`·`patchedVidCount`, 미리보기 영상은 그대로) — 자바 변경 없음. |
| `AdDebugLog.java` | 1.0.2 「광고 데이터 추출」용 최근 요청 링 버퍼 300건(IO 스레드 안전)·주소 가림(Pure.cleanUrl)·보고서 글 — 순수 Java (AdDebugCheck) |
| `AdDebugExport.java` | 1.0.2 「광고 데이터 추출」 버튼 동작 — DOM 스냅샷 evaluateJavascript·클립보드·[파일 저장/공유] 카드 (ShareProvider + ACTION_SEND) · **1.0.6 `out.ytAd=window.__mybYtAdScrubInfo()` 그대로 직렬화 — `timings`(최근 20건 fetch 구간 시간)·`videoEvents`(최근 25건 `<video>` 수명주기)를 잘라내지 않는다** |
| `VideoFx.java` | 영상 화질 개선 → [video-fx](features/video-fx.md) |
| `SiteTextZoom.java` · `ForceZoom.java` | 사이트별 글자 크기 · 손가락 확대 → [text-zoom](features/text-zoom.md) |
| `ImageSearch.java` · `ShareProvider.java` | 사진 → 구글 렌즈 → [image-search](features/image-search.md) |
| `MicPermission.java` | 웹페이지 마이크 — **1.0.129: 앱 권한까지 허용된 뒤에만 사이트를 기억, 자동 허용·기억은 https만, `onPermissionRequestCanceled` 정리** → [mic](features/mic.md) |
| `GeoPermission.java` | 웹 지도 위치(GPS) — **1.0.129: 요청 번호(`token`·`permToken`)로 늦게 온 답이 새 요청에 가지 않게, 안내는 사이트 전달/앱 미수집을 나눔** → [location](features/location.md) |
| `AutoScroll.java` | 자동 스크롤 ⇊ → [auto-scroll](features/auto-scroll.md) |
| `WebDarkMode.java` | 🌙 웹페이지 다크 모드 (알고리즘 다크 ↔ CSS 필터, 저장값 `webDark`) · 테마 카드의 **테마 연동** 스위치(`themeLinkWebDark`, 1.0.110 — `followTheme`·`Pure.changes`), **1.0.114부터 양방향** — 🌙·앱 설정으로 켜고 끌 때 앱 테마도 함께(`set` → `followAppTheme`·`Pure.themeFollow`, `willChangeTheme`) → [web-dark](features/web-dark.md) |
| `AvSync.java` | 🎧 싱크 조절 (블루투스일 때 소리 늦추기, 출력·기기별 값) → [av-sync](features/av-sync.md) |
| `PlaybackService.java` · `AudioWatch.java` | 백그라운드 재생 알림 · 앱 소리 감지(iframe 영상 등) → [background-play](features/background-play.md) |
| `HomePress.java` | 홈(assets 화면)에서 길게 누르기 메뉴를 막는 판단 — `MainActivity.isHome`도 이걸 씀 → [core](features/core.md) |
| `HomeRestore.java` | 앱을 다시 열 때(복원·`RELOAD_URL`) `currentUrl`을 먼저 맞추는 판단 + 홈 다시 그리기 스크립트 (1.0.113) → [shortcuts-folders](features/shortcuts-folders.md) |
| `Js.java` | `assets/js/*.js`를 시작 때 읽어 둠. 새 JS는 꼭 등록 (테스트가 확인) |

## 자산 · 테스트 · 도구

| 파일 | 하는 일 |
|---|---|
| `app/src/main/assets/js/*.js` | 웹페이지에 넣는 스크립트 전부 (자바 안에 긴 JS 문자열 금지). 파일 맨 위 주석에 용도 |
| `app/src/main/assets/home.html` | 홈 초슬림(1.0.80) — 타일 6열·`+ 추가`·`🎤 말로 추가`·광고 차단 한 줄, 시계·검색 없음. 1.0.85 끌어서 순서·폴더, 1.0.90 폴더 타일 2×2, 1.0.93 롱클릭 메뉴 차단·카드 컴팩트, **1.0.113 앱을 다시 열어도 바로가기가 그대로**(`refreshDials` 재그리기) |
| `app/src/main/assets/adblock.txt` | 광고 차단 목록 (AdBlock) |
| `tests/run_tests.py` | 테스트 진입점: 정적 검사(`tests/static_checks.py`) + 웹 묶음 `tests/web/test_<묶음>.py`(흉내 페이지, 공통은 `common.py`) |
| `tests/*Check.java` | 안드로이드 없이 도는 순수 로직 확인(`Xxx.Pure`) — `tools/check_compile.sh`가 전부 실행 |
| `tools/check_compile.sh` | SDK 없이 자바 컴파일 확인 + `tests/*Check.java` 실행 |
| `tools/make_app_icon.py` | 예전 아이콘 도구(1.0.120 PNG 15장 → WebP) — **1.0.121부터 쓰지 않는다**: 지금 아이콘은 `app/src/main/res/drawable/ic_launcher_bg.xml`·`ic_launcher_fg.xml` **벡터 XML 2장**이고, 이 도구를 돌리면 같은 이름의 WebP 가 생겨 벡터를 가리고 APK 가 190KB 넘게 불어난다. PNG/WebP 아이콘으로 되돌릴 때만 쓴다(`--preview` 로 크기별 미리보기) |
| `app/build.gradle` · `app/proguard-rules.pro` | release 빌드 설정 — **`minifyEnabled`·`shrinkResources` true** (1.0.120 R8 켬 → 1.0.121 끔(아이콘을 벡터로 바꿔 용량을 되찾음) → Antigravity 다시 켬). 그래서 `app/proguard-rules.pro` 의 규칙이 **지금 APK 에 적용된다**(`@JavascriptInterface` 애노테이션·`Bridge` 19개 이름·manifest 진입점) — `static_checks.check_webp_and_r8_1120` 이 규칙 3종과 Bridge 19개를, `check_vector_icons_1121` 이 release 설정(true)을, `check_stability_4` 가 주석과 설정이 맞는지를 지킨다 |
| `app/src/main/res/drawable/ic_launcher_bg.xml` · `ic_launcher_fg.xml` | 앱 아이콘 **벡터 XML**(1.0.121) — 바탕은 세로 그라데이션 매트 세라믹 면(path 1), 앞면은 지구본·샴페인 링·메리디안·광택·재생 삼각형·그림자(path 11, `aapt:attr` 인라인 그라데이션 5). `mipmap-anydpi-v26/ic_launcher.xml` 이 둘을 가리키고, minSdk 26 이라 그림 아이콘(`drawable-*`·`mipmap-*` 15장)은 없다 — `static_checks.check_vector_icons_1121` 이 그림 0장·구조·aapt2 컴파일을 확인 |

## 도우미가 서로 부르는 방식

도우미는 `final MainActivity a`를 들고 서로 `a.video`·`a.yt`·`a.autoScroll` 등으로 부른다. 생명주기·페이지 알림은 `Feature`로 받는다.
기능이 아닌 조율 도우미는 `a.bars.`·`a.webView.`·`a.theme.`·`a.playback.`으로 부른다.
