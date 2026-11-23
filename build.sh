#!/usr/bin/env bash
# 命令行构建（不需要 Android Studio）
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/Library/Java/JavaVirtualMachines/jdk-17.jdk/Contents/Home}"
# 关键：Gradle 缓存必须落在工程内，否则 ~/.gradle 不可写会导致 native library 加载失败
export GRADLE_USER_HOME="$PWD/.toolchain/gradle-home"

SDK="$PWD/.toolchain/sdk"
if [ ! -d "$SDK/platforms/android-35" ]; then
  echo "缺少 Android SDK，请先按 README「命令行构建」一节准备 .toolchain/sdk" >&2
  exit 1
fi

TASK="${1:-:app:assembleDebug}"
shift || true
exec .toolchain/gradle-8.9/bin/gradle --no-daemon "$TASK" "$@"
