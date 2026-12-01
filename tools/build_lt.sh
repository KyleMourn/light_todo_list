#!/bin/bash
# 统一构建脚本（路径含中文 + MSYS + 沙箱：签名用注入方式指向工作区内 keystore，避免写 C:\Users\...\.android）
set -o pipefail
cd "$(dirname "$0")/.." || exit 1
export JAVA_HOME="C:/Program Files/Android/openjdk/jdk-21.0.8"
export MSYS2_ARG_CONV_EXCL='*'
export MSYS_NO_PATHCONV=1
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="$(cygpath -m "$PWD/.android-sdk")"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
# 用与真机安装包一致的调试签名（Android Studio 的 ~/.android/debug.keystore 副本），
# 否则 adb install -r 会因签名不一致失败、必须卸载重装而丢掉应用数据。
if [ ! -f .agent-tmp/user-debug.keystore ]; then bash tools/copy_user_ks.sh; fi
KS="$(cygpath -m "$PWD/.agent-tmp/user-debug.keystore")"
mkdir -p tools
TASKS="${1:-:app:assembleDebug}"
.tools/gradle-8.7/bin/gradle --offline --gradle-user-home .gradle-home --console=plain -p . \
  -Pandroid.injected.signing.store.file="$KS" \
  -Pandroid.injected.signing.store.password=android \
  -Pandroid.injected.signing.key.alias=androiddebugkey \
  -Pandroid.injected.signing.key.password=android \
  $TASKS 2>&1 | tail -50
