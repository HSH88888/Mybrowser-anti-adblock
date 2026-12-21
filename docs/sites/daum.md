# 다음 (m.search.daum.net) — 말로 추가·말로 이동의 사이트 찾기

## 들어가는 코드

- `VoiceShortcutAdd.findAllOnWeb` — 사전(약 80곳 `Pure.SITES`)에 없는 이름은 다음 무료 검색 결과를 받아 사이트 후보를 뽑는다(`Pure.parseDaumCandidates`: 공식 사이트 상자 → 이름이 들어간 일반 결과, 검색엔진·광고 제외, **도메인 겹침 없이 최대 5개**).
- 말로 추가(`VoiceShortcutAdd`) `[이 사이트 아님]·[웹 검색]`, 말로 이동(`VoiceCommand`) `[검색]·[다른 사이트]`가 이 후보를 차례로 쓴다.

## 지킬 것

- 사전에 별칭을 더할 때는 음성 인식이 잘못 적는 말도 함께(예: 챗지피티 ← `gtp`·`지티피`, 사용자 요청 2.0.47). 별칭은 포함 비교(긴 별칭 우선)라 너무 흔한 두 글자는 피한다.
- 다음이 결과 HTML을 바꾸면 여기만 고친다 — 테스트 조각 `tests/fixtures/voice-daum*.html` · `tests/VoiceShortcutCheck.java`.
- 네트워크는 앱이 직접(6초·9초 시간 제한, 0.9MB까지). AI·유료 API를 쓰지 않는다(토큰 0).
