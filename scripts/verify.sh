#!/bin/zsh
# The release gate: refuses to hand over a build if any step fails. Run by the lead (it uses Gradle).
# Usage: scripts/verify.sh [--no-phone] [--skip-gradle-tests]
#   0 the safety set (safety-gate.sh, first; stops the gate)   0 the QA scripts' own checks (test-lib.sh)
#   1 unit tests (testDebugUnitTest, testReleaseUnitTest)   2 lint (lintDebug, lintRelease)   3 routing suites + dialogue replay (JVM kit)
#   3b SpeechProcessor dialogues (Robolectric kit: real SpeechProcessor, fake contacts/SMS/notifications/network)
#   3c routing gate   3d guide status column (gen_status.py)
#   4 assembleDebug + assembleRelease     5 APK size thresholds (5c soft perf budget, perf-budget.sh)    6 release APK has NO debug hooks (and the debug APK does) and is SIGNED
#   6d daily (debug-signed, not release): when app/build/outputs/apk/daily/app-daily.apk exists (it is not built here), it must not
#      be debuggable and its dex must not hold the debug classes or hook strings
#   7 install the debug (QA) APK + smoke.sh    8 logcat crash grep
# What is handed over is the SIGNED release APK; the debug APK is for QA sessions only. An unsigned release fails step 6c.
# With the phone (no --no-phone): the lock check runs FIRST and again before step 7; a locked or missing phone stops the gate
# at once and notifies the user (Mac + phone). smoke.sh keeps its own check every 5 tests.
# Report: .jarvis-work/batch12/verify/verify-last.txt, which starts with the NEEDS HUMAN items (decision 3(6)).
# Env: APK_MAX_MB (release, default 115), DEBUG_APK_MAX_MB (default 135).
source "${0:A:h}/lib.sh"
cd $ROOT
PHONE=1; GTESTS=1
for a in "$@"; do case $a in --no-phone) PHONE=0;; --skip-gradle-tests) GTESTS=0;; esac; done
APK_MAX_MB=${APK_MAX_MB:-115}; DEBUG_APK_MAX_MB=${DEBUG_APK_MAX_MB:-135}
BT=$HOME/Library/Android/sdk/build-tools/35.0.0
LOGDIR=$ROOT/.jarvis-work/batch12/verify; mkdir -p $LOGDIR
DEBUG_APK=app/build/outputs/apk/debug/app-debug.apk
REL_APK=app/build/outputs/apk/release/app-release-unsigned.apk
DAILY_APK=app/build/outputs/apk/daily/app-daily.apk
[ -f app/build/outputs/apk/release/app-release.apk ] && REL_APK=app/build/outputs/apk/release/app-release.apk
source "${0:A:h}/verify-steps.sh"   # ok, bad, step, step_kit (fail-closed step 3)
FAILED=()
NEEDS=()   # run-specific "needs human" items (the standing ones come from scripts/human-card.md)
REPORT=$LOGDIR/verify-last.txt
BODY=$LOGDIR/verify-body.txt
: > $BODY
exec > >(tee -a $BODY) 2>&1
finish_report() {
  sleep 1   # let tee write the last lines of the body
  [ $PHONE = 0 ] && NEEDS+=("install + smoke (steps 7-8) were NOT run (--no-phone): run scripts/verify.sh with the phone unlocked")
  jv_write_report $REPORT $BODY "${NEEDS[@]}"
  echo
  jv_needs_human_block "${NEEDS[@]}"
  echo "(report with NEEDS HUMAN at the top: $REPORT)"
}
stop_locked() { # the phone is locked or gone: stop the gate now (the user was notified by phone_gate)
  NEEDS+=("the phone was locked or not connected at $1: unlock it (scripts/jv.sh qa on while charging) and run verify again")
  bad "$1: phone locked or not connected; the gate STOPPED here"
  echo "VERIFY STOPPED: do NOT hand over this build."
  finish_report
  exit 3
}
if [ $PHONE = 0 ]; then jv_needs_human_block "--no-phone: install + smoke will not run"; else jv_needs_human_block; fi
echo

# Decision 3(1): every QA run starts with the lock check, before 10 minutes of Gradle.
if [ $PHONE = 1 ]; then
  echo "---- lock check (start)"
  phone_gate "the start" || stop_locked "the start"
fi

# strings that exist only in debug code (tags, action names, file names, lock names): none may be in a release build
HOOKS=("JarvisDebug" "DEBUG_COMMAND" "DebugCommandReceiver" "QaModeActivity" "jarvis:qa-mode" "jarvis-debug-token" "TEST TIME" "friend-stretch")

