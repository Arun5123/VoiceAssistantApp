package com.example.voiceassistant.features.voiceid;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The owner's learned voice: one voice print per enrolment phrase, their average and the accept
 * level. Kept on the phone only, as a small text file next to the model (files/voiceid/owner.txt).
 */
public final class VoiceProfile {
    private static final String TAG = "VoiceLock";
    /** Version 2: ResNet34 voice prints (version 1 held CAM++ prints, which can't be compared: learn again). */
    private static final String HEADER = "jarvis-voiceid 2";

    final List<float[]> prints;
    final float[] average;
    final float threshold;
    final long created;

    VoiceProfile(List<float[]> prints, float threshold, long created) {
        this.prints = Collections.unmodifiableList(new ArrayList<>(prints));
        this.average = VoiceMath.mean(prints);
        this.threshold = threshold;
        this.created = created;
    }

    /** The same voice with another accept level ("make voice lock stricter"). */
    VoiceProfile withThreshold(float level) {
        return new VoiceProfile(prints, level, created);
    }

    /** A profile from fresh enrolment prints, with the accept level they suggest. */
    static VoiceProfile of(List<float[]> prints, long now) {
        return new VoiceProfile(prints, VoiceMath.threshold(prints), now);
    }

    public float threshold() {
        return threshold;
    }

    public long created() {
        return created;
    }

    public int phrases() {
        return prints.size();
    }

    String serialize() {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        sb.append("created ").append(created).append('\n');
        sb.append("threshold ").append(threshold).append('\n');
        for (float[] p : prints) {
            sb.append("print");
            for (float x : p) sb.append(' ').append(x);
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Null when the text isn't a readable profile (or its prints don't match each other). */
    static VoiceProfile parse(String text) {
        if (text == null) return null;
        String[] lines = text.split("\n");
        if (lines.length == 0 || !HEADER.equals(lines[0].trim())) return null;
        long created = 0;
        float threshold = VoiceMath.DEFAULT_THRESHOLD;
        List<float[]> prints = new ArrayList<>();
        try {
            for (int i = 1; i < lines.length; i++) {
                String[] parts = lines[i].trim().split(" ");
                switch (parts[0]) {
                    case "created":
                        created = Long.parseLong(parts[1]);
                        break;
                    case "threshold":
                        threshold = VoiceMath.clamp(Float.parseFloat(parts[1]), VoiceMath.MIN_THRESHOLD, VoiceMath.STRICTEST);
                        break;
                    case "print":
                        float[] p = new float[parts.length - 1];
                        for (int k = 1; k < parts.length; k++) p[k - 1] = Float.parseFloat(parts[k]);
                        if (p.length == 0 || (!prints.isEmpty() && p.length != prints.get(0).length)) return null;
                        prints.add(p);
                        break;
                    default:
                        // a newer field: ignore
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        return prints.isEmpty() ? null : new VoiceProfile(prints, threshold, created);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%d phrases, %d values, threshold %.3f", prints.size(),
                average.length, threshold);
    }

    // ------------------------------------------------------------------ on the phone

    private static final Object LOCK = new Object();
    private static VoiceProfile cached;
    private static boolean loaded;

    static File file(Context context) {
        return new File(SpeakerModel.dir(context), "owner.txt");
    }

    /** The owner's voice, or null when it hasn't been learned (read once, then kept in memory). */
    public static VoiceProfile load(Context context) {
        synchronized (LOCK) {
            if (loaded) return cached;
            AtomicFile f = new AtomicFile(file(context));
            try {
                cached = parse(new String(f.readFully(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                cached = null; // never learned
            }
            loaded = true;
            return cached;
        }
    }

    static boolean save(Context context, VoiceProfile profile) {
        synchronized (LOCK) {
            File target = file(context);
            File dir = target.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return false;
            AtomicFile f = new AtomicFile(target);
            FileOutputStream out = null;
            try {
                out = f.startWrite();
                out.write(profile.serialize().getBytes(StandardCharsets.UTF_8));
                f.finishWrite(out);
                cached = profile;
                loaded = true;
                return true;
            } catch (IOException e) {
                Log.e(TAG, "Couldn't save the voice profile", e);
                if (out != null) f.failWrite(out);
                return false;
            }
        }
    }

    static void delete(Context context) {
        synchronized (LOCK) {
            new AtomicFile(file(context)).delete();
            cached = null;
            loaded = true;
        }
    }
}
