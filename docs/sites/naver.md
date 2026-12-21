# 네이버 (naver.com)

## 들어가는 코드

- `naver_ai_tab.js` ← `BrowserWebView.onPageFinished` — 하단 `AI`로 네이버 AI 검색을 고르면(`pendingNaverAi`) `search.naver.com` 결과에서 글자가 `AI`인 탭을 찾아 누른다. 못 찾으면 "네이버 AI탭을 찾지 못해 일반 검색 결과를 보여드려요".
- `MicPermission` — **https** `naver.com`·`*.naver.com`은 마이크를 묻지 않고 허용(음성 검색).
- 검색엔진 선택·사이트 지정 검색 주소 — `SearchUrls.Pure`(주소 표는 그 한 곳).
- 이중 자막 사전 카드의 `네이버 사전 ↗` 링크(`en.dict.naver.com`).

## 지킬 것

- AI 탭 찾기는 **링크 글자**(`AI`, `AIN`, `AI new`)와 화면 위쪽(700px 안)으로만 판단한다 — 네이버가 글자를 바꾸면 여기만 고친다.
- 마이크 자동 허용은 https + 네이버 도메인만. 넓히지 말 것.
- 이 환경은 네이버를 못 연다 → 흉내 페이지로 테스트(`tests/web/test_misc.py`의 naver).
