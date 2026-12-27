# 유튜브 (youtube.com · m.youtube.com · youtu.be)

## 들어가는 코드

| 코드 | 언제 | 하는 일 |
|---|---|---|
| `yt_ad_reload.js` ← `AdBlock` (**1.0.5 끔**) | — (1.0.5부터 `pageScript`가 넣지 않음 · 자산만 보존) | 1.0.5는 자동 새로고침 없이 `yt_ad_scrub.js`로만 처리 |
| (2.0.48) `yt_ad_reload.js` ← `AdBlock` | 광고 차단 켬 + 영상(`/watch`·`/shorts`) | 광고면 새로고침 — **기본은 횟수 제한 없음**, 옵션(`영상 › 광고 새로고침 횟수 제한`, 기본 꺼짐)을 켜면 **영상당 5번**(2.0.80). 쿨다운 4초, 1초 넘게 보여야 광고로 인정. **전체화면이면 새로고침하지 않고 그 자리에서 넘김**(건너뛰기 누르기 / 음소거+끝으로+16배속, 끝나면 되돌림, 2.0.52). 감지 알림 `Bridge.ytAdEvent` |
| 첫 영상 1회 새로고침 ← `YouTubeTools` (**1.0.5 제거**) | — | — |
| `yt_unmute.js` · `yt_quality.js` · `shorts_next.js` ← `YouTubeTools` | 영상·쇼츠 | 새로고침 뒤 음소거 풀기 · 화질 · 쇼츠 자동 넘김 |
| `yt_resume.js` ← `YouTubeResume` | 설정 켬 | 보던 곳부터 |
| **이중 자막 확장** `ext_yt_lr.js` ← `ExtensionHub` | 확장 켬 + 유튜브 | 자막 카드·사전·단어장·전체화면 오버레이 |
| `force_zoom.js` | **유튜브에는 안 넣는다** | — |

## 사이트 성질

- **Trusted Types CSP**(`require-trusted-types-for 'script'`) — `innerHTML`·`DOMParser`도 막힌다.
- SPA — 영상이 바뀌어도 페이지는 그대로(`doUpdateVisitedHistory` → `onUrlChanged`).
- 구글 번역 무료 주소는 자주 **429** → 백업 순서(clients5 → mymemory). 구글 TTS는 **Referer가 붙으면 404** → 앱이 Referer 없이 받아 재생.
- 플레이어 아래 스폰서·컴패니언 배너는 **거의 모든 영상**에 뜬다.

## 지킬 것

