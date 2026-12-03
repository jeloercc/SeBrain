#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 julian M
# Phone session for locked-phone cognition (Balanced mode, K_outbox), on the debug app only.
# It proves, from the app's own logs:
#   1. captures were extracted while the device was locked (deviceLocked=true on every line);
#   2. the vault never opened while locked (no "vault opened" line between lock and unlock);
#   3. after unlock the outbox was merged into the vault, leaving no queue or outbox entries;
#   4. the data is intact (same capture count, the test captures extracted).
#
# Start: phone connected by USB, unlocked, screen on, charging, battery above 20%.
# The script shares 3 synthetic captures to the debug app, simulates "unplugged" so nothing is
# extracted while unlocked, locks the phone, restores charging and lets the locked run happen.
# Do not touch the phone while it is locked. When the screen turns on by itself, unlock it.
# Waits up to LOCKED_WAIT_MIN minutes (default 90) for the locked run; leave it overnight with
# LOCKED_WAIT_MIN=600 if JobScheduler defers the job.
#
# Usage: scripts/run-locked-cognition-test.sh <serial>
set -u

SERIAL=$1
WAIT_MIN=${LOCKED_WAIT_MIN:-90}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SDK=$(sed -n 's/^sdk.dir=//p' "$ROOT/local.properties")
ADB="$SDK/platform-tools/adb -s $SERIAL"
PKG=com.sebrain.app.debug
OUT=$ROOT/build/phone-tests/locked-cognition
LOG=$OUT/logcat.txt
SUMMARY=$OUT/summary.txt
COUNT=3
mkdir -p "$OUT"
: > "$SUMMARY"
cd "$ROOT"

record() { echo "$1 | $2 | $3" | tee -a "$SUMMARY"; }
locked() { $ADB shell dumpsys trust | grep '(current)' | grep -q 'deviceLocked=1'; }
lines() { wc -l < "$LOG" | tr -d ' '; }
queue_size() { $ADB shell run-as $PKG sh -c "'ls no_backup/inbox/queue 2>/dev/null'" | grep -c '\.seg'; }
force_jobs() {
    for id in $($ADB shell dumpsys jobscheduler | grep -oE "JOB #u[0-9]+a[0-9]+/[0-9]+: [0-9a-f]+ $PKG/androidx.work" | sed -E 's|.*/([0-9]+):.*|\1|' | sort -u); do
        $ADB shell cmd jobscheduler run -f $PKG "$id" > /dev/null 2>&1
    done
}

$ADB get-state > /dev/null 2>&1 || { echo "Device $SERIAL not found"; exit 1; }
if locked; then echo "The device is locked. Unlock it and start again."; exit 1; fi
$ADB shell run-as $PKG ls files/models 2>/dev/null | grep -q '\.litertlm' \
    || { echo "The debug app has no language model in files/models; install one first."; exit 1; }

STAY_ON=$($ADB shell settings get global stay_on_while_plugged_in | tr -d '\r')
cleanup() {
    $ADB shell dumpsys battery reset > /dev/null 2>&1
    $ADB shell settings put global stay_on_while_plugged_in "$STAY_ON" > /dev/null 2>&1
    [ -n "${LOGCAT_PID:-}" ] && kill "$LOGCAT_PID" 2>/dev/null
}
trap cleanup EXIT INT TERM

echo "== 1. Install the debug app (its data is kept)"
ANDROID_SERIAL=$SERIAL ./gradlew -q :app:installDebug > "$OUT/install.log" 2>&1 || { record install FAIL "see $OUT/install.log"; exit 1; }
$ADB logcat -c
$ADB logcat -v time -s SEBRAIN_COGNITION:I SEBRAIN_APP:I SEBRAIN_VAULT:I SEBRAIN_INGEST:I > "$LOG" 2>&1 &
LOGCAT_PID=$!

echo "== 2. Share $COUNT captures with the charger 'unplugged', so the unlocked worker cannot take them"
$ADB shell dumpsys battery unplug
$ADB shell am start -W -n $PKG/com.sebrain.app.MainActivity > /dev/null 2>&1
sleep 6
STAMP=$(date +%s)
for i in $(seq 1 $COUNT); do
    $ADB shell am start -W -n $PKG/com.sebrain.ingest.ShareActivity -a android.intent.action.SEND -t text/plain \
        --es android.intent.extra.TEXT "'Locked test $STAMP-$i: dentist with Ana on Thursday at 10, then call the bank about invoice $i'" > /dev/null 2>&1
    sleep 4
done
$ADB shell input keyevent KEYCODE_HOME
sleep 4
QUEUED=$(queue_size)
BEFORE=$(grep -o 'captures=[0-9]*' "$LOG" | tail -1 | cut -d= -f2)
[ "$(grep -c 'import imported=1 ' "$LOG")" -ge $COUNT ] && record "share: $COUNT captures imported into the vault" PASS "captures=$BEFORE" \
    || record "share: $COUNT captures imported into the vault" FAIL "see $LOG"
