# Jarvis — Tamil & English personal assistant for Android

A hands-free personal assistant that needs **no API key and no paid service**. It listens for a wake
word, carries out phone tasks, reads and replies to your messages, answers questions from free web
sources, and texts back callers you miss.

## What it does

| Area | Say… |
|---|---|
| Questions | "Who is the chief minister of Tamil Nadu?", "How old is he?", "What is photosynthesis?", "Who won the last IPL?" |
| Weather & news | "What's the weather", "Will it rain tomorrow in Madurai", "Today's news", "Cricket news" |
| Maths, units, money | "18 percent of 2500", "5 km in miles", "Dollar rate", "50 euros in rupees" |
| Notifications | "Read my notifications", "Any WhatsApp messages?" → *next / reply / repeat / open / stop*. New messages are offered as they arrive. |
| Messaging | "Send a WhatsApp message to Ravi saying I'll be late" → which app → English or Tamil → grammar fixed and read back (*polite / casual / change*) → chat opens → "Shall I press send?" |
| Replies | While reading a message: "reply" → three suggested replies or dictate your own → confirm → sent from the notification |
| Email | "Read my emails from today / yesterday / this week / this month" → Gmail or Outlook → subjects five at a time → "open number 2" reads it in full |
| Calendar | "Add meeting with Ravi tomorrow at 3 pm", "What's on my calendar today?" |
| Calls & SMS | "Call Ravi", "ரவியை அழை", "Call 98765 43210" |
| Alarms, timers, reminders, notes | "Wake me at 6:30 am", "Timer for 10 minutes", "Remind me to pay the bill at 7 pm", "Note down buy milk", "Read my notes" |
| Apps & device | "Open YouTube", "Torch on", "Volume up", "Battery", "What time is it" |
| Language & voice | "Speak in Tamil", "Speak in English", "Speak slower / faster", "Higher / lower voice", "Change your voice", "Normal voice" |
| Chat | "Who are you", "How are you", "Tell me a joke", "Good night" |
| Lists | add milk and eggs to my shopping list / put bread on the grocery list / what's on my shopping list / read my to-do list / remove eggs from the shopping list / mark buy milk as done / I bought milk / clear my shopping list (confirms) / create a list called packing / what lists do I have |
| Personal memory | remember that my car is parked on level 2 slot 14 / remember my locker number is 4521 / remember where I parked / where did I park / what is my locker number / what do you remember (about my car) / forget my locker number (confirms) / forget everything (confirms) |
| Contact nicknames | my wife is Priya / Amma is Lakshmi Kumar / call Lakshmi Kumar as Amma (confirms) / who is my wife / forget the nickname Amma (confirms) / what nicknames do you know |
| Conversation recall | what did I ask you earlier / what was my last question / what did you say before |
| Expenses & income | "I spent 250 rupees on lunch", "add expense 1200 for petrol", "spent two thousand on shopping", "got 5000 salary", "received 2000 from Ravi", "I paid the electricity bill" (asks how much) |
| Spending queries | "how much did I spend today / yesterday / this week / last month / in October", "how much did I spend on food this month", "show my expenses", "what's my biggest expense this month", "where did I spend the most", "my balance this month", "how much did I earn this month" |
| Budget & cleanup | "set my monthly budget to 20000" (warns once at 80% and at 100%), "how much budget is left", "remove my budget", "delete the last expense", "clear all my expenses" (all confirmed) |
| Recurring reminders | "Remind me to take my BP tablet every day at 8 am", "Every Monday at 9 am remind me to submit the report", "Remind me every month on the 5th to pay rent", "Remind me every 3 hours to stand up" (8 AM-10 PM) - notification with Snooze 10 min, spoken aloud |
| Manage reminders | "What are my reminders", "Cancel the BP tablet reminder", "Stop reminding me to stand up", "Delete all reminders" (always confirms) |
| Hourly time | "Announce the time every hour" (7 AM-10 PM, while listening), "Stop hourly announcements" |
| Daily briefing | brief me, good morning briefing, daily briefing, what's my day like, my day |
| Birthdays & anniversaries (contacts) | whose birthday is today, any birthdays this week, upcoming birthdays, when is Ravi's birthday, send Ravi a birthday wish |
| Rain alerts | turn on rain alerts, turn off rain alerts, are rain alerts on |
| World clock | what time is it in London / Dubai / New York, time in California, London time, time difference between India and USA, how many hours ahead is Japan, what time zone is Dubai in, 9 pm India time in London |
| Date maths | what day is 15 August 2027, what's the date 45 days from today, what was the date 100 days ago, how many days between 1 January and 26 January, how many days since 1 January, how old will I be in 2030 if I was born in 1995 |
| Countdowns | how many days until Christmas / New Year / Pongal / Diwali / Independence Day / Republic Day / Tamil New Year, when is Vinayagar Chathurthi, how many years since independence |
| Stopwatch | start a stopwatch, how long has it been, pause / resume / reset / stop the stopwatch |
| Focus sessions | start a focus session, start pomodoro, start a 50 minute focus session, how much time is left in my focus session, stop focus mode |
| Translation (on device) | "translate good morning to Hindi", "how do you say thank you in Telugu", "what is how are you in French", "say I love you in Kannada", "what's the Hindi word for water". Uses ML Kit offline with about 58 languages (not Malayalam, Punjabi or Odia). Each language pack downloads once (about 30 MB). |
| Dictionary | "meaning of serendipity", "define ubiquitous", "what does procrastinate mean", "synonyms for happy", "opposite of brave", "spell necessary", "how do you pronounce Worcestershire". Uses the free dictionaryapi.dev and Datamuse services. |
| Word of the day | "word of the day", "teach me a new word". 69 curated words, each with a meaning, an example and a Tamil meaning. |
| QR & barcodes | "scan a QR code", "scan this barcode", "open the QR scanner", "scan and pay", "scan the Wi-Fi QR code" (links: Open; UPI: Pay with UPI app, never pays by itself; Wi-Fi: name + password + Copy password; vCard/MECARD: Save contact; product barcodes: Search the web) |
| Read text aloud | "read this text", "read the text in front of me", "read this sign board", "what does this sign say", "read what is written here", "read this document / page / letter" (tap Read to freeze the frame; on-device ML Kit, Latin script only) |
| Translate signs | "translate this sign", "translate this board", "translate the menu", "read this board in Tamil" (English text read aloud in Tamil, on device) |
| Emergency SOS | "emergency", "send SOS", "SOS", "I need help urgently", "call for help" (10-second countdown, "cancel" / "send now"; then "Shall I call Amma?") |
| Torch SOS | "flash SOS with the torch", "torch SOS", "stop flashing" |
| Find my phone (SMS) | SMS from any phone: "&lt;code&gt; locate" (replies with a map link + battery), "&lt;code&gt; ring" (rings at full alarm volume for 60 s even on silent and blinks the torch) |
| Panchangam | when is rahu kalam today / rahu kalam tomorrow / yamagandam today / kuligai time / is it rahu kalam now / good time today (Abhijit) / inauspicious time today |
| Sunrise & sunset | what time is sunrise / what time is sunset / sunset in Madurai tomorrow (offline NOAA algorithm; location, else home city, else Chennai) |
| Tamil calendar | what is the Tamil date today / which Tamil month is this / Tamil date tomorrow (approximate solar calendar) |
| Thirukkural | Thirukkural 100 / kural number 391 / kural of the day / a kural about friendship, love, education, patience / next kural |
| Tamil proverbs | tell me a Tamil proverb / pazhamozhi |
| TN public holidays (2026-2027) | is today a holiday / next holiday / when is Pongal holiday / holidays in January / how many holidays this year |
| Location & navigation | where am I, which area is this, navigate to &lt;place&gt;, directions to &lt;place&gt;, take me home, set my home to &lt;area&gt;, navigate there |
| Distance & travel time | how far is &lt;place&gt;, distance from &lt;A&gt; to &lt;B&gt;, how long to drive to &lt;place&gt; (Open-Meteo / Nominatim geocoding + OSRM routing, keyless) |
| Nearby places | nearest hospital / ATM / petrol bunk / pharmacy / police station / restaurant / temple / bus stand / railway station / hotel / bus stop / metro / post office / supermarket / mechanic (Overpass, 5 km) |
| Share location | share my location with &lt;contact&gt;, send &lt;contact&gt; my location on WhatsApp, message &lt;contact&gt; my location |
| Ringer & Do Not Disturb | silent mode, put my phone on silent, vibrate mode, normal / ring mode, is my phone on silent, turn on/off do not disturb (needs Do Not Disturb access) |
| Brightness | brightness 50 percent, increase / decrease brightness, maximum brightness, turn on auto brightness (needs Modify system settings) |
| System actions | take a screenshot, lock my phone, go home, go back, show recent apps, open notifications, open quick settings, power menu (needs the Jarvis accessibility service) |
| Phone status | how much storage is left, how much RAM, phone info, which android version, battery health, battery temperature, am I connected to the internet, network status, which wifi am I on, what's my IP (public IP via keyless api.ipify.org) |
| Battery alerts | announces 'fully charged' at 100% while charging and 'battery is low' once per discharge at 15%; turn on/off battery alerts, are battery alerts on |
| Music controls | pause the music, play music / resume music, next song, skip this song, previous song, stop the music |
| Now playing | what song is this, what's playing, who sings this song (needs notification access) |
| Play songs | play Anirudh songs on Spotify, play Ilaiyaraaja on YouTube, play Vijay songs, play A R Rahman on YouTube Music, open Spotify and play Kaavaalaa |
| Internet radio | play Tamil FM, play radio Mirchi, play Hello FM, play Suryan FM, play BBC World Service, play Tamil news radio, turn on the radio, next station, previous station, pause / resume / stop the radio |
| Call log | who called me today / any missed calls / read my call log / call back the last missed call (confirms) / when did I last talk to Ravi / how many times did Amma call today. Needs the Call logs permission. |
| OTP reader | what's my OTP / read the OTP / repeat the OTP. Reads the newest code in your notifications digit by digit and never sends it anywhere. Needs notification access. |
| Contact info | what's Ravi's number (then offers to call) / save a new contact Ravi 98765 43210 (confirms; saves directly with the Contacts write permission, else opens the filled-in new-contact screen) |
| Driving / busy mode | I'm driving / driving mode on / I'm in a meeting until 4 pm / busy mode for 2 hours / driving mode off / I'm back / is driving mode on / who messaged me while I was driving. While it is on, chat messages get one auto-reply per person per hour (never groups or e-mail), e.g. 'Sorry, I'm driving right now. I'll reply soon. - Jarvis'. When it ends, Jarvis tells you who messaged. Busy mode ends on its own (1 hour by default) and driving mode after 3 hours. |
| Steps | how many steps today, how many steps did I walk yesterday, my step count |
| Water | I drank a glass of water, log 2 glasses of water, how much water did I drink today, remind me to drink water every 2 hours, stop water reminders |
| BMI | calculate my BMI I'm 70 kg and 175 cm, my BMI 5 feet 9 inches 68 kg |
| Breathing / stress | guide me through breathing, breathing exercise, help me relax, I'm stressed |
| Eye breaks | remind me to rest my eyes, stop eye break reminders |
| Screen time | how long did I use my phone today, how much time on Instagram today, screen time yesterday |
| Bedtime | remind me to sleep at 11 pm, what's my bedtime, stop the bedtime reminder |
| Quiz | let's play a quiz, quiz me on science / India / Tamil Nadu, Tamil quiz, skip, repeat, stop the quiz |
| Games | tell me a riddle, hint, give up, guess the number, rock paper scissors, play a game |
| Chance | flip a coin, roll a dice, roll two dice, random number between 1 and 50, pick one: tea or coffee |
| Stories, facts & quotes | tell me a story, tell me a Tamil story, a bedtime story, tell me a fun fact, quote of the day |
| Encouragement | motivate me, I'm feeling sad / bored / tired / stressed / lonely |
| Voice recorder | "record a voice note", "start recording", "stop recording", "play my last voice note", "list my voice notes", "delete the last voice note" (recordings stay on the phone, in app storage) |
| Long dictation | "take a long note", "start dictation" ... "done" / "that's all" (saved to notes; "cancel dictation" discards) |
| Follow-up knowledge | tell me more, more about that, read more, go on, tell me more about &lt;topic&gt;, read the full article |
| On this day | what happened on this day, this day in history, today in history, what happened on &lt;date&gt; in history |
| Air quality | how's the air quality, AQI in &lt;city&gt;, air pollution in &lt;city&gt;, is the air clean today, &lt;city&gt; air quality |

