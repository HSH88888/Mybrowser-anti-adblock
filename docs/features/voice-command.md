# 🎤 말로 이동·명령 (하단 마이크)

## 관련 파일

- `app/src/main/java/com/hsh/mybrowser/VoiceCommand.java` — 하단 🎤 칸 · 음성 인식 창 열기 · 결과 받기 · 말 → 명령/사이트/검색/입력 · 확인 창 (`implements Feature`, 순수 로직은 `VoiceCommand.Pure`)
- `app/src/main/assets/js/voice_fill.js` — 현재 페이지 입력칸에 글자를 넣는 페이지 스크립트(`__mybFill(글자, 검색인가)`) · `Js.VOICE_FILL`로 읽음
- `app/src/main/java/com/hsh/mybrowser/VoiceShortcutAdd.java` — 사이트 사전 `Pure.SITES`·이름 다듬기 `Pure.clean`·Daum 검색 `findOnWeb` 을 빌려 씀 (말로 바로가기 추가와 같은 사전)
- `app/src/main/java/com/hsh/mybrowser/BrowserBars.java` — 하단 7칸 중 4번째 칸이 `a.voiceCmd.buildBottomItem()`; 이동은 `a.bars.go(url)`·`a.bars.searchUrl(q)`
- `app/src/main/java/com/hsh/mybrowser/BrowserMenu.java` — "더보기" 명령이 여는 카드 (`MenuDialogs`는 그 카드의 목록 내용·창들)
- `app/src/main/java/com/hsh/mybrowser/MainActivity.java` — 필드 한 줄 · `features` 한 줄 · `onActivityResult` 한 줄(`voiceCmd.onResult`)
- `app/src/main/AndroidManifest.xml` — `<queries>`의 음성 인식 두 줄 (없으면 인식기를 못 찾음)
- `app/src/main/res/drawable/ic_mic.xml` — 하단 칸 아이콘
- `tests/VoiceCommandCheck.java` — `Pure` 확인 (안드로이드 없이 돎)
- `docs/features/voice-shortcut.md` — 같은 사전을 쓰는 '말로 바로가기 추가'

## 무엇을 하나

하단 `마이크`(🎤)를 누르면 시스템 음성 인식 창이 뜬다(ko-KR). 말한 문장을 세 갈래로 나눈다.

| 말 | 하는 일 | 확인 |
|---|---|---|
| "뒤로", "앞으로", "홈", "새로고침" | 화면 이동 | 바로 |
| "읽어줘", "번역해", "AI 질문", "자동 스크롤", "더보기" | 그 기능 켜기/메뉴 열기 | 바로 |
| "구글로 이동", "네이버 메일", "지메일", "유튜브 열어줘" | 사전에서 찾아 이동 | **"구글로 이동하시겠습니까?" [취소] [이동]** |
| 사전에 없는 이름 ("경기도청으로 이동") | 다음(Daum) 무료 검색으로 공식 주소를 찾아 이동 | "경기도청으로 이동하시겠습니까?" |
| 그래도 못 찾음 | 지금 검색엔진으로 검색 | "경기도청을 검색하시겠습니까?" |
| "유튜브에 아이유 검색해 줘", "쿠팡에서 생수 찾아줘", "네이버에 동탄 날씨 검색" (1.0.95) | 그 사이트의 검색 주소로 바로 검색 (구글로 빠지지 않음) | **"유튜브에서 '아이유' 검색할까요?" [취소] [검색]** |
| 지금 사이트에서 "아이유 검색해 줘" — 보고 있는 곳이 검색을 지원하는 사이트(1.0.95) | 그 사이트에서 검색 (예: 유튜브를 보고 있으면 유튜브 검색) | "유튜브에서 '아이유' 검색할까요?" |
| 지금 사이트에서 "아이유 검색해 줘" — 그 밖의 사이트(1.0.95) | 그 페이지의 검색창에 넣고 제출 (없으면 지금 검색엔진으로) | "현재 화면에서 '아이유' 검색할까요?" |
| "검색어 홍길동 입력해 줘", "여기에 아이유 입력해 줘", "홍길동 쳐줘" (1.0.95) | 사이트를 옮기지 않고 지금 페이지의 입력칸에 **글자만** 넣기 | "현재 화면에 '홍길동' 입력할까요?" |

- **말한 것만으로 페이지를 옮기지 않는다.** 음성 인식은 한 글자씩 틀리기 때문에, 사이트는 늘 한 번 물어보고
  [이동]을 눌러야 옮긴다. 브라우저 명령(뒤로·홈 등)은 되돌릴 수 있는 화면 일이라 바로 실행한다.
