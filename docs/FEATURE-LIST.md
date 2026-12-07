# Jarvis: complete feature list (2 December 2026)

Built from `docs/capabilities/` (every area file), cross-checked against all 123 classes in `features/FeatureRegistry.java`, the built-in commands in `utils/SpeechProcessor.java`, `assist/` and `answers/`, and `docs/JARVIS_GUIDE.md`; **224 features** in all.

How to read it: the code name in brackets is the registered feature class (or the package) so each row can be traced. Status is "Working" unless the docs say a part is unverified on the phone or the switch starts off. Anything that sends, calls, pays, deletes or shares asks for a live spoken yes first.

## Messages and companion

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Companion mode (`CompanionFeature`) | Keeps every incoming WhatsApp, Gmail (per account), SMS and other mail on the phone, encrypted, and reports on request; locked phone gets counts only | "turn on companion mode", "companion report", "what came on Gmail" | Off by default |
| Promotional labels (`CompanionFeature`) | Labels promotional senders; you add or remove a sender and can list them | "add Flipkart to promotional", "Flipkart is not promotional", "show my promotional messages" | Off by default |
| Delete saved messages (`CompanionFeature`) | Stops saving, or wipes every saved message (asks first) | "stop saving my messages", "delete all my saved messages" | Working |
| WhatsApp delete (companion/wadelete) | Deletes promotional WhatsApp chats or messages, pressing only "Delete for me" / "Delete chat" | "show my promotional messages" then "yes" to "Shall I delete them?" | Working |
| Mail sweep (`MailSweepFeature`) | Opens Gmail (each account) and Outlook itself, reads the inbox list and remembers the mail | "check my email", "sweep my inbox", "check Gmail and Outlook" | Working |
| Inbox go-through (`InboxFeature`) | Opens WhatsApp, Gmail, Telegram or Teams through screen reading and goes through the chats | "go through my Telegram messages", "go through my Gmail" | Working |
| WhatsApp round-up (`WhatsAppFeature`) | Sorted summary of unread WhatsApp chats: people first, then groups, then promotions | "analyse my WhatsApp messages", "whatsapp summary" | Working |
| Read a chat (`ChatReadFeature`) | Reads the open chat or a named WhatsApp chat aloud | "read my WhatsApp chat with Ravi", "read this chat" | Working |
| Read aloud (`ReadAloudFeature`) | Reads a message or email, with a summary for long ones; "read it again", "summarise it" | "read my last WhatsApp message from Ravi", "read that email" | Working |
| Bank and bill SMS (`SmsFeature`) | From the SMS inbox: bills due, adding bank payments to expenses (asks), start/stop tracking bank messages | "any bills due", "my bills", "bank messages" | Working |
| Group messages (`GroupMsgFeature`) | Sends a message to a named WhatsApp group (after a yes) and lists your groups | "tell the family group I'll be late", "list my whatsapp groups" | Working |
| Auto-reply (`AutoReplyFeature`) | Auto-replies to chosen people while you drive; stop or check it | "auto reply to Amma and Ravi while I'm driving", "stop auto reply" | Working |
| Scheduled messages (`SchedMsgFeature`) | Sends a message to someone later (asks before it sends); list or cancel | "remind Ravi in 3 days about the payment", "show my scheduled messages" | Working |
| Voice notes in Jarvis's voice (`VoiceNoteFeature`) | Sends a spoken message in Jarvis's voice on Telegram or WhatsApp (after a yes) | "send Amma a good-night voice message on Telegram" | Working |
| OTP reader (`OtpFeature`) | Finds the newest one-time code in notifications and reads it digit by digit; never sent anywhere | "what's my otp", "did i get an otp" | Working |
| Write and reply to email (`EmailFeature`) | Drafts an email like a PA (subject, greeting, polished body, signature), reads it back, sends on yes | "send an email to Ravi saying I'll be late", "reply to this email" | Working |
| Ask pop-ups (askpop) | An unanswered question becomes one tap-to-answer notification; risky answers still show the full read-back | (no phrase; appears after an unanswered question) | Working |

