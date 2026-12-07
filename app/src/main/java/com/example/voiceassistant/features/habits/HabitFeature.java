package com.example.voiceassistant.features.habits;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Habit streaks: "track a new habit: walking", "I did my walking today" / "mark meditation done",
 * "what's my walking streak", "my habits", "stop tracking the reading habit".
 */
public class HabitFeature implements Feature {
    private static final Pattern ADD = Pattern.compile(
            "^(?:track|start tracking|add|create|new)\\s+(?:a\\s+)?(?:new\\s+)?habit\\s*(?:called|named|of|:)?\\s+(.+)$"
                    + "|^(?:start tracking|track)\\s+(?:my\\s+)?(.+?)\\s+(?:as a )?habit$");
    private static final Pattern DONE = Pattern.compile(
            "^(?:i\\s+)?(?:did|finished|completed|done with|have done|did my|finished my|completed my)\\s+(?:my\\s+|the\\s+)?(.+?)(?:\\s+today)?$"
                    + "|^mark\\s+(?:my\\s+)?(.+?)\\s+(?:as\\s+)?(?:done|complete|completed)(?:\\s+today)?$");
    private static final Pattern STREAK = Pattern.compile("\\bstreak\\b");
    private static final Pattern LIST = Pattern.compile("^(?:what are |show |list |read )?(?:my|all my) habits(?: today)?$|^habits today$");
    /** Habit questions that aren't one of the above ("how are my habits", "habit tracker"); not "how to break a bad habit". */
    private static final Pattern ABOUT_MINE = Pattern.compile(
            "\\b(?:my|our) habits?\\b(?! (?:of|is|are|was|were)\\b)|\\bhabit (?:tracker|tracking|streaks?|status|list|report)\\b"
                    + "|\\b(?:which|what) habits? (?:am i|are you|do i)\\b");
    private static final Pattern REMOVE = Pattern.compile("^(?:stop tracking|delete|remove)\\s+(?:the\\s+|my\\s+)?(.+?)\\s+habit$");

    @Override
    public String id() {
        return "habits";
    }

    @Override
    public boolean matches(String command) {
        if (ADD.matcher(command).matches() || LIST.matcher(command).find() || REMOVE.matcher(command).matches()) return true;
        if (isAboutMine(command)) return true;
        // "I did my walking", "walking streak": only for habits already being tracked.
        return (DONE.matcher(command).matches() || STREAK.matcher(command).find()) && known(command);
    }

    /** "How are my habits", "habit tracker", "which habits am I tracking"; general habit questions go to the web. */
    static boolean isAboutMine(String command) {
        return command != null && ABOUT_MINE.matcher(command).find()
                && !command.matches(".*\\b(?:meaning|define|definition|spell|translate|how to|how do i (?:break|stop|quit|build))\\b.*");
    }

    private static Context appContext;

    private static boolean known(String command) {
        return appContext != null && Habits.find(Habits.all(appContext), command) != null;
    }

