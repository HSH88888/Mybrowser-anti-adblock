# 인스타그램·SNS (앱 이동 막기·영상 확대·여러 장·프로필 넘겨보기)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `LinkRouter.java` (isSnsHost·isInstagram·isSnsAppLink·blockAppJump)
- `assets/js/video_zoom.js` → `Bridge.videoZoom` → `VideoControls.startVideoZoom`
- `assets/js/ig_next.js`, `IgNext.java`
- `IgLayout.java`, `assets/js/ig_fit.js`, `tests/IgLayoutCheck.java` (폴드에서 화면 모양 고정·배율 되돌리기)
- `assets/js/auto_scroll.js` (`__mybIgHold`)
- 테스트: `tests/web/test_instagram.py` — `python3 tests/run_tests.py instagram` (영상 확대·여러 장·흉내 SPA `IG_APP`)

## 파일별 설명

- `LinkRouter.java` — 링크 처리: intent·앱 연결, SNS 앱 강제 이동 막기, 다운로드 (영상 파일은 `playInBrowser`). 사이트 구분(`isYouTube`·`isSnsHost`·`isInstagram`)도 여기 — 새로 만들지 말고 이걸 쓸 것
- `assets/js/ig_next.js` — 인스타그램 프로필 넘겨보기: 프로필에서 누른 게시물부터 위아래로 쓸어 다음/이전 게시물, ⇊ 켜면 자동으로 다음 게시물(끝나면 처음으로). 자바 쪽은 `IgNext.java`(pageScript로 인스타그램일 때 넣기만)

## 함정·설계 메모

- 인스타그램 등 SNS는 페이지가 스스로 앱을 열려고 함 → 사용자 터치 없는 앱 이동은 `LinkRouter`가 막음.
- **틱톡 바로가기를 눌러도 틱톡 앱이 뜨지 않게 (1.0.90, 사용자 요청):** `BrowserWebView.Client.shouldOverrideUrlLoading`이
  `!hasGesture()`일 때 ① `isSnsHost(view.getUrl())` ② **`isSnsHost(a.currentUrl)`** ③ **`LinkRouter.isSnsAppLink(u)`**
  중 하나면 `blockAppJump`로 막고 브라우저에서 계속 본다. ②가 필요한 이유 — 홈의 바로가기를 누른 직후 첫 리다이렉트에서는
  `view.getUrl()`이 아직 `home.html`이라 SNS 호스트를 못 알아본다. ③은 주소 자체가 앱 스킴일 때
  (`snssdk1233://`·`tiktok://`·`musically://`, 인스타 `instagram://`, 스레드 `barcelona://`·`threads://`,
  `intent://…package=com.zhiliaoapp.musically` …). 또 `lastWebTouch` 10초 유예(결제·로그인 리다이렉트용)는
  **홈 화면에서는 쓰지 않는다**(`MainActivity.isHome(page)`) — 홈 타일 한 번 누른 것으로 다른 앱이 열리면 안 됨.
  순수 판단은 `LinkRouter.Pure.isSnsAppLink`·`schemeOf` (`tests/LinkRouterCheck.java`가 JDK로 확인).
