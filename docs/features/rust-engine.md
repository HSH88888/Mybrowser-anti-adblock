# 두뇌 엔진 (Rust · `libmybengine.so`)

2.0.79 — 앱의 **CPU를 쓰는 판단**을 순수 Rust 엔진으로 옮겼다. 화면·WebView·설정·저장소는 지금처럼 자바가 맡는다.

| 맡은 일 | 자바(원래) | Rust | 부르는 곳 |
|---|---|---|---|
| 광고 차단 | `AdBlock.loadBlockList`·`Pure.blocked` | `adblock.rs` — 도메인 해시 집합, 하위 도메인까지 | `AdBlock.isBlocked` (웹뷰 요청마다) |
| 말·바로가기 매칭 | `VoiceCommand.Pure`(명령·사이트 지정 검색·입력) · `VoiceShortcutAdd.Pure`(사전 이름 다듬기·찾기) | `voice.rs` — 표를 받아 같은 순서로 판단 | `VoiceCommand.Pure.command`·`siteQuery`·`siteSearch`·`fill`, `VoiceShortcutAdd.Pure.lookup` |
| 자막 낱말 사전 | `YtVocabStore.Pure.clean`·`key`·`has` | `vocab.rs` — 문장부호 떼기·소문자 키·키 집합 | `YtVocabStore.hasToken` (키 목록은 `keys()`가 넘김) |

## 구조

- **표의 원본은 자바 하나.** `VoiceShortcutAdd.Pure.engineSites()`와 `VoiceCommand.Pure.engineRules()`가
  자기 표(`SITES`·`WORDS`·`POLITE`·`SPEECH_TAILS`…)를 `종류 TAB 값…` 줄글로 만들어 넘기고,
  Rust `VoiceData::parse`가 읽는다. 규칙을 고칠 때 자바 표만 고치면 되고, Rust에는 표가 없다.
- **문은 `Engine.java` 하나.** `System.loadLibrary("mybengine")` → `nativeInit(payload)`.
  다른 클래스는 `Engine`만 부르고 `native…`를 직접 부르지 않는다.
- **없으면 자바로.** `.so`가 없는 기기(x86 에뮬레이터·데스크톱 테스트)나 부르다 실패하면 `Engine.ready() == false`가 되고
  모든 부르는 곳이 **원래 자바 코드로 계속 간다** — 기능은 그대로, 속도만 다르다.
  그래서 부르는 곳의 규칙은 하나다: **`-1`(int)·`null`(문자열·배열)이면 자바 코드로.**
  (`Engine.command`는 `0`이 "명령 아님"이라는 진짜 결과라 실패를 `-1`로 알린다.)
- **빌드**: `rust/myb-engine/` · `bash rust/myb-engine/build-android.sh` (NDK 27, `aarch64-linux-android26`)
  → `app/src/main/jniLibs/arm64-v8a/libmybengine.so`. `app/build.gradle`의 `abiFilters 'arm64-v8a'`.
  링커에 `-Wl,-z,max-page-size=16384`를 준다 — 안드로이드 15/16에는 페이지가 16KB인 기기가 있어
  4KB로 만들면 그 기기에서 `.so`만 못 열린다(앱은 자바로 돌아 조용히 느려질 뿐).
- **R8**: `proguard-rules.pro`의 `-keep class com.hsh.mybrowser.Engine { *; }` — JNI 함수 이름은
  `Java_com_hsh_mybrowser_Engine_native…`이라 클래스·메서드 이름이 바뀌면 엔진이 붙지 않는다.

## 확인

- `cd rust/myb-engine && cargo test` — Rust 단위 테스트(광고·자막·말 매칭).
- `bash tools/check_compile.sh` — 자바 모드(엔진 없이) `tests/EngineCheck`가 원래 동작을 확인한다.
- **동등성**: `EngineCheck --dump`를 `.so` 없이·있이 두 번 돌려 줄을 `diff`한다.
  591줄(말 문장 100여 개 × 명령/사이트이름/사전/사이트검색/입력 + 자막 낱말 20 × 다듬기/키/단어장 + 광고 호스트 19)이 같아야 한다.

## 함정

- **panic은 경계를 넘지 못한다** — 모든 JNI 함수를 `catch_unwind`로 감쌌다(안 그러면 앱이 꺼진다).
- **자바 `char`와 Rust `char`** — 말 다듬기는 자바처럼 "글자 하나 = 하나"로 다루려고 `Vec<char>`로 바꿔 쓴다
  (`text.rs`). 공백 판정은 자바 `Character.isWhitespace`와 같게(줄바꿈 없는 공백 NBSP는 공백 아님).
- **단어장 500개를 읽을 때 JNI를 부르지 않는다** — `Pure.clean`·`Pure.key`는 자바에 두고,
  엔진에는 **키 집합과 낱말 하나 판정**만 맡긴다(목록마다 왕복하면 오히려 느리다).

## 관련 파일

- `app/src/main/java/com/hsh/mybrowser/Engine.java` — 문(로드·판 번호·실패 시 자바로)
- `rust/myb-engine/src/lib.rs` — JNI 함수 15개
- `rust/myb-engine/src/adblock.rs` · `voice.rs` · `vocab.rs` · `text.rs` · `state.rs`
- `rust/myb-engine/build-android.sh` — arm64 `.so` 빌드
- `app/src/main/jniLibs/arm64-v8a/libmybengine.so` — 빌드 결과(저장소에 넣는다)
- `app/build.gradle`(`abiFilters`) · `app/proguard-rules.pro`(`-keep … Engine`)
- `tests/EngineCheck.java` — 자바 모드/엔진 모드 확인
