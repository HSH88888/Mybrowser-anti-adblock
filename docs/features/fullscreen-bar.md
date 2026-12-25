# ⛶ 전체 페이지의 상단 주소창·하단 툴바 (스크롤로 함께 내리고 올리기)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. 1.0.96 → **1.0.98(상단 주소창까지 함께)** → **1.0.99(진입은 숨김·손가락 제스처만·⛶로 바로 나가기)** → **1.0.100(제스처 방향 부호 수정 — 페이지를 위로 스크롤할 때만, 손가락은 아래로)** → **1.0.108(전체화면에서 창을 닫으면 막대 자리가 어긋나던 버그)** → **1.0.112(3초 자동 숨김)** → **1.0.117(제어창은 위쪽 띠 터치 전용·폴드 펼침 때 숨은 막대를 바로 잠금)** → **1.0.122(손가락은 웹뷰 dispatchTouchEvent가 넘김·제어창 150dp·전체화면 시스템 바 재잠금)** → **1.0.123(제어창은 위쪽 160dp·가로 18~78% 터치 전용 — 유튜브 로고·검색 아이콘 오터치 방지)** → **1.0.129(`ThemeHelper.syncSystemBars()` 단일 관문·insets 리스너 즉시 재잠금·하단 막대 내비게이션 바 여백)** → **2.0.22(일반 화면에서도 아래로 스크롤하면 숨김 — 자리와 움직임을 나눈 구현)** → **2.0.23(손가락 속도에 1:1 추적 · 0.5 스냅 · ⛶ 시스템 바 재잠금을 다음 프레임으로)**. → **2.0.24(일반 화면 바를 두 상태·한 번에 하나로 — 데드존 26dp·190ms·가로 스와이프 제외·상태바 띠)** → **2.0.25(일반 화면도 `⛶`처럼 웹 화면을 덮는 오버레이 — 웹뷰 크기 고정·하단 바 높이 낮춤)**.

## 2.0.26 — 2초 자동 숨김 · 기본 고정 · ⛶ 숨김 토글

| 항목 | 2.0.25 | 2.0.26 |
|---|---|---|
| ⛶ 자동 숨김 (`Pure.AUTO_HIDE_MS`) | 3000ms | **2000ms** |
| 일반 화면 숨김 기본값 (`Prefs.barHideOnScroll`) | 켜짐(true) | **꺼짐(false) = 늘 고정** |
| ⛶ 숨김 토글 | 없음(늘 숨김) | **`Prefs.IMMERSIVE_BAR_HIDE` 기본 켜짐** — 끄면 ⛶에서도 `MODE_NONE`(자리 차지 고정) |

- **모드 판단은 그대로 `Pure.mode` 한 곳** — 2.0.26에서 ⛶ 설정 인자가 하나 늘었다:
  `mode(immersive, customView, lifted, home, normalPrefOn, immersivePrefOn)` → `immersiveActive(...)`가 false면 ⛶라도 `MODE_NONE`.
  시스템 바 숨김(상태바·내비게이션 바)은 **`ThemeHelper.syncSystemBars()`가 `video.immersive`를 그대로 보므로 토글과 무관하게 유지**된다 —
  ⛶에서 막대만 자리를 차지하고 화면은 그대로 가득 쓴다.
- 토글은 `더보기 › 앱 설정`에서 `스크롤하면 위·아래 바 숨기기` **바로 아래**에 있다(`MenuDialogs.appBody` → `M_IMM_BAR_HIDE`).
  ⛶에서 끄면 `enterMode(MODE_NONE)`이 막대를 원래 자리로 되돌리면서 **`VideoControls.setBarShownInFullscreen(0)`** 도 부른다 — 2.0.25의 '내려온 주소창만큼 제어창을 내림' 값이 남아 제어창이 아래로 처지지 않게.
  끄면 `a.fullscreenBar.onPrefChanged()`가 지금 화면에서 바로 모드를 다시 정한다(⛶ 중이면 그 자리에서 막대가 내려와 자리를 차지한다).
- **확장 카드가 하단 바 위에 붙는 데 쓰는 값**도 여기서 나온다: `applyP`가 `Pure.bottomVisiblePx(bottomH, 진행도)`를
  `ExtensionHub.setBottomInset`으로 넘긴다(값이 바뀔 때만 JS 한 줄). 바가 다 내려가면 0 → 유튜브 이중 자막 카드가 화면 맨 아래로 내려간다.
- 검증: `FullscreenBarCheck`(2.0.26 — `mode` 6인자·`immersiveActive`·`bottomVisiblePx`·`AUTO_HIDE_MS = 2000`),
  `static_checks.check_bar_226`, `SelfCheck.fullscreenRules`(⛶ 토글·확장 카드 높이).

## 관련 파일

- `FullscreenBar.java` — 이 기능 전체 (Feature 하나 = 파일 하나)
- `VideoControls.java` — ⛶ 들어가기/나가기(`enterVideoMode`·`exitVideoMode`·`toggleVideoMode`), `a.onVideoUiChanged()` 알림,
  `setBarShownInFullscreen`(제어창을 주소창 높이만큼 내리는 곳), `updateFab`(⛶ 버튼 보임·설명·색), `fullPage()`·`touchShowsControls`
