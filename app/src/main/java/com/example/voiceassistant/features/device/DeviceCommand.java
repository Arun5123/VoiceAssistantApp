package com.example.voiceassistant.features.device;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses phone-control and phone-status commands (pure Java, unit-tested).
 * {@code command} is the router's English text: lower-case, punctuation stripped.
 */
public final class DeviceCommand {

    public enum Kind {
        RINGER_SILENT, RINGER_VIBRATE, RINGER_NORMAL, RINGER_QUERY,
        DND_ON, DND_OFF, DND_QUERY,
        BRIGHT_SET, BRIGHT_UP, BRIGHT_DOWN, BRIGHT_MAX, BRIGHT_MIN, BRIGHT_AUTO_ON, BRIGHT_AUTO_OFF, BRIGHT_QUERY,
        SCREENSHOT, LOCK, HOME, BACK, RECENTS, NOTIFICATION_PANEL, QUICK_SETTINGS, POWER_MENU,
        STORAGE, RAM, MEMORY, PHONE_INFO, ANDROID_VERSION,
        BATTERY_HEALTH, BATTERY_TEMP,
        INTERNET, NETWORK_STATUS, WIFI_NAME, IP,
        ALERTS_ON, ALERTS_OFF, ALERTS_STATUS
    }

    public final Kind kind;
    /** Brightness percent for BRIGHT_SET, otherwise -1. */
    public final int value;
    /** True when the built-ins would mishandle the phrase, so the feature must run before them. */
    public final boolean early;

