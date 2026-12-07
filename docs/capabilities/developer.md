# Developer

For a software developer's day. Say **"I'm a developer"** once (persona) to make these answers the normal ones.

## What it does
- **Work log:** "log work: fixed the login bug", "log 2 hours on the payment module", "what did I do yesterday", "weekly summary".
- **Stand-up and plate:** "give me my stand-up", "what's on my plate", "my tasks", "what are my tasks".
- **Tasks:** add a task with priority and due date ("add task: review Ravi's PR, high priority, by Friday"), and list them.
- **Pomodoro on a task:** "pomodoro on the login bug"; "end my work day" (ends the work day).
- **Dev lookups:** git command for a situation, HTTP status meaning, number base conversion, cron explanation,
  Stack Overflow search, "is GitHub down", latest library version.
- **On-call:** "I'm on call this week", deploy reminders.
- **Flight recorder (flight):** a local log of what went wrong: "what went wrong today", "that was wrong", "that was annoying",
  "log: it didn't hear me at market open", "weekly usage report", "wipe all logs", "turn on debug text" (for 24 hours).

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| devkit | "log work: fixed the login bug", "give me my stand-up", "what's on my plate", "is GitHub down", "end my work day", "255 to hex", "my tasks", "what are my tasks" |
| flight | "what went wrong today", "that was wrong", "weekly usage report", "wipe all logs" |

Developer phrases need a developer word in every phrase, so "my to do list" phrases pass to lists.

## Code (packages)
`features/devkit/` (23 files: work log, tasks, stand-up, lookups, on-call, pomodoro hooks), `features/flight/` (7 files).

## Settings and permissions
- Calendar read for on-call and day views (READ_CALENDAR, unverified for every devkit path).
- Lookups are plain public requests (no key). Stack Overflow and GitHub status are public pages.
- Logs are stored on the phone and wiped by "wipe all logs".

## Known limits
- Lookups depend on public pages being up; answers say when they could not reach the source.
- What the flight recorder keeps exactly is unverified; read the flight package before relying on it.
- Debug text turns off after 24 hours on its own.
