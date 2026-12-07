package com.example.voiceassistant.assist;

import android.content.Context;

import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The accounts signed in to Gmail or Outlook, for reading and sending mail from the right one.
 * Users can name the account in the request ("check my office mail", "send it from
 * arun@gmail.com", "email Ravi using my personal account") or pick it when asked ("the second
 * one", "the work one", "arun at gmail").
 */
public final class MailAccounts {
    private MailAccounts() {}

    private static final String PREFS = "JarvisMailAccounts";

    /** "arun at gmail dot com" / "arun@gmail.com" said after from/using/with/via/through/on. */
    private static final Pattern ADDRESS_HINT = Pattern.compile(
            "(?i)\\b(?:from|using|with|via|through|on|in)\\s+(?:my\\s+|the\\s+)?([a-z0-9._%+-]+(?:@| at )[a-z0-9-]+(?:(?:\\.| dot )[a-z]{2,})+)");
    /** "from my office account", "using my work mail", "in my personal gmail", "college id". */
    private static final Pattern WORD_HINT = Pattern.compile(
            "(?i)\\b(?:from|using|with|via|through|on|in|check|read|open)\\s+(?:my\\s+|the\\s+)?([a-z0-9.]+(?:\\s+[a-z0-9.]+)?)\\s+"
                    + "(?:gmail\\s+|outlook\\s+)?(?:account|mail|email|e-mail|id|inbox|address)\\b");
    /** Words that are not an account name ("check my email", "send an email"). */
    private static final List<String> NOT_NAMES = Arrays.asList("gmail", "outlook", "an", "a", "new", "the", "my", "this",
            "that", "unread", "latest", "recent", "all", "your", "email", "mail", "today's", "todays", "important", "last");

    /** The account the user named in a request, or "" ("send it from my office mail" -> "office"). */
    public static String hint(String command) {
        if (command == null) return "";
        Matcher m = ADDRESS_HINT.matcher(command);
        if (m.find()) return spokenAddress(m.group(1));
        m = WORD_HINT.matcher(command);
        while (m.find()) {
            String h = m.group(1).toLowerCase(Locale.ROOT).trim();
            if (!NOT_NAMES.contains(h) && !NOT_NAMES.contains(h.split("\\s+")[0])) return h;
        }
        return "";
    }

    /** The request without the account phrase, so the rest is read as recipient and message. */
    public static String strip(String command) {
        if (command == null) return "";
        String out = ADDRESS_HINT.matcher(command).replaceFirst("");
        Matcher m = WORD_HINT.matcher(out);
        while (m.find()) {
            String h = m.group(1).toLowerCase(Locale.ROOT).trim();
            if (!NOT_NAMES.contains(h) && !NOT_NAMES.contains(h.split("\\s+")[0])
                    && !m.group().toLowerCase(Locale.ROOT).matches("^(?:check|read|open)\\b.*")) {
                out = out.substring(0, m.start()) + out.substring(m.end());
                break;
            }
        }
        return out.replaceAll("\\s+", " ").trim();
    }

    /** "arun at gmail dot com" -> "arun@gmail.com". */
    static String spokenAddress(String s) {
        return s.toLowerCase(Locale.ROOT).replace(" at ", "@").replace(" dot ", ".").replaceAll("\\s+", "");
    }

    /** "the fourth one": ordinals first, so the "one" in it isn't read as the number one. */
    private static final String[][] ORDINALS = {
            {"first", "1st", "முதல்"}, {"second", "2nd", "இரண்டாவது"}, {"third", "3rd", "மூன்றாவது"},
            {"fourth", "4th", "நான்காவது"}, {"fifth", "5th", "ஐந்தாவது"}, {"sixth", "6th", "ஆறாவது"}};
    private static final String[][] NUMBERS = {
            {"one", "1"}, {"two", "2"}, {"three", "3"}, {"four", "4"}, {"five", "5"}, {"six", "6"}};
    private static final Pattern PERSONAL = Pattern.compile("(?i)\\b(?:personal|private|own|home)\\b");
    private static final Pattern WORK = Pattern.compile("(?i)\\b(?:work|office|official|company|job|business|corporate)\\b");
    private static final List<String> PUBLIC_DOMAINS = Arrays.asList("gmail", "googlemail", "outlook", "hotmail", "live",
            "yahoo", "ymail", "icloud", "me", "rediffmail", "protonmail", "aol", "msn");

    /**
     * The account the reply names: by the address or its name part, the company domain, "personal"
     * / "work", or its place in the list ("the fourth one"); null when it names none.
     */
    public static String match(String reply, List<String> accounts) {
        if (reply == null || accounts == null || accounts.isEmpty()) return null;
        String r = reply.toLowerCase(Locale.ROOT);
        String spoken = spokenAddress(r);
        for (String a : accounts) if (spoken.contains(a.toLowerCase(Locale.ROOT))) return a;
        String byName = EmailFlow.matchAccount(reply, accounts);
        if (byName != null) return byName;
        List<String> personal = new ArrayList<>();
        List<String> work = new ArrayList<>();
        for (String a : accounts) {
            String domain = a.substring(a.indexOf('@') + 1).toLowerCase(Locale.ROOT).replaceAll("\\..*$", "");
            (PUBLIC_DOMAINS.contains(domain) ? personal : work).add(a);
        }
        if (WORK.matcher(r).find() && work.size() == 1) return work.get(0);
        if (PERSONAL.matcher(r).find() && personal.size() == 1) return personal.get(0);
        if (TextMatcher.wordCount(reply) <= 5) {
            if (r.matches(".*\\b(?:last|final)\\b.*")) return accounts.get(accounts.size() - 1);
            for (int i = 0; i < Math.min(ORDINALS.length, accounts.size()); i++) {
                if (TextMatcher.contains(r, TextMatcher.keywords(ORDINALS[i]))) return accounts.get(i);
            }
            for (int i = 0; i < Math.min(NUMBERS.length, accounts.size()); i++) {
                if (TextMatcher.contains(r, TextMatcher.keywords(NUMBERS[i]))) return accounts.get(i);
            }
        }
        return null;
    }

    /** "You're signed in to Gmail with 4 accounts: a, b, c and d." */
    public static String describe(String appName, List<String> accounts, boolean tamil) {
        StringBuilder q = new StringBuilder(tamil
                ? appName + " இல் " + accounts.size() + " கணக்குகள் உள்ளன: "
                : "You're signed in to " + appName + " with " + accounts.size() + " accounts: ");
        for (int i = 0; i < accounts.size(); i++) {
            if (i > 0) q.append(i == accounts.size() - 1 ? (tamil ? " மற்றும் " : " and ") : ", ");
            q.append(accounts.get(i));
        }
        return q.append('.').toString();
    }

    /** Remembers the accounts seen in an app, so the next request can match a named account at once. */
    public static void save(Context context, String pkg, List<String> accounts) {
        if (context == null || pkg == null || accounts == null || accounts.isEmpty()) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(pkg, String.join("\n", accounts)).apply();
    }

    /** The accounts last seen in {@code pkg} (empty when never read). */
    public static List<String> cached(Context context, String pkg) {
        if (context == null || pkg == null) return new ArrayList<>();
        String s = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(pkg, "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }
}
