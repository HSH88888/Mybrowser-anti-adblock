# 버전별 변경 요약 — 옛 이력 (1.0.76 ~ 1.0.93)

> `docs/VERSIONS.md`에는 최근 버전(1.0.94~)만 둔다. 1.0.93 이전 이력은 이 문서에 그대로 보관한다 (1.0.97에서 옮김).
> 버전 번호 = `1.0.` + GitHub Actions 빌드 번호 (`app/build.gradle`: `versionCode runNumber`, `versionName "1.0." + runNumber`).
> 세부 설계·함정은 `docs/features/*.md`, 지금 구조는 `docs/VERSIONS.md`, 파일 지도는 `docs/MAP.md`.

## 버전 표 (1.0.93 ~ 1.0.76)

| 버전 | 주요 변경 | 커밋 |
|---|---|---|
| **1.0.93** | **홈 바로가기 꾹 누르면 뜨던 이미지 메뉴 차단 + `+ 추가` 창 컴팩트** — 홈(assets 화면)에서는 웹뷰 길게 누르기 메뉴("구글 렌즈로 검색 / 이미지 저장 / 이미지 주소 복사 / 이미지만 크게 보기")를 **절대 띄우지 않는다**. 두 그물: `BgWebView.showContextMenu`가 `false`(super 안 부름) → 페이지 JS(타일 끌기)가 손가락을 계속 받고, `BrowserWebView.onCreateContextMenu`가 `menu.clear()`. 판단은 새 순수 클래스 `HomePress`(웹뷰 주소·현재 주소 둘 다 봄, `MainActivity.isHome`도 이걸 씀). 타일 그림은 `pointer-events: none`·`-webkit-user-drag: none`. `+ 추가` 카드는 패딩 `14px 16px`·입력창·칩·버튼 높이를 줄여 높이 297→229px, 화면이 짧아지면(`@media (max-height: 520px)`) 가운데 대신 위 8px에 붙어 **360×260·360×300에서 [취소][추가]가 1px도 안 잘리고 스크롤 없이** 다 보인다 | `0b1420e` (APK #93) |
| **1.0.92** | **🎧 싱크 보정 ON/OFF 스위치 (기본 꺼짐)** — `Prefs.AV_SYNC_ON`(boolean, 기본 false). 꺼져 있으면 `current()`·`pageScript()`·`push()`가 페이지에 아무 스크립트도 넣지 않음(영상 재생에 전혀 개입 안 함). 조절 카드 맨 위 `싱크 보정 사용` 스위치(누르면 바로 저장·바로 적용, 끄면 `__mybAvSync(0)`), 끄면 슬라이더·칩 비활성. 메뉴 제목 `🎧 싱크 조절 (꺼짐)` / `(출력: -300ms)` | `6d3db34` (APK #92) |
| **1.0.91** | **🎧 싱크 조절 -500ms ~ +500ms 1ms 단위 양방향** — 1.0.90까지는 `0~800ms·10ms`, 소리 늦추기만. 이제 **음수 = 소리 앞당기기 = 영상 프레임 늦추기**(`requestVideoFrameCallback`+`createImageBitmap` 링 버퍼 → 영상 위 캔버스). 처음 보는 블루투스 기기 기본값 **-300ms**(저장값 우선, 스피커·유선은 0). 조절 창을 시스템 AlertDialog → `SheetUi.cardDialog`(최대 360dp) 둥근 카드 + `[-10][-1][0][+1][+10]` 칩. 앱이 `ms != 0`이면 음수도 페이지로 보냄. AudioContext suspended 대비 `touchend`·`click`·`pointerdown`에서 resume+scan. (이 빌드의 APK는 사용자에게 전달하지 않고 1.0.92로 이어짐 — 토글이 기본 꺼짐으로 바뀐 것 말고는 같다) | `5de137d` (APK #91) |
| **1.0.90** | **폴드8 전면 커버 잘림 근본 해결 + UI 개편** — 모든 커스텀 창은 `SheetUi.cardDialog`(폭 = 화면폭−32dp·최대 380dp, 가운데). `+ 추가`·`바로가기 추가`(말로)·`말로 이동` 확인 창을 **둥근 카드**(파비콘 배지·이름·도메인·[취소]/[확인] 50:50)로. 열린 폴더를 아래 시트에서 **화면 가운데 둥근 팝업 카드**(26dp·3열 아이콘 격자·머리 아이콘 버튼·칩 전환)로. 홈 폴더 타일은 **반투명 둥근 네모 안 파비콘 2×2**. 틱톡 바로가기를 눌러도 **틱톡 앱으로 넘어가지 않게**(SNS 앱 스킴·`a.currentUrl` 판단) | (APK #90) |
| **1.0.89** | **유튜브 영상 광고가 뜨면 최대 2번 자동 새로고침** — 광고 차단이 켜져 있을 때 유튜브 영상 페이지(`/watch?v=`, `/shorts/`)에만 `yt_ad_reload.js`를 넣는다(영상별 `sessionStorage` count, 4초 쿨다운, 2번 넘으면 그냥 광고로 재생) | `92189e3` (APK #89) |
| **1.0.88** | 하단 8칸 → **7칸**(뒤로·앞으로·홈·**마이크**·AI·번역·더보기). 읽어주기·도구 칸의 기능은 **크롬식 우측 하단 더보기 팝업 카드**(파비콘·제목·도메인·공유 + 점선 구획 + 스크롤)로 이동. **🎤 말로 이동·명령**(`VoiceCommand` — "구글로 이동" → "구글로 이동하시겠습니까?", 사전 80여 곳·Daum 검색·검색 확인) | `af43a5e` (APK #88) |
| **1.0.87** | `MainActivity` 1,582줄 → 645줄, 조율 도우미 4개(BrowserBars·BrowserWebView·ThemeHelper·PlaybackHelper)로 분리. 동작 변화 없음 | `a121de2` |
| **1.0.86** | 홈 바로가기 아이콘을 둥근 네모에 꽉 채움(삼성 인터넷 스타일), 파비콘 `sz=128` | `7e310e1` |
| **1.0.85** | 홈 타일 끌어서 순서 이동 + 겹쳐서 폴더(그룹) 만들기, 폴더 안 순서·홈으로 꺼내기 | `a173e55` |
| 1.0.84 | 기능 변경 없음 (테스트 수정 `8730550`, 문서·주석 정정 `338864e`만) | — |
| **1.0.83** | 테마 6색 → 화이트·다크 2종, 켜짐 표시 알약, AI 질문 모드 언어별 색, 다크 대비 전수 수정 | `64f9e7b` |
| **1.0.82** | `🎤 말로 추가`를 홈 타일로 분리, 바로가기 6열 고정, `+ 추가` 창 키보드 잘림 수정 | `18134bb` |
| **1.0.81** | `VoiceShortcutAdd` — 🎤 말로 바로가기 추가(사전 80여 곳 + Daum 무료 검색, AI 토큰 0) | `4b20b6b` |
| **1.0.80** | 홈 초슬림(시계·날짜·검색 카드 제거) + 주소창 세 모양(홈 미니 / 웹 일반 / 누르면 확장 ✦ AI·→) | `5c4b16a` |
| 1.0.79 | 홈 6열 기준 폭을 960px로 (펼친 가로가 1000px 아래로 잡히는 기기 대비) | `2f0b3f7` |
| 1.0.78 | 홈 4·5·6열(폭별), 폴드에서 시계 잘림 수정, 하단 8칸·상단 ⇊ 복귀, 다크 ☆ 색 / 유튜브 −10초 줄은 확대·전체화면일 때만 | `20cca18` `7507f90` |
| 1.0.77 | 더보기 시트에서 테마를 고르면 시트를 닫게, README UI 개편 반영 | `5e36096` `8dce6d7` |
| (참고) 1.0.76 | UI 개편(메이저 브라우저 스타일) + 바로가기 폴더 기능 — 지금 화면 구조의 출발점 | `7135c00` |

## 구조가 바뀐 지점 — 옛 기록

### 1.0.93 — 홈 길게 누르기 메뉴 차단 · `+ 추가` 창 컴팩트

- **홈에서 길게 누르기 메뉴를 열지 않는다.** 판단은 `HomePress.hidesLongPressMenu(pageUrl, currentUrl)` — 둘 중 하나라도 assets(`file:///android_asset/`)면 홈. `MainActivity.isHome`은 `HomePress.isAsset`에 위임한다(규칙 한 곳).
- 두 그물을 둘 다 유지할 것: ① `BgWebView.showContextMenu()`가 홈이면 `false`를 돌려 **`super`를 부르지 않는다**(이게 본그물 — 메뉴가 안 열리고 페이지의 포인터 이벤트가 살아 있어 450ms 꾹 누르기 끌기가 그대로 동작) ② `BrowserWebView.onCreateContextMenu`가 홈이면 `menu.clear()` 후 반환(웹뷰가 그래도 메뉴를 열어 버릴 때).
- **`setOnLongClickListener`를 달지 말 것.** `false`를 돌려도 웹뷰 기본 동작(메뉴)이 이어지고, `true`를 돌려 주면 웹 콘텐츠로 취소(cancel)가 가서 끌기가 500ms쯤에 끊긴다 (2026-11-21 실기기 피드백의 원인).
- `home.html`: `.icon img`에 `pointer-events: none` + `-webkit-user-drag: none` + `-webkit-touch-callout: none` + `user-select: none`(그림이 이벤트를 직접 받지 않게), 타일 `a.oncontextmenu`의 `preventDefault` 유지.
- `+ 추가` 카드: `.sheet` 패딩 `14px 16px`, 제목 16px·아래 6px, 입력창 `padding 8px 12px`(높이 36px), 칩 `6px 11px`·12.5px, 버튼 `11px`·14px → 카드 높이 **297→229px** (1.0.92 카드로는 360×260에서 [추가] 아래 34px가 화면 밖이었다).
- 짧은 화면 규칙은 **style 맨 뒤** `@media (max-height: 520px)`: `.modal { padding: 16px; padding-top: 8px }`(좌우 16px는 그대로 — 커버 폭 카드 폭 규칙), `.modal.show { align-items: flex-start }`, `.sheet { margin: 0 auto; max-height: calc(100vh/100dvh - 16px); overflow-y: auto }`. 큰 화면에서는 `margin: auto`로 예전처럼 가운데.
- 검증: `tests/web/test_misc.py`의 `test_home_long_press_1093`(그림의 손가락 규칙·contextmenu 취소)·`test_home_modal_1093`(360×260·360×300에서 버튼이 창 안에·스크롤 0·컴팩트 수치, 360×780은 가운데), `tests/static_checks.py`의 `check_home_long_press_1093`, `tests/HomePressCheck.java`.

### 1.0.92 — 🎧 싱크 보정 ON/OFF (기본 꺼짐)

- `Prefs.AV_SYNC_ON`("avSyncOn", boolean, 기본 false) · `Prefs.avSyncOn(prefs)` · `AvSync.Pure.ON_BY_DEFAULT = false`.
- **꺼져 있으면 페이지에 아무것도 안 넣는다**: `AvSync.current()` = `Pure.applied(enabled(), stored())` → 거짓이면 0 → `pageScript`는 `""`, `push`는 `__mybAvSync(0)`(스크립트도 안 넣음).
  `stored()`(출력별 저장값·조절 중 값)와 `current()`(실제로 넣을 값)를 구분한다 — 카드에서 값은 보여 주되 꺼져 있으면 적용하지 않는다.
- 카드 스위치: `SheetUi.toggle` + 스위치 줄 전체 누르기. 누르는 **즉시** `Prefs.AV_SYNC_ON`에 저장하고 `push(켜면 stored(), 끄면 0)`. 슬라이더·칩은 `setEnabled(false)` + alpha.
- 메뉴 제목은 `Pure.menuTitle(on, label, ms)` — 꺼짐이면 `🎧 싱크 조절 (꺼짐)`.
- 자세한 함정·한계: [features/av-sync](features/av-sync.md)

### 1.0.91 — 🎧 싱크 조절 양방향 · 1ms · 블루투스 기본 -300ms

- `AvSync.Pure`: `MIN = -500`, `MAX = 500`, `STEP = 1`, `DEFAULT_BT = -300`. `clamp`는 **1ms 그대로**(1.0.90의 `Math.round(ms / (float) STEP) * STEP` 10ms 반올림을 다시 넣지 말 것).
- **기본값은 `Pure.valueFor`에서**: `m.containsKey(key)`면 저장값(0 포함), 없으면 `bt:` 키만 `DEFAULT_BT`, 그 밖은 0.
  저장 맵(`Prefs.AV_SYNC`) 구조는 그대로 `{"bt:8:이름":-300,"speaker":0}` — 키 이름을 바꾸면 사용자가 맞춰 둔 값이 사라진다.
- **앱은 `ms != 0`이면 음수도 보낸다**. 1.0.90의 `ms > 0 ? … : __mybAvSync(0)` 조건이 음수를 0으로 덮어쓰던 원인 — `AvSync.push`·`pageScript` 둘 다 `static_checks.check_av_sync_1091`이 지킨다.
- 조절 창은 `SheetUi.cardDialog(a, card, 360f)`(창 폭을 직접 잡지 않음) + 슬라이더 `max = MAX - MIN`·`progress = ms + MIN` + 칩 5개 + `[닫기][저장]`. 방향 문구는 `Pure.describe` 한 곳.
- 페이지 `av_sync.js` 세 갈래: `ms>0` DelayNode(기존) / `ms<0` **영상 캔버스**(`data-myb-avcanvas`, `pointer-events:none`, `object-fit` 맞춤, 프레임이 쌓이기 전엔 숨김) / `ms==0` 전부 정리.
  `ImageBitmap`은 소비·폐기할 때 반드시 `close()` — `__mybAvSyncInfo().open`이 살아 있는 장수(테스트가 누수 확인). 일시정지·종료·`ms>=0`·DOM 이탈에서 캔버스 제거 + 버퍼 close.
- 자세한 함정·한계: [features/av-sync](features/av-sync.md)

### 1.0.90 — 커버 화면 잘림 · 둥근 카드 · 갤럭시식 폴더 · 틱톡 앱 연결 차단

- **커스텀 창은 폭을 직접 정하지 말 것.** `SheetUi.cardDialog(a, card[, maxDp])`가 폭을 `min(화면폭−32dp, maxDp)`로 잡고 화면 가운데에 띄운다(딤 0.42, 그림자 여백, 키보드가 올라와도 창 안에서 스크롤). 카드는 `SheetUi.card(a, 24~26)`(둥근 모서리·1dp 테두리·그림자·패딩), 버튼은 `SheetUi.buttons`([취소]/[확인] 50:50), 입력은 `SheetUi.input`, 목록은 `SheetUi.listCard`, 확인은 `SheetUi.confirm`·`confirmSite`. 폴드 커버(약 344dp)에서 잘리지 않게 새 창도 반드시 이 틀을 쓸 것(`static_checks.check_ui_cards_1090`).
- **`ShortcutFolderSheet`는 아래 시트가 아니라 가운데 카드**(모서리 26dp, 최대 360dp, `CARD_MAX_DP`). 머리 = 폴더 이름(누르면 이름 수정) + `+`·🎤·⋮·✕ 아이콘 버튼, 본문 = **3열 아이콘 격자**(`cell()`·`i % 3`), 칩으로 전체·홈·폴더 전환. 폭은 `SheetUi.cardDialog(a, card, CARD_MAX_DP)`·`relayout`으로만 잡는다. `SheetUi.head`/`dragToClose`/`cap`은 다른 시트(ToolsSheet·Translate·BrowserMenu)가 아직 쓴다.
- **홈 폴더 타일(1.0.90):** `.icon.dir`(반투명 `--folder`) + `.mini` 2×2(파비콘 최대 4개, 못 받으면 사이트 첫 글자 `b`, 안이 비면 폴더 SVG). 개수 배지는 없앴다 — 파비콘이 곧 내용. `.icon img`가 아니라 `.icon > img`(사이트 타일 전용)이므로 미니 칸 이미지와 섞이지 않는다.
- **`+ 추가` 창(home.html)은 가운데 둥근 카드** — `max-width: 360px`, `margin: auto`, 넣을 곳은 `<select>` 대신 `#fFolderChips`(홈·폴더 칩, 고른 값 `folderPick`).
- **SNS 앱 자동 연결 차단(사용자 요청):** `BrowserWebView.Client.shouldOverrideUrlLoading`에서 `!hasGesture()`이고 (`isSnsHost(view.getUrl())` **또는 `isSnsHost(a.currentUrl)`** 또는 `LinkRouter.isSnsAppLink(u)`)이면 `blockAppJump`로 막고 브라우저에서 계속 본다. `a.currentUrl`을 보는 이유: 홈의 바로가기를 누른 직후엔 `view.getUrl()`이 아직 `home.html`이라 SNS 호스트를 못 알아본다. 또 `lastWebTouch` 10초 유예는 **홈 화면에서는 쓰지 않는다**(`MainActivity.isHome(page)`) — 바로가기 한 번으로 다른 앱이 열리지 않게. `LinkRouter.Pure.isSnsAppLink`(순수 문자열, `tests/LinkRouterCheck.java`)에 틱톡 `snssdk1233`·`tiktok`·`musically`, 인스타 `instagram`, 스레드 `barcelona`·`threads` 스킴과 intent 패키지를 모아 두었다.

### 1.0.89 — 유튜브 광고 자동 새로고침 (새 기능 파일 없이 `AdBlock`에 붙음)

- 넣는 곳: `AdBlock.pageScript(url)` — 광고 차단이 꺼져 있으면 `""`, 유튜브 영상 페이지가 아니면 `Js.AD_HIDE`만, 영상 페이지면 `Js.AD_HIDE + Js.YT_AD_RELOAD + "__mybYtAdReload(true);"`. 유튜브 판단은 `AdBlock.ytVideoPage(url)`(`/watch` + `v=` · `/shorts/…`, 호스트는 `youtube.com`·그 하위만 — `youtu.be`·다른 사이트 제외). 다른 기능이 이 스크립트를 다른 사이트에 넣으면 안 된다(`static_checks.check_yt_ad_reload`가 확인).
- 페이지 안: `app/src/main/assets/js/yt_ad_reload.js` — 0.4초마다 주소의 영상 ID를 보고 광고 표시(`#movie_player.ad-showing`·`.ad-interrupting`·`.ad-showing`·`.ytp-ad-player-overlay`)가 1초 넘게 이어지면 `location.reload()`. 횟수는 `sessionStorage['mybYtAdReload']`(영상 ID별 `{count, lastAt}`, 최대 2번·4초 쿨다운). 자세한 함정은 [features/youtube](features/youtube.md).
- 테스트: `tests/web/test_youtube.py`의 `test_yt_ad_reload`·`_per_video`·`_shorts`·`_guard` (흉내 유튜브 페이지가 새로고침을 몇 번째로 받았는지 `sessionStorage['loads']`로 셈).

### 1.0.88 — 하단 7칸 · 더보기 팝업 · 말로 이동

- 하단: `BrowserBars.build()`의 `View[] items`가 7개. `reader.buildBottomItem()`(읽어주기)·`tools.buildButton()`(도구)은 없앴다 — 다시 넣으면 `static_checks.py`의 '하단 7칸' 검사가 잡는다.
- 더보기: `BrowserMenu.showMenu(View)`가 `PopupWindow` 카드를 `Gravity.BOTTOM | Gravity.END`로 띄운다. 카드 높이는 `measure`로 재서 화면 위 여백에 맞춘다(폴드 커버 화면에서도 안 잘림). 머리 파비콘은 `BrowserWebView.favicon()`.
- 말로 이동: `VoiceCommand`(`REQ_VOICE`=13) — 사전은 `VoiceShortcutAdd.Pure.SITES`를 그대로 쓰고, 메일 세 곳(네이버 `mail.naver.com`·지메일 `mail.google.com`·다음 `mail.daum.net`)을 넣었다. 사이트는 늘 확인 창을 거쳐 이동한다.
- 자세한 구조·함정: [features/menu](features/menu.md) · [features/voice-command](features/voice-command.md) · [features/core](features/core.md)

### 1.0.87 — MainActivity 분리

- 옛 버전(1.0.86 이하)에서 `MainActivity` 안에 있던 것들이 **이름 그대로 다른 파일로 옮겨졌다.** 1.0.86 이하 문서·기억으로 `MainActivity.applyBarMode()`·`setupWebView()`·`applyTheme()` 같은 함수를 찾고 있다면 `BrowserBars`·`BrowserWebView`·`ThemeHelper`에 있다.
- 옮긴 UI 불변식(알약 3모양, 하단 8칸, inset 처리, 알림창 명령)은 `tests/static_checks.py`가 **새 파일에서** 검사한다. 검사 위치를 옛 파일로 되돌리지 말 것.
- 생명주기·페이지 알림 지점(`onResume`·`onPageStarted`·`injectScripts`·`handleBack` 등)에 도우미를 직접 끼워 넣지 말고 `Feature` 알림을 쓸 것 — '기능 연결' 정적 검사가 잡는다.
- `SheetUi`는 여전히 공통 도구이며 MainActivity에 필드로 두지 않는다.

### 1.0.85 — 홈 드래그·겹쳐서 폴더 (저장 로직 위치)

- 화면: `home.html`, 웹 테스트 `tests/web/test_misc.py`의 `test_home_drag`(누르기 450ms·8px·겹침·폴더 제외 규칙).
- 순수 로직: `ShortcutFolderStore.Pure.reorderTop`·`group`·`reorderIn` (+ `tests/ShortcutFolderCheck.java`).
- 저장 입구: `Bridge.reorderDials`·`Bridge.groupDials` — 화면 스레드 밖에서 `saveQuiet`로 저장하고 새 목록 JSON을 돌려줘 홈이 그걸로 다시 그린다.
- 홈에는 **바깥 타일만** 그린다(폴더 안 사이트를 홈에 중복 표시하지 않음). 폴더 안에 폴더를 넣지 않는다. 폴더 타일을 지우면 안의 사이트는 홈으로 내려온다.

### 1.0.83 — 테마 6색 → 2종 (없어진 것)

- **다시 넣지 말 것:** `THEME_COLORS`·`THEME_NAMES`, `Prefs.THEME`(int), `themeColor()`, 메뉴 번호 `H_THEME`·`G_THEME`·`200+i`.
- 새로 생긴 것: `Prefs.UI_THEME`(int) + `MainActivity.UI_LIGHT`(0)·`UI_DARK`(1)·`UI_FOLLOW`(-1, 고른 적 없음 = 휴대폰 다크 모드를 따름), `accent()`·`onAccent()`·`accentSoft()`·`aiAccent()`·`aiSoft()`·`aiOnAccent()`, `BrowserBars.barPill()` + `BarItem.setTint(on, …)`(켜짐 = 옅은 알약 + 1dp 테두리 + 강조색).
- 적용 방식: `attachBaseContext`에서 `uiMode`만 바꾼 Context(`createConfigurationContext`)를 붙여 `values`/`values-night`를 고르고, 테마를 바꾸면 `setUiTheme` → `recreate()` 후 `Prefs.RELOAD_URL`로 보던 페이지를 이어 연다. `applyOverrideConfiguration`은 쓰지 않는다.
- `0xFF222222` 같은 색 상수를 화면 코드에 쓰면 다크 대화상자에서 글자가 사라진다(1.0.83에서 전부 걷어냄. 예외는 영상 위 검은 제어창뿐).

### 1.0.80 — 홈·주소창 구조

- `home.html`은 **`body`의 첫 요소가 `<div class="section">`** 여야 한다. 시계·날짜·인사말(`.top`)·가운데 검색 카드(`.search`)·홈의 검색 입력/AI 버튼을 다시 넣지 말 것 (`check_home`이 검사).
- 상단 막대는 `BrowserBars.applyBarMode()`가 세 모양을 정한다: ① 홈·누르지 않음 = `🔍` 미니 알약 + `⛶` ② 웹페이지 = `[방패·주소·☆·⟳·→]` + `⇊`·`⛶` ③ 주소창을 누름 = 주변 버튼 접고 전체 폭 + `✦ AI` 칩·파란 `→`. 주변 버튼 보임/숨김은 각자 도우미(`AutoScroll.updateButton`·`ShortcutFolderSheet.refreshStar`·`VideoControls.updateFab`·`YouTubeTools.updateShortsButtons`)가 정하고, `applyBarMode`가 그들을 부르는 쪽이다(반대 방향 금지).
- **하단 8칸**(1.0.88에서 7칸): 뒤로·앞으로·홈·읽어주기(🔊)·AI(✦)·번역(文)·도구·더보기(⋮). 칸은 `a.bars.barItem(...)`으로 만들어야 켜짐 알약 표시가 붙는다.

### 1.0.81 / 1.0.82 — 🎤 말로 추가

- 기능은 `VoiceShortcutAdd.java`(`implements Feature`), 안드로이드 없이 도는 단계는 `VoiceShortcutAdd.Pure`(`clean`·`lookup`·`SITES`·`parseDaum`·`plausible`, 확인은 `tests/VoiceShortcutCheck.java`).
- 입구는 홈 그리드의 점선 타일 `.add .voice` → `B.voiceShortcut()` 하나. `+ 추가` 창 안에는 🎤 버튼이 없다(1.0.82에서 제거). 바로가기 시트 맨 위에도 같은 버튼이 있다.
- `AndroidManifest.xml`의 `<queries>` 2줄은 음성 인식기를 찾기 위한 것 — 지우면 인식기가 없는 것으로 보인다.

### 1.0.78 ~ 1.0.82 — 바로가기 그리드

- 1.0.78에서 폭별 4·5·6열이었으나 **1.0.82에서 어느 폭에서나 6열 고정**(`repeat(6, minmax(0, 1fr))`)으로 바뀌었다. 4열/5열 분기를 다시 넣지 말 것. 좁은 폭(`max-width: 639px`)만 패딩 12px·gap 14px 5px·아이콘 46px·이름 11px로 줄인다.
- 미디어 쿼리는 반드시 `<style>` 맨 뒤에 둔다(`.name`·`.stats`가 뒤에 있어 앞에 두면 덮어써진다).
- 폴드에서 화면 높이가 바뀔 때 위가 잘리지 않게 `html { overflow-anchor: none }` + `topAlign()` + 앱 쪽 `BrowserBars.scrollHomeToTop()`을 유지할 것.

### 1.0.86 — 홈 아이콘

- `.icon img` = 100% + `object-fit: cover`로 타일을 꽉 채우고, 파비콘이 뜬 타일은 테마와 무관하게 흰 바탕(`.fav`). 글자 폴백·폴더·`+ 추가`/`말로 추가` 점선 타일은 테마 색 그대로.
- 파비콘은 `sz=128`. 아이콘 크기·6열 그리드는 그대로.
