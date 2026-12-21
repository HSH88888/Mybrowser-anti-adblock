# 📊 부하 표시 (2.0.74)

> 사용자 요청: "음장 효과가 폰에 부하를 얼마나 주는지 알게 CPU랑 램 사용량만 화면에 조그맣게 — 영상 나올 때만, 내가 켰을 때만."

## 관련 파일
- `LoadMeter.java` (Feature) — 재기·표시. `Pure`는 계산·글자 (`tests/LoadMeterCheck.java`)
- `Prefs.LOAD_METER` (boolean, 기본 꺼짐) · `BrowserMenu.M_LOAD_METER = 47`
- 켜는 곳: 더보기 바둑판 › 영상 `부하 표시` 칸 (`MenuGrid`), 목록 모양이면 영상 › `부하 표시 (CPU·RAM)`
- 정적 검사: `tests/checks/video_media.py` `check_load_meter_274`

## 보이는 것
`CPU 12% · RAM 6.2/11.6GB · 앱 410MB · 끊김 0` — 화면 왼쪽 위(평소엔 상단 바 바로 아래, 영상 모드·전체화면이면 맨 위), 반투명 검정 바탕 흰 글자 10sp.
- **CPU** = 이 앱 본체 프로세스 CPU 시간(`Process.getElapsedCpuTime`) ÷ (지난 시간 × 코어 수).
  휴대폰 전체 CPU(/proc/stat)는 안드로이드 8부터 앱이 못 읽고, 웹 페이지(렌더러) 프로세스도 다른 프로세스라 못 읽는다.
- **RAM** = 휴대폰 전체 사용/전체 (`ActivityManager.MemoryInfo`). **앱** = 본체 상주 메모리(`/proc/self/statm` — `Debug.getPss`는 느려서 안 씀).
- **끊김** = 지난 1초 동안 페이지 영상이 버린 프레임 수(`getVideoPlaybackQuality().droppedVideoFrames` 합의 증가분).
  웹 페이지 쪽 부담(음장 효과 등)은 CPU 칸에 거의 안 잡히므로 이 숫자로 본다.

## 언제 재나
켜짐 + `a.mediaPlaying`(page_hook 재생 알림) + 앱이 앞(onResume~onPause)일 때만 1초마다. 멈춤·꺼짐·뒤로 가면 `stop()`으로 측정도 멈춘다.

## 함정
- 글자 뷰는 `rootView`에 **부모가 없을 때 한 번만** addView, 이후 보이기만 바꾼다(2.0.46 다시 붙이기 사고). 진짜 전체화면 뷰가 올라오면 `onVideoUiChanged`에서 `bringToFront`.
- 누를 수 없는 뷰(`setClickable(false)`)라 터치는 아래 영상·제어창으로 그대로 간다.
