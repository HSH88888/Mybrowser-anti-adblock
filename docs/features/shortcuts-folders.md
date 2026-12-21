# 바로가기 + 폴더 (shortcuts-folders)

## 관련 파일

- `app/src/main/java/com/hsh/mybrowser/ShortcutFolderStore.java` — 저장·조회 + 순수 로직(`Pure`)
- `app/src/main/java/com/hsh/mybrowser/ShortcutFolderSheet.java` — ☆ 버튼 + **화면 가운데 폴더 팝업 카드**(1.0.90) (`implements Feature`)
- `app/src/main/java/com/hsh/mybrowser/AddressShortcutDrop.java` — **주소창 즐겨찾기 드롭다운**(2.0.82) (`implements Feature`), `tests/AddressShortcutDropCheck.java`
- `app/src/main/java/com/hsh/mybrowser/SheetUi.java` — 시트·줄·**둥근 카드 창**(`card()`·`cardDialog()`·`buttons()`·`badge()`·`listCard()`·`inputCard()`) 공통 모양 (기능 아님, 필드로 두지 말 것)
- `app/src/main/java/com/hsh/mybrowser/VoiceShortcutAdd.java` — 🎤 말로 추가 (시트 맨 위 줄 · 홈 그리드 `말로 추가` 타일) → [voice-shortcut](voice-shortcut.md)
- `app/src/main/assets/home.html` — 바로가기 타일·폴더 타일·추가 시트
- `app/src/main/java/com/hsh/mybrowser/Bridge.java` — `getDials` · `saveDials` · `reorderDials`·`groupDials`(저장 실패 시 `""`, 1.0.129) · `openShortcutFolder` · `openShortcuts`
- `app/src/main/java/com/hsh/mybrowser/Prefs.java` — `DIALS`, `DIALS_BROKEN`, `SHORTCUT_STAR_FOLDER`
- `tests/ShortcutFolderCheck.java` — `Pure` 확인 (안드로이드 없이 돎)
- `docs/features/core.md` — 상단 주소창 구성

## 왜 북마크를 따로 만들지 않았나

사용자 요청: "북마크를 따로 만들지 말고 바로가기를 북마크 기능으로 쓰면 어떨까? 바로가기에 디렉토리 기능을 만들면 따로 북마크가 필요없을 것 같은데."

그래서 홈 화면 바로가기(`dials`)에 **폴더** 개념만 더했다. 저장 키를 새로 만들지 않았으므로 예전 바로가기가 그대로 살아 있고, 홈의 타일과 브라우저의 ☆이 같은 데이터를 본다.

## 저장 형식 (SharedPreferences `settings` → `dials`)

JSON 배열 하나. 예전 항목(`{"n","u"}`)은 손대지 않고 그대로 읽는다.

```json
[
  {"n":"읽을거리","t":"folder"},
  {"n":"네이버","u":"https://m.naver.com"},
  {"n":"GitHub","u":"https://github.com","f":"읽을거리"}
]
```

| 키 | 뜻 |
|---|---|
| `n` | 이름 (빈 값이면 사이트는 호스트) |
| `u` | 주소 (폴더 항목에는 없음) |
| `t` | `"folder"` 이면 폴더 항목 (홈에 타일로 놓임) |
| `f` | 그 사이트가 들어 있는 폴더 이름 (없으면 홈) |

- 읽기는 `org.json`, 쓰기는 `Pure.write()` (직접 만든 이스케이프 — 따옴표·역슬래시·줄바꿈 확인됨).
- 읽다가 깨진 값이면 원본을 `dialsBroken`에 복사하고 기본 바로가기(8개)로 시작한다 — 앱이 죽지 않고, 목록을 통째로 지우지 않는다.
- 정리(`Pure.clean`): 없는 폴더를 가리키는 항목은 홈으로 내리고, 같은 주소는 하나만, 같은 이름 폴더는 하나만 남긴다.
- **폴더를 지워도 안의 사이트는 지우지 않고 홈으로 내린다.**

## 동작

