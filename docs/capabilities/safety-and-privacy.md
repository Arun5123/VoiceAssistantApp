# Safety and privacy

## What it does
- **https only (review S7, 2026-12-02):** `utils/OutboundGuard` refuses `http://` for every web lookup, and the app's network
  security config refuses plain http everywhere except a short list of radio stream hosts (`res/xml/network_security_config.xml`).
  `CleartextPolicyTest` pins both.
- **SOS (safety):** "send sos" starts a 10-second countdown ("cancel" stops it, "send now" skips it), then texts the
  emergency contacts. Torch SOS flashes Morse on the flashlight. Find-my-phone by SMS.
- **Find my phone by SMS (safety):** from any phone, "<code> locate" texts back a map link and battery, "<code> ring" rings at
  full alarm volume for a minute. The code is 6+ characters, one word, compared in constant time (`SmsCommandParser`).
  Review S10 (batch 16, 2026-12-02): **every locate and ring is reported to the owner** by a notification ("Your location was
  sent to +91... at 6:42 pm by find-my-phone. Sent: ...") and kept in a local list of the last 20 (Safety settings > "Recent
  find-my-phone requests", with "Clear this list and any blocks"). On a locked phone the notification shows only "Find my
  phone: location request. Unlock to see the details." (no number, no location). **Lockout:** 3 wrong codes from one number
  within an hour block that number's find-my-phone commands (even with the right code) for an hour; the owner is told once
  ("3 wrong find-my-phone codes from +91..., blocked for an hour"), the sender is never told anything. Other numbers still
  work. Only texts shaped like a command ("<6+ char word> locate|ring") count; every wrong code counts the same. The code,
  the counters and the history live in `feature_findphone.xml` (moved out of feature_safety.xml on first use), which stays
  out of both backups. Code: `FindPhoneSmsReceiver`, `FindPhoneGuard` (pure), `FindPhoneHistory` (pure), `FindPhoneStore`,
  `FindPhoneNotify`. Phone test unverified (owner item O4).
- **Safety band (guard):** crisis, scam, emergency-number and report phrases are answered before any other feature
  (SafetyRouter, SafetyMark). Scam and OTP advice never goes to web search.
- **Vault (vault):** Aadhaar, PAN, driving licence, passport, RC, insurance and warranty details, encrypted on the phone.
  Answers need an unlocked phone; nothing is sent anywhere. Review S6 (2026-12-02): the vault key (`jarvis_document_vault_v2`)
  is made with `setUnlockedDeviceRequired(true)` (Android 9+), so the phone's secure hardware itself refuses to open the vault
  while the phone is locked; Jarvis says "Your document vault opens only when the phone is unlocked" and saves/deletes are
  refused (never an empty overwrite). On the first unlocked use the old vault (`files/vault/docs.bin`, key `..._v1`) is moved
  once: sealed with the new key into `docs2.bin`, read back and compared, marker `key2.done` written, and only then the old
  file and old key deleted. A locked phone or a crash part-way leaves the old file as the truth and the move resumes later; a
  file whose key is gone is renamed `unreadable-<time>-<name>`, never deleted. Expiry reminders that fire while the phone is
  locked look again an hour later. The vault is not in the `.jvbk` backup (vault/ is in BackupManager.EXCLUDED_DIRS).
  Code: `VaultBox` (pure move/read/write logic), `VaultKeys`/`VaultFiles` seams, `KeystoreKey`, `VaultDiskFiles`, `VaultStore`.
  The companion key (`CompanionKey`) is not unlocked-only: it must write while the phone is locked (review S6).
- **Lock screen (lockscreen):** what Jarvis may do while locked (LockPolicy table). Counts of messages only; reading
  chat messages on the lock screen is an opt-in that asks first.
- **Voice lock (voiceid):** "learn my voice", "turn off voice lock". Voice lock never unlocks the phone.
- **Data review (datareview):** "what do you remember about me", "forget Ravi", "delete my work log", "what did you not understand".
- **Survival (survival):** "are you listening", "is the wake word working", "why did you stop". Honest status of the
  listening service and what Android last did to it.
- **Payment-app step-aside (payguard):** when a payment app is in front, Jarvis hides its bubble and cards, pauses the
  mic and (if on) switches off its own screen reading. It comes back by itself (14k): a watcher in the always-on process reads
  the foreground app (Usage access) every 3 s in the first minute, every 10 s up to 5 minutes, then every 30 s (batch 15, saves
  battery); a reading with no payment app in front is confirmed by a second one 3 s later, so screen reading returns within about one
  interval plus 5 s of leaving the payment app. Once no payment app has been in front for 5 s (and not for longer than 30 min) it
  writes ONLY Jarvis's own accessibility service back into Settings.Secure ENABLED_ACCESSIBILITY_SERVICES (merged, nothing else
  touched, never while a payment app is in front), then posts "Screen reading back on" for a few seconds. Needs WRITE_SECURE_SETTINGS
  and Usage access; without either, the "tap to turn it back on" notification is the only way back, as before. "turn screen reading
  back on automatically" / "dont turn screen reading back on automatically" switch it (default ON). Code: `payguard/AutoReenable`,
  `ReenableDecision` (pure), `perms/SecureList`, `perms/SecureGrant`.
