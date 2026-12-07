package com.example.voiceassistant.features.survival;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The decisions and the wording of the "Hey Jarvis keeps listening" feature, with no Android types so
 * JVM tests cover them: heartbeat staleness, what an exit reason means, whether to restart or only
 * notify, when to show the "stopped" banner, and what Jarvis says (English and Tamil).
 */
public final class SurvivalLogic {
    private SurvivalLogic() {}

    /** The service writes the heartbeat this often. */
    public static final long HEARTBEAT_MS = 60_000L;
    /** Three missed beats: stale. (Beats pause while the phone is in deep sleep, so this is a hint, never proof.) */
    public static final long STALE_MS = 3 * HEARTBEAT_MS;
    /** The watchdog alarm interval. */
    public static final long WATCHDOG_MS = 15 * 60_000L;
    /** A stop older than this is no longer shown as a banner. */
    public static final long BANNER_WINDOW_MS = 24L * 60 * 60 * 1000;
    /** ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE. */
    public static final int IMPORTANCE_FGS = 125;

    // ApplicationExitInfo.REASON_* (copied so tests run without Android).
    public static final int EXIT_SELF = 1;
    public static final int SIGNALED = 2;
    public static final int LOW_MEMORY = 3;
    public static final int CRASH = 4;
    public static final int CRASH_NATIVE = 5;
    public static final int ANR = 6;
    public static final int INITIALIZATION_FAILURE = 7;
    public static final int PERMISSION_CHANGE = 8;
    public static final int EXCESSIVE_RESOURCE_USAGE = 9;
    public static final int USER_REQUESTED = 10;
    public static final int USER_STOPPED = 11;
    public static final int DEPENDENCY_DIED = 12;
    public static final int OTHER = 13;
    public static final int FREEZER = 14;
    public static final int PACKAGE_STATE_CHANGE = 15;
    public static final int PACKAGE_UPDATED = 16;

    // ------------------------------------------------------------------ heartbeat

    /** True when there is no heartbeat yet or the last one is older than {@link #STALE_MS}. */
    public static boolean heartbeatStale(long lastBeat, long now) {
        return lastBeat <= 0 || now - lastBeat > STALE_MS;
    }

    // ------------------------------------------------------------------ exit reasons

    /** Exits that were not Jarvis or an app update closing itself. */
    public static boolean unexpectedReason(int reason) {
        switch (reason) {
            case EXIT_SELF:
            case PERMISSION_CHANGE:
            case USER_STOPPED:
            case PACKAGE_STATE_CHANGE:
            case PACKAGE_UPDATED:
                return false;
            default:
                return true;
        }
    }

    /** An unexpected exit of a process that was running the listening service (not a cached, idle process). */
    public static boolean listeningStop(ExitRecord r) {
        return r != null && unexpectedReason(r.reason) && r.importance > 0 && r.importance <= IMPORTANCE_FGS;
    }

    public static ExitRecord lastListeningStop(List<ExitRecord> records) {
        ExitRecord last = null;
        if (records != null) {
            for (ExitRecord r : records) {
                if (listeningStop(r) && (last == null || r.timestamp > last.timestamp)) last = r;
            }
        }
        return last;
    }

    /** Listening stops on the same local calendar day as {@code now}. */
    public static int stopsToday(List<ExitRecord> records, long now, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        int n = 0;
        if (records != null) {
            for (ExitRecord r : records) {
                if (listeningStop(r) && Instant.ofEpochMilli(r.timestamp).atZone(zone).toLocalDate().equals(today)) n++;
            }
        }
        return n;
    }

    /** Listening stops in the last {@code windowMs}. */
    public static int stopsWithin(List<ExitRecord> records, long now, long windowMs) {
        int n = 0;
        if (records != null) {
            for (ExitRecord r : records) {
                if (listeningStop(r) && now - r.timestamp <= windowMs && r.timestamp <= now) n++;
            }
        }
        return n;
    }

    public static String reasonName(int reason) {
        switch (reason) {
            case EXIT_SELF: return "exit-self";
            case SIGNALED: return "signaled";
            case LOW_MEMORY: return "low-memory";
            case CRASH: return "crash";
            case CRASH_NATIVE: return "native-crash";
            case ANR: return "not-responding";
            case INITIALIZATION_FAILURE: return "init-failure";
            case PERMISSION_CHANGE: return "permission-change";
            case EXCESSIVE_RESOURCE_USAGE: return "excessive-resources";
            case USER_REQUESTED: return "user-requested";
            case USER_STOPPED: return "user-stopped";
            case DEPENDENCY_DIED: return "dependency-died";
            case FREEZER: return "frozen";
            case PACKAGE_STATE_CHANGE: return "package-state-change";
            case PACKAGE_UPDATED: return "app-updated";
            default: return "other";
        }
    }

