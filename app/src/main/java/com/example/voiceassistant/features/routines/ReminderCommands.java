package com.example.voiceassistant.features.routines;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure logic for "what are my reminders", "cancel the BP tablet reminder", "delete all reminders"
 * and the hourly time announcements: phrase classification, picking the reminder the user meant,
 * and the spoken summaries.
 */
public final class ReminderCommands {
    private ReminderCommands() {}

    public enum Action { NONE, LIST, CANCEL, CANCEL_ALL, HOURLY_ON, HOURLY_OFF }

    /** One reminder of either kind, as shown to the user. */
    public static final class Item {
        public final boolean recurring;
        public final int id;
        public final String text;
        /** Hour/minute it rings at, -1 when unknown (interval without start). */
        public final int hour;
        public final int minute;
        /** Next ring, for sorting. */
        public final long next;
        /** "every day at 8 AM" / "today at 6 PM" (English) and the Tamil form. */
        public final String when;
        public final String whenTamil;

        public Item(boolean recurring, int id, String text, int hour, int minute, long next,
                    String when, String whenTamil) {
            this.recurring = recurring;
            this.id = id;
            this.text = text == null ? "" : text;
            this.hour = hour;
            this.minute = minute;
            this.next = next;
            this.when = when;
            this.whenTamil = whenTamil;
        }
    }

    private static final Pattern REMINDER_WORD = Pattern.compile("\\breminders?\\b");
    private static final Pattern CANCEL_VERB = Pattern.compile(
            "\\b(?:cancel|delete|remove|clear|erase|stop|turn off|switch off|get rid of|discard|drop)\\b");
    private static final Pattern STOP_REMINDING = Pattern.compile(
            "\\b(?:stop|quit)\\s+reminding\\s+me\\b|\\b(?:don't|dont|do not|no need to|never)\\s+remind\\s+me\\b|\\bno more reminders?\\b");
    private static final Pattern LIST = Pattern.compile(
            "\\b(?:what|which|list|show|read|tell|check|any|how many|all)\\b.*\\breminders?\\b"
                    + "|^(?:my\\s+)?reminders(?:\\s+list)?$|^my\\s+reminder$|\\breminders?\\s+(?:list|do i have|i have|for today|today|set)\\b"
                    + "|\\b(?:do i have|have i got|have i set|did i set)\\b.*\\breminders?\\b");
    private static final Pattern SET_VERB = Pattern.compile(
            "\\b(?:set|create|add|make|new|remind me|put)\\b");
    private static final Pattern ALL = Pattern.compile("\\b(?:all|every|each|everything)\\b");

    private static final Pattern HOURLY_SUBJECT = Pattern.compile(
            "\\b(?:hourly|every hour|each hour|on the hour|every one hour)\\b");
    private static final Pattern TIME_WORD = Pattern.compile(
            "\\b(?:time|announcements?|announcing|announce|chimes?|chiming|chime)\\b");
    private static final Pattern HOURLY_OFF = Pattern.compile(
            "\\b(?:stop|disable|turn off|switch off|cancel|no more|don't|dont|do not|quit|end)\\b");
    private static final Pattern HOURLY_ON = Pattern.compile(
            "\\b(?:announce|tell|say|speak|call out|read out|start|enable|turn on|switch on|remind|give|update)\\b");

    /** What the command asks for; NONE for anything else (e.g. setting a one-time reminder). */
    private static final Pattern WORD_QUESTION = Pattern.compile(
            "\\b(?:meaning|define|definition|spell|spelling|synonyms?|antonyms?|translate|pronounce|pronunciation)\\b");

