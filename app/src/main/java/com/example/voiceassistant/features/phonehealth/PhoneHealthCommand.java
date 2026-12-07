package com.example.voiceassistant.features.phonehealth;

import java.util.regex.Pattern;

/**
 * What the user asked about the phone's health. Anchored phrases only, so plain storage and battery
 * questions ("how much storage is left", "battery health", "battery") stay with the device feature.
 * <ul>
 *   <li>REPORT: "how's my phone", "check my phone", "phone health", "is my phone okay", "phone checkup"</li>
 *   <li>CLEAN: "clean my phone", "free up space", "clean up storage", "my phone is full", "speed up my phone",
 *       "fix my phone", "optimise my phone"</li>
 *   <li>BATTERY: "what's draining my battery", "why is my battery draining so fast", "which apps use the most battery"</li>
 *   <li>UNUSED: "which apps don't I use", "unused apps", "apps I never use"</li>
 *   <li>CACHES: "clear all app caches", "clear cache", "clear the cache of all apps"</li>
 *   <li>FILES: "big files", "clean my downloads", "duplicate WhatsApp photos", "clean WhatsApp media"</li>
 *   <li>EMPTY_BIN / RESTORE: "delete the cleaned files for good", "empty the cleanup bin",
 *       "restore the files you cleaned", "undo the cleanup"</li>
 * </ul>
 */
final class PhoneHealthCommand {
    enum Kind { REPORT, CLEAN, BATTERY, UNUSED, CACHES, FILES, EMPTY_BIN, RESTORE }

    private PhoneHealthCommand() {}

    private static final String PHONE = "(?:phone|mobile|device|samsung|galaxy)";
    private static final String MY = "(?:my |the |this )?";

    private static final Pattern REPORT = p(
            "^(?:hey )?(?:how(?:'s| is| are) (?:things with )?" + MY + PHONE + "(?: doing| health| holding up)?)$"
                    + "|^(?:check|scan|test|diagnose|examine) " + MY + PHONE + "(?: health| for problems| for issues)?(?: please)?$"
                    + "|^" + MY + PHONE + " (?:health|health check|health report|check ?up|status report|diagnosis)$"
                    + "|^(?:run |do |give me )?(?:a )?" + PHONE + " (?:health check|health report|check ?up)$"
                    + "|^is " + MY + PHONE + " (?:okay|ok|fine|healthy|alright|all right|in good shape|working (?:fine|properly|well))$"
                    + "|^(?:what(?:'s| is) wrong with|anything wrong with) " + MY + PHONE + "$");

    private static final Pattern CLEAN = p(
            "^(?:please )?(?:clean|clean up|cleanup|tidy up|declutter) " + MY + PHONE + "(?: storage| memory)?(?: please)?$"
                    + "|^(?:please )?(?:clean up|cleanup) " + MY + "(?:storage|phone storage|space|junk|junk files)$"
                    + "|^(?:help me |please |can you )?free (?:up )?(?:some )?(?:more )?(?:space|storage|memory|room)(?: on " + MY + PHONE + ")?(?: please)?$"
                    + "|^(?:please |can you )?(?:make|create|clear) (?:some )?(?:more )?(?:space|room) on " + MY + PHONE + "$"
                    + "|^(?:my |the )?" + PHONE + " (?:is|storage is) (?:full|almost full|nearly full|running out of space)$"
                    + "|^(?:i'm|i am|my phone is|we're) running out of (?:space|storage)$"
                    + "|^(?:my )?storage is (?:full|almost full|nearly full)$"
                    + "|^(?:please |can you )?(?:speed up|fix|optimi[sz]e|boost|tune up) " + MY + PHONE + "(?: please)?$"
                    + "|^(?:remove|delete|clear) (?:the )?junk(?: files)?(?: from " + MY + PHONE + ")?$"
                    + "|^my " + PHONE + " is (?:so |very |really )?(?:slow|laggy|lagging|hanging)$");

