# 자동 스크롤 (⇊)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `AutoScroll.java`, `tests/AutoScrollCheck.java`
- `assets/js/auto_scroll.js`
- `res/drawable/ic_auto_scroll.xml`
- 테스트: `tests/web/test_auto_scroll.py` — `python3 tests/run_tests.py auto_scroll` (ig_next 쪽 자동 넘김은 instagram 묶음)

## 파일별 설명

- `AutoScroll.java` — 자동 스크롤: 주소창 줄 ⇊ 버튼(`buildTopButton`, 누르면 켜기/끄기, 길게 누르면 속도 천천히·중간·빠르게 — 처음 값 `SPEEDS` 40·90·180 px/초, 실제 값은 `speeds()` = 저장값). 고르기 창의 「속도 직접 정하기」 → 세 단계 슬라이더(`showCustomSpeedDialog`). 저장값 읽기·슬라이더 칸은 `AutoScroll.Pure` → `tests/AutoScrollCheck.java`. 페이지 쪽은 `auto_scroll.js`

## 함정·설계 메모

- **자동 스크롤 (`AutoScroll` + `auto_scroll.js`):** 상태가 바뀔 땐 늘 `autoScroll.refresh()` 하나로 맞춤 (켜짐 && 앱이 보임 && 홈 아님 && `!video.lifted` && `video.customView == null`일 때만 내려감) — 영상 확대·⛶·진짜 전체화면 시작/끝은 `onVideoUiChanged` 알림으로 옴. 켜짐 여부는 저장 안 함 — 지금 단계는 `autoScrollSpeed`(0~2), 세 단계 값은 `autoScrollSpeeds`("40,90,180", 칸 수가 틀리면 전부·범위 10~600 밖이거나 숫자가 아닌 칸은 그 칸만 처음 값, 순서는 강제 안 함). 직접 정하기 창이 열려 있는 동안은 고치는 중인 값(`editing`)으로 바로 써 보고, 저장 안 하고 닫으면 `editing=null` + `refresh()`로 원래 속도. 슬라이더는 10~100은 5씩·100~300은 10씩·300~600은 25씩. 창은 아래쪽·옅은 어둡게(페이지가 보이게), 바깥 터치로 안 닫힘. `Pure.DEFAULTS`를 Pure 안에 둔 건 바깥 클래스 것을 쓰면 테스트 때 안드로이드 클래스까지 읽혀서. 새 페이지는 `onPageFinished`에서 다시 넣음, 홈으로 가면 끔. 켜져 있는 동안 `FLAG_KEEP_SCREEN_ON`. 끝 판단 = 위치가 2초 동안 안 늘면 → 맨 위로 부드럽게 → 1초 쉬고 다시 (무한 스크롤 사이트는 그 사이 페이지가 늘어 계속 내려감). 터치·휠 중엔 멈추고 손 떼고 2초 뒤 이어서. 문서가 안 움직이면 화면에서 가장 큰 스크롤 칸을 내림. 두 번 넣어도 하나만 돎(`if (window.__mybAutoScroll) return`).
- **타이머:** `auto_scroll.js`의 rAF는 켜져 있을 때만(원래부터). 켜고 끌 때 window에 `myb-autoscroll`(detail.on) 신호를 보냄 — `ig_next.js`가 자동 넘김 감시를 깨우고 재우는 데 씀 (이 신호를 빼면 인스타그램 ⇊ 자동 넘김이 안 됨).
