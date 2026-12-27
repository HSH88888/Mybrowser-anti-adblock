# 더보기 — 우측 하단 팝업 카드 (1.0.88 · 카드 안 전환 1.0.101)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `BrowserMenu.java` — 더보기(⋮) **팝업 카드**(머리·드릴다운 머리·점선 구획·목록 줄·높이 계산·알림) + **메뉴 번호 표**(`M_*`·`ID_*`·`PAGE_*`) + Feature 알림
- `MenuDialogs.java` — **카드 안 목록 내용**(도구·영상·페이지 설정·앱 설정 = `pageBody`) · **고르기 카드**(재생 속도·유튜브 화질·검색엔진·테마·글자 크기) · **안내 카드**(광고 차단·방문기록 지우기) + **`handle(int)`**  
  (**테마 카드**만 1.0.110에서 화이트·다크 아래 `웹페이지 다크 모드 연동` 스위치가 붙은 전용 카드 — `showThemeChoices`)
- `MenuGrid.java` — **바둑판 모양** 첫 화면(2.0.55). 아래 '바둑판 모양' 참고
- `UpdateChecker.java` — 더보기 버전 줄 **`[업데이트 확인]`**(2.0.85) — `HSH88888/update-list`의 `versions.json`에서 이 앱(`id = "my-browser"` · 패키지 `com.hsh.mybrowser.antigravity`)을 백그라운드 스레드로 읽어 견주고, 최신이면 토스트·새 버전이면 변경사항 카드와 `[다운로드]`(시스템 `DownloadManager` → 브라우저 폴백). `Pure`는 안드로이드 없이 돎(`tests/UpdateCheckerCheck.java`). **Feature 아님** — `BrowserMenu`가 들고 쓴다 (`MainActivity` 0줄)
- `MenuLayout.java` — 카드가 화면 어디에·얼마나 크게 뜰지 계산(**순수**, 안드로이드 없음 — `tests/MenuLayoutCheck.java`가 확인)
- `ToolsSheet.java` — 도구 네 가지(읽어주기·번역·AI 질문·자동 스크롤)의 상태(`isOn`)·실행(`run`)·설정 창(`settings`)·요약
- `SheetUi.java` — 둥근 카드 창(`cardDialog` — 폭 화면폭−32dp·최대 380dp)과 그 안의 줄(`cardChoice`·`cardRow`·`section`)
- `ShortcutFolderSheet.java` — '이 페이지 바로가기' 줄이 부르는 곳
- `BrowserWebView.java` — 카드 머리의 파비콘(`favicon()` — `onReceivedIcon`이 채움)
- `SelfCheck.java` — 앱 설정 맨 아래 `자가 점검`(1.0.127)이 여는 결과 카드 — `SelfCheck.show(a)`가 여섯 항목을 확인해 `✓/✕`와 `N/6 통과`로 (`Pure`는 안드로이드 없이 돎 — `tests/SelfCheckCheck.java`). **Feature 아님** (`MainActivity` 0줄)
- `BrowserBars.java` — 하단 더보기 칸 → `a.menu.showMenu(view)`

## 모양 (1.0.101 — 첫 화면은 여덟 줄로 압축)

더보기 버튼 **바로 위 오른쪽**에 뜨는 둥근 카드. `PopupWindow`(폭 = 화면 폭−16dp, 최대 320dp) +
점선 구획 + ScrollView. 바깥을 누르거나 같은 버튼을 다시 누르면 닫힌다 (토글).

```
[파비콘]  페이지 제목                    [공유]
          google.com
──────────────────────────────────────
⛶  주소창 숨김 (전체화면으로 보기)          (홈이면 없음)
· · · · · · · · · · · · · · · · · · ·   ← 점선
🛠  도구 (번역 켬)                      ›   ← 누르면 같은 카드가 '도구' 목록으로
🎬  영상 (1× · 이어보기 켬)              ›
⚙  페이지 설정 (광고 차단 켬 · 휴대폰 버전)  ›
· · · · · · · · · · · · · · · · · · ·
🛡  광고 차단 [켬]
▶  백그라운드 재생 [켬]
· · · · · · · · · · · · · · · · · · ·
⚙  앱 설정 (네이버 · 화이트)             ›
내 브라우저 1.0.N
```

