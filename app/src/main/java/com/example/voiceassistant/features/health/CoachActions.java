package com.example.voiceassistant.features.health;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * The sleep coach and step goal commands ({@link HealthCommands}): "how did I sleep?", "how late was
 * I on my phone this week", "my bedtime is 11", "remind me to wind down at 11", "stop the wind-down
 * reminder", "turn off the sleep coach", "set my step goal to 8000", "what's my step goal",
 * "stop step reminders", "how many steps this week". Every path ends in one reply or question.
 */
final class CoachActions {
    private static final String TAG = "CoachActions";

    private CoachActions() {}

    /** True when {@code cmd} was one of ours (and has been answered). */
    static boolean handle(Conversation c, HealthCommands.Cmd cmd) {
        switch (cmd.kind) {
            case SLEEP_REPORT: sleepReport(c, cmd); return true;
            case BEDTIME_SET: bedtimeSet(c, cmd.clock); return true;
            case WIND_DOWN_ON: windOn(c, cmd.clock); return true;
            case WIND_DOWN_OFF: windOff(c); return true;
            case SLEEP_COACH_ON: coach(c, true); return true;
            case SLEEP_COACH_OFF: coach(c, false); return true;
            case STEP_GOAL_SET: goalSet(c, cmd.goal); return true;
            case STEP_GOAL_ASK: goalAsk(c); return true;
            case STEP_NUDGE_ON: nudges(c, true); return true;
            case STEP_NUDGE_OFF: nudges(c, false); return true;
            case STEPS_WEEK: stepsWeek(c); return true;
            default: return false;
        }
    }

    // ---- sleep ----

    private static void sleepReport(Conversation c, HealthCommands.Cmd cmd) {
        Context ctx = c.context();
        boolean tamil = c.tamil();
        if (!ScreenTime.hasAccess(ctx)) {
            String intro = cmd.aboutSleep ? SleepText.honest(tamil) : "";
            boolean opened;
            try {
                ctx.startActivity(ScreenTime.settingsIntent(ctx));
                opened = true;
            } catch (RuntimeException e) {
                opened = false;
            }
            if (opened) {
                c.launchAndEnd(true, intro + c.t("இரவு போன் பயன்பாட்டைப் பார்க்க, திறக்கும் பட்டியலில் Jarvis-க்கு 'Usage access' இயக்குங்கள், பிறகு மீண்டும் கேளுங்கள்.",
                        "To see your late-night phone use, please turn on \"Usage access\" for Jarvis on the screen I'm opening, then ask me again."));
            } else {
                c.reply(intro + SleepText.needAccess(tamil));
            }
            return;
        }
        boolean windOn = HealthStore.windDownOn(ctx);
        int[] wind = HealthStore.windDown(ctx);
        new Thread(() -> {
            SleepCoach.Answer a;
            try {
                a = SleepCoach.answer(ctx, cmd.week, cmd.aboutSleep, tamil);
            } catch (RuntimeException e) {
                Log.e(TAG, "Sleep report failed", e);
                a = new SleepCoach.Answer(tamil ? "மன்னிக்கவும், போன் பயன்பாட்டைப் படிக்க முடியவில்லை." : "Sorry, I couldn't read your phone use.", false);
            }
            final SleepCoach.Answer answer = a;
            MainThread.get().post(() -> {
                if (answer.offer && !windOn) SleepCoach.offerWindDown(c, answer.text, wind);
                else c.reply(answer.text);
            });
        }, "sleep-report").start();
    }

    private static void bedtimeSet(Conversation c, int[] clock) {
        Context ctx = c.context();
        HealthStore.setBedtimeTime(ctx, clock[0], clock[1]);
        if (HealthStore.bedtimeOn(ctx)) HealthAlarms.scheduleBedtime(ctx, LocalDateTime.now());
        c.reply(bedtimeSetText(clock, HealthStore.windDownOn(ctx), c.tamil()));
    }