    public static Action classify(String command) {
        if (command == null) return Action.NONE;
        String c = command.toLowerCase(Locale.ROOT).trim();
        // "what is the meaning of reminder" / "translate reminder to tamil" are word questions.
        if (WORD_QUESTION.matcher(c).find()) return Action.NONE;

        if (HOURLY_SUBJECT.matcher(c).find() && TIME_WORD.matcher(c).find()
                && !Pattern.compile("\\bremind me\\b").matcher(c).find()) {
            if (HOURLY_OFF.matcher(c).find()) return Action.HOURLY_OFF;
            if (HOURLY_ON.matcher(c).find() || c.startsWith("hourly")) return Action.HOURLY_ON;
        }
        // Needs "hourly"/"time" so "stop announcements" stays with the notification reader.
        if (Pattern.compile("\\b(?:stop|disable|turn off|cancel)\\s+(?:the\\s+)?(?:hourly\\s+(?:time\\s+)?|time\\s+)(?:announcements?|chimes?)\\b"
                + "|\\b(?:stop|disable|turn off|cancel)\\s+announcing\\s+the\\s+time\\b").matcher(c).find()) {
            return Action.HOURLY_OFF;
        }

        if (STOP_REMINDING.matcher(c).find()) return Action.CANCEL;
        if (!REMINDER_WORD.matcher(c).find()) return Action.NONE;
        Matcher cancel = CANCEL_VERB.matcher(c);
        Matcher set = SET_VERB.matcher(c);
        // "set a reminder to clear the table" sets one: a set verb before the cancel verb wins.
        if (cancel.find() && !(set.find() && set.start() < cancel.start())) {
            String q = cancelQuery(c);
            boolean plural = Pattern.compile("\\breminders\\b").matcher(c).find();
            if (ALL.matcher(c).find() && q.isEmpty() || plural && q.isEmpty()) return Action.CANCEL_ALL;
            if (Pattern.compile("\\ball\\s+(?:my\\s+|the\\s+)?reminders\\b").matcher(c).find()) return Action.CANCEL_ALL;
            return Action.CANCEL;
        }
        if (LIST.matcher(c).find()) {
            // "remind me to check what's pending" or "set a reminder" is not a listing request.
            if (SET_VERB.matcher(c).find() && !Pattern.compile("\\b(?:what|which|list|show|read|any|how many)\\b").matcher(c).find()) {
                return Action.NONE;
            }
            if (Pattern.compile("\\bremind me\\b").matcher(c).find()) return Action.NONE;
            return Action.LIST;
        }
        return Action.NONE;
    }

    private static final Set<String> QUERY_STOP = new HashSet<>(java.util.Arrays.asList(
            "cancel", "delete", "remove", "clear", "erase", "stop", "turn", "switch", "off", "get", "rid", "of",
            "discard", "drop", "reminder", "reminders", "reminding", "remind", "me", "the", "my", "a", "an",
            "for", "about", "to", "that", "which", "is", "please", "jarvis", "can", "you", "could", "dont",
            "don't", "do", "not", "no", "more", "need", "never", "quit", "set", "i", "one", "it", "this",
            "called", "named", "saying", "says", "with", "text", "and", "anymore", "any", "longer", "now", "all"));

    /**
     * "Cancel the reminder to drink water" names one of the user's own reminders: that one is meant,
     * not a feature with a similar name (water reminders, eye breaks).
     */
    public static boolean cancelsOneOf(String command, List<Item> items) {
        if (items == null || items.isEmpty() || classify(command) != Action.CANCEL) return false;
        String query = cancelQuery(command);
        return !query.isEmpty() && !match(items, query).isEmpty();
    }

    /** The words that identify which reminder to cancel ("cancel the bp tablet reminder" -> "bp tablet"). */
    public static String cancelQuery(String command) {
        String c = command.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9:' ]", " ");
        StringBuilder sb = new StringBuilder();
        for (String w : c.trim().split("\\s+")) {
            if (w.isEmpty() || QUERY_STOP.contains(w)) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
        }
        return sb.toString().trim();
    }

    /**
     * The reminders the query most likely means. An empty query returns everything. A clock time in
     * the query ("the 6 pm reminder") filters by time as well.
     */
    public static List<Item> match(List<Item> items, String query) {
        List<Item> out = new ArrayList<>();
        if (query == null || query.trim().isEmpty()) {
            out.addAll(items);
            return out;
        }
        String q = query;
        int[] clock = RecurrenceParser.clock(q);
        if (clock != null) {
            q = q.replaceAll("\\b(?:at\\s+)?\\d{1,2}(?:[:.\\s]\\d{2})?\\s*(?:[ap]\\.?\\s?m\\b|o'?clock\\b)?", " ");
        }
        List<String> qWords = words(q);
        // Generic leftovers ("daily", "every day") should not count as content words.
        qWords.removeAll(java.util.Arrays.asList("daily", "every", "day", "weekly", "monthly", "recurring",
                "repeating", "hourly", "today", "tomorrow", "pm", "am", "morning", "evening", "night", "at", "on"));
        double best = 0;
        for (Item it : items) {
            if (clock != null && !(it.hour == clock[0] && it.minute == clock[1])) continue;
            double score = qWords.isEmpty() ? 1 : score(qWords, words(it.text));
            if (score <= 0) continue;
            if (score > best + 1e-9) {
                best = score;
                out.clear();
            }
            if (Math.abs(score - best) < 1e-9) out.add(it);
        }
        if (best < 0.5) out.clear();
        return out;
    }

