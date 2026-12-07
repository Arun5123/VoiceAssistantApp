package com.example.voiceassistant.features.triggers;

import java.util.Collection;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the Bluetooth-reminder and car-mode phrases. Pure Java.
 * <ul>
 *   <li>BT_ADD: "remind me to buy milk when I connect to the car Bluetooth", "when my earbuds connect remind me
 *       to call Amma", "remind me to lock the car when I disconnect from the car", "remind me to stretch when I get
 *       in the car", "remind me to charge them when I take off my earbuds";</li>
 *   <li>LEAVE_HERE: "remind me to take my umbrella when I leave here" (place reminders need a named place);</li>
 *   <li>LIST_ALL: "what reminders do I have for places", "my place and Bluetooth reminders"; LIST_BT: "what are my Bluetooth reminders";</li>
 *   <li>CANCEL: "cancel the milk reminder" (only when a Bluetooth reminder matches), "delete all Bluetooth reminders";</li>
 *   <li>DEVICES: "which Bluetooth devices do I have", "list my paired devices", "what's connected to Bluetooth";</li>
 *   <li>CAR_SET: "this is my car Bluetooth", "my car Bluetooth is MH Car Kit", "set JBL Flip as my car";</li>
 *   <li>CAR_AUTO_ON: "when I connect to my car Bluetooth, start driving mode", "turn on auto driving mode";
 *       CAR_AUTO_OFF: "turn off auto driving mode", "forget my car Bluetooth"; CAR_STATUS: "what is my car Bluetooth".</li>
 * </ul>
 */
final class TriggerCommand {
    enum Kind { BT_ADD, LEAVE_HERE, LIST_ALL, LIST_BT, CANCEL, CANCEL_ALL, DEVICES, CAR_SET, CAR_AUTO_ON, CAR_AUTO_OFF, CAR_STATUS, NONE }

    final Kind kind;
    /** BT_ADD / LEAVE_HERE: the task ("" = ask). */
    final String task;
    /** BT_ADD / CAR_SET / CAR_AUTO_ON: the spoken device ("car", "jbl flip"); null = the one connected now (CAR_SET) or the car. */
    final String device;
    /** BT_ADD: connecting (true) or disconnecting. LEAVE_HERE: arriving (true) or leaving. DEVICES: only the connected ones. */
    final boolean connect;
    /** CANCEL: the words naming the reminder. */
    final String text;

    private TriggerCommand(Kind kind, String task, String device, boolean connect, String text) {
        this.kind = kind;
        this.task = task;
        this.device = device;
        this.connect = connect;
        this.text = text;
    }

    static final TriggerCommand NONE = new TriggerCommand(Kind.NONE, "", null, true, null);

    private static TriggerCommand of(Kind kind) {
        return new TriggerCommand(kind, "", null, true, null);
    }

    // ------------------------------------------------------------------ patterns

    private static final String WHEN = "(?:when|once|as soon as|soon as|whenever|the moment|the minute|next time|if|after)";
    private static final String DEV = "([\\p{L}\\p{M}0-9' ]+?)";
    private static final String END = "(?=\\s+(?:to|remind|reminder|and|then|please|today|tonight|tomorrow|so|tell|alert)\\b|\\s*$)";

    private static final Pattern REMIND = Pattern.compile("\\b(?:remind|reminder|tell me to|alert me)\\b");
    private static final Pattern T_I = Pattern.compile("\\b" + WHEN + "\\s+(?:i|my phone|the phone|phone)\\s+(?:am\\s+|is\\s+|get\\s+|gets\\s+)?"
            + "(connect|connects|connected|pair|pairs|paired|disconnect|disconnects|disconnected|lose connection|loses connection)"
            + "(?:\\s+(?:to|with|from|up with))?\\s+" + DEV + END);
    private static final Pattern T_DEV = Pattern.compile("\\b" + WHEN + "\\s+(?:the\\s+|my\\s+)?" + DEV + "\\s+(?:bluetooth\\s+)?"
            + "(connect|connects|is connected|gets connected|get connected|pair|pairs|disconnect|disconnects|is disconnected|gets disconnected)" + END);
    private static final Pattern T_CAR = Pattern.compile("\\b" + WHEN + "\\s+i\\s+(?:am\\s+)?(?:get|getting|sit|step|hop)\\s+(in|into|inside|out of)\\s+(?:the|my)\\s+car\\b");
    private static final Pattern T_WEAR = Pattern.compile("\\b" + WHEN + "\\s+i\\s+(put on|wear|take off|remove|put in|take out)\\s+(?:my\\s+|the\\s+)?"
            + "(earbuds|buds|earphones|headphones|headset|airpods|watch)\\b");
    private static final Pattern T_HERE = Pattern.compile("\\b" + WHEN + "\\s+i\\s+(?:am\\s+)?(?:(leave|leaving|exit|go from|head out of|step out of|walk out of|get out of)"
            + "|(come back|get back|am back|reach back|return))\\s+(?:here|this place|this location|this spot|from here|to this place|to here)\\b");

