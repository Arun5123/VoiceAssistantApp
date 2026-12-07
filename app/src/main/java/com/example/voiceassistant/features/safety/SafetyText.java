package com.example.voiceassistant.features.safety;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** Phrase matching and message text for the safety features. Pure Java (unit-tested). */
public final class SafetyText {
    public enum CountdownReply { CANCEL, SEND_NOW, OTHER }

    public static final String DEFAULT_TEMPLATE =
            "EMERGENCY! I need help urgently. This is an automatic SOS from my phone.";

    private SafetyText() {}

    // Only these exact phrasings (after polite fillers) trigger SOS; plain "help" / "help me" never do.
    private static final Set<String> SOS_PHRASES = new HashSet<>(Arrays.asList(
            "emergency", "its an emergency", "it's an emergency", "this is an emergency",
            "emergency sos", "sos emergency", "sos", "send sos", "send an sos", "send a sos",
            "send sos message", "send an sos message", "send a sos message", "send the sos",
            "send emergency message", "send an emergency message", "send the emergency message",
            "send emergency sos", "send an emergency sos",
            "i need help urgently", "need help urgently", "i need urgent help",
            "call for help"));

    private static final String[] FILLERS = {"please", "jarvis", "hey", "now", "right", "immediately", "quickly", "sir"};

    private static final Pattern TORCH_WORDS = Pattern.compile(
            "\\b(torch|flashlight|flash light|flash|light|blink)\\b");
    private static final Pattern STOP_TORCH = Pattern.compile(
            "^(stop|cancel|end) (the )?(sos )?(flashing|sos flashing|sos signal|torch sos|flashing sos|sos)$");

    private static final Pattern CANCEL = Pattern.compile(
            "\\b(cancel|stop|no|nope|don't|dont|do not|abort|false alarm|i'm fine|im fine|i am fine|i'm okay|"
                    + "im okay|i am okay|i'm ok|i am ok|never mind|nevermind|wait|hold on)\\b"
                    + "|வேண்டாம்|வேணாம்|நிறுத்து|கேன்சல்|இல்லை|இல்ல");
    private static final Pattern SEND_NOW = Pattern.compile(
            "\\b(send|yes|yeah|yep|go ahead|do it|hurry|quick|quickly|now|ok|okay|sure|immediately)\\b"
                    + "|அனுப்பு|ஆம்|ஆமா|சரி|உடனே");

    /** Folds the ways a recognizer writes SOS ("s.o.s", "s o s", "SOS.") into "sos". */
    public static String clean(String command) {
        if (command == null) return "";
        String c = command.toLowerCase(Locale.ROOT).trim();
        c = c.replaceAll("\\bs\\s*\\.?\\s*o\\s*\\.?\\s*s\\b\\.?", "sos");
        c = c.replaceAll("[.!?,]+$", "").replaceAll("\\s+", " ").trim();
        return c;
    }

    private static String withoutFillers(String c) {
        String r = " " + c + " ";
        for (String f : FILLERS) r = r.replace(" " + f + " ", " ");
        return r.replaceAll("\\s+", " ").trim();
    }

    public static boolean isSosCommand(String command) {
        String c = withoutFillers(clean(command));
        return SOS_PHRASES.contains(c);
    }

    /** "flash SOS with the torch", "torch sos", "blink sos", "sos signal with flashlight". */
    public static boolean isTorchSosCommand(String command) {
        String c = clean(command);
        if (!Pattern.compile("\\bsos\\b").matcher(c).find()) return false;
        if (c.startsWith("what") || c.startsWith("how") || c.startsWith("who")) return false;
        return TORCH_WORDS.matcher(c).find();
    }

    public static boolean isStopTorchSos(String command) {
        return STOP_TORCH.matcher(withoutFillers(clean(command))).matches();
    }

    private static final Pattern KEEP_GOING = Pattern.compile(
            "\\b(don't|dont|do not) (cancel|stop)\\b");