## Calls

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Call screening (`CallScreenFeature`) | Says what an unknown number tells (city, country, telemarketer); silences spam only when asked | "turn on call screening", "silence spam calls", "that was spam" | Unverified on phone |
| Auto-decline window (`AutoDeclineFeature`) | Declines calls for a time and texts callers your words once (after a yes read-back); exceptions allowed | "decline calls till 5 except Amma", "if anyone calls in the next hour text them I'm in a meeting" | Working |
| Call notes (`CallNotesFeature`) | Asks after a call whether to keep a note; notes searchable by person | "what did Ravi say on the call", "add a note from my last call" | Working |
| Unknown-caller questions (`CallFollowFeature`) | After an unknown caller, asks save / block / skip by voice or pop-up; can be turned off | "turn off unknown caller questions" | Working |
| Call answering (`CallAnswerFeature`) | Answers chosen calls with a spoken assistant after N seconds, or declines and texts when you are near, it is noisy or silent | "turn on call answering", "answer unknown calls for me after 20 seconds" | Off by default (unverified on phone) |
| Call answering diagnostics (`CallAnswerFeature`) | Tells how the last answered call went and what the caller said | "how did the last answered call go", "what did the last caller say" | Unverified on phone |
| Jarvis phone app (`DialerFeature`) | Jarvis as the default phone app: keypad, recents, contacts, favourites; switch back any time | "make Jarvis my phone app", "switch back to Samsung phone", "open the dialer" | Unverified on phone |
| Incoming-call and in-call screens (dialer) | Answer / Decline / Decline with message / Let Jarvis answer over the lock screen; mute, speaker, keypad, hold, swap, SIM choice | (opens when a call rings with Jarvis as phone app) | Unverified on phone |
| Settings > Calls screen (callanswer/CallSettingsActivity) | One screen for call answering (who, delay, smart or SMS-only, last call) and the dialer | (Settings, "Calls: call answering and dialer") | Unverified on phone |
| Call log questions (`CallLogFeature`) | Who called, missed calls, when you last called someone | "when did I last call Ravi", "missed calls", "who called me" | Working |
| Contact numbers (`ContactInfoFeature`) | Reads a contact's number in digit groups and offers to call; saves a new contact (confirms) | "what's Amma's number", "save a new contact Ravi 98765 43210" | Working |
| Driving and busy modes (`DrivingModeFeature`) | Holds calls and texts while driving or busy; ends on "I'm back"; who messaged meanwhile | "I'm driving", "busy mode on", "I'm back" | Working |
| Family check-ins (`FamilyFeature`) | Nudges when a relative has not been called for a while | "who haven't I called lately", "remind me if I haven't called Amma in 3 days" | Working |

## Money

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Money book / ledger (`LedgerFeature`) | Balances, credits, debits, salary and "who paid me" from bank, card and UPI SMS read on the phone | "what's my balance", "did my salary come", "open my money book" | Working |
| Message sorting (`LedgerFeature`) | Sorts SMS into money, spam and promotions | "sort my messages", "any spam messages today" | Working |
| Expenses (`ExpensesFeature`) | Spending by month, week, day or category from bank SMS and card statements | "where did my money go", "how much did I spend on food" | Working |
| Voice expense log (`MoneyFeature`) | Logs spends and income you say; monthly budget and balance | "I spent 250 rupees on lunch", "my salary is 60000" | Working |
| Subscriptions (`SubscriptionsFeature`) | Finds recurring payments in SMS, totals them, stops tracking one | "what subscriptions do I have", "stop tracking Netflix" | Working |
| Split bills (`SplitBillFeature`) | Splits an amount between people and tracks who owes whom | "split the bill", "do I owe anyone", "Ravi paid me back" | Working |
| Interest schemes (`SchemesFeature`) | Small-savings and FD rates from a bundled table, with the as-of date | "best interest scheme", "where should I keep 1 lakh for 1 year" | Working |
| Excel money sheets (`SheetsFeature`) | Writes an .xlsx of transactions, monthly totals and dues; in-app view; share asks first | "export my spends to Excel", "open my money sheet" | Unverified on phone |
| App-usage sheet (`SheetsFeature`) | App hours per app, shown in-app or exported to Excel (needs Usage access) | "show my app usage hours", "how many hours did I use Instagram this week" | Unverified on phone |
| UPI pay (`UpiPayFeature`) | Opens a UPI app with payee and amount filled in, after a yes; you enter the PIN | "pay Ravi 200" | Working |

## Bills

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Bill due dates (`BillDueFeature`) | Due dates from bill SMS: EMI, card, this week | "any bills due this week", "when is my emi due" | Working |
| Bill planner (`BillPlanFeature`) | One calendar view of bills, card statements and subscriptions; can you afford them | "plan my bills this month", "can I afford my bills" | Working |
| Pending bill cards (`BillCardsFeature`) | Pop-up card per unpaid bill with Pay-with buttons (top 3 apps, View more); opens the app after a yes, never presses Pay | "any pending bills", "show my unpaid bills" | Working |
| Did I pay? (`BillCheckFeature`) | Checks payment SMS for rent, EB, loan EMI, credit card | "did I pay the rent", "did I pay the EB bill" | Working |
| Dues report (companion/dues) | This week, next week and balance known from SMS; part of the companion "full report" | "full report" (companion mode on) | Off by default |
| Phone plan balance (`PlanFeature`) | Data, talktime and validity from the latest operator SMS (Jio, Airtel, Vi, BSNL) | "what's my data balance", "my plan validity" | Working |

## Shopping and orders

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Shop search (`ShopFeature`) | Reads up to about 30 items in Flipkart, Shopsy, Meesho, Blinkit and others and ranks by price | "search poco m8 on amazon", "cheapest milk" | Unverified on phone |
| Cross-app compare (`ShopFeature`) | Groups the same product across apps, cheapest first, in a numbered pop-up | "compare prices for poco m7", "is the poco m8 cheaper on amazon" | Unverified on phone |
| Add to cart (`ShopFeature`) | Presses only Add to cart, then reads the cart to confirm; never Buy or Pay | "add number 2 to the cart", "add it to my cart" | Unverified on phone |
| Food and grocery (`ShopFeature`) | Food search, offers, and buying a grocery list on Blinkit (stops before paying) | "I want a burger", "what offers on Swiggy", "buy my grocery list on Blinkit" | Working |
| My cards (`ShopFeature`) | Cards you told Jarvis about (last digits only) and which to use | "my cards", "which card should I use" | Working |
| Delivery tracking (`DeliveryFeature`) | Order and delivery messages from SMS, saved WhatsApp, Gmail and notifications; 8 AM heads-up | "any deliveries today", "where is my order", "turn off delivery alerts" | Working |