- **머리**: 파비콘(없으면 도메인 첫 글자 원, 홈이면 집 아이콘 + "홈") · 제목(`web.getTitle()`, 44자 자름) ·
  도메인 · 오른쪽 `공유`(지금 주소를 `a.share`). 홈 화면에는 공유 버튼을 두지 않는다(공유할 주소가 없음).
- **토글은 그 자리에서**: `BrowserMenu.toggleRow(id, 아이콘, 제목, 상태, 요약)` — 누르면 `dialogs.handle(id)`로
  바로 켜고 끄고 스위치·요약을 그 자리에서 고친다(팝업을 닫지 않는다). 광고 차단·백그라운드 재생·데스크톱
  사이트·손가락 확대·인스타 모양·쇼츠 자동 넘김·유튜브 이어보기가 이 줄을 쓴다(페이지를 다시 여는 항목은
  `onUrlChanged`가 팝업을 닫을 수 있다 — 정상).
- **버전 줄**은 첫 화면에만 (`내 브라우저 2.0.N-ag`) — 2.0.85부터 옆에 **`업데이트 확인`** 칩이 붙는다. 아래 '업데이트 확인 (2.0.85)' 참고.

## 업데이트 확인 (2.0.85 — 더보기 맨 아래 버전 줄)

사용자 스크린샷: 더보기 첫 화면 맨 아래 `내 브라우저 2.0.82-ag` 줄을 빨갛게 표시하며 "업데이트 확인하기 쉽도록 여기에다 표시하는 건 어떨까?" →
버전 줄을 그대로 눌러 확인하는 자리로 만들었다.

- `BrowserMenu.versionLine()` — `LinearLayout.HORIZONTAL` 가운데 정렬: `내 브라우저 <versionName>` 글자 + **`업데이트 확인`** 칩(`a.accentSoft()` 바탕 · `a.accent()` 글자·테두리, `COMPLEX_UNIT_SP` 11 · 굵게). 줄 전체와 칩 모두 `OnClickListener` — 누르면 `hide()`로 더보기 카드를 닫고 `update.check()`.
- 목록형(`buildMain`)·바둑판형(`MenuGrid.build`) 모두 첫 화면(`PAGE_MAIN`)에서 `render()`가 같은 `versionLine()`을 카드 맨 아래에 붙이므로 두 모양 모두에서 보인다. 하위 목록에서는 숨김(`View.GONE`).
- `UpdateChecker.java` (**Feature 아님** — `BrowserMenu`가 `final UpdateChecker update`로 들고 쓴다, `MainActivity` 0줄):
  - `URL` = `https://raw.githubusercontent.com/HSH88888/update-list/main/versions.json` — 다른 앱들(MyBrowser Upscaling·AI 원탁·FocusPhone)과 같은 공개 목록.
  - `findApp(apps)`: `id = "my-browser"`(예전 이름 `mybrowser-anti`도) 우선, 없으면 `package = "com.hsh.mybrowser.antigravity"`.
  - `check()`: 백그라운드 `Thread`(`update-check`)에서 `HttpURLConnection`(연결 5초·읽기 6초, `User-Agent: MyBrowserAnti`)으로 읽고 `org.json.JSONObject`로 파싱 → 결과는 `a.ui.post`로 화면 스레드로 넘긴다. 화면 스레드에서 인터넷을 기다리지 않는다.
  - 견주기 `Pure.isNewer(remoteCode, localCode, remoteVer, localVer)`: `version_code`가 양쪽 다 있으면 숫자 비교(다르면 그걸로 끝), 같거나 없으면 `compareVersion`이 점·하이픈으로 나뉜 숫자 뭉치를 차례로 견준다(`"2.0.86-ag" > "2.0.85-ag"`).
  - 결과: **최신** → 토스트 `최신 버전입니다 (2.0.85-ag)` · **새 버전** → `SheetUi.cardDialog` 둥근 카드(`새 버전이 있어요` · `새 버전 2.0.86-ag 이 나왔어요 / 지금 설치된 버전: 2.0.85-ag` · `notes`는 카드 안 스크롤(`SheetUi.capCard`) · `[닫기]` `[다운로드]`) · **오류** → 토스트 `확인하지 못했어요 — <까닭>`(`Pure.reason`: 인터넷 없음·시간 초과·HTTP 오류·형식 오류).
  - `[다운로드]`: 시스템 `DownloadManager`로 공용 `Downloads`에 `MyBrowser-Anti-<버전>.apk`(`Pure.fileNameFor`, `apk_url` 끝 이름 우선) 받기 — `VISIBILITY_VISIBLE_NOTIFY_COMPLETED` 알림을 누르면 설치 화면. `DownloadManager`를 못 쓰면 `openUrl(url)`로 브라우저에서 `apk_url`을 연다. manifest에 FileProvider·REQUEST_INSTALL_PACKAGES가 없어(확인) 앱이 직접 설치 인텐트를 띄우지 않고, 이미 있는 `LinkRouter` 다운로드와 같은 시스템 길을 쓴다.