    /** A stop reason as spoken words (Tamil replies never read out the English token). */
    public static String reasonSpoken(int reason, boolean tamil) {
        switch (reason) {
            case USER_REQUESTED: return tamil ? "Samsung அல்லது பயனர் நிறுத்தம்" : "stopped on request, by Samsung or a user";
            case LOW_MEMORY: return tamil ? "நினைவகம் குறைவு" : "low memory";
            case CRASH:
            case CRASH_NATIVE: return tamil ? "செயலிழப்பு" : "a crash";
            case ANR: return tamil ? "பதிலளிக்கவில்லை" : "not responding";
            case INITIALIZATION_FAILURE: return tamil ? "தொடங்குவதில் பிழை" : "a start-up failure";
            case EXCESSIVE_RESOURCE_USAGE: return tamil ? "அதிக வளப் பயன்பாடு" : "using too many resources";
            case FREEZER: return tamil ? "battery சேமிப்புக்காக உறைவு" : "frozen to save battery";
            case SIGNALED: return tamil ? "Android நிறுத்தம்" : "killed by the system";
            case DEPENDENCY_DIED: return tamil ? "சார்ந்த சேவை நின்றது" : "a service it needs stopped";
            case EXIT_SELF: return tamil ? "தானாக மூடியது" : "closed itself";
            case PERMISSION_CHANGE: return tamil ? "அனுமதி மாற்றம்" : "a permission change";
            case USER_STOPPED: return tamil ? "Force stop" : "a force stop";
            case PACKAGE_STATE_CHANGE:
            case PACKAGE_UPDATED: return tamil ? "ஆப் புதுப்பிப்பு" : "an app update";
            default: return tamil ? "தெரியாத காரணம்" : "an unknown reason";
        }
    }

    // ------------------------------------------------------------------ restart or notify

    public enum Action { NOTHING, TRY_RESTART, NOTIFY_ONLY }

    /**
     * What the 15-minute watchdog does. Nothing when the user has paused Jarvis off or it is running.
     * Without the microphone permission a restart cannot work, so only a notification is posted. Otherwise
     * a restart is tried; on Android 14+ a microphone service may not start from the background, so the
     * caller falls back to the notification when the start is refused.
     */
    public static Action watchdogAction(boolean assistantEnabled, boolean running, boolean micGranted) {
        if (!assistantEnabled || running) return Action.NOTHING;
        return micGranted ? Action.TRY_RESTART : Action.NOTIFY_ONLY;
    }

    /** The stopped notification is posted once per stop: a new stop has a newer episode key. */
    public static boolean shouldNotify(long episode, long lastNotifiedEpisode) {
        return episode > lastNotifiedEpisode;
    }

    /**
     * Whether a reboot or an app update should bring Jarvis back (and so book the watchdog). The same rule
     * BootReceiver uses: an update always restarts a Jarvis that was on; a reboot only when "start on boot" is on.
     */
    public static boolean restartAfterBoot(boolean assistantEnabled, boolean replaced, boolean startOnBoot) {
        return assistantEnabled && (replaced || startOnBoot);
    }

    /** The "Keep Jarvis listening" checklist opens by itself once: after the mic is granted, never after Done or a first showing. */
    public static boolean offerWizard(boolean micGranted, long wizardDoneAt, long wizardOfferedAt) {
        return micGranted && wizardDoneAt <= 0 && wizardOfferedAt <= 0;
    }

    /** One stop's identity: the last heartbeat (it stays the same while Jarvis stays dead), or 1 when there never was one. */
    public static long episodeKey(long lastBeat) {
        return lastBeat > 0 ? lastBeat : 1L;
    }

    // ------------------------------------------------------------------ the Listening / Paused / Stopped tile

    /** TAP_ONLY: running, but "active listening" is off, so the wake word is not armed (a tap still works). */
    public enum Listen { LISTENING, PAUSED, TAP_ONLY, STOPPED }

    /**
     * {@code paused} is the service's own paused-or-suspended flag, not its current state: a paused Jarvis
     * that was tapped is BUSY while it answers, and must still say it is paused.
     */
    public static Listen tile(boolean running, boolean paused, boolean activeListening) {
        if (!running) return Listen.STOPPED;
        if (paused) return Listen.PAUSED;
        return activeListening ? Listen.LISTENING : Listen.TAP_ONLY;
    }

