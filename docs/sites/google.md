# 구글 (google.com 등)

## 들어가는 코드

- **AI 모드·번역 창** — `Translate`의 `aiWeb`(두 번째 웹뷰): 구글 주소 안에서는 그 창에서 계속, 다른 사이트 링크는 본 화면으로 넘기고 창을 닫는다. 이 웹뷰도 `onRenderProcessGone` → `RenderRecovery` 필수.
- `MicPermission` — **https** 구글 도메인은 마이크를 묻지 않고 허용. ⚠ 규칙이 `google.` 뒤 2~3글자 아무 도메인까지 통과시킨다(구글 것이 아닐 수 있음) — 고칠 때는 사용자 확인 후 정확한 목록으로.
- 사진 → 구글 렌즈 / `searchbyimage` — `ImageSearch`(구글 앱으로 보내지 않는다: '저장됨'이 열려서 1.0.103에서 뺌).
- 이중 자막 번역 — `translate.googleapis.com`(무료, 429 잦음) → `clients5.google.com` → mymemory. 발음 `translate_tts`는 **앱이 Referer 없이** 받는다(웹뷰에서 부르면 404).

## 지킬 것

- 번역 요청은 하나씩 220ms 간격(`queueTrans`), 같은 문장은 캐시 — 429를 부르지 않게.
- 구글 앱(com.google.android.googlequicksearchbox)으로 사진을 보내는 길을 다시 만들지 말 것.