| 하는 일 | 어떻게 |
|---|---|
| 페이지 담기/빼기 | 주소창의 ☆ (담을 곳: 마지막에 쓴 폴더, 없으면 홈) — `Prefs.SHORTCUT_STAR_FOLDER` |
| 목록 열기 | ☆ 길게 누르기, 홈의 폴더 타일, 더보기 › 페이지 설정의 '이 페이지 바로가기' |
| 폴더 열기/닫기 | 홈의 폴더 타일 → 그 폴더가 골라진 카드. ✕·바깥을 누르거나 뒤로 가기로 닫기 |
| 말로 추가 | 홈 그리드의 `🎤 말로 추가` 타일(`+ 추가` 바로 옆) 또는 시트 맨 위 `🎤 말로 추가` — 말한 이름을 찾아 지금 고른 곳(홈/폴더)에 담음 (`VoiceShortcutAdd`) |
| 폴더 만들기 | 시트의 `+ 폴더` 칩 또는 폴더 관리 — 이름 20자, 같은 이름 금지 |
| 사이트 옮기기 | 시트의 행 ⋮ → 폴더로 옮기기 (홈 ↔ 폴더) |
| 폴더 이름 바꾸기·삭제 | 폴더 안에서 '폴더 관리' 줄 |
| 홈 타일 다시 그리기 | 저장 뒤 `window.refreshDials()` (홈이 열려 있을 때만) |

시트의 필터: `""` = 홈, `ALL` = 전체, 그 밖 = 폴더 이름 (`ShortcutFolderSheet.ALL`).

## 1.0.90 — 폴더 팝업 카드 · 홈 폴더 타일 (갤럭시·삼성 홈 스타일)

사용자 요청: "갤럭시 홈 폴더처럼 3×3 아이콘 격자로 보여 줘. 지금은 아래에서 올라오는 목록이라
폴드 커버 화면에서 잘리고 촌스럽다." + "홈의 폴더 타일도 안에 든 사이트 파비콘이 보이는 네모로."

### 열린 폴더 = 화면 가운데 둥근 카드 (`ShortcutFolderSheet`)

| 부분 | 내용 |
|---|---|
| 창 | `SheetUi.cardDialog(a, card, CARD_MAX_DP)` — **폭 `min(화면폭−32dp, 360dp)`**, 화면 가운데, 모서리 26dp, 배경 딤. 아래에서 올라오던 세로 목록 시트는 없앴다 |
| 머리 | 폴더 이름(굵게, **누르면 바로 이름 고치기**) + `+`(이 폴더에 추가)·🎤(말로 추가)·⋮(폴더 관리: 이름 바꾸기·삭제)·✕(닫기) — 아이콘 버튼 36dp |
| 칩 | 머리 아래 `전체 · 홈 · 폴더들 · + 폴더` (가로 스크롤). 폴더가 여러 개면 여기서 바꿔 본다 |
| 본문 | **3열 아이콘 격자** — 홈과 같은 둥근 아이콘(52dp, 파비콘 못 받으면 첫 글자) + 이름. 누르면 열기(폴더면 들어가기), **길게 누르면 ⋮ 메뉴**(이름 고치기·위/아래로 이동·홈으로 꺼내기·폴더로 옮기기·삭제) |
| 스크롤 | `SheetUi.capCard`가 카드 안 목록을 화면 높이의 76%로 묶는다(넘치면 카드 안에서 스크롤). 폴드를 펴고 접으면 `onScreenChanged`가 `SheetUi.relayout` + `capCard` |
| 아래 | 지금 페이지 담기/빼기 줄 (페이지를 보고 있을 때만) |

- 모든 작은 창(이름 고치기·새 폴더·폴더로 옮기기·삭제 확인·폴더에 추가)도 같은 둥근 카드(`SheetUi.inputCard`·`listCard`·`confirm`)다 — 시스템 `AlertDialog`는 이 파일에서 없앴다.
- `+`(이 폴더에 추가)는 이름·주소 두 칸 카드로 담는다(주소는 `VoiceShortcutAdd.Pure.fullUrl`로 검사).
- 폭을 직접 정하지 말 것. 새 창을 만들 때도 `SheetUi.cardDialog`를 쓸 것 (`static_checks.check_ui_cards_1090`).

### 홈의 폴더 타일 (`home.html`)