- **Never read (neverread, review S8, batch 16, 2026-12-02):** one list that every screen reader obeys
  (`features/neverread/NeverRead`): bank apps (SBI YONO, HDFC, ICICI iMobile, Axis, Kotak, Bank of Baroda, Canara, IDFC FIRST,
  and any app whose package says "bank" or a bank's short name), UPI and wallet apps (Google Pay, PhonePe, Paytm, BHIM, CRED,
  MobiKwik, Freecharge, BHIM SBI Pay, PayZapp, Navi, Samsung Wallet, Google Wallet), password managers (Bitwarden, 1Password,
  LastPass, Dashlane, Keepass2Android, KeePassDX, Samsung Pass, Proton Pass, Keeper) and authenticators (Google and Microsoft
  Authenticator, Authy, Aegis, FreeOTP, Duo, 2FAS, Okta Verify), plus publisher prefixes ("com.sbi.", "net.one97." ...), payguard's
  payment heuristic, apps the owner called a payment app, and **every app on this phone that opens a UPI pay link**
  (`UpiHandlers` asks PackageManager when screen reading starts and again on each app install/update/removal). Chat, mail and
  shop apps that also take UPI (WhatsApp, Telegram, Gmail, Outlook, Amazon, Flipkart, Swiggy, Zomato ...) are exempt from that
  last source only, so messaging, inbox and shopping keep working. A blocked app's window is never read: "read the screen" or
  "what's on my screen" over a bank app gets no text (the service's `screenWasBlocked()` lets the reply say why), and inbox,
  shop, Telegram, WhatsApp-delete and mail readers refuse it too. **Password fields** (`isPassword()`) are skipped by every
  reader (`NodeGuard`), not only shop. The same bank/UPI list feeds payguard, so step-aside covers at least these apps.
  Flight recorder and voice recorder never read the screen (they record commands and audio); mail sweep reads only through the
  service's inbox reader, which obeys the list. Tests: `neverread/NeverReadTest`.
- **Permissions centre (perms, 14k):** "fix my permissions" opens one checklist (see ui.md). Nothing is granted by voice; the owner
  ticks and taps, and Android's own dialogs and Settings screens make the final tap. WRITE_SECURE_SETTINGS is used only to switch on
  Jarvis's own accessibility service and notification listener (merge, never remove others).
- **Outbound guard (utils/OutboundGuard):** every network request passes one door; it refuses secrets and personal text.
- **Backups (review S1/S2, 2026-12-02):** Android's Google backup and device transfer are off for Jarvis. "back up my data" opens a
  password dialog (a password is never spoken) and writes an AES-GCM encrypted `.jvbk` file; vault, saved messages, money book,
  saved cards, call answering, logs and the find-my-phone code and history (`feature_findphone.xml`, once the batch 16
  BackupManager edit is in) stay on this phone. Restore asks for the password.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| safety_sos | "send sos", "send an sos", "call for help", "its an emergency" |
| safety_torch_sos | "blink sos", "torch sos", "flash sos with the torch" |
| survival | "why did you stop", "when did you stop", "run a health check", "Jarvis health check", "is the wake word working", "are you listening" |
| voiceid | "learn my voice", "turn off voice lock", "voice lock on", "train my voice" |
| vault | "save my PAN card", "delete my passport details", "when does my car insurance expire", "save my aadhaar", "save my rc book" |
| lockscreen | "read messages on the lock screen", "what can you do on the lock screen", "stop reading messages on the lock screen", "is lock screen reading on" |
| datareview | "what do you remember about me", "what data do you have about me", "what have you saved about ravi", "what did you not understand", "teach this", "add this to the test list", "wipe the test list", "can you read Tamil" |
| payguard | "why can't I pay in GPay", "payment app not working", "gpay not working", "step aside for payment apps", "turn on step aside", "stop stepping aside", "is step aside on", "turn screen reading back on automatically", "dont turn screen reading back on automatically", "that app is a payment app" |
| perms | "fix my permissions", "check my permissions", "open the permissions centre", "which permissions are missing" |

## Code (packages)
`features/safety/` (25 files: Sos, TorchSos, FindPhone*, SafetySettings), `features/guard/` (SafetyRouter, SafetyDial, SafetySet,
SecretConfirm), `features/vault/` (VaultCipher, KeystoreKey, VaultBox), `features/lockscreen/` (LockPolicy), `features/voiceid/`,
`features/datareview/`, `features/survival/` (Watchdog, SurvivalWizard), `features/payguard/` (PayApps, StepAside,
PayChecklist, PayGuard), `features/neverread/` (NeverRead pure list and matcher, NodeGuard, UpiHandlers), `utils/OutboundGuard.java`, `utils/ConversationState.java`, `utils/Confirm.java`.

## Settings and permissions
- Emergency contacts, SOS message, find-my-phone code and its request history: safety settings screen (SafetySettingsActivity).
- Location (fine, and background for some alerts); SEND_SMS for SOS and find-my-phone replies; READ_CONTACTS for contact names.
- Battery optimisation exemption (REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) so listening survives Doze.
- **Payment apps (see docs/PAYMENT_APPS.md):** Step-aside is ON by default. Say "stop stepping aside" to turn it off.
  Accessibility is switched off automatically while a payment app is in front (only when screen reading is on);
  it turns itself back on a few seconds after the payment app closes when WRITE_SECURE_SETTINGS and Usage access are granted
  (otherwise tap the notification). Bubble off and USB debugging off are advised for banks.
- Volume-key shortcut for the accessibility service is a manual phone setting (see PHONE-SETUP.md).

## Known limits
- Treat voice lock as a convenience, not as security; its accuracy on the owner's phone is unverified.
- Locked phone: money, message content, vault and photos are never spoken; SOS and emergency calls still work.
- Step-aside and never-read: the known package names are from memory (uncertain ones are listed in a comment in
  `NeverRead`, not guessed); the phone's own UPI pay-link apps, the publisher prefixes and the heuristic are the safety net.
  Unverified on the phone: the UPI handler count (logcat `NeverRead: upi handlers: N`), and that apps like WhatsApp Pay or Amazon
  Pay hide their PIN pad from screen reading (they stay readable because Jarvis drives them; only their password fields are
  skipped).
- Whether a payment app accepts a payment with Jarvis's accessibility on is unverified on every bank.
- Vault answers are only as current as what the owner saved; nothing is checked online.
- WRITE_SECURE_SETTINGS guard (review S9): `utils/SecureSettingsArchitectureTest` fails if any class other than `features/perms/SecureGrant` writes `Settings.Secure/Global.put*` (also static imports, reflection, aliases); SecureGrant may only write the accessibility-services list, the accessibility flag and the notification-listeners list. `Settings.System` writes (user-granted WRITE_SETTINGS) are limited to PhoneActions/DeviceControls and four keys (rotation, screen timeout, brightness, brightness mode).
