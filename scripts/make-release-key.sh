#!/bin/zsh
# One time: makes the owner's local release signing key, so verify.sh can hand over a SIGNED release APK.
# The key lives outside the project (~/.jarvis-keys, never copied anywhere); keystore.properties in the project root
# points at it and is read by app/build.gradle. Keep a backup of the .jks: a lost key means future releases cannot
# update the installed app (it would have to be uninstalled, losing its data).
# Note: the debug and release builds share one application id, so moving the phone from the debug build to the release
# build needs ONE uninstall of the debug build (its data goes with it). Decide that yourself; this script installs nothing.
set -e
ROOT=${ROOT:-/Users/arun/Desktop/VoiceAssistantApp}
JH=${JAVA_HOME:-"/Applications/Android Studio.app/Contents/jbr/Contents/Home"}
DIR=$HOME/.jarvis-keys; KS=$DIR/jarvis-release.jks; PROPS=$ROOT/keystore.properties
[ -f $PROPS ] && { echo "keystore.properties already exists: nothing to do"; exit 0; }
mkdir -p $DIR; chmod 700 $DIR
if [ ! -f $KS ]; then
  PW=$(LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 24)
  "$JH/bin/keytool" -genkeypair -keystore $KS -storepass "$PW" -keypass "$PW" -alias jarvis -keyalg RSA -keysize 3072 \
    -validity 36500 -dname "CN=Jarvis personal" >/dev/null
  chmod 600 $KS
  print -r -- "$PW" > $DIR/password.txt; chmod 600 $DIR/password.txt
else
  PW=$(cat $DIR/password.txt)
fi
umask 077
cat > $PROPS <<P
storeFile=$KS
storePassword=$PW
keyAlias=jarvis
keyPassword=$PW
P
echo "made $KS and $PROPS: back up $DIR somewhere safe (not in the project)"