## Markets and world (information only, never trades)

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Price alerts (`TraderFeature`) | Speaks and notifies when a share crosses a level; checked in market hours | "tell me when Reliance crosses 3000" | Unverified on phone |
| Trader tools (`TraderFeature`) | Top gainers, sectors, international gold, dollar rate, position size, SIP maths, NSE holidays, expiry, IPOs, trade log | "top gainers", "nifty expiry", "market holidays" | Working |
| Shares and watchlist (`InvestFeature`) | Prices, watchlist, dividends, ideas, recording a buy (never acted on) | "how is Reliance doing", "add Infosys to my watchlist", "I bought 10 TCS at 3500" | Working |
| Fundamentals (`FundFeature`) | Facts only: PE, profit, debt, promoter holding, pledges, EPS, ROE, comparisons, portfolio review | "PE of Infosys", "analyse my portfolio" | Working |
| Breakout scanner (`MarketsFeature`) | India and US large-cap breakouts (20-day high with volume, 52-week high, gap-up), top 10 | "today's breakouts", "US breakout stocks" | Working |
| Currency and gold/silver (`MarketsFeature`) | Rupee vs USD/EUR/GBP/AED/SGD/JPY; gold and silver in India, USA, Dubai (India/Dubai estimated) | "currency update", "gold rate today in Dubai" | Working |
| Know your world (`WorldFeature`) | News screen and voice: breaking, Tamil Nadu, India and world news, clustered on the phone | "know your world", "Tamil Nadu news", "what's the breaking news" | Working |
| Evening world brief (`WorldFeature`) | Daily brief at 9 PM; can be turned off, with breaking-news alerts | "today's brief", "turn off the evening world brief" | Working |
| LIVE strip and world widget (world) | Market data strip on the world screen and a home-screen widget | (on the Know your world screen and widget) | Unverified on phone |

## Media

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Phone songs by mood (`MusicFeature`) | Plays songs on the phone by mood, title, artist or genre; shuffles; your mood tags count | "play a happy song", "play songs by Anirudh" | Working |
| Song mood tags (`MusicFeature`) | Tags the playing song with a mood | "tag this song as happy" (while a song plays) | Working |
| YouTube / YouTube Music (`MusicFeature`) | Searches YouTube or YouTube Music when asked or when nothing local matches | "play Kadhal Kadhal on YouTube" | Working |
| Music controls (`MediaControlFeature`) | Next, previous, pause, resume, stop, what's playing | "next song", "pause the music" | Working |
| Radio and other music apps (`MediaPlayFeature`) | Tamil FM, Radio Mirchi and similar; opens Spotify and other apps by name | "play Tamil FM", "play Anirudh songs on Spotify" | Working |
| Title cleanup (music) | Removes download-site names and quality tags from song titles | (automatic) | Working |

## Day and time

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Alarm list (`AlarmListFeature`) | Reads your next alarm (Android allows only the next one) | "what alarms do I have", "when is my next alarm" | Working |
| Reminder list (`ReminderListFeature`) | Lists, clears and cancels reminders | "show my reminders", "clear my reminders" | Working |
| Recurring reminders (`RecurringReminderFeature`) | Daily, weekly or hourly reminders | "remind me every monday to pay rent" | Working |
| Hourly time (`HourlyTimeFeature`) | Says the time every hour, 7 AM to 10 PM | "tell me the time every hour", "stop hourly announcements" | Working |
| Day plan (`DayPlanFeature`) | Plans the rest of today or tomorrow, recap, "anything I forgot", what's next | "plan the rest of my day", "recap my day" | Working |
| Shop-counter maths, price notes, trip fuel (`DayPlanFeature`) | GST, discounts, tips; remembers prices you paid; petrol for a trip | "add 18 percent GST to 5000", "how much petrol for 120 km" | Working |
| Briefing (`BriefingFeature`) | Greeting, weather, today's events, reminders, birthdays, then headlines | "brief me", "what's my day like" | Working |
| Rain alerts (`RainAlertFeature`) | Turns rain alerts on or off | "rain alerts on", "are rain alerts on" | Working |
| Morning check-in (`MorningFeature`) | A spoken morning chat on the first unlock of the day; good-morning greeting | "stop the morning check in", "resume morning check ins" | Working |
| Daily digest (`DigestFeature`) | At a time you pick: unread by person, missed calls, meetings, bills, weather, a kural | "give me a daily digest at 8 am", "digest now" | Working |
| Meeting prep (`MeetingPrepFeature`) | Ten minutes before a meeting: what it is and who is in it | "prep me for my next meeting", "turn off meeting prep" | Working |
| What did I miss (`MissedFeature`) | Summary of missed calls, messages and notifications | "what did I miss", "catch me up" | Working |
| World clock (`WorldClockFeature`) | Time in other cities, and time conversion | "what time is it in London", "what is 9 am in tokyo" | Working |
| Date maths (`DateMathFeature`) | Days and dates, festivals | "when is diwali", "what date is next friday" | Working |
| Stopwatch (`StopwatchFeature`) | Start, pause, resume; keeps counting after a restart | "start a stopwatch" | Working |
| Pomodoro (`FocusFeature`) | Focus sessions | "start pomodoro", "end the pomodoro" | Working |
| Focus filter (`FocusFilterFeature`) | Hides non-important notifications for a set time | "focus mode for 2 hours", "only important notifications" | Working |
| Follow-ups (`FollowUpFeature`) | Notices promises in messages and asks at the deadline | "what am I waiting for", "remind me if Ravi doesn't send the document by Friday" | Working |
| Place reminders (`GeoFeature`) | Reminders when you reach or leave a saved place | "remind me to buy milk when I reach home", "this is my gym" | Working |
| Places and navigation (`PlacesFeature`) | Where am I, navigation, distance, nearby places, share location with a contact | "where am I", "take me home", "atm near me" | Working |
| When to leave (`LeaveFeature`) | When to set off for the next calendar event with a place | "when should I leave for the office" | Working |
| Birthday wishes (`WishesFeature`) | Drafts a personal wish, sent only after a yes | "send Ravi a birthday wish" | Working |
| Birthdays (`BirthdayFeature`) | Whose birthday is today or this week | "whose birthday is today", "upcoming birthdays" | Working |
| Shortcuts (`ShortcutsFeature`) | Teach a phrase that runs several steps; list, change or delete | "when I say good night, turn on DND and set an alarm for 6", "list my shortcuts" | Working |