    static String bedtimeSetText(int[] clock, boolean windOn, boolean tamil) {
        String bed = HealthText.clock(clock[0], clock[1], tamil);
        int[] w = SleepMath.windDownFor(clock[0], clock[1]);
        String wind = HealthText.clock(w[0], w[1], tamil);
        StringBuilder sb = new StringBuilder(tamil
                ? "சரி, உங்கள் தூக்க நேரம் " + bed + ". அதன் பிறகு போன் பயன்பாட்டைக் கவனிக்கிறேன்."
                : "Got it, your bedtime is " + bed + ". I'll keep an eye on phone use after that.");
        if (clock[0] >= 4 && clock[0] < 18) {
            sb.append(tamil ? " இது பகல் நேரம்; இரவு என்றால் 'PM' சேர்த்துச் சொல்லுங்கள்."
                    : " That's in the daytime; if you meant the evening, say it again with PM.");
        } else if (!windOn) {
            sb.append(tamil ? " " + wind + "க்கு ஓய்வெடுக்க நினைவூட்ட வேண்டுமென்றால் \"remind me to wind down\" என்று சொல்லுங்கள்."
                    : " If you'd like a wind-down reminder at " + wind + ", just say \"remind me to wind down\".");
        }
        return sb.toString();
    }

    private static void windOn(Conversation c, int[] clock) {
        SleepCoach.enableWindDown(c, clock != null ? clock : HealthStore.windDown(c.context()));
    }

    private static void windOff(Conversation c) {
        Context ctx = c.context();
        boolean was = HealthStore.windDownOn(ctx);
        int[] t = HealthStore.windDown(ctx);
        HealthStore.setWindDown(ctx, false, t[0], t[1]);
        HealthAlarms.cancelWindDown(ctx);
        c.reply(was ? c.t("சரி, ஓய்வெடுக்கும் நினைவூட்டலை நிறுத்திவிட்டேன்.", "Okay, the wind-down reminder is off.")
                : c.t("ஓய்வெடுக்கும் நினைவூட்டல் இயக்கத்தில் இல்லை.", "The wind-down reminder wasn't on."));
    }

    private static void coach(Conversation c, boolean on) {
        Context ctx = c.context();
        HealthStore.setSleepCoach(ctx, on);
        HealthAlarms.scheduleSleepCheck(ctx, LocalDateTime.now());
        if (!on) {
            c.reply(c.t("சரி, காலையில் இரவு போன் பயன்பாட்டைப் பற்றி சொல்லமாட்டேன். \"how did I sleep\" என்று கேட்டால் சொல்வேன்.",
                    "Okay, no more morning notes about late-night phone use. You can still ask \"how did I sleep?\"."));
            return;
        }
        String text = c.t("சரி, தூக்க நேரத்தைத் தாண்டி போன் பயன்படுத்தினால் காலையில் சொல்கிறேன்.",
                "Done. If you're on your phone well past bedtime, I'll mention it in the morning.");
        c.reply(ScreenTime.hasAccess(ctx) ? text : text + " " + SleepText.needAccess(c.tamil()));
    }

    // ---- steps ----

    /** Why the step counter can't be read, or null when it can. */
    static String stepBlocker(Context ctx, boolean tamil) {
        if (!StepSensor.hasSensor(ctx)) {
            return tamil ? "மன்னிக்கவும், இந்த போனில் அடி எண்ணும் சென்சார் இல்லை." : "Sorry, this phone doesn't have a step counter sensor.";
        }
        if (!StepSensor.hasPermission(ctx)) {
            return tamil ? "அடிகளை எண்ண, Settings > Apps > Jarvis > Permissions-ல் 'Physical activity' அனுமதியை இயக்குங்கள்."
                    : "To count your steps, please allow \"Physical activity\" for Jarvis in Settings, Apps, Jarvis, Permissions.";
        }
        return null;
    }