    public static Listen tile(boolean running, boolean paused) {
        return tile(running, paused, true);
    }

    public static String tileLabel(Listen l, boolean tamil) {
        switch (l) {
            case LISTENING: return tamil ? "கேட்கிறேன்" : "Listening";
            case PAUSED: return tamil ? "இடைநிறுத்தம்" : "Paused";
            case TAP_ONLY: return tamil ? "தட்டினால் மட்டும்" : "On tap only";
            default: return tamil ? "நின்றுவிட்டது" : "Stopped";
        }
    }

    // ------------------------------------------------------------------ the banner

    /** The banner line, or null when nothing needs attention (no recent unexpected stop, or already dismissed). */
    public static String banner(List<ExitRecord> records, long dismissedAt, long now, ZoneId zone, boolean tamil) {
        ExitRecord r = lastListeningStop(records);
        if (r == null || r.timestamp <= dismissedAt || now - r.timestamp > BANNER_WINDOW_MS || r.timestamp > now) return null;
        String at = hhmm(r.timestamp, zone);
        switch (r.reason) {
            case USER_REQUESTED:
                return tamil ? at + "-க்கு Samsung நிறுத்திவிட்டது, சரிசெய்ய தட்டுங்கள்" : "Stopped by Samsung at " + at + ", tap to fix";
            case LOW_MEMORY:
                return tamil ? at + "-க்கு நினைவகம் குறைந்ததால் Android மூடிவிட்டது, சரிசெய்ய தட்டுங்கள்"
                        : "Closed by Android to free memory at " + at + ", tap to fix";
            case CRASH:
            case CRASH_NATIVE:
            case INITIALIZATION_FAILURE:
                return tamil ? at + "-க்கு Jarvis செயலிழந்தது, தட்டுங்கள்" : "Jarvis crashed at " + at + ", tap to see what to do";
            case ANR:
                return tamil ? at + "-க்கு Jarvis பதிலளிக்கவில்லை, தட்டுங்கள்" : "Jarvis stopped responding at " + at + ", tap to see what to do";
            default:
                return tamil ? at + "-க்கு Android நிறுத்திவிட்டது, சரிசெய்ய தட்டுங்கள்" : "Stopped by Android at " + at + ", tap to fix";
        }
    }

    public static String hhmm(long ts, ZoneId zone) {
        return DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(Instant.ofEpochMilli(ts).atZone(zone));
    }

    // ------------------------------------------------------------------ what Jarvis says

    /** "Are you listening". */
    public static String listeningAnswer(Listen l, String wakeWord, boolean tamil) {
        String w = wakeWord == null || wakeWord.trim().isEmpty() ? "Hey Jarvis" : wakeWord.trim();
        switch (l) {
            case LISTENING:
                return tamil ? "ஆமாம், கேட்டுக்கொண்டிருக்கிறேன். \"" + w + "\" என்று சொல்லுங்கள்."
                        : "Yes, I'm listening. Just say \"" + w + "\".";
            case PAUSED:
                return tamil ? "இல்லை, இப்போது இடைநிறுத்தத்தில் இருக்கிறேன். அறிவிப்பிலோ செயலியிலோ Resume தட்டுங்கள்."
                        : "Not right now, I'm paused. Tap Resume in the notification or the app.";
            case TAP_ONLY:
                return tamil ? "நான் இயங்குகிறேன், ஆனால் wake word அணைந்திருக்கிறது; தட்டினால் மட்டுமே கேட்பேன். Settings-இல் Active listening-ஐ இயக்குங்கள்."
                        : "I'm running, but the wake word is off, so I only listen when you tap. Turn on active listening in Settings.";
            default:
                return tamil ? "இல்லை, நின்றுவிட்டேன். செயலியைத் திறந்தால் மீண்டும் தொடங்குவேன்."
                        : "No, I've stopped. Open the app and I'll start again.";
        }
    }