- `BrowserMenu.isOpen()`은 `update.isShowing()`도 보고, `hide()`가 `update.close()`로 결과 카드를 함께 닫는다.
- `ThemeHelper`·`FullscreenBar`·`VideoControls`·`AddressShortcutDrop` 무수정.

## 카드 안 전환 (드릴다운 — 1.0.101)

`도구`·`영상`·`페이지 설정`·`앱 설정`을 누르면 **아래에서 박스 시트가 올라오지 않는다.** 같은 카드에서
머리가 `← 도구  ✕`로 바뀌고 목록만 갈린다(`BrowserMenu.showPage` → `render`).

```
←  도구                              ✕
──────────────────────────────────────
도구
🔊  읽어주기 (지금 페이지 읽기)
文  번역                  [켬]
✦  AI 질문               [끔]
⇊  자동 스크롤            [끔]
⚙  데스크톱 사이트          [끔]
🔤  글자 크기 (이 사이트 120%)   ›   ← 둥근 카드 고르기
도구 설정
文  번역 언어 (색을 칠할 언어 · 색 고르기)  ›
✦  AI 질문 설정 (붙일 말 · 밑줄 색)        ›
⇊  자동 스크롤 속도 (보통)               ›
🔊  읽기 설정 (속도 · 목소리)             ›
```

| 목록 | 내용 |
|---|---|
| `도구` | 읽어주기(누르면 읽기 메뉴) · 번역·AI 질문·자동 스크롤(토글) · 데스크톱 사이트(토글) · 글자 크기 › · **도구 설정**(번역 언어·AI 질문 설정·자동 스크롤 속도·읽기 설정) |
| `영상` | 화질 개선 › · 싱크 조절 › · 재생 속도 › · 백그라운드 재생·쇼츠 자동 넘김·유튜브 이어보기(토글) · 유튜브 화질 › |
| `페이지 설정` | 이 페이지(바로가기 담기/빼기 · 링크 공유 · 링크 복사) · 보기(손가락 확대·인스타 모양·PC 버전 — 토글) |
| `앱 설정` | 검색엔진 › · 테마 ›(화이트·다크 + **웹페이지 다크 모드 연동** 스위치, 1.0.110 — **1.0.114부터 양방향**) · 웹페이지 다크 모드(토글 · 연동 중이면 `· 테마 연동` · 연동 중이면 앱 테마도 함께 바뀌고 카드를 먼저 닫음) · 방문기록·쿠키 지우기(둥근 카드 확인) |