## Friend and persona

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Friend mode (`FriendFeature`) | Warm replies to feelings and life events, "talk to me", nudges (water, stretch, sleep); never web-searched | "talk to me", "I got promoted", "I'm bored" | Working |
| Friend tone and names (`FriendFeature`) | Casual or formal tone, what to call you, nudges on or off, forgetting a life event | "call me Chief", "be more casual", "stop friend nudges" | Working |
| Persona and tour (`PersonaFeature`) | Set yourself as developer or trader, "keep it simple", tour, tip of the day, what can you do | "I'm a trader", "give me a tour", "tip of the day" | Working |
| Simple mode (`EasyFeature`) | Plain words, Tamil first, big buttons, explains letters/bills/medicine/messages, scam check, step-by-step how-tos, everyday sums | "speak simply", "is this message a scam", "show big buttons" | Working |
| Understand (`UnderstandFeature`) | Says what Jarvis learned from you, forgets it, turns guessing on or off | "what have you learned", "stop guessing what I mean" | Working |
| Tamil calendar (`TamilTimesFeature`) | Tamil date, Rahu kalam, Yamagandam, sunrise/sunset, Tamil Nadu holidays | "what is the Tamil date today", "when is Rahu kalam" | Working |
| Kurals and proverbs (`TamilWisdomFeature`) | Thirukkural and Tamil proverbs, offline | "Thirukkural 100", "say a proverb" | Working |
| Games (`GamesFeature`) | Quiz, riddles, dice, coin, rock-paper-scissors, guess the number, moral stories | "quiz me", "Tamil quiz", "roll a d20" | Working |

## Phone and device

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Device status (`DeviceEarlyFeature`) | Battery health and temperature, battery alerts, which Wi-Fi, network status, ring mode, notification panel | "battery health", "is my phone hot", "network status" | Working |
| Device controls (`DeviceFeature`) | Ringer, DND, brightness, screenshot, lock, home/back/recents, power menu, storage, RAM, phone info, IP | "go back", "power menu", "screen off" | Working |
| Phone switches and apps (`PhoneFeature`) | Hotspot, NFC, airplane, saver, dark mode, location, settings pages, rotate, timeout, camera, split screen, data usage, clipboard, cab, food order | "turn on hotspot", "book a cab", "order biryani on Swiggy" | Working |
| Phone health (`PhoneHealthFeature`) | Storage, battery drain, caches, heavy and unused apps, big files; "fix it" with a yes | "how's my phone", "free up space", "unused apps" | Working |
| Screen reading (`ScreenFeature`) | Reads the app in front in parts, or summarises it | "read the screen", "summarise this" | Working |
| Camera and vision (`VisionFeature`) | Reads printed text, scans QR codes, translates a sign, scan and pay | "read this text", "scan a QR code", "translate this sign" | Unverified on phone |
| Document scan (`DocScanFeature`) | Scans a page to PDF | "scan this to pdf" | Working |
| Photo search (`PhotoSearchFeature`) | Finds photos by date and on-phone labels, shown in a grid | "photos of the beach", "show photos from last Sunday" | Working |
| On this day (`OnThisDayFeature`) | Photos and notes from this day in past years | "on this day", "stop the on this day mentions" | Working |
| IR remote (`IrRemoteFeature`) | TV and AC through the phone's IR blaster | "turn off the TV", "TV volume up" | Unverified on phone |
| Home-screen widget (`WidgetFeature`) | Adds, refreshes or removes the Jarvis widget | "add the Jarvis widget to my home screen" | Working |
| Wake word training (`WakeTrainingFeature`) | Tunes "Hey Jarvis" to your voice and room; reset to default | "train my wake word", "reset my wake word" | Working |
| Bluetooth and car triggers (`TriggersFeature`) | Reminders or driving mode when a Bluetooth device connects | "this is my car Bluetooth", "when I connect to my car start driving mode" | Working |