- `BrowserBars.java` — `topBar`(상단 주소 알약)·`bottomBar`(하단 7칸)를 만드는 곳 (`build`), ⛶ 버튼(`a.fsFab` → `a.video.toggleVideoMode()`), 루트 `dispatchTouchEvent`에서 제어창 터치(`a.video.touchShowsControls`)
- `BrowserWebView.java` — `BgWebView.dispatchTouchEvent`가 **모든 손가락을 `a.fullscreenBar.onWebTouch(ev)`로 넘기고**, 가장자리 스와이프가 GRAB하면 `a.fullscreenBar.cancelTouch()` (1.0.122)
- `TopBarFit.java` — 상단 줄 고정 폭(dp) 상수 + 폭 계산 (좁은 화면에서 `→`·`🌙`가 잘리지 않는지). **2.0.25: 방패 칸이 빠져 250dp**
- `Translate.java` — `setBottomInset(px)`: 덮기(오버레이)에서 하단 7칸이 AI·번역 창의 아래를 가리지 않게 그 높이만큼 아래 여백을 준다 (2.0.25)
- `ThemeHelper.layoutForInsets` — **2.0.25의 덮기 가지**: `overlayMode()`면 `mainView` 여백 = 상태바 아래·내비게이션 바 위, `topBar` 위 여백 = 상태바, `bottomBar` 아래 여백 = `sysInsets[3]`(내비게이션 바 바로 위). ⛶ 중에는 `mainView` 여백 0·`topBar` 위 여백(상태바가 돌아오면 그만큼)·`bottomBar` 아래 여백(`navBarInset`)·`a.fullscreenBar.onInsets()` (1.0.108). `navBarInset`은 `FullscreenBar.Pure.navReserve(지금 보이는 높이)` — **2.0.25에서 '보였을 때의 높이' 예약을 없앴다**(하단 바 밑 검은 여백의 원인). 시스템 바 재잠금은 `syncSystemBars()` 한 곳
- `ThemeHelper.syncSystemBars` — 시스템 바 표시/숨김의 **단일 관문**(1.0.129). `setLightNavBar`·`VideoControls.hideBars`·`PlaybackSpeed`·insets 리스너·`MainActivity.onWindowFocusChanged`가 모두 이걸 부른다
- 테스트: `tests/FullscreenBarCheck.java`(순수 판단 — ⛶ 규칙 + 2.0.22 일반 화면 규칙 `normalActive`·`topTarget`/`bottomTarget`/`pageTarget`·`autoHideApplies`·`canHide`), `tests/TopBarFitCheck.java`(상단 줄 폭),
  `tests/static_checks.py`의 `check_fullscreen_bar_and_swipe_1096`·`check_fullscreen_1099`·`check_fullscreen_direction_1100`·`check_fullscreen_autohide_1112`·`check_fullscreen_122`(시스템 바 재잠금·dispatchTouchEvent 연결·150dp)·`check_systembars_129`(단일 관문·재잠금·여백)·`check_normal_bar_hide_22`(2.0.22 일반 화면 숨김)·`check_bar_224`(2.0.24 데드존·한 번에 하나·가로 제외·상태바 띠, `postRelock` 시스템 바 재잠금)
- 일반 화면 숨김의 설정: `Prefs.BAR_HIDE_SCROLL`(**2.0.26부터 기본 꺼짐 = 늘 고정**) → `더보기 › 앱 설정 › 스크롤하면 위·아래 바 숨기기`(`BrowserMenu.M_BAR_HIDE` = 38 → `MenuDialogs`가 저장하고 `a.fullscreenBar.onPrefChanged()`를 부름)
- ⛶ 숨김의 설정: `Prefs.IMMERSIVE_BAR_HIDE`(기본 켜짐) → `더보기 › 앱 설정 › 전체화면에서 위·아래 바 숨기기`(`BrowserMenu.M_IMM_BAR_HIDE` = 39) — 바로 위 스위치 옆 (2.0.26)
- 하단 바가 **지금 보이는 높이**를 확장에 알린다: `Pure.bottomVisiblePx(막대높이, 진행도)` → `ExtensionHub.setBottomInset` → `window.__mybExtBottomPx` (유튜브 이중 자막 카드가 그 위에 붙는다, 2.0.26)
- ⛶의 나머지(비율·위치·10초·제어창)는 [video-fullscreen.md](video-fullscreen.md)

## 무엇을 하나

`⛶`(주소창 옆) 전체 페이지 모드는 상단 주소창·하단 7칸을 모두 숨겨서 **뒤로 가기를 누를 수 없었다.**
1.0.96에서 하단 7칸만 화면 위에 떠 있는 층으로 옮겨 스크롤에 따라 내리고 올렸고,
**1.0.98에서 사용자 요청("아래 메뉴 올라올 때 위의 주소창도 같이 내려오는게 편할 것 같아")으로 상단 주소창도 같이 움직인다.**
**1.0.99는 폴드8 실기기 피드백 두 가지** — ① 전체 페이지 중 ⛶ 버튼이 사라져 나갈 수 없었다 ② 탭해도 막대가 나왔다.
**1.0.100은 1.0.99의 방향 부호 버그** — `downY - y`(손가락을 위로)를 넘겨서 **페이지를 아래로 내릴 때 막대가 나오고, 페이지를 위로 스크롤하면 안 나오는 반대 동작**이었다. `y - downY`로 바로잡았다.
**1.0.112는 3초 자동 숨김** — 내려온 막대가 3초 뒤 스스로 숨는다(짧은 페이지에서 영영 나와 있던 문제).

| 상황 | 동작 |
|---|---|
| ⛶에 들어감 | 상단 주소창·하단 7칸이 **숨은 채로 시작한다** (1.0.99 — 예전엔 한 번 올라와 보였다) |
| 페이지를 아래로 12dp 넘게 스크롤 (손가락은 위로) | 180ms 동안 **둘 다 함께** 숨음 (상단은 위로 `−높이`, 하단은 아래로 `+높이`) |
| **나온 뒤 3초** (1.0.112) | 180ms 동안 **둘 다 함께** 스스로 숨음 — 막대·페이지를 다시 만지면 3초를 다시 셈 |
| 주소창 입력 중 · 더보기 메뉴 · AI/번역 창 | 3초가 지나도 **안 숨김** (조작하는 동안), 창을 닫으면 바로 숨음 |
| **페이지를 위로 24dp 넘게 스크롤 (손가락을 아래로 끌면)** | 180ms 동안 **둘 다 함께** 나타남 (위에서 주소창이 내려오고, 아래에서 툴바가 올라옴). 손가락은 `BgWebView.dispatchTouchEvent`가 넘긴다 (1.0.122 — 유튜브처럼 영상이 있는 페이지에서도 빠짐없이) |
| 탭·클릭·포커스 이동·레이아웃 흔들림 | **막대는 아무것도 안 나온다** (1.0.99 — 손가락 없이 생긴 움직임은 버린다). 단 **영상 제어창**(비율·위치·회전·배속·나가기 ✕)은 **화면 위쪽 160dp·가로 18~78% 터치**로 뜨고 3초 뒤 사라진다 (1.0.123 — 1.0.117은 100dp·1.0.122는 150dp에 가로 제한 없음, 영상이 재생 중일 때만) |
| ⛶을 끔 | 둘 다 원래 자리(세로 `LinearLayout`의 위·아래)로 돌아가고 `translationY = 0`·`elevation = 0` |
| 일반 화면·홈·진짜 전체화면 영상·영상 확대 | 아무것도 하지 않음 (기존 그대로) |

