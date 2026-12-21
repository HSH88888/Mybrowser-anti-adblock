# 웹 지도 위치 (GPS 위치 권한)

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (기능별 함정·설계 메모는 여기에 — CLAUDE.md는 짧게 유지)

## 관련 파일

- `GeoPermission.java` — Feature 하나. 순수 로직은 `GeoPermission.Pure`(`tests/GeoPermissionCheck.java`가 확인)
- `BrowserWebView.Chrome.onGeolocationPermissionsShowPrompt` · `BrowserWebView.setup`의 `setGeolocationEnabled(true)`
- `MainActivity` — `geo` 필드, `features` 한 줄, `onRequestPermissionsResult` 한 줄 (그 밖의 UI는 GeoPermission 안)
- `AndroidManifest.xml` — `ACCESS_FINE_LOCATION` · `ACCESS_COARSE_LOCATION`, `<uses-feature android:hardware.location.gps required="false">`
- 사용자 안내(플레이 스토어): 공개 저장소 `HSH88888/photo-galaxy`의 `mybrowser/index.html`(개인정보처리방침)에 영·한 위치 항목

## 동작 (1.0.94 → 1.0.129)

1. 페이지가 `navigator.geolocation`으로 위치를 요청 → 웹뷰 `WebChromeClient.onGeolocationPermissionsShowPrompt` → `a.geo.onPrompt(origin, callback)`
2. 화면 가운데 둥근 카드 — 제목 `📍 위치 정보 사용`, 본문 `{호스트}에서 현재 위치를 요청합니다.` + `허용하면 이 사이트에 현재 위치가 전달됩니다. 브라우저 앱은 위치 정보를 별도로 수집·저장하지 않습니다.` (1.0.129 — **사이트에 전달되는 것**과 **앱이 따로 수집·저장하지 않는 것**을 나눠 적는다), 버튼 `[거부]` `[허용]` 50:50
3. `[허용]` → 앱에 위치 권한이 이미 있으면 바로 `callback.invoke(origin, true, false)`. 없으면 정확·대략 위치를 함께 요청하고, 결과에 **하나라도 허용**이면 true
4. `[거부]`·바깥 누름·뒤로 가기 → `callback.invoke(origin, false, false)`
5. 새 요청이 오거나 앱이 끝나면(`onDestroy`) 기다리던 콜백을 false로 정리

## 1.0.129 — 요청 번호 (늦게 온 답이 다른 요청에 가지 않게)

- **증상:** 위치 권한 카드에서 `[허용]`을 누르면 안드로이드 권한 창이 뜨는데, 그 창이 떠 있는 동안 페이지가
  위치를 다시 요청하거나(새로고침·지도 재시도) 앱이 카드를 정리하면, **늦게 도착한 옛 결과가 새 요청에**
  허용/거절로 전달됐다. 옛 카드의 닫힘도 새 요청을 거절할 수 있었다.
- **수정:** 요청마다 번호를 매긴다 — `token`(지금 유효한 요청, 0 = 없음), `permToken`(안드로이드 권한 창을 띄운 요청).
  `onPermissionResult`·카드의 `onDismiss`·`askAndroidPermission`는 `Pure.sameScope(번호, 지금 번호)`일 때만 답한다.
  `answer`·`reset`은 번호를 비워 같은 요청에 두 번 답하지 않는다.
- 새 요청이 오면 `handle`이 먼저 `reset()`으로 옛 요청을 거절하고 번호를 새로 매긴다.
- 테스트: `GeoPermissionCheck`의 `sameScope` 5건(같은 번호·옛 번호·답한 뒤 0·없음·번호가 늘어난 경우).

## 함정·설계 메모

- **`onGeolocationPermissionsShowPrompt`를 구현하지 않으면 웹뷰는 조용히 거절한다** — 그게 지도에서 '현재 위치'가 안 되던 원인. 새 웹뷰를 만들 때도 위치가 필요한 화면이면 같은 연결을 해야 한다(지금은 본 화면만).
- **앱이 이미 위치 권한을 갖고 있어도 매번 묻는다.** 무엇에 쓰는지·기기 안에서만 쓴다는 안내를 사용자가 보고 허용해야 플레이 스토어 정책과 개인정보처리방침에 맞는다. `retain=false`라 웹뷰가 사이트별로 기억하지도 않는다.
- **위치 값은 앱이 받아 보지도 저장하지도 않는다** — 웹뷰가 페이지에 직접 넘긴다. 앱 서버가 없다는 개인정보처리방침 문구와 같게 유지할 것(문구를 바꾸면 방침도 같이).
  **1.0.129 문구:** "허용하면 이 사이트에 현재 위치가 전달됩니다. 브라우저 앱은 위치 정보를 별도로 수집·저장하지 않습니다." —
  예전의 "이 기기 안에서만 … 사용되며"는 사이트가 위치를 받는다는 사실을 흐렸다. 스토어 '데이터 보안'은 그대로
  **앱이 수집하지 않음(기기 안에서만 사용)**이고, 브라우저가 페이지에 위치를 건네는 것은 일반 브라우저와 같다.
- **FINE만 요청하면 안드로이드 12+에서 '대략' 선택지가 안 나온다** → FINE·COARSE를 함께 요청하고 결과는 `Pure.hasAnyLocationGrant`로 본다(대략만 허용해도 지도는 쓸 수 있다).
- **콜백은 한 번만 invoke.** `[허용]`으로 카드가 닫힐 때 `onDismiss`가 거절로 답하지 않게 `allowing` 플래그로 가르고, 1.0.129부터는 **요청 번호(`token`)** 로 "지금 유효한 같은 요청"일 때만 답한다. 새 요청·`onDestroy`의 정리(`reset`)도 번호를 비운 뒤 답을 여기서 한 번만 한다.
- 카드 창 폭은 `SheetUi.cardDialog(a, box, CARD_MAX_DP=360f)`로만 — 폭을 직접 잡으면 폴드 커버(약 344dp)에서 잘린다.
- 제목·본문 문구는 `GeoPermission.Pure`에 있다(테스트·정적 검사가 문구를 고정). 플레이 스토어 등록정보의 권한 설명과 어긋나지 않게 함께 고칠 것.
- 테스트: `tests/GeoPermissionCheck.java`(호스트·문구·권한 결과·`sameScope`), `tests/static_checks.py`의 `check_geo_permission_1094`(문구·요청 번호·정리).
- **플레이 기기 호환성:** `ACCESS_FINE/COARSE_LOCATION` 권한은 매니페스트에 없어도 `android.hardware.location`을 **필수 기능으로 암시**한다(aapt badging에 `uses-feature: android.hardware.location`이 required로 나온다). GPS는 `<uses-feature android.hardware.location.gps required="false">`로 두었고, 위치 하드웨어가 전혀 없는 기기(일부 태블릿·TV)까지 설치를 열려면 `android.hardware.location`도 `required="false"`로 추가한다 — 1.0.94는 그대로 두었다.
- **플레이 콘솔:** 다음 버전을 올릴 때 '데이터 보안' 설문에서 위치를 "앱이 수집하지 않음(기기 안에서만 사용)"으로 두어 앱 안내·개인정보처리방침과 맞출 것. Play Console은 1.0.94 작업에서 건드리지 않았다.
