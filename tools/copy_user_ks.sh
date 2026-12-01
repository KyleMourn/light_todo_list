#!/bin/bash
# 把用户 Android Studio 的标准调试签名复制到工作区，供注入式签名使用（避免写系统目录）
set -e
SRC="C:/Users/Einstain/.android/debug.keystore"
DST=".agent-tmp/user-debug.keystore"
mkdir -p .agent-tmp
cp "$SRC" "$DST"
ls -l "$DST"
md5sum "$DST"
