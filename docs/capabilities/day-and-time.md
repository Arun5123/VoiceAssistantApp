# Day and time

## What it does
- **Alarms:** reads your alarms ("what alarms do I have"). Setting and cancelling alarms is the built-in command.
- **Reminders:** lists, clears and cancels one-time and recurring reminders; recurring ones run daily, weekly or hourly.
- **Day plan (dayplan):** "plan the rest of my day", "recap my day", "anything I forgot"; also quick maths (percent off, GST, tip).
- **Briefing:** "brief me" reads greeting, weather, today's events, reminders and birthdays, then offers headlines.
- **Morning check-in and digest:** talking morning by voice; a daily digest at a time you pick (unread by person, missed calls, meetings, bills, weather, a kural).
- **Meeting prep and missed:** ten minutes before a meeting, what it is and who is in it; "what did I miss" summarises.
- **Time tools:** world clock, date maths, stopwatch, focus (pomodoro) sessions; hourly time announcements.
- **Places:** "where am I", navigation, "when should I leave", reminders when you reach or leave a place.
- **Shortcuts:** teach a phrase that runs several steps ("when I say good night, turn on DND and set an alarm for 6").
- **Focus filter:** hides non-important notifications for a set time.
- **Follow-ups:** notices promises in incoming messages and asks at the deadline.
- **Birthdays and wishes:** who has a birthday; drafts a wish, sent only after a yes.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| alarms | "what alarms do I have", "when is my next alarm", "list my alarms" |
| reminders | "my reminders", "show my reminders", "clear my reminders" |
| recurring | "remind me to take my BP tablet every day", "remind me every hour to stretch", "remind me every monday to pay rent" |
| hourly | "tell me the time every hour", "stop hourly announcements" |
| dayplan | "plan the rest of my day", "plan tomorrow", "recap my day", "anything I forgot", "add 18 percent GST to 5000", "30 percent off 1200", "note the price of rice 62 rupees a kilo", "how much petrol for 120 km", "tip on 850" |
| briefing | "brief me", "morning brief", "daily briefing", "what's my day like" |
| rain | "rain alerts on", "turn off rain alerts", "are rain alerts on" |
| morning | "stop the morning check in", "resume morning check ins", "no more morning greetings" |
| digest | "digest now", "give me a daily digest at 8 am", "stop the digest" |
| meetingprep | "prep me for my next meeting", "meeting prep now", "turn off meeting prep" |
| missed | "what did I miss", "catch me up", "fill me in" |
| worldclock | "what time is it in London", "time in sydney", "what is 9 am in tokyo" |
| datemath | "when is diwali", "what day is tomorrow", "what date is next friday" |
| stopwatch | "start a stopwatch", "pause the stopwatch", "resume stopwatch" |
| focus (pomodoro) | "start pomodoro", "stop focus mode", "end the pomodoro" |
| focusfilter | "focus mode for 2 hours", "only important notifications", "is focus mode on" |
| followups | "what am I waiting for", "remind me if Ravi doesn't send the document by Friday", "what did i promise" |
| geo | "remind me to buy milk when I reach home", "this is my gym", "place reminders" |
| places | "where am I", "take me home", "navigate to Chennai airport", "atm near me" |
| leave | "when should I leave", "when should I leave for the office" |
| wishes | "whose birthday is today", "send Ravi a birthday wish", "upcoming birthdays" |
| shortcuts | "what shortcuts do I have", "list my shortcuts", "delete all my shortcuts" |

## Code (packages)
`features/dayplan/`, `features/briefing/` (Briefing, Birthday, RainAlert), `features/morning/`, `features/digest/`,
`features/meetingprep/`, `features/missed/`, `features/timetools/` (WorldClock, DateMath, Stopwatch, Focus),
`features/routines/` (ReminderList, RecurringReminder, HourlyTime), `features/alarms/`, `features/geo/`,
`features/places/` (Places, LeaveAlerts), `features/shortcuts/`, `features/focusfilter/`, `features/followups/`,
`features/wishes/`.

## Settings and permissions
- Exact alarms (SCHEDULE_EXACT_ALARM) for reminders and digests; notifications (POST_NOTIFICATIONS).
- Calendar read (READ_CALENDAR) for briefing, day plan, meeting prep and morning check-in.
- Location (ACCESS_FINE_LOCATION; background location for place reminders). Place reminders need background location.
- Contacts (READ_CONTACTS) for birthdays and wishes. Notification access for missed and digest content.
- Digest and daily alarms are rescheduled on boot; if the phone restarts, check the schedule is still set (unverified).

## Known limits
- Place reminders depend on location and battery settings; timing is approximate.
- Alarms: Android lets apps read only the next alarm, so Jarvis says that.
- Digest messages and bill lines are not spoken on a locked phone (LockPolicy); briefing lock behaviour is unverified.
- Morning check-in only runs on the first unlock of the day.
- The stopwatch saves its start time, so it keeps counting after a restart (source comment). Focus restart behaviour: unverified.