- **영상 확대는 브라우저 자체 전체화면(requestFullscreen)을 쓰지 않음.** 쓰면 인스타그램이 그 순간 피드를 다시 그려 첫 게시물 영상으로 바뀌어 보였음 (#35~#39에서 계속 재발). 대신 영상을 제자리에서 들어 올림: 조상들의 transform·z-index 등을 잠시 풀고 영상을 position:fixed로. 끝낼 때 `__mybLift(false)`로 원래 style 복원 (`clearAspect`에서 부름).
- **여러 장 게시물(사진→영상) 확대 시 영상 멈춤:** 들어 올릴 때 넘김 칸의 transform이 풀려 영상 칸이 화면 밖으로 밀리고, 인스타그램이 '안 보임'으로 보고 영상을 멈췄음. `video_zoom.js`가 확대 중 pause를 감시해 다시 재생 (화면을 만진 직후 멈춘 건 사용자 동작으로 보고 그대로 둠, 확대 버튼 터치는 제외). 그런데 인스타그램은 계속(자주) 확인해서 멈춤·재생이 반복돼 0.5배속처럼 느려졌음(#46) → 옆으로 밀기만 하는 transform(넘김 칸)은 풀 때 같은 거리를 `left/top`(position:relative)으로 옮겨 영상 칸을 제자리에 둠 (`moveOf`). pause 감시는 안전장치로 남김.
- **인스타그램 프로필 넘겨보기 (`ig_next.js`):** 인스타그램 웹은 프로필에서 게시물을 열면 그 하나만 보여 줌 → 프로필에서 칸을 누르는 순간(document 캡처 click) 화면의 게시물 순서를 `sessionStorage['mybIgNext']`에 기억. 넘길 땐 **뒤로 가기 → 프로필에서 다음 칸을 `a.click()`** (인스타그램이 프로필을 기억하고 있어 빠르고, 그 칸의 React 처리로 이동). 그동안 덮개(`myb-ig-cover`)로 프로필이 안 보이게. 목록 끝이면 프로필 끝까지 내려 더 불러오고(2.5초 기다림), 없으면 수동은 '마지막 게시물' 안내 후 앞으로 가기, 자동은 첫 게시물로. 무엇이든 실패하면 주소로 바로 이동(`location.href`). 쓸기는 사진·영상 위에서만 가로챔(세로 판정 뒤 touchmove preventDefault) — 댓글은 평소처럼 스크롤, 옆으로 쓸기(여러 장)는 인스타그램 것. 손가락 위로 = 다음(아래) 게시물 (사용자 확인). ⇊ 자동: `auto_scroll.js`가 `__mybIgHold()`가 참이면 스크롤을 쉬고, `ig_next.js`가 `__mybAutoScrollInfo()`로 켜짐·속도를 읽어 넘김 (영상 = 반복 재생으로 처음에 돌아가는 순간·ended·12초 안 움직임, 사진 = 속도 60 이하 8초·130 이하 5초·그 위 3초, 여러 장 = 영상 장이 끝나면 aria-label '다음'/'Next' 버튼을 먼저 누름, **사진 장이면 나머지 장은 건너뛰고 바로 다음 게시물** — #72 사용자 요청). 영상 확대(`lifted`) 중엔 안 넘김. 폴드를 펴면 게시물이 프로필 위 팝업(role=dialog)으로 뜨므로 사진·영상은 팝업 안부터 찾음. 보이는 넓이는 넘친 부분을 자르는 조상까지 따짐(`visibleArea`, 여러 장의 옆 장 제외). **실제 인스타그램으로는 확인 못 함** — 흉내 SPA(`IG_APP`)로만 테스트.
- **타이머 (배터리):** `ig_next.js`의 넘김 감시(150ms)는 넘기는 동안(`nav`)만 — `go()`에서 시작, 다음 게시물에 닿거나 실패해 `nav`가 끝나면 멈춤. 자동 넘김 감시(250ms)는 ⇊가 켜져 있을 때만 — `auto_scroll.js`가 켜고 끌 때 window에 `myb-autoscroll` 신호를 보내 깨우고 재움(넣는 순간 이미 켜져 있으면 바로 시작). `__mybIg()`의 `navTimer`·`autoTimer`로 확인 (테스트 `test_ig_next_idle`). `video_zoom.js`의 500ms는 **그대로** — 확대한 영상이 사라졌는지·버튼 자리·'다른 영상으로 넘어가면 다시 뜸'을 늘 봐야 해서 (피드엔 거의 늘 영상이 있어 쉴 때가 적음).
- **폴드에서 인스타그램 크기가 볼 때마다 달라짐 (#71):** 원인을 흉내 페이지(모바일 에뮬레이션)로 확인함.
  - ① **반응형 경계**: 웹 인스타그램은 폭 약 736px 이상이면 넓은 화면 모양(왼쪽 메뉴·게시물 팝업, 글자·사진 크기 다름). 폴드 펼친 화면 CSS 폭이 세로 약 750·가로 약 830으로 경계 바로 위라(기기 '화면 크기' 설정·작업 표시줄·분할 화면에 따라 밑으로도 감) 펼칠 때·돌릴 때마다 모양이 왔다 갔다 함 — 재현됨(412 → 휴대폰 모양, 750·832 → 넓은 모양). 정확한 경계 값은 실제 인스타그램으로 확인 못 함(736으로 가정).
  - ② **저절로 작아짐(축소 맞춤)**: `force_zoom.js`가 확대 막기(user-scalable=no)를 풀면 minimum-scale이 없는 페이지는 넓은 요소가 하나만 생겨도 화면 전체가 작아짐 — 재현됨(384폭에 1200px이 다 보이게). 그 순간 넓은 요소가 있었는지에 따라 '볼 때마다' 다름.
  - 해결: `ig_fit.js` — 폭이 경계(736) 이상이면 페이지 폭을 720으로 고정하고 화면 폭/720만큼 확대(접은 화면과 같은 휴대폰 모양, 세로 약 1.04배·가로 약 1.16배). 앞화면은 device-width 그대로. viewport의 width·initial-scale·minimum-scale만 고치고(minimum = initial → 축소 맞춤 막힘), 인스타그램이 viewport를 다시 쓰면 감시해서 다시. `force_zoom.js`는 maximum-scale·user-scalable만 고쳐서 서로 안 겹침(같이 써도 고치기가 끝나는 것 테스트). 웹뷰 폭(dp)은 앱이 보냄(폭을 고정하면 페이지가 원래 폭을 모름) — 폭이 바뀌면 `onLayoutChange`로 바로. 메뉴 '페이지 설정 → 인스타그램 펼쳐도 휴대폰 모양으로'(`Prefs.IG_FIT`, 기본 켬)로 끔, 'PC 버전으로 보기' 중엔 안 함.
  - 배율 되돌리기(`IgLayout.resetZoom`, 인스타그램만): 접기·펴기 뒤와 인스타그램 안 이동(SPA 주소 바뀜) 뒤, 손가락 확대가 남았거나 저절로 작아진 채면 기본 배율(위 확대 배율 또는 1)로 `zoomBy` (3% 안이면 그대로). `WebView.getScale()`(= 페이지 배율 × 밀도, deprecated지만 동작) 기준. 릴스처럼 넘길 때마다 주소가 바뀌는 곳에서는 손가락 확대가 다음 영상에서 풀림.
  - 부작용: 펼친 화면에서 인스타그램 넓은 모양(왼쪽 메뉴, 게시물을 프로필 위 팝업으로)을 안 씀 → 휴대폰 모양을 크게. 넓은 모양이 좋으면 설정을 끄면 됨. 사진·글자가 앞화면보다 약 4~16% 큼.
  - 글자 크기 120%(`SiteTextZoom`)는 원인이 아님: 같은 사이트 안 이동은 값이 같으면 setTextZoom을 다시 안 부르고(코드 확인), 웹뷰 글자 크기는 페이지 전체에 같은 배수.

## 2.0.48 — 확대 버튼이 안 뜨던 것 · 넘겨보기 안내

- **`video_zoom.js`에 innerHTML 금지** — 메타가 `require-trusted-types-for 'script'` CSP를 걸면 문자열 innerHTML 대입이 TypeError로
  스크립트 전체를 멈춰 회색 확대 버튼이 아예 안 뜬다. 버튼은 `createElement`·`createElementNS`(svg)·`textContent`로만 그린다.
  웹 테스트 `test_video_zoom_csp`가 진짜 CSP 헤더를 붙인 흉내 페이지에서 확인한다. 인스타그램에 넣는 다른 스크립트도 HTML 대입을 쓰지 말 것.
- **넘겨보기는 프로필에서 연 게시물만** — 피드·검색·공유 링크·앱 재시작 뒤 게시물은 다음 게시물을 모른다. 그때 사진 위를 위아래로 쓸면
  스크롤은 그대로 두고 "프로필에서 연 게시물만 위아래로 넘길 수 있어요"를 게시물마다 한 번(`hintedId`) 알린다.

## 2.0.49 — viewport 잠금은 "마지막 한 번 더 고치기"와 함께

`ig_fit.js`·`force_zoom.js`의 잠금(0.5초에 6번 넘게 고치면 멈춤, 11/24)만 있으면 인스타그램이 연달아 viewport를 다시 쓸 때
device-width로 남아 폴드 펼친 화면이 PC 모양(게시물 팝업)으로 바뀌고 찌그러진다. 잠금에 걸리면 풀리는 순간(`trailT`) 한 번 더 고친다.
**잠금을 넣거나 고칠 때는 "결국 원하는 값으로 끝나는지"를 꼭 테스트할 것** (`test_ig_fit_burst`). 바른 모양 = 게시물이 휴대폰 모양 "게시물" 화면으로 열림.

## 2.0.51 — viewport 잠금을 뺐다 (2.0.49·2.0.50 되돌림)

2.0.49(잠금 뒤 한 번 더 고치기)·2.0.50(게시물 새로 열기)은 11/24 잠금이 만든 증상을 막는 덧댐이었다. 2.0.46에서도 팝업이 찌그러져
원인이 잠금임이 확인됐고, 2.0.50은 넘겨보기(프로필로 돌아가 다음 칸 누르기)를 깨뜨렸다 → 잠금·덧댐을 모두 빼고 11/24 이전처럼
**즉시 고치기**로 되돌렸다. 무한 반복 없음은 `test_ig_fit_no_loop`. 위의 2.0.49 절은 기록으로만 남긴다.
