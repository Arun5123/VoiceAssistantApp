package com.example.voiceassistant.features;

import com.example.voiceassistant.features.easy.EasyStore;
import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.utils.CallTarget;
import com.example.voiceassistant.utils.JarvisClock;
import com.example.voiceassistant.utils.Secrets;
import com.example.voiceassistant.utils.SirGuard;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The JVM conversation harness: replays scripted multi-turn dialogues through the real feature registry on an
 * in-memory phone ({@link Phone}) with an optional fake clock ({@link JarvisClock}).
 * <p>
 * Script format (UTF-8 resource, one directive per line, "#" comments, blank lines ignored):
 * <pre>
 *  dialogue BUG-13 forget one life event      starts a dialogue (id, title)
 *  clock 2026-11-16T09:20                     fake "now" (Asia/Kolkata wall time) for this dialogue
 *  clock day+1 19:10                          the same, N days after the REAL date (for flows that still store real dates)
 *  due trader =&gt; open-brief alerts            TraderClock.dueNow on the fake clock (open-brief, close-brief, alerts; "nothing")
 *  next trader =&gt; 2026-11-30T09:20            TraderClock.nextWake on the fake clock ("-": no wake-up booked)
 *  due morning =&gt; yes                         MorningCheckIn.dueOnUnlock: would an unlock now start the check-in?
 *  tick friend-morning | friend-evening | dev  run that scheduler's decision as its alarm would, on the fake clock; what it
 *                                             says becomes the "last turn" for &lt; and !&lt;
 *  &gt; forget about the gym                     the user says it (lower-cased and settled like SpeechProcessor does)
 *  &lt; (?i)forgotten|wasn't keeping            at least one reply of the last turn matches this regex
 *  !&lt; (?i)wikipedia                          no reply of the last turn matches
 *  = FriendFeature                            the feature that claims the last user line ("-" = nobody)
 *  owns PlanFeature what's my data balance   claiming feature of a sentence, without running it (features that need Android)
 *  state simple off | waiting yes | unclaimed no    probes: simple mode, a question is pending, line fell through
 *  secret my cvv is 123  /  nosecret what is cvv    utils.Secrets
 *  follow what's tcs trading at | and infosys? => infosys share price     Understand follow-up frames ("=> -": not resolved)
 *  leavesjoke yes what's the news                   JokeFlow.leavesJoke
 *  callrewrite ring up ravi => call ravi            utils.CallTarget.rewrite
 *  notcall call of duty release date                utils.CallTarget.notACall
 *  sir Sir, hello there => hello there              utils.SirGuard.strip (expected text is trimmed, case-insensitive)
 *  callchoice cancel my 6 am alarm | no => OTHER    CallAnnouncer.choice(reply, yes?, no?) with "yes"/"no" flags
 *  phone-only BUG-1 reason                    a dialogue that cannot run on the JVM: listed, not run
 * </pre>
 * The fake clock exists only in the debug variant (src/debug JarvisClock); this file is shared by the debug and release
 * unit tests, so it reaches the debug-only controls through {@link Clock} (by reflection). Dialogues with a clock step
 * are skipped, not failed, when {@link Clock#available()} is false (testReleaseUnitTest).
 */
public final class DialogueHarness {
    private DialogueHarness() {}

    public static final class Dialogue {
        public final String id, title;
        public final List<String[]> steps = new ArrayList<>();
        public String phoneOnly;

        Dialogue(String id, String title) {
            this.id = id;
            this.title = title;
        }

        /** It sets the fake clock (so it can only run where {@link Clock#available()}). */
        public boolean usesClock() {
            for (String[] s : steps) if (s[0].equals("clock")) return true;
            return false;
        }
    }

    /**
     * The debug-only test controls of JarvisClock (setForTests, clear, setTestTime, isActive) and TestTimeParser, by
     * reflection: the release variant has neither, and this test source set is compiled for both variants.
     */
    public static final class Clock {
        private Clock() {}

        private static final String CLOCK = "com.example.voiceassistant.utils.JarvisClock";
        private static final String PARSER = "com.example.voiceassistant.TestTimeParser";

        /** True in the debug variant (the fake clock's test controls exist). */
        public static boolean available() {
            try {
                Class.forName(CLOCK).getMethod("setForTests", long.class);
                return true;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }

        public static void setForTests(long epochMillis) {
            call(CLOCK, "setForTests", new Class<?>[]{long.class}, epochMillis);
        }

        /** Ends any fake time; a no-op where the fake clock does not exist. */
        public static void clear() {
            if (available()) call(CLOCK, "clear", new Class<?>[0]);
        }

        public static boolean setTestTime(long epochMillis) {
            return (Boolean) call(CLOCK, "setTestTime", new Class<?>[]{long.class}, epochMillis);
        }

        public static boolean isActive() {
            return (Boolean) call(CLOCK, "isActive", new Class<?>[0]);
        }

        public static boolean parserAvailable() {
            try {
                Class.forName(PARSER);
                return true;
            } catch (ClassNotFoundException e) {
                return false;
            }
        }

        /** The debug-only time parser's parse(spec, realNow, zone), by reflection. */
        public static long parse(String spec, long realNowMillis, ZoneId zone) {
            return (Long) call(PARSER, "parse", new Class<?>[]{String.class, long.class, ZoneId.class}, spec, realNowMillis, zone);
        }

        private static Object call(String cls, String name, Class<?>[] types, Object... args) {
            try {
                return Class.forName(cls).getMethod(name, types).invoke(null, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                Throwable t = e.getCause();
                if (t instanceof RuntimeException) throw (RuntimeException) t;
                throw new IllegalStateException(t);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("debug-only " + cls + "." + name + " is not in this variant", e);
            }
        }
    }

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Pattern RELATIVE_DAY = Pattern.compile("^day([+-]\\d{1,3})\\s+(\\d{1,2}:\\d{2})$");

    /** "2026-11-16T09:20" or "day+1 19:10" (N days after the real date in India) as epoch millis. */
    static long clockMillis(String arg) {
        java.util.regex.Matcher m = RELATIVE_DAY.matcher(arg.trim());
        LocalDateTime at = m.matches()
                ? java.time.LocalDate.now(IST).plusDays(Integer.parseInt(m.group(1))).atTime(java.time.LocalTime.parse(m.group(2).length() == 4 ? "0" + m.group(2) : m.group(2)))
                : LocalDateTime.parse(arg.trim());
        return at.atZone(IST).toInstant().toEpochMilli();
    }

    public static List<Dialogue> parse(String resource) throws IOException {
        List<Dialogue> out = new ArrayList<>();
        InputStream in = DialogueHarness.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) throw new IOException("missing resource " + resource);
        Dialogue cur = null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] two = t.split("\\s+", 2);
                String key = two[0], rest = two.length > 1 ? two[1] : "";
                if (key.equals("dialogue")) {
                    String[] p = rest.split("\\s+", 2);
                    cur = new Dialogue(p[0], p.length > 1 ? p[1] : "");
                    out.add(cur);
                } else if (key.equals("phone-only")) {
                    String[] p = rest.split("\\s+", 2);
                    cur = new Dialogue(p[0], "");
                    cur.phoneOnly = p.length > 1 ? p[1] : "";
                    out.add(cur);
                } else if (cur == null) {
                    throw new IOException("directive before any dialogue: " + t);
                } else {
                    cur.steps.add(new String[]{key, rest});
                }
            }
        }
        return out;
    }

    /** Runs one dialogue; returns the failures (empty = pass). The fake clock is always cleared afterwards. */
    public static List<String> run(Dialogue d) {
        List<String> fails = new ArrayList<>();
        if (d.phoneOnly != null) return fails;
        Phone p = new Phone();
        int from = 0, unclaimedFrom = 0;
        String lastUser = "";
        try {
            for (String[] s : d.steps) {
                String key = s[0], arg = s[1];
                try {
                    switch (key) {
                        case "clock":
                            Clock.setForTests(clockMillis(arg));
                            break;
                        case "due":
                        case "next": {
                            String[] a = arg.split("\\s*=>\\s*");
                            String got = key.equals("due") ? due(p, a[0].trim()) : next(p, a[0].trim());
                            String want = a.length > 1 ? a[1].trim() : "";
                            if (!sameWords(got, want)) fails.add(d.id + ": " + key + " " + a[0].trim() + " at " + JarvisClock.now(IST) + " = " + got + ", expected " + want);
                            break;
                        }
                        case "tick":
                            from = p.conv.said.size();
                            lastUser = "(tick " + arg + " at " + JarvisClock.now(IST) + ")";
                            tick(p, arg.trim());
                            Phone.drain();
                            break;
                        case ">":
                            from = p.conv.said.size();
                            unclaimedFrom = p.unclaimed.size();
                            lastUser = arg;
                            p.say(arg);
                            break;
                        case "<":
                            if (!anyReply(p, from, arg)) fails.add(d.id + ": after \"" + lastUser + "\" expected /" + arg + "/ but got " + replies(p, from));
                            break;
                        case "!<":
                            if (anyReply(p, from, arg)) fails.add(d.id + ": after \"" + lastUser + "\" must NOT match /" + arg + "/ but got " + replies(p, from));
                            break;
                        case "=": {
                            String owner = Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(lastUser)).replace("(early)", "");
                            if (!owner.equals(arg)) fails.add(d.id + ": \"" + lastUser + "\" is claimed by " + owner + ", expected " + arg);
                            break;
                        }
                        case "owns": {
                            // owns <FeatureClass> <sentence>: which feature claims it, without running it (for features that need Android)
                            String[] a = arg.split("\\s+", 2);
                            String owner = Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(a[1])).replace("(early)", "");
                            if (!owner.equals(a[0])) fails.add(d.id + ": \"" + a[1] + "\" is claimed by " + owner + ", expected " + a[0]);
                            break;
                        }
                        case "state":
                            probe(p, arg, unclaimedFrom, fails, d.id);
                            break;
                        case "secret":
                            if (!Secrets.isSecret(arg)) fails.add(d.id + ": should be a secret: " + arg);
                            break;
                        case "nosecret":
                            if (Secrets.isSecret(arg)) fails.add(d.id + ": must not be a secret: " + arg);
                            break;
                        case "callrewrite": {
                            String[] a = arg.split("\\s*=>\\s*");
                            String got = CallTarget.rewrite(a[0]);
                            if (!a[1].equals(got)) fails.add(d.id + ": CallTarget.rewrite(" + a[0] + ") = " + got + ", expected " + a[1]);
                            break;
                        }
                        case "notcall":
                            if (!CallTarget.notACall(arg)) fails.add(d.id + ": should not be a call: " + arg);
                            break;
                        case "sir": {
                            String[] a = arg.split("\\s*=>\\s*");
                            String got = SirGuard.strip(a[0]);
                            if (!a[1].equalsIgnoreCase(got == null ? "" : got.trim())) fails.add(d.id + ": SirGuard.strip(" + a[0] + ") = " + got + ", expected " + a[1]);
                            break;
                        }
                        case "callchoice": {
                            String[] a = arg.split("\\s*=>\\s*");
                            String[] b = a[0].split("\\s*\\|\\s*");
                            String got = choice(b[0], b.length > 1 && b[1].contains("yes"), b.length > 1 && b[1].contains("no"));
                            if (!a[1].equals(got)) fails.add(d.id + ": CallAnnouncer.choice(" + a[0] + ") = " + got + ", expected " + a[1]);
                            break;
                        }
                        case "follow": {
                            // follow <first> | <second> => <expected>   ("=> -" means the follow-up must NOT be resolved)
                            String[] a = arg.split("\\s*=>\\s*");
                            String[] b = a[0].split("\\s*\\|\\s*");
                            String got = follow(b[0], b[1]);
                            boolean none = a[1].equals("-");
                            if (none ? got != null : !a[1].equals(got)) fails.add(d.id + ": follow-up \"" + b[1] + "\" after \"" + b[0] + "\" = " + got + ", expected " + a[1]);
                            break;
                        }
                        case "leavesjoke": {
                            String[] a = arg.split("\\s+", 2);
                            if (com.example.voiceassistant.assist.JokeFlow.leavesJoke(a[1]) != a[0].equals("yes")) fails.add(d.id + ": JokeFlow.leavesJoke(" + a[1] + ") should be " + a[0]);
                            break;
                        }
                        default:
                            fails.add(d.id + ": unknown directive " + key);
                    }
                } catch (RuntimeException e) {
                    fails.add(d.id + ": step '" + key + " " + arg + "' threw " + e);
                }
            }
        } finally {
            Clock.clear();
            EasyStore.setSimpleCacheForTest(false);
        }
        return fails;
    }

    /** "due trader" / "due morning" on the fake clock, as space-separated words ("nothing" / "yes" / "no"). */
    private static String due(Phone p, String what) {
        switch (what) {
            case "trader": {
                com.example.voiceassistant.features.trader.MarketSchedule.Due d = com.example.voiceassistant.features.trader.TraderClock.dueNow(p.ctx);
                List<String> w = new ArrayList<>();
                if (d.openBrief) w.add("open-brief");
                if (d.closeBrief) w.add("close-brief");
                if (d.alerts) w.add("alerts");
                return w.isEmpty() ? "nothing" : String.join(" ", w);
            }
            case "morning":
                return com.example.voiceassistant.features.morning.MorningCheckIn.dueOnUnlock(p.ctx) ? "yes" : "no";
            default:
                throw new IllegalArgumentException("unknown due " + what);
        }
    }

    private static String next(Phone p, String what) {
        if (!what.equals("trader")) throw new IllegalArgumentException("unknown next " + what);
        LocalDateTime n = com.example.voiceassistant.features.trader.TraderClock.nextWake(p.ctx);
        return n == null ? "-" : n.withSecond(0).withNano(0).toString();
    }

    /** Runs a scheduler's decision as its alarm would; whatever it says goes into the conversation. */
    private static void tick(Phone p, String what) {
        switch (what) {
            case "friend-morning": {
                String[] line = com.example.voiceassistant.features.friend.FriendNudges.morningLineNow(p.ctx);
                if (line != null) p.conv.say(line[0], false, null);
                break;
            }
            case "friend-evening":
                com.example.voiceassistant.features.friend.FriendNudges.eveningInto(p.ctx, p.conv);
                break;
            case "dev":
                for (com.example.voiceassistant.features.devkit.DevClock.Alert a
                        : com.example.voiceassistant.features.devkit.DevClock.due(p.ctx, JarvisClock.millis(), false)) {
                    p.conv.say(a.title + ": " + a.text, false, null);
                }
                break;
            default:
                throw new IllegalArgumentException("unknown tick " + what);
        }
    }

    private static boolean sameWords(String got, String want) {
        java.util.Set<String> a = new java.util.TreeSet<>(java.util.Arrays.asList(got.trim().split("\\s+")));
        java.util.Set<String> b = new java.util.TreeSet<>(java.util.Arrays.asList(want.trim().split("\\s+")));
        return a.equals(b);
    }

    /** Understand's follow-up frame (package-private): by reflection, with the sentences cleaned as the router cleans them. */
    private static String follow(String first, String second) {
        try {
            String pkg = "com.example.voiceassistant.features.understand.";
            java.lang.reflect.Method routed = Class.forName(pkg + "Understand").getDeclaredMethod("asRouted", String.class);
            routed.setAccessible(true);
            Class<?> fc = Class.forName(pkg + "Followups");
            java.lang.reflect.Constructor<?> ctor = fc.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object f = ctor.newInstance();
            java.lang.reflect.Method remember = fc.getDeclaredMethod("remember", String.class, long.class);
            java.lang.reflect.Method resolve = fc.getDeclaredMethod("resolve", String.class, long.class);
            remember.setAccessible(true);
            resolve.setAccessible(true);
            remember.invoke(f, routed.invoke(null, first), 0L);
            return (String) resolve.invoke(f, routed.invoke(null, second), 1000L);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** CallAnnouncer.choice is package-private (and so is its enum): by reflection. */
    private static String choice(String reply, boolean yes, boolean no) {
        try {
            java.lang.reflect.Method m = Class.forName("com.example.voiceassistant.assist.CallAnnouncer")
                    .getDeclaredMethod("choice", String.class, boolean.class, boolean.class);
            m.setAccessible(true);
            return String.valueOf(m.invoke(null, reply, yes, no));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean anyReply(Phone p, int from, String regex) {
        Pattern pat = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        for (int i = from; i < p.conv.said.size(); i++) if (pat.matcher(p.conv.said.get(i)).find()) return true;
        return false;
    }

    private static String replies(Phone p, int from) {
        return p.conv.said.subList(Math.min(from, p.conv.said.size()), p.conv.said.size()).toString();
    }

    private static void probe(Phone p, String arg, int unclaimedFrom, List<String> fails, String id) {
        String[] a = arg.split("\\s+");
        boolean want = a[1].equals("on") || a[1].equals("yes");
        boolean got;
        switch (a[0]) {
            case "simple": got = EasyStore.isSimple(p.ctx); break;
            case "waiting": got = p.conv.waiting(); break;
            case "unclaimed": got = p.unclaimed.size() > unclaimedFrom; break;
            default:
                fails.add(id + ": unknown state " + a[0]);
                return;
        }
        if (got != want) fails.add(id + ": state " + a[0] + " is " + got + ", expected " + want);
    }
}
