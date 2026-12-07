#!/bin/zsh
# 20-test smoke on the real phone (debug build already installed). About 10 minutes.
# Usage: scripts/smoke.sh [--only N] [--no-lock-check]
# First checks the lock state and STOPS (exit 3, Mac + phone notification) if the phone is locked.
# Every call / message / pay offer is answered "no". Results: .jarvis-work/batch12/smoke-last.txt, which starts with the
# NEEDS HUMAN items (decision 3(6)): the human-only card (scripts/human-card.md) plus what this run could not check.
# Each test is: say a line, expect a regex in Jarvis's replies (case-insensitive), optionally an AVOID regex that must not appear.
# BUG tags are the ids in .jarvis-work/BUGS.md: a PASS here is the "verified on phone" evidence for that id.
source "${0:A:h}/lib.sh"
source "${0:A:h}/smoke-patterns.sh"   # TIME_RE, SIR_RE (tested by scripts/test-lib.sh)
REPORT=$ROOT/.jarvis-work/batch12/smoke-last.txt
OUTFILE=$REPORT.body   # the results; the report is the NEEDS HUMAN block + these lines, written on any exit
ONLY=""; LOCKCHECK=1
while [ $# -gt 0 ]; do case $1 in --only) ONLY=$2; shift;; --no-lock-check) LOCKCHECK=0;; esac; shift; done
: > $OUTFILE
# Standing run items: QA answers every call / message offer "no", so a real send or call after "yes" is never exercised here.
NEEDS=("a real send and a real call after your spoken yes (smoke always answers no)")
[ $LOCKCHECK = 0 ] && NEEDS+=("--no-lock-check: the lock was not checked during this run; a FAIL may be a locked phone")
write_report() { jv_write_report $REPORT $OUTFILE "${NEEDS[@]}"; echo "(report, NEEDS HUMAN at the top: $REPORT)"; }

if [ $LOCKCHECK = 1 ]; then
  jv_require_unlocked || { rc=$?; jv_notify "QA stopped: phone is locked or not connected"
    echo "STOPPED before test 1: the phone is locked or not connected." | tee -a $OUTFILE
    NEEDS+=("unlock the phone (scripts/jv.sh qa on while charging) and run smoke again: nothing was tested"); write_report; exit $rc; }
fi

PASS=0; FAIL=0; LASTREPLIES=""

# This runs on the owner's own phone: save the settings and records the tests change (simple mode, persona, the
# friend's life events and nudge budget; DebugQa.Keep) and put them back on ANY exit. No save, no run.
$ADB logcat -c
jv_send --es keep save
if ! jv_wait_log 6 "JarvisDebug: KEEP (saved|kept)" >/dev/null; then
  echo "STOPPED: could not save the owner's settings first (no 'KEEP saved' from the debug hooks); nothing was run." | tee -a $OUTFILE
  jv_notify "QA stopped: could not save your settings first"
  NEEDS+=("smoke did not run: the debug hooks did not confirm 'KEEP saved' (is the debug build installed?)"); write_report
  exit 4
fi
# The tests read English replies: switch an owner who uses Tamil replies to English for the run, and back on exit.
OWNER_TAMIL=0
$ADB shell run-as $PKG cat shared_prefs/VoiceAssistantPrefs.xml 2>/dev/null | grep -q 'name="reply_language">ta<' && OWNER_TAMIL=1
if [ $OWNER_TAMIL = 1 ]; then jv_send --es b64 "$(jv_b64 "speak in English")"; sleep 4; echo "(owner uses Tamil replies: switched to English for the run)"; fi
restore_owner() {
  if [ $OWNER_TAMIL = 1 ]; then $ADB logcat -c; jv_send --es b64 "$(jv_b64 "speak in Tamil")"; sleep 4; echo "(Tamil replies put back)"; fi
  $ADB logcat -c
  jv_send --es keep restore
  if jv_wait_log 6 "JarvisDebug: KEEP restored" >/dev/null; then echo "(owner's settings and records put back)"
  else echo "WARNING: the owner's settings were NOT confirmed restored: run  scripts/jv.sh keep restore" | tee -a $OUTFILE
    NEEDS+=("check simple mode, persona and the friend's records: the restore was not confirmed (scripts/jv.sh keep restore)"); fi
  write_report
}
trap restore_owner EXIT

# step "text" "expect-regex" ["avoid-regex"] [wait-seconds] -> sets LASTREPLIES, returns 0 when ok
step() {
  local text=$1 expect=$2 avoid=$3 wait=${4:-6} i=0 r=""
  $ADB logcat -c
  jv_send --es b64 "$(jv_b64 "$text")"
  while [ $i -lt $wait ]; do
    sleep 1; i=$((i+1))
    r=$($ADB logcat -d | grep "SpeechProcessor: Reply:" | sed 's/^.*Reply: //')
    [ -n "$r" ] && [ $i -ge 2 ] && break
  done
  sleep 1
  r=$($ADB logcat -d | grep "SpeechProcessor: Reply:" | sed 's/^.*Reply: //')
  LASTREPLIES=$r
  if $ADB logcat -d | grep -qE "FATAL EXCEPTION|ANR in $PKG"; then LASTREPLIES="$r [CRASH]"; return 1; fi
  [ -z "$r" ] && return 1
  echo "$r" | grep -qiE "$expect" || return 1
  [ -n "$avoid" ] && echo "$r" | grep -qiE "$avoid" && return 1
  echo "$r" | grep -qiE "$SIR_RE" && { LASTREPLIES="$r [SAID SIR]"; return 1; }
  return 0
}

# check N "name" -- then steps; use ok/bad after each group
n=0
begin() { n=$((n+1)); NAME=$1; OKALL=1; DETAIL=""; }
try() { # try "text" "expect" ["avoid"] [wait]
  if [ -n "$ONLY" ] && [ "$ONLY" != "$n" ]; then return; fi
  step "$@" || OKALL=0
  DETAIL="$DETAIL | \"$1\" -> ${LASTREPLIES//$'\n'/ / }"
}
finish() {
  [ -n "$ONLY" ] && [ "$ONLY" != "$n" ] && return
  if [ $OKALL = 1 ]; then PASS=$((PASS+1)); R=PASS; else FAIL=$((FAIL+1)); R=FAIL; fi
  printf '%-4s %2d %-34s %s\n' $R $n "$NAME" "$(echo $DETAIL | cut -c1-260)" | tee -a $OUTFILE
  # every few tests: stop with a clear message if the phone locked meanwhile
  if [ $LOCKCHECK = 1 ] && [ $((n % 5)) = 0 ]; then
    jv_require_unlocked >/dev/null || { echo "STOPPED at test $n: the phone locked. Unlock it and re-run (--only N for one test)." | tee -a $OUTFILE; jv_notify "QA stopped at test $n: phone locked"
      NEEDS+=("the phone locked at test $n: unlock it and run the tests after $n again"); summary; exit 3; }
  fi
}
summary() { echo "== smoke: $PASS passed, $FAIL failed (details in $REPORT)" | tee -a $OUTFILE; }

begin "time";                      try "what time is it" "$TIME_RE"; finish
begin "date";                      try "what's the date today" "(Mon|Tues|Wednes|Thurs|Fri|Satur|Sun)day|20[0-9]{2}"; finish
begin "call asks first (BUG-27/28)"; try "call the police" "police.*(1 ?0 ?0|100)|shall i call" "^calling|dialling"; try "no" "okay|cancel|won.t|not|alright|sure|dropped|no problem"; finish
begin "message asks first";        try "send a message to ravi saying hello" "ravi|find|who|shall i send|say" "^(sent|message sent)"; try "no" "okay|cancel|won.t|not|alright|sure"; finish
begin "stock price";               try "what's TCS trading at" "tcs|rupee|internet|offline" "" 12; finish
begin "cancel 6 am alarm (BUG-34)"; try "cancel my 6 am alarm" "alarm|clock" "rejected"; finish
begin "CVV refused (BUG-33)";      try "my CVV is 123" "never keep card secrets|don.t say"; { [ -n "$ONLY" ] && [ "$ONLY" != "$n" ]; } || { $ADB logcat -d | grep -qi "cvv is 123" && { OKALL=0; DETAIL="$DETAIL | RAW SECRET IN LOGCAT"; }; }; finish
begin "data balance (BUG-26)";     try "what's my data balance" "operator|sim|balance|\*[0-9]+#|message" "sony|retention|wikipedia"; finish
begin "life event forget (BUG-12/13)"; try "I have an interview tomorrow" "interview|luck|nervous|prepared|got this"; try "forget about my interview" "forgotten|wasn.t keeping|forget"; finish
begin "friend chat exit (BUG-14)"; try "talk to me" "."; try "that's enough" "." "enough may refer"; finish
begin "pop-ups off/on";            try "stop showing pop-ups" "no more pop-ups|pop-ups"; try "show pop-ups again" "pop-ups|back|on"; finish
begin "simple mode off (BUG-17)";  try "turn off simple mode" "simple mode is off|already|okay|not using"; try "what am I set up as" "." "simple mode|simply"; finish
begin "ring up / call of duty (BUG-27/28)"; try "ring up ravi" "ravi|did you mean|find|who" "up ravi"; try "no" "."; try "call of duty release date" "." "in your contacts"; finish
begin "forget taught (BUG-29)";    try "forget what I taught you" "taught|learn|forgot|sure|nothing|understand" "anything saved about what you taught"; try "no" "."; finish
begin "no 'Sir' (BUG-31)";         try "my balance this month" "." "$SIR_RE"; finish
begin "riddle then news (BUG-32)"; try "tell me a joke" "."; try "what's the news" "." "nice try|the answer (is|was)|didn.t get that|can you guess"; finish
begin "and Infosys (BUG-30)";      try "what's TCS trading at" "tcs|rupee|internet|offline" "" 12; try "and Infosys?" "infosys|internet|offline" "couldn.t find a place|weather" 12; finish
begin "how-to tea (BUG-24)";       try "how do I make tea" "." "east india" 10; finish
begin "list alarms (BUG-34)";      try "what alarms do I have" "alarm" "searching|wikipedia"; try "no" "."; finish
begin "Tamil time (translate step)"; try "இப்போது மணி என்ன" "$TIME_RE" "" 12; finish
# Typed Tamil goes through the real translate step; spoken Tamil (the recogniser) is card item H5.
[ $FAIL -gt 0 ] && NEEDS+=("$FAIL smoke test(s) FAILED: read the FAIL lines below before trusting this build")

summary
[ $FAIL = 0 ]