**나가기 (1.0.99):** 막대가 내려와 있을 때 **주소창 오른쪽 `⛶`를 누르면 바로 전체화면이 꺼진다**(`VideoControls.toggleVideoMode`).
전체 페이지 중에는 그 버튼이 강조색 + `전체화면 해제`다. 그 밖에 ① 뒤로 가기 ② 제어창의 `나가기 ✕`(위쪽 160dp·가로 18~78%를 누르면 3초 뜸 — 1.0.123)도 그대로.

## 어떻게 (설계)

- **자리 차지 → 화면 위 층.** `⛶`에 들어갈 때 `a.mainView`(세로 LinearLayout)에서 `topBar`·`bottomBar`를 빼
  `a.rootView`(FrameLayout)에 각각 `Gravity.TOP`·`Gravity.BOTTOM`으로 넣는다. 그래야 translationY로 밀어도 **페이지 높이가 줄지 않고**(원래 ⛶처럼 전체 높이 사용),
  올라올 때 내용이 밀리지 않는다. 나올 때는 뺄 때 기억해 둔 `savedIndex`·`savedLp` / `topIndex`·`topLp`로 **원래 자리에 그대로** 되돌린다(`restore`).
- **보임/숨김은 `translationY`만.** 하단은 `Pure.hiddenY(높이, 56dp)`, 상단은 `Pure.hiddenYUp(높이, 56dp)` = **음수**(화면 밖 위로).
  숨김 거리는 툴바 높이(아직 못 쟀으면 56dp)보다 반드시 커야 완전히 가려진다.
  숨김 애니메이션이 끝나면 `INVISIBLE`(터치가 새지 않게), 올릴 때는 숨은 자리로 두고 `VISIBLE` → 0.
- **언제 움직이나 = `Pure.active(immersive, customView, lifted)` 한 곳.** `immersive`만 보면 인스타그램 **영상 확대**(`startVideoZoom`도
  `enterVideoMode`를 부름)와 진짜 전체화면 영상에서도 막대가 나와 영상을 가린다 — 둘 다 뺀다.
- **나타내기 = 손가락 제스처만 (1.0.99 · 방향은 1.0.100에서 바로잡음).** 손가락은 **웹뷰의 `dispatchTouchEvent`**가 `a.fullscreenBar.onWebTouch(ev)`로 넘긴다(1.0.122 — 예전엔 `a.web.setOnTouchListener`였는데, 유튜브처럼 웹뷰 안에 영상 SurfaceView 같은 자식이 붙은 페이지에서는 DOWN을 자식이 가져가 **MOVE가 오지 않아 막대가 영영 안 내려왔다**, 제보 45578. `dispatchTouchEvent`는 DOWN·MOVE·UP을 빠짐없이 받는다 — 다시 OnTouchListener로 되돌리지 말 것),
  **내려놓은 자리(`downY`)에서 아래로 24dp 넘게 끌었을 때만**(= 페이지를 위로 스크롤) 나타낸다(`Pure.showOnGesture(touching, y - downY, dp(24))`).
  - 가장자리 스와이프(`EdgeSwipe`)가 손가락을 가져간 순간(GRAB)에는 `cancelTouch()`로 이번 제스처를 버리고, **두 손가락(확대·축소)은 `Pure.twoFingers`로 거른다** — 그 스와이프·확대의 움직임이 막대를 잘못 내리지 않게 (1.0.122).
  - `y - downY`가 **양수** = 손가락이 아래로 = 페이지를 위로 스크롤. 위로 끌면 음수라 걸러진다.
    1.0.99는 `downY - y`(부호 반대)라서 페이지를 아래로 내릴 때 막대가 나왔다 — 다시 뒤집지 말 것(`static_checks.check_fullscreen_direction_1100`).
  - 그래서 **탭·클릭, 링크 점프, 포커스 이동, 레이아웃 흔들림**으로는 막대가 절대 내려오지 않는다(사용자 불만의 원인).
  - 스크롤 이벤트가 없어도 되므로 **페이지가 이미 맨 위라 스크롤할 곳이 없어도** 손가락을 아래로 끌면 나온다.
  - 숨기기는 `a.web.setOnScrollChangeListener`(`onUrlChanged`·`onResume`에서 한 번만 붙임 — Feature 생성자 때는 `a.web`이 아직 없다)로
    `dy = y - oldY`(페이지를 아래로 내리면 + — 손가락은 위로)를 받아 `Pure.hideOnScroll(dy, dp(12))` — 아래로 12dp 넘게 스크롤하면 숨는다(관성 스크롤 포함).
- **높이는 그때그때 다시 잰다.** `barHeight(bar, fallback)` → `getHeight()`가 0이면 직접 `measure`. 상단 주소창은 상태바 여백이 붙었다 빠지므로
  (`layoutForInsets`) ⛶에 들어간 직후 높이가 달라진다 — 그래서 `topBar`에 `OnLayoutChangeListener`를 달아 높이가 바뀌면 `remeasure`로 숨김 거리와
  제어창 위치를 다시 잡는다. `onScreenChanged`(폴드 펴기·접기)에서도 `remeasure`.
- **폴드 펼침은 숨은 막대를 바로 잠그다 (1.0.117).** 폴드를 펴면 화면이 커지며 `topBar`·`bottomBar` 높이가 바뀌는데,
  그 순간 숨는 애니메이션(180ms)이 돌고 있으면 **예전 높이로 계산한 중간 위치(화면 안)** 에서 멈춰 막대가 비죽 나왔다(사용자 제보).
  그래서 `remeasure`는 `floating && !shown`일 때 `lockHidden(막대, 숨김자리)`으로 `animate().cancel()` → `translationY = 숨김거리` → `INVISIBLE`을
  한 번에 한다. 보이는 중이면 지금처럼 `setBarShownInFullscreen(-topHiddenPx)`로 제어창 위치만 옮긴다.
- **나가기 ✕ 필과 겹침 0.** ⛶의 제어창(비율·위치·회전·나가기 ✕)은 원래 `overlay` 위쪽 44dp에 있었다. 주소창이 내려오면 그 자리와 겹치므로,
  FullscreenBar가 보임/숨김·높이 변화 때마다 `a.video.setBarShownInFullscreen(주소창 높이)`를 알려 주고
  `VideoControls.applyControlsOffset`이 `topMargin = 44dp + 주소창 높이`로 내린다(숨김이면 0). 제어창이 뜰 때(`showControls`)도 한 번 더 맞춘다.

