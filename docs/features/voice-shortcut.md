# 🎤 말로 바로가기 추가 (voice-shortcut)

## 관련 파일

- `app/src/main/java/com/hsh/mybrowser/VoiceShortcutAdd.java` — 음성 인식 창 열기 · 결과 받기 · 사전/검색으로 사이트 찾기 · 담기 (`implements Feature`, 순수 로직은 `VoiceShortcutAdd.Pure`)
- `app/src/main/java/com/hsh/mybrowser/ShortcutFolderSheet.java` — 폴더 카드 머리의 🎤 버튼 (지금 고른 홈/폴더에 담김, 1.0.90)
- `app/src/main/assets/home.html` — 홈 그리드의 `🎤 말로 추가` 타일 (`+ 추가` 바로 옆 칸, 창을 거치지 않고 곧바로 `B.voiceShortcut()`)
- `app/src/main/java/com/hsh/mybrowser/Bridge.java` — `voiceShortcut()` (홈에서만)
- `app/src/main/java/com/hsh/mybrowser/MainActivity.java` — 필드 한 줄 · `features` 마지막 한 줄 · `onActivityResult` 한 줄(인식 결과 넘김)
- `app/src/main/AndroidManifest.xml` — `<queries>`의 음성 인식 두 줄 (없으면 인식기를 못 찾아 늘 '직접 입력'으로 감)
- `app/src/main/res/drawable/ic_mic.xml` — 시트 줄 아이콘
- `tests/VoiceShortcutCheck.java` — `Pure` 확인 (안드로이드 없이 돎) · `tests/fixtures/voice-daum*.html` — Daum 결과 조각
- `docs/features/shortcuts-folders.md` — 담기는 곳(저장 형식·폴더 규칙)

## 무엇을 하나

홈의 `🎤 말로 추가` 타일(또는 바로가기 카드 머리의 🎤)을 누르면 시스템 음성 인식 창이 뜨고,
"네이버 추가해 줘" · "경기도청 바로가기 넣어줘" 처럼 말하면 사이트를 찾아 바로가기에 담는다.
**외부 AI 토큰을 쓰지 않는다.**

| 단계 | 하는 일 | 걸리는 시간 |
|---|---|---|
| 1. 명령어 정리 (`Pure.clean`) | 조사·동사·불용어를 떼고 사이트 이름만 남김 ("네이버 추가해 줘" → "네이버") | 즉시 |
| 2. 사전 (`Pure.SITES`, 80여 곳) | 이름·별칭이 맞으면 바로 담고 토스트 + 홈 타일 갱신 | 즉시 |
| 3. 무료 웹 검색 (`Pure.parseDaum`) | 사전에 없을 때만. Daum 모바일 결과를 백그라운드에서 받아 `바로가기에 추가할까요?` 1탭 확인 후 담음 | 1~3초 |
| 4. 직접 입력 | 검색도 실패하면 이름·주소 입력 창 (이름만 넣어도 1·2·3단계가 다시 돎) | — |

- **음성 인식**: `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`(ko-KR) — 시스템 창이 마이크를 처리하므로 `RECORD_AUDIO` 권한을 새로 묻지 않는다. 인식기가 없는 기기(또는 창을 못 열 때)는 곧바로 직접 입력 창으로 내려간다. 인식 창을 그냥 취소하면 아무 일도 하지 않는다.
- 담는 곳: 홈에서 부르면 홈, 폴더 카드에서 부르면 그때 고른 폴더(`''`·`ALL`이면 홈). `ShortcutFolderStore`가 이미 있는 주소면 담지 않고 알려만 준다.
- 같은 사이트가 사전과 검색에 모두 있으면 사전이 이긴다(빠르고 정확).

## 확인 창 (1.0.90 — 둥근 카드)

- `SheetUi.confirmSite(a, 이름, 주소, "바로가기에 추가할까요?", "추가", () -> add(s))` — 화면 가운데 둥근 카드(24dp)에
  **파비콘(못 받으면 첫 글자) 배지 + 굵은 사이트 이름 + 작은 도메인 + 묻는 말 + [취소]·[추가] 50:50**.
  폭은 `min(화면폭−32dp, 380dp)`이라 폴드8 커버 화면(약 344dp)에서도 오른쪽 버튼이 잘리지 않는다.
