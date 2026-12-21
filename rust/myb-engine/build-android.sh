#!/usr/bin/env bash
# 마이브라우저 안티 두뇌 — arm64-v8a(안드로이드 64비트) libmybengine.so 빌드
#
# 사용:  ANDROID_NDK_HOME=/경로/ndk/27.2.12479018  bash rust/myb-engine/build-android.sh
#        (ANDROID_NDK_HOME이 없으면 $ANDROID_HOME/ndk/27.2.12479018을 쓴다)
#
# 만든 파일은 `app/src/main/jniLibs/arm64-v8a/libmybengine.so`로 넣는다 — Gradle이 APK에 담는다.
# 앱은 이 파일을 `System.loadLibrary("mybengine")`으로 열고, 없으면 자바 코드로 계속 간다.
set -e
cd "$(dirname "$0")"

# 빌드 환경 도구 찾기: cargo(~/.cargo/bin), 호스트 C 컴파일러(cc)가 PATH에 없으면 작업 공간 도구를 붙인다
[ -d "$HOME/.cargo/bin" ] && case ":$PATH:" in *":$HOME/.cargo/bin:"*) ;; *) export PATH="$HOME/.cargo/bin:$PATH" ;; esac
if ! command -v cc >/dev/null 2>&1 && [ -x /workspace/toolchain/ccbin/cc ]; then
  export PATH="/workspace/toolchain/ccbin:$PATH"
fi

NDK_ROOT="${ANDROID_NDK_HOME:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/27.2.12479018}"
BIN="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
if [ ! -x "$BIN/clang" ]; then
  echo "NDK를 찾지 못했습니다: $NDK_ROOT (ANDROID_NDK_HOME을 지정하세요)" >&2
  exit 1
fi

# minSdk 26에 맞춘 clang — NDK에 대상별 실행 파일이 없으면 clang --target으로 감싼다
CC="$BIN/aarch64-linux-android26-clang"
if [ ! -x "$CC" ]; then
  mkdir -p target/toolchain
  CC="$PWD/target/toolchain/aarch64-linux-android26-clang"
  printf '#!/bin/sh\nexec "%s" --target=aarch64-linux-android26 "$@"\n' "$BIN/clang" > "$CC"
  chmod +x "$CC"
fi

export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CC"
export CC_aarch64_linux_android="$CC"
export AR_aarch64_linux_android="$BIN/llvm-ar"
# 16KB 페이지 정렬 — 안드로이드 15/16부터 페이지 크기가 16KB인 기기가 있다. 4KB로 만들면 그 기기에서
# .so만 못 열려 엔진이 안 붙는다(앱은 자바로 돌아 조용히 느려질 뿐).
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"

# 외부 크레이트(adblock·jni)는 로컬 cargo 캐시에서 오프라인으로 빌드한다 (`cargo fetch`를 한 번 돌린 뒤)
cargo build --release --target aarch64-linux-android --offline

OUT="../../app/src/main/jniLibs/arm64-v8a"
mkdir -p "$OUT"
cp "target/aarch64-linux-android/release/libmybengine.so" "$OUT/libmybengine.so"
"$BIN/llvm-strip" "$OUT/libmybengine.so" 2>/dev/null || true
echo "만듦: $OUT/libmybengine.so"
ls -l "$OUT/libmybengine.so"