- **뒤로 가기**: `←` 머리와 기기 뒤로 가기(`BrowserMenu.onBack` → `backToMain`)가 첫 화면으로 돌아간다.
  (팝업이 포커스를 가진 동안에는 안드로이드가 뒤로 가기로 팝업 자체를 닫는다 — 둘 다 "한 번에 닫히지 않게"는 아니다.)
- **목록은 `MenuDialogs.pageBody(int)`가 만든다** — 카드 틀(머리·높이·위치·전환)은 `BrowserMenu`,
  내용·창·동작은 `MenuDialogs`. 새 항목은 `pageBody`에 줄을 더하고, 동작은 `handle(int)`(또는 `pick(int)`)에.
- `M_TOOL_SET`(32)·`M_VIDEO`(24)·`M_PAGE`(25)·`M_APP`(26)은 이제 **닫는 번호가 아니라 카드 안 전환 번호**다
  (`BrowserMenu.pageOf` → `PAGE_*`). `MenuDialogs.pick`이 이 번호를 가로채 `menu.showPage(p)`로 넘긴다.

## 고르기·안내 창은 둥근 카드 (1.0.101 — 아래 시트 없음)

- 고르기: `MenuDialogs.showChoices` → `SheetUi.cardDialog(a, card)` (폭 화면폭−32dp · 최대 380dp, 가운데,
  딤 0.42) + `SheetUi.cardChoice`(✓). 목록이 길면 `SheetUi.capCard`가 화면 높이의 76%로 자른다.
  재생 속도·유튜브 화질·검색엔진·글자 크기는 `showChoices`가 이 모양으로 그리고, **테마**는 1.0.110부터
  `showThemeChoices`가 같은 카드에 `화이트 / 다크` 두 칸 + 구분선 + `웹페이지 다크 모드 연동` 스위치(`SheetUi.toggle` +
  `SheetUi.row`)를 직접 그린다 — 스위치는 카드를 닫지 않고 그 자리에서 바뀌고, 화이트·다크를 고르면 카드가 닫힌다
  (연동이 켜져 있으면 `handle(ID_THEME_*)`이 `a.webDark.followTheme(night)`로 웹 다크 모드도 함께 — [web-dark](web-dark.md)).
  1.0.114부터 **양방향** — 반대로 앱 설정의 `웹페이지 다크 모드` 줄로 켜고 끌 때도 연동 중이면 앱 테마가 함께 바뀐다.
  그때는 다시 만들기(recreate)가 걸리므로 `handle(M_WEB_DARK)`이 `a.webDark.willChangeTheme(...)`를 먼저 물어 **카드를 닫고** 바꾼다.
- 안내: 광고 차단(`showShieldDialog`)·방문기록 지우기(`SheetUi.confirm`)도 같은 카드 — **시스템
  `AlertDialog`를 쓰지 않는다**(테마·모서리가 따로 놀지 않게). `M_CLEAR`만 지우기 확인 카드.
- **아래에서 올라오는 박스 시트는 이제 없다** — `SheetUi`의 `column`·`head`·`dialog`·`backdrop`·`cap`·
  `dragToClose`·`choices`는 1.0.101에서 지웠다(1.0.88~1.0.100의 2단 시트). 다시 만들지 말 것:
  `static_checks.py`의 '아래에서 올라오는 박스 시트는 없다'가 잡는다.

## 카드 높이·자리 (1.0.101 — 하단 바를 절대 덮지 않는다)

`MenuLayout` 한 곳에서 계산한다 (`tests/MenuLayoutCheck.java`가 폴드8 전면 커버 344dp·펼친 세로·가로로 확인).