    private static void goalSet(Conversation c, int goal) {
        Context ctx = c.context();
        if (goal == 0) {
            HealthStore.setStepGoal(ctx, 0);
            HealthAlarms.scheduleStepNudge(ctx, LocalDateTime.now());
            c.reply(c.t("சரி, அடி இலக்கை நீக்கிவிட்டேன்.", "Okay, I've cleared your step goal."));
            return;
        }
        if (goal < 0) {
            c.ask(c.t("தினமும் எத்தனை அடிகள் இலக்கு? உதாரணமாக 8000.", "Sure. How many steps a day? For example, 8,000."), reply -> {
                String r = reply == null ? "" : reply.toLowerCase(java.util.Locale.ROOT).trim();
                int g = StepGoal.parseGoal(r);
                if (g < 0) {
                    if (c.isNo(r) || r.matches("^(?:cancel|never mind|nevermind|forget it|leave it)$")) {
                        c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, never mind."));
                        return true;
                    }
                    if (TextMatcher.wordCount(r) > 4) return false;
                    c.reply(c.t("மன்னிக்கவும், எண் புரியவில்லை. 'set my step goal to 8000' என்று சொல்லுங்கள்.",
                            "Sorry, I didn't catch a number. Try: set my step goal to 8000."));
                    return true;
                }
                goalSet(c, g);
                return true;
            });
            return;
        }
        String check = goalProblem(goal, c.tamil());
        if (check != null) {
            c.reply(check);
            return;
        }
        HealthStore.setStepGoal(ctx, goal);
        HealthStore.setStepNudges(ctx, true);
        HealthAlarms.scheduleStepNudge(ctx, LocalDateTime.now());
        String blocker = stepBlocker(ctx, c.tamil());
        c.reply(goalSetText(goal, c.tamil()) + (blocker == null ? "" : " " + blocker));
    }

    /** Null when the goal is sensible, else what to say. */
    static String goalProblem(int goal, boolean tamil) {
        if (goal < StepGoal.MIN_GOAL || goal > StepGoal.MAX_GOAL) {
            return tamil ? "அடி இலக்கை 1,000 முதல் 50,000 வரை வைக்கலாம். எவ்வளவு வைக்கட்டும்?"
                    : "I can set a step goal between 1,000 and 50,000. Try something like 8,000.";
        }
        return null;
    }

    static String goalSetText(int goal, boolean tamil) {
        return tamil ? "சரி, தினசரி அடி இலக்கு " + StepGoal.n(goal) + ". மாலை 6:50க்கு 60% கூட இல்லையென்றால் ஒரு நடைக்கு நினைவூட்டுகிறேன்."
                : "Done, your daily step goal is " + StepGoal.n(goal) + ". Around 6:50 in the evening, if you're under 60% of it, I'll nudge you to take a walk.";
    }

    private static void goalAsk(Conversation c) {
        int goal = HealthStore.stepGoal(c.context());
        c.reply(goal <= 0
                ? c.t("அடி இலக்கு இன்னும் வைக்கவில்லை. 'set my step goal to 8000' என்று சொல்லலாம்.",
                "You don't have a step goal yet. Say \"set my step goal to 8000\" to set one.")
                : c.t("உங்கள் தினசரி அடி இலக்கு " + StepGoal.n(goal) + ".", "Your daily step goal is " + StepGoal.n(goal) + " steps."));
    }

    private static void nudges(Conversation c, boolean on) {
        Context ctx = c.context();
        HealthStore.setStepNudges(ctx, on);
        HealthAlarms.scheduleStepNudge(ctx, LocalDateTime.now());
        if (!on) {
            c.reply(c.t("சரி, மாலை நடை நினைவூட்டலை நிறுத்திவிட்டேன்.", "Okay, no more evening walk nudges."));
            return;
        }
        if (HealthStore.stepGoal(ctx) <= 0) {
            c.reply(c.t("நினைவூட்ட முதலில் ஒரு இலக்கு தேவை. 'set my step goal to 8000' என்று சொல்லுங்கள்.",
                    "I nudge you against a daily goal, so first tell me one: say \"set my step goal to 8000\"."));
            return;
        }
        String blocker = stepBlocker(ctx, c.tamil());
        c.reply(c.t("சரி, மாலை 6:50க்கு இலக்கில் 60% கூட இல்லையென்றால் நினைவூட்டுகிறேன்.",
                "Done. Around 6:50 in the evening I'll nudge you if you're under 60% of your goal.") + (blocker == null ? "" : " " + blocker));
    }

    private static void stepsWeek(Conversation c) {
        Context ctx = c.context();
        String blocker = stepBlocker(ctx, c.tamil());
        if (blocker != null) {
            c.reply(blocker);
            return;
        }
        // Reading the sensor records today's count in the history first.
        StepSensor.read(ctx, ledger -> {
            long today = LocalDate.now().toEpochDay();
            int goal = HealthStore.stepGoal(ctx);
            StepGoal.Week w = StepGoal.week(HealthStore.stepHistory(ctx), today, goal);
            c.reply(StepGoal.weekText(w, today, goal, c.tamil()));
        });
    }
}