    /** "Why did you stop". */
    public static String whyStopped(List<ExitRecord> records, long now, ZoneId zone, boolean tamil) {
        ExitRecord r = lastListeningStop(records);
        if (r == null) {
            return tamil ? "நான் நின்றதாக எந்தப் பதிவும் இல்லை." : "I haven't recorded any unexpected stop.";
        }
        String at = hhmm(r.timestamp, zone);
        boolean today = Instant.ofEpochMilli(r.timestamp).atZone(zone).toLocalDate()
                .equals(Instant.ofEpochMilli(now).atZone(zone).toLocalDate());
        String day = today ? "" : (tamil ? " (" + Instant.ofEpochMilli(r.timestamp).atZone(zone).toLocalDate() + ")"
                : " on " + Instant.ofEpochMilli(r.timestamp).atZone(zone).toLocalDate());
        String why;
        switch (r.reason) {
            case USER_REQUESTED:
                why = tamil ? "யாரோ ஆப்பை நிறுத்தும்படி Android-க்குச் சொன்னதாகப் பதிவு. Samsung-இன் memory clean, Close all அல்லது Force stop-ஆக இருக்கலாம்; எது என்று என்னால் சொல்ல முடியாது."
                        : "Android recorded a stop on request. That is Samsung's memory clean or Stop app, Close all, or a force stop; I can't tell which.";
                break;
            case LOW_MEMORY:
                why = tamil ? "போனில் நினைவகம் குறைந்ததால் Android என்னை மூடிவிட்டது."
                        : "Android closed me to free memory.";
                break;
            case CRASH:
            case CRASH_NATIVE:
                why = tamil ? "நான் செயலிழந்தேன். பிழை பதிவாகியிருக்கிறது." : "I crashed. The error is saved in the log.";
                break;
            case ANR:
                why = tamil ? "நான் பதிலளிக்காமல் நின்றதால் Android மூடியது." : "I stopped responding, so Android closed me.";
                break;
            case EXCESSIVE_RESOURCE_USAGE:
                why = tamil ? "அதிகமாக வளங்களைப் பயன்படுத்தியதாக Android மூடியது." : "Android closed me for using too many resources.";
                break;
            case FREEZER:
                why = tamil ? "Android என்னை உறைய வைத்துவிட்டது (battery சேமிப்பு)." : "Android froze me to save battery.";
                break;
            default:
                why = tamil ? "Android என்னை நிறுத்தியது (காரணம்: " + reasonSpoken(r.reason, true) + ")."
                        : "Android stopped me (reason: " + reasonSpoken(r.reason, false) + ").";
        }
        int n = stopsWithin(records, now, 3L * 24 * 60 * 60 * 1000);
        String count = n > 1 ? (tamil ? " கடந்த மூன்று நாட்களில் " + n + " முறை நின்றிருக்கிறேன்." : " That is " + n + " stops in the last three days.") : "";
        String fix = n > 1 ? (tamil ? " Settings-இல் Jarvis-க்கு Unrestricted கொடுத்தால் குறையும்." : " Setting Jarvis to Unrestricted battery use helps.") : "";
        return (tamil ? "கடைசியாக " + at + day + "-க்கு நின்றேன். " : "I last stopped at " + at + day + ". ") + why + count + fix;
    }

    /** A reply cut off this recently explains a bare "why did you stop". */
    public static final long CUT_OFF_WINDOW_MS = 5 * 60_000L;
    /** A process stop this recent may be what a bare "why did you stop" means. */
    public static final long RECENT_STOP_MS = 6L * 60 * 60 * 1000;

    /**
     * The bare "why did you stop", "why are you not answering", "why are you silent". Jarvis is answering, so
     * it is running: these usually mean a reply was cut off or missed, not the process history. A reply
     * cut off in the last few minutes is named first; then a real stop in the last few hours; otherwise
     * Jarvis says it is running and asks for the words again (never "no stop recorded" as if all was well).
     */
    public static String whyMaybe(List<ExitRecord> records, long now, long lastCutOffAt, ZoneId zone, boolean tamil) {
        ExitRecord r = lastListeningStop(records);
        boolean cutOff = lastCutOffAt > 0 && now - lastCutOffAt <= CUT_OFF_WINDOW_MS && lastCutOffAt <= now;
        if (cutOff && (r == null || r.timestamp < lastCutOffAt)) {
            return tamil ? "என் பதில் இடையில் நிறுத்தப்பட்டது (நீங்கள் பேசினீர்கள், அல்லது தட்டினீர்கள், அல்லது வேறு ஒலி வந்தது). மீண்டும் கேட்க \"repeat\" என்று சொல்லுங்கள்."
                    : "My reply was interrupted: I heard you, a tap stopped it, or something else took the audio. Say \"repeat\" to hear it again.";
        }
        if (r != null && now - r.timestamp <= RECENT_STOP_MS && r.timestamp <= now) {
            return whyStopped(records, now, zone, tamil);
        }
        return tamil ? "நான் இப்போது இயங்குகிறேன், கேட்கிறேன். நீங்கள் சொன்னதை நான் தவறவிட்டிருக்கலாம்; தயவுசெய்து மீண்டும் சொல்லுங்கள்."
                : "I'm running and listening now. I may have missed what you said; please say it again.";
    }