- **아래 끝** = (하단 바 윗변의 실제 화면 y, 하단 바가 내려가 있으면 화면 − 내비 인셋) − **여유 8dp**.
  하단 바 윗변은 `bottomBar.getLocationInWindow`로 잰다(폴드 펴기·⛶로 옮겨진 위치까지 반영). 아직 못 쟀으면
  `MenuLayout.BAR_MIN_DP`(56dp)로 어림하고, 하단 바가 아예 안 보이면(⛶ 전체 페이지) 그 높이를 빼지 않고
  내비게이션 바 위에서 멈춘다.
- **위 끝** = 상태바 아래 **여유 8dp**. 둘 사이가 `popupMaxHeight()`이고, 최소값으로 넘기지 않는다
  (자리가 모자라면 카드가 작아질지언정 하단 바를 덮지 않는다).
- **창 높이는 한 번만** 잡고(`popupMaxHeight`) 카드를 창 **아래에 붙인다**(`FrameLayout` + `gravity BOTTOM`).
  그래서 목록을 바꿔도 창 위치·크기가 흔들리지 않고 카드만 위아래로 는다 — `pop.update`로 창을 옮기지 말 것.
- 카드가 화면보다 길면 목록(ScrollView)만 줄여 다시 잰다(`measure(폭 EXACTLY, 높이 UNSPECIFIED)` →
  `MenuLayout.bodyHeight(maxH, 머리+구분선+버전 높이)` → `AT_MOST`로 다시). 폴드 커버 화면(좁고 낮음)에서
  위가 잘리지 않게 하는 장치 — `WRAP_CONTENT`로 띄우면 화면 밖으로 넘친다.
- 카드 바깥(창 안의 투명한 위쪽)을 누르면 닫힌다 — `holder.setOnClickListener`. 카드는 `setClickable(true)`라
  카드 안을 누른 것이 닫기로 새지 않는다.

## 자가 점검 (1.0.127 — 앱 설정 맨 아래)

`더보기 › 앱 설정` 목록 **맨 아래** `점검` 구획의 `자가 점검` 줄(`M_SELF_CHECK` = 37)을 누르면,
`MenuDialogs.handle`이 `track(SelfCheck.show(a))`로 결과 카드를 띄운다. 줄은 `pick()`을 거쳐 오므로
먼저 더보기 카드가 닫히고(`menu.hide()` → `dialogs.close()`), 결과 카드는 그 뒤 `open` 목록에 담겨
뒤로 가기·페이지 이동·테마 변경·폴드 화면 변경 알림에서 함께 닫힌다.

카드는 `SheetUi.cardDialog` 둥근 카드 하나이고, 위에서부터 제목 · 요약(`N/6 통과`) · 항목 여섯 줄 · `닫기`.
항목은 **카드 안 스크롤**에 담고 `SheetUi.capCard`로 높이를 76%로 자른다 — 폴드 전면을 가로로 돌린 짧은 화면에서도
`닫기` 버튼이 화면 안에 남는다.
항목은 처음에 `· … — 확인하는 중…`(회색)으로 뜨고, 결과가 나오면 `✓`(강조색)·`✕`(빨강) + 이름 + 확인한 내용/사유로
바뀐다(한 줄 `TextView`의 첫 글자만 `Spannable`로 색을 준다 — 새 창·새 레이아웃을 만들지 않는다).

