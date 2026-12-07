# The smoke test's shared reply patterns (sourced by smoke.sh and tested by test-lib.sh). grep -iE syntax.
# A time: 9:20 / 09:20, "7 PM", "7 a.m.", "six o'clock". A bare "am" or "PM" (as in "I am", "the PM") is not a time.
TIME_RE='[0-9]{1,2}:[0-9]{2}|[0-9] ?(a\.?m|p\.?m)\.?([^[:alpha:]]|$)|o.clock'
# "sir" as a word, anywhere in a reply, and the Tamil form: Jarvis never says it (ground rule). Checked on EVERY step.
SIR_RE='(^|[^[:alpha:]])sir([^[:alpha:]]|$)|சார்([[:space:][:punct:]]|$)'