    DeviceCommand(Kind kind, int value, boolean early) {
        this.kind = kind;
        this.value = value;
        this.early = early;
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex);
    }

    private static boolean has(String c, String regex) {
        return Pattern.compile(regex).matcher(c).find();
    }

    /** Other features own these: "remind me to put my phone on silent", "how do I take a screenshot". */
    private static final Pattern FOREIGN = p("\\b(?:remind|reminder|alarm|timer|note down|take a note|make a note|"
            + "write down|remember that|message|msg|sms|send|share|email|mail|whatsapp|search|google|calendar|"
            + "schedule|every day|daily|tomorrow|tonight|in \\d+ (?:minutes?|hours?)|at \\d{1,2}(?::\\d\\d)? ?(?:am|pm|a\\.m|p\\.m|o'clock))\\b"
            + "|^how (?:do|can|to|should|would)\\b|\\bhow to\\b"
            // "why is my phone so hot" is still ours (battery temperature); other "why" questions aren't.
            + "|^why\\b(?! is (?:my |the )?(?:phone|mobile|battery) (?:so |very |getting )?(?:hot|heating|warm|overheating))|\\bwhat is a\\b|\\bmeaning of\\b");
    private static final Pattern OFF = p("\\b(?:off|disable|deactivate|exit|stop|remove|cancel|end)\\b|\\bget out of\\b|\\bturn off\\b");
    private static final Pattern STATUS_Q = p("^(?:is|are|am|what|what's|whats|which|check)\\b|\\bstatus\\b|\\bcurrent\\b");
    /** "ring mode" / "dial" contain the CALL built-in's keywords, so those phrases must run early. */
    private static final Pattern CALL_WORDS = p("\\b(?:ring|call|dial)\\b");

    // Ringer
    private static final Pattern SILENT = p("\\bsilent mode\\b|\\b(?:on|to|in|into|go|be|keep|make it|phone|mobile) silent\\b"
            + "|\\bsilence (?:my|the) (?:phone|mobile|ringer)\\b|^silent$|^(?:turn on |enable )?silent(?: mode)?(?: on)?$");
    private static final Pattern VIBRATE = p("\\bvibrat(?:e|ion) mode\\b|\\b(?:on|to|in|into|phone|mobile) vibrat(?:e|ion)\\b"
            + "|^vibrate$|^(?:turn on |enable )?vibrate(?: mode)?(?: on)?$");
    private static final Pattern NORMAL = p("\\b(?:normal|ring|ringer|ringing|sound|general|loud) mode\\b"
            + "|\\b(?:turn|switch|put) (?:on )?(?:the |my )?ringer(?: on| back on)?\\b|\\bringer on\\b"
            + "|\\bunmute (?:my |the )?(?:phone|mobile|ringer)\\b|\\b(?:phone|mobile) (?:back )?(?:to|on) (?:normal|ring|sound)\\b");
    private static final Pattern RINGER_Q = p("\\b(?:is|am) (?:my |the )?(?:phone|mobile|ringer)? ?(?:on|in) (?:silent|vibrate)\\b"
            + "|\\b(?:ringer|ring|sound) mode is\\b|\\bwhat(?:'s| is)? (?:my |the )?(?:ringer|ring|sound) mode\\b"
            + "|\\bringer status\\b|\\bwhich (?:sound|ringer) mode\\b");

    // Do Not Disturb
    private static final Pattern DND = p("\\bdo not disturb\\b|\\bdon'?t disturb mode\\b|\\bdnd\\b|\\bdo not disturb mode\\b");

    // Brightness
    private static final Pattern BRIGHT = p("\\bbrightness\\b|\\b(?:screen|display) (?:brighter|dimmer|darker)\\b"
            + "|\\bdim (?:the |my )?(?:screen|display)\\b|\\b(?:brighten|darken) (?:the |my )?(?:screen|display)\\b"
            + "|\\b(?:screen|display)(?: is)? (?:too |very |so )(?:bright|dark|dim)\\b");
    private static final Pattern AUTO = p("\\b(?:auto|automatic|adaptive|auto-)\\s?brightness\\b|\\bauto brightness\\b");
    private static final Pattern PERCENT = p("(\\d{1,3})\\s?(?:%|percent|per cent)");
    private static final Pattern BARE_NUMBER = p("\\bbrightness (?:to |at |level )?(\\d{1,3})\\b|\\b(\\d{1,3}) brightness\\b");
    private static final Pattern MAX = p("\\b(?:max|maximum|full|highest|brightest|100)\\b");
    private static final Pattern MIN = p("\\b(?:min|minimum|lowest|least|darkest|zero)\\b");
    private static final Pattern HALF = p("\\b(?:half|medium|middle)\\b");
    private static final Pattern UP = p("\\b(?:increase|up|raise|higher|more|brighter|brighten|boost|too dark|too dim)\\b");
    private static final Pattern DOWN = p("\\b(?:decrease|down|lower|reduce|less|dim|dimmer|darker|darken|too bright)\\b");

    /** Short commands with these words would be taken by the STOP built-in ("stop dnd", "exit silent mode"). */
    private static final Pattern STOP_WORDS = p("\\b(?:stop|cancel|exit|quit|bye)\\b");
    /** The NOTIFICATIONS built-in grabs anything containing "notification(s)". */
    private static final Pattern NOTIFICATION_WORD = p("\\bnotifications?\\b");

    /** Parses one command, or returns null when this isn't a device command. */
    public static DeviceCommand parse(String command) {
        DeviceCommand cmd = parseCommand(command);
        if (cmd == null || cmd.early) return cmd;
        String c = command.trim();
        if ((wordCount(c) <= 3 && STOP_WORDS.matcher(c).find()) || NOTIFICATION_WORD.matcher(c).find()) {
            return new DeviceCommand(cmd.kind, cmd.value, true);
        }
        return cmd;
    }

    private static DeviceCommand parseCommand(String command) {
        if (command == null) return null;
        String c = command.trim().replaceAll("\\s+", " ");
        if (c.isEmpty() || FOREIGN.matcher(c).find()) return null;
        c = c.replace("wi-fi", "wifi").replace("wi fi", "wifi").replaceAll("^(?:hey |ok |okay )?jarvis ", "");

        // Battery alerts (the BATTERY built-in would just say the percent).
        if (has(c, "\\b(?:battery|charging|charger|full charge|low battery) (?:alerts?|notifications?|warnings?|announcements?|reminders?)\\b")) {
            if (has(c, "^(?:are|is|do|does|what|whats|what's)\\b|\\bstatus\\b")) return early(Kind.ALERTS_STATUS);
            return early(OFF.matcher(c).find() || has(c, "\\bdon'?t\\b|\\bno more\\b") ? Kind.ALERTS_OFF : Kind.ALERTS_ON);
        }

        // Battery details the percent-only built-in can't give.
        if (has(c, "\\bbattery (?:temperature|temp|heat|heating|hot|warm|overheating)\\b|\\b(?:is|why is) (?:my |the )?(?:battery|phone|mobile) (?:so )?(?:hot|heating|warm|overheating)\\b"
                + "|\\b(?:phone|mobile|battery)'?s? temperature\\b|\\btemperature of (?:my |the )?(?:phone|battery)\\b|\\b(?:battery|phone) is (?:getting )?(?:hot|heating up|overheating)\\b")) {
            return early(Kind.BATTERY_TEMP);
        }
        if (has(c, "\\bbattery (?:health|condition|life span|lifespan|status|details|info|information|report|cycles?|cycle count|voltage)\\b"
                + "|\\bhealth of (?:my |the )?battery\\b|\\bhow (?:healthy|good) is (?:my |the )?battery\\b")) {
            return early(Kind.BATTERY_HEALTH);
        }

        // Connectivity (the WIFI built-in would just open the Wi-Fi panel).
        if (has(c, "\\b(?:which|what) (?:wifi|network|wifi network) (?:am i|are we|i'm|im|is (?:this|my phone|the phone|connected)|is my phone|my phone is|do i|have i|connected)\\b"
                + "|^(?:which|what) wifi(?: network)?$|\\bwifi(?: network)? name\\b|\\bname of (?:the |my |this )?wifi\\b"
                + "|\\bwhat(?:'s| is) (?:the |my )?(?:wifi|network) (?:called|name)\\b|\\bwhat network am i\\b")) {
            return early(Kind.WIFI_NAME);
        }
        if (has(c, "\\bnetwork (?:status|info|information|details|strength)\\b|\\bconnection status\\b|\\bsignal (?:strength|status|level)\\b"
                + "|\\bhow(?:'s| is) (?:my |the )?(?:network|signal|connection)\\b|\\bconnectivity status\\b|\\bmobile network status\\b")) {
            return early(Kind.NETWORK_STATUS);
        }
        if (has(c, "\\bconnected to (?:the )?(?:internet|wifi|network|net|any network)\\b|\\b(?:am i|are we|is (?:my |the )?phone) (?:online|offline|connected)\\b"
                + "|\\b(?:is|does) (?:the |my )?(?:internet|net|wifi|data|mobile data) (?:connection )?(?:working|connected|on|available)\\b|\\bdo i have (?:an? )?(?:internet|net|network|connection|signal)\\b"
                + "|\\binternet (?:connection )?(?:status|working|check)\\b|\\bcheck (?:my |the )?(?:internet|connection)\\b|\\bam i on (?:wifi|mobile data|the internet)\\b")) {
            return early(Kind.INTERNET);
        }
        if (has(c, "\\b(?:my|the|phone'?s?|local|public|current) ip\\b|\\bip address\\b|^ip$")
                && !has(c, "\\bip (?:address )?(?:of|for)\\b|\\bip address (?:is|means)\\b")) {
            return normal(Kind.IP);
        }

        // System panels and keys.
        if (has(c, "\\bnotification (?:panel|shade|bar|drawer|center|centre)\\b|\\b(?:pull|swipe|drag) down (?:the )?notifications?\\b"
                + "|\\bexpand (?:the )?notifications?\\b|^(?:open|show) (?:the |my )?notifications? (?:panel|shade|bar)$|^open (?:the |my )?notifications?$")) {
            return early(Kind.NOTIFICATION_PANEL);
        }
        if (has(c, "\\bquick (?:settings|panel|toggles|tiles)\\b|\\bcontrol (?:centre|center|panel)\\b")) {
            return normal(Kind.QUICK_SETTINGS);
        }
        if (has(c, "\\bpower (?:menu|options|button menu|off menu|dialog)\\b|^(?:turn|switch|power|shut) (?:off|down) (?:my |the )?(?:phone|mobile|device)$"
                + "|^(?:shut down|shutdown|restart|reboot) (?:my |the )?(?:phone|mobile|device)$")) {
            return normal(Kind.POWER_MENU);
        }
        if (has(c, "\\bscreen ?shot\\b|\\bscreen capture\\b|\\bcapture (?:the |my |this )?screen\\b|\\bsnap (?:the |my |this )?screen\\b")) {
            if (has(c, "\\b(?:open|show|delete|my screenshots|last screenshot|screenshots folder|gallery|where)\\b")) return null;
            if (has(c, "\\b(?:take|capture|grab|snap|get|make|save)\\b") || wordCount(c) <= 2) return normal(Kind.SCREENSHOT);
            return null;
        }
        if (has(c, "^(?:please )?lock (?:my |the |this )?(?:phone|screen|mobile|device)(?: now)?$|^lock (?:it|now)$|^lock screen$|^lock phone$"
                + "|^(?:turn|switch) off (?:the |my )?(?:screen|display)$|^screen off$")) {
            return normal(Kind.LOCK);
        }
        if (has(c, "^(?:go|switch) (?:back )?(?:to )?(?:the )?home(?: screen| page)?$|^(?:go|take me) (?:back )?to (?:the )?home screen$|^(?:press|tap) (?:the )?home(?: button)?$|^home screen$|^(?:show|open) (?:the )?home screen$")) {
            return normal(Kind.HOME);
        }
        if (has(c, "^go back$|^(?:press|tap) (?:the )?back(?: button| key)?$|^back button$|^go to (?:the )?previous screen$|^previous screen$")) {
            return normal(Kind.BACK);
        }
        if (has(c, "\\brecent (?:apps|applications|tasks|screens)\\b|^recents$|\\bapp switcher\\b|\\b(?:open|show) (?:the )?recents\\b|\\bmultitasking (?:view|screen)\\b")) {
            return normal(Kind.RECENTS);
        }

        // Do Not Disturb.
        if (DND.matcher(c).find()) {
            if (has(c, "^(?:is|are|what|whats|what's|check)\\b|\\bstatus\\b")) return normal(Kind.DND_QUERY);
            return normal(OFF.matcher(c).find() ? Kind.DND_OFF : Kind.DND_ON);
        }

        // Ringer.
        boolean callWords = CALL_WORDS.matcher(c).find();
        if (RINGER_Q.matcher(c).find()) return ringer(Kind.RINGER_QUERY, callWords);
        if (SILENT.matcher(c).find()) {
            return ringer(OFF.matcher(c).find() || has(c, "\\b(?:out of|from) silent\\b") ? Kind.RINGER_NORMAL : Kind.RINGER_SILENT, callWords);
        }
        if (VIBRATE.matcher(c).find()) {
            return ringer(OFF.matcher(c).find() || has(c, "\\b(?:out of|from) vibrat") ? Kind.RINGER_NORMAL : Kind.RINGER_VIBRATE, callWords);
        }
        if (NORMAL.matcher(c).find() && !has(c, "\\bvoice\\b|\\bspeak|\\btalk")) return ringer(Kind.RINGER_NORMAL, callWords);

        // Brightness.
        // "brightness of the sun" is a knowledge question, not the screen.
        if (BRIGHT.matcher(c).find()) {
            if (has(c, "\\bbrightness of (?!(?:the |my |this )?(?:screen|display|phone|mobile))")) return null;
            return brightness(c);
        }

        // Phone status.
        if (has(c, "\\bandroid version\\b|\\b(?:which|what) (?:version of )?android\\b|\\bsoftware version\\b|\\bone ?ui version\\b"
                + "|\\bsecurity patch\\b|\\bos version\\b|\\bandroid (?:os|update) version\\b")) {
            return normal(Kind.ANDROID_VERSION);
        }
        if (has(c, "\\b(?:phone|device|mobile) (?:info|information|details|specs|specifications|model)\\b|\\babout (?:my |this )?(?:phone|device|mobile)\\b"
                + "|\\b(?:which|what) (?:phone|mobile|model) (?:is this|do i have|am i using)\\b|\\bmy phone'?s? model\\b|\\bwhich model is (?:my|this) phone\\b")) {
            return normal(Kind.PHONE_INFO);
        }
        boolean storage = has(c, "\\b(?:internal )?storage\\b|\\b(?:free|disk) space\\b|\\bspace (?:is )?(?:left|free|available|remaining)\\b|\\bhow much space\\b|\\bphone (?:is )?full\\b");
        if (storage && !has(c, "\\b(?:cloud|drive|google drive|icloud|onedrive|google one|gmail|photos|whatsapp) storage\\b|\\bstorage (?:unit|room|tank|device)\\b")) {
            if (has(c, "\\b(?:how much|left|free|available|remaining|used|full|check|status|enough|is there|do i have)\\b") || wordCount(c) <= 3) {
                return normal(Kind.STORAGE);
            }
        }
        if (has(c, "\\bhow much ram\\b|\\bram (?:usage|used|free|available|left|status|size|capacity|is (?:free|left|used|available))\\b"
                + "|\\b(?:free|available|check|my|phone'?s?|total) ram\\b|^ram$")) {
            return normal(Kind.RAM);
        }
        if (has(c, "\\b(?:how much|free|available|check) memory\\b|\\bmemory (?:usage|used|free|left|available|status)\\b|\\bphone memory\\b")) {
            return normal(Kind.MEMORY);
        }
        return null;
    }

    private static DeviceCommand brightness(String c) {
        if (AUTO.matcher(c).find()) {
            if (has(c, "^(?:is|are|what|whats|what's)\\b")) return normal(Kind.BRIGHT_QUERY);
            return normal(OFF.matcher(c).find() ? Kind.BRIGHT_AUTO_OFF : Kind.BRIGHT_AUTO_ON);
        }
        Matcher m = PERCENT.matcher(c);
        Integer value = null;
        if (m.find()) value = Integer.parseInt(m.group(1));
        else {
            Matcher b = BARE_NUMBER.matcher(c);
            if (b.find()) value = Integer.parseInt(b.group(1) != null ? b.group(1) : b.group(2));
        }
        if (value != null) {
            if (value >= 100) return normal(Kind.BRIGHT_MAX);
            return new DeviceCommand(Kind.BRIGHT_SET, Math.max(0, value), false);
        }
        if (STATUS_Q.matcher(c).find() && !UP.matcher(c).find() && !DOWN.matcher(c).find()) return normal(Kind.BRIGHT_QUERY);
        if (MAX.matcher(c).find()) return normal(Kind.BRIGHT_MAX);
        if (MIN.matcher(c).find()) return normal(Kind.BRIGHT_MIN);
        if (HALF.matcher(c).find()) return new DeviceCommand(Kind.BRIGHT_SET, 50, false);
        // "too dark" -> brighter, so check the "too ..." phrases before plain up/down words.
        if (has(c, "\\btoo (?:dark|dim)\\b")) return normal(Kind.BRIGHT_UP);
        if (has(c, "\\btoo bright\\b")) return normal(Kind.BRIGHT_DOWN);
        if (DOWN.matcher(c).find()) return normal(Kind.BRIGHT_DOWN);
        if (UP.matcher(c).find()) return normal(Kind.BRIGHT_UP);
        return normal(Kind.BRIGHT_QUERY);
    }

    private static DeviceCommand ringer(Kind kind, boolean callWords) {
        return new DeviceCommand(kind, -1, callWords);
    }

    private static DeviceCommand normal(Kind kind) {
        return new DeviceCommand(kind, -1, false);
    }

    private static DeviceCommand early(Kind kind) {
        return new DeviceCommand(kind, -1, true);
    }

    private static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /** Whether the kind changes a system setting (and so is confirmed first when the user wants that). */
    public boolean changesSettings() {
        switch (kind) {
            case RINGER_SILENT: case RINGER_VIBRATE: case RINGER_NORMAL:
            case DND_ON: case DND_OFF:
            case BRIGHT_SET: case BRIGHT_UP: case BRIGHT_DOWN: case BRIGHT_MAX: case BRIGHT_MIN:
            case BRIGHT_AUTO_ON: case BRIGHT_AUTO_OFF:
                return true;
            default:
                return false;
        }
    }

    @Override
    public String toString() {
        return kind + (value >= 0 ? "(" + value + ")" : "") + (early ? "!" : "");
    }
}