    /** What the health check knows. */
    public static final class Facts {
        /** When the facts were read (0: unknown, then dates and ages are left out). */
        public long now;
        public boolean running;
        /** The service's paused or suspended flag (not its current state). */
        public boolean paused;
        /** "Active listening" (the wake word) is on; off means Jarvis listens only on a tap. */
        public boolean activeListening = true;
        /** Milliseconds since the service started, or -1 when it is not running. */
        public long uptimeMs = -1;
        public long heartbeatAgeMs = -1;
        public boolean mic;
        public boolean accessibility;
        public boolean overlay;
        public boolean batteryUnrestricted;
        public boolean notifications;
        public int stopsToday;
        public ExitRecord lastStop;
        /** The class name of the last crash-log error (never its message), or null. */
        public String lastError;
        /** When that error was written, or 0 when unknown. */
        public long lastErrorAt;
    }

    /** An old error is not reported as if it were current. */
    public static final long ERROR_MAX_AGE_MS = 3L * 24 * 60 * 60 * 1000;

    /** The last error in a crash log: only its simple class name, and when it was written. */
    public static final class LastError {
        public final String name;
        public final long at;

        LastError(String name, long at) {
            this.name = name;
            this.at = at;
        }
    }

    private static final java.util.regex.Pattern HEADER =
            java.util.regex.Pattern.compile("^=== (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2})");
    private static final java.util.regex.Pattern THROWABLE =
            java.util.regex.Pattern.compile("^(?:Caused by: |Suppressed: )?(?:[a-zA-Z_$][\\w$]*\\.)*([A-Z][\\w$]*(?:Exception|Error|Throwable))(?::.*)?$");

    /**
     * The tail of CrashLog: the last throwable line (the root cause, "Caused by: ...", comes last), reduced
     * to its simple class name. The exception message is never kept: it can hold a phone number, a URL or
     * a query. {@code fallbackAt} (the file's time) is used when the "=== date" header was cut off.
     */
    public static LastError lastError(String tail, long fallbackAt, ZoneId zone) {
        if (tail == null || tail.isEmpty()) return null;
        String[] lines = tail.split("\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            java.util.regex.Matcher m = THROWABLE.matcher(lines[i].trim());
            if (!m.matches()) continue;
            long at = fallbackAt;
            for (int j = i; j >= 0; j--) {
                java.util.regex.Matcher h = HEADER.matcher(lines[j].trim());
                if (h.find()) {
                    try {
                        at = java.time.LocalDateTime.parse(h.group(1).replace(' ', 'T')).atZone(zone).toInstant().toEpochMilli();
                    } catch (RuntimeException ignored) {
                        // keep the fallback
                    }
                    break;
                }
            }
            return new LastError(m.group(1), at);
        }
        return null;
    }

    /** Where the battery and notification switches are, as the Settings button is labelled in each language. */
    static final String WHERE_EN = "Settings > Keep Jarvis listening";
    static final String WHERE_TA = "Settings > Jarvis-ஐ விழித்திருக்க வைக்கவும்";

    private static boolean sameDay(long a, long b, ZoneId zone) {
        return Instant.ofEpochMilli(a).atZone(zone).toLocalDate().equals(Instant.ofEpochMilli(b).atZone(zone).toLocalDate());
    }

    private static String date(long ts, ZoneId zone) {
        return Instant.ofEpochMilli(ts).atZone(zone).toLocalDate().toString();
    }

    public static String duration(long ms, boolean tamil) {
        long mins = Math.max(0, ms) / 60_000L;
        long h = mins / 60;
        long m = mins % 60;
        if (h >= 48) return tamil ? (h / 24) + " நாட்கள்" : (h / 24) + " days";
        if (h > 0) return tamil ? h + " மணி " + m + " நிமிடம்" : h + (h == 1 ? " hour " : " hours ") + m + (m == 1 ? " minute" : " minutes");
        return tamil ? m + " நிமிடம்" : m + (m == 1 ? " minute" : " minutes");
    }

