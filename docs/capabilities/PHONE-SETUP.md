# Phone setup: one-time settings

Do these once on the Samsung phone. Menu names change a little between One UI versions; use the Settings search box.
Jarvis cannot switch these on for you (no adb for permissions; the owner grants them on screen).

## Required for the batch 14 features
| # | Setting | Where | Needed by |
|---|---|---|---|
| 1 | **Accessibility: Jarvis ON** | Settings > Accessibility > Installed apps > Jarvis | WhatsApp delete, mail sweep, shop compare and add to cart, payment step-aside, YouTube tap, screen reading |
| 2 | **Notification access: Jarvis ON** | Settings > Notifications > Advanced > Device and app notifications > Jarvis | Companion (records only what arrives after this), missed, digest, WhatsApp round-up |
| 3 | **Gmail notifications per account** | Gmail > menu > Settings > each account > Notifications > "All" or "High priority" | Companion and mail sweep (without it that account's mail is not recorded) |
| 4 | **Usage access: Jarvis ON** | Settings > Apps > Special access > Usage data access > Jarvis | Sheets (app hours), phone health (or say "show my app usage hours") |
| 5 | **Music and audio: allow** | Jarvis Settings > grant permissions, or accept the prompt ("Allow access to music and audio") | Songs on the phone |
| 6 | **Call screening app: Jarvis** | Settings > Apps > Default apps > Caller ID and spam app (or Call screening app) > Jarvis | Blocking unknown numbers; without it Jarvis says it cannot block |
| 7 | **Step aside for payment apps** | Say "step aside for payment apps" (ON by default; "stop stepping aside" turns it off) | GPay, PhonePe and bank apps |
| 8 | **Missing permissions** | Say "fix my permissions" (or Jarvis Settings > "Allow feature permissions", or tap "N things need you" on the main screen): one checklist, tick and tap Allow selected | SMS, call log and contacts from earlier batches; anything still missing |

## One-time computer step (optional, makes things automatic)
- Run once with the phone plugged in: `adb shell pm grant com.example.voiceassistant android.permission.WRITE_SECURE_SETTINGS`. After that Jarvis switches its OWN screen reading and notification access on without opening Settings, and turns screen reading back on by itself a few seconds after a payment app closes (also needs Usage access, row 4). The grant survives updates; reinstalling clears it. Say "turn screen reading back on automatically" / "dont turn screen reading back on automatically" to choose.
- Android still needs your tap for: usage access, display over other apps, battery unrestricted, default phone app, call screening app, exact alarms, full-screen alerts, Do Not Disturb access (the centre walks you through them), and every runtime permission dialog.

## Payment apps (see docs/PAYMENT_APPS.md for the full steps)
- **Volume-key shortcut** for Jarvis's accessibility service: Settings > Accessibility > Shortcuts and gestures > Volume key shortcut > Jarvis. Test by holding both volume keys for three seconds.
- **Floating bubble off** before paying (Jarvis Settings). Optional: Settings > Apps > Jarvis > Display over other apps, off.
- **USB debugging off** after testing: Settings > Developer options (turn off, and turn off Developer options if unused).

## Optional
- **Battery exemption:** allow Jarvis to ignore battery optimisation so the wake word and reminders survive Doze.
- **Wake word:** turn on wake-word listening in Settings if you want "Hey Jarvis" without tapping.
- **Default assistant:** pick Jarvis as the digital assistant app (menu path unverified; search Settings for "digital assistant").
- **Delivery heads-up:** the 8 AM delivery alert is ON by default (owner decision 2026-12-01); say "turn off delivery alerts" to stop it.
- **Backup:** "back up my data" (or Settings > Back up) asks for a password on screen and writes an encrypted `Jarvis-backup-<date>.jvbk` to Downloads. Without the password nobody can open it, not even Jarvis. Saved messages, the money book, the vault, saved cards, call-answering settings and logs are never in it. Delete any older `Jarvis-backup-*.zip` files: they are not encrypted. Android's own Google backup of Jarvis is off.
- **Everyday build:** use the "daily" build on the phone (not debuggable); install the debug build only for test sessions, then turn USB debugging off.

## Check it worked
- Ask: "is companion mode on", "is step aside on", "is call answering on", "is focus mode on".
- Send a test message from another phone, then say "what's new" (companion on).