| 항목 | 확인하는 것 | 실패 사유 예 |
|---|---|---|
| 홈 바로가기 · Bridge | `dials` JSON 읽기 · `ShortcutFolderStore.Pure.write` 왕복 개수 · `HomeRestore` 규칙 · `Bridge.getDials()`(홈 = 저장값, 다른 페이지 = `[]`) | 직렬화 뒤 개수가 다름 (3 → 2) |
| 핵심 JS 자산 · 웹뷰 실행 | `assets/js`의 핵심 6개 존재 · `Js`가 읽어 둔 글자 · `WebView.evaluateJavascript` 응답(2.5초) | `video_speed.js 없음` · 웹뷰 응답 없음 (2.5초) |
| 테마 · 웹 다크 모드 연동 | 테마 저장값 범위 · `Prefs.webDark`·`themeLinkWebDark` 읽기 · `WebDarkMode.Pure` 방식 · **저장값 임시 토글 → 즉시 원복** | 웹 다크 설정을 되돌리지 못함 |
| 전체화면 ⛶ 제어 · 복구 | `FullscreenBar.Pure`·`VideoControls.Pure` 규칙 13가지 + `a.overlay`·상·하단 막대 참조 | 유튜브 홈 피드에 비율이 저절로 걸림 |
| JS 가드 충돌 점검 | `assets/js` 전체의 `if (window.__myb…) return;` 이름 겹침 + 지금 페이지의 가드가 제 함수를 남겼는지 | 가드 이름이 겹침 — `__mybQi` |
| 화면 레이아웃 맞춤 | 지금 `widthDp×heightDp` · 화면 구분 · `TopBarFit.fits`(쇼츠 칩 포함) · `SheetUi.cardWidth`가 폭 안에 · 최소 344dp 여유 | 전면(좁은 화면) 344dp — 상단 🌙·⇊·⛶가 잘림 |

- **임시 토글은 저장값만** — `Prefs.WEB_DARK`를 `commit()`으로 뒤집었다가 같은 함수 안에서 `commit()`으로 되돌리고
  두 번 읽어 확인한다. `WebDarkMode.set`·`apply`를 부르지 않으므로 테마 다시 만들기(`recreate`)·페이지 다시 칠하기가 없다.
- **웹뷰 확인은 기다린다** — 카드는 먼저 뜨고, `evaluateJavascript` 응답이 오면 ②·⑤를 채운다.
  2.5초(`Pure.PROBE_TIMEOUT_MS`) 안에 답이 없으면 두 항목을 `웹뷰 응답 없음`으로 마무리한다(이미 채운 항목은 건드리지 않음).
- **화면 구분은 짧은 쪽 600dp 기준** — `전면(좁은 화면)`(세로) / `전면 가로`(접은 채 돌림) / `펼친 세로` / `펼친 가로`.
  화면을 다시 만들지 않는 앱이라 폭은 누를 때 `DisplayMetrics.widthPixels ÷ density`로 잰다.
- **`MainActivity` 0줄** — `Feature`가 아니라서 기능 목록에 넣지 않는다. 앱 설정 줄·`handle` 한 줄만 늘었다.

## 항목 번호 (그대로 유지 — 1.0.101에서 `M_LINK`·`M_READ_MENU`만 없앴다)

`M_ADD_HOME`=1, `M_SHARE`=3, `M_COPY`=4, `M_ADBLOCK`=10, `M_DESKTOP`=12, `M_BGPLAY`=13, `M_IMMERSIVE`=14,
`M_READ_SET`=15, `M_READ`=16, `M_TEXT`=17, `M_SHORTS`=18, `M_YTQ`=19, `M_ENGINE`=20, `M_ZOOM`=21,
`M_VIDEO`=24(카드 전환), `M_PAGE`=25(카드 전환), `M_APP`=26(카드 전환), `M_FX`=27, `M_YT_RESUME`=28,
`M_AVSYNC`=29, `M_THEME`=30(테마 ›), `M_IG_FIT`=31, `M_CLEAR`=40,
`M_TOOL_SET`=32(도구 목록 — 카드 전환) · `M_TR_LANG`=33 · `M_ASK_TAIL`=34 · `M_SCROLL_SPEED`=35,
머리줄 `H_YTQ`=50·`H_ENGINE`=51·`H_THEME`=52·`H_SPEED`=53·`H_VERSION`=54,
검색엔진 100+i, 테마 200(화이트)·201(다크), 글자 크기 300~342, 유튜브 화질 400+i, 재생 속도 500+i.
카드 안 전환은 `PAGE_MAIN`=0 · `PAGE_TOOLS`=1 · `PAGE_VIDEO`=2 · `PAGE_PAGE`=3 · `PAGE_APP`=4.
1.0.101에서 없앤 번호: `M_LINK`(22, 링크 시트 → 페이지 설정 안 줄로), `M_READ_MENU`(23, 읽기 시트 →
읽어주기 줄이 바로 `reader.showReadMenu()`).

