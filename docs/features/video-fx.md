# 화질 색감 조절 (2.0.63 — 예전 '영상 화질 개선') · 화질 필터

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `VideoFx.java`, `tests/VideoFxCheck.java`
- `assets/js/video_fx.js`
- 테스트: `tests/web/test_video_fx.py` — `python3 tests/run_tests.py video_fx`

## 2.0.63 — '화질 개선' → '화질 색감 조절' (사용자 요청·시안 승인)

- **역할 나누기(사용자: "필터와 겹치지 않게"):** 화질 필터 = 분위기 세트(색+질감 한 묶음, 고르기·강도만) · 색감 조절 = 숫자로 직접 다듬기.
- 칸(`VideoFx.Pure.KEYS`): 빛 = 밝기 `br`·대비 `ct`·감마 `gm` (−50~+50) · 색 = 채도 `sa`(−100~+100)·색온도 `tp`·틴트 `tn` · 빨강 `r`·초록 `g`·파랑 `b` · 디테일 = 노이즈 `nz`·선명도 `sp`(0~100). 0 = 그대로.
- `video_fx.js`: brightness·contrast·saturate는 CSS, 감마·빨강초록파랑 양은 SVG `#myb-fx-grade`(feComponentTransfer gamma — 진폭 = 색 양, 지수 = 2^(−감마/50)), 색온도·틴트는 세 색 양에 섞음(색온도 +: 빨강↑파랑↓, 틴트 +: 초록↓). 선명도 = 예전 언샤프 `#myb-fx-sharp`, 노이즈 = 예전 그레인 층 `#myb-fx-grain`(투명도 = 노이즈×0.45).
- **뺀 것:** 가로줄·격자줄(질감은 필터 몫), **720p 이하에서만**(색감 조절엔 필요 없음 — 사용자). 아래 2.0.25 절은 기록으로만.
- 예전 저장값(`grain`·`sharp`·`color`)만 있으면 노이즈·선명도·채도로 옮겨 읽는다(`Pure.parse`). 설정 이름 `Prefs.VIDEO_FX`는 그대로.
- **2.0.64 창 모양(사용자: "창이 영상을 다 가린다"):** 화면 아래 **낮은 띠**(머리 = 제목·스위치, 막대 영역 `LIST_DP = 150` ≈ 3줄 — 나머지는 위아래로 밀기, 아래 = 원본 보기·처음대로·닫기), **뒤를 어둡게 하지 않는다**(`FLAG_DIM_BEHIND` 끔) → 막대를 움직이며 영상 색을 그대로 본다. AlertDialog → 제목 없는 Dialog.
- **2.0.65:** 전체화면 제어창 2줄 `필터` 옆에 `색감` 알약(켜져 있으면 파란 글자, 여는 동안 3초 숨김 멈춤 — `VideoFx.buildPill`·`showDialog(true)`).
- **2.0.68 내 색감 저장 칸 (사용자 그림 45978):** 창 제목 옆(좁으면 제목 아래) `[+] [밤] [선명] [빈 칸]` — `+` = 지금 막대를 빈 칸에 이름 붙여 저장(다 차면 어느 칸에 덮어쓸지), 칸 누름 = 그 색감 적용(지금 쓰는 칸은 강조색), 칸 길게 = 이름 바꾸기·지금 값으로 덮어쓰기·지우기. 이름 최대 6자. 저장 `Prefs.VIDEO_FX_PRESETS` = `이름~on=1;br=…|…|…`(`Pure.presetNames/presetVals/formatPresets`). 막대가 모두 0이면 저장 안 함.
- **2.0.70 저장하기 (사용자 — 불러온 '노이즈'를 고쳐 다시 저장할 방법이 없어 같은 이름 칸이 하나 더 생김):** 저장 칸을 불러온 뒤(창을 열 때 지금 값과 같은 칸도 불러온 것으로 — `Pure.matchSlot`) 막대를 바꾸면 아래 줄이 `원본 보기 · 처음대로 · 저장하기 · 닫기` → 누르면 그 칸에 바로 덮어쓰기. 같아지면(되돌림·저장) 숨김, 지운 칸이면 숨김(`Pure.saveVisible`). **버튼은 늘 붙어 있고 `setVisibility`만**(붙였다 뗐다 금지 — 2.0.46·2.0.58 앱 종료 사고), 누를 때 다시 확인. `+`로 이미 있는 이름을 적으면 새 칸 대신 그 칸(`Pure.indexOfName`). `VideoFxCheck` 시뮬레이션 ①~⑭(무작위 2만 번)·정적 검사 `check_fx_save_button_270`.
- **2.0.71 (사용자 영상 46057 — 칸을 눌러도 색이 안 바뀌어 무엇을 골랐는지 모름):** 칸 강조를 '막대 값이 같은 칸'에서 **누른(불러온) 칸 하나**로 바꿈(`Pure.slotState` — 빈 칸·보통·고른 칸·고른 칸인데 바뀜). 값이 같은 다른 칸은 보통, 고른 칸을 고치면 파란색 그대로 + `이름 •`.
- 특정 색(빨간 물체만)을 골라 바꾸는 건 하지 않는다 — 매 프레임 다시 그려야 해 발열·배터리 부담(사용자에게 설명함).