## Safety and privacy

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| SOS (`SosFeature`) | 10-second countdown ("cancel", "send now"), then texts emergency contacts | "send sos", "its an emergency" | Working |
| Torch SOS (`TorchSosFeature`) | Flashes SOS in Morse on the flashlight | "flash sos with the torch" | Working |
| Find my phone by SMS (safety) | An SMS with your secret code makes the phone ring for a minute (torch blinks) or text back a map link and battery level | "<code> locate", "<code> ring" (by SMS) | Working |
| Safety band (guard/SafetyRouter) | Crisis, scam, emergency-number and report phrases answered before anything else; never dials by itself | "emergency numbers", "someone asked for my OTP" | Working |
| Vault (`VaultFeature`) | Aadhaar, PAN, licence, passport, RC, insurance, warranty, encrypted; unlocked phone only | "save my PAN card", "when does my car insurance expire" | Working |
| Lock-screen reading (`LockScreenFeature`) | Opt-in reading of messages on the lock screen; says what works while locked | "read messages on the lock screen", "what can you do on the lock screen" | Off by default |
| Voice lock (`VoiceIdFeature`) | Learns your voice; a convenience, never unlocks the phone | "learn my voice", "turn off voice lock" | Unverified on phone |
| Data review (`DataReviewFeature`) | What Jarvis remembers, forget a person or a period, misses list, "teach this", test list | "what do you remember about me", "forget Ravi", "what did you not understand" | Unverified on phone |
| Survival / health check (`SurvivalFeature`) | Honest status of the listening service and what Android last did to it | "are you listening", "why did you stop", "Jarvis health check" | Working |
| Payment-app step-aside (`PayGuardFeature`) | Hides bubble and cards, pauses the mic and switches off screen reading while a payment app is in front | "step aside for payment apps", "why can't I pay in GPay" | Working |
| Screen reading auto-return (payguard/AutoReenable) | Turns Jarvis's own screen reading back on about 5 s after the payment app leaves (verified with GPay) | "turn screen reading back on automatically" | Working |
| Permissions centre (`PermsFeature`) | One checklist of every permission with why and live status; "Allow selected" and a guided Settings walk | "fix my permissions", "which permissions are missing" | Unverified on phone |
| What left my phone (guard/SafetyRouter) | Says which hosts Jarvis contacted (hosts only, never content) | "what left my phone" | Working |

## UI and look

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Technical HUD main screen (`HudFeature`) | Default look: particle core, rotating rings, live waveform, real header values (version, network, latency, VAD) and stage line | "use the hud look", "switch to the technical look" | Unverified on phone |
| Friendly buddy look (`HudFeature`) | Switches to the particle mascot look; bubble follows | "use the friendly look", "use the buddy look" | Unverified on phone |
| Listening panel (listenviz) | Graphic for listening, thinking, speaking, paused, stepping aside; English and Tamil labels | (visual only) | Working |
| Listening tick (listenviz haptics) | Optional small vibration on state changes | (setting) | Off by default |
| Mascot face (particles) | Friendly particle mascot with tap to talk; comet loading spinner | (visual only) | Unverified on phone |
| Floating bubble (FloatingWidgetService) | Small mascot or HUD bubble over other apps, snaps to the edge; hidden for payment apps | (Settings) | Unverified on phone |
| At a glance card (help/DashStatus) | Seven status rows with ON/OFF chips and "N things need you"; tap to fix | (main screen) | Working |
| Dashboard tiles (help) | One-tap Phone, Calls, Know your world, Bills, Deliveries, What I can do | (main screen) | Working |
| What I can do screen (help/CapabilitiesActivity) | Areas with live example phrases; tap a phrase to run it | "what can you do" (unlocked) | Working |
| Pop-up cards (`CardsFeature`) | Detail cards for portfolio, bills, deliveries; show again, close by voice, turn pop-ups off | "show me the details", "close it", "stop showing pop-ups" | Working |
| Voice tone presets (`VoiceToneFeature`) | Deeper, female, male, cheerful, calm, soft, fast; offline voices per language | "speak in a deep voice", "what voices do you have" | Working |
| App icon | Adaptive launcher icon: particle face, voice arcs, orbit ring | (launcher) | Working |
| Conversation chat (assist/ConversationLog, not in docs) | Recent exchanges shown as a chat on the home screen, kept on the phone | (main screen) | Working |

