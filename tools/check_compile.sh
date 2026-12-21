#!/usr/bin/env bash
# 안드로이드 SDK 없이 자바 코드가 컴파일되는지만 빠르게 확인 (실제 APK는 GitHub Actions가 만듦)
# 사용: bash tools/check_compile.sh
set -e
cd "$(dirname "$0")/.."
W=/tmp/myb-check
mkdir -p $W/sdk $W/stub/com/hsh/mybrowser $W/stub/java/lang/invoke
# GitHub Actions처럼 안드로이드 SDK가 깔려 있으면 그 android.jar를 씀 (없으면 내려받음)
if [ ! -s $W/sdk/android.jar ] && [ -n "$ANDROID_HOME" ] && [ -s "$ANDROID_HOME/platforms/android-36/android.jar" ]; then
  cp "$ANDROID_HOME/platforms/android-36/android.jar" $W/sdk/android.jar
fi
if [ ! -s $W/sdk/android.jar ]; then
  echo "android.jar (API 36) 내려받는 중..."
  curl -sSL -o $W/sdk/android.jar https://raw.githubusercontent.com/Reginer/aosp-android-jar/main/android-36/android.jar
fi
# R 클래스 흉내 (res/drawable 파일 이름 + res/values 색 이름으로 만듦)
# ※ awk 없는 환경도 있어서 셸 반복문으로 만든다
draw_ids=""
i=0
for f in app/src/main/res/drawable/*.xml; do
  i=$((i + 1))
  n=$(basename "$f" .xml)
  draw_ids="${draw_ids}${draw_ids:+,}$n=$i"
done
color_ids=""
i=0
for n in $(grep -o 'name="[a-z0-9_]*"' app/src/main/res/values/colors.xml | sed 's/name="//; s/"$//'); do
  i=$((i + 1))
  color_ids="${color_ids}${color_ids:+,}$n=$i"
done
echo "package com.hsh.mybrowser; public final class R { public static final class drawable { public static final int $draw_ids; } public static final class color { public static final int $color_ids; } }" \
  > $W/stub/com/hsh/mybrowser/R.java
# 람다용 (android.jar에 없는 클래스 흉내)
cat > $W/stub/java/lang/invoke/LambdaMetafactory.java <<'J'
package java.lang.invoke;
public final class LambdaMetafactory {
  public static CallSite metafactory(MethodHandles.Lookup c, String n, MethodType t, MethodType s, MethodHandle i, MethodType d){return null;}
  public static CallSite altMetafactory(MethodHandles.Lookup c, String n, MethodType t, Object... a){return null;}
}
J
rm -rf $W/out && mkdir -p $W/out
javac -nowarn -source 8 -target 8 -bootclasspath $W/sdk/android.jar -d $W/out \
  $W/stub/com/hsh/mybrowser/R.java $W/stub/java/lang/invoke/LambdaMetafactory.java \
  app/src/main/java/com/hsh/mybrowser/*.java 2>&1 | grep -v "^warning\|^Note\|bootstrap\|JAVA_TOOL" || true
test -f $W/out/com/hsh/mybrowser/MainActivity.class && echo "컴파일 성공" || { echo "컴파일 실패"; exit 1; }
# 안드로이드 없이 도는 자바 로직 확인 (tests/*Check.java의 main()이 확인하고, 실패하면 종료 코드 1)
for t in tests/*Check.java; do
  [ -f "$t" ] || continue
  javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $W/sdk/android.jar -cp $W/out -d $W/out "$t" 2>&1 \
    | grep -v "^warning\|^Note\|bootstrap\|JAVA_TOOL" || true
  if ! java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp $W/out:$W/sdk/android.jar \
      com.hsh.mybrowser.$(basename "$t" .java) > $W/check.log 2>&1; then
    grep -v "JAVA_OPTIONS\|JAVA_TOOL" $W/check.log; echo "자바 로직 확인 실패: $t"; exit 1
  fi
  grep -v "JAVA_OPTIONS\|JAVA_TOOL" $W/check.log
done
