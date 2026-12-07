package com.example.voiceassistant.config;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds user-facing replies that are a plain string literal, i.e. spoken in English only (batch 13, A12). The rule is
 * deliberately narrow and exact: the first thing inside {@code .reply(}, {@code .say(} or {@code .ask(} is a {@code "},
 * so {@code c.reply(c.t(ta, en))}, a computed message ({@code Text.ways(...)}) or a variable is never flagged.
 *
 * <p>Pure Java, no Android, so it runs in the unit tests and can be pointed at a fixture folder.
 */
public final class TamilCoverageScanner {

    public static final class Hit {
        public final String path;
        public final int line;
        public final String snippet;

        Hit(String path, int line, String snippet) {
            this.path = path;
            this.line = line;
            this.snippet = snippet;
        }

        /** The stable key used in the allowlist: file name and the start of the English text. */
        public String key() {
            return path + "|" + snippet;
        }

        @Override
        public String toString() {
            return path + ":" + line + "  \"" + snippet + "\"";
        }
    }

    private static final String[] CALLS = {".reply(", ".say(", ".ask("};
    private static final int SNIPPET = 60;

    private TamilCoverageScanner() {}

    /** Every Java file under {@code sourceRoot}, sorted by path, scanned one by one. */
    public static List<Hit> scan(File sourceRoot) throws IOException {
        List<Hit> hits = new ArrayList<>();
        walk(sourceRoot, sourceRoot, hits);
        return hits;
    }

    private static void walk(File root, File dir, List<Hit> out) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) return;
        java.util.Arrays.sort(children);
        for (File f : children) {
            if (f.isDirectory()) walk(root, f, out);
            else if (f.getName().endsWith(".java")) {
                String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                String rel = root.toPath().relativize(f.toPath()).toString().replace(File.separatorChar, '/');
                out.addAll(scanText(rel, text));
            }
        }
    }

    /** Scans one source text; {@code path} only labels the hits. */
    public static List<Hit> scanText(String path, String text) {
        List<Hit> hits = new ArrayList<>();
        int line = 1;
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (c == '\n') {
                line++;
                i++;
                continue;
            }
            if (c == '/' && i + 1 < n && text.charAt(i + 1) == '/') {
                while (i < n && text.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < n && text.charAt(i + 1) == '*') {
                int end = text.indexOf("*/", i + 2);
                end = end < 0 ? n : end + 2;
                for (int k = i; k < end; k++) if (text.charAt(k) == '\n') line++;
                i = end;
                continue;
            }
            if (c == '"' || c == '\'') {
                i = skipLiteral(text, i);
                continue;
            }
            String call = callAt(text, i);
            if (call != null) {
                int open = i + call.length() - 1;   // the '(' itself
                int close = matchingParen(text, open);
                String arg = text.substring(open + 1, close).trim();
                int hitLine = line;
                for (int k = i; k < open; k++) if (text.charAt(k) == '\n') hitLine++;
                if (isLiteralMessage(arg)) {
                    String snippet = literalStart(arg);
                    hits.add(new Hit(path, hitLine, snippet));
                }
                i = close + 1;
                for (int k = open; k < i && k < n; k++) if (text.charAt(k) == '\n') line++;
                continue;
            }
            i++;
        }
        return hits;
    }

    /**
     * A literal that is the message itself, or its first piece when concatenated. A literal compared, parsed or
     * called on ({@code "fixed".equals(...)}, {@code "a".length()}) is logic, not a reply, so it is not flagged.
     */
    private static boolean isLiteralMessage(String arg) {
        if (!arg.startsWith("\"")) return false;
        int i = skipLiteral(arg, 0);
        while (i < arg.length() && Character.isWhitespace(arg.charAt(i))) i++;
        // A '+' continues the message; a ',' means the reply's later arguments begin (ask's handler, say's flags).
        return i >= arg.length() || arg.charAt(i) == '+' || arg.charAt(i) == ',';
    }

    private static String callAt(String text, int i) {
        for (String call : CALLS) {
            if (text.startsWith(call, i)) return call;
        }
        return null;
    }

    private static int skipLiteral(String text, int start) {
        char quote = text.charAt(start);
        int i = start + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote) return i + 1;
            i++;
        }
        return i;
    }

    /** The index of the ')' that closes the '(' at {@code open}, skipping strings, chars and comments. */
    private static int matchingParen(String text, int open) {
        int depth = 0;
        int i = open;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '"' || c == '\'') {
                i = skipLiteral(text, i);
                continue;
            }
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') {
                while (i < text.length() && text.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
                int end = text.indexOf("*/", i + 2);
                i = end < 0 ? text.length() : end + 2;
                continue;
            }
            if (c == '(') depth++;
            else if (c == ')') {
                depth--;
                if (depth == 0) return i;
            }
            i++;
        }
        return text.length() - 1;
    }

    /** The readable start of a literal: its text, whitespace collapsed, at most 60 characters. */
    private static String literalStart(String arg) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < arg.length() && sb.length() < SNIPPET; i++) {
            char c = arg.charAt(i);
            if (c == '\\') {
                if (i + 1 < arg.length()) sb.append(arg.charAt(++i));
                continue;
            }
            if (c == '"') break;
            sb.append(c);
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }
}