- **이중 자막은 확장 — 브라우저 본체와 별개 구조**(사용자 지시). 저장소는 `SharedPreferences("myb_ext_vocab")`(`Prefs`와 다른 파일). 본체 파일(`MainActivity`·`BrowserBars`·`FullscreenBar` 등)에 자막 코드를 넣지 않는다. Bridge 확장 함수는 확장 켜짐 + 유튜브(`vocabOk`)일 때만.
- **전체화면·앱이 화면 밖(백그라운드 재생)일 때는 절대 새로고침하지 않는다** — 전체화면이 풀리고(2.0.52), 화면 밖 새로고침은 다시 재생되지 않아 멈춘다(2.0.53). 백그라운드 재생 중엔 `keep_visible.js`가 `document.hidden`을 늘 false로 속이므로 페이지 스스로는 화면 밖인지 모른다 → 앱이 `__mybYtAdBg`로 알려 준다.
- 넘기는 동안 전체화면 안에 안내판 + [전체화면 나가기](2.0.53) — 넘기는 사이 유튜브 버튼이 사라져 빠져나갈 길이 없었다.
- **1.0.5부터 자동 새로고침은 없다** — 첫 영상 1번·광고 새로고침(`yt_ad_reload.js`)을 모두 꺼서 페이지 새로고침 없이 순수 차단(`YtAdBlock`·`yt_ad_scrub.js`)만으로 동작한다. **스폰서 배너 새로고침은 다시 넣지 말 것**(2.0.44 — 영상마다 자막 카드 초기화).
- **1.0.10 소리 복원 (패치한 영상만 `muteOnStart: true` → false)** — 1.0.9 실기기에서 광고 0건·즉시 재생은 성공했지만 2번째 영상부터 `muted: true`로 시작했다. `eAFgAQ`가 무음 미리보기 컨텍스트라 서버가 응답의 `playerConfig.audioConfig.muteOnStart: true`를 내려보낸다. `yt_ad_scrub.js`가 `params = eAFgAQ`를 건 요청의 `videoId`(최상위 또는 `playerRequest.videoId`)를 최근 30개 `patchedVids`에 기억해 두고, `/youtubei/v1/player`·`/get_watch` 응답 글·XHR `responseType=json`·`JSON.parse` 훅·`ytInitialPlayerResponse`에서 `videoDetails.videoId`가 `patchedVids`에 있는 영상만 `muteOnStart: true` → `false`로 되돌린다(`muteCleared`·`patchedVidCount` 계측 · 미리보기·호버 프리뷰 영상은 그대로 무음 · 실패 시 원본 그대로).
- **1.0.9 근본 무광고 (요청 `params: eAFgAQ` + 응답 `no_ads` 키 이름 치환 + `ytInitialPlayerResponse` 정리)** — `yt_ad_scrub.js` 가 `/youtubei/v1/player`·`/get_watch` 요청(문자열·`Uint8Array`·`ArrayBuffer`·`new Request`·`XHR.send`·gzip `TextEncoder` 훅)에 `contentPlaybackContext` 가 있는 일반 영상 요청만(쇼츠 제외) `params = "eAFgAQ"` 를 걸고 `context.client.configInfo.appInstallData` 를 지운다(`lactMilliseconds` 등 기존 필드 보존 · 실패 시 원본 통과 · `reqPatched`·`reqErrors`). 응답 JSON 글은 키 이름만 `"adPlacements"`→`"no_ads"` · `"adSlots"`→`"no_ads_slots"` · `"playerAds"`→`"no_ads_player"` 로 바꾸며 `adBreakHeartbeatParams`·`adBreakParams` 는 그대로다(fetch 새 `Response` 헤더 `content-length`·`content-encoding`·`transfer-encoding` 삭제 · 에러 시 원본 · XHR 게터). `ytInitialPlayerResponse` 의 `adPlacements`·`playerAds`·`adSlots` 는 초기 객체와 setter 로 들어오는 객체 모두 `undefined` 로 정리한다(`initialPruned`). `.ad-showing` 즉시 넘기기(음소거·`d - 0.1`·16배속·스킵 클릭·100ms)는 **최후 안전망으로만** 남는다. `ad.js` 원본 통과·서로게이트·광고 경로 차단은 그대로.
- **1.0.8 (2안) 응답 원본 통과 · `.ad-showing` 즉시 넘기기** — 1.0.7 실기기 로그에서 빈 배열 `[]`로 바꿔도 `get_watch` 뒤 16.1초 멈춤이 그대로여서(끄면 0초 재생) `yt_ad_scrub.js` 의 `get_watch`·`player` 응답 변조를 모두 끄고 원본 그대로 통과시킨다(`scrubMode: "skip-only"` · `scrubbed: 0` · `fields: 0` · `adSkipCount`). `YtAdBlock` 의 `ad.js` 빈 스텁도 없애고 `isPlayerAdScript` 로 원본을 그대로 통과시킨다. 대신 `.ad-showing`·`.ad-interrupting`·보이는 `.ytp-ad-player-overlay` 가 뜨면 0~100ms 안에 음소거(끝나면 원래 muted 복원)·`currentTime = Math.max(0, d - 0.1)`·임시 16배속(끝나면 원래 값 복원)·스킵 버튼 클릭으로 넘긴다(광고 중에만 100ms 폴링, 이동 직전 광고 상태 재확인). `ad_status.js`·`pagead/id` 서로게이트와 `/api/stats/ads`·`/ytcs/adview`·`/ytcs/adinteraction`·`/pagead/`·`/measurement/follow_on/` 차단은 그대로.
- **1.0.7 광고 칸 빈 배열 (17초 멈춤 수정)** — `yt_ad_scrub.js`는 `/youtubei/v1/player`·`get_watch` 의 `adPlacements`·`playerAds`·`adSlots` 를 `delete` 하지 않고 빈 배열 `[]` 로 바꾸고, `adBreakHeartbeatParams`·`adBreakParams` 는 건드리지 않는다(지우면 player-plasma 가 영상 시작을 붙잡고 17초쯤 멈춤 — 1.0.6 실기기 로그). 이미 `[]` 이면 세지 않는다.
- **1.0.6 지연 계측** — `yt_ad_scrub.js`가 차단·스크럽·재생 동작을 바꾸지 않고 시간만 잰다: `timings`(최근 20건 fetch — `kind`·`at`·`wall`·`netMs`·`textMs`·`scrubMs`·`bytes`·`fields`) · `videoEvents`(최근 25건 `<video>` 수명주기 `loadstart`·`loadedmetadata`·`canplay`·`playing`·`waiting`·`stalled`·`emptied` — `rs`·`ns`·`ct`·`dur`·`paused`·`muted`). 둘 다 `__mybYtAdScrubInfo()`로 광고 데이터 추출 `ytAd`에 그대로 실린다.
- **광고 새로고침 횟수 제한은 기본 꺼짐(무제한, 2.0.80)** — 무한 루프가 걱정될 때만 켜서 영상당 5번으로 통제한다. 스위치를 누르면 `AdBlock.applyAdLimit()`이 열린 탭에 바로 알리고(`__mybYtAdLimit`), 새 페이지에는 `pageScript`가 값을 넣는다. 제한 끔/켬을 전제로 한 새 코드를 넣을 때 둘 다 확인할 것.
- 기본 자막 숨김은 `visibility:hidden`·`opacity:0` — `display:none` 금지(실시간 CC를 읽는 `textContent`가 비어 자막이 죽는다).
- 전체화면 오버레이 버튼 줄을 다시 배치할 때는 **예전 줄에서 떼고 붙인다**(2.0.46).