    private static double score(List<String> query, List<String> text) {
        int found = 0;
        for (String q : query) {
            for (String t : text) {
                if (t.equals(q) || sameStem(q, t)) {
                    found++;
                    break;
                }
            }
        }
        return (double) found / query.size();
    }

    /** "tablets"/"tablet", "pills"/"pill", "calling"/"call". */
    static boolean sameStem(String a, String b) {
        if (a.length() < 3 || b.length() < 3) return false;
        String s = a.length() <= b.length() ? a : b;
        String l = a.length() <= b.length() ? b : a;
        return l.startsWith(s) && l.length() - s.length() <= 3;
    }

    private static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        for (String w : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\u0B80-\\u0BFF ]", " ").trim().split("\\s+")) {
            if (!w.isEmpty() && !QUERY_STOP.contains(w) && !w.equals("your")) out.add(w);
        }
        return out;
    }

    private static final String[] ORDINALS = {"first", "second", "third", "fourth", "fifth", "sixth"};

    /**
     * Which of the read-out options the user picked: a 0-based index, -2 for "all"/"both", or -1
     * when the reply names none.
     */
    public static int choice(String reply, int count) {
        String r = reply.toLowerCase(Locale.ROOT);
        if (Pattern.compile("\\b(?:both|all|everything|all of them)\\b").matcher(r).find()) return -2;
        if (Pattern.compile("\\blast\\b").matcher(r).find()) return count - 1;
        for (int i = 0; i < ORDINALS.length && i < count; i++) {
            if (Pattern.compile("\\b(?:" + ORDINALS[i] + "|" + (i + 1) + "(?:st|nd|rd|th)?)\\b").matcher(r).find()) return i;
        }
        String[] numbers = {"one", "two", "three", "four", "five", "six"};
        for (int i = 0; i < numbers.length && i < count; i++) {
            if (Pattern.compile("\\b(?:number|no)\\s+" + numbers[i] + "\\b|^" + numbers[i] + "$").matcher(r.trim()).find()) return i;
        }
        return -1;
    }

    private static final Pattern KEEP = Pattern.compile(
            "\\b(?:no|nope|don't|dont|do not|keep|leave|not that|wait|never mind)\\b|வேண்டாம்|வேணாம்|இல்லை|இல்ல");
    private static final Pattern AGREE = Pattern.compile(
            "\\b(?:yes|yeah|yep|yup|ok|okay|sure|go ahead|do it|please do|cancel|delete|remove|clear|confirm|correct|right)\\b"
                    + "|ஆம்|ஆமா|சரி|ஓகே|பண்ணு|செய்|அழி|நீக்கு");

    /** "yes", "cancel it", "delete them" in reply to "shall I cancel ...?" (the app's isNo counts "cancel" as no). */
    public static boolean isDeleteYes(String reply) {
        return reply != null && !KEEP.matcher(reply.toLowerCase(Locale.ROOT)).find()
                && AGREE.matcher(reply.toLowerCase(Locale.ROOT)).find();
    }

    public static boolean isDeleteNo(String reply) {
        return reply != null && KEEP.matcher(reply.toLowerCase(Locale.ROOT)).find();
    }

    // ------------------------------------------------------------------ speech

    /** Items sorted by their next ring. */
    public static List<Item> sorted(List<Item> items) {
        List<Item> out = new ArrayList<>(items);
        Collections.sort(out, (a, b) -> Long.compare(a.next, b.next));
        return out;
    }

    /** "Take your BP tablet, every day at 8 AM" */
    public static String line(Item it, boolean tamil, String tamilText) {
        if (tamil) return (tamilText != null && !tamilText.isEmpty() ? tamilText : it.text) + ", " + it.whenTamil;
        return capitalize(RecurrenceParser.forSpeech(it.text)) + ", " + it.when;
    }

    /** The spoken list; {@code tamilTexts} may be null (English task texts are used). */
    public static String listSpeech(List<Item> items, boolean hourlyOn, boolean tamil, List<String> tamilTexts) {
        StringBuilder sb = new StringBuilder();
        int max = 6;
        if (items.isEmpty()) {
            sb.append(tamil ? "உங்களுக்கு எந்த நினைவூட்டலும் இல்லை." : "You have no reminders.");
        } else {
            if (tamil) {
                sb.append("உங்களுக்கு ").append(items.size()).append(" நினைவூட்டல்")
                        .append(items.size() == 1 ? " உள்ளது. " : "கள் உள்ளன. ");
            } else {
                sb.append("You have ").append(items.size()).append(items.size() == 1 ? " reminder. " : " reminders. ");
            }
            for (int i = 0; i < items.size() && i < max; i++) {
                String ta = tamilTexts != null && i < tamilTexts.size() ? tamilTexts.get(i) : null;
                sb.append(line(items.get(i), tamil, ta)).append(". ");
            }
            if (items.size() > max) {
                int more = items.size() - max;
                sb.append(tamil ? "இன்னும் " + more + " உள்ளன. " : "And " + more + " more. ");
            }
        }
        if (hourlyOn) {
            sb.append(tamil ? " ஒவ்வொரு மணி நேர அறிவிப்பும் இயக்கத்தில் உள்ளது." : " Hourly time announcements are on.");
        }
        return sb.toString().trim();
    }

    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    /** "today at 6 PM", "tomorrow at 7:30 AM", "on 3 November at 9 AM" for a one-time reminder. */
    public static String oneTimeWhen(long at, long now, TimeZone tz, boolean tamil) {
        Calendar a = Calendar.getInstance(tz);
        a.setTimeInMillis(at);
        Calendar n = Calendar.getInstance(tz);
        n.setTimeInMillis(now);
        int h = a.get(Calendar.HOUR_OF_DAY), m = a.get(Calendar.MINUTE);
        long days = dayIndex(a) - dayIndex(n);
        if (tamil) {
            String time = Recurrence.timeTa(h, m) + "க்கு";
            if (days == 0) return "இன்று " + time;
            if (days == 1) return "நாளை " + time;
            return MONTHS_TA[a.get(Calendar.MONTH)] + " " + a.get(Calendar.DAY_OF_MONTH) + " அன்று " + time;
        }
        String time = "at " + Recurrence.timeEn(h, m);
        if (days == 0) return "today " + time;
        if (days == 1) return "tomorrow " + time;
        return "on " + a.get(Calendar.DAY_OF_MONTH) + " " + MONTHS_EN[a.get(Calendar.MONTH)] + " " + time;
    }

    private static long dayIndex(Calendar c) {
        return c.get(Calendar.YEAR) * 400L + c.get(Calendar.DAY_OF_YEAR);
    }

    public static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ------------------------------------------------------------------ hourly announcements

    public static final int HOURLY_FIRST = 7;
    public static final int HOURLY_LAST = 22;

    /** Whether the hour (0-23) is announced: 7 AM to 10 PM. */
    public static boolean isAnnouncedHour(int hour) {
        return hour >= HOURLY_FIRST && hour <= HOURLY_LAST;
    }

    /** The next top of the hour inside 7 AM - 10 PM, strictly after {@code now}. */
    public static long nextAnnouncement(long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 26; i++) {
            c.add(Calendar.HOUR_OF_DAY, 1);
            if (isAnnouncedHour(c.get(Calendar.HOUR_OF_DAY))) return c.getTimeInMillis();
        }
        return -1;
    }

    /** The hour a slightly late alarm belongs to (an alarm at 15:00:40 is the 3 PM chime). */
    public static int announcedHour(long firedAt, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(firedAt + 10 * 60_000L);
        return c.get(Calendar.HOUR_OF_DAY);
    }

    /** "It's 3 PM." */
    public static String hourlySpeech(int hour, boolean tamil) {
        if (tamil) {
            String part = hour < 12 ? "காலை" : hour < 16 ? "மதியம்" : hour < 19 ? "மாலை" : "இரவு";
            int h12 = hour % 12 == 0 ? 12 : hour % 12;
            return "இப்போது " + part + " " + h12 + " மணி.";
        }
        if (hour == 12) return "It's 12 noon.";
        return "It's " + Recurrence.timeEn(hour, 0) + ".";
    }
}