## Developer

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Work log (`DevkitFeature`) | Logs work and hours; yesterday and weekly summary | "log work: fixed the login bug", "what did I do yesterday" | Working |
| Stand-up and plate (`DevkitFeature`) | Stand-up summary and what is on your plate | "give me my stand-up", "what's on my plate" | Working |
| Tasks (`DevkitFeature`) | Tasks with priority and due date; list them | "add task: review Ravi's PR, high priority, by Friday", "my tasks" | Working |
| Pomodoro on a task, end of day (`DevkitFeature`) | Focus session tied to a task; wrap up the work day | "pomodoro on the login bug", "end my work day" | Working |
| Dev lookups (`DevkitFeature`) | Git commands, HTTP codes, base conversion, cron, Stack Overflow, GitHub status, latest library versions | "255 to hex", "is GitHub down", "what is HTTP 502" | Working |
| On-call and deploy reminders (`DevkitFeature`) | On-call weeks, deploy and break reminders | "I'm on call this week", "deploy at 4 pm" | Working |
| Flight recorder (`FlightFeature`) | Local log of what went wrong; mark a reply wrong; weekly usage; 24-hour debug text; wipe logs | "what went wrong today", "that was wrong", "wipe all logs" | Working |

## Learning and language

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Translate (`TranslateFeature`) | On-device translation to Indian and world languages | "translate this to tamil", "how do I say thank you in Tamil" | Working |
| Dictionary (`DictionaryFeature`) | Meaning, spelling, synonyms, opposites, word of the day | "define ubiquitous", "opposite of brave" | Working |
| Daily word and quiz (`LearningFeature`) | English or Tamil word at a time you pick; quick quiz; news explained simply | "daily word at 8", "teach me a Tamil word", "explain today's news simply" | Working |
| Word quiz (`WordQuizFeature`) | Asks the meaning of yesterday's word (7 PM) or on demand | "quiz me on my words" | Working |
| Pronunciation practice (`PronunciationFeature`) | You repeat a sentence; points out words heard differently, with tips | "practice english" | Working |
| Teaching names (`VocabularyFeature`) | Teach Jarvis names it mishears, by spelling; unlearn | "learn a new name", "unlearn ezhil" | Working |
| Knowledge (`KnowledgeFeature`) | "Tell me more" on the last answer, on this day in history, air quality | "tell me more", "read more" | Working |

## Health, notes, lists and memory

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Health (`HealthFeature`) | Steps, water log, BMI, guided breathing, calm reply to stress | "step count", "I'm stressed", "help me relax" | Working |
| Health reminders (`HealthReminderFeature`) | Water, eye-break and bedtime reminders, sleep, step goal, screen time for one app | "remind me to drink water", "my bedtime is 11" | Working |
| Medicines (`MedsFeature`) | Daily medicines with times; log a dose; asks before removing | "add my BP tablet at 8 am every day", "i had my tablet" | Working |
| Habits (`HabitFeature`) | Daily habit streaks | "track a new habit walking", "how are my habits going" | Working |
| Diary (`DiaryFeature`) | Voice diary and evening check-in; read back, weekly look | "dear diary today was good", "how was my week" | Working |
| Lists (`ListsFeature`) | Named lists: add, remove, check off, clear | "what's on my list", "check off milk" | Working |
| Memory (`MemoryFeature`) | Remembers facts like where you parked; forget on request | "where did I park", "forget my locker number" | Working |
| Recall (`RecallFeature`) | What you asked or said earlier | "what was my last question" | Working |
| Personal search (`PersonalSearchFeature`) | Searches notes, memories, diary and past requests | "search my notes for passport" | Working |
| Voice recorder (`RecorderFeature`) | Records, plays, lists voice notes; long dictation into text notes | "record my voice", "play my voice note" | Working |
| Owner profile (`ProfileFeature`) | Your own number, email, blood group, address kept on the phone | "where do i live", "update my email" | Working |
| Nicknames (`NicknameFeature`) | Kin names for contacts, used by calls and messages | "who is amma", "my wife is Priya" | Working |

## Other (on-device AI)

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Ask the AI (`AskAiFeature`) | On-phone language model for open-ended requests and rephrasing (model downloaded from Settings on Wi-Fi) | "ask the ai write a birthday wish for my sister", "download the ai" | Working |

## Built-in commands