apk_has_no_hooks() { # apk_has_no_hooks <apk> <label>: no HOOKS string in its manifest or dex
  local apk=$1 label=$2
  [ -f $apk ] || { echo "no $label APK at $apk"; return 1; }
  local tmp=$(mktemp -d) rc=0
  unzip -qo $apk 'classes*.dex' 'AndroidManifest.xml' -d $tmp
  $BT/aapt2 dump xmltree --file AndroidManifest.xml $apk > $tmp/manifest.txt 2>&1
  for h in $HOOKS; do
    if grep -q "$h" $tmp/manifest.txt; then echo "HOOK in $label manifest: $h"; rc=1; fi
    for d in $tmp/classes*.dex; do
      if strings -a $d | grep -q "$h"; then echo "HOOK in $label dex ($d:t): $h"; rc=1; fi
    done
  done
  grep -q "DEBUG_COMMAND" $tmp/manifest.txt && rc=1
  rm -rf $tmp
  return $rc
}

release_has_no_hooks() { apk_has_no_hooks $REL_APK release; }

# the debug-only classes (src/debug): none may be compiled into the daily build
DEBUG_CLASSES=("DebugCommandReceiver" "DebugAccess" "DebugQa" "QaModeActivity")

daily_is_clean() { # 6d: the daily APK (debug-signed, not release) is not debuggable and carries no debug class or hook
  [ -f $DAILY_APK ] || { echo "no daily APK at $DAILY_APK"; return 1; }
  local tmp=$(mktemp -d) rc=0
  echo "daily APK: $DAILY_APK, built $(stat -f '%Sm' $DAILY_APK) (step 4 does not rebuild it)"
  $BT/aapt2 dump xmltree --file AndroidManifest.xml $DAILY_APK > $tmp/manifest.txt 2>&1 || { echo "can't read the daily manifest"; rc=1; }
  if grep -Eq ':debuggable\([^)]*\)=(true|-1|0xffffffff)' $tmp/manifest.txt; then echo "the daily manifest is DEBUGGABLE"; rc=1; fi
  unzip -qo $DAILY_APK 'classes*.dex' -d $tmp
  for c in $DEBUG_CLASSES; do
    for d in $tmp/classes*.dex; do
      if strings -a $d | grep -Eq "/${c}[;\$]"; then echo "debug class in daily dex ($d:t): $c"; rc=1; fi
    done
  done
  rm -rf $tmp
  apk_has_no_hooks $DAILY_APK daily || rc=1
  return $rc
}

debug_has_hooks() { # guards against a vacuous check: the same strings must be present in the debug APK
  [ -f $DEBUG_APK ] || { echo "no debug APK"; return 1; }
  local tmp=$(mktemp -d) found=0
  unzip -qo $DEBUG_APK 'classes*.dex' -d $tmp
  for d in $tmp/classes*.dex; do strings -a $d | grep -q "JarvisDebug" && found=1; done
  rm -rf $tmp
  [ $found = 1 ] || { echo "the debug APK lacks the JarvisDebug marker: the inspection above proves nothing"; return 1; }
}

routing_gate() { # decision 8: every FeatureExamples phrase reaches its owner, must-not phrases stay away, >=3 examples per feature
  ./gradlew testDebugUnitTest --tests 'com.example.voiceassistant.features.FeatureExamplesTest' || return 1
  local xml=app/build/test-results/testDebugUnitTest/TEST-com.example.voiceassistant.features.FeatureExamplesTest.xml
  grep -o 'ROUTING-GATE[^<]*\|CONFLICT[^<]*' $xml > $LOGDIR/routing-gate-report.txt
  grep 'ROUTING-GATE' $LOGDIR/routing-gate-report.txt
}

size_ok() { # size_ok file max_mb
  local mb=$(( $(stat -f %z $1) / 1048576 ))
  echo "$1: ${mb} MB (limit $2 MB)"
  [ $mb -le $2 ]
}

release_is_signed() { # the hand-over build must be installable: signed with the owner's local key (keystore.properties)
  [ -f $REL_APK ] || { echo "no release APK at $REL_APK"; return 1; }
  if [[ $REL_APK == *-unsigned.apk ]] || ! $BT/apksigner verify $REL_APK; then
    echo "the release APK is UNSIGNED: this is NOT a release hand-over. Make the local key once with scripts/make-release-key.sh"
    echo "(it writes keystore.properties, which build.gradle reads), then run verify again."
    return 1
  fi
  $BT/apksigner verify --print-certs $REL_APK | head -3
}