## 바른 화면 (사용자 기준)

- 이중 자막 카드: 제목 "이중 자막 · 백업 번역", 버튼 `이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 · 접기`, 사전 카드 `☆ 즐겨찾기 · ⭐ 단어장 · 네이버 사전 ↗`, 담은 단어 금빛 — 스크린샷 **45833**(2.0.40 모양).
- 전체화면: 하단 가운데 자막 바, 위 줄 `이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 문장 · 85% · 끄기` — 45843.

## 사고 이력

| 버전 | 증상 | 원인 | 고침 |
|---|---|---|---|
| 2.0.28 | 실제 사이트에서 자막 카드가 안 뜸 | Trusted Types — `innerHTML`·`DOMParser` | DOM API·정규식 파싱 |
| 2.0.36→2.0.37 | 여러 수정이 섞여 사용자가 되돌림 지시 | 요청 밖 변경 | 2.0.35로 되돌리고 요청한 두 가지만 |
| 2.0.41→2.0.44 | 영상마다 페이지가 새로 고쳐짐 | 스폰서 배너 새로고침 | 제거 |
| 2.0.53 | 백그라운드 재생이 가끔 멈춤 · 넘기는 동안 아무것도 안 눌림 | 화면 밖에서 광고 새로고침(keep_visible 때문에 화면에 있는 줄 앎) · 넘기는 사이 유튜브 버튼 없음 | 화면 밖도 그 자리에서 넘기기 · 전체화면 안내판 |
| 2.0.52 | 재생목록 전체화면이 광고마다 풀림 | 광고 새로고침이 전체화면 영상 요소를 없앰 | 전체화면이면 그 자리에서 넘기기 |
| 2.0.40→2.0.46 | 전체화면 `자막 ON` 누르면 앱 종료 | 부모 있는 뷰를 다시 `addView` | 예전 부모에서 떼기 |

## 테스트

`tests/web/test_youtube.py`(광고 새로고침·감지 알림·전체화면 넘기기·CSP·이중 자막) · `tests/YtVocabCheck.java` · `tests/VideoControlsCheck.java`(`adNotice`) · `tests/checks/vocab.py`.
