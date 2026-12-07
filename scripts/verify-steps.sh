# The release gate's step helpers (sourced by verify.sh; tested by test-lib.sh). Needs LOGDIR (default: a temp folder).
LOGDIR=${LOGDIR:-$(mktemp -d)}
typeset -ga FAILED
ok()   { echo "PASS  $1"; }
bad()  { echo "FAIL  $1"; FAILED+=("$1"); }
# A step's log file name: spaces and every path character (/ included) become _, so a name like
# "5c perf budget (APK +5 MB / idle PSS)" can never make the redirect fail and the step silently FAIL.
step_log_name() { print -r -- "${1//[^A-Za-z0-9._+-]/_}" ; }
step() { # step "name" command...
  local name=$1; shift
  local log=$LOGDIR/$(step_log_name "$name").log
  echo "---- $name"
  if "$@" > $log 2>&1; then ok "$name"; else bad "$name (see $log)"; tail -15 $log; fi
}
# Step 3 fails closed: a missing or non-executable kit is a FAIL, never a silent skip.
step_kit() { # step_kit path-to-kit [step name]
  local name=${2:-"3 routing suites and dialogue replay"}
  if [ -x "$1" ]; then step "$name" "$1"
  else echo "---- $name"; bad "$name: $1 is missing or not executable"; fi
}
# Decision 3(1): a QA run on a locked (or missing) phone stops AT ONCE and tells the user (Mac + phone notification).
# phone_gate "<where>" -> 0 when unlocked; otherwise notifies and returns the lock check's code (2 no phone, 3 locked).
phone_gate() {
  local why rc
  why=$(jv_require_unlocked 2>&1); rc=$?
  [ $rc = 0 ] && { echo "$why" | tail -1; return 0; }
  echo "$why"
  jv_notify "Jarvis release gate STOPPED at $1: the phone is locked or not connected. Unlock it and run scripts/verify.sh again."
  echo "STOPPED at $1: the phone is locked or not connected (the user was notified)."
  return $rc
}