- 단색 회색 폴더 아이콘 → **반투명 둥근 네모**(`.icon.dir`, `--folder`) 안에 **안의 사이트 파비콘 최대 4개(2×2 미니 격자 `.mini`)**. 타일 크기(54px, 좁은 폭 46px)·6열 그리드는 그대로.
- 파비콘을 못 받으면 그 칸에 사이트 첫 글자(`b`)가 남는다(칸이 비지 않게). 안이 빈 폴더는 폴더 모양 SVG.
- **개수 배지(`.count`)는 없앴다** — 파비콘이 곧 내용이라 겹쳐 보이기만 했다(1.0.82~1.0.89의 배지 검사는 파비콘 칸 검사로 바뀜).
- `.icon img`가 아니라 **`.icon > img`** (사이트 타일 전용) — 미니 칸 이미지와 규칙이 섞이지 않게.

### `+ 추가` 카드 (`home.html`)

- 아래에서 올라오던 시트 → **화면 가운데 둥근 카드**(`max-width: 360px`, 모서리 24px, 테두리·그림자, `margin: auto`).
- 넣을 곳은 `<select>` 대신 **폴더 칩**(`#fFolderChips` — 홈·폴더들, 고른 값은 JS `folderPick`). [취소]/[추가]는 50:50 둥근 버튼.
- 키보드가 올라와 화면이 짧아져도 카드가 넘치지 않고 **창이 스크롤**돼 맨 위(제목·이름 칸)가 잘리지 않는다(`overflow-y: auto` + `margin: auto`). 360×260에서도 제목이 0~60px 안에 보이는 것을 웹 테스트가 확인한다.

## 홈에서 끌어 옮기기 · 겹쳐서 폴더 (1.0.85)

사용자 요청: "삼성 인터넷 브라우저처럼 이동하거나, 안드로이드 앱처럼 다른 항목에 넣어서 그룹을 만들어 주는 기능".
편집(`완료`)에서 `-` 삭제만 되던 것을 HTML5 Pointer 이벤트로 넓혔다. **화면(따라다니는 복제·놓을 곳 표시)은
`home.html`, 저장·검증은 `ShortcutFolderStore.Pure`, 그 사이는 `Bridge`가 잇는다.**

| 하는 일 | 어떻게 |
|---|---|
| 끌기 시작 | 편집 모드(`완료`)에서는 타일을 8px 넘게 움직이면 바로 / 평소에는 **450ms 꾹 누르기**. 450ms 전에 8px 넘게 움직이면 스크롤·탭으로 보고 취소 |
| 끌기 표시 | 원래 타일은 30%로 남고(빈 자리), 복제(`.tile.ghost`, 1.08배·그림자)가 손가락을 따라옴. 진입 시 `navigator.vibrate(8)`(권한 없으면 조용히 무시) |
| 놓을 자리 | 가장 가까운 칸의 왼쪽/오른쪽에 세로 막대(`.ins-before`/`.ins-after`) — 칸을 밀지 않아 손가락 밑에서 타일이 튀지 않음 |
| 겹쳐 놓기 | 사이트를 다른 **홈 사이트 아이콘 가운데**(중심에서 아이콘 폭의 0.5 이내)에 놓으면 `.drop-group`(링) → 새 폴더 / **폴더 타일 가운데**면 `.drop-into` → 그 폴더에 넣기. 사이트끼리 묶으면 아래 한 줄 안내(`#toast`) — "'폴더' 폴더로 묶었어요" |
| 폴더는 겹쳐 놓기 없음 | 끄는 타일이 폴더면 대상 표시를 아예 만들지 않음(순서 이동만) → 폴더 안에 폴더 금지 |
| 저장 | `B.reorderDials(fromKey, at)` · `B.groupDials(fromKey, ontoKey)` → 자바가 `Pure.reorderTop`/`Pure.group`으로 새 목록을 만들어 `store.saveQuiet` 후 **새 JSON을 돌려줌** — 홈 JS가 그걸로 다시 그림. **저장이 실패하면(commit false) `""`** — 성공한 척 목록을 주지 않는다 (1.0.129) |
| 끌기 제외 | `-` 삭제 버튼(`closest('.del')`), `+ 추가`·`말로 추가` 타일, 폴더 안 사이트(홈에 안 보임) |

