#!/usr/bin/env bash

set -euo pipefail

readonly APP_ID="dev.kosslan.mail"
readonly ACTIVITY="${APP_ID}/.MainActivity"
readonly APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
readonly ADB_BIN="${ADB_BIN:-adb}"

if ! command -v "${ADB_BIN}" >/dev/null 2>&1; then
    echo "adb is required but was not found." >&2
    exit 1
fi

if [[ ! -f "${APK_PATH}" ]]; then
    echo "Build ${APK_PATH} first with ./gradlew assembleDebug." >&2
    exit 1
fi

if [[ "$("${ADB_BIN}" get-state 2>/dev/null || true)" != "device" ]]; then
    echo "Connect exactly one unlocked adb device or emulator." >&2
    exit 1
fi

restore_connectivity() {
    "${ADB_BIN}" shell cmd connectivity airplane-mode disable >/dev/null 2>&1 || true
}
trap restore_connectivity EXIT INT TERM

"${ADB_BIN}" install -r "${APK_PATH}" >/dev/null
"${ADB_BIN}" shell am force-stop "${APP_ID}"
"${ADB_BIN}" shell am start -n "${ACTIVITY}" >/dev/null

echo "Open a mailbox and at least one message so both summaries and a body are cached."
read -r -p "Press Enter when the online cache is ready. "

"${ADB_BIN}" shell cmd connectivity airplane-mode enable >/dev/null
echo
echo "Airplane mode is enabled. Verify cached mail remains readable, then:"
echo "  1. Star or unstar a message."
echo "  2. Move a message to Archive."
echo "  3. Delete a different message."
echo "  4. Confirm the offline banner reports queued changes."
read -r -p "Press Enter after all offline mutations are visible. "

"${ADB_BIN}" shell cmd connectivity airplane-mode disable >/dev/null
echo
echo "Airplane mode is disabled. Waiting for a validated connection..."
for _ in {1..30}; do
    if "${ADB_BIN}" shell dumpsys connectivity | rg -q "VALIDATED"; then
        break
    fi
    sleep 1
done

"${ADB_BIN}" shell am start -n "${ACTIVITY}" >/dev/null
echo "Verify the queued count reaches zero and refresh from another client."
echo "The star, move, and delete operations must match on both clients."
read -r -p "Did every mutation converge without duplicate or reverted state? [y/N] " result

if [[ "${result}" != "y" && "${result}" != "Y" ]]; then
    echo "Phase 3 airplane-mode acceptance failed." >&2
    exit 1
fi

echo "Phase 3 airplane-mode acceptance passed."
