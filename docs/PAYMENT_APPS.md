# Paying with GPay, PhonePe and bank apps while Jarvis is set up

Some payment and bank apps refuse to work while Jarvis is running with its screen-reading
permission (the accessibility service) or its "display over other apps" permission on. Jarvis does
not try to trick these apps or hide from their checks. Instead it steps aside: it hides its bubble
and pop-up cards, pauses its microphone while a payment app is open, and (step-aside is ON by default;
say "stop stepping aside" to turn it off) switches off its own screen reading until you turn it back on.

The steps below are for a Samsung phone. Menu names change a little between One UI versions. If a
name is different, use the search box at the top of Settings and type the words in bold.

## 1. Set up the one-press volume-key shortcut for Jarvis's screen reading

This lets you turn Jarvis's screen reading off with one press before you pay, and on again after.

1. Open **Settings**.
2. Search for **Accessibility** and open it.
3. Open **Shortcuts and gestures** (or **Accessibility shortcut**, depending on the version).
4. Turn on **Volume key shortcut** (or **Shortcut from volume keys**).
5. Choose **Jarvis** (or **Voice Assistant**, the name of its accessibility service) as the service the shortcut toggles.
6. To test: press and hold both volume keys for three seconds. A message should say the service is on or off.

Use the same press again to turn it back on after paying.

## 2. Turn off the floating bubble before paying

1. Open the Jarvis app and go to **Settings**.
2. Turn off the **floating bubble** switch (the small mic that sits over other apps). Its exact label may differ slightly.
3. Optional, to be sure: open **Settings > Apps > Jarvis > Display over other apps** and turn it off.
   Jarvis then cannot draw on top of other apps at all, so the bubble and pop-up cards stop.

Turn the bubble back on when you have finished paying, if you want it.

## 3. Turn off USB debugging after testing

USB debugging is only for the developer's testing. Many bank apps refuse to work while it is on.

1. Open **Settings > About phone > Software information**, and tap **Build number** seven times until it says you are a developer.
2. Go back to **Settings**, open **Developer options**, and turn off **USB debugging**.
3. Also turn off **Developer options** itself if you are not using it.
4. Turn it on again only when the developer asks you to test something.

## 4. What "step aside for payment apps" does

Step aside is **ON by default**. Say **"stop stepping aside"** to turn it off, or **"step aside for payment apps"** to turn it back on.
Say **"is step aside on"** to check.

When the setting is on and you open GPay, PhonePe, Paytm, BHIM, CRED, Samsung Pay or a bank app:

- Jarvis hides its bubble and any pop-up cards.
- Jarvis pauses its microphone, so it does not speak over the payment screen.
- If screen reading is on, Jarvis switches its own screen reading off.
- A notification appears: "Jarvis paused screen reading so Google Pay can take payment. Tap to turn it back on."

**Coming back by itself (since 2 December 2026):** once no payment app has been in front for a few seconds, Jarvis switches its own
screen reading back on and shows "Screen reading back on" for a moment (verified on GPay: about 6 seconds after leaving it).
It checks every 3 seconds for the first minute, then every 10 seconds, then every 30 seconds after 5 minutes, and needs two calm
readings in a row, so a quick look at an OTP message does not turn it back on mid-payment. It gives up after 30 minutes.
This needs two things set up once: **Usage access** for Jarvis (Settings > Apps > Special access > Usage data access) and the
one-time computer step in PHONE-SETUP.md (WRITE_SECURE_SETTINGS). Say **"dont turn screen reading back on automatically"** to stop it.
Without those two, tap the notification instead: it opens the accessibility settings so you can turn screen reading back on yourself.
The microphone comes back by itself either way.

When the setting is off, Jarvis only hides its bubble and pauses the microphone. Screen reading stays on.

## 5. Before you pay: a quick check

Say **"why can't I pay in GPay"**. Jarvis reads out what is on right now that could get in the way,
and what to switch off. It cannot see inside the payment app, so it only knows its own settings.

## 6. If it still fails

1. Note the exact words on the screen, for example "screen overlay detected", "app not supported on
   this device", or "rooted device". Write them down exactly, or take a photo.
2. Tell Jarvis, or send the owner, the exact error text, the name of the app, and the time.
3. Try once more with screen reading off (step 1), the bubble off (step 2) and USB debugging off (step 3).
4. If the payment app still refuses, the problem is in that app's own checks on this phone. Pay with
   the bank's website or another app, and tell the developer the exact error text.

## Things Jarvis will not do

- It will not hide from a payment app's security checks or pretend to be a different kind of app.
- It will not complete a payment for you. The UPI PIN is always entered by you in the payment app.