- 타일 키: **폴더는 `folder:이름`, 사이트는 주소** (`home.html`의 `dataset.key` ↔ `Pure.sameTile` — 주소는 `Pure.key`로 느슨하게 비교).
- `Pure.reorderTop`은 홈 타일 자리만 바꾸고 **폴더 안 항목의 배열 자리는 그대로** 둔다(폴더 안 순서가 흔들리지 않게).
- `Pure.group`의 새 폴더 이름: `폴더`, 이미 있으면 `폴더 2`, `폴더 3` … (20자 이내, 사용자가 시트에서 이름을 바꿀 수 있음). 폴더 타일은 **놓은 사이트 자리**에 생긴다.
- 폴더 안 관리(시트): 행 ⋮ → `이름 고치기` · `위로 이동`/`아래로 이동`(있을 때만 보임, `Pure.reorderIn`) · `홈으로 꺼내기` · `폴더로 옮기기` · `삭제`.
- 항목이 1개만 남거나 0개가 되어도 **폴더는 그대로 둔다**(예전 규칙 — 빈 폴더는 홈에 타일로 남고 시트가 안내 문구를 보여 줌). 폴더를 지우면 안의 사이트는 홈으로 내려온다(홈에서 `-`로 지울 때도 같다 — home.html이 `f`를 떼어 냄).

## 홈 아이콘을 타일에 꽉 채우기 (1.0.86)

사용자 요청: 둥근 네모 안에 파비콘이 여백을 두고 작게 들어가 있던 것을 **"그냥 확대"** — 삼성 인터넷 브라우저와 같은 모양.

| 하는 일 | 어떻게 |
|---|---|
| 꽉 채우기 | `.icon`은 `padding: 0`·`overflow: hidden` 그대로, `.icon img`를 `width/height: 100%`·`inset: 0`·`object-fit: cover` (예전 26px/22px 고정 → 폭별로 따로 줄이던 규칙도 없앰) |
| 파비콘 바탕 | 파비콘이 뜬 타일에만 `.fav` 클래스를 붙여 바탕을 **늘 흰색(`#FFFFFF`)**으로 — 다크 테마에서 투명·흰 바탕 파비콘(구글·유튜브·DVDPrime 등)이 어두운 바닥에 묻히지 않게. 꽉 차는 컬러 아이콘은 그림이 바탕을 100% 덮어 흰색이 안 보임 |
| 그대로 두는 것 | 글자 폴백 타일(`--tile`), 폴더 타일(`--tile`), `+ 추가`·`말로 추가` 점선 타일(투명), 아이콘 크기(54px / 좁은 폭 46px)·6열·`border-radius`(16px·14px ≈ 30%) |
| 원본 크기 | `sz=64` → **`sz=128`** (54px을 채우며 화면 밀도 2~3배에서도 선명하게) |

- 바탕은 CSS 클래스로만 바꾼다 — 예전처럼 `icon.style.background`를 인라인으로 넣으면 다시 그릴 때 우선순위가 엉킨다.
- 파비콘이 실패하면 `img`를 지우고 `.fav`도 안 붙으므로 **글자 폴백 타일은 테마 바탕 그대로** 남는다.
- 확인: `tests/web/test_misc.py`의 `test_home` — 여백 0·이미지가 타일과 같은 크기·모서리부터 채움·`object-fit: cover`·이름 글자 위치·`.fav`는 흰 바탕·폴백/점선 타일은 테마 바탕·`sz=128`.

## 앱을 다시 열어도 홈 바로가기가 그대로 (1.0.113)

증상(사용자 제보 45544): 앱을 다시 열면 홈이 **텅 빈 화면** — 바로가기가 하나도 안 보이고 `+ 추가`·`말로 추가`만 남았다. 앱을 나갔다 들어오거나 테마를 바꿔 화면을 다시 만들 때 생겼다.

