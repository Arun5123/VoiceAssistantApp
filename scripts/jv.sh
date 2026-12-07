#!/bin/zsh
# Debug commands for Jarvis QA. Usage: scripts/jv.sh <command> [args]
#   state                      screen on? locked? charging? QA mode? fake clock?
#   qa on|off                  keep the screen on while charging, 30 min, then it stops by itself
#   say "text"                 type a command; prints Jarvis's replies
#   tamil "இப்போது மணி என்ன"    type Tamil (Base64 UTF-8) through the REAL translate step; prints replies
#   file NAME                  type the UTF-8 text of <app external files>/qa/NAME (push it with adb first)
#   time "monday 09:20"        fake "now" for the schedulers (30 min, future only); also "+90m", "tomorrow 15:35"; "clear"; "status"
#   tick trader|friend-morning|friend-evening|friend-night|friend-stretch|dividend|dev|morning|rebook
#                              run that scheduler as its alarm would, on the fake clock; prints what it logged
#   tree                       screen accessibility tree -> log + files/qa/tree.txt
#   open features.shop.ShopActivity   open one of Jarvis's screens by class (design review)
#   keep save|restore          save / put back simple mode, persona and the friend's records (smoke.sh does both itself)
source "${0:A:h}/lib.sh"
cmd=$1; shift
replies() {
  sleep ${1:-4}
  $ADB logcat -d | grep -E "SpeechProcessor: (Reply:|Understood|Using alternative)|FATAL|AndroidRuntime: |JarvisDebug:|DebugCommand: Assistant|TraderClock|FriendNudges|DividendAlerts|DevClock" \
    | sed 's/^.*\(SpeechProcessor\|JarvisDebug\|DebugCommand\|TraderClock\|FriendNudges\|DividendAlerts\|DevClock\): /\1: /' | cut -c1-300
}
case $cmd in
  state) jv_state ;;
  qa) $ADB logcat -c; jv_send --es qa "${1:-status}"; jv_wait_log 5 "JarvisDebug: (STATE|QA)" | sed 's/^.*JarvisDebug: //' ;;
  say) $ADB logcat -c; jv_send --es b64 "$(jv_b64 "$1")"; echo ">> $1"; replies ${2:-4} ;;
  tamil) $ADB logcat -c; jv_send --es b64 "$(jv_b64 "$1")"; echo ">> $1"; replies ${2:-6} ;;
  file) $ADB logcat -c; jv_send --es textfile "$1"; echo ">> file $1"; replies ${2:-6} ;;
  time) $ADB logcat -c; jv_send --es time "$1"; replies 2 | grep -E "JarvisDebug: TIME|FATAL" ;;
  tick) $ADB logcat -c; jv_send --es tick "$1"; replies ${2:-5} ;;
  tree) $ADB logcat -c; jv_send --es tree 1; replies 2 | grep "TREE" ;;
  open) $ADB logcat -c; jv_send --es open "$1"; jv_wait_log 4 "JarvisDebug: OPEN" | sed 's/^.*JarvisDebug: //' ;;
  keep) $ADB logcat -c; jv_send --es keep "${1:-restore}"; jv_wait_log 6 "JarvisDebug: KEEP" | sed 's/^.*JarvisDebug: //' ;;
  *) sed -n '2,14p' "$0" ;;
esac