- **확인 창은 1.0.90부터 둥근 카드** — `SheetUi.confirmSite(a, 이름, 주소, Pure.siteQuestion(이름), "이동", …)`.
  파비콘/첫 글자 배지 + 사이트 이름 + 도메인 + "…이동하시겠습니까?" + [취소]/[이동] 50:50, 폭 `min(화면폭−32dp, 380dp)`.
  검색 확인(`askSearch`)도 같은 카드([취소]/[검색])이며, 말로 바로가기 추가(`VoiceShortcutAdd`)와 한 모양을 쓴다.
- 확인 창의 조사는 받침에 맞춘다 — `Pure.siteQuestion("구글")` = "구글로 이동하시겠습니까?",
  `Pure.siteQuestion("다음")` = "다음으로 이동하시겠습니까?", `Pure.searchQuestion("경기도청")` = "경기도청을 검색하시겠습니까?".
- 사전은 `VoiceShortcutAdd.Pure.SITES`(80여 곳, 메일은 네이버 메일 `mail.naver.com`·지메일 `mail.google.com`·다음 메일 `mail.daum.net`).
  별칭이 겹치지 않는지는 `tests/VoiceShortcutCheck.java`가 확인한다.
- 인식기가 없는 기기에서는 "이 폰에서는 음성 인식을 쓸 수 없어요"만 알린다 — `RECORD_AUDIO` 권한은 쓰지 않는다
  (시스템 인식 창이 마이크를 처리). 인식 창을 취소하면 아무 일도 하지 않는다.

## 함정

- **알아듣는 순서**(`handle`): 명령 → 사이트 지정 검색 → 검색·입력 → 사이트 이동 → 못 찾으면 검색. 앞의 것이 먼저다 —
  "유튜브에 아이유 검색해 줘"를 사이트 이동으로 보내면 유튜브 홈으로 갈 뿐이므로 순서를 바꾸지 말 것.
- **`Pure`에 안드로이드 import 금지** — `tests/VoiceCommandCheck.java`가 JDK로 돌린다(`CLAUDE.md` 함정).
- **사이트 지정 검색(1.0.95)은 조사가 붙어야 사이트로 본다** (`Pure.headSite`·`Pure.SITE_PARTICLES`).
  "유튜브에서 아이유 검색"은 사이트, "다음 주 날씨 검색"의 '다음'은 **사이트가 아니다**(조사 없음) —
  그래서 조사 없는 "유튜브 아이유 검색"은 일부러 알아듣지 않는다. 사이트 이름·별칭은 `VoiceShortcutAdd.Pure.SITES`(80여 곳)를 그대로 쓰고,
  **검색 주소를 아는 곳만** `SearchUrls.Pure.SITE_URLS`에 있다(1.0.97에서 `VoiceCommand.Pure.SEARCH_URLS`를 그 한 곳으로 옮겼다). 여기 없는 사이트("인스타그램에서 …")는 사이트 검색으로 보지 않고 원래 길(페이지 검색·이동 확인)로 흘려보낸다.
  새 사이트를 넣을 때는 `SearchUrls.Pure.SITE_URLS`의 이름을 `SITES`의 이름과 **똑같이** — 다르면 "말로 이동"과 따로 논다(`tests/VoiceCommandCheck.java`가 확인).
- **지금 사이트 판단은 호스트로** (`Pure.SITE_HOSTS`). 좁은 호스트를 먼저 둔다(`music.youtube.com` → `youtube.com`, `map.naver.com` → `naver.com`).
  `Pure.hostOf`는 `www.`를 떼고 포트·경로를 버린다. 홈(`file:///android_asset/home.html`)은 호스트가 없어 `""` → 페이지 입력 대신 검색 확인으로 간다.
- **사이트 이름만 말하고 "검색해 줘"를 붙이면 검색어가 없다**: "네이버에서 검색해 줘"는 `Pure.fill`의 `Pure.isOnlySite`가 걸러
  예전처럼 "네이버로 이동하시겠습니까?"로 간다.
- **`isOnlySite`는 `fill`에만 쓴다 (1.0.130 — 사용자 제보):** `headSite`·`siteSearch`는 앞에서 **사이트 이름+조사를
  이미 떼어낸 뒤**의 검색어를 보므로, 그 검색어가 다른 사이트 이름이어도(예: "유튜브에서 넷플릭스 검색해 줘"의 `넷플릭스`)
  막지 않는다 — 막으면 사이트 지정 검색이 아니게 되어 지금 사이트(유튜브)에서 "유튜브에서 넷플릭스"를 검색하는
  확인 창이 뜬다(실제 제보). 빈 검색어만 `q == null || q.isEmpty()`로 막는다. `tests/VoiceCommandCheck.java`가 회귀를 확인한다.
