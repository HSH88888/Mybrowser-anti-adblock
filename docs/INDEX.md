# `my-browser-antigravity` AI 유지보수 1장 지도 (`INDEX.md`)

> **규칙 원본은 [CLAUDE.md](../CLAUDE.md), 사이트별 규칙은 [sites/](sites/README.md).** 이 표와 다르면 CLAUDE.md가 맞다.
>
> **토큰 절약 원칙**: 기능을 추가·수정할 때 전체 저장소를 읽지 말고 **이 표 1장 + 해당 도메인 파일 1~2개 + 해당 `tests/checks/<도메인>.py`** 만 읽고 작업합니다.

## 1. 핵심 코어 (공통 뼈대)
| 역할 | Java 파일 | 비고 |
|---|---|---|
| 생명주기·Feature 알림 | `MainActivity.java` | 기능 목록은 `MainActivity`의 `features` 목록 (FeatureRegistry.java는 없다) |
| WebView 설정·클라이언트 | `BrowserWebView.java` | 광고 차단 스로틀링, 권한/파일 선택 |
| JS ↔ 앱 브리지 | `Bridge.java` | `window.MyBrowser.*` (R8 keep 규칙 유지) |
| 상단/하단 바·주소창 | `BrowserBars.java` | 검색 URL은 `SearchUrls.java` |
| 링크·앱 연결·다운로드 | `LinkRouter.java` | SNS 강제 앱 이동 차단, intent 안전화 |
| 설정 키·JS 로더·뒤로가기 | `Prefs.java`, `Js.java`, `BackOrder.java` | `Js.java` ↔ `assets/js/*.js` 1:1 일치 |

## 2. 도메인별 기능 지도
| 도메인 | Java 파일 | JS 자산 (`assets/js/`) | 정적 검사 (`tests/checks/`) |
|---|---|---|---|
| **홈·바로가기** | `ShortcutFolderSheet`, `ShortcutFolderStore`, `HomeUrl`, `HomePress`, `HomeRestore` | `assets/home.html` | `checks/home_shortcuts.py` |
| **영상·전체화면** | `VideoControls`, `VideoFx`, `VideoQuality`, `PlaybackSpeed`, `AvSync`, `FullscreenBar`, `YouTubeTools`, `YouTubeResume`, `PlaybackHelper`, `PlaybackService`, `AudioWatch` | `video_zoom.js`, `video_fx.js`, `video_quality.js`, `video_speed.js`, `video_seek.js`, `aspect.js`, `av_sync.js`, `yt_ad_reload.js`, `yt_resume.js`, `yt_unmute.js`, `yt_quality.js`, `shorts_next.js`, `has_video.js`, `media_control.js` | `checks/video_media.py` |
| **AI·번역·읽어주기·이미지** | `Translate`, `AiAsk`, `ReadAloud`, `ImageSearch`, `ShareProvider` | `translate_pick.js`, `naver_ai_tab.js`, `page_text.js`, `selection.js` | `checks/ai_voice_security.py` |
| **음성·권한** | `VoiceCommand`, `VoiceShortcutAdd`, `MicPermission`, `GeoPermission` | `voice_fill.js` | `checks/ai_voice_security.py` |
| **UI·테마·탐색** | `ThemeHelper`, `WebDarkMode`, `SheetUi`, `BrowserMenu`, `MenuDialogs`, `MenuLayout`, `PillMenu`, `ToolsSheet`, `AutoScroll`, `EdgeSwipe`, `ForceZoom`, `SiteTextZoom`, `IgNext`, `IgLayout`, `SelfCheck` | `web_dark.js`, `auto_scroll.js`, `force_zoom.js`, `ig_next.js`, `ig_fit.js`, `ad_hide.js`, `page_hook.js`, `keep_visible.js` | `checks/ui_theme.py`, `checks/core.py` |

## 3. 새 기능 추가 체크리스트 (토큰 최소화)
1. `Feature` 구현 클래스 작성 (가능하면 `Pure` 내부 클래스로 순수 로직 분리, 파일당 ~350줄 이하 유지).
2. MainActivity 맨 위 필드 1줄 + `features` 목록 1줄 (규칙 원본은 `CLAUDE.md`).
3. JS 자산이 있으면 `assets/js/<이름>.js` 추가 후 `Js.java`에 등록.
4. 정적 검사는 해당 도메인의 `tests/checks/<도메인>.py`에만 추가.
5. `python tests/static_checks.py` 및 `bash tools/check_compile.sh` 통과 확인.
