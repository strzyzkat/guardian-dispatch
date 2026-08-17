#!/usr/bin/env bash
set -euo pipefail

if [ ! -e /dev/kvm ]; then
  cat <<'EOF'
SKIPPING the Dockerised emulator: /dev/kvm is not available in this container.

  • On Linux with KVM: pass `--device /dev/kvm` (docker/compose.yml already does).
  • On macOS / Apple Silicon: there is no nested hypervisor. Run the emulator
    natively instead:

        ./scripts/emulator-up.sh
        ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
        ./scripts/emulator-down.sh

    The `:app:` prefix matters: unqualified, the task also runs for every other
    Android module, none of which has androidTest sources or the runner on its
    classpath, and each crashes with ClassNotFoundException.

EOF
  exit 0
fi

if [ ! -w /dev/kvm ]; then
  echo "FAIL  /dev/kvm exists but is not writable. On GitHub Actions, add the udev rule"
  echo "      that grants access to it before this step."
  exit 1
fi

echo "OK    /dev/kvm present and writable — the emulator lane can run."