## 일반 화면에서도 숨는다 (2.0.22 → 2.0.24 두 상태·한 번에 하나 · **2.0.26부터 기본 꺼짐**)

⛶ 전체 페이지에서만 움직이던 두 막대를 **일반 웹페이지에도** 붙였다. 2.0.22~2.0.25의 기본값은 **켜짐**이었지만,
사용자가 "툴바가 사라지는 건 호불호가 갈리는 기능"이라며 **2.0.26에서 기본을 꺼짐(늘 고정)** 으로 바꿨다 —
`더보기 › 앱 설정 › 스크롤하면 위·아래 바 숨기기`로 **원하는 사람만** 켠다(`Prefs.BAR_HIDE_SCROLL`, `BrowserMenu.M_BAR_HIDE` = 38).
저장된 값이 없는 폰은 `Prefs.barHideOnScroll`이 false를 돌려줘 MODE_NONE(자리를 차지한 고정 막대)으로 시작한다.

| 상황 | 동작 |
|---|---|
| 손가락을 한 방향으로 **26dp** 넘게 끌거나, 스크롤이 그만큼 쌓임 (2.0.24) | 그 방향으로 **한 번** — 아래로면 둘 다 숨고, 위로면 둘 다 돌아온다. `NORMAL_MS`(190ms)에 부드럽게, 중간에서 멈추지 않는다 |
| 살짝 흔들리는 손가락 · 약한 스크롤(25dp 이하) · 되튀는 스크롤 | **아무 일도 없다** (데드존 `Pure.DEADZONE_DP`). 2.0.23의 1px 추적이 이걸로 바뀌었다 |
| 가로 스와이프 (인스타 사진 넘기기 등) | **그 제스처 전체를 무시** — `Pure.horizontal`(가로 12dp 이상 + `|dx| >= |dy|`)이면 손을 뗄 때까지 수직으로 보지 않는다 |
| 전환 중 · 전환 뒤 `SETTLE_MS`(350ms) | 새 전환을 받지 않는다 (`normalAnimating`·`normalSettleUntil`) — 내 레이아웃이 만든 스크롤이 반대 전환을 부르지 못하게 |
| 페이지 맨 위(`scrollY <= 0`)까지 올라옴 | 둘 다 함께 돌아온다 (`Pure.atPageTop` → `animateNormal(false)`) |
| 나온 뒤 3초 | **일반 화면에서는 사라지지 않는다** — 3초 자동 숨김은 ⛶ 전용(`Pure.autoHideApplies`) |
| 홈·`assets` 화면 (`HomeUrl.isHome`·`isAsset`) | 늘 보인다 (`Pure.normalActive`가 false — 막대를 옮기지도 않는다) |
| 주소창 입력 중·더보기 메뉴·AI/번역 창 | 숨기지 않고 유지 (`Pure.canHide` → `Pure.holdOpen`), 새 페이지로 이동하면 보인 채로 시작(`normalReset`) |
| 앱 설정에서 끔 (2.0.26 기본값) | 그 자리에서 바로 원래 고정 상태로 (`onPrefChanged` → `enterMode(MODE_NONE)` → `unfloat`) |
| ⛶로 들어감 | 먼저 일반 화면 숨김을 되돌리고(`enter` 첫 줄) 그때부터 ⛶ 규칙으로 |

**왜 ⛶처럼 화면 위 층으로 옮기지 않나 — 일반 화면에는 시스템 바가 보이기 때문이다.**
일반 화면에서는 상태바·내비게이션 바가 그대로 있어서 막대를 그냥 떠 있는 층으로 옮기면 페이지 위를 덮는다.
그래서 **자리와 움직임을 나눴다**:

1. **자리**는 지금처럼 세로 `LinearLayout`의 흐름에 있고, 숨길 때만 **음수 마진**으로 비운다
   (`setNormalMargins`: `topBar.topMargin = -(막대높이 − 상태바높이)`, `bottomBar.bottomMargin = -막대높이`).
   비운 만큼 페이지(가중치 1인 content)가 그 자리를 이어 받아 **화면을 더 쓴다**.
   **레이아웃은 전환에 한 번만** 돈다(`normalGeom`) — 프레임마다 마진을 바꾸면 스크롤 중 WebView가 계속
   리레이아웃되어 페이지가 덜컹거린다.
2. **움직임**은 `translationY`로만 잇는다. 자리를 한 번에 비우면 막대·페이지가 그만큼 순간이동하므로,
   그 이동을 `translationY`로 되돌려 두고 진행도(0~1000)에 따라 0으로 잇는다 — 계산은 `Pure.topTarget`·`Pure.bottomTarget`·`Pure.pageTarget` 한 곳,
   `applyNormal`이 **목표 − 이 자리가 만들어 내는 레이아웃 위치**를 상단·하단·웹뷰 `translationY`로 넣는다.
   위치는 `getTop()`이 아니라 `topLay`·`boxLay`·`bottomLay`로 **직접 계산**한다 — 마진을 바꾼 프레임에는
   `getTop()`이 아직 옛 값이라 첫 프레임이 그만큼 어긋난다(2.0.24).
3. **상태바·내비게이션 바를 덮지 않는다.** 숨김 끝에서 상단은 `−상태바 높이`만큼 더 밀려 완전히 화면 밖
   (`-막대높이`), 하단은 `+내비게이션 높이`만큼 더 밀려 화면 밖으로 간다. 페이지도 상태바 아래(`sysTop`)에서
   시작해 내비게이션 바 위에서 끝난다.
4. **페이지 맨 위를 가리지 않는다** — 막대가 보이는 동안에는 지금처럼 자리를 차지하고 있어 웹뷰를 덮지 않는다.

### 어느 순서로 비우고 되돌리나 (2.0.24 — 인스타 하단 메뉴)

- **숨김은 자리를 먼저 비우고 시작한다**(`animateNormal(true)`가 `normalGeom = true` → `applyNormal` → 애니메이션).
  페이지의 아래 끝이 그 자리를 이어 받아도 **하단 막대가 아직 그 위를 덮고 있다가 내려가며 드러난다** —
  인스타 하단 메뉴처럼 페이지 아래에 붙은 것이 막대 밑에서 멈춰 보이지 않는다(녹화 45719).
