package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Review S9: WRITE_SECURE_SETTINGS can change any secure setting, so only features/perms/SecureGrant may write
 * Settings.Secure / Global / System, and only the allow-listed keys. Includes a self-test of the scanner.
 */
public class SecureSettingsArchitectureTest {
    private static final String ALLOWED_FILE = "SecureGrant.java";
    private static final String[] ALLOWED_KEYS = {"ENABLED_ACCESSIBILITY_SERVICES", "ACCESSIBILITY_ENABLED", "LISTENERS"};

    // Settings.Secure.putString( / Secure.putInt( / Global.putLong( / System.putFloat( and putStringForUser etc.
    private static final Pattern PUT_CALL = Pattern.compile("\\b(?:Settings\\s*\\.\\s*)?(?:Secure|Global|System)\\s*\\.\\s*put\\w*\\s*\\(");
    // import static android.provider.Settings.Secure.putString; (or .*)
    private static final Pattern STATIC_IMPORT = Pattern.compile("import\\s+static\\s+android\\.provider\\.Settings(?:\\.\\w+)*\\.(?:put\\w*|\\*)\\s*;");
    // aliasing the class or reflection: Class.forName("android.provider.Settings$Secure"), getMethod("putString"...)
    private static final Pattern REFLECT = Pattern.compile("android\\.provider\\.Settings\\$(?:Secure|Global|System)|getDeclaredMethod\\(\\s*\"put(?:String|Int|Long|Float)\"|getMethod\\(\\s*\"put(?:String|Int|Long|Float)\"");
    private static final Pattern ALIAS = Pattern.compile("\\b(?:Settings\\.)?(?:Secure|Global|System)\\s+\\w+\\s*=\\s*(?:Settings\\.)?(?:Secure|Global|System)\\b|\\bClass\\s*<[^>]*>\\s+\\w+\\s*=\\s*(?:Settings\\.)?(?:Secure|Global|System)\\.class");

    // Settings.System needs only the user-granted WRITE_SETTINGS (not secure settings): two files, four keys, nothing else.
    private static final String[] SYSTEM_FILES = {"PhoneActions.java", "DeviceControls.java"};
    private static final String[] SYSTEM_KEYS = {"ACCELEROMETER_ROTATION", "SCREEN_OFF_TIMEOUT", "SCREEN_BRIGHTNESS", "SCREEN_BRIGHTNESS_MODE"};

    static File mainSources() {
        for (String rel : new String[]{"src/main/java", "app/src/main/java", "../app/src/main/java"}) {
            File f = new File(rel);
            if (f.isDirectory()) return f;
        }
        throw new IllegalStateException("main sources not found from " + new File(".").getAbsolutePath());
    }

