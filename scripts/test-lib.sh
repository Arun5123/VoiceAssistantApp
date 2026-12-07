#!/bin/zsh
# Pure checks of the QA scripts' decision helpers (no phone): the lock verdict, the smoke regexes, verify's step 3 rule.
# Usage: scripts/test-lib.sh   (exit 0 when all pass). Run by scripts/verify.sh step 0.
ADB=/nonexistent-adb
source "${0:A:h}/lib.sh"
source "${0:A:h}/smoke-patterns.sh"
F=0; N=0
t() { # t "name" actual expected-prefix
  N=$((N+1))
  if [[ "$2" == "$3"* ]]; then return; fi
  F=$((F+1)); echo "FAIL $1: got '$2', expected '$3...'"
}
m() { # m "name" regex text 0|1   (1 = must match)
  N=$((N+1))
  if print -r -- "$3" | grep -qiE "$2"; then r=1; else r=0; fi
  [ $r = $4 ] || { F=$((F+1)); echo "FAIL $1: /$2/ on '$3' gave $r, expected $4"; }
}

AWAKE="Power Manager State:
  mWakefulness=Awake"
ASLEEP="  mWakefulness=Asleep"
# lock verdict
t "no keyguard key at all (Samsung, newer Android) is locked" "$(jv_lock_verdict "$AWAKE" "WINDOW MANAGER POLICY STATE
    mShowingDream=false mDreamingLockscreen=false")" "LOCKED"
t "screen off is locked even with keyguard false" "$(jv_lock_verdict "$ASLEEP" "  isKeyguardShowing=false")" "LOCKED"
t "empty dumpsys (adb failed) is locked" "$(jv_lock_verdict "" "")" "LOCKED"
t "keyguard showing in dumpsys window" "$(jv_lock_verdict "$AWAKE" "isKeyguardShowing=true")" "LOCKED"
t "keyguard showing under KeyguardController" "$(jv_lock_verdict "$AWAKE" "  KeyguardController:
    mKeyguardShowing=true
    mAodShowing=false")" "LOCKED"
t "KeyguardStateMonitor showing" "$(jv_lock_verdict "$AWAKE" "    KeyguardStateMonitor
      mIsShowing=true")" "LOCKED"
t "dreaming lockscreen" "$(jv_lock_verdict "$AWAKE" "mDreamingLockscreen=true isKeyguardShowing=false")" "LOCKED"
t "awake and keyguard false is unlocked" "$(jv_lock_verdict "$AWAKE" "  KeyguardController:
    mKeyguardShowing=false")" "UNLOCKED"
t "older dumpsys window key" "$(jv_lock_verdict "  mScreenOn=true" "isKeyguardShowing=false")" "UNLOCKED"

# smoke regexes
m "time 9:20" "$TIME_RE" "It's 9:20 in the morning." 1
m "time 10 PM" "$TIME_RE" "It is 10 PM." 1
m "time 7 a.m." "$TIME_RE" "about 7 a.m. now" 1
m "time o'clock" "$TIME_RE" "It's six o'clock" 1
m "bare 'I am' is not a time" "$TIME_RE" "I am not sure about that" 0
m "'I am having trouble' is not a time" "$TIME_RE" "Sorry, I am having trouble" 0
m "'PM Modi' is not a time" "$TIME_RE" "The PM spoke today" 0
m "sir mid-line" "$SIR_RE" "Sorry sir, I could not find your balance" 1
m "sir at the end" "$SIR_RE" "Okay sir." 1
m "Sir at the start" "$SIR_RE" "Sir, your balance is 500" 1
m "Tamil sir" "$SIR_RE" "சரி சார்" 1
m "Tamil sir mid-line" "$SIR_RE" "சார், உங்கள் இருப்பு 500" 1
m "Tamil 'related to' is not sir" "$SIR_RE" "பணம் சார்ந்த கேள்வி" 0
m "no sir" "$SIR_RE" "Your balance this month is 500 rupees" 0
m "sirius is not sir" "$SIR_RE" "Sirius is the brightest star" 0
m "desire is not sir" "$SIR_RE" "whatever you desire" 0