- **검색 동사 뒤 꼬리는 어미 목록으로만** (`Pure.POLITE_ENDINGS`·`Pure.isPoliteEnding`): 예전에는 "24자 이내 + 허용 글자 집합"으로 봐서
  `"서울시 검색어"`의 `어`를 어미로 인정하고 `검색`을 동사로 잘라 검색어를 `"서울시"`로 만들었다. 지금은 목록에 있는 형태
  (`줄 수 있겠니`·`주시겠습니까`·`주실래요`·`볼래요`·`찾아줘` …)만 어미로 보므로 `검색어`·`검색창`·`검색을`은 검색 명령이 아니다 —
  `"서울시 검색어"`는 아무 명령도 아니고(사이트 조회·검색 확인으로 흘러간다), `"서울시 검색어 검색해 줘"`는 검색어를 통째로 보존한다.
  새 말투가 안 먹으면 **허용 글자 집합을 다시 넓히지 말고 이 목록에 한 줄 추가**한다(`tests/VoiceCommandCheck.java` 12번).
- **페이지 입력은 `assets/js/voice_fill.js`**(자바에 긴 JS 문자열 금지). 값은 `HTMLInputElement.prototype`의 value setter로 넣고
  `input`·`change`를 직접 보낸다 — `el.value = '…'`만 하면 React·유튜브 같은 SPA에서 화면 값이 안 바뀐다(`tests/web/test_misc.py`가 확인).
  검색이면 `form.requestSubmit()` → form이 없으면 Enter 키 이벤트. 돌려주는 값 `'ok'`/`'nosearch'`로 자바가 "못 찾음"을 안다.
  검색인데 칸이 없으면 **지금 검색엔진**(`a.bars.searchUrl` — 주소창과 같은 곳, 설정에 따라 네이버/구글/다음)으로 넘어간다.
- **인식 결과 알림은 `Feature`에 없다** → `MainActivity.onActivityResult` 한 줄(`voiceCmd.onResult(...)`)로 넘긴다.
  이 한 줄은 `static_checks.py`의 '기능 연결' 검사 대상 알림 지점이 아니다. 다른 알림(생명주기·페이지)에 끼워 넣지 말 것.
- **요청 번호** `VoiceCommand.REQ_VOICE = 13` — `MainActivity.REQ_FILE`(11)·`VoiceShortcutAdd.REQ_SPEECH`(12)와 겹치지 않게.
- **명령은 정확히 일치할 때만** (`Pure.command`): 공백·문장부호를 지우고 공손한 꼬리("해줘"·"가줘"·"요")를 뗀 뒤
  낱말 목록과 같은지 본다. 그래야 "다음"(다음 사이트)이 "다음 페이지"(앞으로)로 잘못 잡히지 않는다 —
  `다음`은 일부러 명령 목록에서 뺐다. 명령 목록에 사이트 이름이 될 수 있는 낱말을 넣지 말 것.
- **사이트 이름 꼬리 떼기** (`Pure.siteQuery`): `VoiceShortcutAdd.Pure.clean` 다음에 "~로 이동"·"~으로 가줘"·"로"·"으로"를
  뗀다(뗀 뒤 두 글자 이상 남을 때만). "구글로 이동" → "구글". `MOVE_TAILS`에만 있는 말("이동")만 말하면 빈 값 → "무슨 말인지 모르겠어요".
- **검색은 백그라운드 스레드**(`ExecutorService`)에서, 화면·창은 `a.runOnUiThread`에서. `seq`로 늦게 온 결과를 버린다.
- Daum이 markup을 바꾸면 `VoiceShortcutAdd.Pure.parseDaum`만 고치면 된다 (이 파일은 그 함수를 그대로 쓴다).

## [검색] · [다른 사이트] (2.0.47)

사이트 확인 카드(`VoiceCommand.ask`) — [취소] [이동] · [☆ 바로가기 추가 후 이동] 아래에 두 칸 줄 **[검색] [다른 사이트]**
(사용자 요청: "gtp"가 경기테크노파크로 나왔을 때 바로 고르게).

- **검색** — 말한 낱말(`stripParticle`)을 지금 검색엔진(`a.bars.searchUrl`)으로.
- **다른 사이트** — 다음 검색 후보(`VoiceShortcutAdd.findAllOnWeb`, 최대 5개·도메인 겹침 없음)의 다음 것(`Pure.nextOther`, 지금 사이트와 같은 곳은 건너뜀).
  사전에서 찾은 사이트(후보 없음)면 그때 웹 후보를 찾아 같은 사이트를 뺀다(`Pure.withoutHost`). 다 떨어지면 "검색하시겠습니까?" 카드.
- 카드 모양은 `SheetUi.confirmSite` 12인자판(넓은 버튼 + 두 칸 줄). 10인자판(말로 추가의 '이 사이트 아님 · 웹 검색')은 그대로 동작.
- 사전 `챗지피티` 별칭에 `gtp`·`지티피`·`쳇GPT`·`쳇지피티`(음성 인식이 자주 바꿔 적는 말).
