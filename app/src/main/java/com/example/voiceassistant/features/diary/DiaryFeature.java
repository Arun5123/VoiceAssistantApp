package com.example.voiceassistant.features.diary;

import com.example.voiceassistant.assist.ScreenGate;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Voice diary and evening journal: "note my day: ..." (or just "note my day" and Jarvis asks, with
 * one gentle follow-up), "read my diary for yesterday / this week", "what did I write last Sunday",
 * "how was my week" (a weekly mood summary: "Mostly good; Tuesday was stressful — you mentioned
 * work"), "ask me about my day at 9 pm", "stop the journal". Entries stay on the phone, and reading
 * them needs the phone unlocked.
 */
public class DiaryFeature implements Feature {
    private static final Pattern WRITE = Pattern.compile(
            "^(?:note (?:down )?my day|dear diary|diary entry|write (?:in )?my diary|add to my diary|journal(?: entry)?|"
                    + "log my day|let me tell you about my day)\\b[:,\\s]*(.*)$");
    /** "read my diary (from last week)"; not "read the diary of Anne Frank". */
    private static final Pattern READ = Pattern.compile("\\bread (?:my|the) (?:diary|journal)\\b(?! (?:of|by|written)\\b)(.*)$");
    private static final Pattern WEEK = Pattern.compile(
            "\\b(?:how was my week|my mood this week|weekly mood|mood (?:summary|report)|how have i been feeling|my week in review)\\b");

    @Override
    public String id() {
        return "diary";
    }

    private static final Pattern CHECK_IN = Pattern.compile("\\b(stop|start|turn off|turn on|no more|resume)\\b.*\\bevening check.?ins?\\b");

    @Override
    public boolean matches(String command) {
        return JournalCommands.parse(command, System.currentTimeMillis()) != null
                || CHECK_IN.matcher(command).find() || WRITE.matcher(command).find() || READ.matcher(command).find() || WEEK.matcher(command).find();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "note my day" isn't a quick note
    }

    @Override
    public void handle(Conversation c, String command) {
        JournalCommands.Command journal = JournalCommands.parse(command, System.currentTimeMillis());
        if (journal != null) {
            journal(c, journal);
            return;
        }
        Matcher checkIn = CHECK_IN.matcher(command);
        if (checkIn.find()) {
            boolean on = checkIn.group(1).matches("start|turn on|resume");
            journal(c, new JournalCommands.Command(on ? JournalCommands.Kind.ON : JournalCommands.Kind.OFF, null, null));
            return;
        }
        if (WEEK.matcher(command).find()) {
            ScreenGate.whenUnlocked(c, c.t("உங்கள் டைரி", "your diary"), () -> week(c));
            return;
        }
        Matcher read = READ.matcher(command);
        if (read.find()) {
            String when = read.group(1);
            ScreenGate.whenUnlocked(c, c.t("உங்கள் டைரி", "your diary"), () -> read(c, range(when)));
            return;
        }
        Matcher w = WRITE.matcher(command);
        String text = w.find() ? w.group(1).trim() : "";
        if (!text.isEmpty()) {
            save(c, spoken(c, text));
            return;
        }
        c.ask(c.t("இன்று உங்கள் நாள் எப்படி இருந்தது? சொல்லுங்கள்.", "How was your day? Tell me about it."), reply -> {
            if (c.isNo(reply) && reply.split("\\s+").length <= 2) {
                c.reply(c.t("சரி, பிறகு சொல்லுங்கள்.", "Okay, maybe later."));
                return true;
            }
            EveningCheckIn.listen(c, c.context(), c.original() != null && !c.original().isEmpty() ? c.original() : reply);
            return true;
        });
    }

    private void journal(Conversation c, JournalCommands.Command j) {
        switch (j.kind) {
            case OFF:
                EveningCheckIn.setOn(c.context(), false);
                c.reply(c.t("சரி, இனி மாலையில் உங்கள் நாளைப் பற்றி கேட்கமாட்டேன். 'ஜர்னலைத் தொடங்கு' என்றால் மீண்டும் கேட்பேன்.",
                        "Okay, I'll stop asking about your day. Say 'start the journal' whenever you want it back."));
                return;
            case ON:
                if (j.time != null) EveningCheckIn.setTime(c.context(), j.time[0], j.time[1]);
                else EveningCheckIn.setOn(c.context(), true);
                int[] t = EveningCheckIn.time(c.context());
                String at = JournalCommands.clock(t[0], t[1]);
                c.reply(c.t("சரி, ஒவ்வொரு நாளும் " + at + " உங்கள் நாள் எப்படி இருந்தது என்று கேட்கிறேன்.",
                        "Sure. I'll ask how your day went every day at " + at + "."));
                return;
            default:
                ScreenGate.whenUnlocked(c, c.t("உங்கள் டைரி", "your diary"), () -> read(c, j.range));
        }
    }

    /** The words as spoken (Tamil stays Tamil), minus the "note my day" part. */
    private static String spoken(Conversation c, String english) {
        String o = c.original();
        if (o == null || o.isEmpty()) return english;
        Matcher m = WRITE.matcher(o.toLowerCase(Locale.ROOT));
        return m.find() && !m.group(1).trim().isEmpty() ? o.substring(o.length() - m.group(1).trim().length()).trim() : o;
    }

    private void save(Conversation c, String text) {
        Diary.Entry e = Diary.add(c.context(), text, System.currentTimeMillis());
        switch (e.mood) {
            case GOOD:
                c.reply(c.t("டைரியில் சேர்த்தேன். நல்ல நாளாக இருந்திருக்கிறது!", "Saved in your diary. Sounds like a good day!"));
                break;
            case LOW:
                c.reply(c.t("டைரியில் சேர்த்தேன். கடினமான நாள் போல, நாளை நல்லதாக இருக்கும்.",
                        "Saved in your diary. Sounds like a tough day. Tomorrow's a fresh start."));
                break;
            default:
                c.reply(c.t("டைரியில் சேர்த்தேன்.", "Saved in your diary."));
        }
    }

    private void read(Conversation c, long[] range) {
        List<Diary.Entry> entries = Diary.between(c.context(), range[0], range[1]);
        if (entries.isEmpty()) {
            c.reply(c.t("அந்த நாட்களுக்கு டைரி பதிவு இல்லை.", "There's nothing in your diary for then."));
            return;
        }
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat day = new SimpleDateFormat("EEEE", Locale.ENGLISH);
        for (Diary.Entry e : entries.subList(Math.max(0, entries.size() - 5), entries.size())) {
            sb.append(day.format(new Date(e.at))).append(": ").append(e.text.replaceAll("[.!?]*$", "")).append(". ");
        }
        c.reply(sb.toString().trim());
    }

    /** "how was my week": the last 7 days' moods and what the hard and good days were about. */
    private void week(Conversation c) {
        long now = System.currentTimeMillis();
        List<Diary.Entry> entries = Diary.between(c.context(), now - 7 * 86_400_000L, now + 1);
        c.reply(WeekSummary.summarise(entries, c.tamil()));
    }

    private static long[] range(String when) {
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        long today = day.getTimeInMillis();
        String w = when == null ? "" : when;
        if (w.contains("yesterday")) return new long[]{today - 86_400_000L, today};
        if (w.contains("today")) return new long[]{today, today + 86_400_000L};
        if (w.contains("month")) return new long[]{today - 30 * 86_400_000L, today + 86_400_000L};
        return new long[]{today - 6 * 86_400_000L, today + 86_400_000L};
    }
}