## 파일별 설명

- `VideoFx.java` — 영상 화질 개선 (AI 아님, 효과 덧씌우기): 설정 `Prefs.VIDEO_FX`("on=0;grain=30;sharp=40;color=20;scan=0;grid=0;max720=0") 읽기·쓰기는 `VideoFx.Pure` → `tests/VideoFxCheck.java`. 설정 창 `showDialog`(아래쪽·옅은 어둡게, 체크+세기 슬라이더, 누르고 있으면 원본). 페이지 쪽은 `video_fx.js`, 넣기는 `pageScript`(홈 제외, `script()`, 꺼져 있으면 빈 글)

## 720p 이하 영상에서만 (2.0.25 — 사용자 요청) · **2.0.63에 뺌 (기록)**

작은 영상(쇼츠·릴스·저화질)에만 효과를 걸어 데이터·발열을 아끼는 스위치.

- 설정 창(`showDialog`)의 켜기 스위치 아래 **`720p 이하 영상에서만 적용`** — `Prefs.VIDEO_FX`의 `max720`(0/1).
  `VideoFx.Pure.KEYS`·`DEFAULTS`의 마지막 칸이고 **효과 세기가 아니다**(`Pure.active`는 `on` + 세기 5칸만 본다, `EFFECTS = 5`).
- 기준은 **짧은 쪽**(`Math.min(videoWidth, videoHeight) ≤ 720`) — 세로 쇼츠·릴스도 포함된다(`Pure.fitsMax720`).
- **초기 0px 깜빡임 방지**: 해상도를 아직 모르면(`videoWidth`·`videoHeight`가 0) **걸지 않고 기다린다** —
  0px 영상에 걸었다 벗기며 깜빡이지 않는다.
- **화질 전환**: 재생 중 720p → 1080p로 바뀌면 그 틱에서 필터(선명·색감)·그레인·가로줄·격자 층을 **깨끗이 벗긴다**
  (`clearAll` → `applyFilter(null)` + `placeLayers(0)` + rAF 취소). 다시 720p 이하로 내려오면 또 건다.

## 함정·설계 메모

- **영상 화질 개선 (`VideoFx` + `video_fx.js`):** 영상에는 **`style.filter`만** 건드림 (선명하게 = SVG feConvolveMatrix 언샤프 `#myb-fx-sharp`, 색감 = contrast·saturate) — aspect.js·video_zoom.js가 쓰는 다른 속성과 겹치지 않게. 원래 filter 뒤에 붙이고, 끄거나 대상이 바뀌면 원래 값으로 (페이지가 그사이 바꿨으면 그 값을 새 원래 값으로). **style.filter는 브라우저가 글을 정리해서 돌려줌**(따옴표·`1.250`→`1.25`) → 넣은 글과 비교하면 '페이지가 바꿈'으로 오해해 filter가 끝없이 쌓였음 → 다시 읽은 값(`mine`)과 비교. 그레인(128px 노이즈 타일, mix-blend-mode:overlay, 80ms마다 자리 흔들기)·가로줄·격자는 영상 그림 칸(object-fit contain이면 검은 띠 제외)에 맞춘 fixed 층(z-index 최대, 터치 통과)을 매 프레임 맞춤 — html 끝에 붙여 확대한 영상(`data-myb-lift`)보다 위. 대상은 250ms마다 다시 고름(확대 > 재생 중 > 넓이). 진짜 전체화면은 영상을 품은 칸이면 그 안에 층, 영상 자체면 filter만. **실기기 성능(특히 선명하게 SVG 필터)은 확인 못 함** — 무거우면 선명하게부터 줄일 것.
- **타이머:** `video_fx.js`의 250ms·층 rAF는 켜져 있을 때만(원래부터, 꺼지면 `stopAll`). 이번 배터리 정리에서 바꾸지 않음.
- **2.0.29 — SVG 필터도 `createElementNS`로:** 유튜브는 `require-trusted-types-for 'script'`를 강제해 `svg.innerHTML = '<filter…>'` 대입이 `TypeError`로 죽는다(카드·효과가 통째로 안 걸림). `#myb-fx-sharp`(filter) + `feConvolveMatrix`를 SVG 네임스페이스로 만들어 붙이고 속성은 `setAttribute`로 — 이 파일에 HTML 대입 싱크 0건. 웹 테스트 `test_trusted_types_sinks`가 진짜 CSP 헤더 밑에서 필터 요소의 네임스페이스·kernelMatrix·`securitypolicyviolation` 0건을 본다.