[ "$QUEUED" -ge $COUNT ] && record "queue: segments kept for locked cognition" PASS "queue=$QUEUED" || record "queue: segments kept for locked cognition" FAIL "queue=$QUEUED"
grep -q 'cognition capture id=' "$LOG" && record "nothing extracted while unlocked" FAIL "the unlocked worker ran" || record "nothing extracted while unlocked" PASS ""

echo "== 3. Lock the phone, restore charging, wait for the locked run (up to $WAIT_MIN min). Do not touch the phone."
# The screen must be allowed to stay off once locked.
$ADB shell svc power stayon false
$ADB shell input keyevent KEYCODE_SLEEP
sleep 5
if ! locked; then record lock FAIL "the device did not lock"; exit 1; fi
LOCK_LINE=$(lines)
$ADB shell dumpsys battery reset
sleep 20
DEADLINE=$(( $(date +%s) + WAIT_MIN * 60 ))
NEXT_FORCE=0
while :; do
    if ! locked; then record "stayed locked" FAIL "the device was unlocked before the locked run finished"; break; fi
    tail -n +"$LOCK_LINE" "$LOG" | grep 'cognition locked run done' | grep -qE 'ending=(EMPTY|OUTBOX_FULL)' && break
    tail -n +"$LOCK_LINE" "$LOG" | grep 'cognition locked run done' | grep -qE "outbox=([3-9]|[1-9][0-9]+) " && break
    [ "$(date +%s)" -ge $DEADLINE ] && { record "locked run" FAIL "no complete locked run within $WAIT_MIN min"; break; }
    if [ "$(date +%s)" -ge $NEXT_FORCE ]; then force_jobs; NEXT_FORCE=$(( $(date +%s) + 600 )); fi
    sleep 30
done
STILL_LOCKED=$(locked && echo yes || echo no)

echo "== 4. Unlock the phone now: the screen turns on by itself"
$ADB shell input keyevent KEYCODE_WAKEUP
until ! locked; do sleep 3; done
UNLOCK_LINE=$(lines)
LOCKED_PART=$OUT/locked-window.txt
sed -n "${LOCK_LINE},${UNLOCK_LINE}p" "$LOG" > "$LOCKED_PART"
$ADB shell am start -W -n $PKG/com.sebrain.app.MainActivity > /dev/null 2>&1
for _ in $(seq 1 40); do tail -n +"$UNLOCK_LINE" "$LOG" | grep -q 'outbox merge ' && break; sleep 3; done
sleep 5
$ADB shell input keyevent KEYCODE_HOME

echo "== 5. Results"
DONE_LINES=$(grep 'cognition locked capture' "$LOCKED_PART" | grep -c 'step=DONE')
UNLOCKED_LINES=$(grep -E 'cognition locked (run|capture)' "$LOCKED_PART" | grep -c 'deviceLocked=false')
[ "$DONE_LINES" -ge $COUNT ] && [ "$UNLOCKED_LINES" -eq 0 ] && [ "$STILL_LOCKED" = yes ] \
    && record "1. extracted while locked" PASS "$DONE_LINES captures, every line deviceLocked=true" \
    || record "1. extracted while locked" FAIL "done=$DONE_LINES lines_unlocked=$UNLOCKED_LINES stayed_locked=$STILL_LOCKED"
OPENS=$(grep -c 'vault opened' "$LOCKED_PART")
[ "$OPENS" -eq 0 ] && record "2. vault never opened while locked" PASS "0 opens between lock and unlock" || record "2. vault never opened while locked" FAIL "$OPENS opens"
MERGE=$(tail -n +"$UNLOCK_LINE" "$LOG" | grep 'outbox merge ' | head -1)
MERGED=$(echo "$MERGE" | grep -o 'merged=[0-9]*' | cut -d= -f2)
echo "$MERGE" | grep -q 'queue=0 outbox=0' && [ "${MERGED:-0}" -ge $COUNT ] \
    && record "3. merged after unlock, no copies left" PASS "merged=$MERGED queue=0 outbox=0" \
    || record "3. merged after unlock, no copies left" FAIL "${MERGE:-no merge line}"
AFTER=$(tail -n +"$UNLOCK_LINE" "$LOG" | grep -o 'captures=[0-9]*' | tail -1 | cut -d= -f2)
[ -n "$BEFORE" ] && [ "$BEFORE" = "$AFTER" ] && [ "$(queue_size)" -eq 0 ] \
    && record "4. data intact" PASS "captures before=$BEFORE after=$AFTER; $(echo "$MERGE" | grep -o 'extraction=.*')" \
    || record "4. data intact" FAIL "captures before=$BEFORE after=$AFTER queue=$(queue_size)"
echo "Full log: $LOG"