- **원인:** 홈(`home.html`)은 첫 스크립트에서 `Bridge.getDials()`를 부르고, 그 함수는 `MainActivity.isHome(a.currentUrl)`일 때만 바로가기를 돌려준다(웹사이트가 설정을 못 읽게 하는 그물). 그런데 `web.restoreState(savedInstanceState)`로 홈을 복원하거나 `Prefs.RELOAD_URL`로 홈을 다시 열면 **웹뷰 페이지가 먼저 뜨고 `currentUrl`은 아직 `""`** — 그 순간의 `getDials()`가 `[]`라 빈 그리드가 그려졌다.
- **고침 ① 순서 맞추기 (MainActivity.onCreate):** 복원 직후 `currentUrl = HomeRestore.adopt(web.getUrl(), currentUrl)`로 복원된 주소를 곧바로 채택하고(홈이면 `bars.updateUrlBar`·`updateNav`로 상단 바도 홈 모양), `RELOAD_URL`이 홈이면 `HomeRestore.reopenHome(again)` → `bars.goHome()`(그 전에 `currentUrl = again`).
- **고침 ② 두 번째 그물 (BrowserWebView.onPageFinished):** 홈이면 `a.currentUrl = url`을 다시 맞추고 `HomeRestore.REDRAW_JS`(`if(window.refreshDials&&!document.querySelector('#grid .tile:not(.add)'))refreshDials();`)를 보낸다 — 복원·캐시로 페이지가 되살아나 `onPageStarted`가 안 왔어도 채워지고, **이미 타일이 그려진 홈은 다시 그리지 않아** 편집·끌기 중인 화면을 건드리지 않는다.
- 확인: `tests/HomeRestoreCheck.java`(adopt·reopenHome·REDRAW_JS), `test_misc.py`의 `test_home_dials_restore_1113`(currentUrl이 빈 동안 `[]`로 빈 화면이 되는 것을 그대로 재현한 뒤 다시 그리기로 채워짐), `static_checks.py`의 `check_home_dials_restore_1113`.
- **함정:** `Bridge.getDials`의 `isHome` 그물은 그대로 둔다(웹사이트가 바로가기 목록을 읽지 못하게 하는 보호). 새로 홈을 여는 곳을 만들면 **페이지를 열기 전에 `currentUrl`을 먼저 맞출 것**.

## 홈에서는 웹뷰 길게 누르기 메뉴를 띄우지 않는다 (1.0.93)

타일을 꾹 눌러 끌어 옮기는 화면인데, 웹뷰가 길게 누르기에 자기 메뉴("구글 렌즈로 검색 / 이미지 저장 / 이미지 주소 복사 / 이미지만 크게 보기")를 띄워 끌기를 끊었다. 지금은 홈(assets 화면)에서 메뉴를 아예 열지 않는다.

- 판단: `HomePress.hidesLongPressMenu(웹뷰 주소, a.currentUrl)` (`MainActivity.isHome`도 `HomePress.isAsset`에 위임 — 규칙 한 곳).
- 그물 두 개: `BrowserWebView.BgWebView.showContextMenu()`가 홈이면 `false`(super 안 부름), `BrowserWebView.onCreateContextMenu`가 홈이면 `menu.clear()` 후 반환.
- **`setOnLongClickListener`는 달지 말 것** — `false`면 웹뷰 기본 메뉴가 이어지고, `true`면 페이지로 취소(cancel)가 가서 끌기가 500ms쯤에 끊긴다.
- 타일 그림은 `.icon img`에 `pointer-events: none`·`-webkit-user-drag: none`·`-webkit-touch-callout: none`(그림이 이벤트를 직접 받지 않게). 타일의 `contextmenu`는 계속 `preventDefault`.
- 확인: `tests/HomePressCheck.java`, `test_misc.py`의 `test_home_long_press_1093`·`static_checks.py`의 `check_home_long_press_1093`.

## 함정

