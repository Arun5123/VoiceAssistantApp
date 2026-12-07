package com.example.voiceassistant.features.devkit;

import java.util.Locale;

/**
 * Turns code into words a speech engine reads clearly: "git reset --soft HEAD~1" becomes
 * "git reset dash dash soft head tilde 1". The exact text still goes out as a notification.
 */
public final class Speak {
    private Speak() {}

    public static String code(String s) {
        // <branch-name> is spoken as the placeholder it stands for: "the branch name"
        // Matcher.replaceAll(Function) needs API 34; the loop works on every version.
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<([a-z][a-z0-9 _-]*)>").matcher(s);
        StringBuffer named = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(named, java.util.regex.Matcher.quoteReplacement("the " + m.group(1).replace('-', ' ').replace('_', ' ')));
        }
        s = m.appendTail(named).toString();
        StringBuilder out = new StringBuilder();
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            String w;
            switch (ch) {
                case '-':
                    // "--soft" is "dash dash soft"; a hyphen inside a word ("cherry-pick") is "dash" too
                    w = "dash";
                    break;
                case '~': w = "tilde"; break;
                case '|': w = "pipe"; break;
                case '>':
                    if (i + 1 < n && s.charAt(i + 1) == '>') { w = "append to"; i++; } else w = "into";
                    break;
                case '<': w = "from"; break;
                case '/': w = "slash"; break;
                case '\\': w = "backslash"; break;
                case '*': w = "star"; break;
                case '.': w = "dot"; break;
                case '=': w = "equals"; break;
                case '(': w = "open bracket"; break;
                case ')': w = "close bracket"; break;
                case '{': w = "open brace"; break;
                case '}': w = "close brace"; break;
                case '[': w = "open square bracket"; break;
                case ']': w = "close square bracket"; break;
                case '$': w = "dollar"; break;
                case '^': w = "caret"; break;
                case '&': w = "and"; break;
                case ';': w = ""; break;
                case ':': w = "colon"; break;
                case '_': w = "underscore"; break;
                case '#': w = "hash"; break;
                case '@': w = "at"; break;
                case '+': w = "plus"; break;
                case '%': w = "percent"; break;
                case '!': w = "bang"; break;
                case '"': case '\'': case '`': w = ""; break;
                case ',': w = "comma"; break;
                case '?': w = "question mark"; break;
                default:
                    out.append(ch);
                    continue;
            }
            // a word boundary on both sides of a spoken symbol
            if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
            out.append(w);
            if (!w.isEmpty()) out.append(' ');
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    /** "HEAD" is read as a word; other capitals stay as they are. */
    public static String lowerHead(String s) {
        return s.replace("HEAD", "head");
    }

    /** Every character spoken on its own, in groups: for short codes and hashes ("aGVs bG8g"). */
    public static String groups(String s, int size) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i += size) {
            if (out.length() > 0) out.append(", ");
            out.append(s, i, Math.min(s.length(), i + size));
        }
        return out.toString().replace("=", " equals");
    }

    public static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
