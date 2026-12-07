package com.example.voiceassistant.features.companion;

import android.content.Context;

import com.example.voiceassistant.features.companion.store.AesSealer;
import com.example.voiceassistant.features.companion.store.CompanionKey;
import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.SealedFile;
import com.example.voiceassistant.features.companion.store.Sealer;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The owner's promotional labels: "add Flipkart to promotional" (a sender or a chat) and "Flipkart is not promotional". A label
 * the owner gave always wins over the automatic promotion rules (the label saved with each message at capture). Stored encrypted
 * on the phone. Call from a background thread.
 */
public final class PromoRules {
    private final Map<String, Boolean> rules = new LinkedHashMap<>();
    private final SealedFile file;
    private boolean loaded;

    /** In memory only (tests). */
    public PromoRules() {
        this.file = null;
        this.loaded = true;
    }

    public PromoRules(File file, Sealer sealer) {
        this.file = new SealedFile(file, sealer);
    }

    private static PromoRules instance;

    public static synchronized PromoRules get(Context context) {
        if (instance == null) {
            File dir = new File(context.getApplicationContext().getFilesDir(), "companion");
            instance = new PromoRules(new File(dir, "promo.bin"), new AesSealer(new CompanionKey()));
        }
        return instance;
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        String text = file.read();
        if (text == null || text.isEmpty()) return;
        for (String line : text.split("\n")) {
            if (line.length() < 3 || line.charAt(1) != '\t') continue;
            rules.put(line.substring(2), line.charAt(0) == 'P');
        }
    }

    private void save() {
        if (file == null) return;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Boolean> e : rules.entrySet()) sb.append(e.getValue() ? 'P' : 'N').append('\t').append(e.getKey()).append('\n');
        file.write(sb.toString());
    }

    /** The key a message is labelled under: a WhatsApp group's name, otherwise the sender's. */
    public static String keyOf(MsgRecord r) {
        if (r.source.isWhatsApp() && !r.thread.isEmpty() && !r.thread.equalsIgnoreCase(r.sender)) return r.thread;
        return !r.sender.isEmpty() ? r.sender : r.thread;
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}@.]+", " ").trim();
    }

    /** The owner says this sender or chat is (or is not) promotional. Returns false for an empty name. */
    public synchronized boolean set(String name, boolean promo) {
        load();
        String key = norm(name);
        if (key.isEmpty()) return false;
        rules.put(key, promo);
        save();
        return true;
    }

    /** Forgets the owner's label for this name. */
    public synchronized boolean clear(String name) {
        load();
        boolean removed = rules.remove(norm(name)) != null;
        if (removed) save();
        return removed;
    }

    public synchronized List<String> promoNames() {
        load();
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : rules.entrySet()) if (e.getValue()) out.add(e.getKey());
        return out;
    }

    /** The owner's label for this message (true promotional, false not), or null when they never said. The longest matching name wins. */
    public synchronized Boolean verdict(MsgRecord r) {
        load();
        String sender = norm(r.sender);
        String thread = norm(r.thread);
        Boolean best = null;
        int bestScore = 0;
        for (Map.Entry<String, Boolean> e : rules.entrySet()) {
            String k = e.getKey();
            int score = 0;
            if (k.equals(sender) || k.equals(thread)) score = 1000 + k.length();
            else if (k.length() >= 3 && (hasWord(sender, k) || hasWord(thread, k))) score = k.length();
            if (score > bestScore) {
                bestScore = score;
                best = e.getValue();
            }
        }
        return best;
    }

    /** Promotional by the owner's label, else by the automatic label saved with the message. */
    public boolean isPromo(MsgRecord r) {
        Boolean v = verdict(r);
        return v != null ? v : r.has(MsgRecord.PROMO);
    }

    private static boolean hasWord(String haystack, String key) {
        if (haystack.isEmpty()) return false;
        return (" " + haystack + " ").contains(" " + key + " ");
    }
}