- **보임은 애니메이션이 끝난 뒤에 자리를 되돌린다**(`finishNormal`의 `normalToP <= 0` 가지만 `normalGeom = false`).
  그 순간 페이지 아래에 붙은 것은 이미 막대가 덮은 자리로 들어가므로 화면에서 튀지 않는다.

### 두 상태·한 번에 하나 (2.0.24 — 녹화 45708·45701)

2.0.23은 스크롤한 **1px마다** 진행도를 1:1로 따라가게 하고, 멈추면 120ms 뒤 0.5 기준으로 붙였다(`trackProgress`·`snapTarget`).
쇼츠 댓글창·인스타처럼 **되튀는 스크롤**이 있는 화면에서는 마진·웹뷰 높이가 계속 바뀌며 페이지가 덜컹거리고,
바가 중간에서 위아래로 난리 쳤다. 지금은:

1. **데드존 26dp, 한 번**: 손가락이 한 방향으로 26dp(`Pure.DEADZONE_DP`) 넘게 움직였을 때만 보임(0) ↔ 숨김(1)을
   `NORMAL_MS`(190ms)에 **한 번** 옮긴다(`animateNormal` → `onNormalStep`, 감속 곡선). 중간 진행도에 머무는 상태가 없다.
2. **방향 판단은 한 곳**: `Pure.dragDir(손가락 이동, 데드존)` → `+1`(보임) · `−1`(숨김) · `0`(아직).
   스크롤 이벤트는 `dy` 부호를 뒤집어(페이지를 아래로 = 손가락은 위로) 같은 함수에 넣는다.
   이미 그 상태면 `Pure.shouldToggle`이 false — 같은 전환을 되풀이하지 않는다.
3. **가로 스와이프는 아예 다른 제스처**: `Pure.horizontal(dx, dy, 12dp)`면 `normalHorizontal = true`로 이번 제스처를
   통째로 버린다(손을 뗄 때 초기화) — 인스타 사진을 넘길 때 바가 따라 움직이지 않는다.
4. **한 번에 하나, 그리고 쉬기**: 애니메이션이 도는 동안(`normalAnimating`)과 끝난 뒤 `SETTLE_MS`(350ms)에는
   스크롤·손가락을 보지 않는다(`canHideNow`). 마진·웹뷰 높이 변화가 만들어 낸 스크롤 이벤트가
   반대 전환을 부르던 깜빡임 고리를 끊는 장치다. 한 전환 뒤 손가락 기준점도 다시 잡아(`downX`·`downY`)
   같은 제스처에서 또 26dp를 넘어야 다음 전환이 된다.
5. 폴드 펴기·회전·insets 변화에서는 `onScreenChanged`·`onInsets` → `normalResync`가 지금 크기로 다시 잡고,
   `ThemeHelper.layoutForInsets`의 일반 화면 가지도 `a.fullscreenBar.onInsets()`를 부른다.

### 상태바 띠 — 시계·배터리 위를 덮는다 (2.0.24 — 녹화 45718)

삼성 브라우저는 상단 바가 숨어도 **상태바 영역 배경을 불투명하게 유지**한다. 우리도 같게:
`FullscreenBar`가 화면 맨 위(`rootView`, `Gravity.TOP`)에 **상태바 높이만큼의 불투명한 띠**(`statusGuard`,
색은 `R.color.surface` — 상단 막대와 같은 색)를 둔다.

- 상단 막대가 올라가는 도중에도 주소 알약이 **띠 위로 지나가며 그려지지 않는다** (띠가 위에 있다).
- 막대가 다 숨은 뒤에도 그 자리는 막대와 같은 색으로 남아, 웹페이지 글자·로고가 상태바 아이콘과 겹치지 않는다.
- 페이지는 `sysTop` 아래에서 시작한다(`pageTarget`·`boxLay`).
- 높이·색은 `onInsets`·`onScreenChanged`·`onThemeChanged`가 다시 맞추고, **⛶·진짜 전체화면(`videoUiActive()`)에서는 치운다**.

**MainActivity 0줄** — 기능은 이 파일 안에 있고, 설정 줄만 `MenuDialogs`(앱 설정)에 붙였다.

## 덮기(오버레이) — 2.0.25, 웹 화면 크기를 고정한다 (사용자 결정·녹화 45726)

2.0.22~2.0.24는 막대 자리를 **음수 마진으로 비워** 웹뷰 높이를 늘렸다 줄였다 했다. 레이아웃은 전환마다 한 번이었지만,
그 한 번이 웹뷰를 다시 그려 ① 화면이 떨리고 ② 하단 막대가 화면 위쪽에서 튀어 내려오고 ③ 페이지 아래에 붙은
사이트 메뉴(인스타 하단 메뉴)가 같이 들썩였다. 사용자 결정: **"차라리 기본화면에서도 확대에서와 같이 덮는 것이 보기 좋겠어"**.

이제 일반 화면도 `⛶`와 **같은 구조**다 — 웹 화면 크기는 페이지를 열 때 한 번 정해지고 스크롤로는 절대 바뀌지 않으며,
막대만 그 위에서 오르내린다. 대신 막대가 떠 있는 동안 페이지의 위·아래 44dp 정도를 덮는다.

