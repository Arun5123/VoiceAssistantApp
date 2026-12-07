package com.example.voiceassistant.features.devkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reading the keyless services' answers (Stack Exchange, Statuspage). Pure Java, never throws on odd input. */
public final class OnlineParse {
    private OnlineParse() {}

    // ------------------------------------------------------------------ Stack Exchange

    public static final class Question {
        public final long id;
        public final long acceptedAnswerId;
        public final String title;
        public final int score;

        Question(long id, long acceptedAnswerId, String title, int score) {
            this.id = id;
            this.acceptedAnswerId = acceptedAnswerId;
            this.title = title;
            this.score = score;
        }
    }

    /** The first search hit that has an accepted answer, or null. */
    public static Question firstQuestion(String json) {
        if (json == null) return null;
        int items = json.indexOf("\"items\"");
        if (items < 0) return null;
        // each item starts with {"tags" or {"owner" or {"is_answered": cut the text at the second item
        Matcher accepted = Pattern.compile("\"accepted_answer_id\"\\s*:\\s*(\\d+)").matcher(json);
        if (!accepted.find(items)) return null;
        int end = json.length();
        Matcher next = Pattern.compile("\"accepted_answer_id\"\\s*:\\s*(\\d+)").matcher(json);
        if (next.find(accepted.end())) end = next.start();
        Matcher item = Pattern.compile("\\{\"(?:tags|owner)\"").matcher(json);
        if (item.find(accepted.end()) && item.start() < end) end = item.start();
        // the first item's fields can sit before or after its accepted_answer_id: use the span from the item start to the next item's start
        String slice = json.substring(items, Math.min(json.length(), end));
        String id = MiniJson.literal(slice, "question_id");
        String title = MiniJson.string(slice, "title");
        String score = MiniJson.literal(slice, "score");
        if (id == null || title == null) return null;
        try {
            return new Question(Long.parseLong(id), Long.parseLong(accepted.group(1)), unescapeHtml(title), score == null ? 0 : Integer.parseInt(score));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static final class Answer {
        public final String html;
        public final int score;

        Answer(String html, int score) {
            this.html = html;
            this.score = score;
        }
    }

    public static Answer answer(String json) {
        String body = MiniJson.string(json, "body");
        if (body == null || body.trim().isEmpty()) return null;
        String score = MiniJson.literal(json, "score");
        int s = 0;
        try {
            if (score != null) s = Integer.parseInt(score);
        } catch (NumberFormatException ignored) {
            // no score
        }
        return new Answer(body, s);
    }

    public static String unescapeHtml(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
                .replace("&nbsp;", " ").replace("&amp;", "&");
    }

    private static final Pattern PRE = Pattern.compile("(?s)<pre[^>]*>(.*?)</pre>");

    /** The first code block of an answer as plain text, or "" (trimmed to 600 characters). */
    public static String firstCode(String html) {
        Matcher m = PRE.matcher(html);
        if (!m.find()) return "";
        String code = unescapeHtml(m.group(1).replaceAll("(?s)<[^>]+>", "")).trim();
        return code.length() > 600 ? code.substring(0, 600) : code;
    }

    /** The spoken part of an answer: its prose without code, about two sentences or {@code max} characters. */
    public static String prose(String html, int max) {
        String t = PRE.matcher(html).replaceAll(" ");
        t = t.replaceAll("(?s)<h[1-6][^>]*>.*?</h[1-6]>", " ");
        t = t.replaceAll("(?s)<code>(.*?)</code>", "$1").replaceAll("(?s)<[^>]+>", " ");
        t = unescapeHtml(t).replaceAll("\\s+", " ").trim();
        if (t.length() <= max) return t;
        // stop at the last sentence end before max
        int cut = Math.max(t.lastIndexOf(". ", max), t.lastIndexOf("? ", max));
        if (cut < 60) cut = t.lastIndexOf(' ', max);
        return (cut < 0 ? t.substring(0, max) : t.substring(0, cut + (t.charAt(cut) == '.' || t.charAt(cut) == '?' ? 1 : 0))).trim();
    }

    // ------------------------------------------------------------------ Statuspage

    public static final class Status {
        public final String description;
        public final String indicator;
        public final List<String> incidents;
        public final List<String> components;

        Status(String description, String indicator, List<String> incidents, List<String> components) {
            this.description = description;
            this.indicator = indicator;
            this.incidents = incidents;
            this.components = components;
        }

        public boolean allGood() {
            return "none".equals(indicator) && incidents.isEmpty();
        }
    }

    private static final Pattern INCIDENT = Pattern.compile("\"name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*,\\s*\"status\"\\s*:\\s*\"(investigating|identified|monitoring)\"");
    private static final Pattern COMPONENT = Pattern.compile("\"name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*,\\s*\"status\"\\s*:\\s*\"(degraded_performance|partial_outage|major_outage)\"");

    /** From a Statuspage /api/v2/summary.json; null when it is not one. */
    public static Status status(String json) {
        if (json == null) return null;
        // "status":{"indicator":..,"description":..} is the page's own status; components also have a "status" (a string)
        Matcher own = Pattern.compile("\"status\"\\s*:\\s*\\{").matcher(json);
        if (!own.find()) return null;
        String description = MiniJson.string(json, "description", own.end());
        String indicator = MiniJson.string(json, "indicator", own.end());
        if (description == null || indicator == null) return null;
        List<String> incidents = new ArrayList<>();
        Matcher m = INCIDENT.matcher(json);
        while (m.find() && incidents.size() < 3) {
            String name = MiniJson.string("{\"n\":\"" + m.group(1) + "\"}", "n");
            if (name != null && !incidents.contains(name)) incidents.add(name);
        }
        List<String> components = new ArrayList<>();
        m = COMPONENT.matcher(json);
        while (m.find() && components.size() < 3) {
            String name = MiniJson.string("{\"n\":\"" + m.group(1) + "\"}", "n");
            if (name != null && !components.contains(name)) components.add(name);
        }
        return new Status(description, indicator, incidents, components);
    }

    private static final Map<String, String[]> HOSTS = new LinkedHashMap<>();

    private static void host(String host, String label, String... names) {
        String[] v = {host, label};
        for (String n : names) HOSTS.put(n, v);
    }

    static {
        host("www.githubstatus.com", "GitHub", "github", "git hub");
        host("status.npmjs.org", "npm", "npm");
        host("www.cloudflarestatus.com", "Cloudflare", "cloudflare");
        host("www.dockerstatus.com", "Docker", "docker", "docker hub");
        host("status.atlassian.com", "Atlassian (Jira, Bitbucket, Confluence)", "jira", "bitbucket", "atlassian");
        host("www.vercel-status.com", "Vercel", "vercel");
        host("www.netlifystatus.com", "Netlify", "netlify");
        host("status.python.org", "the Python infrastructure, which includes PyPI", "pypi", "python package index");
        host("discordstatus.com", "Discord", "discord");
    }

    /** {host, label} for a service name, or null for a service that has no keyless status feed. */
    public static String[] statusHost(String service) {
        return HOSTS.get(service.toLowerCase(Locale.ROOT).trim());
    }

    public static Say statusSay(String label, Status s) {
        if (s.allGood()) {
            return new Say(label + " reports: " + s.description + ". Nothing is broken right now.",
                    label + " நிலை: " + s.description + ". இப்போது எதுவும் பழுதாகவில்லை.");
        }
        String en = label + " reports: " + s.description + ".";
        String ta = label + " நிலை: " + s.description + ".";
        if (!s.incidents.isEmpty()) {
            en += " Open " + (s.incidents.size() == 1 ? "incident: " : "incidents: ") + WorkLog.join(s.incidents, false) + ".";
            ta += " திறந்த சம்பவங்கள்: " + WorkLog.join(s.incidents, true) + ".";
        } else if (!s.components.isEmpty()) {
            en += " Affected: " + WorkLog.join(s.components, false) + ".";
            ta += " பாதிக்கப்பட்டவை: " + WorkLog.join(s.components, true) + ".";
        }
        return new Say(en, ta);
    }
}
