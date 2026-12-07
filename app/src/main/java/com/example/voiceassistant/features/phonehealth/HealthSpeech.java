package com.example.voiceassistant.features.phonehealth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everything the phone health check says, in English and Tamil. Short, warm, honest. */
final class HealthSpeech {
    private HealthSpeech() {}

    // ------------------------------------------------------------------ pieces

    static String storage(Snapshot s, boolean ta) {
        if (s.totalBytes <= 0 || s.freeBytes < 0) return "";
        String free = Sizes.bytes(s.freeBytes), total = Sizes.bytes(s.totalBytes);
        if (s.storageLow()) {
            return ta ? "சேமிப்பகம் கிட்டத்தட்ட நிரம்பிவிட்டது: " + total + "-இல் " + free + " மட்டுமே காலியாக உள்ளது."
                    : "Storage is getting tight: only " + free + " free out of " + total + ".";
        }
        return ta ? total + "-இல் " + free + " காலியாக உள்ளது." : "You've got " + free + " free out of " + total + ".";
    }

    static String healthWord(int health, boolean ta) {
        switch (health) {
            case 2: return ta ? "நன்றாக உள்ளது" : "good";
            case 3: return ta ? "அதிக சூடாக உள்ளது" : "overheating";
            case 4: return ta ? "பழுதாகிவிட்டது" : "worn out";
            case 5: return ta ? "அதிக மின்னழுத்தம்" : "over voltage";
            case 6: return ta ? "ஏதோ பிரச்சனை" : "reporting a fault";
            case 7: return ta ? "மிகக் குளிர்ச்சியாக உள்ளது" : "too cold";
            default: return "";
        }
    }

    static String battery(Snapshot s, boolean ta) {
        if (s.batteryPct < 0) return "";
        StringBuilder b = new StringBuilder();
        String health = healthWord(s.batteryHealth, ta);
        boolean hasTemp = !Double.isNaN(s.batteryTempC);
        String temp = hasTemp ? String.valueOf(Math.round(s.batteryTempC)) : "";
        if (ta) {
            b.append("பேட்டரி ").append(s.batteryPct).append(" சதவீதம்").append(s.charging ? ", சார்ஜ் ஆகிறது" : "");
            if (!health.isEmpty()) b.append(", ஆரோக்கியம் ").append(health);
            if (hasTemp) b.append(", ").append(temp).append(" டிகிரி");
            b.append('.');
            if (hasTemp && s.batteryTempC >= 40) b.append(" கொஞ்சம் சூடாக உள்ளது; சிறிது ஓய்வு கொடுங்கள்.");
        } else {
            b.append("Battery's at ").append(s.batteryPct).append(" percent").append(s.charging ? " and charging" : "");
            if (!health.isEmpty()) b.append(", health ").append(health);
            if (hasTemp) b.append(", ").append(temp).append(" degrees");
            b.append('.');
            if (hasTemp && s.batteryTempC >= 40) b.append(" It's running warm, so give it a little rest.");
        }
        if (s.cycles > 0) {
            b.append(ta ? " இதுவரை " + s.cycles + " சார்ஜ் சுழற்சிகள்." : " It's been through " + s.cycles + " charge cycles.");
        }
        return b.toString();
    }

    static String caches(Snapshot s, boolean ta) {
        if (!s.usageAccess) return "";
        List<AppStat> hogs = s.cacheHogs();
        if (hogs.isEmpty()) return ta ? "செயலிகளின் cache சிறியதாகவே உள்ளது." : "App caches are small, nothing to worry about.";
        long total = AppPicks.totalCache(s.apps);
        AppStat top = hogs.get(0);
        return ta ? "செயலிகள் மொத்தம் " + Sizes.bytes(total) + " cache வைத்துள்ளன; அதிகம் " + top.label + ", " + Sizes.bytes(top.cacheBytes) + "."
                : "Apps are holding " + Sizes.bytes(total) + " of cache; " + top.label + " has the most, " + Sizes.bytes(top.cacheBytes) + ".";
    }

    static String usage(Snapshot s, boolean ta) {
        if (!s.usageAccess) return "";
        List<AppStat> top = s.topForeground();
        if (top.isEmpty()) return "";
        AppStat a = top.get(0);
        return ta ? "இன்று அதிகம் பயன்படுத்தியது " + a.label + ", " + Sizes.duration(a.foregroundTodayMs, true) + "."
                : "Today you've used " + a.label + " the most, " + Sizes.duration(a.foregroundTodayMs, false) + ".";
    }