| 상황 | 동작 |
|---|---|
| 일반 웹페이지 (**`overlayMode()`**) | 막대·진행 막대를 루트 `FrameLayout`의 **화면 위 층**으로 (`floatBars`) — 위는 `Gravity.TOP`, 아래는 `Gravity.BOTTOM` |
| 숨김·보임 | `translationY`만 (`applyP` → `Pure.slideY`). 웹뷰에는 아무것도 걸지 않는다 |
| 상단 막대 숨김 위치 | `Pure.topHiddenY(막대높이, 상태바높이)` = **`−(막대높이 − 상태바높이)`** — 알약이 상태바 띠 밑으로만 들어간다 |
| 하한 막대 숨김 위치 | `Pure.bottomHiddenY(막대높이)` = 막대 높이만큼 아래로 (내비게이션 여백 포함) |
| 상태바 띠 | `statusGuard`(불투명 `surface`)가 **막대보다 위**(`bringToFront`) — 올라가는 도중에도 시계·배터리 위로 비죽 나오지 않는다 |
| 하단 막대 자리 | `bottomBar` 아래 여백 = `sysInsets[3]` → **내비게이션 바 바로 위에 딱**. `⛶`는 `navReserve(지금 보이는 높이)`만 |
| 페이지 | `mainView` 여백 = (좌, **상태바**, 우, **내비게이션**) — 상태바 아래에서 시작해 내비게이션 바 위에서 끝난다 |
| AI·번역 창 · 읽어주기 줄 | `Translate.setBottomInset`·`ReadAloud.setBottomInset`(하단 막대 높이) — 아래쪽이 막대에 가리지 않는다 |
| 홈·assets·설정 끔 | `MODE_NONE` — 막대가 세로 `LinearLayout`의 **자리를 차지한** 예전 모습으로 돌아간다 (`unfloat`) |
| 일반 화면 ↔ `⛶` | **모드만 바뀐다** (`enterMode`) — 뷰 트리를 다시 옮기지 않는다. `⛶` 진입은 여전히 숨은 채로 시작 |
| 진행 막대 | `rootView`로 함께 옮겨 **상단 막대의 아래 끝을 따라가며** 같이 옅어진다 (`alpha = 1 − 진행도`) |
| 구분선 | 막대와 함께 옅어진다(`alpha = 1 − 진행도`) — 떠 있는 동안은 막대 그림자가 그 역할 |

**모드 판단은 `Pure.mode(immersive, customView, lifted, home, prefOn)` 한 곳** — `MODE_IMMERSIVE`(⛶) /
`MODE_NORMAL`(덮기) / `MODE_NONE`(자리 차지). 모드가 바뀔 때만 뷰 트리를 만지고(`sync` → `enterMode`),
같은 모드에서는 `remeasure`가 숨김 거리만 다시 재 지금 위치를 잡는다(`onInsets`·`onScreenChanged`).
`sync`가 도는 중에 `layoutForInsets`가 `onInsets`를 부르므로 `inSync`로 한 바퀴만 돌게 막는다.

**하단 바 높이(녹화 45726):** 1.0.129는 `getInsetsIgnoringVisibility`(보였을 때의 높이)를 함께 잡아 두어
시스템 바가 숨은 `⛶`에서도 늘 그 높이만큼 띄웠고, 그게 하단 막대 밑의 **큰 검은 여백**이었다.
이제 `Pure.navReserve(sys.bottom)` — **지금 보이는 높이만** 쓴다. 내비게이션 바가 스와이프로 내려오면 insets가
바뀌어 그때 그만큼 올라간다.

**`MainActivity` 0줄** — 2.0.25는 `FullscreenBar`·`ThemeHelper`·`Translate` 안에서 끝났다.

## 함정

- **전체 페이지에서 아래 창(AI·번역)을 닫으면 시스템 바를 다시 숨긴다 (1.0.108 · 실기기 제보 45521).** 전체 페이지에서 AI 창을 열어 키보드가 올라갔다 내려오면 숨겨 둔 상태바·내비게이션 바가 **다시 내려온 채로 남아**, 상단 상태바(카메라 자리)가 페이지를 덮고 하단 7칸이 내비게이션 바에 반쯤 가렸다. 그래서 ① `VideoControls.hideBars()`를 따로 두어 `Translate.closePanel`의 `restoreFullscreenBars()`가 다시 숨기고(키보드가 다 내려간 뒤 350ms에도 한 번 더) ② `ThemeHelper.layoutForInsets`가 전체화면에서도 상태바·내비게이션 바 여백을 막대에 주며(아래는 IME가 아니라 `navBarInset` — **2.0.25부터는 지금 보이는 높이만**) ③ `FullscreenBar.onInsets()`가 `remeasure()`로 숨김 거리를 다시 잰다. insets가 0으로 돌아오면 여백도 0으로 돌아간다 — **전체화면에서 `mainView` 여백은 계속 0**(페이지가 줄지 않게)이고 막대는 `rootView`의 떠 있는 층이라 여백을 받아도 페이지 높이가 안 변한다. 또 `bottomBar`에도 `OnLayoutChangeListener`를 달아 높이가 바뀌면 다시 잰다(예전엔 `topBar`만).
- **전체화면 중 시스템 바는 `VideoControls`만 숨긴다 (1.0.122 — 제보 45578).** 회전·폴드 펼치기는 `MainActivity.onConfigurationChanged` → `applyTheme` → `ThemeHelper.setLightNavBar`의 `systemBars().show()`로 숨겨 둔 상태바·태스크바를 다시 띄웠다 — 그 바가 영상 위를 덮어 **위쪽 터치가 시스템 바에 먹히고** 앱 메뉴도 가렸다. `setLightNavBar`는 이제 맨 앞에서 `if (a.video.videoUiActive()) return;`이고, `VideoControls`가 진입(`enterImmersive`)·회전(`onScreenChanged` → `rehideBars`)·복귀(`onResume`)·AI 창 닫기(`hideBars`) 뒤 **150ms·400ms**에 다시 잠근다. **가드를 지우면 유튜브 전체화면 위로 시스템 바가 다시 올라온다.**
  **1.0.129에서는 구조가 바뀌었다:** `setLightNavBar`의 가드 대신 `ThemeHelper.syncSystemBars()`가 `videoUiActive()`를 직접 보고 숨김/보임을 정한다(관문 하나). 시간차 재시도(150ms·400ms)는 남아 있지만, 이제 insets 리스너가 **0ms에** 잠그고 `onWindowFocusChanged`가 포커스 복귀에 잠근다.