## 함정·설계 메모

- **처리는 `MenuDialogs.handle(int id)` 한 곳** (1.0.97에서 이 파일에서 옮겼다 — `BrowserMenu.handle`은 없다).
  줄을 추가할 때는 목록(`buildMain`/`pageBody`) → `dialogs.pick(M_XXX)`(카드 전환·창·동작) 또는
  `menu.toggleRow(...)`(그 자리 토글)로 이어진다. `BrowserMenu.onMenuItem(MenuItem)`은 남아 있지만 부르는 곳은 없다.
- **번호(`M_*`·`ID_*`·`TEXT_ZOOMS`·`PAGE_*`)는 `BrowserMenu` 한 곳**에 있다. `MenuDialogs`는 `BrowserMenu.M_THEME`처럼
  이름을 붙여 쓴다 — 번호를 옮기지 말 것.
- **`pick()`의 두 갈래**: 목록 페이지면 `menu.showPage(p)`(팝업 유지), 나머지는 `menu.hide()` 뒤 `handle(id)`.
  `M_VIDEO`·`M_PAGE`·`M_APP`·`M_TOOL_SET`에 `handle`의 case를 만들지 말 것(영원히 닿지 않는다).
- 떠 있는 카드(고르기·안내)는 `MenuDialogs.open` 목록에 담고 **`BrowserMenu.hide()` 하나**가 팝업을 닫으며
  `dialogs.close()`로 한꺼번에 닫는다(`Feature.onBack()`·페이지 이동·테마 변경·폴드 화면 변경 알림이 모두 이 한 곳을 부른다).
  `isOpen()`은 팝업 + 카드 둘 다 본다.
- **머리·목록이 낡지 않게**: `onUrlChanged`·`onScreenChanged`·`onThemeChanged`에서 팝업을 닫는다. 페이지가
  바뀌었는데 옛 제목이 남아 있으면 안 된다.
- 칸의 색은 `a.color(R.color.*)`·`a.accent()`만 (1.0.83 규칙). 점선은 `BrowserMenu.DottedLine`(DashPathEffect) — 실선은 `solidLine()`.
- 테마(화이트·다크)를 바꾸면 `setUiTheme` → `recreate()`로 화면을 다시 만들어 `values`/`values-night` 자원을 새로 읽는다
  (보던 페이지는 `Prefs.RELOAD_URL`로 이어 연다). 색 6가지는 1.0.83에서 없앴다 — `H_THEME`·`200+i` 번호를 다시 넣지 말 것.
- **앱 버전 줄:** `내 브라우저 1.0.N` — `PackageManager`의 versionName(= build.gradle `"1.0." + runNumber`).
  `versionName()`은 `BrowserMenu`에 있고 `MenuDialogs`는 `menu.versionName()`으로 부른다.
- 카드를 여는 버튼은 하단 `더보기`(⋮) 하나. `showMenu(View anchor)`의 인자는 버튼 리스너 모양 때문에 유지하지만
  위치는 `a.bottomBar`·`a.sysInsets`·`MenuLayout`로 잡는다.
- **폴드 커버(약 344dp) 잘림**: 카드 폭은 `popupWidth()`(최대 320dp)를, 카드 창은 `SheetUi.cardDialog`(최대 380dp)를 쓴다.
  직접 폭을 정하지 말 것.
- `도구`·`영상`·`페이지 설정`·`앱 설정` 목록은 카드 안에서 스크롤된다 — 항목을 늘려도 화면에 다 들어간다.

## 바둑판 모양 (2.0.55 — 기본)