# 0 the protected safety set first (decision 11): crisis, check-in, scam (Tamil/Tanglish), emergency numbers, SOS routing,
#   the friend tone gate, secrets and OutboundGuard. JVM only, about a minute; it fails on its own line before anything else.
step "0 safety set" .jarvis-work/batch12/safety-gate.sh
if [ ${#FAILED[@]} -gt 0 ]; then
  echo "SAFETY SET FAILED: stopping the gate here"
  echo "VERIFY FAILED: do NOT hand over this build."
  finish_report
  exit 1
fi
step "0 QA script checks" ${0:A:h}/test-lib.sh
if [ $GTESTS = 1 ]; then
  step "1 unit tests" ./gradlew testDebugUnitTest testReleaseUnitTest
  step "2 lint debug" ./gradlew lintDebug
  step "2 lint release" ./gradlew lintRelease
fi
step_kit .jarvis-work/batch12/harness-run.sh
step_kit .jarvis-work/batch12/harness-robo-run.sh "3b SpeechProcessor dialogues (Robolectric)"
step "3c routing gate (FeatureExamples)" routing_gate
# decision 18: the guide's generated status block follows Capabilities.java and BUGS.md (rewrites only BEGIN/END STATUS)
step "3d guide status column" python3 ${0:A:h}/gen_status.py app/src/main/java/com/example/voiceassistant/features/datareview/Capabilities.java .jarvis-work/BUGS.md docs/JARVIS_GUIDE.md docs/JARVIS_GUIDE.md
step "4 assemble debug and release" ./gradlew assembleDebug assembleRelease
step "5a release APK size" size_ok $REL_APK $APK_MAX_MB
step "5b debug APK size" size_ok $DEBUG_APK $DEBUG_APK_MAX_MB
step "5c perf budget (APK +5 MB / idle PSS +10% over the baseline)" ${0:A:h}/perf-budget.sh $REL_APK ${IDLE_PSS_KB_NOW:-}
step "6a release APK has no debug hooks" release_has_no_hooks
step "6b debug APK still has them" debug_has_hooks
if [ -f $DAILY_APK ]; then step "6d daily (debug-signed, not release): not debuggable, no debug hooks" daily_is_clean
else echo "---- 6d daily (debug-signed, not release): SKIP, no $DAILY_APK (./gradlew :app:assembleDaily makes it)"; fi
if [ "${REQUIRE_SIGNED:-0}" = 1 ]; then step "6c release APK is signed (the hand-over build)" release_is_signed
else release_is_signed >/dev/null 2>&1 && ok "6c release APK is signed" || { echo "WARN 6c release APK is unsigned (owner's choice pending; REQUIRE_SIGNED=1 makes this fail)"; NEEDS+=("owner: sign the release APK when you want to move off the debug build (scripts/make-release-key.sh)"); }; fi

if [ $PHONE = 1 ]; then
  echo "---- 7 install and smoke"
  phone_gate "step 7" || stop_locked "step 7"
  $ADB install -r $DEBUG_APK > $LOGDIR/install.log 2>&1 && ok "7a install" || { bad "7a install (see $LOGDIR/install.log)"; }
  # never force-stop: the accessibility service would switch off. Start the MAIN activity by name (the debug build has
  # a second launcher icon, "Jarvis QA", which a LAUNCHER-category start may pick), then wait for the service.
  $ADB shell am start -n $PKG/.activities.MainActivity >/dev/null 2>&1
  up=0
  for i in 1 2 3 4 5 6; do
    sleep 4
    case "$(jv_state)" in *"service=UP"*) up=1; break;; esac
  done
  [ $up = 1 ] && ok "7b service up" || bad "7b service up: jv.sh state never said service=UP after starting MainActivity"
  $ADB logcat -c
  # smoke.sh checks the lock itself (at its start and every 5 tests); exit 3 = it stopped on a locked phone and notified.
  echo "---- 7c smoke"
  ${0:A:h}/smoke.sh > $LOGDIR/7c_smoke.log 2>&1; src=$?
  if [ $src = 0 ]; then ok "7c smoke"; else bad "7c smoke (see $LOGDIR/7c_smoke.log)"; tail -15 $LOGDIR/7c_smoke.log; fi
  [ $src = 3 ] && stop_locked "step 7c smoke (the phone locked during the run)"
  echo "---- 8 crash grep"
  if $ADB logcat -d | grep -E "FATAL EXCEPTION|ANR in $PKG|AndroidRuntime: " | head -5 | grep -q .; then bad "8 logcat crash grep"; $ADB logcat -d | grep -E "FATAL EXCEPTION|ANR in" | head; else ok "8 logcat crash grep"; fi
else
  echo "(--no-phone: steps 7 and 8 skipped; the build is NOT fully verified)"
fi

echo
for f in $FAILED; do case $f in "6c "*) NEEDS+=("owner: sign the release APK (scripts/make-release-key.sh once; it is your key)");; esac; done
if [ ${#FAILED[@]} -eq 0 ]; then
  if [ $PHONE = 1 ]; then
    echo "VERIFY OK: hand over the signed release APK: $REL_APK"
    echo "  (the phone now runs the debug QA build from step 7, with the test hooks: put the release APK on it for daily use)"
  else echo "VERIFY OK (without the phone steps): the release APK to hand over is $REL_APK"; fi
  RC=0
else
  echo "VERIFY FAILED: do NOT hand over this build."
  for f in $FAILED; do echo "  - $f"; done
  RC=1
fi
finish_report
exit $RC