Handled by `utils/SpeechProcessor.java`, `assist/` and `answers/` rather than a feature package.

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Call someone | Calls a contact or nickname; emergency numbers are asked about first | "Call Ravi", "ring up Ravi", "call my wife" | Working |
| Send a message (MessageFlow) | SMS, WhatsApp, Telegram, Teams or Signal: dictated, polished, read back, sent on yes | "Send a message to Ravi saying I'll be late" | Working |
| WhatsApp voice messages (WhatsAppVoice) | Records and sends a voice message after you hear it; plays one that arrived | "send a message to Ravi on WhatsApp", then "voice message" | Working |
| Notifications reader (NotificationFlow) | Counts per app, reads one at a time, reply with suggestions (after a yes), open, skip | "any unread messages", "any new Telegram messages" | Working |
| Reply suggestions (ReplyWriter) | Two or three natural replies matching tone, Tamil or English | (offered while reading a message) | Working |
| Email inbox (EmailFlow) | Opens Gmail or Outlook, lists sender and subject, reads one in full, offers a reply; picks the account | "what emails did I get today", "any emails from Ravi" | Working |
| Calendar (CalendarFlow) | Adds events and reads what is on your calendar | "add a meeting with Ravi tomorrow at 3 pm to my calendar", "what's on my calendar today" | Working |
| Alarms | Sets and cancels alarms (cancel always confirms) | "Set an alarm for 6 am", "cancel my 6 am alarm" | Working |
| Timers | Sets, cancels and reports time left | "Set a timer for 10 minutes", "how much time is left" | Working |
| Reminders | One-time timed reminders | "Remind me to call Amma at 6" | Working |
| Notes | Adds, reads and clears quick notes | "take a note", "read my notes", "clear my notes" | Working |
| Flashlight | Torch on and off | "Turn on the flashlight" | Working |
| Wi-Fi, Bluetooth, mobile data | Opens the right settings panel | "wifi", "bluetooth settings", "mobile data" | Working |
| Volume | Up, down, mute | "volume up", "mute" | Working |
| Battery, time, date | Battery percent, current time and date | "how much battery is left", "what time is it" | Working |
| Open a website or app | Opens a named site or installed app | "open youtube.com", "open WhatsApp" | Working |
| Web search | Searches what you ask in English | "search for best biryani in Chennai" | Working |
| Weather | Open-Meteo forecast, follow-ups for other days | "What's the weather", "will it rain tomorrow" | Working |
| Facts and questions | Wikidata facts and Wikipedia text, checked for sense before speaking | "Who is the prime minister of India" | Working |
| News headlines | Headlines from public news feeds | "today's news" | Working |
| Currency | Exchange rates | "100 dollars in rupees" | Working |
| Calculator | Spoken arithmetic on the phone | "what is 25 times 4", "18 percent of 2500" | Working |
| Unit conversion | Offline units | "Convert 5 km to miles" | Working |
| Follow-up questions (ConversationMemory) | Short follow-ups reuse the last request | "and the next day?" | Working |
| Help | Short help line | "help" | Working |
| Small talk (SmallTalk) | Who Jarvis is ("created by Arun"), who you are, how are you | "who are you", "how are you" | Working |
| Mic-tap greeting (GreetingFlow) | First tap of the day: greeting by name, the day's kural, then an offer (notifications, news, weather) | (tap the mic) | Working |
| Jokes (JokeFlow) | Joke as a conversation with an explanation if needed | "Tell me a joke" | Working |
| Good night, thanks, stop | Ends the conversation politely; acknowledgements | "good night", "thanks", "stop" | Working |
| Are you there | Quick "loud and clear" | "are you there" | Working |
| Repeat | Repeats the last reply, or once more slowly | "repeat that", "say that again slowly" | Working |
| Reply language | Replies in Tamil or English from now on | "speak in Tamil", "speak in English" | Working |
| Speech speed and pitch | Slower, faster, higher, lower, normal; change or reset the voice | "speak slower", "speak normally", "change your voice" | Working |
| Install Tamil voice | Opens the phone's voice-data screen | "install Tamil voice" | Working |
| Backup | Backs up everything Jarvis keeps into a hashed zip in Downloads | "back up my data" | Working |
| Incoming call announcer (CallAnnouncer) | "Ravi is calling. Shall I answer?": answer, reject, or reject and text (after a yes) | (while the phone rings) | Working |
| Text-back call assistant (CallAssistant) | Unanswered calls get a text offering to take a message; replies kept in the app inbox | (after a missed call) | Working |
| Tamil and Tanglish understanding | Tamil speech translated to English; Tanglish ("amma ku call pannu") mapped to commands | "amma ku call pannu" | Unverified on phone |
| Did you mean / I can't do that | Unclear commands get "Did you mean ...?" or nearby suggestions instead of a nonsense web answer | (any unclear command) | Working |

## Background and support

| Feature | What it does (one line) | Example phrase | Status |
|---|---|---|---|
| Outbound guard (utils/OutboundGuard) | Every network request goes through one door that refuses card, login, phone, email, vault or SMS text; counts hosts only | (automatic) | Working |
| Secret guard (utils/Secrets) | Card and login secrets are never routed, searched, translated, remembered or logged | "my CVV is 123" (refused) | Working |
| Spoken-yes permits (utils/Confirm, ConversationState) | Only a live spoken yes grants send, call, pay, delete or share; replays never count | (automatic) | Working |
| Did you say? (utils/ConfidenceGate) | Asks "Did you say ...?" before a hard-to-undo action it half-heard | (automatic) | Working |
| Lock policy (lockscreen/LockPolicy) | Money, message content, vault and photos never spoken on a locked phone; asks to unlock | (automatic) | Unverified on phone |
| Reply clean-up (ReplyPost, SirGuard) | One pass on every reply: nickname, no "sir", speakable numbers, tone, simple mode | (automatic) | Working |
| Log scrubbing (utils/Redactor, CrashLog) | Logs and crash files stay on the phone, with words scrubbed | (automatic) | Working |
| Durability (durability/) | Checksums, atomic writes, self-heal from the old copy, hash-checked backup restore, data health report | (automatic) | Working |
| Honesty (honesty/) | Old prices said to be old, no alerts on stale data, encyclopedia sanity gate, back-off on failing sources | (automatic) | Working |
| Memory guard (perf/MemoryGuard) | Heavy work asks first on low memory | "low memory, try again in a moment" (reply) | Working |
| Developer API (api/) | One place features get core services (Jarvis, JsonStore, PhoneEvents) | (code only) | Working |
| Lazy feature registry (FeatureRegistry) | Features are built on first use, not at start-up, for a faster cold start | (automatic) | Working |
| Wake word engine (services/WakeWordEngine) | Offline "Hey Jarvis" listening in a foreground service | "Hey Jarvis" | Working |
| Barge-in (utils/BargeInGuard) | "Hey Jarvis" interrupts Jarvis while it speaks | "Hey Jarvis" (while it talks) | Unverified on phone |
| Bluetooth headset route (utils/BluetoothVoiceRoute) | Conversation uses a connected headset or car kit's mic and speaker | (automatic) | Unverified on phone |
| Headset button and beeps (utils/Earcon) | Listening beeps; headset button starts or stops Jarvis | (press the headset button) | Unverified on phone |
| Notification listener (services/NotificationReaderService) | Feeds companion, OTP, digest, missed and delivery features | (needs notification access) | Working |
| Accessibility service (services/AssistantAccessibilityService) | Screen reading for inbox, mail sweep, shopping, chat read, WhatsApp delete | (needs accessibility ON) | Working |
| Boot and reminder receivers (receivers/) | Reschedules reminders, digests and daily alarms after a restart | (automatic) | Unverified on phone |
| Flight recorder (flight) | One hashed record per utterance; crashes carry the last 20 events | (see Developer) | Working |