- **`home.html`이 `dials`를 통째로 다시 쓴다.** 편집(추가·삭제) 때 JSON.parse 한 배열을 그대로 저장하므로 `t`·`f` 키가 보존된다 — home.html에서 타일을 만들 때 두 키를 **지우지 말 것**. 홈에 그리는 건 `!d.f`인 바깥 타일만(`render`).
- **끌기 저장은 `Bridge`(화면 스레드 아님)에서 한다** → `store.save()`가 아니라 `store.saveQuiet()` (save는 `refreshHome()`으로 `evaluateJavascript`를 부르는데 화면 스레드가 아니면 안 된다). 저장 뒤 화면은 돌려준 JSON으로 JS가 다시 그린다.
- **1.0.129 — 저장 실패를 성공처럼 알리지 않는다:** `saveQuiet`은 `commit()`의 true/false를 돌려준다. 예전에는 결과를 보지 않고 새 목록 JSON을 돌려줘, 디스크·저장 오류 때 **화면만 바뀌고 저장은 안 된** 상태가 됐다(앱을 다시 열면 원래대로). 이제 `if (!a.shortcuts.store.saveQuiet(next)) return "";` — home.html은 `""`를 받으면 저장이 안 된 것으로 보고 지금 모습을 그대로 다시 그린다(기존 규약). `tests/ShortcutFolderCheck`가 저장 형식(순서·이름)과 두 번 써도 같은 JSON임을 확인하고, `static_checks.check_dials_save_129`가 두 함수의 실패 처리를 본다.
- **끌기 조건을 만지면 테스트도 함께**: `tests/web/test_misc.py`의 `test_home_drag`(450ms·8px·겹침 0.5·폴더 제외·`-`/`+ 추가`/`말로 추가` 제외)와 `tests/static_checks.py`의 '바로가기 끌기' 검사, `tests/ShortcutFolderCheck.java`(reorderTop·group·reorderIn).
- `Pure`에는 안드로이드 import 금지 (`tests/ShortcutFolderCheck.java`가 JDK로 돌림 — `CLAUDE.md` 함정).
- 별 버튼은 `BrowserBars.build()`에서 알약 안에 붙인다. 알림 지점(`onPageStarted` 등)에서 `shortcuts.`를 직접 부르지 말 것 — `static_checks.py`의 '기능 연결' 검사가 잡는다.
- `features` 목록에서 `tools` → `shortcuts` → `menu` 순서 = 뒤로 가기로 시트를 닫는 우선순위. 바꾸면 겹쳐 열린 창이 엉뚱하게 닫힌다.
- ☆은 홈 화면에서 숨긴다(`isHome`).
- ☆ 색: 담긴 페이지는 `a.accent()`(화이트·다크 각각 잘 보이는 파랑), 아니면 `on_surface_variant`. 색이 하나로 통일된 1.0.83 뒤로는 대비 문제가 생기지 않는다.

## 주소창 즐겨찾기 드롭다운 (2.0.82 — 삼성 인터넷 스타일)

사용자 요청: 주소창을 누르면 바로 아래에 즐겨찾기(바로가기)가 내려오고, **개수 제한 없이 1,000개 이상도 부드럽게** 스크롤.