    private static final Pattern REMIND_LEAD = Pattern.compile("\\b(?:remind me|remind us|remind|set (?:a |an )?reminder|add (?:a |an )?reminder"
            + "|reminder|tell me|alert me)\\b\\s*(?:(?:to|that|about|of|for)\\b)?\\s*");

    private static final Pattern CANCEL_VERB = Pattern.compile("\\b(?:cancel|delete|remove|clear|forget|drop|erase|discard|get rid of|turn off)\\b");
    private static final Pattern REMINDER_WORD = Pattern.compile("\\breminders?\\b");
    private static final Pattern BT_REMINDERS = Pattern.compile("\\b(?:bluetooth|device|car|earbuds|connection)\\s+reminders?\\b");
    private static final Pattern LIST_CUE = Pattern.compile("^(?:what|which|list|show|read|tell me|any|how many|check|do i have|are there)\\b");
    private static final Pattern LIST_PLACES = Pattern.compile("\\breminders?\\b.*\\b(?:for|about|at|by)\\s+(?:places|locations|place|location|places and devices)$"
            + "|\\b(?:place|location|places)\\s+and\\s+(?:bluetooth|device)\\s+reminders?\\b|\\b(?:bluetooth|device)\\s+and\\s+(?:place|location)\\s+reminders?\\b"
            + "|\\b(?:location|place) based reminders?\\b.*\\b(?:all|bluetooth)\\b");
    private static final Pattern ALL = Pattern.compile("\\b(?:all|every|everything)\\b");

    private static final Pattern DEVICES = Pattern.compile("^(?:which|what|list|show|tell me|name|read)\\b.*\\b(?:bluetooth|paired)\\b.*"
            + "|^(?:which|what|list|show|tell me)\\b.*\\bdevices?\\b.*\\b(?:paired|bluetooth)\\b.*");
    private static final Pattern DEVICES_NOUN = Pattern.compile("\\b(?:devices?|connected|paired|headphones|earbuds|gadgets)\\b");

    private static final String CAR = "(?:my|the|our) car(?:'s)?(?: bluetooth| stereo| audio| system| kit)?";
    private static final Pattern CAR_THIS = Pattern.compile("^(?:this one|this device|this bluetooth|the connected device|the one connected"
            + "|the current bluetooth|the bluetooth connected now|what i am connected to)(?: device)? is " + CAR + "$"
            + "|^this is " + CAR.replace("(?: bluetooth| stereo| audio| system| kit)?", " (?:bluetooth|stereo|audio|system|kit)") + "$"
            + "|^(?:remember|save|set|mark) (?:this|this bluetooth|this device|the connected device) as " + CAR + "$");
    private static final Pattern CAR_NAMED = Pattern.compile("^(?:my|the) car(?:'s)? bluetooth (?:is|is called|name is) (?:called )?(.+)$");
    private static final Pattern CAR_NAMED_2 = Pattern.compile("^(?:set|save|use|mark|remember) (.+?) as " + CAR + "$|^(.+?) is my car(?:'s)? bluetooth$");
    private static final String START_DRIVE = "(?:please )?(?:start|turn on|switch on|put on|enable|go into|use|switch to|activate) (?:the )?(?:driving|drive) mode";
    private static final Pattern AUTO_ON_A = Pattern.compile("^(?:when|whenever|once|if|every time) (?:i|the phone|my phone) (?:connect|connects|am connected|is connected)"
            + " (?:to|with) " + DEV + "(?: bluetooth)?(?: then)? " + START_DRIVE + "(?: automatically)?$");
    private static final Pattern AUTO_ON_B = Pattern.compile("^" + START_DRIVE + " (?:automatically )?(?:when|whenever|once|if|every time) (?:i|the phone|my phone)"
            + " (?:connect to|connects to|get in|get into|am in|connect with) " + DEV + "(?: bluetooth)?$");
    private static final Pattern AUTO_ON_C = Pattern.compile("^(?:turn on|switch on|enable|start|set up) (?:the )?(?:auto|automatic) (?:driving|car) mode$"
            + "|^(?:auto|automatic) (?:driving|car) mode on$|^" + START_DRIVE + " automatically(?: in the car| when i am in the car| when i drive)?$");
    private static final Pattern AUTO_OFF = Pattern.compile("^(?:turn off|switch off|disable|stop) (?:the )?(?:auto|automatic) (?:driving|car) mode$"
            + "|^(?:auto|automatic) (?:driving|car) mode off$"
            + "|^(?:do not|dont|don't|stop) (?:start|starting|turn on|turning on) (?:the )?driving mode (?:automatically|when i connect.*|in the car)$"
            + "|^forget (?:my|the) car(?:'s)? bluetooth$");
    private static final Pattern CAR_STATUS = Pattern.compile("^(?:what|which)(?: device)? is (?:my|the) car(?:'s)? bluetooth$"
            + "|^is (?:the )?(?:auto|automatic) (?:driving|car) mode on$|^which bluetooth is my car$");

