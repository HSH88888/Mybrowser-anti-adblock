# 좌·우 가장자리 스와이프 — 뒤로 / 앞으로

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. 1.0.96 → **1.0.98(감지 폭 24dp → 72dp)**.

## 관련 파일

- `EdgeSwipe.java` — 이 기능 전체 (Feature 하나 = 파일 하나, 판단은 `EdgeSwipe.Pure`)
- `BrowserWebView.java` — 웹뷰 훅 한 곳: `BgWebView.dispatchTouchEvent`가 `a.edgeSwipe.onTouch(ev)`를 부름
- `MainActivity.java` — 필드 한 줄 + `features` 목록 한 줄 (그 밖의 변경 없음)
- 테스트: `tests/EdgeSwipeCheck.java` (순수 판단), `tests/static_checks.py`의 `check_fullscreen_bar_and_swipe_1096`
- 하단 '뒤로·앞으로' 칸은 [core.md](core.md), 뒤로 가기 우선순위는 [video-fullscreen.md](video-fullscreen.md)

## 무엇을 하나

- 화면 **왼쪽 끝 72dp** 안에서 시작해 오른쪽으로 밀면 **뒤로** (`web.canGoBack()`).
- 화면 **오른쪽 끝 72dp** 안에서 시작해 왼쪽으로 밀면 **앞으로** (`web.canGoForward()`).
- 스와이프 중 손가락을 따라 **반투명 둥근 뱃지 `←` / `→`** 가 뜨고, **72dp**를 넘겨 놓으면 이동 + 햅틱, 못 넘기면 취소.
- 홈 화면, 뒤로/앞으로 갈 페이지가 없을 때는 시작조차 하지 않는다.

## 왜 24dp가 아니라 72dp인가 (1.0.98)

1.0.96은 감지 폭이 24dp였는데, 사용자가 "손가락 하나로 좌에서 우로 쓸어도 전페이지 이동이 안 되네"라고 했다.
원인은 **갤럭시(안드로이드 16)의 시스템 제스처 내비게이션**이 화면 맨 끝 약 24dp의 터치를 앱보다 먼저 가져가기 때문이다.
앱에 오는 터치는 그 **안쪽**뿐이라, 24dp짜리 감지 영역에는 손가락이 거의 닿지 않았다.
그래서 감지 폭을 **72dp**로 넓혀 시스템 영역 바로 안쪽(24~72dp)에서 밀어도 즉시 잡히게 했다.

## 언제 가로채나 (`EdgeSwipe.Pure`)

1. **시작이 가장자리 안**(`edgeAt(x, width, dp(72))`) — 가운데에서 시작하면 페이지 가로 스크롤·사진 넘기기 그대로.
   폭이 72dp로 넓어진 만큼, 페이지 안쪽으로 조금 들어와서 시작해도 잡힌다 — 그만큼 오작동을 막는 아래 조건이 중요하다.
2. **가로가 세로보다 1.5배 이상**(`isSwipe`: `|dx| > |dy| * 1.5`)이고 **12dp 넘게** 움직였을 때만.
   → 표·사진을 옆으로 넘기다가도 세로로 조금이라도 더 움직이면 웹뷰 몫이 된다.
3. 세로로 더 많이 움직였거나(`abandons`) 반대 방향으로 가면 후보를 버리고 웹뷰에 넘긴다.
4. 두 손가락(확대·축소)이면 가로채지 않는다(`pointerCount > 1`).

## 어떻게 가로채나 (중요)

**웹뷰 자신의 `dispatchTouchEvent`에서 가로챈다** — 부모 ViewGroup의 `onInterceptTouchEvent`가 아니다.
웹뷰는 스크롤·확대를 시작할 때 스스로 `requestDisallowInterceptTouchEvent(true)`를 걸 수 있어서
부모의 가로채기가 조용히 막힐 수 있다(그러면 실기기에서만 동작하지 않는 기능이 된다).

`onTouch(ev)`가 돌려주는 세 가지:

| 값 | 뜻 | 웹뷰 |
|---|---|---|
| `PASS` | 아직 웹뷰 것 | 그대로 넘김 (DOWN은 **항상** PASS — 그래야 가장자리에 걸친 탭·스크롤이 산다) |
| `GRAB` | 지금부터 우리 것 | `ACTION_CANCEL`을 보내 스크롤·길게 누르기를 끊는다 |
| `TAKEN` | 계속 우리 것 (UP 포함) | 넘기지 않음 |

- UP에서 72dp를 넘겼으면 `canGoBack()`/`canGoForward()`를 **한 번 더 확인하고** `goBack()`/`goForward()`.
- 페이지가 바뀌면(`onUrlChanged`) 뱃지를 지운다.

## 함정

- **DOWN을 먹지 말 것.** DOWN부터 `true`를 돌려주면 가장자리 안의 탭(링크·버튼)이 전부 죽는다.
- 웹뷰에는 **취소를 보낸 뒤** 이벤트를 삼킨다. 취소 없이 삼키면 웹뷰가 '손가락이 내려가 있다'고 계속 믿어
  길게 누르기 메뉴가 뒤늦게 뜰 수 있다(`a.web.cancelLongPress()`도 함께 부름 — 두 그물).
- **시스템 제스처 내비게이션 영역은 건드리지 않는다**(`setSystemGestureExclusionRects`를 쓰지 않음). 그 영역의 터치는 원래 앱에
  오지 않고, 앱에 오는 터치만 이 스와이프로 쓴다. 앱의 `OnBackInvokedCallback`(뒤로 가기)도 그대로다.
  기기 설정이 '제스처 내비게이션'이면 화면 맨 끝 몇 dp는 시스템이 먼저 가져가지만, 이제 감지 폭이 72dp라 그 안쪽에서도 잡힌다.
- 뱃지는 `a.rootView`(FrameLayout)의 맨 위에 얹는다 — `setClickable(false)`·`setFocusable(false)`라 터치를 가로채지 않는다.
  위치는 웹뷰 좌표 + (웹뷰→루트 오프셋). 오프셋은 스와이프 시작 때 한 번만 잰다(`getLocationOnScreen`).
- 임계 거리를 넘긴 순간에만 햅틱·강조색(`ready` 플래그) — MOVE마다 진동하지 않게.
- 감지 폭(`EDGE_DP = 72`)과 임계 거리(`TRIGGER_DP = 72`)는 **다른 값**이다 — 하나를 고칠 때 다른 하나를 같이 고치지 말 것.
