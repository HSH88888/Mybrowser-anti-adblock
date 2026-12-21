# 사진 → 구글 렌즈

> 이 기능을 고치기 전에 이 파일을 먼저 읽을 것. (CLAUDE.md에서 옮겨 온 내용 — 줄이지 말 것)

## 관련 파일

- `ImageSearch.java`, `tests/ImageSearchCheck.java`
- `ShareProvider.java`
- `AndroidManifest.xml` (provider, `<queries>` — `com.google.ar.lens`만)
- `BrowserWebView.onCreateContextMenu`

## 파일별 설명

- `ImageSearch.java` — 사진 길게 누르기 → 「🔍 구글 렌즈로 검색」: http(s) 사진은 렌즈 앱이 없으면 사진을 받지 않고 곧바로 브라우저 안 구글 렌즈 웹, 렌즈 앱이 있으면 사진 원본을 직접 받아(쿠키·UA·Referer) `cacheDir/share/lens.확장자`에 저장 → 렌즈 앱에 ACTION_SEND. `data:` 사진은 저장 뒤 렌즈 앱(없으면 공유 창). 안드로이드 없는 부분은 `ImageSearch.Pure` → `tests/ImageSearchCheck.java`
- `ShareProvider.java` — 캐시의 사진 하나를 다른 앱에 읽기 전용으로 내주는 자체 ContentProvider (`content://com.hsh.mybrowser.share/lens.jpg`)

## 보내는 길 (1.0.103 → 1.0.104)

가는 길은 `Pure.route(사진 주소, 렌즈 앱 설치)` 한 곳이 정한다 — `"none"`·`"web"`·`"send"` 세 값.

1. **http(s) 사진 + 렌즈 전용 앱(`com.google.ar.lens`) 없음 — 대부분의 최신 폰(폴드8)** → 사진을 받지도 않고
   토스트 「구글 렌즈로 검색 중…」 뒤 곧바로 `Pure.lensWebUrl`
   (`https://www.google.com/searchbyimage?image_url=<주소를 UTF-8로 통째 인코딩>`)을 **`a.web.loadUrl(...)`** 로 열어 브라우저 안에서 렌즈 검색.
   내려받기 대기·공유 없이 즉시 이동한다.
2. **http(s) 사진 + 렌즈 앱 있음** → 사진 원본을 받아(`fetch`) 캐시에 저장 → `ACTION_SEND`(`isInstalled` + `trySend`).
   렌즈 앱이 못 받거나 사진을 못 받았으면 1번(렌즈 웹)으로. `data:` 풀기는 3번.
3. **`data:` 사진** (웹에 있는 주소가 없음) → 풀어서 캐시에 저장 → 렌즈 앱, 없으면 `Intent.createChooser` 공유 창.
4. `blob:`·`file:` 등 앱이 받을 수 없는 주소 → 안내 토스트.

**1.0.104 — 렌즈 웹 주소를 `searchbyimage`로 바꿨다 (실기기 영상 `404. 오류가 발생했습니다` + curl 실측).**
1.0.103까지 쓰던 `https://lens.google.com/uploadbyurl?url=…`는 폴드8 웹뷰에서는 물론 `curl`에서도 **`HTTP/2 404`**를 돌려준다.
`https://www.google.com/searchbyimage?image_url=…`는 같은 사진 주소로 **`HTTP/2 303` → `https://www.google.com/search?vsrid=…&udm=26`**(렌즈 결과)으로 넘어가고 그 페이지가 `200`으로 열린다.
상수 `LENS_WEB` 한 곳만 바뀌었고, http(s)만 받고 UTF-8로 통째 인코딩하는 규칙(`Pure.lensWebUrl`)·보내는 길(`Pure.route`)은 그대로다.

**1.0.103에서 구글 앱(`com.google.android.googlequicksearchbox`)에 `ACTION_SEND`하는 길을 완전히 없앴다.** 최신 안드로이드·갤럭시에는 단독 렌즈 패키지가 없어서, 구글 앱에 사진을 공유하면 렌즈가 아니라 **「저장됨 / 컬렉션에 추가」** 시트가 열린다(실기기 스크린샷 확인). 상수 `GOOGLE_APP`·`<queries>`의 구글 앱 패키지·`canReceive`도 함께 지웠다.

1.0.102는 ① 렌즈 앱 ② 구글 앱(`resolveActivity`로 확인) ③ 렌즈 웹 ④ 공유 창 순서였고, 1.0.101까지는 구글 앱 설치 여부만 보고 보냈다.

## 함정·설계 메모

- **`lens.google.com/uploadbyurl`을 다시 쓰지 말 것** — 404가 난다(1.0.104에서 `searchbyimage`로 교체). `static_checks.check_image_search_1104`가 그 주소가 코드에 남아 있지 않은지, 상수가 `searchbyimage`인지 확인한다.
- **구글 앱(`com.google.android.googlequicksearchbox`)에 사진을 보내지 말 것** — 렌즈가 아니라 '컬렉션에 추가' 화면이 열린다. `static_checks.check_image_search_1103`이 `googlequicksearchbox`·`GOOGLE_APP` 문자열이 소스·manifest에 없는지 확인한다.
- **보내는 길은 `Pure.route` 한 곳** — `"none"`(받을 수 없는 주소)·`"web"`(사진을 받지 않고 렌즈 웹)·`"send"`(사진을 받아 렌즈 앱/공유 창). `search`가 이 값으로 갈라지고, http(s)에 렌즈 앱이 없으면 `new Thread`(내려받기) 앞에서 곧바로 렌즈 웹으로 빠진다 — 이 순서를 바꾸면 `check_image_search_1103`이 실패한다.
- **사진 → 구글 렌즈는 자체 ContentProvider(`ShareProvider`)로 보냄.** AndroidX가 없어 FileProvider를 못 씀. manifest `exported="false"` + `grantUriPermissions="true"` → `FLAG_GRANT_READ_URI_PERMISSION`으로 보낸 주소만 받는 앱이 읽음. 이름은 폴더 없이 하나만(`Pure.isSafeName` + canonical 경로 확인 — `../` 경로 탈출 막기), 읽기 전용.
- **패키지 가시성(targetSdk 30+): `com.google.ar.lens`는 manifest `<queries>`에 있어야 보인다** — 빼면 `getPackageInfo`가 늘 '없음'으로 보여 늘 렌즈 웹만 탄다(동작은 하지만 불필요한 내려받기 없이 웹으로만 감).
- **렌즈 웹 주소는 `Pure.lensWebUrl` 한 곳** — `http`/`https`만 받고(`data:`·`blob:`는 null) 주소를 `URLEncoder.encode(..., "UTF-8")`로 통째 인코딩한다. 이 메서드는 안드로이드 클래스를 안 쓰므로 `tests/ImageSearchCheck.java`가 JDK로 확인한다.
- 사진은 웹뷰 캐시가 아니라 앱이 다시 받으므로 쿠키·User-Agent·Referer를 붙여야 인스타그램 사진도 받아짐. `blob:` 주소는 못 받음(안내 토스트). 20MB 넘으면 거절.