    /** Cancel wins over send ("don't send" cancels), except "don't cancel" which means send. */
    public static CountdownReply classifyCountdownReply(String reply) {
        String r = clean(reply);
        if (r.isEmpty()) return CountdownReply.OTHER;
        if (KEEP_GOING.matcher(r).find()) return CountdownReply.SEND_NOW;
        if (CANCEL.matcher(r).find()) return CountdownReply.CANCEL;
        if (SEND_NOW.matcher(r).find()) return CountdownReply.SEND_NOW;
        return CountdownReply.OTHER;
    }

    /**
     * A short "cancel" / "send now" said as a new command (after the wake word) while an SOS
     * countdown runs, e.g. when the follow-up listening window has already closed.
     */
    public static boolean isCountdownControl(String command) {
        String c = clean(command);
        if (c.isEmpty() || c.split(" ").length > 5) return false;
        return classifyCountdownReply(c) != CountdownReply.OTHER;
    }

    /** "Amma", "Amma and Ravi", "Amma, Ravi and Kumar" (Tamil uses மற்றும்). */
    public static String joinNames(List<String> names, boolean tamil) {
        String and = tamil ? " மற்றும் " : " and ";
        if (names.isEmpty()) return "";
        if (names.size() == 1) return names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + and + names.get(names.size() - 1);
    }


    public static String batteryText(int percent) {
        return percent >= 0 ? "Battery: " + percent + "%." : "";
    }

    /** "1:45 PM" in the phone's local time zone, so the receiver knows how old the location is. */
    static String clock(long timeMs, TimeZone zone) {
        SimpleDateFormat f = new SimpleDateFormat("h:mm a", Locale.ENGLISH);
        f.setTimeZone(zone);
        return f.format(new Date(timeMs));
    }