    /** "Jarvis health check". */
    public static String healthReport(Facts f, ZoneId zone, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        Listen l = tile(f.running, f.paused, f.activeListening);
        sb.append(tamil ? "நிலை: " : "Status: ").append(tileLabel(l, tamil));
        if (f.running && f.uptimeMs >= 0) {
            sb.append(tamil ? ", " + duration(f.uptimeMs, true) + " ஆக இயங்குகிறது. " : ", up for " + duration(f.uptimeMs, false) + ". ");
        } else {
            sb.append(". ");
        }
        if (l == Listen.TAP_ONLY) {
            sb.append(tamil ? "Active listening அணைந்திருக்கிறது; \"Hey Jarvis\" வேலை செய்யாது. " : "Active listening is off, so \"Hey Jarvis\" won't work. ");
        }
        if (f.lastStop != null) {
            String at = hhmm(f.lastStop.timestamp, zone);
            boolean today = f.now <= 0 || sameDay(f.lastStop.timestamp, f.now, zone);
            String day = today ? "" : (tamil ? " (" + date(f.lastStop.timestamp, zone) + ")" : " on " + date(f.lastStop.timestamp, zone));
            sb.append(tamil ? "கடைசியாக " + at + day + "-க்கு நின்றேன் (" + reasonSpoken(f.lastStop.reason, true) + "). "
                    : "Last stop at " + at + day + " (" + reasonSpoken(f.lastStop.reason, false) + "). ");
        } else {
            sb.append(tamil ? "நின்ற பதிவு இல்லை. " : "No stops recorded. ");
        }
        sb.append(tamil ? "இன்று எதிர்பாராமல் நின்றது " + f.stopsToday + " முறை. " : "Unexpected stops today: " + f.stopsToday + ". ");
        sb.append(tamil ? "மைக்: " : "Microphone ").append(f.mic ? (tamil ? "சரி" : "ok") : (tamil ? "அனுமதி இல்லை" : "not allowed")).append(", ");
        sb.append(tamil ? "Accessibility: " : "accessibility ").append(f.accessibility ? (tamil ? "ஆன்" : "on") : (tamil ? "ஆஃப்" : "off")).append(", ");
        sb.append(tamil ? "Overlay: " : "overlay ").append(f.overlay ? (tamil ? "ஆன்" : "on") : (tamil ? "ஆஃப்" : "off")).append(", ");
        sb.append(tamil ? "Battery: " : "battery ").append(f.batteryUnrestricted ? (tamil ? "Unrestricted" : "unrestricted") : (tamil ? "கட்டுப்படுத்தப்பட்டது" : "restricted")).append(". ");
        boolean hasError = f.lastError != null && !f.lastError.isEmpty();
        boolean oldError = hasError && f.now > 0 && f.lastErrorAt > 0 && f.now - f.lastErrorAt > ERROR_MAX_AGE_MS;
        if (hasError && !oldError) {
            String when = "";
            if (f.now > 0 && f.lastErrorAt > 0) {
                boolean today = sameDay(f.lastErrorAt, f.now, zone);
                when = tamil ? " (" + (today ? "இன்று " + hhmm(f.lastErrorAt, zone) : date(f.lastErrorAt, zone)) + ")"
                        : (today ? ", today at " + hhmm(f.lastErrorAt, zone) : ", on " + date(f.lastErrorAt, zone));
            }
            sb.append(tamil ? "கடைசிப் பிழை: " : "Last error: ").append(f.lastError).append(when).append('.');
        } else if (oldError) {
            sb.append(tamil ? "கடந்த மூன்று நாட்களில் பிழை இல்லை." : "No errors in the last three days.");
        } else {
            sb.append(tamil ? "பிழை எதுவும் இல்லை." : "No errors logged.");
        }
        if (!f.notifications) {
            sb.append(tamil ? " அறிவிப்புகள் அணைந்திருக்கின்றன, அதனால் நான் நின்றால் உங்களுக்குச் சொல்ல முடியாது. " + WHERE_TA + "-இல் இயக்குங்கள்."
                    : " Notifications are off, so I can't warn you when I stop. Turn them on in " + WHERE_EN + ".");
        }
        if (!f.batteryUnrestricted) {
            sb.append(tamil ? " Battery-ஐ Unrestricted ஆக்கினால் நான் நிற்பது குறையும்: " + WHERE_TA + "."
                    : " Setting battery to unrestricted would help me stay alive: " + WHERE_EN + ".");
        }
        return sb.toString().trim();
    }
}
