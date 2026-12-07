#!/bin/zsh
# Shared helpers for the Jarvis QA scripts (source this file). Debug build on a USB phone only.
ROOT=${ROOT:-/Users/arun/Desktop/VoiceAssistantApp}
ADB=${ADB:-$HOME/Library/Android/sdk/platform-tools/adb}
PKG=com.example.voiceassistant
ACTION=com.example.voiceassistant.DEBUG_COMMAND
COMP=$PKG/.DebugCommandReceiver
export JAVA_HOME=${JAVA_HOME:-"/Applications/Android Studio.app/Contents/jbr/Contents/Home"}

# The per-install secret that the debug receiver demands (see DebugAccess). Empty on a build that predates it.
jv_token() {
  [ -n "$JV_TOKEN" ] && { echo "$JV_TOKEN"; return; }
  local t
  t=$($ADB shell run-as $PKG cat no_backup/jarvis-debug-token 2>/dev/null | tr -d '\r\n ')
  if [ -z "$t" ] || [[ "$t" == *"No such"* ]] || [[ "$t" == *"run-as"* ]]; then
    # the first refused call makes the token; ask once, then read it
    $ADB shell am broadcast -a $ACTION -n $COMP --es token none >/dev/null 2>&1
    sleep 1
    t=$($ADB shell run-as $PKG cat no_backup/jarvis-debug-token 2>/dev/null | tr -d '\r\n ')
  fi
  case "$t" in *[!0-9a-f]*|"") t="";; esac
  JV_TOKEN=$t; export JV_TOKEN; echo "$t"
}

# jv_send --es key value ...   (adds the token)
jv_send() {
  $ADB shell am broadcast -a $ACTION -n $COMP --es token "$(jv_token)" "$@" >/dev/null
}

# Text with any characters (Tamil): UTF-8 -> Base64 -> real translate step in the app.
jv_b64() { printf '%s' "$1" | base64 | tr -d '\n'; }

# Waits (up to $1 s) until logcat has a line matching $2 (extended regex); prints the matching lines.
jv_wait_log() {
  local secs=$1 pat=$2 i=0 out
  while [ $i -lt $secs ]; do
    out=$($ADB logcat -d 2>/dev/null | grep -E "$pat")
    [ -n "$out" ] && { echo "$out"; return 0; }
    sleep 1; i=$((i+1))
  done
  return 1
}

# Reports the state line: "STATE screen=ON locked=NO ..." (empty if the build has no debug hooks or no answer).
jv_state() {
  $ADB logcat -c
  jv_send --es qa status
  jv_wait_log 5 "JarvisDebug: STATE" | tail -1 | sed 's/^.*JarvisDebug: //'
}

# Tell the user: Mac notification + a notification on the phone.
jv_notify() {
  osascript -e "display notification \"$1\" with title \"Jarvis QA\"" >/dev/null 2>&1
  $ADB shell cmd notification post -S bigtext -t "Jarvis QA" jarvisqa "$1" >/dev/null 2>&1
}

# Exit code 0 when the phone is awake and unlocked; otherwise prints why and returns 3.
# A wake key press is user activity only; adb cannot unlock a secure keyguard.
jv_require_unlocked() {
  $ADB get-state >/dev/null 2>&1 || { echo "NO PHONE: adb sees no device. Plug it in and allow USB debugging."; return 2; }
  $ADB shell input keyevent KEYCODE_WAKEUP
  sleep 1
  local st; st=$(jv_state)
  if [ -n "$st" ]; then
    echo "$st"
    case "$st" in *"locked=NO"*"screen=ON"*|*"screen=ON"*"locked=NO"*) return 0;; esac
    echo "LOCKED: the phone is locked or the screen is off. Unlock it (and run: scripts/jv.sh qa on while charging), then run this again."
    return 3
  fi
  # No JarvisDebug answer (no token, a build without the hooks, the receiver refused, or logcat missed it): ask the
  # system, and FAIL CLOSED: only a phone that is provably awake AND provably without a keyguard counts as unlocked.
  local v
  v=$(jv_lock_verdict "$($ADB shell dumpsys power 2>/dev/null)" "$($ADB shell dumpsys window 2>/dev/null; $ADB shell dumpsys activity activities 2>/dev/null)")
  echo "$v (no JarvisDebug answer: is this a debug build with the token hooks installed?)"
  case "$v" in UNLOCKED*) return 0;; esac
  return 3
}

# jv_lock_verdict "<dumpsys power>" "<dumpsys window + dumpsys activity activities>" -> one line, "UNLOCKED ..." or
# "LOCKED: ...". Pure (scripts/test-lib.sh tests it). Screen: mWakefulness=Awake (older builds: mScreenOn / Display Power
# state=ON). Keyguard keys differ by Android version and maker (isKeyguardShowing, mKeyguardShowing, mShowingLockscreen,
# KeyguardController's keyguardShowing, KeyguardStateMonitor's mIsShowing; mDreamingLockscreen); any "true" is locked,
# and no "false" from a keyguard key (mDreamingLockscreen alone does not count) is locked too.
jv_lock_verdict() {
  local power=$1 kg=$2
  if ! print -r -- "$power" | grep -qE "mWakefulness=Awake|mScreenOn=true|Display Power: state=ON"; then
    echo "LOCKED: the screen is off or asleep (dumpsys power). Unlock the phone and run this again."
    return
  fi
  local keys='(isKeyguardShowing|mKeyguardShowing|mShowingLockscreen|keyguardShowing|mIsShowing)'
  if print -r -- "$kg" | grep -qE "(${keys}|mDreamingLockscreen)[=:] ?true"; then
    echo "LOCKED: the keyguard is showing (dumpsys). Unlock the phone and run this again."
    return
  fi
  if ! print -r -- "$kg" | grep -qE "${keys}[=:] ?false"; then
    echo "LOCKED: cannot tell whether the keyguard is showing (no keyguard key in dumpsys), so treating it as locked."
    return
  fi
  echo "UNLOCKED (dumpsys: awake, keyguard not showing)"
}

# ---- "needs human" (decision 3(6)): every QA report starts with what only the owner can check.
HUMAN_CARD=${HUMAN_CARD:-$ROOT/scripts/human-card.md}

# The standing items: one line per "## H" heading of the human-only card.
jv_card_items() {
  [ -f "$HUMAN_CARD" ] || { echo "the human-only card is missing ($HUMAN_CARD)"; return; }
  grep -E '^## H[0-9]+ ' "$HUMAN_CARD" | sed 's/^## //'
}

# jv_needs_human_block [run-specific item...] -> the block every QA report starts with. Pure (test-lib.sh tests it).
jv_needs_human_block() {
  echo "== NEEDS HUMAN (only the owner can check these; see scripts/human-card.md) =="
  local i
  for i in "$@"; do [ -n "$i" ] && echo "- THIS RUN: $i"; done
  jv_card_items | sed 's/^/- card /'
  echo "== end of NEEDS HUMAN =="
}

# jv_write_report <report-file> <body-file> [run-specific item...]: the report = the NEEDS HUMAN block, then the body.
jv_write_report() {
  local out=$1 body=$2; shift 2
  { jv_needs_human_block "$@"; echo; [ -f "$body" ] && cat "$body"; } > "$out.tmp" && mv "$out.tmp" "$out"
}