## Counts

| Area | Features |
|---|---|
| Messages and companion | 17 |
| Calls | 13 |
| Money | 10 |
| Bills | 6 |
| Shopping and orders | 6 |
| Markets and world | 9 |
| Media | 6 |
| Day and time | 24 |
| Friend and persona | 8 |
| Phone and device | 13 |
| Safety and privacy | 13 |
| UI and look | 13 |
| Developer | 7 |
| Learning and language | 7 |
| Health, notes, lists and memory | 12 |
| Other (on-device AI) | 1 |
| Built-in commands | 39 |
| Background and support | 20 |
| **Total** | **224** |

All 123 registered feature classes appear above (some split into several rows); rows marked with a package path instead of a class come from the docs or from built-in code.

## Registry and docs mismatches

1. **No registered feature is missing from the docs.** All 123 `FeatureRegistry` entries map to an area file. Weakest links: `EmailFeature` (lives in `assist/`, named only in the messages "Code" list, no Say row), `NicknameFeature` (only as "profile, nicknames"), `DeviceEarlyFeature`/`DeviceFeature` (docs say `device_status`/`device`).
2. **In the docs but not a registered feature** (support code by design): askpop, guard/SafetyRouter (pre-router band), find-my-phone (SMS receiver), listenviz, particles, help (At a glance, What I can do), WhatsApp delete and dues report (inside `CompanionFeature`). `media.md` lists `MediaFeature` (radio) as if it were a feature, but it is the abstract base of `MediaControlFeature` and `MediaPlayFeature` and is not registered.
3. **askpop phrases:** `messages-and-companion.md` says askpop's "switch phrases are in calls.md", but the calls.md phrases ("turn off unknown caller questions") belong to `CallFollowFeature`.
4. **Delivery heads-up default disagrees:** `shopping-and-orders.md` and one CHANGELOG line say the 8 AM heads-up is default OFF; another CHANGELOG line and the code (`DeliveryStore`: `getBoolean("on", true)`, "owner 2026-12-01: heads-up on by default") say ON. This list follows the code.
5. **(Resolved 2026-12-02, P5: rows added to FeatureExamples and the Say tables; "reset/change your voice" are built-in, "emergency numbers" is the safety guard's.) Phrases in registry comments but missing from the docs' Say tables:** sheets app usage ("show my app usage hours", "how many hours did I use Instagram this week"); payguard "that app is a payment app"; dayplan price notes, trip fuel and tip ("note the price of rice 62 rupees a kilo", "how much petrol for 120 km", "tip on 850"); datareview misses ("what did you not understand", "teach this", "add this to the test list", "wipe the test list", "can you read Tamil"); easy how-tos ("how do I send money", "ration card", "emergency numbers"); voicetone "reset your voice" and "change your voice"; fundamentals ("compare TCS and Infosys", "market cap of ITC"); trader ("position size", "SIP of 5000 at 12 percent for 10 years", "any IPO open", "log trade"); ledger extras ("balance in HDFC", "show my last 5 transactions").
6. **The old guide is archived** (`docs/archive/JARVIS_GUIDE-batch11.md`, current to batch 11, 14 November 2026; `docs/JARVIS_GUIDE.md` is now a one-page owner guide plus the generated status table). It has no batch 12-14 features (companion, dialer, call answering, markets, world, HUD, perms...), and its status table is the only source for the "human test pending" items marked unverified here (spoken Tamil, barge-in, headset, price alerts in market hours, lock-screen answers). It also lists "reading printed or handwritten Tamil" as not available yet; that is left out of this list.
7. **Not in any capability doc** (found in code only): the conversation chat on the home screen (`assist/ConversationLog`), and the built-in commands' own features (incoming-call announcer, text-back call assistant, calendar flow, notes, backup, speech speed and pitch). The docs mention them only as "the built-in command".
