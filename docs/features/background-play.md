# 백그라운드 재생

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `MainActivity.java` (onPause, onMediaState·onAppAudio·bgAudible, 백그라운드 재생 정적 입구 playbackProblem·mediaControl)
- `PlaybackHelper.java` (PlaybackService 알림·알림 권한·알림창 명령 — update·send·stop·control)
- `BrowserWebView.java` (BgWebView)
- `AudioWatch.java` (앱 소리 감지, Feature)
- `PlaybackService.java`
- `assets/js/keep_visible.js`, `assets/js/page_hook.js`, `assets/js/media_control.js`
- 테스트: `tests/web/test_video.py`의 `test_hook`·`test_media_control` — `python3 tests/run_tests.py video`

## 파일별 설명

- `PlaybackService.java` — 백그라운드 재생 알림(MediaSession)
- `AudioWatch.java` — 시스템의 '소리 내는 플레이어' 목록(AudioPlaybackCallback)으로 우리 앱에서 소리가 나는지. page_hook 신호와 OR (`bgAudible()`)

## 함정·설계 메모

- **백그라운드 재생:** `BgWebView`가 '보이는 중'이라고 속이고, `keep_visible.js`가 visibility를 속임. 둘 다 필요.
- **알림창에 컨트롤러가 안 뜸 (구글 플레이 심사 지적, #66):** 서비스는 `onMediaState(true)`가 와야만 시작되는데, 그 신호를 주는 `page_hook.js`는 `onPageFinished`에서야 들어감 → **그 전에 시작된 재생(유튜브 자동재생 등)은 'play'를 놓쳐 mediaPlaying이 계속 false** → 알림 없음 + 홈으로 나가면 `web.onPause()`로 영상까지 멈춤 (가장 유력한 원인). 또 page_hook은 메인 문서에만 들어가서 **iframe 속 영상**(기사에 박힌 유튜브 등)은 신호가 아예 없음. 그리고 서비스 시작 실패가 `catch (Exception ignored)`로 숨겨져 있었음.
  - 해결: ① `page_hook.js`가 넣는 순간 지금 상태를 바로 한 번 알림(다시 넣어도 `__mybRep(true)`로 한 번). ② `AudioWatch`가 앱 소리를 보고 page 신호와 OR (`bgAudible()`) → 알림 서비스·`onPause`(나갈 때 아직 화면에 있으니 여기서 서비스 시작 — 안드로이드 12+는 뒤에서 포그라운드 서비스를 못 띄움)·`BgWebView` 모두 이걸 씀. ③ 실패는 `Log.w`(태그 `MyBrowser`) + 토스트 한 번(`playbackProblem`, 원인 힌트). ④ 처음 백그라운드 재생 때 알림이 꺼져 있으면(권한 거부·앱 알림 끔·재생 채널 끔) 한 번만 안내 + 설정 열기(`Prefs.NOTIF_HINT`).
  - **AudioWatch의 한계:** 일반 앱이 받는 플레이어 목록은 모든 앱 것이 이름 없이(익명) 섞여 있어 우리 것을 가려낼 수 없음 → '우리 앱이 화면에 있는 동안 새로 소리를 내기 시작한 미디어(USAGE_MEDIA·GAME·UNKNOWN) 플레이어'를 우리 것으로 봄 (화면에 들어올 때 이미 나던 소리 = 다른 앱). 우리 앱을 보는 중에 다른 음악 앱이 새로 재생을 시작하면 우리 것으로 잘못 볼 수 있음(그러면 나갈 때 웹뷰를 안 멈추고 알림이 뜸). 웹뷰 소리가 실제로 이렇게 잡히는지·음소거 자동재생(인스타그램 피드)이 '소리 남'으로 잡히는지는 **폰에서만 확인 가능** — 안 잡혀도 page_hook 경로는 그대로.
  - **iframe 영상의 알림 버튼:** 재생/일시정지 명령은 `media_control.js`가 메인 문서 영상에만 걸 수 있어서, iframe 영상은 알림이 떠도 버튼으로 멈추지 못할 수 있음 (계속 재생은 됨).
  - 심사 점검(코드): 알림 채널 `playback`(LOW) · `MediaStyle` + `setMediaSession` + compact 액션(재생/일시정지·닫기) · PlaybackState 액션 PLAY·PAUSE·PLAY_PAUSE·STOP(안드로이드 13+ 미디어 컨트롤러는 이걸로 버튼을 그림) · 잠금화면 `VISIBILITY_PUBLIC` · 알림 버튼 = `ACTION_TOGGLE`, 이어폰 버튼 = MediaSession 콜백 onPlay/onPause · 일시정지면 `setOngoing(false)`라 밀어서 지울 수 있고 지우면 `deleteIntent`로 서비스 정리(미디어 알림의 보통 동작) · 최근 앱 목록에서 지우면 `onTaskRemoved` → 멈춤 + 정리 · manifest `FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `foregroundServiceType="mediaPlayback"`.
  - 폰 확인: 유튜브 영상 재생 → 알림창(위에서 내리기)에 컨트롤러 → 홈으로 나가도 계속 재생 → 컨트롤러로 일시정지/재생 → 잠금화면에서도. 기사 속 유튜브(iframe)도 같은 순서. 안 되면 `adb logcat -s MyBrowser`로 실패 로그.

## 전체화면에서 나갈 때 (2.0.54)

- 진짜 전체화면 영상은 웹뷰가 아니라 `VideoControls.fullscreen` 틀 안의 전체화면 창(`customView`)이 그린다. `BgWebView`의
  `onWindowVisibilityChanged` 속임수는 웹뷰에만 걸리므로, 전체화면인 채로 나가면 그 창이 "안 보임"을 받아 영상이 멈췄다.
- `fullscreen` 틀이 `dispatchWindowVisibilityChanged`를 바꿔 **백그라운드 재생 켬 + `bgAudible()`**일 때만 자식들에게 VISIBLE로 넘긴다.
  두 속임수(웹뷰·전체화면 틀)는 같은 조건을 쓴다 — 하나만 고치지 말 것. 정적 검사 `check_fs_bg_254`.
- 예비안(폰에서 안 되면): 나갈 때 `exitFullscreen()`으로 전체화면을 먼저 풀고 일반 화면으로 재생(돌아오면 전체화면은 풀려 있음).
