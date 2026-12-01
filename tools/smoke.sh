#!/usr/bin/env bash
# Smoke del producto (lo usa .uak/bin/smoke-project en cada merge).
# core siempre y la central también (cada build fija su JVM en gradle/gradle-daemon-jvm.properties y Gradle la
# descarga si falta), salvo en Linux sin pantalla ni xvfb-run; Android si hay SDK en esta máquina.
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
  # Las pruebas de pantalla abren JavaFX: en Linux sin pantalla se cuelgan si no hay una virtual.
  if [ "$(uname -s)" = Linux ] && [ -z "${DISPLAY:-}" ] && [ -z "${WAYLAND_DISPLAY:-}" ]; then
    if command -v xvfb-run >/dev/null 2>&1; then
      echo "== central (xvfb)"
      xvfb-run -a central/gradlew -p central build -q
    else
      echo "SKIP central: Linux sin pantalla ni xvfb-run"
    fi
  else
    echo "== central"
    central/gradlew -p central build -q
  fi
fi
echo "SMOKE_PRODUCT_OK"