**How languages work.** Recognition defaults to Indian English, with Tamil allowed. Anything spoken in
Tamil is translated to English on the phone, and all searching happens in English. Jarvis replies in
English unless you say "speak in Tamil". Weather, facts and currency are then phrased in Tamil
directly, and free text such as Wikipedia sentences and headlines is translated.

**Greetings.** Tapping the mic gives a good morning/afternoon/evening with a Thirukkural or proverb
(once per part of the day), then an offer: your unread notifications, or today's news, weather or
calendar. Unlocking the phone with unread messages does the same, at most every 15 minutes. At 7 AM and
11 PM it greets you aloud, or by notification if the mic is off. If the app hasn't been opened for a day,
Jarvis leaves a friendly check-in message in the Inbox.

**Call assistant (optional).** If you don't answer a call within your set time (default 25 s), Jarvis
declines it and texts the caller: *"Hi, I'm Arun's personal assistant. Arun can't take your call right
now. Please reply with your message and I'll pass it on."* Their SMS or WhatsApp reply is saved in the
**Inbox** with the contact's name, and you get a notification. Each reply has **English / தமிழ் /
Original** buttons and a **Call back** button.

## Where answers come from (all free, no keys)

| Question type | Source |
|---|---|
| Maths, unit conversion | Calculated on the phone |
| Exchange rates | open.er-api.com |
| Weather | Open-Meteo (your location, your home city setting, or the city you name) |
| News | Google News RSS |
| Facts (leaders, capitals, population, CEO, founder, age, birthday, height, author, inventor…) | Wikidata |
| Everything else | Wikipedia (best-matching sentence); offers a Google search if nothing fits |
| Translation, smart replies | Google ML Kit, on the phone (the Tamil pack, about 30 MB, downloads once) |