| 부분 | 내용 |
|---|---|
| 파일 | `AddressShortcutDrop.java` (`implements Feature`, 독립 모듈) — `MainActivity` 필드·`features` 한 줄(`shortcuts` 바로 뒤) + `BrowserBars`의 포커스/텍스트 변경 훅 두 줄만 연결. `ThemeHelper`·`FullscreenBar`·`VideoControls` 무수정 |
| 여는 곳 | `a.rootView` 위에 얹는 겹침 뷰(스크림 + 둥근 카드). Dialog가 아님 — Dialog는 주소창 입력 포커스·키보드를 빼앗는다. 컨테이너 위를 `topBar` 아래로 잘라 주소창은 그대로 만질 수 있다 |
| 격자 | 안드로이드 기본 `GridView` + ViewHolder 재활용(외부 라이브러리 없음). 열 수 `Pure.columns(widthDp)` — 폰 세로 4~5열(360dp 미만 4), 600dp 이상 6~8열(780·960 경계). 높이 `Pure.maxPanelHeight()` = 가용 높이의 66%, 넘치면 격자 안에서 스크롤(`Pure.gridHeight`). 키보드가 올라와 root가 줄면 `OnLayoutChangeListener`가 높이를 다시 맞춘다 |
| 아이콘 | `SheetUi`의 파비콘 캐시·실패 기록을 공유(`cachedIcon`·`fetchIconFor`·`rememberIcon`·`markIconFailed`·`iconRecentlyFailed`). 재활용 칸에는 `fav.setTag(host)` — 늦게 온 그림은 태그가 다르면 버린다. 못 받으면 첫 글자 배지 |
| 필터 | 포커스 직후 `baseline`(URL 전체 선택 상태) 그대로면 전체 목록(`queryFor` → "") → 글자가 바뀌면 실시간 필터(이름·주소·호스트, 대소문자 무시, 폴더 안까지). 보여 줄 것이 0개면 패널만 숨고(계속 타이핑 가능) 다시 맞으면 내려온다 |
| 폴더 | 홈 타일에는 폴더 타일도 섞여 나온다. 폴더를 누르면 그 안의 바로가기만(`view(all, folder, "")`), 머리의 `← 전체`로 돌아옴. 검색 중에는 폴더 타일을 뺀다 |
| 조작 | 바로가기 탭 = `loadUrl` + 패널 닫힘 + `clearFocus`·키보드 내림. 아래 `+ 현재 페이지 추가`(홈이 아니고 안 담겼을 때만) · `편집`(→ 격자 그대로 편집 모드, 2.0.83). 바깥 스크림 탭·뒤로 가기(`onBack`, `BackOrder.PANEL`)는 드롭다운만 닫힘 |
| 칸 높이·제목 (2.0.83) | 칸 높이 `ROW_H_DP` **104dp** (위 패딩 8 + 아이콘 46 + 간격 5 + 이름 두 줄 `NAME_H_DP` 32 + 아래 패딩 4 = 95dp + 여유). 이름은 `COMPLEX_UNIT_DIP` 11.5로 고정 — 시스템 글자 크기(`sp`)를 따라 커지면 두 줄 제목 아래가 잘렸다. `includeFontPadding(false)`·2줄 말줄임 유지. `Pure.gridHeight`는 줄 사이 간격(rows−1)과 격자 위아래 패딩 `GRID_PAD_DP`(2dp×2)을 함께 센다 |
| 편집 모드 (2.0.83) | `편집`을 누르면 `editMode = true` — 기존 `ShortcutFolderSheet`로 넘어가지 않고 이 격자 그대로 편집한다. 제목 `즐겨찾기 편집`(폴더 안이면 `폴더명 · 편집`), 버튼은 `완료`, `+ 현재 페이지 추가`는 숨김. 각 셀 아이콘 오른쪽 위 빨간 원형 `✕` 배지(`BADGE_DP` 18)가 보이고, `✕`를 누르면 바로가기는 `store.remove(url)`·폴더는 `store.removeFolder(name)`(안의 사이트는 홈으로). 편집 중에는 타일 본체를 눌러도 바로가기는 즉시 삭제(이동 안 함), 폴더 타일은 폴더 안으로 들어가 안의 항목도 지울 수 있다. 삭제 뒤 `a.shortcuts.refreshStar()`·`refreshAll()`·`render()`. 2.0.84: 편집 중 삭제·`편집`↔`완료`·편집 중 뒤로 가기는 `keepScroll`로 첫 보이는 줄 위치(`grid.setSelectionFromTop`)를 그대로 둔다(매번 맨 위로 튀지 않게). 뒤로 가기는 패널을 닫기 전에 편집만 먼저 해제(`editMode = false; render()`). 닫을 때(`removeContainer`) `editMode` 초기화 |
| 개수 제한 | 저장소에 상한은 원래 없다. `ShortcutFolderStore.Pure.clean`의 중복 주소 검사를 `HashSet`으로 바꿔 1,200개도 한 번에 읽힌다 |
| 확인 | `tests/AddressShortcutDropCheck.java`(열·높이·필터·보기·1,200개 수용·격자 높이 상한·2.0.83 칸 높이/패딩/편집 문구), `tests/checks/home_shortcuts.py`의 `check_address_drop_282`·`check_address_drop_283` |

- 함정: `onAddressTextChanged`는 주소창이 포커스일 때만 반응한다(프로그램이 `setText`로 주소를 다시 채울 때 무시). 패널을 열기 전 `refreshAll()`로 저장소를 다시 읽는다. 폴드 접기·펼치기에서는 `onScreenChanged`가 겹침 뷰를 지우고 다시 만든다(화면을 다시 만들지 않으므로).
