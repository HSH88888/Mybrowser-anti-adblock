# 웹페이지 마이크 (음성 입력)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `MicPermission.java` — Feature 하나. 순수 규칙은 `MicPermission.Pure`(`tests/MicPermissionCheck.java`가 확인)
- `BrowserWebView.Chrome.onPermissionRequest` · `onPermissionRequestCanceled`(본 화면 웹뷰)
- `Translate` 번역 창 웹뷰의 `WebChromeClient`(같은 두 함수)
- `MainActivity.onRequestPermissionsResult` (`mic.onAppPermissionResult`)
- `AndroidManifest.xml` (RECORD_AUDIO), `Prefs.MIC_SITES`(허용한 사이트 목록, 이름은 바꾸지 말 것)
- 테스트: `tests/MicPermissionCheck.java`, `tests/static_checks.py`의 `check_mic_129`

## 파일별 설명

- `MicPermission.java` — 웹페이지 마이크(음성 입력): 본 화면·번역 창의 `onPermissionRequest` → 앱 RECORD_AUDIO 권한 확인·요청 → 허용. 구글·네이버는 바로, 다른 사이트는 한 번 묻고 기억(`Prefs.MIC_SITES`)

## 함정·설계 메모

- **웹뷰는 페이지의 마이크 요청을 기본으로 거절함** → 구글 AI 모드 마이크가 "브라우저에서 마이크 액세스를 사용 설정하세요"로 막혔음. WebChromeClient를 쓰는 웹뷰마다 `onPermissionRequest`를 `a.mic.onRequest`로 넘길 것 (새 웹뷰를 만들면 잊지 말기). 구글 판별 정규식은 `google.com.가짜.com`이 통과하지 않게 끝 주소만 허용.
- **1.0.129 — 기억하는 때는 앱 권한까지 허용된 뒤:** 예전에는 안내 창의 `[허용]`을 누르는 순간 `remember(site)`를 불렀다. 이어서 뜬 **안드로이드 권한 창에서 거절해도** 그 사이트가 `Prefs.MIC_SITES`에 남아, 다음부터는 묻지도 않고 바로 시도했고 앱 권한이 없어 계속 실패했다(사용자는 왜 안 되는지 알 수 없음). 이제 `grantWithAppPermission`(이미 권한이 있을 때) 또는 `onAppPermissionResult`(권한 창에서 허용됐을 때)에서만 `remember(site, scheme)`를 부른다. **다시 `handle`에서 `remember`를 부르지 말 것.**
- **1.0.129 — 자동 허용·기억은 https만:** `Pure.trusted(scheme, site)`와 `Pure.remembered(...)`가 `"https"`일 때만 true다. https로 허용한 사이트가 http로 내려간 주소에서 마이크를 달라고 하면 다시 묻는다(자동 허용 없음). `www.`·`m.`·`mobile.`을 떼는 UX 정규화는 그대로 — 같은 사이트를 한 이름으로 보고 기억한다.
- **1.0.129 — 취소 정리:** 페이지가 다른 곳으로 이동하면 웹뷰가 `onPermissionRequestCanceled`를 부른다 → `mic.onCanceled(req)`가 **그 요청 것만** 버린다(기다리던 `pending`, 또는 떠 있던 안내 창 `asking`·`askDialog`를 조용히 닫음). 취소된 요청에 `deny()`를 다시 보내지 않는다. `grant()`·`deny()`는 페이지가 이미 떠났을 수 있어 `safeGrant`·`safeDeny`가 `RuntimeException`을 삼킨다.
- 안내 창은 시스템 `AlertDialog`다(번역·AI 창처럼 카드가 아니어도 되는 짧은 질문). 같은 시점에 두 웹뷰(본 화면·번역 창)가 요청하면 **나중 것이 앞의 안내 창을 닫고 그 요청을 거절**한다(`dropAsk(true)`) — 창이 겹치지 않게.
- `Prefs.MIC_SITES`는 쉼표로 이은 사이트 이름 목록이다. 이름을 바꾸면 폰에 저장된 허용 목록이 사라진다.