    private static final Pattern BATTERY = p(
            "\\b(?:what|which apps?|who)(?:'s| is| are)? (?:draining|eating|killing|using up|sucking) " + MY + "(?:battery|charge)\\b"
                    + "|\\bwhy (?:is|does) " + MY + "(?:battery|phone|charge) (?:draining|drain|dying|die|going down|discharging|running out)\\b"
                    + "|\\b(?:which|what) apps? (?:use|uses|used|are using|is using|take|takes|consume|consumes) (?:the )?(?:most|more|lot of|a lot of) (?:battery|power|charge)\\b"
                    + "|\\bbattery (?:drain|draining|hogs?|eaters?|usage by apps|usage per app)\\b"
                    + "|^(?:my )?battery (?:is )?(?:draining|dying|going down) (?:so |too |very )?(?:fast|quickly|quick)$");

    private static final Pattern UNUSED = p(
            "\\b(?:which|what) apps? (?:don'?t|do not|didn'?t|did not|have(?:n'?t| not)) i (?:use|used|open|opened)\\b"
                    + "|\\b(?:unused|old unused|least used|never used) apps?\\b"
                    + "|\\bapps? (?:that )?i (?:never|don'?t|do not|haven'?t|have not|rarely) (?:use|used|open|opened)\\b"
                    + "|\\bapps? (?:i'm|i am) not using\\b");

    private static final Pattern CACHES = p(
            "^(?:please )?(?:clear|clean|empty|delete|wipe)(?: out)? (?:all |the |my )?(?:the )?(?:app )?(?:caches?|cache files|cached data)"
                    + "(?: (?:of|for|from|in) (?:all |every |my )?(?:the )?(?:apps?|applications?|phone))?(?: please)?$"
                    + "|^(?:please )?(?:clear|clean|empty) (?:all |every )?(?:the )?apps?'? caches?$");

    private static final Pattern FILES = p(
            "\\b(?:big|biggest|large|largest|huge|old) (?:files|downloads|videos|folders)\\b(?!.*\\b(?:send|share|email)\\b)"
                    + "|^(?:please )?(?:clean|clean up|clear|tidy|tidy up|sort out) " + MY + "(?:downloads?|download folder|whatsapp (?:media|photos|images|videos|files|storage))$"
                    + "|\\bduplicate (?:whatsapp )?(?:photos|images|pictures|files|media|videos)\\b"
                    + "|\\bwhat(?:'s| is) (?:taking|using|eating) (?:up )?" + MY + "(?:space|storage)\\b");

    private static final Pattern EMPTY_BIN = p(
            "^(?:please )?(?:empty|clear) (?:the |my )?(?:cleanup|clean up|jarvis) (?:bin|trash)$"
                    + "|^(?:permanently )?delete (?:the |those |these )?(?:cleaned|binned|trashed|cleaned up) (?:files|photos|downloads|media)(?: for good| permanently)?$"
                    + "|^delete (?:the |those |these )?files (?:you|jarvis) (?:cleaned|binned|moved to the bin) (?:for good|permanently)$");

    private static final Pattern RESTORE = p(
            "^(?:please )?(?:restore|recover|bring back|get back|undelete) (?:the |my |those )?(?:files|photos|downloads|media) (?:you|jarvis) (?:cleaned|cleaned up|deleted|removed|binned|moved)(?: to the bin)?$"
                    + "|^undo (?:the |my |that )?(?:clean ?up|cleaning|phone cleanup)$");

    private static Pattern p(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    /** The kind of request, or null when it isn't about the phone's health. */
    static Kind parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase().trim().replaceAll("[?.!,]", "").replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (RESTORE.matcher(c).find()) return Kind.RESTORE;
        if (EMPTY_BIN.matcher(c).find()) return Kind.EMPTY_BIN;
        if (BATTERY.matcher(c).find()) return Kind.BATTERY;
        if (UNUSED.matcher(c).find()) return Kind.UNUSED;
        if (CACHES.matcher(c).find()) return Kind.CACHES;
        if (CLEAN.matcher(c).find()) return Kind.CLEAN;
        if (FILES.matcher(c).find()) return Kind.FILES;
        if (REPORT.matcher(c).find()) return Kind.REPORT;
        return null;
    }
}