    /** Returns descriptions of every write-like use found in the given source text (comments skipped). */
    static List<String> findWrites(String name, String source) {
        List<String> hits = new ArrayList<>();
        int n = 0;
        for (String line : source.split("\n", -1)) {
            n++;
            String t = line.trim();
            if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) continue;
            Pattern[] all = {PUT_CALL, STATIC_IMPORT, REFLECT, ALIAS};
            for (Pattern p : all) {
                if (p.matcher(line).find()) hits.add(name + ":" + n + " " + t);
            }
        }
        return hits;
    }

    /** Key arguments passed to Settings.*.put* calls in the source (second argument of each call). */
    static List<String> writtenKeys(String source) {
        List<String> keys = new ArrayList<>();
        Matcher m = Pattern.compile("Settings\\.(?:Secure|Global|System)\\.put\\w*\\s*\\(\\s*[^,]+,\\s*([\\w.]+)").matcher(source);
        while (m.find()) {
            String k = m.group(1);
            keys.add(k.substring(k.lastIndexOf('.') + 1));
        }
        return keys;
    }

    @Test
    public void onlySecureGrantWritesSettings() throws IOException {
        List<String> offenders = new ArrayList<>();
        int scanned = 0;
        boolean sawGrant = false;
        try (Stream<java.nio.file.Path> walk = Files.walk(mainSources().toPath())) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk.filter(x -> x.toString().endsWith(".java"))::iterator) {
                scanned++;
                String name = p.getFileName().toString();
                String text = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                if (name.equals(ALLOWED_FILE) && p.toString().replace('\\', '/').contains("/features/perms/")) {
                    sawGrant = true;
                    continue;
                }
                List<String> hits = findWrites(name, text);
                boolean systemFile = false;
                for (String f : SYSTEM_FILES) systemFile |= f.equals(name);
                if (systemFile && !hits.isEmpty()) {
                    // only plain Settings.System.putInt/putString with allow-listed keys; anything else is still an offender
                    for (String h : hits) {
                        if (!h.contains("Settings.System.put")) offenders.add(h);
                    }
                    for (String k : writtenKeys(text)) {
                        boolean ok = false;
                        for (String a : SYSTEM_KEYS) ok |= a.equals(k);
                        if (!ok) offenders.add(name + " writes key outside the Settings.System allow-list: " + k);
                    }
                    if (text.contains("Settings.Secure.put") || text.contains("Settings.Global.put")) offenders.add(name + " writes Secure/Global");
                } else {
                    offenders.addAll(hits);
                }
            }
        }
        assertTrue("scanned only " + scanned + " files", scanned > 300);
        assertTrue("features/perms/SecureGrant.java not found", sawGrant);
        assertTrue("only SecureGrant may write Settings.Secure/Global/System: " + offenders, offenders.isEmpty());
    }

    @Test
    public void secureGrantWritesOnlyAllowListedKeys() throws IOException {
        File grant = null;
        try (Stream<java.nio.file.Path> walk = Files.walk(mainSources().toPath())) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk.filter(x -> x.getFileName().toString().equals(ALLOWED_FILE))::iterator) {
                if (p.toString().replace('\\', '/').contains("/features/perms/")) grant = p.toFile();
            }
        }
        assertTrue("SecureGrant.java not found", grant != null);
        String text = new String(Files.readAllBytes(grant.toPath()), StandardCharsets.UTF_8);
        List<String> keys = writtenKeys(text);
        assertFalse("no writes recognised; update the scanner", keys.isEmpty());
        for (String k : keys) {
            boolean ok = false;
            for (String a : ALLOWED_KEYS) ok |= a.equals(k);
            assertTrue("SecureGrant writes a key outside the allow-list: " + k, ok);
        }
        assertFalse("Global/System writes are not allowed in SecureGrant", text.matches("(?s).*\\b(Global|System)\\s*\\.\\s*put.*"));
        assertEquals("expected exactly 3 writes (a11y list, a11y flag, listeners)", 3, keys.size());
    }

    // ---- self-test of the scanner: it must catch the forms a bypass could take ----

    @Test
    public void scannerCatchesDirectAndAliasedWrites() {
        String[] bad = {
                "Settings.Secure.putString(cr, \"x\", \"y\");",
                "android.provider.Settings.Secure.putInt(cr, k, 1);",
                "Settings.Global.putLong(cr, k, 1L);",
                "Settings.System.putFloat(cr, k, 1f);",
                "Secure.putString(cr, k, v);",
                "Settings.Secure.putStringForUser(cr, k, v, 0);",
                "import static android.provider.Settings.Secure.putString;",
                "import static android.provider.Settings.Global.*;",
                "Class<?> c = Class.forName(\"android.provider.Settings$Secure\");",
                "Class<?> c = Settings.Secure.class;",
                "Settings.Secure s = Settings.Secure;",
                "c.getMethod(\"putString\", a, b);",
        };
        for (String b : bad) {
            assertFalse("scanner missed: " + b, findWrites("Fake.java", "class Fake {\n" + b + "\n}").isEmpty());
        }
    }

    @Test
    public void scannerIgnoresReadsAndComments() {
        String ok = "class Ok {\n// Settings.Secure.putString(cr, k, v);\n * Settings.Secure.putInt\n"
                + "String s = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);\n"
                + "int i = Settings.Global.getInt(cr, k, 0);\n}";
        assertTrue(findWrites("Ok.java", ok).isEmpty());
    }

    @Test
    public void keyCheckerFlagsUnexpectedKey() {
        List<String> keys = writtenKeys("Settings.Secure.putString(c.getContentResolver(), Settings.Secure.LOCATION_MODE, \"3\");");
        assertEquals(1, keys.size());
        assertEquals("LOCATION_MODE", keys.get(0));
    }

    @Test
    public void allowListContainsExpectedKeys() {
        assertTrue("ALLOWED_KEYS should not be empty", ALLOWED_KEYS.length > 0);
        assertTrue("ALLOWED_KEYS should contain ENABLED_ACCESSIBILITY_SERVICES", Arrays.asList(ALLOWED_KEYS).contains("ENABLED_ACCESSIBILITY_SERVICES"));
        assertTrue("ALLOWED_KEYS should contain ACCESSIBILITY_ENABLED", Arrays.asList(ALLOWED_KEYS).contains("ACCESSIBILITY_ENABLED"));
        assertTrue("ALLOWED_KEYS should contain LISTENERS", Arrays.asList(ALLOWED_KEYS).contains("LISTENERS"));
    }

}