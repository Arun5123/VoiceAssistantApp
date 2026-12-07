package com.example.voiceassistant.features.devkit;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.timetools.FocusPlan;
import com.example.voiceassistant.features.timetools.FocusScheduler;
import com.example.voiceassistant.utils.Conversation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * A software developer's day. What the user can say:
 * <ul>
 *   <li>Work log: "log work: fixed the login bug", "log 2 hours on the payment module", "what did I do yesterday",
 *       "give me my stand-up", "weekly summary", "I'm blocked on the API access".</li>
 *   <li>Tasks: "add task: review Ravi's PR, high priority, by Friday", "what's on my plate", "mark the PR review done".</li>
 *   <li>Cheat sheets (offline): "git command to undo the last commit", "what is HTTP 502", "port of Postgres", "big O of quicksort".</li>
 *   <li>Converters: "255 to hex", "epoch 1700000000", "2 GB in MB", "explain cron 0 9 * * 1-5", "base64 encode hello",
 *       "3 pm IST in New York", "sprint 12 of 20 points".</li>
 *   <li>Online (keyless): "search Stack Overflow for ...", "is GitHub down", "latest version of Spring Boot".</li>
 *   <li>Rhythm: "pomodoro on the login bug", "remind me to take breaks every 50 minutes", "end my work day",
 *       "deploy at 4 pm", "I'm on call this week".</li>
 * </ul>
 * Everything is spoken in plain words; exact commands and code also go to a notification, and "copy it" puts them on the clipboard.
 */
public class DevkitFeature implements Feature {
    private static final MainThread MAIN = MainThread.get();
    private static final int NOTIFY_TEXT = 0x7DE7;

    /** The phone side effects of a reply, replaceable in tests. */
    interface Output {
        void notifyText(Context ctx, String title, String text);

        void copy(Context ctx, String text);
    }