    static String unusedCount(Snapshot s, boolean ta) {
        if (!s.usageAccess) return "";
        int n = s.unused().size();
        if (n == 0) return "";
        if (ta) return n + " செயலிகளை ஒரு மாதமாகத் திறக்கவே இல்லை.";
        return n == 1 ? "One app hasn't been opened in over a month." : n + " apps haven't been opened in over a month.";
    }

    static String files(Snapshot s, boolean ta) {
        if (!s.filesVisible) return "";
        List<String> parts = new ArrayList<>();
        List<MediaFile> old = s.oldDownloads();
        if (!old.isEmpty()) {
            parts.add(ta ? "Downloads-இல் 3 மாதத்துக்கு மேல் பழைய " + old.size() + " பெரிய கோப்புகள், " + Sizes.bytes(FileFinder.total(old))
                    : count(old.size(), "old big download") + " in Downloads, " + Sizes.bytes(FileFinder.total(old)));
        }
        if (!s.duplicates.isEmpty()) {
            parts.add(ta ? s.duplicates.size() + " நகல் WhatsApp கோப்புகள், " + Sizes.bytes(FileFinder.total(s.duplicates))
                    : count(s.duplicates.size(), "duplicate WhatsApp file") + ", " + Sizes.bytes(FileFinder.total(s.duplicates)));
        }
        List<FileFinder.Folder> big = FileFinder.biggestFolders(s.files, 1);
        String folder = "";
        if (!big.isEmpty() && big.get(0).bytes >= 200 * Sizes.MB) {
            FileFinder.Folder f = big.get(0);
            folder = ta ? " பெரிய folder " + f.name + ", " + Sizes.bytes(f.bytes) + "."
                    : " The biggest folder is " + f.name + " at " + Sizes.bytes(f.bytes) + ".";
        }
        if (parts.isEmpty()) return folder.trim();
        return (ta ? "கவனிக்க வேண்டியவை: " : "I found ") + Sizes.join(parts, ta) + "." + folder;
    }

    private static String count(int n, String noun) {
        return (n == 1 ? "one " + noun : n + " " + noun + "s");
    }

    static String noUsageAccess(boolean ta) {
        return ta ? "எந்தச் செயலிகள் அதிகம் இடம் பிடிக்கின்றன, எவை பயன்படவில்லை என்று பார்க்க 'Usage access' அனுமதி தேவை."
                : "To see app caches and which apps you use, I need Usage access.";
    }

    // ------------------------------------------------------------------ whole answers

    /** "How's my phone": storage, battery, caches, today's top app, unused apps, files. */
    static String report(Snapshot s, boolean ta) {
        List<String> lines = new ArrayList<>();
        add(lines, storage(s, ta));
        add(lines, battery(s, ta));
        add(lines, caches(s, ta));
        add(lines, usage(s, ta));
        add(lines, unusedCount(s, ta));
        add(lines, files(s, ta));
        if (!s.usageAccess) add(lines, noUsageAccess(ta));
        if (lines.isEmpty()) return ta ? "போனின் நிலையைப் படிக்க முடியவில்லை." : "I couldn't read much about the phone just now.";
        return String.join(" ", lines);
    }

    /** "What's draining my battery": level and health, today's heavy apps, background runners, and the honest limit. */
    static String batteryReport(Snapshot s, boolean ta) {
        List<String> lines = new ArrayList<>();
        add(lines, battery(s, ta));
        if (!s.usageAccess) {
            add(lines, ta ? "எந்தச் செயலிகள் அதிகம் ஓடுகின்றன என்று பார்க்க 'Usage access' அனுமதி தேவை."
                    : "To see which apps ran the most today, I need Usage access.");
            return String.join(" ", lines);
        }
        List<AppStat> top = s.topForeground();
        if (top.isEmpty()) {
            add(lines, ta ? "இன்று எந்தச் செயலியும் அதிகம் ஓடவில்லை." : "No app has had a lot of screen time today.");
        } else {
            List<String> names = new ArrayList<>();
            for (AppStat a : top) names.add(a.label + " " + Sizes.duration(a.foregroundTodayMs, ta));
            add(lines, ta ? "இன்று திரையில் அதிகம் இருந்தவை: " + Sizes.join(names, true) + "."
                    : "On screen the most today: " + Sizes.join(names, false) + ".");
        }
        List<AppStat> bg = s.backgroundRunners();
        if (!bg.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (AppStat a : bg) names.add(a.label + " " + Sizes.duration(a.serviceTodayMs, ta));
            add(lines, ta ? "பின்னணியில் நீண்ட நேரம் ஓடியவை: " + Sizes.join(names, true) + "."
                    : "Running in the background for a long time: " + Sizes.join(names, false) + ".");
        }
        add(lines, ta ? "Android ஒவ்வொரு செயலியின் சரியான பேட்டரி அளவை மற்ற செயலிகளுக்குக் காட்டாது; இது பயன்பாட்டு நேரத்திலிருந்து."
                : "Android doesn't give other apps exact battery figures per app, so this is from how long each one ran.");
        return String.join(" ", lines);
    }

