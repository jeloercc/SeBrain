#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 julian M
# Runs one model evaluation test on the phone in the debug app (com.sebrain.app.debug), never the
# release app, once per chat model given, and prints its SEBRAIN_EVAL lines. Copies the embedding
# model and each chat model from tools/models into the debug app if missing. The device must
# start unlocked; the screen stays on until the run ends. Extra instrumentation arguments go in
# ARGS, such as ARGS="-e filler 300".
#
# With no chat file, use the phone's recommendation. Explicit chat files keep the device's
# recommended embedding. Usage: scripts/run-model-eval.sh <test class> <serial> [chat file ...]
set -u

[ "$#" -ge 2 ] || { echo "Usage: $0 <test class> <serial> [chat file ...]" >&2; exit 2; }

CLASS=com.sebrain.app.$1
SERIAL=$2
shift 2
APP=com.sebrain.app.debug
ARGS=${ARGS:-}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SDK=$(sed -n 's/^sdk.dir=//p' "$ROOT/local.properties")
adb_device() { "$SDK/platform-tools/adb" -s "$SERIAL" "$@"; }
OUT=$ROOT/build/model-eval
STAMP=$(date +%Y%m%d-%H%M%S)
mkdir -p "$OUT"
cd "$ROOT"

adb_device get-state > /dev/null 2>&1 || { echo "Device not found"; exit 1; }
adb_device shell dumpsys trust | grep '(current)' | grep -q 'deviceLocked=1' && { echo "The device is locked. Unlock it and start again."; exit 1; }

adb_device shell svc power stayon usb
RUN_TIMEOUT=1800000
SCREEN_TIMEOUT=$(adb_device shell settings get system screen_off_timeout | tr -d '\r[:space:]')
[ "$SCREEN_TIMEOUT" = "$RUN_TIMEOUT" ] && SCREEN_TIMEOUT=60000
# KEEP_AWAKE=1 leaves the screen settings to a caller that chains several runs: restoring a
# one-minute timeout after a long run turns the screen off, and locks the phone, at once.
PART=files/models/.eval-$STAMP-$$.part
cleanup() {
    if [ -z "${KEEP_AWAKE:-}" ]; then
        adb_device shell svc power stayon false
        adb_device shell settings put system screen_off_timeout "$SCREEN_TIMEOUT"
    fi
    adb_device shell run-as "$APP" rm -f "$PART" >/dev/null 2>&1
}
trap cleanup EXIT
adb_device shell settings put system screen_off_timeout $RUN_TIMEOUT

ANDROID_SERIAL=$SERIAL ./gradlew -q :app:installDebug :app:installDebugAndroidTest > "$OUT/install.log" 2>&1 \
    || { echo "Install failed, see $OUT/install.log"; exit 1; }

PROFILE=$OUT/profile-$STAMP.log
if ! adb_device shell am instrument -w -r -e class com.sebrain.app.DeviceModelProfileTest \
    "$APP.test/androidx.test.runner.AndroidJUnitRunner" > "$PROFILE" 2>&1 || ! grep -q '^OK (1 test)' "$PROFILE"; then
    echo "Could not read the device model recommendations. See $PROFILE" >&2
    exit 1
fi
EMBEDDING=$(sed -n 's/^INSTRUMENTATION_RESULT: embedding=//p' "$PROFILE" | tr -d '\r')
CHAT=$(sed -n 's/^INSTRUMENTATION_RESULT: chat=//p' "$PROFILE" | tr -d '\r')
# These names become paths both on the host and in a remote shell command.
model_filename() {
    case "$1" in
        ''|[!a-zA-Z0-9]*|*[!a-zA-Z0-9._-]*) return 1 ;;
        *.litertlm) return 0 ;;
        *) return 1 ;;
    esac
}
if ! model_filename "$EMBEDDING" || ! model_filename "$CHAT"; then
    echo "Incomplete or invalid model recommendations. See $PROFILE" >&2
    exit 1
fi
[ "$#" -gt 0 ] || set -- "$CHAT"
for MODEL_FILE in "$EMBEDDING" "$@"; do
    model_filename "$MODEL_FILE" || { echo "Invalid model filename" >&2; exit 1; }
    [ -f "tools/models/$MODEL_FILE" ] || { echo "tools/models/$MODEL_FILE not found"; exit 1; }
done
printf 'Embedding: %s\n' "$EMBEDDING"
printf 'Chat: %s\n' "$@"

remote_size() { adb_device shell run-as "$APP" stat -c %s "$1" 2>/dev/null | tr -d '\r'; }
adb_device shell run-as "$APP" mkdir -p files/models || exit 1
# Stream into the debug app once. Publish only a complete file. The app checks its SHA-256 on load.
for MODEL_FILE in "$EMBEDDING" "$@"; do
    DEST=files/models/$MODEL_FILE
    BYTES=$(wc -c < "tools/models/$MODEL_FILE" | tr -d '[:space:]')
    if [ "$(remote_size "$DEST")" != "$BYTES" ]; then
        echo "== Copying $MODEL_FILE into $APP"
        if ! adb_device shell -T "run-as $APP sh -c 'cat > $PART'" < "tools/models/$MODEL_FILE" ||
            [ "$(remote_size "$PART")" != "$BYTES" ]; then
            echo "Incomplete transfer of $MODEL_FILE" >&2
            exit 1
        fi
        adb_device shell run-as "$APP" mv "$PART" "$DEST" || exit 1
    fi
done

for MODEL_FILE in "$@"; do
    LOG=$OUT/eval-$STAMP-${CLASS##*.}-$MODEL_FILE.log
    RESULT=$OUT/instrument-$STAMP-$MODEL_FILE.log
    echo "######## $CLASS $MODEL_FILE $ARGS"
    adb_device shell am force-stop $APP
    adb_device logcat -c
    "$SDK/platform-tools/adb" -s "$SERIAL" logcat -v time -s SEBRAIN_EVAL:I > "$LOG" &
    LOGCAT_PID=$!

    adb_device shell am instrument -w -r -e model "$MODEL_FILE" $ARGS \
        -e class $CLASS $APP.test/androidx.test.runner.AndroidJUnitRunner > "$RESULT" 2>&1

    instrument_status=$?
    sleep 2
    kill $LOGCAT_PID 2> /dev/null
    sed 's/.*SEBRAIN_EVAL[^:]*: //' "$LOG"
    if [ "$instrument_status" -ne 0 ] || ! grep -q '^OK (1 test)' "$RESULT" || grep -Eq '^INSTRUMENTATION_STATUS_CODE: -(3|4)' "$RESULT"; then
        echo "The evaluation failed or was skipped. See $RESULT" >&2
        exit 1
    fi
done