- 직접 입력도 같은 카드(`SheetUi.card` + `SheetUi.input` + `SheetUi.buttons`) — 시스템 `AlertDialog`는 쓰지 않는다.
- 같은 카드 모양을 하단 🎤 말로 이동(`VoiceCommand`)도 쓴다 → 두 확인 창이 한 모양.

## 함정

- **같은 사전을 하단 🎤 마이크(`VoiceCommand`)도 쓴다 (1.0.88)** — 말로 이동·명령이 `Pure.SITES`로 사이트를 찾고
  못 찾으면 `findOnWeb`(이 파일의 Daum 검색)을 부른다. 사전에 메일 세 곳을 넣어 두었다:
  네이버 메일 `https://mail.naver.com`(별칭 `메일`) · 지메일 `https://mail.google.com`(`구글 메일`·`gmail`) ·
  다음 메일 `https://mail.daum.net`. 한쪽만 고치면 "말로 이동"과 "말로 추가"가 다른 곳을 가리키게 된다.
- **홈에는 `말로 추가` 타일 하나뿐 (1.0.82):** 폴드8에서 `+ 추가` 창을 열면 키보드가 올라와 맨 위 `🎤 말로 추가`가 주소창 뒤로 잘려 보이고 UI도 조잡하다는 피드백 → 창 안의 버튼을 없애고 홈 그리드 `+ 추가` 바로 옆 타일로 옮겼다. 타일은 창 없이 곧바로 `B.voiceShortcut()` (`id="micBtn"`은 정적 검사가 없음을 확인).
- **`Pure`에 안드로이드 import 금지** — `tests/VoiceShortcutCheck.java`가 JDK로 돌린다(`CLAUDE.md` 함정, `ImageSearch.Pure`와 같은 이유). 화면·네트워크는 바깥 클래스에만.
- **인식 결과 알림은 `Feature`에 없다** → `MainActivity.onActivityResult` 한 줄(`voice.onResult(...)`)로 넘긴다. 이 한 줄은 `static_checks.py`의 '기능 연결' 검사 대상 알림 지점이 아니다. 다른 알림(생명주기·페이지)에 이 도우미를 끼워 넣지 말 것.
- **요청 번호** `VoiceShortcutAdd.REQ_SPEECH = 12` — `MainActivity.REQ_FILE = 11`과 겹치지 않게. 새 요청 번호를 쓸 때 확인할 것.
- **`AndroidManifest`의 `<queries>` 두 줄**(`android.speech.action.RECOGNIZE_SPEECH`, `android.speech.RecognitionService`)이 없으면 targetSdk 36의 패키지 가시범위 때문에 `resolveActivity`가 null이 되어 **늘 직접 입력으로 떨어진다**.
- **검색은 백그라운드 스레드**(`ExecutorService`)에서, 화면·토스트·저장은 `a.runOnUiThread`에서. `ShortcutFolderStore.add`는 `refreshHome()`으로 웹뷰를 건드리므로 반드시 화면 스레드.
- `seq`로 늦게 온 검색 결과를 버린다 — 말을 두 번 하면 앞 결과가 뒤 요청을 덮지 않게.
- **Daum 결과 읽기**: ① 공식 사이트 상자(`<c-link … slot="title" data-href="…">`)를 먼저, ② 없으면 글에 말한 이름이 들어 있는 일반 링크. 검색엔진·광고(`ader.naver`, `link.coupang`, doubleclick …)는 `Pure.plausible`이 거른다. Daum이 markup을 바꾸면 `tests/fixtures/voice-daum*.html`로 확인하고 `parseDaum`만 고치면 된다.
- 사전 별칭은 **두 사이트에 겹치면 안 된다**(어느 쪽인지 알 수 없음) — `VoiceShortcutCheck`가 확인한다. 새 사이트를 넣을 때 별칭 중복 검사가 실패하면 별칭을 바꿀 것.
- 이름 끝 조사 떼기는 보수적으로: `을·를·이·가·은·는·에서·으로·에게`만, 뗀 뒤 두 글자 이상 남을 때만. `네이버 지도`의 '도'처럼 진짜 이름 글자를 자르지 않기 위해서다.