- **1.0.129 (사용자 제보 — 녹화 45616): 하단 메뉴가 내비게이션 바에 반쯤 잘리던 것.** ⛶에서 하단 7칸은 `rootView`의 떠 있는 층이라 아래 여백을 `bottomBar.setPadding`으로 받는다. 그런데 시스템 바가 숨으면 `getInsets(systemBars())`가 **0**을 주므로 여백이 0이 되었고, 스와이프로 내비게이션 바가 잠깐 내려오는 순간 막대 아래쪽이 그 밑에 깔렸다(하단 메뉴·`-10초·1×·+10초` 칩 줄이 반쯤 잘려 보임). `getInsetsIgnoringVisibility(systemBars())`의 아래 높이를 함께 받아 `FullscreenBar.Pure.navReserve(지금, 보였을 때)`로 **큰 쪽**을 여백으로 쓴다 — 바가 나왔다 사라져도 막대 위치·높이가 흔들리지 않고, `FullscreenBar`의 숨김 거리(`hiddenY`)도 그 높이를 포함해 완전히 화면 밖으로 간다.
- **1.0.129 — 시스템 바를 직접 만지는 곳은 한 곳뿐.** `insetsController.hide()/show()`는 `ThemeHelper.syncSystemBars()` 안에만 있다. 새 코드에서 시스템 바를 숨기거나 보여야 하면 이 메서드를 부를 것 — 예전처럼 여러 파일이 각자 부르면 회전·테마·창 닫기에서 서로 덮어쓰며 바가 남는다. 재잠금의 유일한 예외는 **키보드(IME)가 올라와 있는 동안**: 그때는 안드로이드가 키보드와 함께 바를 보여 주는 것을 건드리지 않고, 키보드가 내려간 다음 insets 통과에서 잠근다.
- **⛶ 전체 페이지에서는 `topBar`·`bottomBar`의 보임/숨김을 `FullscreenBar`가 전담한다 (1.0.122).** `VideoControls.enterVideoMode`는 알림(`onVideoUiChanged` → `enter`) 뒤에 두 막대를 다시 `GONE`으로 만들었고, 그 GONE이 남아 **손가락으로 막대를 내려도 화면에 그려지지 않았다**(앱 메뉴가 안 내려오던 제보). 지금은 `if (!fullPage())` 일 때만 GONE — 진짜 전체화면 영상·영상 확대만 여기서 숨긴다.

- **자동 숨김 2초 (1.0.112 — 사용자 제보 · 2.0.26에서 3초 → 2초).** 스크롤로만 내리고 올리던 때는 **스크롤할 수 없는 짧은 페이지**에서
  아래로 12dp 스크롤할 일이 없어 막대가 영영 나와 있었다. 사용자가 "2초로 줄여 달라"고 해 `Pure.AUTO_HIDE_MS = 2000`이 되었다(2.0.26). `FullscreenBar`가 이 타이머를
  `a.ui` 하나에 걸어 두고, `applyShown(true)`에서 시작·`applyShown(false)`·`leave()`·`enter()`에서 취소한다.
  타이머가 끝나면 `Pure.autoHideDue(shown, 주소창 포커스, 더보기 열림, AI·번역 창 열림)`(`Pure.holdOpen`이 조작 중 판단)를 보고
  내려도 되면 `applyShown(false)`, **조작 중이면 `Pure.BUSY_POLL_MS`(500ms)마다 다시 본다** — 창이 닫히면 다음 확인에서 바로 내린다
  (`a.urlBar.isFocused()`·`a.menu.isOpen()`·`a.translator.panelOpen()` — 밖에서 부르지 않고 FullscreenBar가 읽기만 한다).
  **3초를 다시 세는 곳:** ① 막대와 그 안의 버튼을 만질 때(`watchTouches` — ViewGroup의 `OnTouchListener`는 자식이
  손가락을 받으면 불리지 않아 자식까지 달고 `return false`로 평소 동작을 안 건드린다) ② 웹 화면을 다시 만질 때(`onWebTouch` DOWN)
  ③ 이미 나와 있는데 위로 다시 스크롤할 때(`onDrag` — 한 제스처에 한 번, `dragReset`).
  `FullscreenBarCheck`가 "보임 · 조작 없음 = 내린다 / 주소 입력·더보기·AI·번역 = 미룸"을 확인한다.
- **VideoControls는 `FullscreenBar`를 직접 부르지 않는다.** `onVideoUiChanged()` 알림만 받는다(CLAUDE.md '기능 연결' — 알림 지점에 도우미를 끼워 넣지 말 것).
  반대 방향(FullscreenBar → `a.video.setBarShownInFullscreen`)은 괜찮다 — 제어창 위치는 VideoControls의 일이라 그쪽에 두고 값만 알려 준다.
- **`enterVideoMode`는 알림을 맨 처음 보내고 그 뒤에 `topBar`·`bottomBar`를 `GONE`으로 만든다.** 1.0.99부터는 **그 GONE이 곧 '숨은 채로 시작'**이다
  (1.0.98까지는 `a.ui.post`로 그 뒤에 올렸는데, 그 post를 다시 넣으면 진입하자마자 막대가 보인다 — 넣지 말 것).
- **`exitVideoMode`도 알림을 먼저 보낸다** (`immersive = false` 뒤). 그래서 나가는 길은 `onVideoUiChanged` 안에서 **동기로** 되돌린다
  (post로 미루면 한 프레임 동안 화면 위 층에 남아 있다).
- **두 막대의 LayoutParams를 반드시 저장**했다가 되돌릴 때 함께 넣을 것. `FrameLayout.LayoutParams`로 바뀐 것을 그대로
  `LinearLayout`에 넣으면 `ClassCastException`.
- 그림자(`setElevation(dp(8))`)는 떠 있는 동안만 — 나갈 때 `setElevation(0)`으로 되돌린다(원래는 구분선이 그 역할).
- **⛶ 버튼(`a.fsFab`)은 전체 페이지 중에도 보인다 (1.0.99).** 예전에는 `updateFab`이 `!videoUiActive()`로 GONE이라 나갈 곳이 뒤로 가기·나가기 ✕뿐이었다
  (폴드8 실기기 불만: "상부에 전체화면 버튼이 사라져서 불편해요"). 지금은 `toggleVideoMode`로 들어가기/나가기를 같이 한다.
  주소창을 누른 동안(포커스)에만 접힌다. 색·설명을 칠하는 곳은 `VideoControls.updateFab` 한 곳(`ThemeHelper`가 따로 칠하지 않는다).
- **좁은 폭(폴드 전면 커버 약 344dp)에서도 ⛶가 잘리지 않아야 한다.** 주소 알약은 `weight=1, width=0`, 주소창은 `weight=1, width=0` + `setMinWidth(0)`
  → 모자라면 주소창이 0까지 줄고 아이콘은 절대 밀려나지 않는다. 아이콘 칸 폭은 `TopBarFit`의 dp 상수 한 곳에서 오고,
  `TopBarFitCheck`가 "344dp에서 아이콘 전부가 들어간다(⛶ 안 잘림)"와 "344dp에서 주소창이 40dp 넘게 남는다(편함)"를 확인한다.
  쇼츠 칩(유튜브 쇼츠에서만)까지 있으면 그 폭에서 주소창은 30dp로 좁아지지만 ⛶는 그대로 보인다. 칸을 키우면 그 검사가 먼저 깨진다.