    /**
     * "10:42 AM", "10:42 AM yesterday" or "10:42 AM on 3 Nov", so the reader knows how old a
     * location is even when it was saved long ago.
     */
    static String when(long timeMs, TimeZone zone, long now) {
        String time = clock(timeMs, zone);
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.ENGLISH);
        day.setTimeZone(zone);
        String d = day.format(new Date(timeMs));
        if (d.equals(day.format(new Date(now)))) return time;
        if (d.equals(day.format(new Date(now - 24L * 60 * 60 * 1000)))) return time + " yesterday";
        SimpleDateFormat date = new SimpleDateFormat("d MMM", Locale.ENGLISH);
        date.setTimeZone(zone);
        return time + " on " + date.format(new Date(timeMs));
    }

    private static String accuracy(LocationFix fix) {
        return fix.accuracyM > 0 ? ", accurate to about " + Math.round(fix.accuracyM) + " m" : "";
    }

    private static String locationLine(LocationFix fix, TimeZone zone, long now) {
        if (fix == null) return "Location: not available (location is off or permission missing).";
        boolean stale = LocationPlan.isStale(fix, now);
        return (stale ? "Last known location: " : "Location: ") + fix.mapsLink()
                + " (at " + when(fix.timeMs, zone, now) + accuracy(fix) + ").";
    }

    /** Template + location link + battery. Uses the default template when the saved one is blank. */
    public static String buildSosMessage(String template, LocationFix fix, int battery, TimeZone zone) {
        return buildSosMessage(template, fix, battery, zone, fix == null ? 0 : fix.timeMs);
    }

    /**
     * As above; a fix older than two minutes at {@code now} is labelled "Last known location", so
     * the contacts know it may not be where the owner is now. Plain GSM characters only, so the
     * text is not split into many short UCS-2 parts.
     */
    public static String buildSosMessage(String template, LocationFix fix, int battery, TimeZone zone, long now) {
        String t = template == null || template.trim().isEmpty() ? DEFAULT_TEMPLATE : template.trim();
        StringBuilder sb = new StringBuilder(t).append('\n').append(locationLine(fix, zone, now));
        String b = batteryText(battery);
        if (!b.isEmpty()) sb.append('\n').append(b);
        return sb.toString();
    }

    /** The one follow-up text when a better fix arrives after the SOS went out. */
    public static String buildUpdateMessage(LocationFix fix, TimeZone zone, long now) {
        return "Updated location: " + fix.mapsLink() + " (at " + when(fix.timeMs, zone, now) + accuracy(fix) + ").";
    }

    /** Sent only after the owner says yes to "Shall I tell them you're safe?". */
    public static String buildSafeMessage(boolean falseAlarm) {
        return falseAlarm
                ? "I'm safe. The emergency message was a false alarm, sorry for the worry."
                : "I'm safe now. Thank you, you can ignore my emergency message.";
    }

    /** Reply to "<code> locate". Never echoes the code. */
    public static String buildLocateReply(LocationFix fix, int battery, TimeZone zone) {
        return buildLocateReply(fix, battery, zone, fix == null ? 0 : fix.timeMs);
    }

    public static String buildLocateReply(LocationFix fix, int battery, TimeZone zone, long now) {
        StringBuilder sb = new StringBuilder("Find my phone: ").append(locationLine(fix, zone, now));
        String b = batteryText(battery);
        if (!b.isEmpty()) sb.append(' ').append(b);
        return sb.toString();
    }

    private static final Set<String> ALL_CLEAR = new HashSet<>(Arrays.asList(
            "i'm safe", "im safe", "i am safe", "i'm safe now", "im safe now", "i am safe now",
            "i'm okay now", "im okay now", "i am okay now", "i'm fine now", "i am fine now",
            "false alarm", "it was a false alarm", "it's a false alarm", "its a false alarm", "that was a false alarm",
            "cancel sos", "cancel the sos", "cancel emergency", "cancel the emergency", "cancel the emergency message",
            "tell them i'm safe", "tell them im safe", "tell them i am safe", "tell them i'm okay", "tell them i am okay",
            "tell everyone i'm safe", "tell everyone i am safe", "send i'm safe message", "send safe message"));

    /** "I'm safe", "false alarm", "cancel the SOS": only acted on shortly after an SOS went out. */
    public static boolean isAllClearCommand(String command) {
        return ALL_CLEAR.contains(withoutFillers(clean(command)));
    }

    public static boolean isFalseAlarm(String command) {
        String c = clean(command);
        return c.contains("false alarm") || c.startsWith("cancel");
    }

    /** Recipient separator for an smsto: link; Samsung Messages expects commas. */
    public static String smsRecipientSeparator(String manufacturer) {
        return manufacturer != null && manufacturer.toLowerCase(Locale.ROOT).contains("samsung") ? "," : ";";
    }

    /** Keeps digits and a leading +, so "+91 98765-43210" and "098765 43210" compare cleanly. */
    public static String cleanNumber(String number) {
        if (number == null) return "";
        String n = number.trim();
        boolean plus = n.startsWith("+");
        String digits = n.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? "" : (plus ? "+" : "") + digits;
    }

    /** Last 10 digits, to spot the same contact added twice in different formats. */
    public static boolean sameNumber(String a, String b) {
        String x = cleanNumber(a).replace("+", "");
        String y = cleanNumber(b).replace("+", "");
        if (x.isEmpty() || y.isEmpty()) return false;
        String tx = x.length() > 10 ? x.substring(x.length() - 10) : x;
        String ty = y.length() > 10 ? y.substring(y.length() - 10) : y;
        return tx.equals(ty);
    }

    /** Looks like something a user typed as a phone number (6-15 digits). */
    public static boolean looksLikeNumber(String s) {
        if (s == null || !s.trim().matches("[+0-9 ()\\-]+")) return false;
        int digits = cleanNumber(s).replace("+", "").length();
        return digits >= 6 && digits <= 15;
    }
}
