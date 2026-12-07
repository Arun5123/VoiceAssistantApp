# Messages and companion

## What it does
- **Companion (batch 14):** while companion mode is on, Jarvis keeps every incoming message (WhatsApp, Gmail per
  account, SMS, other mail) on the phone, encrypted, and reports on request. Promotional senders are labelled.
- **Inbox sweep:** opens Gmail / Outlook / Telegram / WhatsApp itself through accessibility and reads the list.
- **Read aloud:** reads a message or email, with a summary for long ones.
- **Group messages, scheduled messages, auto-reply, voice notes** in Jarvis's own voice (all need a yes).
- **OTP:** reads and repeats a one-time code on request.
- **Ask pop-ups (askpop):** unanswered questions are parked and shown as a tap-to-answer notification.
- **Command or reply? (batch 15, BUG-B14-1):** while a reply or message is being dictated (WhatsApp suggested replies,
  notification replies, "What's the message for X?"), words that a feature claims as its own command ("answer everyone after
  20 seconds", "is call answering on") are not taken as the text: Jarvis asks "Did you mean the command '...', or is that your
  reply?". "command" leaves the reply and runs it (anything with an outside effect still asks its own yes); "reply" goes to the
  usual read-back. Plain replies and greetings go straight to the read-back. `utils/Confirm.commandOrDraft`. Since 2026-12-02 (P2)
  the same check runs for an email body (and "change what it says"), a group message, a voice note's words and a scheduled message.
- **Reply sends need a fresh yes (2026-12-02, N4):** the WhatsApp digest reply (`features/whatsapp/WhatsAppFlow`, permit owner
  `whatsapp.reply`) and the notification reply (`assist/NotificationFlow`, owner `notify.reply`) send only with the single-use
  permit of a live, spoken yes to the read-back, like SMS, email and calls. A replayed, queued, unlock-resumed, Did-you-mean or
  taught "yes", or one after the question expired (20 s), sends nothing and Jarvis says it needs a fresh yes. "stop" at the
  read-back says "Okay, not sent." Tests: `WhatsAppPermitTest`, `SpokenYesContractTest` (notification reply path).

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| companion | "turn on companion mode", "turn off companion mode", "companion report", "what came on Gmail", "SMS messages today", "check my WhatsApp new messages", "add this to promotional", "add Flipkart to promotional", "Flipkart is not promotional", "show my promotional messages", "stop saving my messages", "delete all my saved messages", "delete everything older than a week", "keep my messages for two weeks", "turn on whatsapp delete", "turn off whatsapp delete", "is whatsapp delete on", "companion full report" (includes the dues report) |
| mailsweep | "check my email", "check my mail", "read my emails", "check Gmail and Outlook", "any new email", "sweep my inbox" |
| inbox | "go through my WhatsApp messages", "go through my Gmail", "go through my Telegram messages" |
| whatsapp | "analyse my WhatsApp messages", "whatsapp summary", "any new whatsapp messages" |
| chatread | "read this chat", "read my WhatsApp chat with Ravi", "read the chat" |
| readaloud | "read that email", "read my last WhatsApp message from Ravi", "read that message", "read the last text" |
| sms | "any bills due", "my bills", "bank messages" (bank SMS, see bills.md) |
| groupmsg | "tell the family group I'll be late", "list my whatsapp groups" |
| autoreply | "auto reply to Amma and Ravi while I'm driving", "stop auto reply", "is auto reply on" |
| schedmsg | "remind Ravi in 3 days about the payment", "show my scheduled messages", "cancel the message to Ravi" |
| voicenote | "send Amma a good-night voice message on Telegram", "send a birthday voice note" |
| comms (OTP) | "read my otp", "what's my otp", "did i get an otp" |
| askpop | none by design: it is support code that parks unanswered questions as tap pop-ups, not a registered feature. Its routed partner is callfollow (calls.md) |

## Code (packages)
- `features/companion/` (+ `store/`, `dues/`, `wadelete/`), `features/inbox/`, `features/whatsapp/`,
  `features/mailsweep/`, `features/chatread/`, `features/readaloud/`, `features/groupmsg/`, `features/autoreply/`,
  `features/schedmsg/`, `features/voicenote/`, `features/sms/`, `features/askpop/`, `features/comms/` (OtpFeature),
  `assist/` (EmailFeature, the built-in mail and message flows).

## Settings and permissions
- **Accessibility service** (Jarvis, ON): needed by inbox, mail sweep, WhatsApp delete, chat read, screen-based replies.
- **Notification access** (Jarvis, ON): companion records only what arrives after it is on.
- **Gmail notifications per account** (Gmail app setting, "All" or "High priority"): without it that account's mail is not recorded.
- **SMS** (READ_SMS, RECEIVE_SMS, SEND_SMS) for SMS features.
- Companion store is encrypted (AES-GCM via vault cipher and a Keystore key `jarvis_companion_v1`) and excluded from backup.
- **Retention (D4 / R9):** a saved message expires on its own after **30 days** (`MsgLog.KEEP_DAYS`, checked on load and on every save);
  the store also keeps at most 5,000 records. The owner can change the number by voice: "keep my messages for two weeks" (also
  "save my messages for 10 days", "keep them for a month", "...a year" — `CompanionCommand.KEEP_DAYS`, `Companion.setKeepDays`,
  store `feature_companion`, key `keep_days`). A longer window applies at once; a shorter one asks first, because the messages now
  older than it are deleted for good, then says how many went.
- **Deleting by age:** "delete everything older than a week" (and "...older than 10 days / two weeks") deletes the older ones for
  good after the live spoken yes and says how many went. An age at or past the current window is answered with the expiry, not a
  bare "nothing": "Saved messages expire after a month, so nothing older than 2 months is kept. Nothing was deleted." The owner's
  current window is the one named, so after "keep my messages for two weeks" it says "... expire after 2 weeks ..."
  (`CompanionFeature.olderResult`, P24), because the store already pruned those on load. "delete all my saved messages" still wipes
  the whole store, without an age.

## Known limits
- Companion only sees notifications from when it is switched on; it never reads old mail history.
- A delete age of 30 days or more can never find anything: with the default expiry those messages are already gone (the answer says
  so). Raise the window with "keep my messages for ..." to make a longer age useful.
- Expiry is checked when the store is opened or a new message is saved, so an old message can sit a little longer on a phone that
  records nothing until the next message or app start.
- WhatsApp delete: only "Delete for me" and "Delete chat" are pressed; button labels vary by WhatsApp version.
- **WhatsApp delete is OFF by default (batch 15, D6)** until it passes a phone test. While off, "show my promotional messages" still lists them
  and offers to remove SMS/mail ones from Jarvis's list, but presses nothing in WhatsApp (WhatsApp ones stay in the list) and says:
  "WhatsApp delete is off until it passes a phone test; say "turn on whatsapp delete" to switch it on." Switch: "turn on whatsapp delete" /
  "turn off whatsapp delete" / "is whatsapp delete on" (store `wadelete`, key `on`; no older key existed, so every install starts off).
  Turning it on changes nothing else: every delete still needs the live spoken yes, and only Delete for me / Delete chat are pressed.
- Mail sweep reads the inbox list, not full bodies unless opened; the "Unread" flag is unverified.
- Locked phone: companion says counts only (no reading, no deleting).
- Accessibility can be switched off by payment step-aside (see safety-and-privacy.md).
