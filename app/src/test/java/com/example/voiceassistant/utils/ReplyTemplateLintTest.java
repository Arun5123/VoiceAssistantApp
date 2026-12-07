package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Batch 12, decision 22: a lint over the reply templates in the source, so wording breaks are caught here instead of one at a time
 * by QA reading output (bug class 4: BUG-27 "Sir,", BUG-16 "a list for my."). A template is every {@code t("tamil", "english")}
 * call whose two arguments are string literals (concatenated literals included). Rules:
 * <ol>
 *   <li>never "sir" (or the Tamil word "சார்" on its own) outside the nickname system;</li>
 *   <li>no unfilled placeholders: %s / %d, {name}, &lt;name&gt;, or unbalanced brackets;</li>
 *   <li>no "null" and no double spaces;</li>
 *   <li>a Tamil variant is present wherever there is an English one (the Tamil argument has Tamil letters).</li>
 * </ol>
 * Annotated exceptions are listed in {@link #EXCEPTIONS} with the reason. The kit runs from the project root, Gradle from app/.
 */
public class ReplyTemplateLintTest {

    private static final String LIT = "\"(?:[^\"\\\\\\n]|\\\\.)*\"";
    private static final String CAT = LIT + "(?:\\s*\\+\\s*" + LIT + ")*";
    private static final Pattern T_CALL = Pattern.compile("\\bt\\(\\s*(" + CAT + ")\\s*,\\s*(" + CAT + ")\\s*\\)");
    private static final Pattern PART = Pattern.compile("\"((?:[^\"\\\\\\n]|\\\\.)*)\"");
    private static final Pattern TAMIL = Pattern.compile("[\\u0B80-\\u0BFF]");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern SIR = Pattern.compile("(?i)\\bsir\\b|(?:^|[\\s,.!?])சார்(?=[\\s,.!?]|$)");
    private static final Pattern PLACEHOLDER = Pattern.compile("%[sdf]|\\{[A-Za-z_]*\\}|<[a-z_]+>|\\[(?:name|x|value|todo)\\]", Pattern.CASE_INSENSITIVE);
    private static final Pattern NULL = Pattern.compile("\\bnull\\b");

    /** file name + "|" + English text: why it is allowed. */
    private static final Set<String> EXCEPTIONS = new HashSet<>(Arrays.asList(
            "NotificationFlow.java| and ",      // a list joiner; the Tamil list uses a comma on purpose
            "PhoneText.java|NFC",               // the setting's name, the same in Tamil speech
            "PhoneText.java|the VPN",           // "VPN" is said as is in Tamil
            "GamesFeature.java|You rolled"      // Tamil puts the die words after the number ("6 பக்க பகடையில் ...")
    ));

    private static final class Template {
        final String file;
        final String ta;
        final String en;

        Template(String file, String ta, String en) {
            this.file = file;
            this.ta = ta;
            this.en = en;
        }

        @Override
        public String toString() {
            return file + ": t(\"" + ta + "\", \"" + en + "\")";
        }
    }

    private static Path root() {
        for (String r : new String[] {"app/src/main/java", "src/main/java"}) {
            Path p = Paths.get(r);
            if (Files.isDirectory(p)) return p;
        }
        return null;
    }

    private static String join(String concatenated) {
        StringBuilder sb = new StringBuilder();
        Matcher m = PART.matcher(concatenated);
        while (m.find()) sb.append(m.group(1).replace("\\\"", "\"").replace("\\n", "\n"));
        return sb.toString();
    }

    static List<Template> templates() throws IOException {
        Path root = root();
        List<Template> out = new ArrayList<>();
        if (root == null) return out;
        List<Path> files;
        try (Stream<Path> s = Files.walk(root)) {
            files = s.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
        }
        for (Path p : files) templatesIn(p.getFileName().toString(), new String(Files.readAllBytes(p), StandardCharsets.UTF_8), out);
        return out;
    }

    static void templatesIn(String file, String source, List<Template> out) {
        Matcher m = T_CALL.matcher(source);
        while (m.find()) out.add(new Template(file, join(m.group(1)), join(m.group(2))));
    }

    static List<String> problems(List<Template> templates) {
        List<String> bad = new ArrayList<>();
        for (Template t : templates) {
            if (EXCEPTIONS.contains(t.file + "|" + t.en)) continue;
            for (String s : new String[] {t.ta, t.en}) {
                if (SIR.matcher(s).find()) bad.add("sir: " + t);
                if (PLACEHOLDER.matcher(s).find() || count(s, '(') != count(s, ')')) bad.add("placeholder: " + t);
                if (NULL.matcher(s).find()) bad.add("null: " + t);
                if (s.contains("  ")) bad.add("double space: " + t);
            }
            if (LETTER.matcher(t.en).find() && !TAMIL.matcher(t.ta).find()) bad.add("no Tamil variant: " + t);
        }
        return bad;
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    @Test
    public void replyTemplatesFollowTheWordingRules() throws IOException {
        List<Template> all = templates();
        if (all.isEmpty()) return; // sources not visible from this working directory
        assertTrue("the lint found the templates (" + all.size() + ")", all.size() > 500);
        List<String> bad = problems(all);
        assertEquals("reply template problems (fix the words, or add an annotated exception):\n" + String.join("\n", bad), 0, bad.size());
    }

    /** The lint itself catches each banned pattern (so a green run means something). */
    @Test
    public void theLintCatchesEachRule() {
        List<Template> t = new ArrayList<>();
        templatesIn("X.java", "c.t(\"சரி சார்.\", \"Okay sir.\");"
                + "c.t(\"அனுப்பினேன் %s.\", \"Sent to %s.\");"
                + "c.t(\"பட்டியல் null.\", \"I don't have a list for null.\");"
                + "c.t(\"சரி.\", \"Okay,  done.\");"
                + "c.t(\"Done.\", \"Done.\");"
                + "c.t(\"சென்சார் இல்லை.\", \"No sensor (on this \" + \"phone).\");", t);
        assertEquals(6, t.size());
        assertEquals("No sensor (on this phone).", t.get(5).en);
        List<String> bad = problems(t);
        assertTrue(bad.toString(), bad.stream().anyMatch(s -> s.startsWith("sir:")));
        assertTrue(bad.toString(), bad.stream().anyMatch(s -> s.startsWith("placeholder:")));
        assertTrue(bad.toString(), bad.stream().anyMatch(s -> s.startsWith("null:")));
        assertTrue(bad.toString(), bad.stream().anyMatch(s -> s.startsWith("double space:")));
        assertTrue(bad.toString(), bad.stream().anyMatch(s -> s.startsWith("no Tamil variant:") && s.contains("Done.")));
        assertTrue("'சென்சார்' (sensor) is not 'sir'", bad.stream().noneMatch(s -> s.contains("சென்சார்")));
        assertEquals(bad.toString(), 8, bad.size());
    }
}
