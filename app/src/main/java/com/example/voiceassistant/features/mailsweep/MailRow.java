package com.example.voiceassistant.features.mailsweep;

import com.example.voiceassistant.assist.EmailDates;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One inbox row as the sweep sees it: who, subject, snippet, when. {@link #fromMe} is Gmail's "Ravi, me 3" (the owner wrote last,
 * so nothing is waiting). {@link #unread} is null when the app's list did not say (the accessibility rows carry no unread flag yet).
 */
public final class MailRow {
    private static final Pattern THREAD_COUNT = Pattern.compile("\\s*\\(?(\\d{1,3})\\)?$");
    private static final Pattern DRAFT = Pattern.compile("(?i)^(?:draft|drafts)\\b.*");
    static final long DAY_MS = 24L * 3_600_000L;

    public final String sender;
    public final String subject;
    public final String snippet;
    public final String date;
    /** Days ago from the date label (0 = today), -1 when the label is not a date. */
    public final int ageDays;
    public final boolean fromMe;
    public final Boolean unread;

    public MailRow(String sender, String subject, String snippet, String date, int ageDays, boolean fromMe, Boolean unread) {
        this.sender = sender == null ? "" : sender;
        this.subject = subject == null ? "" : subject;
        this.snippet = snippet == null ? "" : snippet;
        this.date = date == null ? "" : date;
        this.ageDays = ageDays;
        this.fromMe = fromMe;
        this.unread = unread;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[\\u200e\\u200f]", "").replaceAll("\\s+", " ").trim();
    }

    /** A row from the raw texts; null for an empty row or a draft. */
    public static MailRow of(String rawSender, String date, String subject, String snippet, Boolean unread, Calendar today) {
        String s = clean(rawSender);
        String subj = clean(subject);
        if (s.isEmpty() && subj.isEmpty()) return null;
        if (DRAFT.matcher(s).matches()) return null;
        Matcher c = THREAD_COUNT.matcher(s);
        if (c.find() && c.start() > 0) s = s.substring(0, c.start()).trim();
        String[] people = s.split("\\s*,\\s*");
        String last = people[people.length - 1].trim();
        boolean fromMe = last.equalsIgnoreCase("me") || last.equalsIgnoreCase("you");
        String who = s;
        for (String p : people) {
            String t = p.trim();
            if (!t.isEmpty() && !t.equalsIgnoreCase("me") && !t.equalsIgnoreCase("you")) {
                who = t;
                break;
            }
        }
        int age = today == null ? -1 : EmailDates.daysAgo(clean(date), today);
        return new MailRow(who, subj, clean(snippet), clean(date), age, fromMe, unread);
    }

    /** Estimated arrival time: now for today's mail, else that many days back (the list only gives a day). */
    public long estimatedTime(long now) {
        return ageDays <= 0 ? now : now - ageDays * DAY_MS;
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** True when a saved record's sender and subject are this row's (the notification and the list word them a little differently). */
    boolean sameMail(String recSender, String recSubject, String recText) {
        String subj = norm(subject);
        String rs = norm(recSubject);
        boolean subjectOk;
        if (!subj.isEmpty() && !rs.isEmpty()) {
            subjectOk = subj.equals(rs) || subj.length() >= 8 && rs.length() >= 8 && (subj.startsWith(rs) || rs.startsWith(subj));
        } else if (subj.isEmpty() && rs.isEmpty()) {
            subjectOk = !norm(snippet).isEmpty() && norm(snippet).equals(norm(recText));
        } else {
            subjectOk = false;
        }
        return subjectOk && sameSender(recSender);
    }

    private boolean sameSender(String other) {
        String a = norm(sender);
        String b = norm(other);
        if (a.isEmpty() || b.isEmpty()) return true;
        if (a.equals(b) || a.contains(b) || b.contains(a)) return true;
        String fa = a.split(" ")[0];
        String fb = b.split(" ")[0];
        return fa.length() >= 3 && fa.equals(fb);
    }
}
