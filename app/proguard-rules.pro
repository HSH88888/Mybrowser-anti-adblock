# ─────────────────────────────────────────────────────────────────────────────
# 내 브라우저 R8 규칙 — **지금 release 빌드에 적용 중이다**
#
# `app/build.gradle` 의 release 는 `minifyEnabled true`·`shrinkResources true` 로 R8(코드·리소스 축소)을 켠다.
#  (1.0.120에 켰다가 1.0.121에 잠시 껐고 — 아이콘을 벡터 XML 2장으로 바꿔 용량을 되찾았음 —
#   Antigravity 부터 다시 켰다. 그러므로 아래 규칙은 '다시 켜는 날 쓰는 규칙'이 아니라 지금 이 APK 에 걸리는 규칙이다.)
# 외부 라이브러리(AndroidX 등)가 없는 앱이라 규칙이 거의 필요 없다. 딱 하나 지켜야 하는 것:
# 웹페이지와 홈 화면이 window.MyBrowser.<함수>() 로 부르는 Bridge 의 메서드 이름.
# R8 이 이름을 바꾸거나 지우면 **오류 없이 기능만 조용히 죽는다**
# (홈 바로가기 그리기·폴더·번역·AI·읽기 속도 등 페이지 스크립트가 부르는 전부).
# 그래서 tests/checks/ui_theme.py 의 check_webp_and_r8_1120 이 이 규칙 파일의 keep 규칙과
# build.gradle 의 release 설정(minifyEnabled true·shrinkResources true)을 함께 본다.
# ─────────────────────────────────────────────────────────────────────────────

# @JavascriptInterface 애노테이션을 dex 에 그대로 남긴다 — WebView 는 런타임에 이 애노테이션이
# 붙은 메서드만 JS 에 노출한다(애노테이션이 빠지면 메서드가 있어도 JS 에서 안 보인다).
-keepattributes *Annotation*

# 웹뷰에 넘기는 다리 — 클래스 이름과 모든 메서드 이름 그대로.
# (Bridge 는 웹뷰가 다른 패키지에서 이름으로 부르는 public 클래스다 — CLAUDE.md 참고)
-keep class com.hsh.mybrowser.Bridge { *; }

# 애노테이션이 붙은 메서드는 어느 클래스에 있든 이름을 바꾸지 않는다.
# (앞으로 Bridge 를 쪼개거나 다른 클래스에 @JavascriptInterface 를 붙여도 같은 규칙이 지켜진다)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# manifest 가 이름으로 찾는 진입점 — 이름이 바뀌면 앱이 안 열리거나 공유·백그라운드 재생이 죽는다.
# (AGP 가 manifest 를 보고 자동으로 keep 하지만, 규칙이 사라지지 않게 여기에도 적어 둔다)
-keep class com.hsh.mybrowser.MainActivity
-keep class com.hsh.mybrowser.ShareProvider
-keep class com.hsh.mybrowser.PlaybackService

# 2.0.47 — 앱이 꺼진 이유 기록(CrashLog)을 읽을 수 있게: 우리 클래스·함수 이름과 줄 번호를 남긴다 (축소는 그대로)
-keepattributes SourceFile,LineNumberTable
-keepnames class com.hsh.mybrowser.** { *; }

# 2.0.79 — Rust 두뇌(JNI, libmybengine.so). JNI는 `Java_<패키지>_Engine_native…` 이름으로 함수를 찾는다.
# 클래스 이름·메서드 이름이 하나라도 바뀌면 **오류 없이 엔진만 안 붙는다**(자바 코드로 돌아 조용히 느려질 뿐).
-keep class com.hsh.mybrowser.Engine { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