    static Output output = new Output() {
        @Override
        public void notifyText(Context ctx, String title, String text) {
            Jarvis.notify(ctx, NOTIFY_TEXT, title, text);
        }

        @Override
        public void copy(Context ctx, String text) {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Jarvis", text));
            } catch (RuntimeException ignored) {
                // clipboard unavailable
            }
        }
    };

    private static Context appContext(Conversation c) {
        Context base = c.context();
        return base == null ? null : base.getApplicationContext();
    }

    @Override
    public String id() {
        return "devkit";
    }

    @Override
    public boolean matches(String command) {
        return DevIntent.parse(command) != null;
    }

    /** Before lists, reminders' leftovers and the web answers; each phrase needs a developer word. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private interface Work {
        void run();
    }

    private static void background(Conversation c, String progress, Work work) {
        c.progress(progress, null);
        DevOnline.WORK.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                MAIN.post(() -> c.reply(DevOnline.offline("the internet").pick(c.tamil())));
            }
        });
    }

    private static void speakLater(Conversation c, String text) {
        MAIN.post(() -> c.reply(text));
    }

    /** Replies with the spoken text; when there is exact text (a command, code, an encoding) it also goes to a notification and "copy it" copies it. */
    private static void respond(Conversation c, Say say, String exact) {
        boolean ta = c.tamil();
        if (exact == null || exact.isEmpty()) {
            c.reply(say.pick(ta));
            return;
        }
        Context ctx = appContext(c);
        output.notifyText(ctx, ta ? "Jarvis: சரியான உரை" : "Jarvis: exact text", exact);
        String hint = c.t(" நகலெடுக்க \"copy it\" என்று சொல்லுங்கள்.", " Say copy it, and I'll copy the exact text.");
        c.ask(say.pick(ta) + hint, reply -> {
            String r = reply == null ? "" : reply.toLowerCase().trim();
            if (r.matches("^(?:yes |ok |okay |please )?(?:copy|copy it|copy that|copy the command|copy the code|copy this|copy text|copy it please)(?: please)?$") || c.isYes(reply)) {
                output.copy(ctx, exact);
                c.reply(c.t("நகலெடுத்துவிட்டேன்.", "Copied."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------------ handle

    @Override
    public void handle(Conversation c, String command) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        DevIntent i = DevIntent.parse(command, today);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = appContext(c);
        boolean ta = c.tamil();
        long now = System.currentTimeMillis();
        switch (i.type) {
            // ---------------------------------------------------------------- work log
            case LOG_WORK: {
                List<WorkLog.Entry> all = DevStore.log(ctx);
                all.add(new WorkLog.Entry(DevStore.nextId(ctx), now, i.minutes, cap(i.text)));
                DevStore.setLog(ctx, all);
                c.reply(WorkLog.logged(i.text, i.minutes).pick(ta));
                return;
            }
            case WORK_DAY: {
                List<WorkLog.Entry> day = WorkLog.forDay(DevStore.log(ctx), i.date, zone);
                c.reply(WorkLog.dayReport(day, DevDates.say(i.date, today)).pick(ta));
                return;
            }
            case STANDUP: {
                LocalDate last = WorkLog.previousWorkday(today);
                List<WorkLog.Entry> y = WorkLog.forDay(DevStore.log(ctx), last, zone);
                List<Tasks.Task> all = DevStore.tasks(ctx);
                int open = Tasks.open(all).size();
                List<String> lines = Tasks.topLines(all, today, 3, ta);
                List<String> blockers = new ArrayList<>();
                for (Tasks.Task t : Tasks.blockers(all)) blockers.add(t.text);
                Say label = DevDates.say(last, today);
                c.reply(WorkLog.standup(y, label, lines, Math.max(0, open - lines.size()), blockers).pick(ta));
                return;
            }
            case WEEK_SUMMARY: {
                LocalDate monday = WorkLog.monday(today).plusWeeks(i.weekOffset);
                List<WorkLog.Entry> es = WorkLog.between(DevStore.log(ctx), monday, monday.plusDays(6), zone);
                Say label = i.weekOffset < 0 ? new Say("last week", "கடந்த வாரம்") : new Say("this week", "இந்த வாரம்");
                c.reply(WorkLog.week(es, monday, today, zone, label).pick(ta));
                return;
            }
            case LOG_DELETE_LAST: {
                List<WorkLog.Entry> all = DevStore.log(ctx);
                if (all.isEmpty()) {
                    c.reply(c.t("பணிப் பதிவில் எதுவும் இல்லை.", "Your work log is empty."));
                    return;
                }
                WorkLog.Entry last = all.get(all.size() - 1);
                c.ask(c.t("கடைசி பதிவை நீக்கட்டுமா: " + last.text + "?", "Delete your last log entry: " + last.text + "?"), reply -> {
                    if (c.isYes(reply)) {
                        List<WorkLog.Entry> now2 = DevStore.log(ctx);
                        if (!now2.isEmpty()) now2.remove(now2.size() - 1);
                        DevStore.setLog(ctx, now2);
                        c.reply(c.t("நீக்கிவிட்டேன்.", "Deleted."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                        return true;
                    }
                    return false;
                });
                return;
            }

            // ---------------------------------------------------------------- blockers
            case BLOCKER_ADD: {
                List<Tasks.Task> all = DevStore.tasks(ctx);
                all.add(new Tasks.Task(DevStore.nextId(ctx), cap(i.text), Tasks.HIGH, 0, today.toEpochDay(), 0, true));
                DevStore.setTasks(ctx, all);
                c.reply(c.t("தடையாகக் குறித்துக்கொண்டேன்: " + i.text + ". அடுத்த stand-up-இல் சொல்கிறேன்.", "Noted as a blocker: " + i.text + ". I'll mention it in your next stand-up."));
                return;
            }
            case BLOCKERS_LIST: {
                List<Tasks.Task> b = Tasks.blockers(DevStore.tasks(ctx));
                if (b.isEmpty()) {
                    c.reply(c.t("தடைகள் எதுவும் இல்லை.", "You have no blockers noted."));
                    return;
                }
                List<String> names = new ArrayList<>();
                for (Tasks.Task t : b) names.add(t.text);
                c.reply(c.t("உங்கள் தடைகள்: " + WorkLog.join(names, true) + ".", "Your blockers: " + WorkLog.join(names, false) + "."));
                return;
            }
            case BLOCKER_CLEAR: {
                List<Tasks.Task> all = DevStore.tasks(ctx);
                List<Tasks.Task> out = new ArrayList<>();
                int cleared = 0;
                Tasks.Task target = i.word.equals("one") ? Tasks.find(all, i.text, true) : null;
                for (Tasks.Task t : all) {
                    boolean hit = t.open() && t.blocker && (i.word.equals("all") || (target != null && t.id == target.id));
                    if (hit) {
                        out.add(t.done(now));
                        cleared++;
                    } else {
                        out.add(t);
                    }
                }
                DevStore.setTasks(ctx, out);
                if (cleared == 0) c.reply(c.t("அப்படி ஒரு தடை இல்லை.", "I don't have a blocker like that."));
                else c.reply(c.t(cleared + " தடை நீக்கப்பட்டது. நல்ல செய்தி.", cleared + (cleared == 1 ? " blocker cleared. Good news." : " blockers cleared. Good news.")));
                return;
            }

            // ---------------------------------------------------------------- tasks
            case TASK_ADD: {
                List<Tasks.Task> all = DevStore.tasks(ctx);
                Tasks.Task t = new Tasks.Task(DevStore.nextId(ctx), cap(i.text), i.priority, i.date == null ? 0 : i.date.toEpochDay(), today.toEpochDay(), 0, false);
                all.add(t);
                DevStore.setTasks(ctx, all);
                c.reply(Tasks.added(t, today).pick(ta));
                return;
            }
            case TASK_LIST: {
                List<Tasks.Task> all = DevStore.tasks(ctx);
                if (i.word.equals("high")) {
                    List<Tasks.Task> high = new ArrayList<>();
                    for (Tasks.Task t : all) if (t.priority == Tasks.HIGH) high.add(t);
                    all = high;
                }
                if (all.isEmpty() && i.word.isEmpty() && handOverToDoList(c)) return;
                c.reply(Tasks.plate(all, today, 5).pick(ta));
                return;
            }
            case TASK_DONE: {
                List<Tasks.Task> all = DevStore.tasks(ctx);
                Tasks.Task t = Tasks.find(all, i.text, false);
                if (t == null) {
                    c.reply(c.t("அப்படி ஒரு திறந்த வேலை இல்லை. \"what's on my plate\" என்று கேளுங்கள்.", "I couldn't find an open task like that. Ask what's on my plate to hear them."));
                    return;
                }
                List<Tasks.Task> out = new ArrayList<>();
                for (Tasks.Task x : all) out.add(x.id == t.id ? x.done(now) : x);
                DevStore.setTasks(ctx, out);
                int left = Tasks.open(out).size();
                c.reply(c.t("முடிந்தது: " + t.text + ". " + (left == 0 ? "திறந்த வேலைகள் இல்லை." : left + " மீதம்."),
                        "Done: " + t.text + ". " + (left == 0 ? "Nothing else is open." : left + (left == 1 ? " left." : " left."))));
                return;
            }
            case TASK_DELETE: {
                List<Tasks.Task> all = DevStore.tasks(ctx);
                Tasks.Task t = Tasks.find(all, i.text, false);
                if (t == null) {
                    c.reply(c.t("அப்படி ஒரு திறந்த வேலை இல்லை.", "I couldn't find an open task like that."));
                    return;
                }
                c.ask(c.t("\"" + t.text + "\" வேலையை நீக்கட்டுமா?", "Delete the task \"" + t.text + "\"?"), reply -> {
                    if (c.isYes(reply)) {
                        List<Tasks.Task> out = new ArrayList<>();
                        for (Tasks.Task x : DevStore.tasks(ctx)) if (x.id != t.id) out.add(x);
                        DevStore.setTasks(ctx, out);
                        c.reply(c.t("நீக்கிவிட்டேன்.", "Deleted."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                        return true;
                    }
                    return false;
                });
                return;
            }
            case MORNING_TASKS_ON:
            case MORNING_TASKS_OFF: {
                boolean on = i.type == DevIntent.Type.MORNING_TASKS_ON;
                DevStore.setMorningOn(ctx, on);
                DevStore.setMorningNext(ctx, on ? Rhythm.nextMorning(now, zone) : 0);
                DevClock.schedule(ctx);
                c.reply(on ? c.t("சரி, வார நாட்களில் காலை 9:15-க்கு உங்கள் வேலைகளை அறிவிப்பாகக் காட்டுவேன். நேற்றைய முடியாத வேலைகளும் அதில் இருக்கும்.",
                        "Okay, on weekday mornings at 9:15 I'll put your open tasks in a notification, including whatever carried over.")
                        : c.t("சரி, காலை வேலை அறிவிப்பை நிறுத்திவிட்டேன்.", "Okay, no more morning task notes."));
                return;
            }

            // ---------------------------------------------------------------- cheat sheets
            case CHEAT: {
                CheatSheet.Hit h = CheatSheet.lookup(command);
                if (h == null) {
                    c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
                    return;
                }
                if (h == CheatSheet.NOT_FOUND) {
                    c.ask(c.t("அது என் offline பட்டியலில் இல்லை. Stack Overflow-இல் தேடட்டுமா?", "I don't have that one offline. Shall I search Stack Overflow for it?"), reply -> {
                        if (c.isYes(reply)) {
                            stackSearch(c, command.replaceAll("\\b(?:command|commands|snippet|syntax|code|cheat ?sheet|to)\\b", " ").replaceAll("\\s+", " ").trim());
                            return true;
                        }
                        if (c.isNo(reply)) {
                            c.reply(c.t("சரி.", "Okay."));
                            return true;
                        }
                        return false;
                    });
                    return;
                }
                respond(c, h.say, h.code);
                return;
            }

            // ---------------------------------------------------------------- converters
            case BASE: {
                respond(c, Convert.base(Jargon.fix(command)), Convert.baseLiteral(Jargon.fix(command)));
                return;
            }
            case EPOCH_TO_DATE: {
                respond(c, Convert.epochToDate(command), Convert.epochLiteral(command));
                return;
            }
            case EPOCH_NOW: {
                Say s = Convert.nowEpoch(now);
                respond(c, s, String.valueOf(now / 1000));
                return;
            }
            case DATE_TO_EPOCH: {
                Say s = Convert.dateToEpoch(command, today);
                respond(c, s, Convert.epochOfLiteral(s));
                return;
            }
            case BYTES:
                c.reply(Convert.bytes(command).pick(ta));
                return;
            case CRON: {
                String original = c.original() == null ? "" : c.original();
                String expr = Cron.extract(original);
                if (expr == null) expr = Cron.extract(command);
                if (expr != null && Cron.explain(expr) != null) {
                    respond(c, new Say("Cron " + Cron.spoken(expr) + ": " + Cron.explain(expr).en, "Cron " + Cron.spoken(expr) + ": " + Cron.explain(expr).ta), expr);
                    return;
                }
                String built = Cron.build(command);
                if (built != null && Cron.explain(built) != null) {
                    Say e = Cron.explain(built);
                    respond(c, new Say("That is cron " + Cron.spoken(built) + ". " + e.en, "அது cron " + Cron.spoken(built) + ". " + e.ta), built);
                    return;
                }
                c.reply(c.t("cron சொற்றொடரைப் புரிந்துகொள்ள முடியவில்லை. எ.கா: \"explain cron 0 9 star star 1 to 5\" அல்லது \"write a cron for every weekday at 9 am\".",
                        "I couldn't read a cron expression there. Try: explain cron 0 9 star star 1 to 5, or: write a cron for every weekday at 9 am."));
                return;
            }
            case BASE64:
            case URL_CODE:
            case JSON_ESCAPE:
                codec(c, i);
                return;
            case ZONE:
                c.reply(Convert.zoneConvert(command, today, PlaceLookup.fn()).pick(ta));
                return;
            case SPRINT:
                c.reply(Convert.sprint(command).pick(ta));
                return;

            // ---------------------------------------------------------------- online
            case STACK_SEARCH:
                stackSearch(c, i.text);
                return;
            case STATUS: {
                String[] host = OnlineParse.statusHost(i.text);
                if (host == null) {
                    c.reply(DevOnline.status(i.text).pick(ta));
                    return;
                }
                background(c, c.t("சரிபார்க்கிறேன்...", "Checking..."), () -> {
                    Say s = DevOnline.status(i.text);
                    speakLater(c, (s == null ? DevOnline.offline(host[1]) : s).pick(ta));
                });
                return;
            }
            case VERSION:
                background(c, c.t("சரிபார்க்கிறேன்...", "Checking..."), () -> {
                    DevOnline.Version v = DevOnline.version(i.text, i.word, today);
                    speakLater(c, (v == null ? DevOnline.offline("the registry") : v.say).pick(ta));
                });
                return;

            // ---------------------------------------------------------------- rhythm
            case POMODORO:
                pomodoro(c, ctx, i.text, now);
                return;
            case BREAKS_ON: {
                DevStore.setBreaks(ctx, true, i.minutes, Rhythm.nextBreak(now, i.minutes, zone), 0);
                DevClock.schedule(ctx);
                c.reply(Rhythm.breaksOn(i.minutes).pick(ta));
                return;
            }
            case BREAKS_OFF: {
                DevStore.setBreaks(ctx, false, DevStore.breaksMinutes(ctx), 0, 0);
                DevClock.schedule(ctx);
                c.reply(c.t("சரி, ஓய்வு நினைவூட்டல்களை நிறுத்திவிட்டேன்.", "Okay, no more break reminders."));
                return;
            }
            case END_DAY:
                endDay(c, ctx, zone, today);
                return;
            case EVENT_ADD:
                eventAdd(c, ctx, i, zone, today, now);
                return;
            case EVENT_LIST:
                c.reply(DevEvents.list(DevStore.events(ctx), now, zone).pick(ta));
                return;
            case EVENT_CANCEL: {
                List<DevEvents.Event> mine = new ArrayList<>();
                for (DevEvents.Event e : DevEvents.upcoming(DevStore.events(ctx), now)) if (e.kind.equals(i.word) && e.at > now) mine.add(e);
                if (mine.isEmpty()) {
                    c.reply(c.t("ரத்து செய்ய அப்படி எதுவும் இல்லை.", "There's nothing like that to cancel."));
                    return;
                }
                Say k = DevEvents.kindName(i.word);
                c.ask(c.t(mine.size() + " " + k.ta + " நினைவூட்டல்களை நீக்கட்டுமா?", "Cancel " + mine.size() + " " + k.en + (mine.size() == 1 ? " reminder?" : " reminders?")), reply -> {
                    if (c.isYes(reply)) {
                        List<DevEvents.Event> keep = new ArrayList<>();
                        for (DevEvents.Event e : DevStore.events(ctx)) if (!(e.kind.equals(i.word) && e.at > System.currentTimeMillis())) keep.add(e);
                        DevStore.setEvents(ctx, keep);
                        DevClock.schedule(ctx);
                        c.reply(c.t("நீக்கிவிட்டேன்.", "Cancelled."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep them."));
                        return true;
                    }
                    return false;
                });
                return;
            }
            case ONCALL_ON: {
                LocalDate from = i.date;
                LocalDate to = LocalDate.parse(i.word);
                DevStore.setOnCall(ctx, from.toEpochDay(), to.toEpochDay());
                // alerts for moments that have already passed are not given late
                DevStore.setOnCallDone(ctx, Rhythm.onCallStart(from, zone) <= now ? from.toEpochDay() : -1, Rhythm.onCallHandover(to, zone) <= now ? to.toEpochDay() : -1);
                DevClock.schedule(ctx);
                c.reply(Rhythm.onCallSet(from, to, today).pick(ta));
                return;
            }
            case ONCALL_STATUS: {
                long f = DevStore.onCallFrom(ctx);
                long t = DevStore.onCallTo(ctx);
                c.reply(Rhythm.onCallStatus(f < 0 ? null : LocalDate.ofEpochDay(f), t < 0 ? null : LocalDate.ofEpochDay(t), today).pick(ta));
                return;
            }
            case ONCALL_OFF:
                DevStore.setOnCall(ctx, -1, -1);
                DevClock.schedule(ctx);
                c.reply(c.t("சரி, on-call முடிந்தது. நன்றாக ஓய்வெடுங்கள்.", "Okay, you're off call. Get some rest."));
                return;
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    // ------------------------------------------------------------------ pieces

    private static void stackSearch(Conversation c, String query) {
        boolean ta = c.tamil();
        if (query.trim().isEmpty()) {
            c.reply(c.t("என்ன தேட வேண்டும்? எ.கா: \"search Stack Overflow for java stream groupby\".", "What should I search for? For example: search Stack Overflow for java stream groupby."));
            return;
        }
        background(c, c.t("Stack Overflow-இல் தேடுகிறேன்...", "Searching Stack Overflow..."), () -> {
            DevOnline.Answer a = DevOnline.stack(query);
            MAIN.post(() -> {
                if (a == null) {
                    c.reply(DevOnline.offline("Stack Overflow").pick(ta));
                } else if (a.text.isEmpty()) {
                    c.reply(a.say.pick(ta));
                } else {
                    respond(c, a.say, a.text);
                }
            });
        });
    }

    private static void codec(Conversation c, DevIntent i) {
        boolean ta = c.tamil();
        String original = c.original() == null ? "" : c.original();
        String text = Payload.extract(original);
        if (text.isEmpty()) {
            c.reply(c.t("எந்த உரையை? எ.கா: \"base64 encode hello world\".", "Which text? For example: base64 encode hello world."));
            return;
        }
        String out;
        String label;
        String labelTa;
        switch (i.type) {
            case BASE64:
                if (i.word.equals("decode")) {
                    out = Convert.base64Decode(text);
                    label = "Base64 decoded";
                    labelTa = "Base64 டிகோட்";
                } else {
                    out = Convert.base64Encode(text);
                    label = "Base64 of that";
                    labelTa = "அதன் Base64";
                }
                break;
            case URL_CODE:
                if (i.word.equals("decode")) {
                    out = Convert.urlDecode(text);
                    label = "URL decoded";
                    labelTa = "URL டிகோட்";
                } else {
                    out = Convert.urlEncode(text);
                    label = "URL encoded";
                    labelTa = "URL என்கோட்";
                }
                break;
            default:
                if (i.word.equals("unescape")) {
                    out = Convert.jsonUnescape(text);
                    label = "JSON unescaped";
                    labelTa = "JSON unescape";
                } else {
                    out = Convert.jsonEscape(text);
                    label = "JSON escaped";
                    labelTa = "JSON escape";
                }
        }
        if (out == null) {
            c.reply(c.t("அதை டிகோட் செய்ய முடியவில்லை. உரை சரியானதா என்று பாருங்கள்.", "I couldn't decode that. Check that the text is valid."));
            return;
        }
        String spoken;
        String spokenTa;
        boolean encoded = i.type == DevIntent.Type.BASE64 && !i.word.equals("decode");
        if (out.length() > 48) {
            spoken = out.length() + " characters long, too long to read out";
            spokenTa = out.length() + " எழுத்துகள், படிக்க மிக நீளம்";
        } else if (encoded || i.type == DevIntent.Type.URL_CODE || i.type == DevIntent.Type.JSON_ESCAPE) {
            spoken = Speak.groups(out, 4).replace("%", " percent ").replace("\\", " backslash ").replace("\"", " quote ").replaceAll("\\s+", " ");
            spokenTa = spoken;
        } else {
            spoken = out;
            spokenTa = out;
        }
        respond(c, new Say(label + ": " + spoken + ".", labelTa + ": " + spokenTa + "."), out);
    }

    private static void pomodoro(Conversation c, Context ctx, String task, long now) {
        FocusPlan running = FocusScheduler.load(ctx);
        if (running != null) {
            c.reply(c.t("ஒரு கவன அமர்வு ஏற்கனவே நடக்கிறது. நிறுத்த \"stop focus mode\" என்று சொல்லுங்கள்.", "A focus session is already running. Say stop focus mode to end it."));
            return;
        }
        FocusPlan plan = new FocusPlan(now, FocusPlan.DEFAULT_FOCUS_MIN, FocusPlan.DEFAULT_BREAK_MIN, FocusPlan.DEFAULT_ROUNDS);
        FocusScheduler.start(ctx, plan);
        List<WorkLog.Entry> all = DevStore.log(ctx);
        all.add(new WorkLog.Entry(DevStore.nextId(ctx), now, 0, "Pomodoro focus on " + task));
        DevStore.setLog(ctx, all);
        // end the conversation so Jarvis stops listening while you work
        c.say(c.t("சரி, " + task + " மீது கவன அமர்வு தொடங்கியது: 25 நிமிடம் கவனம், 5 நிமிடம் ஓய்வு, 4 சுற்றுகள். பணிப் பதிவிலும் குறித்துள்ளேன். வாழ்த்துகள்!",
                "Focus session started on " + task + ": 25 minutes of focus, 5 minute breaks, 4 rounds. I've put it in your work log too. Good luck!"), false, null);
    }

    private static void endDay(Conversation c, Context ctx, ZoneId zone, LocalDate today) {
        boolean ta = c.tamil();
        background(c, c.t("உங்கள் நாளைத் தொகுக்கிறேன்...", "Wrapping up your day..."), () -> {
            long now = System.currentTimeMillis();
            List<WorkLog.Entry> todays = WorkLog.forDay(DevStore.log(ctx), today, zone);
            List<Tasks.Task> all = DevStore.tasks(ctx);
            List<String> done = new ArrayList<>();
            for (Tasks.Task t : all) {
                if (t.doneAt > 0 && !t.blocker && Instant.ofEpochMilli(t.doneAt).atZone(zone).toLocalDate().equals(today)) done.add(t.text);
            }
            List<String> open = Tasks.topLines(all, today, 3, ta);
            int openCount = Tasks.open(all).size();
            String meeting = DevCalendar.firstMeeting(ctx, today.plusDays(1), zone);
            Say say = Rhythm.endOfDay(todays, done, open, Math.max(0, openCount - open.size()), meeting, null, Tasks.blockers(all).size());
            speakLater(c, say.pick(ta));
        });
    }

    private static void eventAdd(Conversation c, Context ctx, DevIntent i, ZoneId zone, LocalDate today, long now) {
        boolean ta = c.tamil();
        boolean defaultTime = i.minutes < 0;
        int minuteOfDay = defaultTime ? (i.word.equals("release") ? 10 * 60 : 16 * 60) : i.minutes;
        LocalTime time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60);
        LocalDate day = i.date;
        if (day == null) {
            // a time with no day: today if it is still ahead, else tomorrow
            day = LocalDateTime.of(today, time).atZone(zone).toInstant().toEpochMilli() > now ? today : today.plusDays(1);
        }
        long at = LocalDateTime.of(day, time).atZone(zone).toInstant().toEpochMilli();
        if (at <= now) {
            c.reply(c.t("அந்த நேரம் ஏற்கனவே கடந்துவிட்டது. வேறு நேரம் சொல்லுங்கள்.", "That time has already passed. Give me a later time."));
            return;
        }
        DevEvents.Event e = DevEvents.create(DevStore.nextId(ctx), i.word, i.text, at, now);
        List<DevEvents.Event> all = DevStore.events(ctx);
        all.add(e);
        DevStore.setEvents(ctx, all);
        DevClock.schedule(ctx);
        c.reply(DevEvents.added(e, zone, today, defaultTime).pick(ta));
    }

    /** No developer tasks: "my tasks" may mean the to-do list, so read that when it has something (the lists feature says so itself when empty). */
    private static boolean handOverToDoList(Conversation c) {
        try {
            return com.example.voiceassistant.features.FeatureRegistry.dispatch(c, "what is on my to do list", false);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
