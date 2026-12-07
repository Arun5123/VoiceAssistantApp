package com.example.voiceassistant.features.durability;

import org.xml.sax.helpers.DefaultHandler;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.SAXParserFactory;

/**
 * Puts a store back from its {@code .old} copy when a write was cut short (batch 13, A01). A preference file that no
 * longer parses — empty, or truncated at any byte — is the visible symptom of a killed process or a failed restore;
 * the old copy is the last complete version and is used only when the live file is damaged, never to overwrite a
 * readable store. The file is parsed, never read for its values.
 */
public final class StoreSelfHeal {
    private StoreSelfHeal() {}

    public enum Verdict { HEALTHY, HEALED, LOST }

    public static Verdict heal(File store) {
        if (isWellFormed(store)) return Verdict.HEALTHY;
        try {
            if (!AtomicFile.restoreOld(store)) return Verdict.LOST;
            return isWellFormed(store) ? Verdict.HEALED : Verdict.LOST;
        } catch (IOException e) {
            return Verdict.LOST;
        }
    }

    /** True when the file is a complete XML document; Android writes preferences as XML. */
    public static boolean isWellFormed(File file) {
        if (!file.isFile() || file.length() == 0) return false;
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setValidating(false);
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            } catch (Exception ignored) {
                // Older parsers: the file is our own preferences, never fetched from outside.
            }
            factory.newSAXParser().parse(file, new DefaultHandler());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Heals every own preference file under {@code dataDir}; returns the names that were put back. */
    public static List<String> healPrefs(File dataDir) {
        List<String> healed = new ArrayList<>();
        File[] files = new File(dataDir, "shared_prefs").listFiles();
        if (files == null) return healed;
        for (File f : files) {
            if (!f.isFile() || !DataHealth.isOwnPrefs(f.getName())) continue;
            if (heal(f) == Verdict.HEALED) healed.add(f.getName());
        }
        return healed;
    }

    /** The names of stores that have neither a readable file nor a usable old copy; the report names them. */
    public static List<String> lost(File dataDir) {
        List<String> lost = new ArrayList<>();
        File[] files = new File(dataDir, "shared_prefs").listFiles();
        if (files == null) return lost;
        for (File f : files) {
            if (f.isFile() && DataHealth.isOwnPrefs(f.getName()) && heal(f) == Verdict.LOST) lost.add(f.getName());
        }
        return lost;
    }
}
