#!/bin/bash
# Perf budget check for release APKs.
# Fails when the release APK exceeds the budget, or idle PSS grows more than 10%
# over the baseline, unless signed off.
# Budget: APK_MAX_MB (env, default 120) OR baseline + APK_BUDGET_MB (env, default 5).
#         The stricter (smaller) of the two limits is enforced.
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
  # Use APK_MAX_MB (absolute limit) if set, else baseline + APK_BUDGET_MB
  # The STRICHER (smaller) limit is enforced
  apk_max_mb=${APK_MAX_MB:-120}
  apk_budget_mb=${APK_BUDGET_MB:-5}
  limit_from_baseline=$(( APK_BYTES + apk_budget_mb * 1048576 ))
  limit_absolute=$(( apk_max_mb * 1048576 ))
  # Use the STRICTER (smaller) of the two limits
  if [ $limit_from_baseline -lt $limit_absolute ]; then
    limit=$limit_from_baseline
    limit_desc="baseline +${apk_budget_mb} MB"
  else
    limit=$limit_absolute
    limit_desc="${apk_max_mb} MB absolute"
  fi
  echo "perf-budget: APK $(( now / 1048576 )) MB (baseline $(( APK_BYTES / 1048576 )) MB, limit: $limit_desc)"
  if [ $now -gt $limit ] && ! signed "$now"; then echo "perf-budget: FAIL APK exceeds budget ($limit_desc); add $now to $SIGN to sign it off"; rc=1; fi
  # Warn if baseline appears to be from debug build (much larger than typical release)
  # Debug build with minify=false is ~111 MB; release with minify=true is ~102 MB
  # Baseline > 107 MB likely means it was recorded from debug build
  if [ $APK_BYTES -gt $(( 107 * 1048576 )) ]; then
    echo "perf-budget: WARNING baseline ($(( APK_BYTES / 1048576 )) MB) exceeds 107 MB; may be from debug build, not release"
  fi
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
