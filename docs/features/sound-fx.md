# 🎵 음장 효과 + 이퀄라이저 (2.0.75)

> 사용자 요청: 음장 효과(원음·영화관·콘서트홀·저음 강조·목소리 또렷·3D 넓게·밤 모드) + 마지막에 음역대별 이퀄라이저.
> "문제가 되거나 싱크가 안 맞으면 뺄 수 있게, 음장 효과 쪽만 따로 모아 제거해도 구조에 영향이 없게."

## 관련 파일 (음장 묶음 — 빼려면 이것들만)
- `SoundFx.java` (Feature) — 저장값·창·제어창 `음장` 알약. `Pure`는 `tests/SoundFxCheck.java`
- `assets/js/sound_fx.js` — `window.__mybSoundFx(p, k, eq)` · `__mybSoundFxInfo()`
- 웹 테스트 `tests/web/test_video.py` `test_sound_fx`·`test_sound_fx_level`, 정적 검사 `check_sound_fx_275`
- **연결 자리** (뺄 때 같이 지움): `MainActivity` 필드·`features` 한 줄 · `Js.SOUND_FX` 한 줄 · `VideoControls` 알약 세 줄 · `MenuGrid` 칸 · `MenuDialogs` case·목록 줄 · `BrowserMenu.M_SOUND_FX`
- `Prefs.SOUND_FX`(효과 번호, 0 원음) · `SOUND_FX_K`+번호(강도 0~100, 처음 60) · `SOUND_FX_EQ`("0,0,0,0,0,0,0")

## 공유 소리 통로 `assets/js/audio_hub.js` (남겨 둠)
영상 하나의 소리는 `createMediaElementSource`로 **한 번만** 잡힌다(두 번째는 오류) → 싱크 조절과 음장이 따로 잡으면 나중 것이 멈춘다.
그래서 통로 하나가 잡는다: `미디어 → src → fxIn ─(끼움 자리)→ fxOut → delay(싱크) → 스피커`.
- 음장은 `setInsert(ch, in, out)`로 끼우고, 꺼지면 `null`로 빼서 그냥 통과. 싱크는 `ch.delay` 지연만.
- 누가 먼저 잡든 `onLink`로 둘 다 자기 설정을 얹는다(싱크 `adopt`, 음장 `apply`).
- 무음 방지 `safeSrc`(이 페이지가 만든 blob·같은 출처·crossorigin만), 멈춘 컨텍스트는 resume 뒤 연결 — 예전 av_sync.js에 있던 것을 그대로 옮김.
- 음장을 지워도 통로는 그냥 통과라 싱크는 그대로. `AvSync`는 `Js.AUDIO_HUB + Js.AV_SYNC`로 넣는다.

## 음장 묶음 (sound_fx.js)
`in(스테레오로·여유 감쇠) → EQ 7단(60·150·400·1k·2.4k·6k·15k, 양끝 shelf) → 효과 음색 3단 → 넓히기(좌우 섞기) → [마른 소리 + 잔향 Convolver] → 밤 모드 압축 → 안전 리미터 → out`
- 잔향 응답은 코드로 만든 잡음 감쇠(방 1.1초·홀 2.6초), 처음 쓸 때 한 번.
- 값이 바뀌면 노드를 다시 만들지 않고 `setTargetAtTime`으로 값만.
- 리미터·밤 모드 압축은 몇 ms 앞을 보고 줄이므로 소리가 그만큼 늦을 수 있다 → 싱크 막대로 맞추거나 음장을 끈다.

## 창
색감 창처럼 화면 아래 낮은 띠(뒤 어둡게 안 함): 효과 칩 한 줄(옆으로 밀기) · 설명 · 스크롤(강도 + 이퀄라이저 7줄) · [EQ 처음대로] [끄기] [닫기].
움직이는 대로 바로 저장·적용. 켜는 곳: 영상 조절 창 `음장` 알약, 더보기 › 영상 `음장 효과` 칸.

## 한계·폰에서 확인할 것
- 교차 출처 영상·iframe 속 영상은 효과가 안 걸린다(원래 소리 그대로).
- 백그라운드 재생 중 AudioContext가 멈추지 않는지, 블루투스에서 지연이 느껴지는지는 폰에서만.
- 부하는 `부하 표시`(2.0.74)의 `끊김` 숫자로 본다(페이지 쪽 일은 CPU 칸에 거의 안 잡힘).
