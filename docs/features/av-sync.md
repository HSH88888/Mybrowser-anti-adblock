# 🎧 싱크 조절 (블루투스 소리·영상 어긋남 보정)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것.

## 관련 파일

- `AvSync.java` (Feature: 출력 판단·값 저장·기본값·켜기/끄기·pageScript·조절 카드), `tests/AvSyncCheck.java` (`AvSync.Pure`)
- `assets/js/av_sync.js` (`__mybAvSync(ms)`, 확인용 `__mybAvSyncInfo()`)
- `BrowserMenu.java` (🎬 영상 → 🎧 싱크 조절, `M_AVSYNC`=29), `Prefs.AV_SYNC`·`Prefs.AV_SYNC_ON`
- 테스트: `tests/web/test_video.py`의 `test_av_sync`(소리 늦추기)·`test_av_sync_neg`(영상 늦추기)·`test_av_sync_neg_fallback`
  — `python3 tests/run_tests.py video`. 정적 검사는 `tests/static_checks.py`의 `check_av_sync_1091`

## 왜

- 사용자 폰(폴드 8): **블루투스 이어폰**으로 볼 때만 우리 앱 웹뷰에서 소리와 영상이 어긋난다(크롬 앱은 정상, 폰 스피커도 정상).
  처음엔 "소리가 영상보다 빠름"이었고(1.0.75, #69), 1.0.91 사용자 확인으로는 **소리가 영상보다 약 300ms 뒤로 밀리는** 쪽이었다.
- 앱에서 웹뷰 엔진의 블루투스 지연 보정을 바꿀 방법이 없어 **사용자가 1ms 단위로 맞추는 보정**을 넣는다.

## 값 (1.0.91: -500ms ~ +500ms, 1ms → 2.0.76: -800ms ~ +500ms)

- **`ms > 0` = 소리 늦추기** (소리가 영상보다 빠를 때) — `+500ms`까지.
- **`ms < 0` = 소리 앞당기기 = 영상 프레임 늦추기** (소리가 영상보다 늦을 때) — `-800ms`까지(2.0.76, 사용자 요청: 차 블루투스에서 -500이 끝값이라). `-300` = 영상 300ms 늦춤. 링 버퍼 상한(`MAX_FRAMES` 150장)은 그대로라 메모리 최대치는 같다.
- `AvSync.Pure`: `MIN = -800`(2.0.76), `MAX = 500`, `STEP = 1`, `clamp`는 1ms 그대로(1.0.90까지의 10ms 반올림 없음).
- **저장(`Prefs.AV_SYNC`, JSON 맵)은 출력마다 따로**: 블루투스는 **기기마다** `bt:종류:이름`, 스피커 `speaker`·유선 `wired`·USB `usb`·`hdmi`는 종류마다.
- **처음 보는 출력의 기본값**(켜져 있을 때): 블루투스는 **`DEFAULT_BT = -300`** (A2DP 지연 경험값), 스피커·유선·USB 등은 `0`.
  `Pure.valueFor`가 `m.containsKey(key)`로 판단 — 사용자가 그 기기에서 `0`이든 다른 값이든 **저장하면 저장값이 우선**한다.
  (`000ms로 저장` = "이 기기는 보정 필요 없음"이지 "기본 -300"이 아니다.)
- `_lastBt` = 마지막으로 맞춘 블루투스 값 — 처음 보는 블루투스 기기 카드에 '참고'로만 보여 줌(값 자체는 `DEFAULT_BT`로 시작).
- 출력 판단: 안드로이드 13+는 `getAudioDevicesForAttributes(USAGE_MEDIA)`의 첫 장치, 그 아래는 연결된 장치로 추정
  (블루투스 > 유선·USB > 스피커). 이어폰이 연결돼 있어도 소리가 스피커로 나가면 스피커 값(0).

## 방식 — 앱

- `AvSync.push(ms)`: **`ms != 0`이면 음수도 그대로** `__mybAvSync(ms);`를 보낸다 (1.0.90까지는 `ms > 0` 조건이라 음수가 페이지에 안 갔다 — 다시 넣지 말 것).
  드래그로 값이 자주 바뀌므로 스크립트는 `if(!window.__mybAvSync){…}`로 **처음 한 번만** 넣고 값만 다시 보낸다. `ms == 0`이면 `if(window.__mybAvSync)__mybAvSync(0);`(스크립트를 새로 넣지 않음).
- `pageScript(url)`: 새 페이지에 `ms != 0`일 때만 스크립트+호출을 넣는다(0이면 아무것도 안 넣음 — 기존 사용자 영향 없음).
- 출력이 바뀌면 바로: `AudioDeviceCallback`(연결·해제)·`ACTION_AUDIO_BECOMING_NOISY`(이어폰 빠짐) → 바로 + 0.4초·1.5초 뒤 다시 봄,
  재생 시작(`onMediaState`)·앱 돌아옴(`onResume`) 때도. 값이 달라졌으면 지금 페이지에 새 값을 보낸다.
  (이어폰을 빼면 스피커 값 0으로 → 영상 늦추기·소리 늦추기 모두 풀린다.)

## 방식 — 조절 카드 (1.0.91)

- 메뉴 🎬 영상 → `🎧 싱크 조절 (Galaxy Buds3 Pro (블루투스): 음성 300ms 앞섬)` → **`SheetUi.cardDialog(a, card, 360f)` 둥근 카드**
  (1.0.90까지는 시스템 `AlertDialog`라 폴드 커버에서 잘렸다. 창 폭을 직접 잡지 말 것 — `SheetUi.cardWidth` 규칙).
- 카드 내용: 제목 → "지금 출력: … — 이 출력 값만 바뀌어요" → 안내(방향 + 처음 보는 기기면 "기본으로 영상보다 음성을 300ms 앞서게 해 둬요" / 아는 기기면 다른 기기 참고값)
  → 값 문구(`Pure.describe`) → 슬라이더(`max = 1300`, `progress = ms + 800`, 1ms) → 양 끝 라벨 `◀ 음성 앞서게` / `음성 뒤로 ▶` → 칩 `[-10] [-1] [0] [+1] [+10]` → `[닫기] [저장]` 50:50.
- 방향 문구는 `AvSync.Pure.describe(ms)` 하나 — **2.0.81부터 부호 없이 방향 말로**(저장값·페이지 호출은 그대로): `ms<0` "영상보다 음성을 300ms 앞서게", `0` "영상과 음성 그대로 (0ms)", `ms>0` "영상보다 음성을 120ms 뒤로". 짧은 말 `Pure.summary`는 "음성 300ms 앞섬" / "보정 안 함" / "음성 120ms 뒤로", 바둑판 칸 `Pure.shortLabel`은 "300ms 앞섬" / "보정 안 함" / "120ms 뒤로".
- 슬라이더·칩은 움직이는 대로 `push`(영상 보면서 바로), **저장을 눌러야** `Prefs`에 남는다. 닫으면 원래 값으로 되돌린다(`onDismiss` → `editing = null` → `refresh`).
- 폴드를 펴고 접으면 `onScreenChanged` → `SheetUi.relayout(dlg, a, 360f)`.

## 방식 — 페이지 (`assets/js/av_sync.js`)

- `window.__mybAvSync(v)`: `-800 ~ +500`(`LIMIT_NEG`·`LIMIT`)을 받아 `Math.round` 후 범위로 자름(정수·실수 모두). 세 갈래로 동작한다.
- **`ms > 0` (소리 늦추기)**: 미디어 → 공유 소리 통로 `audio_hub.js`(2.0.75 — 음장 효과와 같이 씀, `createMediaElementSource`는 거기 한 곳)의 `DelayNode`(최대 1.5초) → 스피커. 통로가 생기면 `adopt`로 지연을 얹는다. → [sound-fx](sound-fx.md)
  새 영상은 document 캡처 `loadedmetadata`·`play`·`playing`으로 잡음. 두 번 넣어도 하나만.
  - **소리가 사라지면 안 됨**: 교차 출처 미디어를 CORS 없이 Web Audio에 연결하면 **무음** → `currentSrc`가 이 페이지 출처의 `blob:`(MSE — 유튜브·인스타그램)이거나
    같은 출처거나 `crossorigin` 속성이 있을 때만 연결(`safeSrc`). 다른 출처·`data:`·`srcObject`는 건너뜀(`skipped`).
  - 연결은 AudioContext가 `running`일 때만. 멈춰 있으면 `resume()` → 되면 연결. 그래서 **`touchend`·`click`·`pointerdown`(passive)** 리스너에서
    `resume()` + 대기 중인 미디어 `scan()`을 다시 한다(1.0.91 — evaluateJavascript 시점에 suspended여서 아예 연결이 안 되던 문제).
- **`ms < 0` (영상 늦추기)**: 같은 출처/MSE(`safeSrc(m) === true`) `<video>`에만.
  - `requestVideoFrameCallback`으로 프레임이 올 때마다 `createImageBitmap(video)`를 떠서 `{bmp, at}` 링 버퍼에 쌓고(최대 150장, 지연+여유보다 오래된 것은 `close()`),
    `requestAnimationFrame` 루프에서 **`|ms|` 지난 프레임**을 영상 바로 위 `<canvas>`(`data-myb-avcanvas`)에 그린다.
  - 캔버스: **영상 바로 뒤 형제**로 붙이고 `position: absolute`(기준 = offsetParent, 조상 transform으로 어긋나면 실제 자리를 재서 한 번 보정) · z-index는 영상과 같게 · 영상 `getBoundingClientRect()` 크기 그대로 · `object-fit`을 영상과 같게 · `pointer-events: none`.
  - **2.0.78: 위치 조절과 같이 못 씀** — 영상 늦추기 중에는 `위치 조절`이 안내만(`VideoControls.Pure.posBlocked`), 싱크가 음수를 보내면 `resetPosForSync()`로 위치·확대를 가운데·1배로(비율은 그대로). 캔버스와 위치 조절(끌기·확대)이 겹쳐 오작동하던 것(사용자 제보).
  - **2.0.76 사고:** 예전(1.0.91~2.0.75)에는 body 끝 + z-index 최대라 유튜브 자체 컨트롤이 캔버스 아래에 깔려 안 보였다(터치는 통과 → 보이지 않는 버튼이 눌림, 사용자 제보 "기본 유튜브 컨트롤이 잘 안 먹음"). 사이트 컨트롤 위로 올리지 말 것 — 확인 `test_av_sync_neg_controls`(빨간 상자 픽셀).
    회전·스크롤·`fullscreenchange` 때 위치를 다시 잡고, 그리는 중 15프레임마다 한 번 더 맞춘다.
  - **까만 화면 방지**: 지연만큼 프레임이 쌓이기 전에는 캔버스를 만들지도 보이지도 않는다(`if (!pick) return;`). 못 뜨면 `skipped`에 사유만 남기고 원본 영상 유지.
  - 정리: 일시정지(`pause`)·종료(`ended`)·`emptied`·`ms >= 0`·DOM 이탈(`isConnected` 거짓)에서 캔버스 제거 + 버퍼 전부 `close()` + rAF 취소.
    **`ImageBitmap`은 소비·폐기할 때 반드시 `close()`** — 안 하면 메모리가 계속 는다(`__mybAvSyncInfo().open`이 살아 있는 장수).
- **`ms == 0`**: 연결된 DelayNode 지연 0 + 영상 캔버스·버퍼 전부 정리. 0일 때는 새 영상도 건드리지 않고 스크립트도 앱이 새로 넣지 않는다.
- 확인: `__mybAvSyncInfo()` → `{ms, vms, state, linked[], vids[{id, canvas, shown, drawn, buffer}], open, canvases, skipped[]}`.

## 켜기/끄기 (1.0.92 — 기본 꺼짐)

- `Prefs.AV_SYNC_ON`(boolean, 기본 `false`) / `AvSync.Pure.ON_BY_DEFAULT = false` — 1.0.97에서 한 번만 쓰이던 `Prefs.avSyncOn(prefs)`를 없애고 `AvSync`가 `Prefs.AV_SYNC_ON`을 직접 읽는다.
- **꺼져 있으면 페이지에 아무것도 안 넣는다**: `AvSync.current()` → `Pure.applied(false, 값)` = 0 → `push`는 `__mybAvSync(0)`만(스크립트도 안 넣음),
  `pageScript`는 `""`. 기존 영상 재생에 전혀 개입하지 않는 것이 기본값의 뜻이다(1.0.91까지는 블루투스면 자동 -300이 걸렸다).
- 조절 카드 **맨 위(제목 아래)** `싱크 보정 사용` 스위치(`SheetUi.toggle`). 누르면 **바로 저장 + 바로 적용**(켜면 그 출력 값, 끄면 `__mybAvSync(0)`).
  꺼져 있으면 슬라이더·칩·값 글자가 비활성(값은 그대로 보여 줌).
- 메뉴 줄 제목: 꺼짐 `🎧 싱크 조절 (꺼짐)` / 켜짐 `🎧 싱크 조절 (Galaxy Buds3 Pro (블루투스): 음성 300ms 앞섬)` — `Pure.menuTitle` 하나.

## 한계·폰에서 확인할 것

- 교차 출처 미디어(다른 사이트 주소의 mp4 등)와 **iframe 속 영상**(기사에 박힌 유튜브 — 스크립트가 메인 문서에만 들어감)은 둘 다 보정 안 됨.
- **진짜 전체화면**(`VideoControls`의 커스텀 뷰 — 앱이 영상을 네이티브로 띄우는 쪽)에서는 JS 캔버스가 안 보인다. 브라우저 전체화면(`document.fullscreenElement`)은 따라간다.
- 영상 늦추기는 프레임을 매번 `createImageBitmap`으로 뜨므로 저사양·고화질에서는 CPU·메모리를 쓴다(상한·`close()`로 막아 두었지만 폰에서 발열·끊김 확인 필요).
- Web Audio를 거치면 소리 자체가 조금(수십 ms) 늦어질 수 있음 → 그만큼 슬라이더로 같이 맞추면 됨.
- 앱이 뒤로 가 있는 동안(백그라운드 재생) AudioContext가 멈추지 않는지, 블루투스 출력 판단이 맞는지는 폰에서만 확인 가능.
- 1.0.91 카드 UI(360dp·칩 5개)는 폴드8 **전면 커버(약 344dp)** 에서 직접 확인할 것.

## 1.0.91에서 바뀐 것 (요약)

| 항목 | 1.0.90 | 1.0.91~92 |
|---|---|---|
| 켜기/끄기 | 없음(항상 동작) | **`싱크 보정 사용` 스위치, 기본 꺼짐**(1.0.92) |
| 범위·단위 | 0 ~ 800ms, 10ms | **-500 ~ +500ms, 1ms** |
| 기본값 | 모든 출력 0 | 블루투스 `-300`, 그 밖 0 (저장값 우선) |
| 창 | 시스템 AlertDialog(아래) | `SheetUi.cardDialog` 둥근 카드(최대 360dp) + 칩 5개 |
| 음수 전달 | `ms > 0` 조건이라 안 감 | `ms != 0`이면 그대로 전달, 페이지가 영상 늦추기로 처리 |
| 터치 resume | 없음 | `touchend`·`click`·`pointerdown`에서 `resume` + `scan` |
