package com.example.voiceassistant.features.world;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a Google News RSS feed (item title, link, pubDate, source). Pure Java. */
public final class WorldRss {
    private WorldRss() {}

    private static final Pattern ITEM = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL);
    private static final Pattern TITLE = Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern LINK = Pattern.compile("<link>(.*?)</link>", Pattern.DOTALL);
    private static final Pattern DATE = Pattern.compile("<pubDate>(.*?)</pubDate>", Pattern.DOTALL);
    private static final Pattern SOURCE = Pattern.compile("<source[^>]*>(.*?)</source>", Pattern.DOTALL);
    /** Site names and section pages that Google lists as if they were stories ("Latest News, India News, Videos & Photos"). */
    private static final Pattern JUNK = Pattern.compile("(?i)\\blatest news\\b|videos? (?:&|and) photos|\\blive tv\\b|\\be-?paper\\b|^home\\b.*\\bnews$");
    private static final Pattern NUMERIC = Pattern.compile("&#(x?)([0-9a-fA-F]+);");

    /** Up to {@code max} items; items without a usable title are skipped. */
    public static List<WorldItem> parse(String xml, String feed, long fetchedAt, int max) {
        List<WorldItem> out = new ArrayList<>();
        if (xml == null) return out;
        Matcher m = ITEM.matcher(xml);
        while (m.find() && out.size() < max) {
            String body = m.group(1);
            String title = unescape(first(TITLE, body));
            String source = unescape(first(SOURCE, body));
            title = stripPublisher(title, source);
            if (title.length() < 12 || title.split("\\s+").length < 3 || JUNK.matcher(title).find()) continue;
            WorldItem it = new WorldItem(title, unescape(first(LINK, body)), source, parseDate(first(DATE, body)), feed);
            it.fetchedMillis = fetchedAt;
            out.add(it);
        }
        return out;
    }

    private static String first(Pattern p, String body) {
        Matcher m = p.matcher(body);
        return m.find() ? m.group(1).replace("<![CDATA[", "").replace("]]>", "").trim() : "";
    }

    /** Removes the trailing " - Publisher" Google adds to every title. */
    static String stripPublisher(String title, String source) {
        String t = title == null ? "" : title.trim();
        if (!source.isEmpty() && t.endsWith(" - " + source)) return stripLiveTags(t.substring(0, t.length() - source.length() - 3).trim());
        return stripLiveTags(t.replaceAll("\\s+[-–|]\\s+[^-–|]{2,60}$", "").trim());
    }

    /** "LIVE! X", "Live Updates: X", "BREAKING: X", "X Live: Y", "X | LIVE", "X (Live)" -> just the news. A plain word "live" stays. */
    static String stripLiveTags(String title) {
        if (title == null) return "";
        try {
            String t = title.trim();
            String prev;
            do {
                prev = t;
                t = t.replaceFirst("(?i)^(?:live(?:\\s+(?:updates?|news|blog|coverage|score))?|breaking(?:\\s+news)?|just\\s+in|watch|video)\\s*[!:|\\-–]+\\s*", "");
            } while (!t.equals(prev));
            t = t.replaceAll("(?i)\\s+live(?:\\s+(?:updates?|blog|coverage|score))?\\s*[:|]\\s*", ": ");
            t = t.replaceAll("(?i)\\s*[|\\-–]\\s*live(?:\\s+(?:updates?|blog|coverage))?\\s*$", "");
            t = t.replaceAll("(?i)\\s*[(\\[]\\s*live(?:\\s+updates?)?\\s*[)\\]]", "");
            t = t.replaceAll("\\s+", " ").trim();
            return t.isEmpty() ? title.trim() : t;
        } catch (RuntimeException e) {
            return title.trim();
        }
    }

    /** RFC 1123 date as in "Tue, 01 Dec 2026 08:06:02 GMT"; 0 when it cannot be read. */
    static long parseDate(String s) {
        if (s == null || s.isEmpty()) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH);
            f.setTimeZone(TimeZone.getTimeZone("GMT"));
            Date d = f.parse(s.trim());
            return d == null ? 0 : d.getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    static String unescape(String s) {
        if (s == null) return "";
        String r = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&nbsp;", " ").replace("&amp;", "&");
        Matcher m = NUMERIC.matcher(r);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String rep = m.group(0);
            try {
                int cp = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
                rep = new String(Character.toChars(cp));
            } catch (RuntimeException ignored) {
                // keep the entity as it was
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString().replaceAll("\\s+", " ").trim();
    }
}
