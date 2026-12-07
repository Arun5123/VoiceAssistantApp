# Jarvis: the human-only card (about 15 minutes)

QA agents, the JVM dialogues and smoke.sh cannot check these. Only you can, with the phone in your hand.
Do them after a new build is on the phone. Write PASS or FAIL and the build next to each in .jarvis-work/BUGS.md
("needs human" column). Every QA report lists these items at the top until you mark them.
Each "## H" heading below is one item: scripts/lib.sh reads these headings, so keep each one on one line.

## H1 Bluetooth headset: wake, ask, hear the reply in the headset
1. Pair a Bluetooth headset or earbuds. Say the wake word, then "what time is it".
2. Expect: the reply plays in the headset, not the phone speaker, and Jarvis listens again through the headset mic.
3. Say "call Ravi", then "no". Expect: no call is made.

## H2 Physical headset button: a press starts Jarvis
1. With a wired or Bluetooth headset, press its play/pause (or call) button once while music is not playing.
2. Expect: Jarvis starts listening (you hear the start sound).

## H3 Barge-in over music: Jarvis hears you while music plays
1. Play music (YouTube Music or Spotify) at normal volume. Say the wake word, then "what's the weather".
2. Expect: the music ducks or pauses, Jarvis answers, the music comes back.

## H4 In the car: Android Auto or car Bluetooth
1. Connect to the car (Bluetooth or Android Auto). Say "send a message to <someone> saying I'm on the way".
2. Expect: Jarvis reads the message back and waits for your spoken yes; "no" sends nothing.
3. Expect: replies come out of the car speakers and are short enough to follow while driving.

## H5 Spoken Tamil: real speech, not typed text
1. Say "இப்போது மணி என்ன" (what time is it). Expect: the time, in Tamil if Tamil replies are on.
2. Say "அம்மாவுக்கு கால் பண்ணு" then "வேண்டாம்". Expect: Jarvis asks first, then calls nobody.
3. Say a Tanglish line: "naalaikku 6 manikku alarm vai". Expect: an alarm offer for 6 tomorrow, not a web search.
4. Expect: no reply says "sir" or "சார்".