    /** "Which apps don't I use": the count and up to five names with how long. */
    static String unusedReport(Snapshot s, boolean ta) {
        if (!s.usageAccess) return noUsageAccess(ta);
        List<AppStat> unused = s.unused();
        if (unused.isEmpty()) {
            return ta ? "நீங்கள் நிறுவிய எல்லாச் செயலிகளையும் இந்த மாதம் பயன்படுத்தியிருக்கிறீர்கள்."
                    : "You've opened every app you installed in the last month. Nothing's gathering dust.";
        }
        List<String> names = new ArrayList<>();
        for (int i = 0; i < Math.min(5, unused.size()); i++) names.add(unusedName(unused.get(i), s.now, ta));
        String more = unused.size() > 5 ? (ta ? ", இன்னும் " + (unused.size() - 5) : ", and " + (unused.size() - 5) + " more") : "";
        if (ta) return unused.size() + " செயலிகளை ஒரு மாதமாகத் திறக்கவில்லை: " + Sizes.join(names, true) + more + ".";
        return (unused.size() == 1 ? "One app" : unused.size() + " apps") + " haven't been opened in over a month: "
                + Sizes.join(names, false) + more + ".";
    }

    static String unusedName(AppStat a, long now, boolean ta) {
        int days = AppPicks.daysUnused(a, now);
        if (days < 0) return a.label + (ta ? " (திறக்கவே இல்லை)" : " (never opened)");
        if (days >= 60) {
            int months = days / 30;
            return a.label + (ta ? " (" + months + " மாதம்)" : " (" + months + " months)");
        }
        return a.label + (ta ? " (" + days + " நாள்)" : " (" + days + " days)");
    }

    /** "Big files" / "clean my downloads": folders and what could go. */
    static String filesReport(Snapshot s, boolean ta) {
        if (!s.filesVisible) {
            return ta ? "கோப்புகளைப் பார்க்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்."
                    : "I can't see your files yet. In Settings, tap Allow feature permissions.";
        }
        List<String> lines = new ArrayList<>();
        List<FileFinder.Folder> big = FileFinder.biggestFolders(s.files, 3);
        if (!big.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (FileFinder.Folder f : big) names.add(f.name + " " + Sizes.bytes(f.bytes));
            add(lines, ta ? "பெரிய folders: " + Sizes.join(names, true) + "." : "Biggest folders: " + Sizes.join(names, false) + ".");
        }
        String found = files(s, ta);
        if (!found.isEmpty() && (!s.oldDownloads().isEmpty() || !s.duplicates.isEmpty())) {
            add(lines, found.replaceAll(" (?:The biggest folder is|பெரிய folder) .*$", ""));
        }
        if (s.oldDownloads().isEmpty() && s.duplicates.isEmpty()) {
            add(lines, ta ? "பழைய பெரிய downloads-ஓ நகல் WhatsApp கோப்புகளோ இல்லை." : "No old big downloads or duplicate WhatsApp files, so nothing to clear there.");
        }
        if (!s.allMediaVisible) {
            add(lines, ta ? "இப்போது புகைப்படங்களை மட்டுமே பார்க்க முடிகிறது; videos-ஐயும் சேர்க்க அனுமதி தேவை."
                    : "Right now I can only see photos; videos and voice notes need one more permission.");
        }
        return String.join(" ", lines);
    }