## 화질 필터 (2.0.61 — 별개 기능, 화질 개선은 그대로)

- 사용자 요청·시안 승인: 사진 앱 필터처럼 영상 분위기를 통째로. 6가지 = 80년대 비디오 · 옛날 필름 · 빛바랜 폴라로이드 · 따뜻한 노을 · 영화 같은 청록 · 흑백 (+ 원본).
- 파일: `VideoFilter.java`(Feature — 고르는 창·작은 그림·제어창 알약·pageScript) + `assets/js/video_filter.js`. 설정 `Prefs.VIDEO_FILTER`(int, 0 = 원본) — **끌 때까지 모든 영상에 유지**(페이지마다 다시 넣음).
- 여는 곳: `더보기 › 영상 › 화질 필터`(목록·바둑판, `M_VIDEO_FILTER = 45`) + 전체화면 제어창 2줄 `필터` 알약(켜져 있으면 파란 글자, 고르는 동안 3초 숨김 멈춤).
- 고르는 창: 같은 장면(앱이 Canvas로 그림)에 필터를 씌운 그림 6장, 누르면 바로 적용·창은 열린 채, `원본으로` 버튼. 그림의 색은 `Pure.look`(W3C CSS filter 행렬을 그대로 곱함 — `VideoFilterCheck`), 줄무늬·알갱이·비네트·색 막은 `overlays`.
- **2.0.62:** ① **강도 막대**(0~150%, 처음 100, 필터마다 따로 `Prefs.VIDEO_FILTER_K + 번호`) — 색은 함수마다 '그대로' 값(sepia·grayscale·hue·blur = 0, 나머지 1)에서 강도만큼 옮기고, 겹친 층은 투명도(100% 넘으면 1). 0%면 색·층 없음. `__mybFilter(번호, 강도)`. ② 필터 4개 더(번호는 아래에 이어 붙임 — **앞 번호를 바꾸지 말 것**, 폰에 저장된 값): 7 80년대 미국 영화 · 8 80년대 드라마 · 9 깨끗한 흑백(층 없음) · 10 영화관 필름(고운 알갱이·번짐·비네트·영사기 깜빡임). ③ 80년대 비디오를 덜 인위적으로(사용자): 색을 덜 진하게·더 뭉개지게, 진한 줄무늬 → 아주 옅은 줄 + **움직이는 테이프 노이즈**(두 프레임마다 자리 흔들기) + 천천히 내려가는 트래킹 띠. 알갱이 층은 모두 움직인다(`.myb-flt-grain`). 그림 10장 = 2칸 5줄, 길면 창 안에서 위아래로.
- `video_filter.js`: 대상 = 보이는 가장 큰 영상(250ms마다). **색은 영상 `style.filter`에 우리 몫이 없을 때만 뒤에 덧붙이고, 끌 때 우리 몫만 뺀다** — 화질 개선(`video_fx.js`)도 filter를 쓰며 "페이지가 바꾼 값"을 새 원래 값으로 삼으므로, 늘 다시 쓰면 둘이 서로 덧붙여 끝없이 길어진다(`test_video_filter`가 1초 동안 안 늘어나는지 확인). 겹친 층 `#myb-filter-layer`(fixed, 터치 통과, 매 프레임 영상 칸에 맞춤), `▶ PLAY`·날짜 글씨는 폭 300px 이상에서만. HTML 문자열 없음(Trusted Types).