# verify step 3 fails closed when the kit is missing
OUT=$(KIT=/nonexistent/harness-run.sh; source "${0:A:h}/verify-steps.sh"; FAILED=(); step_kit $KIT; echo "${#FAILED[@]}")
t "verify step 3 with no kit is a FAIL" "${OUT##*$'\n'}" "1"

# a step name with a slash in it (5c's: "APK +5 MB / idle PSS") must still run and log: the redirect used to fail,
# which made the step FAIL every run without ever running the check.
TMPD3=$(mktemp -d)
OUT=$(LOGDIR=$TMPD3; source "${0:A:h}/verify-steps.sh"; FAILED=(); step "5c perf budget (APK +5 MB / idle PSS)" true; echo "failed=${#FAILED[@]}")
m "a step name with a slash runs" "PASS  5c perf budget" "$OUT" 1
t "a step name with a slash does not fail" "${OUT##*$'\n'}" "failed=0"
t "a step name with a slash logs one file" "$(ls $TMPD3 | wc -l | tr -d ' ')" "1"
rm -rf $TMPD3

# decision 3(6): every QA report starts with the NEEDS HUMAN block (the human-only card + this run's items)
TMPD=$(mktemp -d)
BLOCK=$(jv_needs_human_block "phone steps skipped")
t "needs-human block starts the report" "${BLOCK%%$'\n'*}" "== NEEDS HUMAN"
for item in "H1 Bluetooth" "H2 Physical headset button" "H3 Barge-in over music" "H4 In the car" "H5 Spoken Tamil"; do
  m "card item $item is listed" "card $item" "$BLOCK" 1
done
m "run item listed" "THIS RUN: phone steps skipped" "$BLOCK" 1
print -r -- "PASS  1 time" > $TMPD/body
jv_write_report $TMPD/report $TMPD/body "a locked phone"
t "report file: NEEDS HUMAN is the first line" "$(head -1 $TMPD/report)" "== NEEDS HUMAN"
t "report file: the results follow the block" "$(tail -1 $TMPD/report)" "PASS  1 time"
OUT=$(HUMAN_CARD=/nonexistent jv_card_items)
t "a missing card is itself a needs-human line" "$OUT" "the human-only card is missing"

# decision 3(1): a locked phone stops the gate and notifies; an unlocked one passes without a notification
OUT=$(source "${0:A:h}/verify-steps.sh"; jv_require_unlocked() { echo "LOCKED: keyguard"; return 3; }
      jv_notify() { echo "NOTIFIED: $1"; }; phone_gate "step 7"; echo "rc=$?")
m "locked: the user is notified" "NOTIFIED: .*STOPPED at step 7" "$OUT" 1
t "locked: phone_gate returns 3" "${OUT##*$'\n'}" "rc=3"
OUT=$(source "${0:A:h}/verify-steps.sh"; jv_require_unlocked() { echo "STATE screen=ON locked=NO"; return 0; }
      jv_notify() { echo "NOTIFIED: $1"; }; phone_gate "step 7"; echo "rc=$?")
m "unlocked: no notification" "NOTIFIED" "$OUT" 0
t "unlocked: phone_gate returns 0" "${OUT##*$'\n'}" "rc=0"
# verify.sh wiring: lock check before the Gradle steps and before step 7, smoke keeps its own lock checks, step 3b exists
V=$(cat "${0:A:h}/verify.sh")
m "verify runs smoke WITH its lock checks" "smoke.sh --no-lock-check" "$V" 0
m "verify gates step 7 on the lock" 'phone_gate "step 7" \|\| stop_locked' "$V" 1
t "verify checks the lock before the unit tests" "$(grep -n 'phone_gate \"the start\"\|step \"1 unit tests\"' "${0:A:h}/verify.sh" | head -1 | cut -d: -f2 | tr -d ' ')" "phone_gate"
m "verify runs the SpeechProcessor dialogues (3b)" "harness-robo-run.sh" "$V" 1
m "smoke writes the report with NEEDS HUMAN" "jv_write_report" "$(cat "${0:A:h}/smoke.sh")" 1
rm -rf $TMPD

echo "test-lib: $N checks, $F failed"
[ $F = 0 ]