    // ------------------------------------------------------------------ parsing

    /** @param reminders {task, label} of the saved Bluetooth reminders, so "cancel the milk reminder" can be ours */
    static TriggerCommand parse(String command, Collection<String[]> reminders) {
        String c = normalise(command);
        if (c.isEmpty()) return NONE;

        Matcher m;
        if (AUTO_OFF.matcher(c).matches()) return of(Kind.CAR_AUTO_OFF);
        if (CAR_STATUS.matcher(c).matches()) return of(Kind.CAR_STATUS);
        for (Pattern p : new Pattern[]{AUTO_ON_A, AUTO_ON_B}) {
            m = p.matcher(c);
            if (m.matches()) return new TriggerCommand(Kind.CAR_AUTO_ON, "", m.group(1).trim(), true, null);
        }
        if (AUTO_ON_C.matcher(c).matches()) return of(Kind.CAR_AUTO_ON);
        if (CAR_THIS.matcher(c).matches()) return of(Kind.CAR_SET);
        m = CAR_NAMED.matcher(c);
        if (m.matches()) return new TriggerCommand(Kind.CAR_SET, "", m.group(1).trim(), true, null);
        m = CAR_NAMED_2.matcher(c);
        if (m.matches()) {
            String name = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
            if (!name.matches("(?:this|it|that|here|the place|this place|this location)")) {
                return new TriggerCommand(Kind.CAR_SET, "", name, true, null);
            }
            return of(Kind.CAR_SET);
        }

        boolean reminderWord = REMINDER_WORD.matcher(c).find();
        if (reminderWord && CANCEL_VERB.matcher(c).find()) return parseCancel(c, reminders);
        if (reminderWord && !c.contains("remind me")) {
            if (LIST_PLACES.matcher(c).find() && (LIST_CUE.matcher(c).find() || c.matches("^(?:my\\s+)?.*reminders$"))) return of(Kind.LIST_ALL);
            if (BT_REMINDERS.matcher(c).find() && (LIST_CUE.matcher(c).find() || c.matches("^(?:my\\s+)?(?:bluetooth|device|car) reminders$"))) {
                return of(Kind.LIST_BT);
            }
        }
        if (REMIND.matcher(c).find()) {
            TriggerCommand add = parseAdd(c);
            if (add != null) return add;
        }
        if (!c.contains("remind") && !c.matches("^(?:turn|switch|connect|disconnect|pair|open|enable|disable)\\b.*")
                && DEVICES.matcher(c).matches() && DEVICES_NOUN.matcher(c).find()) {
            boolean connectedOnly = c.contains("connected") && !c.contains("paired");
            return new TriggerCommand(Kind.DEVICES, "", null, connectedOnly, null);
        }
        return NONE;
    }

    private static TriggerCommand parseAdd(String c) {
        Matcher m = T_HERE.matcher(c);
        if (m.find()) return new TriggerCommand(Kind.LEAVE_HERE, task(cut(c, m)), null, m.group(2) != null, null);

        m = T_CAR.matcher(c);
        if (m.find()) return new TriggerCommand(Kind.BT_ADD, task(cut(c, m)), "car", !m.group(1).equals("out of"), null);
        m = T_WEAR.matcher(c);
        if (m.find()) {
            boolean on = m.group(1).matches("put on|wear|put in");
            return new TriggerCommand(Kind.BT_ADD, task(cut(c, m)), m.group(2), on, null);
        }
        m = T_I.matcher(c);
        if (m.find()) {
            String dev = DeviceKind.cleanSpoken(m.group(2));
            if (validDevice(dev) && deviceLike(dev, c)) return new TriggerCommand(Kind.BT_ADD, task(cut(c, m)), dev, !m.group(1).startsWith("disconnect")
                    && !m.group(1).startsWith("lose"), null);
        }
        m = T_DEV.matcher(c);
        if (m.find()) {
            String dev = DeviceKind.cleanSpoken(m.group(1));
            if (validDevice(dev) && deviceLike(dev, c)) return new TriggerCommand(Kind.BT_ADD, task(cut(c, m)), dev, !m.group(2).contains("disconnect"), null);
        }
        return null;
    }