- `a.video.panning`(위치 조절) 중에는 스크롤 판단을 하지 않는다.
- 상단 주소창을 눌러 주소를 입력하다가 다른 페이지로 가면(`onUrlChanged`) ⛶는 그대로 유지된다 — `Pure.active`가 참이면 `leave()`하지 않는다.
- **짧은 페이지**에서도 손가락을 아래로 24dp 끌면 막대가 나온다(스크롤 이벤트와 무관) — 나가지 못할 때는 뒤로 가기나 제어창의 `나가기 ✕`도 그대로 둘 것.
  스크롤로 내릴 수 없는 페이지라도 **3초 뒤에는 스스로 숨는다(1.0.112)** — 타이머를 지우거나 "숨기기는 스크롤로만"으로 되돌리면 짧은 페이지에서 막대가 영영 나와 있던 제보가 다시 생긴다.
- **일반 화면 숨김은 ⛶ 경로에 손대지 않는다 (2.0.22).** 일반 화면은 `floating`을 쓰지 않는다(막대를 옮기지 않고 음수 마진만 쓴다) —
  `Pure.active`·`applyShown`·`slide`·`restore`·3초 타이머는 ⛶ 전용 그대로다. ⛶로 들어갈 때는 `enter()` 첫 줄의 `normalReset()`이
  음수 마진·웹뷰 보정을 먼저 0으로 되돌린다 — 남은 채 옮기면 `savedLp`에 음수 마진이 찍혀 나올 때 막대가 화면 밖에 남는다.
- **음수 마진은 '자리를 비우는' 장치다.** `topBar.topMargin`/`bottomBar.bottomMargin`에 음수를 주면 LinearLayout이 그만큼 자리를 덜 차지하고,
  자식 높이는 그대로여서 막대가 **찌그러지지 않고 화면 밖으로 밀린다**. 값이 같을 때는 `setLayoutParams`를 부르지 않는다
  (`setNormalMargins`의 비교) — 부르면 매번 레이아웃이 돌아 스크롤이 끊긴다.
- **3초 자동 숨김을 일반 화면에 붙이지 말 것.** 위로 스크롤해 띄운 막대가 3초 뒤 스스로 사라지면 주소를 바꾸려는 순간에 없어진다.
  `resetAutoHide()`는 `floating`(=⛶)일 때만 타이머를 건다(`Pure.autoHideApplies`). ⛶ 쪽 규칙은 그대로 두어야 짧은 페이지 제보(1.0.112)가 돌아오지 않는다.
- **자리를 비운 직후의 스크롤 이벤트를 먹이지 말 것.** 마진을 바꾸면 WebView 높이가 달라지며 안드로이드가 스크롤 이벤트를 한 번 더 보낸다.
  그대로 두면 숨김↔보임이 서로를 불러 깜빡인다 — `normalSettleUntil`(260ms)로 잠깐 쉰다.
- **1px 추적·중간 진행도를 다시 넣지 말 것 (2.0.24).** 2.0.23의 `trackProgress`(스크롤 픽셀 1:1)·`snapTarget`(0.5 스냅)은
  쇼츠 댓글창·약한 스크롤에서 바가 위아래로 난리 치고 화면이 떨리던 원인이었다(녹화 45708·45701). 지금은
  **데드존 26dp를 한 방향으로 넘었을 때 `NORMAL_MS`(190ms)에 한 번**만 움직인다(`animateNormal`) — 중간 상태가 없다.
- **`normalGeom`(자리)을 숨김 애니메이션 도중에 되돌리지 말 것.** 마진을 되돌리면 WebView 높이가 바뀌어 페이지가 덜컹거린다 —
  `finishNormal`의 `normalToP <= 0` 가지만 되돌린다(숨김은 비운 채로 둔다).
- **전환 중·전환 직후에 스크롤 판단을 하지 말 것.** `canHideNow()`가 `normalAnimating`·`normalSettleUntil`(350ms)을 본다 —
  이 가드를 지우면 내 레이아웃이 만든 스크롤 이벤트가 반대 전환을 불러 깜빡인다.
- **`applyNormal`에서 `getTop()`을 다시 쓰지 말 것.** 마진을 바꾼 프레임에는 아직 옛 값이라 translationY가 한 프레임 어긋나
  막대가 튄다 — `topLay`·`boxLay`·`bottomLay`로 그 자리가 만들어 내는 위치를 직접 계산한다(2.0.24).
- **상태바 띠(`statusGuard`)를 치우는 곳은 `syncStatusGuard()` 한 곳.** ⛶·진짜 전체화면에서는 보이면 안 되고,
  insets·회전·테마가 바뀌면 높이·색을 다시 맞춘다.
- **⛶ 시스템 바: insets 콜백 안에서 `syncSystemBars()`를 직접 부르지 말 것 (2.0.23).** 안드로이드 15/16(삼성 One UI 8)은
  `onApplyWindowInsets` 처리 중의 `WindowInsetsController.hide()`를 무시하는 경우가 있어 ⛶ 전체 페이지인데 상태바 아이콘·3버튼
  내비게이션이 페이지 위에 그대로 남았다(녹화 45700). `postRelock()`이 **다음 프레임**(+`RELOCK_AGAIN_MS` 120ms 한 번 더)에 부르고,
  일반 화면 복귀·바가 숨으면 `cancelRelock()`이 예약을 버린다. 재잠금도 `ThemeHelper.syncSystemBars()` 한 관문만 쓴다.
- **상태바 높이는 빼고 비운다.** 막대 높이에는 상태바 여백이 들어 있어(`layoutForInsets`의 `a.dp(6) + a.sysInsets[1]`) 그대로 비우면 페이지가
  시계 밑으로 올라간다 — 비우는 높이는 `막대높이 − 상태바높이`(`Pure.pageTarget`이 쓰는 `막대높이 − 상태바높이`)이고, 막대는 마지막에 `−상태바`·`+내비게이션`만큼 더 밀어 완전히 화면 밖으로 보낸다.
