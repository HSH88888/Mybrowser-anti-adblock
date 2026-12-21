# SNS (틱톡·스레드·페이스북·X·핀터레스트·레딧·링크드인)

`LinkRouter.SNS_HOSTS` 한 곳이 목록이다. 인스타그램 전용은 [instagram.md](instagram.md).

## 들어가는 코드

- **앱으로 강제 이동 막기** — 페이지가 혼자(사용자가 누르지 않음) `snssdk…://`·`tiktok://`·`instagram://`·`barcelona://` 같은 앱 주소나 SNS 패키지 `intent://`로 넘기려 하면 막고 `browser_fallback_url`이 있으면 그리로(`LinkRouter.blockAppJump`). 사용자가 직접 '앱에서 열기'를 누르면 그대로 연다.
- `video_zoom.js` — SNS 호스트 피드의 영상 옆 회색 확대 버튼.

## 지킬 것

- 결제·카카오 로그인 같은 앱 이동은 막지 않는다(웹을 만진 뒤 10초는 사용자가 누른 것으로 본다). SNS 목록에 결제·로그인 앱을 넣지 말 것.
- 새 SNS를 더할 때는 `SNS_HOSTS`·`Pure.SNS_SCHEMES`·`SNS_PACKAGES`와 `tests/LinkRouterCheck.java`를 함께.
