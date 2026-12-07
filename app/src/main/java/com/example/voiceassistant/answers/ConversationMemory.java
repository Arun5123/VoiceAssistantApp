package com.example.voiceassistant.answers;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers the last request for a couple of minutes so a short follow-up about a different day
 * makes sense: "what's the weather tomorrow" then "and the next day?" becomes "what's the weather
 * on Wednesday"; "what's on my calendar on friday" then "what about saturday?". Subject
 * follow-ups ("and kerala?") are {@link QueryRewriter}'s job.
 */
public final class ConversationMemory {
    static final long WINDOW_MS = 2 * 60_000L;

    /** Day phrases a request can carry. Longest first so "day after tomorrow" wins over "tomorrow". */
    private static final String DAY = "(?:the )?day after tomorrow|tomorrow|today|tonight|yesterday|this weekend|"
            + "(?:on |this |next |coming )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)|"
            + "(?:on )?\\d{1,2}(?:st|nd|rd|th)? (?:of )?(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*";
    private static final Pattern DAY_IN = Pattern.compile("\\b(" + DAY + ")\\b");
    /** A whole utterance that only names another day: "and the next day?", "what about friday". */
    private static final Pattern FOLLOW_UP = Pattern.compile(
            "^(?:and|what about|how about|and what about|and for|also|then)?\\s*(?:for |on )?(?:the )?"
                    + "(next day|following day|day after(?: that)?|day before(?: that)?|previous day|" + DAY + ")\\s*$");
    /** Requests where a day makes sense; others ("call ravi") aren't continued with a day. */
    private static final Pattern DATED = Pattern.compile(
            "\\b(weather|rain|forecast|temperature|calendar|schedule|meetings?|events?|agenda|news|rahu ?kalam|"
                    + "yamagandam|sunrise|sunset|holiday|panchang|tamil date|reminders?|plan|busy|free)\\b");

    private String lastCommand;
    private LocalDate lastDay;
    private long at;

    /** Call after a request was handled ({@code command} lower-case English, as routed). */
    public synchronized void remember(String command, LocalDate today, long now) {
        if (command == null || !DATED.matcher(command).find()) return;
        Matcher d = DAY_IN.matcher(command);
        LocalDate day = d.find() ? resolve(d.group(1), today, today) : today;
        // "31 november" isn't a day: talk about today rather than crash on "and the next day?".
        lastDay = day != null ? day : today;
        lastCommand = command;
        at = now;
    }

    /** The full request a day follow-up stands for, or null when it isn't one (or memory is stale). */
    public synchronized String resolve(String followUp, LocalDate today, long now) {
        if (lastCommand == null || now - at > WINDOW_MS || followUp == null) return null;
        Matcher m = FOLLOW_UP.matcher(followUp.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]", ""));
        if (!m.matches()) return null;
        LocalDate day = resolve(m.group(1), lastDay, today);
        if (day == null) return null;
        String phrase = phrase(day, today);
        Matcher d = DAY_IN.matcher(lastCommand);
        String rewritten = d.find() ? lastCommand.substring(0, d.start()) + phrase + lastCommand.substring(d.end())
                : lastCommand + " " + phrase;
        return rewritten.replaceAll("\\s+", " ").replace(" on on ", " on ").trim();
    }

    /** A spoken day, relative to the day being talked about ({@code base}) or to today. */
    static LocalDate resolve(String spoken, LocalDate base, LocalDate today) {
        String s = spoken.replaceFirst("^(?:on|this|coming|the) ", "").trim();
        switch (s) {
            case "next day": case "following day": case "day after": case "day after that": return base.plusDays(1);
            case "day before": case "day before that": case "previous day": return base.minusDays(1);
            case "today": case "tonight": return today;
            case "tomorrow": return today.plusDays(1);
            case "day after tomorrow": return today.plusDays(2);
            case "yesterday": return today.minusDays(1);
            case "weekend": case "this weekend": return today.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
            default: break;
        }
        boolean next = spoken.startsWith("next ");
        for (DayOfWeek w : DayOfWeek.values()) {
            if (s.endsWith(w.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT))) {
                LocalDate d = today.with(java.time.temporal.TemporalAdjusters.nextOrSame(w));
                return next && !d.isAfter(today.plusDays(6)) && d.equals(today) ? d.plusWeeks(1) : d;
            }
        }
        Matcher dm = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)? (?:of )?([a-z]{3})").matcher(s);
        if (dm.find()) {
            String[] months = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};
            for (int i = 0; i < 12; i++) {
                if (months[i].equals(dm.group(2))) {
                    try {
                        LocalDate d = LocalDate.of(today.getYear(), i + 1, Integer.parseInt(dm.group(1)));
                        return d.isBefore(today) ? d.plusYears(1) : d;
                    } catch (java.time.DateTimeException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /** How the router understands a day: "today", "tomorrow", or "on 4 november". */
    static String phrase(LocalDate day, LocalDate today) {
        if (day.equals(today)) return "today";
        if (day.equals(today.plusDays(1))) return "tomorrow";
        if (day.equals(today.minusDays(1))) return "yesterday";
        return "on " + day.getDayOfMonth() + " " + day.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT);
    }
}