    /** "the internet", "wifi", "a call" are not Bluetooth devices. */
    private static boolean validDevice(String dev) {
        if (dev.isEmpty() || dev.split(" ").length > 5) return false;
        return !dev.matches("(?:.* )?(?:internet|wifi|wi fi|network|vpn|hotspot|charger|charging|power|call|meeting|server|zoom|teams|data|mobile data"
                + "|i|we|phone|my phone|it|that|this|them|him|her|you|me|everyone|anyone|people|friends?)(?: .*)?");
    }

    /** Lower-case names of the paired devices, filled by the store, so "when I connect to Swift" counts. */
    static volatile Collection<String> knownDevices = java.util.Collections.emptySet();

    private static final Pattern BRANDS = Pattern.compile("\\b(?:jbl|boat|bose|sony|samsung|galaxy|oneplus|realme|noise|marshall|redmi|apple"
            + "|pixel|nothing|skullcandy|sennheiser|philips|mivi|ptron|zebronics|boult|harman|beats|anker|soundcore|huawei|oppo|vivo)\\b|\\d");

    /** A device and not a person: a kind ("earbuds"), a device-sounding name, a paired name, or "Bluetooth" was said. */
    private static boolean deviceLike(String dev, String c) {
        if (DeviceKind.spoken(dev) != null || c.contains("bluetooth") || DeviceKind.classify(dev, -1) != DeviceKind.OTHER) return true;
        if (BRANDS.matcher(dev).find()) return true;
        for (String k : knownDevices) {
            if (DeviceKind.nameMatches(dev, k)) return true;
        }
        return false;
    }

    private static String cut(String c, Matcher m) {
        return (c.substring(0, m.start()) + " " + c.substring(m.end())).replaceAll("\\s+", " ").trim();
    }

    /** What's left once the trigger clause is cut out: "remind me to buy milk" → "buy milk". */
    static String task(String rest) {
        Matcher m = REMIND_LEAD.matcher(rest);
        String t = rest;
        if (m.find()) {
            String before = rest.substring(0, m.start())
                    .replaceAll("\\b(?:please|hey|hi|jarvis|ok|okay|can|could|will|would|you|kindly)\\b", " ").trim();
            t = (before.isEmpty() ? "" : before + " ") + rest.substring(m.end());
        }
        String s = t.trim();
        String before;
        do {
            before = s;
            s = s.replaceFirst("^(?:remind me to|remind me|tell me to|to|that|about|of|for|i should|i need to|i have to|i must|and|then)\\s+", "")
                    .replaceFirst("\\s+(?:please|okay|ok|jarvis|and|then)$", "")
                    .replaceFirst("^(?:to|and|then)$", "")
                    .trim();
        } while (!s.equals(before));
        return s;
    }

    private static TriggerCommand parseCancel(String c, Collection<String[]> reminders) {
        if (BT_REMINDERS.matcher(c).find() && (ALL.matcher(c).find() || query(c).isEmpty())) return of(Kind.CANCEL_ALL);
        String q = query(c);
        if (q.isEmpty() || reminders == null) return NONE;
        for (String[] r : reminders) {
            if (scoreWords(q, r[0] + " " + r[1]) > 0) return new TriggerCommand(Kind.CANCEL, "", null, true, q);
        }
        return NONE;
    }

    private static String query(String c) {
        return CANCEL_VERB.matcher(c).replaceAll(" ")
                .replaceAll("\\b(?:the|my|a|an|all|reminders?|bluetooth|device|for|about|to|when|i|me|please|that|one|of|and|connect|connecting|set)\\b", " ")
                .replaceAll("\\s+", " ").trim();
    }

    /** Words found in the haystack, when at least half of the significant words are; else 0. */
    static int scoreWords(String query, String hay) {
        String h = " " + DeviceKind.normalise(hay) + " ";
        int found = 0;
        int total = 0;
        for (String w : DeviceKind.normalise(query).split("\\s+")) {
            if (w.length() < 3) continue;
            total++;
            if (h.contains(" " + w)) found++;
        }
        return total > 0 && found * 2 >= total ? found : 0;
    }

    static String normalise(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Punct}&&[^']]", " ")
                .replaceAll("\\bi'm\\b|\\bim\\b|\\bi m\\b", "i am")
                .replaceAll("\\bblue tooth\\b", "bluetooth")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