    /** Lets {@link #matches} see the stored habits (it has no context of its own). */
    public static void init(Context context) {
        appContext = context.getApplicationContext();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        init(c.context());
        Map<String, TreeSet<String>> habits = Habits.all(c.context());
        LocalDate today = LocalDate.now();
        Matcher m;
        if ((m = ADD.matcher(command)).matches()) {
            String name = (m.group(1) != null ? m.group(1) : m.group(2)).trim().replaceAll("^(?:my|the)\\s+", "");
            if (habits.containsKey(name)) {
                c.reply(c.t(name + " ஏற்கனவே கண்காணிக்கப்படுகிறது.", "I'm already tracking " + name + "."));
                return;
            }
            habits.put(name, new TreeSet<>());
            Habits.save(c.context(), habits);
            c.reply(c.t(name + " பழக்கத்தைக் கண்காணிக்கிறேன். செய்த நாளில் 'நான் " + name + " செய்தேன்' என்று சொல்லுங்கள்.",
                    "Okay, I'm tracking " + name + ". Each day you do it, just say: I did my " + name + "."));
            return;
        }
        if ((m = REMOVE.matcher(command)).matches()) {
            String name = Habits.find(habits, m.group(1));
            if (name == null) {
                c.reply(c.t("அந்தப் பழக்கம் இல்லை.", "I'm not tracking that habit."));
                return;
            }
            c.ask(c.t(name + " பழக்கத்தையும் அதன் வரலாற்றையும் நீக்கட்டுமா?", "Stop tracking " + name + " and forget its history?"), reply -> {
                if (c.isYes(reply)) {
                    habits.remove(name);
                    Habits.save(c.context(), habits);
                    c.reply(c.t("நீக்கினேன்.", "Done, I've stopped tracking " + name + "."));
                } else if (c.isNo(reply)) {
                    c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                } else {
                    return false; // an unrelated reply: let it be handled as a new command
                }
                return true;
            });
            return;
        }
        if (LIST.matcher(command).find() || (isAboutMine(command) && Habits.find(habits, command) == null)) {
            list(c, habits, today);
            return;
        }
        String name = Habits.find(habits, command);
        if (name == null) {
            list(c, habits, today);
            return;
        }
        TreeSet<String> days = habits.get(name);
        if (STREAK.matcher(command).find()) {
            int s = Habits.streak(days, today);
            c.reply(s == 0 ? c.t(name + " தொடர் இல்லை. இன்று தொடங்கலாம்!", "No " + name + " streak right now. Today's a good day to start!")
                    : c.t(name + ": தொடர்ச்சியாக " + s + " நாட்கள்!", "Your " + name + " streak is " + s + " day" + (s == 1 ? "" : "s")
                    + (days.contains(today.toString()) ? ", including today." : ". Do it today to keep it going!")));
            return;
        }
        days.add(today.toString());
        Habits.save(c.context(), habits);
        int s = Habits.streak(days, today);
        c.reply(c.t("சூப்பர்! " + name + ": " + s + " நாள் தொடர்.", "Nice work! " + capital(name) + " done for today. That's a "
                + s + "-day streak" + (s >= 7 ? ". Amazing consistency!" : "!")));
    }

    private static void list(Conversation c, Map<String, TreeSet<String>> habits, LocalDate today) {
        if (habits.isEmpty()) {
            c.reply(c.t("இன்னும் பழக்கம் எதுவும் இல்லை. 'புதிய பழக்கம் நடைப்பயிற்சி' என்று சொல்லுங்கள்.",
                    "You aren't tracking any habits yet. Say: track a new habit, walking."));
            return;
        }
        c.reply(summary(habits, today, c.tamil()));
    }

    /** "Done today: walking (3-day streak). Still to do: reading." in the reply language. */
    static String summary(Map<String, TreeSet<String>> habits, LocalDate today, boolean tamil) {
        java.util.List<String> done = new java.util.ArrayList<>();
        java.util.List<String> todo = new java.util.ArrayList<>();
        for (Map.Entry<String, TreeSet<String>> e : habits.entrySet()) {
            int s = Habits.streak(e.getValue(), today);
            String item = e.getKey() + (s > 0 ? (tamil ? " (" + s + " நாள் தொடர்)" : " (" + s + "-day streak)") : "");
            (e.getValue().contains(today.toString()) ? done : todo).add(item);
        }
        if (tamil) {
            return (done.isEmpty() ? "" : "இன்று செய்தவை: " + String.join(", ", done) + ". ")
                    + (todo.isEmpty() ? "இன்று எல்லாம் முடிந்தது. அருமை!" : "இன்னும் செய்ய வேண்டியவை: " + String.join(", ", todo) + ".");
        }
        return (done.isEmpty() ? "" : "Done today: " + String.join(", ", done) + ". ")
                + (todo.isEmpty() ? "Everything's done today. Well done!" : "Still to do: " + String.join(", ", todo) + ".");
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
