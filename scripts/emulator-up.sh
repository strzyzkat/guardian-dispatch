#!/usr/bin/env bash
set -euo pipefail

AVD=${AVD:-guardian_api34}
DEVICE=${DEVICE:-pixel_6}
MEMORY=${MEMORY:-2048}
BOOT_TIMEOUT=${BOOT_TIMEOUT:-300}

if [ "$(uname -m)" = "arm64" ] || [ "$(uname -m)" = "aarch64" ]; then
  ARCH=arm64-v8a
else
  ARCH=x86_64
fi
IMAGE=${IMAGE:-"system-images;android-34;google_apis;$ARCH"}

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

SDK=$(sdk_root)
if [ ! -d "$SDK" ]; then
  echo "FAIL  No Android SDK at '$SDK'. Set ANDROID_HOME or sdk.dir in local.properties." >&2
  exit 1
fi
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"

ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
for tool in "$ADB" "$EMULATOR"; do
  if [ ! -x "$tool" ]; then
    echo "FAIL  Missing $tool. Install it: sdkmanager --install 'platform-tools' 'emulator'" >&2
    exit 1
  fi
done

find_tool() {
  local name=$1 candidate
  for candidate in "$SDK/cmdline-tools/latest/bin/$name" "$SDK"/cmdline-tools/*/bin/"$name"; do
    if [ -x "$candidate" ]; then echo "$candidate"; return 0; fi
  done
  if command -v "$name" >/dev/null 2>&1; then command -v "$name"; return 0; fi
  if [ -x "$SDK/tools/bin/$name" ]; then echo "$SDK/tools/bin/$name"; return 0; fi
  echo "FAIL  Cannot find '$name' under $SDK or on PATH." >&2
  return 1
}
AVDMANAGER=$(find_tool avdmanager)
SDKMANAGER=$(find_tool sdkmanager)

serials() { "$ADB" devices | awk 'NR>1 && NF {print $1}'; }
preexisting=" $(serials | tr '\n' ' ')"
echo "…     ${preexisting// / } attached before boot; will address the new emulator by serial"

image_path="$SDK/system-images/$(echo "$IMAGE" | tr ';' '/' | sed 's|^system-images/||')"
if [ -d "$image_path" ]; then
  echo "OK    system image present: $IMAGE"
else
  echo "…     installing $IMAGE (this is a download)"
  yes | "$SDKMANAGER" --install "platform-tools" "emulator" "$IMAGE" >/dev/null
fi

if "$AVDMANAGER" list avd 2>/dev/null | grep -q "Name: $AVD"; then
  echo "OK    AVD present: $AVD"
else
  echo "…     creating AVD $AVD ($DEVICE, $IMAGE)"
  echo no | "$AVDMANAGER" create avd -n "$AVD" -k "$IMAGE" -d "$DEVICE" >/dev/null
fi

echo "…     booting $AVD headless"
"$EMULATOR" -avd "$AVD" \
  -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect \
  -camera-back none -camera-front none \
  -memory "$MEMORY" -partition-size 4096 \
  -netdelay none -netspeed full \
  -wipe-data >/tmp/guardian-emulator.log 2>&1 &
emulator_pid=$!

waited=0
serial=""
while :; do
  if ! kill -0 "$emulator_pid" 2>/dev/null; then
    echo "FAIL  The emulator process died during boot. Tail of /tmp/guardian-emulator.log:" >&2
    tail -20 /tmp/guardian-emulator.log >&2
    exit 1
  fi
  if [ "$waited" -ge "$BOOT_TIMEOUT" ]; then
    echo "FAIL  Not booted after ${BOOT_TIMEOUT}s (serial='${serial:-none yet}'). See /tmp/guardian-emulator.log." >&2
    exit 1
  fi
  if [ -z "$serial" ]; then
    for candidate in $(serials); do
      case "$candidate" in
        emulator-*) case "$preexisting" in *" $candidate "*) : ;; *) serial=$candidate ;; esac ;;
      esac
    done
  elif [ "$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
    break
  fi
  sleep 2
  waited=$((waited + 2))
done

"$ADB" -s "$serial" shell settings put global window_animation_scale 0
"$ADB" -s "$serial" shell settings put global transition_animation_scale 0
"$ADB" -s "$serial" shell settings put global animator_duration_scale 0

echo "OK    emulator ready after ${waited}s — $serial, $AVD ($IMAGE)"
echo "      ANDROID_SERIAL=$serial ./gradlew :app:connectedDebugAndroidTest"
