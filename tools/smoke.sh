#!/usr/bin/env bash
# Smoke del producto (lo usa .uak/bin/smoke-project en cada merge).
# core y la central siempre (cada build fija su JVM en gradle/gradle-daemon-jvm.properties y Gradle la descarga
# si falta); Android si hay SDK en esta máquina.
set -eu
cd "$(dirname "$0")/.."

echo "== core"
core/gradlew -p core build -q

if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Library/Android/sdk" ]; then export ANDROID_HOME="$HOME/Library/Android/sdk"; fi
if [ -n "${ANDROID_HOME:-}" ] && [ -f android/app/build.gradle.kts ]; then
  echo "== android"
  android/gradlew -p android :app:assembleDebug :app:testDebugUnitTest -q
else
  echo "SKIP android: no hay Android SDK en esta máquina"
fi

if [ -f central/gradlew ]; then
  echo "== central"
  central/gradlew -p central build -q
fi
echo "SMOKE_PRODUCT_OK"
