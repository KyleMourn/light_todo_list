#!/bin/bash
# 卡片详情页行内逻辑的离线单测（不联网、不装测试框架）。
# 用 Android Studio 自带的 kotlinc 直接编译「纯逻辑源码 + tools/test/RowLogicTest.kt」，
# 断言失败时脚本以退出码 1 结束，方便挂在构建前当护栏。
set -o pipefail
cd "$(dirname "$0")/.." || exit 1
export JAVA_HOME="C:/Program Files/Android/openjdk/jdk-21.0.8"
export PATH="$JAVA_HOME/bin:$PATH"
export MSYS_NO_PATHCONV=1

KOTLINC=/d/android_studio/plugins/Kotlin/kotlinc/bin/kotlinc
AJAR="$(cygpath -m "$PWD/.android-sdk/platforms/android-36/android.jar")"
OUT=.agent-tmp/rowlogic
rm -rf "$OUT"
mkdir -p "$OUT"

"$KOTLINC" -nowarn -cp "$AJAR" \
  app/src/main/java/com/lighttodo/app/data/TodoItem.kt \
  app/src/main/java/com/lighttodo/app/data/Reminder.kt \
  tools/test/RowLogicTest.kt \
  -include-runtime -d "$OUT/rowlogic.jar" || exit 1

java -cp "$OUT/rowlogic.jar;$AJAR" com.lighttodo.test.RowLogicTestKt
