# Jarvis capabilities: start here

Jarvis is a **free, private, on-device personal voice assistant** for the owner's Samsung phone.
It understands English and Tamil (Tamil speech is translated to English before routing; replies are
English unless the user asks for Tamil). It is for personal use only and is never published.

## Golden rules (never break these)

1. **No paid or keyed APIs.** Only plain public requests (web answers, public news and market pages) and on-device models.
2. **Nothing personal leaves the phone.** Plain public searches are the only outbound data. `utils/OutboundGuard` refuses any
   request that carries card, login, phone, email, vault or SMS text, and counts hosts only, never content.
3. **Send, call, pay, delete, share, add-to-cart and settings that act need a live spoken yes.**
   Only `utils/Confirm` and `utils/ConversationState` may grant it. Replayed or queued speech never counts.
4. **Money and message content are never spoken on a locked phone.** See `features/lockscreen/LockPolicy`.
5. **Never press Pay, Buy, Order, Place order, Delete for everyone, Clear chat, Block or Report** in any app.
   Other buttons are pressed only in named, confirmed flows (WhatsApp delete, add to cart). UPI payments open the
   UPI app and the owner enters the PIN.
6. **Information only for markets.** Jarvis never places a trade or opens a broker's order screen.

## Index

| File | What is in it |
|---|---|
| [messages-and-companion.md](messages-and-companion.md) | Companion record of incoming messages, inbox sweeps, WhatsApp, mail, read-aloud, OTP, scheduled and group messages |
| [calls.md](calls.md) | Call guard (spam, auto-decline), call notes, after-call questions, call answering, call log, driving/busy modes |
| [money.md](money.md) | Ledger, expenses, voice expense log, subscriptions, split bills, schemes, Excel money sheets, UPI pay |
| [bills.md](bills.md) | Bill due dates, bill planner, pending-bill cards, "did I pay", dues report, phone plan balance |
| [shopping-and-orders.md](shopping-and-orders.md) | Shopping search, cross-app compare, add to cart, food ordering, delivery tracking |
| [markets-and-world.md](markets-and-world.md) | Trader (alerts, SIP, holidays), shares and fundamentals, breakouts, gold/forex, world news and brief |
| [media.md](media.md) | Phone songs by mood, YouTube search, radio, music controls |
| [day-and-time.md](day-and-time.md) | Alarms, reminders, day plan, briefing, morning check-in, digest, routines, timers, places, birthdays |
| [friend-and-persona.md](friend-and-persona.md) | Friend mode, persona switches, simple mode, teaching names, Tamil calendar and kurals, games |
| [phone-and-device.md](phone-and-device.md) | Phone controls, phone health, screen reading, camera/vision, doc scan, photos, IR remote, widget, wake word, Bluetooth triggers |
| [safety-and-privacy.md](safety-and-privacy.md) | SOS, safety band, vault, lock screen, voice lock, data review, survival, payment-app step-aside |
| [ui.md](ui.md) | Listening panel, mascot face, floating bubble, pop-up cards, voice tone presets, app icon, At a glance card, What I can do screen |
| [developer.md](developer.md) | Developer mode: work log, stand-up, tasks, dev lookups; flight recorder |
| [learning-and-language.md](learning-and-language.md) | Translate, dictionary, daily word, word quiz, pronunciation, knowledge and "tell me more" |
| [health-notes-lists.md](health-notes-lists.md) | Health and steps, medicines, habits, diary, lists, memory, recall, notes search, recorder, owner profile |
| [other.md](other.md) | Packages with no user voice feature of their own: api, durability, honesty, perf, ai |
| [FOR-AGENTS.md](FOR-AGENTS.md) | How the code is organised, how to add a phrase or feature, tests, build and phone commands |
| [CHANGELOG.md](CHANGELOG.md) | What changed, newest batch first |
| [PHONE-SETUP.md](PHONE-SETUP.md) | One-time phone settings the owner must switch on |
| [../PENDING-ACTIONS.md](../PENDING-ACTIONS.md) | What to do next (owner items, Claude's ordered list, done log); read first every session |
| [../FEATURE-LIST.md](../FEATURE-LIST.md) | Every feature (224) with an example phrase and status |
| [../REVIEW-2026-12-02.md](../REVIEW-2026-12-02.md), [../MEETING-2026-12-02.md](../MEETING-2026-12-02.md) | Security review and the 6-role meeting: findings, decisions D1-D9, proposed rules R7-R14 |