- 사용자 요청: "더보기를 눌렀을 때 바둑판처럼 전체가 다 보이게". **겉모습만 바꾸고 기능은 그대로, 고를 수 있게.**
- `BrowserMenu.render`가 첫 화면(`PAGE_MAIN`)이고 `Prefs.menuGrid`(기본 켬)이면 `buildMain()` 대신 `MenuGrid.build(home, cols)`.
  머리(제목·도메인·공유)는 그대로 고정, 칸 영역은 같은 ScrollView 안 → 길면 위아래로 밀어 본다(스크롤한 손가락은 ScrollView가 가로채 칸이 눌리지 않음).
- 구역: 자주 쓰는 것(전체화면 보기·광고 차단·백그라운드 재생·링크 공유) · 도구(읽어주기·번역·AI 질문·자동 스크롤·확장 기능·번역 언어·AI 질문 설정·스크롤 속도·읽기 설정) ·
  영상(재생 속도·유튜브 화질·영상 효과·소리 맞춤·이어보기·쇼츠 넘김·광고 감지 알림) · 1.0.5에서 첫 영상 새로고침 칸 제거 · 페이지(바로가기 담기/빼기·링크 복사·글자 크기·PC 버전·손가락 확대·인스타 휴대폰 모양) ·
  (2.0.66: 인스타 칸들은 인스타그램을 볼 때만 보이는 '인스타그램' 구역으로 — 영상 전체 보이기·펼쳐도 휴대폰 모양·돋보기 1:1 · 2.0.56: 페이지 구역에 `인스타 돋보기 1:1` 칸 추가 · 2.0.61: 영상 구역에 `화질 필터` 칸) · 앱 설정(검색엔진·테마·웹 다크·바 숨기기·전체화면 바 숨기기·기록 지우기·자가 점검·더보기 모양). 홈에서는 페이지 전용 칸(전체화면·공유·바로가기·복사)을 뺀다(목록과 같음).
- **동작은 목록과 한 곳:** 토글 칸 = `dialogs.handle(id)`(카드를 연 채 모든 칸을 다시 칠함), 고르기 칸 = `dialogs.pick(id)` 또는 `show*Choices()`(카드를 닫고 연다), 도구 = `a.tools.run`.
  새 항목을 목록에 넣으면 **바둑판(`MenuGrid.build`)에도 한 칸** 넣을 것 — 안 넣으면 바둑판에서만 안 보인다.
- **2.0.65 (사용자 제보 — 스크린샷 45951):** ① **모든 칸 같은 높이**(`TILE_H_DP = 88`, 값 글씨·두 줄 이름 유무로 들쭉날쭉하던 것) ② 창을 여는 칸도 켜져 있으면 켜짐 색(`openOn`): 화질 필터(고른 필터 이름)·색감 조절·싱크 조절(+120ms)·읽어주기(읽는 중)·재생 속도(1×가 아니면)·글자 크기(100%가 아니면) ③ 칸 이름은 짧게("색감 조절"·"싱크 조절" — 메뉴 제목 `menuTitle` 통째로 넣지 말 것) ④ 글자 크기 값은 "120%"만(`textZoomPercent` — 사이트 이름까지 넣으면 "youtube.co…"로 잘림). 토글 칸의 켜짐 값은 목록 `toggleRow`와 같은 설정을 읽는지 하나씩 대조함.
- 칸 수·폭: `MenuLayout.gridColumns(창 폭 dp)` <480 → 4칸 · <780 → 6칸 · 그 위 8칸, `gridCardWidthDp` = min(4칸 380 / 6칸 560 / 8칸 760, 화면−16), 최소 220.
  폴드를 접고 펴면 `onScreenChanged`가 카드를 닫으므로 다시 열 때 새로 잰다.
- 목록으로 돌아가기: 바둑판 `앱 설정 › 더보기 모양` 칸 또는 목록 `앱 설정 › 더보기 바둑판 모양` 스위치(`M_MENU_GRID = 43`) → 값을 뒤집고 `menu.reopen()`으로 새 모양·새 폭으로 다시 연다.

