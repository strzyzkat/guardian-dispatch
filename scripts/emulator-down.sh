#!/usr/bin/env bash
set -euo pipefail

KILL_TIMEOUT=${KILL_TIMEOUT:-60}

sdk_root() {
  if [ -n "${ANDROID_HOME:-}" ]; then echo "$ANDROID_HOME"; return; fi
  if [ -n "${ANDROID_SDK_ROOT:-}" ]; then echo "$ANDROID_SDK_ROOT"; return; fi
  local props="$(dirname "$0")/../local.properties"
  if [ -f "$props" ]; then
    local dir
    dir=$(grep -E '^[[:space:]]*sdk\.dir=' "$props" | tail -1 | cut -d= -f2- | tr -d '\r')
    if [ -n "$dir" ]; then echo "$dir"; return; fi
  fi
  echo "$HOME/Library/Android/sdk"
}

ADB="$(sdk_root)/platform-tools/adb"
if [ ! -x "$ADB" ]; then
  echo "OK    no adb at $ADB — nothing to tear down."
  exit 0
fi

emulators() { "$ADB" devices | awk 'NR>1 && $1 ~ /^emulator-/ {print $1}'; }

if [ -z "$(emulators)" ]; then
  echo "OK    no emulator attached — nothing to tear down."
  exit 0
fi

for serial in $(emulators); do
  echo "…     killing $serial"
  "$ADB" -s "$serial" emu kill >/dev/null 2>&1 || true
done

waited=0
while [ -n "$(emulators)" ]; do
  if [ "$waited" -ge "$KILL_TIMEOUT" ]; then
    echo "FAIL  Still attached after ${KILL_TIMEOUT}s: $(emulators | tr '\n' ' ')" >&2
    exit 1
  fi
  sleep 1
  waited=$((waited + 1))
done

echo "OK    emulator down after ${waited}s."
