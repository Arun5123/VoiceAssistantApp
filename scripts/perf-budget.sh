#!/bin/bash
# Perf budget check for release APKs.
# Fails when the release APK grows more than 5 MB over the recorded baseline,
# or idle PSS grows more than 10% over the baseline, unless signed off.
# Baseline: .jarvis-work/batch12/perf-baseline.env (APK_BYTES=..., IDLE_PSS_KB=...).
# Sign-off: .jarvis-work/batch12/perf-signoff.txt containing the APK size in bytes
#             (or a PSS in KB) that was accepted.
# Usage: scripts/perf-budget.sh <apk> [idle-pss-kb]     exit 0 ok / no baseline yet, 1 over budget
ROOT="/data/home/VoiceAssistantApp"
APK=$1; PSS=$2
BASE="$ROOT/.jarvis-work/batch12/perf-baseline.env"
SIGN="$ROOT/.jarvis-work/batch12/perf-signoff.txt"
[ -f "$APK" ] || { echo "perf-budget: no APK at $APK"; exit 1; }
[ -f "$BASE" ] || { echo "perf-budget: no baseline recorded yet ($BASE): budget is soft, passing"; exit 0; }
source "$BASE"
signed() { [ -f "$SIGN" ] && grep -qx "$1" "$SIGN"; }
rc=0
now=$(stat -c %s "$APK")
if [ -n "$APK_BYTES" ]; then
  limit=$(( APK_BYTES + 5 * 1048576 ))
  echo "perf-budget: APK $(( now / 1048576 )) MB (baseline $(( APK_BYTES / 1048576 )) MB, limit +5 MB)"
  if [ $now -gt $limit ] && ! signed "$now"; then echo "perf-budget: FAIL APK grew more than 5 MB; add $now to $SIGN to sign it off"; rc=1; fi
fi
if [ -n "$PSS" ]; then
  if [ -z "$IDLE_PSS_KB" ] || [ "$IDLE_PSS_KB" -eq 0 ]; then
    echo "perf-budget: idle PSS not measured (baseline is 0); only the APK was checked"
  else
    limit=$(( IDLE_PSS_KB + IDLE_PSS_KB / 10 ))
    echo "perf-budget: idle PSS ${PSS} KB (baseline ${IDLE_PSS_KB} KB, limit +10%)"
    if [ $PSS -gt $limit ] && ! signed "$PSS"; then echo "perf-budget: FAIL idle PSS grew more than 10%; add $PSS to $SIGN to sign it off"; rc=1; fi
  fi
elif [ -z "$PSS" ]; then
  echo "perf-budget: idle PSS not measured in this run (phone step skipped): only the APK was checked"
fi
exit $rc