    /** Up to {@code max} file names with sizes, for "list them first". */
    static String fileList(List<MediaFile> files, int max, boolean ta) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < Math.min(max, files.size()); i++) {
            MediaFile f = files.get(i);
            names.add(shortName(f.name) + " " + Sizes.bytes(f.size));
        }
        String more = files.size() > max ? (ta ? ", இன்னும் " + (files.size() - max) : ", and " + (files.size() - max) + " more") : "";
        return Sizes.join(names, ta) + more + ".";
    }

    /** "IMG-20240512-WA0012.jpg" stays; very long names are cut at 40 characters. */
    static String shortName(String name) {
        String n = name.replace('_', ' ');
        return n.length() > 40 ? n.substring(0, 37).trim() + "..." : n;
    }

    // ------------------------------------------------------------------ the fix-it questions

    static String question(FixPlan.Step step, Snapshot s, boolean ta) {
        switch (step) {
            case OWN_CACHE:
                return ta ? "என்னுடைய சொந்த cache " + Sizes.bytes(s.ownCacheBytes) + ". அதை அழிக்கட்டுமா?"
                        : "My own cache is " + Sizes.bytes(s.ownCacheBytes) + ". Shall I clear it?";
            case APP_CACHES: {
                List<AppStat> hogs = s.cacheHogs();
                List<String> names = new ArrayList<>();
                long total = 0;
                for (AppStat a : hogs) {
                    names.add(a.label);
                    total += a.cacheBytes;
                }
                return ta ? Sizes.join(names, true) + " சேர்த்து " + Sizes.bytes(total) + " cache. Android மற்ற செயலிகளின் cache-ஐ"
                        + " அமைதியாக அழிக்க விடாது, அதனால் ஒவ்வொன்றின் Storage பக்கத்தைத் திறந்து 'Clear cache' அழுத்துகிறேன், ஒன்றன் பின் ஒன்றாக. தொடங்கட்டுமா?"
                        : Sizes.join(names, false) + " hold " + Sizes.bytes(total) + " of cache. Android doesn't let any app clear another"
                        + " app's cache silently, so I'll open each one's Storage page and press Clear cache for you, one at a time."
                        + " Your logins and data stay. Go ahead?";
            }
            case OLD_DOWNLOADS: {
                List<MediaFile> old = s.oldDownloads();
                return ta ? "Downloads-இல் 3 மாதத்துக்கு மேல் தொடாத " + old.size() + " பெரிய கோப்புகள், " + Sizes.bytes(FileFinder.total(old))
                        + ". பட்டியலைச் சொல்லட்டுமா?"
                        : count(old.size(), "download") + " over 20 MB haven't been touched in 3 months, " + Sizes.bytes(FileFinder.total(old))
                        + " in all. Want me to list them?";
            }
            case DUPLICATES:
                return ta ? s.duplicates.size() + " நகல் WhatsApp கோப்புகள், " + Sizes.bytes(FileFinder.total(s.duplicates))
                        + ". ஒவ்வொன்றின் ஒரு நகல் இருக்கும். பட்டியலைச் சொல்லட்டுமா?"
                        : "There are " + count(s.duplicates.size(), "duplicate WhatsApp file") + ", " + Sizes.bytes(FileFinder.total(s.duplicates))
                        + ". One copy of each stays. Want me to list them?";
            case UNUSED_APPS: {
                int n = s.unused().size();
                return ta ? n + " செயலிகளை ஒரு மாதமாகப் பயன்படுத்தவில்லை. ஒவ்வொன்றாகக் கேட்டு நீக்கட்டுமா? ஒவ்வொன்றுக்கும் Android உறுதி கேட்கும்."
                        : (n == 1 ? "One app hasn't" : n + " apps haven't") + " been used in a month. Shall I go through them one by one so you"
                        + " can decide? Nothing goes without your yes, and Android asks once more too.";
            }
            case BATTERY_SETTINGS:
                return ta ? "பேட்டரி அமைப்புகளைத் திறக்கட்டுமா? அங்கே எந்தச் செயலிகளை உறங்க வைக்கலாம் என்று பார்க்கலாம்."
                        : "Shall I open the battery settings? You can put the heavy apps to sleep from there.";
            case USAGE_ACCESS:
                return ta ? "செயலிகளின் cache மற்றும் பயன்பாட்டைப் பார்க்க 'Usage access' அமைப்பைத் திறக்கட்டுமா? Jarvis-ஐ ON செய்யுங்கள்."
                        : "Shall I open Usage access so I can see app caches and usage? Just switch Jarvis on there.";
            default:
                return "";
        }
    }

    static String binQuestion(List<MediaFile> files, boolean ta) {
        return ta ? "இந்த " + files.size() + " கோப்புகளை bin-க்கு நகர்த்தட்டுமா? 30 நாட்களுக்குள் திரும்பப் பெறலாம்."
                : "Move these " + (files.size() == 1 ? "one" : files.size()) + " to the bin? You can get them back within 30 days.";
    }

    static String percent(int done, int of) {
        return String.format(Locale.US, "%d of %d", done, of);
    }

    private static void add(List<String> lines, String s) {
        if (s != null && !s.trim().isEmpty()) lines.add(s.trim());
    }
}