## Setup

1. Build and install:
   ```sh
   ./gradlew installDebug         # phone connected with USB debugging on
   ./gradlew testDebugUnitTest    # unit tests
   ```
   Requires JDK 17 (Android Studio's bundled JBR works) and Android SDK 35. Needs Android 8.0 or newer.
2. Open **Jarvis** and allow microphone, contacts, phone, location (for local weather), calendar and
   notifications.
3. In **Settings**:
   - **Your name**: used in the call assistant's text and the home screen greeting.
   - **Allow notification reading**: lets Jarvis read and reply to WhatsApp, Instagram, Telegram,
     Teams and other notifications.
   - **Allow auto-send & email reading**: open *Installed apps → Jarvis* and switch it on. This lets
     Jarvis press Send after you say yes, and read the Gmail or Outlook inbox. It is limited to chat
     and mail apps.
   - **Call assistant**: switch it on and set the seconds. It asks for phone, call log and SMS
     permissions.
   - Reply language, voice pitch and speed (with **Test voice**), wake words, home city.
   - **More features**: *Emergency SOS & find my phone* (emergency contacts, SMS code), *Allow feature
     permissions* (camera, precise location, call log, SMS, physical activity…), and switches for Do Not
     Disturb control, brightness (modify system settings), screen time (usage access) and on-time
     reminders (alarms & reminders). Each button shows whether it is already on.
4. Allow **Display over other apps** for the floating mic bubble. Android also requires this before an
   app can open other apps from the background.

## Architecture

```
activities/  MainActivity (greeting, one-tap chips, chat history, inbox card), SettingsActivity,
             InboxActivity (handled calls, replies, translations), PermissionActivity
services/    VoiceAssistantService        microphone foreground service and conversation state machine
             NotificationReaderService    notification listener: reads, replies through notifications
             AssistantAccessibilityService  presses Send after confirmation; reads the mail inbox
             FloatingWidgetService        overlay mic bubble
receivers/   Boot, Reminder, DailyGreeting (7 AM, 11 PM, 24 h check-in), CallState, SmsReply
utils/       SpeechProcessor (routing, TTS, translate-first), Conversation (interface used by flows),
             contacts, time parsing, apps, device controls, notes, reminders, settings
answers/     AnswerEngine and its free sources; FactQuery, SentenceRanker, Calculator, UnitConverter
assist/      MessageFlow, NotificationFlow, EmailFlow, CalendarFlow, GreetingFlow, CallAssistant,
             InboxStore, ConversationLog, LanguageTools (ML Kit), TextPolisher, ReplySuggester,
             DateParser, EmailDates, MessagingApps, Proverbsfeatures/    Pluggable voice skills, one package each (lists, money, routines, briefing, timetools,
             language, vision, safety, tamil, places, device, media, comms, health, games, recorder,
             knowledge). FeatureRegistry lists them in priority order: "early" features run before
             the built-in commands, the rest after them. FeatureHooks runs their boot, app-start and
             service start/stop hooks, each guarded so one feature can't break startup.
```

Debug builds also include `DebugCommandReceiver`, which runs a typed command as if it were spoken.
It's handy for testing without talking:

```sh
adb shell am broadcast -a com.example.voiceassistant.DEBUG_COMMAND \
  -n com.example.voiceassistant/.DebugCommandReceiver --es text "weather in chennai"
```

## Permissions used by the new features

All are asked for only when needed. Settings → **More features** has one **Allow feature permissions**
button and a button for each special-access screen, showing whether it is on.

| Permission | Used for |
|---|---|
| Camera | Scanning QR codes and barcodes, reading printed text aloud (vision) |
| Precise location (`ACCESS_FINE_LOCATION`) | "Where am I", nearby places, distances, SOS location, Wi-Fi name |
| Background location (optional) | Replying to a "&lt;code&gt; locate" find-my-phone SMS while Jarvis is in the background |
| Call log, Call phone | "Who called me today", "call back the last missed call", SOS call |
| Write contacts (optional) | "Save a new contact Ravi 98765 43210" (otherwise the new-contact screen opens) |
| Send / receive SMS | Emergency SOS text, find-my-phone SMS commands |
| Physical activity | Step count |
| Wake lock | Radio keeps playing with the screen off; find-my-phone ringing |
| Wi-Fi state | "Which Wi-Fi am I on" |
| Do Not Disturb access (special) | Silent / vibrate mode and Do Not Disturb |
| Modify system settings (special) | Screen brightness |
| Usage access (special) | Screen time per app |
| Alarms & reminders (special, optional) | Recurring reminders, focus sessions, eye-break and bedtime reminders on the minute |

The app also allows plain-http traffic (`usesCleartextTraffic`) because many Tamil FM radio streams
are http only; every web lookup uses https.

## Known limitations

- **Phone calls:** Android doesn't let regular apps hear, record or speak into a phone call (only the
  phone maker's dialer can), so the call assistant works by SMS. Declining relies on Android's
  `endCall`, which some phone makers block; then the caller is texted when the call ends unanswered.
  The delay timer only runs while Jarvis is running. If the app was closed, the text goes out once the
  call stops ringing.
- **Grammar:** fixes and rephrasing are rule-based on the phone (capitals, punctuation, "i" → "I",
  shorthand, repeated words, polite and casual versions). Rewriting freely would need an AI language
  model, which this phone can't run offline.
- **Smart Reply:** suggestions are English only from ML Kit; Tamil uses built-in reply templates.
- **Email:** read from the Gmail or Outlook screen through accessibility, so the phone must be unlocked
  and it can break if those apps change their layout. Gmail is matched precisely; Outlook is
  best-effort.
- **Telegram and Teams:** these open the share screen to pick the chat (Teams opens the person's chat
  directly when their email is in your contacts), so Send can't be pressed automatically there.
- **Wake word:** uses Android's speech recognizer in a loop, which costs more battery than a dedicated
  hotword engine. Android 14+ can't start the microphone at boot, so you get a tap-to-start notification.
- **Answers:** the free sources handle facts, definitions, weather and news well. Open-ended or opinion
  questions may get the "search Google?" offer.
- **Play Store:** SMS sending, call-log access and the accessibility auto-send are restricted by Google
  Play policy. This build is meant for personal installation.

### Feature limitations

- **Lists, memory & nicknames:** Items and facts are stored in English (the translated command); with 'speak in Tamil' on, replies containing them are translated on device by ML Kit, which can be imperfect. Items are split on 'and', commas, 'plus' and '&', so 'salt and pepper' becomes two items. 'what is my X' / 'where is my X' are only taken when a remembered fact clearly matches X (otherwise they fall through to other commands); this needs the app-start warm-up hook, before which only explicit phrasings work. Fact retrieval is keyword overlap with crude stemming, not semantic. 'my wife is &lt;name&gt;' requires the name to look like a name (statements like 'my wife is at home' are ignored). Synonym nicknames (amma/mom/mother, appa/dad/father, ...) are saved alongside the spoken one only if not already used. 'Done' items are removed rather than kept as ticked. 'I bought X' (no list named) is only taken when X is on one of the lists (checked against the cache filled by the warm-up hook); otherwise it falls through. 'what is my X' / 'do you know my X' need the question to name most of a stored fact's subject.
- **Expenses:** Only rupees are tracked. Amounts in other currencies (dollars, euros) are not recorded, so currency-conversion questions fall through to the converter. The tracker only knows what the user tells it; it does not read SMS, bank or UPI data. 'Balance' means recorded income minus recorded spending, and phrases like 'bank balance', 'account balance' and UPI phrases are deliberately not matched. When translation is unavailable, untranslated Tamil works only for simple phrases with digits plus செலவு / சம்பளம் / ரூபாய் and a few Tamil category words. New entries can be dated today, yesterday or the day before yesterday. Only the latest 3000 entries are kept, in SharedPreferences 'feature_money'.
- **Repeating reminders:** Interval reminders run only between 8 AM (or the spoken start time) and 10 PM, and only from every 15 minutes to every 12 hours. Yearly and 'every other day' repeats are not supported. When a clock time has no AM/PM, the feature guesses (1-6 means PM, 7-11 means AM) and reads the time back for confirmation. Rings missed while the phone was off are skipped; the next one is booked on boot. Hourly announcements are spoken only while the assistant service is running and not during a call. The Tamil wording of recurring reminders comes from on-device ML Kit translation. When listing in Tamil, one-time reminders are translated on the phone in a single pass. 'Drink water' reminders are deliberately not claimed. If the Tamil language pack cannot be loaded within 8 seconds, confirmations and lists use the English task text.
- **Daily briefing & birthdays:** Rain check runs once at about 07:00 (inexact, works with Doze) and only looks at the remaining hours of today; if the phone is off at 7, that day's check is skipped. The briefing waits at most 12 s for the weather, then speaks without it. Reminders come only from the built-in 'Reminders' prefs (one-time reminders). Contact birthday dates in text formats (e.g. 'May 14') are ignored; numeric d/m/y is read day-first. Event titles and contact names are spoken as stored, even in Tamil replies.
- **World clock, dates & focus:** Countries with several time zones use one default and say which one: USA and Canada use Eastern, Australia uses Sydney, Russia uses Moscow, Brazil uses Brasilia. Converting a time ('9 pm India time in London') only works for places in the offline table. Dates for lunar festivals (Diwali, Pongal, Vinayagar Chathurthi, Holi, Vijayadashami, Ramzan, Bakrid...) are built in for 2025-2031. They come from the public Google 'Holidays in India' calendar and were cross-checked with Wikipedia. For later years Jarvis downloads that public iCal feed once per run; if the date is still missing it says it doesn't know. Islamic dates from 2027 on are flagged as depending on the moon sighting. No verified source was found for Karthigai Deepam, so Jarvis always says it doesn't know that date. Tamil New Year is treated as 14 April every year. When only a birth year is given, age is answered as 'N or N-1 depending on your birthday'. Focus announcements are spoken only while the assistant service is running; the notification always appears if notifications are allowed. Without the exact-alarm permission the announcements may arrive a few minutes late. The stopwatch follows the phone's clock, so changing the clock changes its reading. 'Turn on focus mode' starts Jarvis's own pomodoro session, not Samsung's system Focus/Modes setting.
- **Translation & dictionary:** The ML Kit offline translator has no Malayalam, Punjabi, Odia, Assamese, Nepali or Sinhala, and Jarvis says so. The source language is always English: the router first translates Tamil speech to English, so Tamil to Hindi goes through English. Each new target language needs a one-time download of about 30 MB. Jarvis picks the voice from the script of the translation (Hindi, Telugu, Kannada, Arabic, Russian, Japanese and so on); if the phone has no voice for that language, it is read with the English voice. Latin-script languages such as French are read with the English voice. Dictionary, synonym and pronunciation lookups need the internet; only the looked-up word is sent. Pronunciation is a simple respelling from the CMU dictionary, not IPA; for an unknown word the TTS just says the word. Spelling follows how the speech recognizer wrote the word.
- **Camera (QR codes, reading text):** Text recognition is ML Kit Latin only, so Tamil script on signs cannot be read (the feature says so). Translation is English to Tamil only and needs the ML Kit Tamil pack, which downloads on first use; until then it reads the English. Codes are scanned from the back camera only, one at a time (Scan again to continue). UPI codes are only handed to the user's UPI app through a chooser; Jarvis never pays. For Wi-Fi codes it shows the password and offers Copy password and the Wi-Fi panel, but does not join the network itself (Android requires the user to do that). Speech goes through VoiceAssistantService.announce when Jarvis is running, otherwise through the activity's own TextToSpeech. The bundled ML Kit models add roughly 6-8 MB per ABI to the APK.
- **Emergency SOS & find my phone:** SMS goes out on the default SMS SIM. If the phone is set to ask every time, it uses the first active SIM. Delivery is not confirmed. If SEND_SMS is missing, the SOS opens the Messages app with the text so the user presses send. Location comes from Android's LocationManager (GPS or network). The SOS waits up to about 15 s for a fresh fix and the SMS locate reply about 7 s; after that it uses the last known location. With location off or no permission, the message says the location is unavailable. On Android 10+, the '&lt;code&gt; locate' reply from the background needs location set to 'Allow all the time'. The ring screen depends on 'display over other apps' access, and if the process is killed the ringing stops early. A Do Not Disturb setting that blocks alarms will silence the ring. SMS commands stay off until the user sets a code (6+ characters, no spaces) and turns them on. 'stop flashing' is only handled while the torch SOS is running. When Jarvis runs only as a background voice service, Android may withhold a fresh GPS fix (no background-location access); the SOS then uses the last known location.
- **Tamil calendar, Thirukkural & holidays:** Tamil date is an approximation of the Vakya almanac from computed solar positions and may be a day off near a month change (replies say 'approximately' on those days). Holidays cover only 2026 and 2027 (from Tamil Nadu G.O.(Ms.) 708/2025 and 613/2026); other years get a polite 'I only have 2026-2027'. Rahu kalam etc. use computed sunrise/sunset (no refraction/elevation tweaks beyond the NOAA standard), so they can differ by a minute or two from printed almanacs. Kural meanings are 19th-century public-domain English; in Tamil mode the meaning is translated on device with ML Kit (falls back to English if the model isn't downloaded). Named places need internet for geocoding.
- **Places & navigation:** Location comes from LocationManager (fused provider on Android 12+, else network/GPS) with a 10 s fix timeout; with only coarse permission positions are ~1-3 km off, so nearby distances are flagged as approximate. Public free services (Nominatim 1 req/s, OSRM demo, Overpass) can be slow or rate-limited; lookups time out after 25 s with a friendly message, Overpass is skipped for 10 minutes after a failure and Nominatim is used instead. Driving times exclude traffic. OSM coverage of small shops/temples in Tamil Nadu is uneven, and some names are unnamed in OSM. Navigation requires Google Maps (falls back to the browser). The public Overpass server was measured at ~23 s per query on 2026-10-31; Jarvis gives it 9 s and then uses Nominatim, so nearby results may come from the less complete Nominatim search when Overpass is busy.
- **Phone controls & status:** Brightness and silent/DND need special access the user must grant once (the feature opens the screen). Screenshot/lock/home/back/recents/panels need the Jarvis accessibility service. Wi-Fi name needs precise location permission and location switched on (Android rule). Power off/restart can't be done by an app: only the power menu is opened. Battery alerts only run while the assistant service is running (ACTION_BATTERY_CHANGED can't be a manifest receiver). Public IP uses the keyless api.ipify.org (verified); offline gives the local IP only. Cycle count is only reported on Android 14+ devices that expose it. Screenshot and lock need Android 9+ (the user's phone is Android 16).
- **Music & radio:** 'What song is this' reads what a music app on the phone reports (media session); it cannot recognise a song from the microphone (no free keyless service for that), and live radio stations don't send song names, so for the in-app radio Jarvis only names the station. It needs notification access. Media keys go to whichever app Android considers the active media player; some apps ignore them when they're closed. Play-from-search depends on the app: Spotify and YouTube Music start playing; for plain YouTube Jarvis opens the search results (the user taps a video). Song names spoken in Tamil are translated to English first, so unusual titles may be searched imperfectly. Radio stations come from the volunteer Radio Browser directory: coverage of Indian FM brands is patchy and streams come and go; Jarvis skips up to 4 dead streams before giving up. Many Indian streams (Hello FM, Suryan FM, Radio City) are plain http and are allowed by the app's manifest (usesCleartextTraffic); every web lookup still uses https. While the radio plays, the wake word is suspended (so the assistant doesn't transcribe the radio); to talk, tap the mic or use the radio notification (Pause / Stop / Next station). The radio ducks to 20% while the assistant listens or speaks. The radio runs in the app process without its own foreground service, so it relies on the assistant's service keeping the process alive.
- **Call log, OTP, contacts & driving mode:** OTPs are found only in notifications that are still in the shade (the notification listener drops dismissed ones), and only while notification access is on. There is no READ_SMS inbox scan. Auto-replies work only for chat notifications that have an inline reply action (WhatsApp, Telegram, Messages and so on). Group chats are recognised only by a ':' or ' @ ' in the title, and e-mail apps are never auto-replied. Auto-replies are sent in English. The phone's own silent or DND mode is not changed. Contact lookups use each contact's primary number only. The call-log 'last talk' and count questions look at the newest 600 calls. Busy mode without a time ends after 1 hour, and driving mode after 3 hours (at most 12). Expiry uses an inexact alarm, so it can be a few minutes late. 'I'm back', 'I'm free' and 'I've reached' are claimed only while a mode is on, and before CommsModes.init has run they are not claimed at all. Group chats are also recognised when the message text starts with 'Name: ', so a 1:1 message beginning like that gets no auto-reply. SMS from bank or shop headers (VM-HDFCBK) and short codes, and any message containing an OTP, are never auto-replied or listed in the summary.
- **Health (steps, water, BMI, breathing, screen time):** Steps: TYPE_STEP_COUNTER only counts since the last reboot, so the daily count depends on readings at each query, at assistant start and at a ~00:05 inexact alarm; steps between the last reading and the 00:05 snapshot are given to yesterday, and when the phone was off or not read around midnight the day's count starts at the first reading (the reply says 'counting from &lt;time&gt;'). Very first use starts at 0. 'Yesterday' steps exist only if the sensor was read on both days. Water amounts are 250 ml glasses; a bottle counts as 500 ml, a litre as 4 glasses; the count resets at midnight; there is no 'undo'. Water reminders are anchored to when they were set (every N hours from now), only 8 AM-9 PM, and are skipped when the alarm arrives after 9:15 PM. Eye-break and bedtime alarms are exact only with the 'Alarms & reminders' grant. Reminders are spoken only when the assistant is idle or waiting for the wake word, otherwise just a notification (needs POST_NOTIFICATIONS). BMI: '5.9 feet' is read as 5 ft 9 in (Indian usage); bare numbers need words like 'weigh'/'height'; it is a rough guide, not medical advice. Screen time is computed from usage events since midnight (like Digital Wellbeing, may differ slightly), excludes the launcher, System UI and Jarvis, and app names are matched against app labels (fuzzy). The breathing session closes the conversation after each step so the mic doesn't listen during the silences; if TTS is unavailable the steps are only shown as text. Breathing is not offered when emergency or breathing-difficulty words are present (those go to SOS/web). One-off timed phrasings ('remind me to drink water at 5 pm / in 30 minutes', 'rest my eyes in 10 minutes') are deliberately left to the reminder built-in.
- **Games & fun:** Content is a fixed offline bank (69 English / 36 Tamil quiz questions, 20+ riddles, 12+ stories, 40+ facts, 30+ quotes), so it repeats eventually; recent picks are remembered in SharedPreferences 'Games' to avoid quick repeats. Choice lists without commas use a heuristic ('dosa idli and pongal' -&gt; three items, 'masala dosa and pongal' -&gt; two). Open riddle / number game state is in memory only (lost if the process dies). No jokes (built-in owns 'joke').
- **Voice notes & long dictation:** Recording relies on the assistant's foreground service holding microphone access while the screen is off (no separate recorder service is declared); if Android denies background mic access the recorder reports it couldn't open the microphone. While recording or playing, the wake word is suspended, so stop by going quiet or with the notification's Stop button (the 'stop recording' voice command only works if the assistant is listening, e.g. typed). Silence detection uses a fixed amplitude threshold, so a very noisy room may keep recording until the 5-minute limit. Dictation depends on the follow-up listening window; if it closes mid-dictation, the draft is kept in memory for 30 minutes and offered on the next 'take a long note' (lost if the app process dies). Recordings are not transcribed.
- **Learn more (Wikipedia, history, air quality):** 'Tell me more' relies on AnswerEngine.lastTopic(), which is only set by Wikipedia/Wikidata answers (not weather, news or currency); without one it explains how to ask first. The first chunk skips the lead only when it matches recent English speech in ConversationLog, so after a Tamil answer the opening sentence may be repeated. Disambiguation pages are skipped (search hit used instead). Very large articles whose JSON exceeds Http's 400 KB cap fall back to the introduction only. Air quality is the current hour's modelled value (Open-Meteo/CAMS), not a ground station reading, and there is no forecast. Location uses the last known fix (no fresh GPS request), only if location permission was already granted; otherwise the home city. Reading state is in memory and resets when the process dies.

## Credits

The Thirukkural text and English explanations come from the "thirukkural" dataset by tk120404
(https://github.com/tk120404/thirukkural), Apache License 2.0; see `app/src/main/assets/feature_tamil/`.

## Privacy

Speech recognition, text-to-speech, translation and smart replies run on the phone. Only search
questions go out, in English, to the public sources listed above. Notifications, emails, contacts,
notes, the conversation history and the Inbox stay on the device. The features add a few more free,
keyless lookups: a word for the dictionary (dictionaryapi.dev, Datamuse), a place name or position for
maps, distances and nearby places (Open-Meteo geocoding, Nominatim, OSRM, Overpass), a city for air
quality (Open-Meteo), the radio directory (Radio Browser), api.ipify.org for "what's my IP" and Wikipedia for "tell me more". Lists,
memories, expenses, voice notes, dictated text, OTPs, steps and screen time never leave the phone.

## Excel sheets
Jarvis writes Jarvis-Money.xlsx and Jarvis-App-Usage.xlsx into Downloads/Jarvis/ (visible to any app that can read Downloads; that is by your request) and refreshes them daily once you have saved them once. Money rows come from the money book (bank SMS already read by the ledger) and the expenses you told Jarvis; the Dues sheet comes from the companion dues report. Nothing leaves the phone unless you tap Share. App hours need Usage access; Android keeps only about a week of detail, so Jarvis keeps its own daily totals in a private file.
# VoiceAssistantApp
# VoiceAssistantApp
# VoiceAssistantApp
# VoiceAssistantApp
