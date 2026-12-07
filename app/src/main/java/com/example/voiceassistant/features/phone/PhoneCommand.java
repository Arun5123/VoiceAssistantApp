package com.example.voiceassistant.features.phone;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the everyday phone tasks that no other feature handles (pure Java, unit-tested).
 * {@code command} is the router's English text: lower-case, punctuation stripped (Tamil speech
 * is translated first). Every pattern is anchored to the whole utterance so nothing is stolen
 * from other features, the built-ins or web questions.
 *
 * <p>What the user can say:
 * <ul>
 *   <li>Toggles Android won't let apps flip (opens the right switch, or says it's already so):
 *       "turn on hotspot", "switch off NFC", "turn on airplane mode", "turn on battery saver",
 *       "turn on dark mode", "turn on location", "cast my screen to the TV", "turn on VPN",
 *       and the status questions "is airplane mode on", "is location on", "is dark mode on".</li>
 *   <li>Settings pages: "open display settings", "open sound settings", "developer options",
 *       "open data usage settings", "change my wallpaper".</li>
 *   <li>Auto-rotate: "turn on auto rotate", "lock the rotation", "is auto rotate on".</li>
 *   <li>Screen timeout: "set screen timeout to 2 minutes", "keep the screen on longer", "what's my screen timeout".</li>
 *   <li>Volume levels: "set the volume to 40 percent", "max volume", "ring volume to 5",
 *       "alarm volume up", "what's the volume". (Plain "volume up/down" and "mute" stay built-in.)</li>
 *   <li>Camera: "take a photo", "take a selfie", "record a video".</li>
 *   <li>Split screen: "split screen", "exit split screen".</li>
 *   <li>Apps: "uninstall Candy Crush", "app info for WhatsApp", "force stop Instagram",
 *       "clear the cache of Chrome".</li>
 *   <li>Data usage: "how much mobile data have I used today", "wifi data usage this month".</li>
 *   <li>Clipboard: "what's on my clipboard", "copy that", "copy my location", "copy my number", "clear the clipboard".</li>
 *   <li>Cab and food: "book a cab to the airport", "get me an auto", "order food", "order biryani on Swiggy".</li>
 *   <li>Downloads: "show my downloads".</li>
 * </ul>
 */
public final class PhoneCommand {

    public enum Kind {
        TOGGLE, TOGGLE_STATUS, SETTINGS_PAGE,
        ROTATE_ON, ROTATE_OFF, ROTATE_STATUS,
        TIMEOUT_SET, TIMEOUT_ASK, TIMEOUT_STATUS,
        VOLUME_SET, VOLUME_STEP, VOLUME_STATUS,
        PHOTO, SELFIE, VIDEO,
        SPLIT_SCREEN,
        UNINSTALL, APP_INFO, FORCE_STOP, CLEAR_CACHE,
        DATA_USAGE,
        CLIP_READ, CLIP_COPY_REPLY, CLIP_COPY_LOCATION, CLIP_COPY_NUMBER, CLIP_CLEAR,
        CAB, FOOD,
        DOWNLOADS
    }

    /** Things that open a switch or panel. */
    public enum Toggle { HOTSPOT, NFC, AIRPLANE, BATTERY_SAVER, DARK_MODE, LOCATION, CAST, VPN }

    /** Settings pages that can be opened directly. */
    public enum Page { DISPLAY, SOUND, BATTERY, STORAGE, APPS, SECURITY, PRIVACY, ACCESSIBILITY, DEVELOPER,
        DATE_TIME, LANGUAGE, KEYBOARD, ACCOUNTS, ABOUT, DATA_USAGE, NETWORK, DEFAULT_APPS, WALLPAPER }

    /** Volume streams. */
    public enum Stream { MEDIA, RING, ALARM, CALL, NOTIFICATION }

    /** Data usage periods. */
    public enum Period { TODAY, YESTERDAY, WEEK, MONTH }

    public final Kind kind;
    /** TOGGLE / TOGGLE_STATUS. */
    public final Toggle toggle;
    /** TOGGLE: TRUE on, FALSE off, null "just open it". */
    public final Boolean on;
    public final Page page;
    public final Stream stream;
    /** VOLUME_SET: percent (0-100) when {@link #percent}, else steps; VOLUME_STEP: +1/-1; TIMEOUT_SET: seconds. */
    public final int value;
    public final boolean percent;
    /** DATA_USAGE: the period asked about, or null for "today and this month". */
    public final Period period;
    /** DATA_USAGE: true for Wi-Fi, false for mobile data. */
    public final boolean wifi;
    /** App name (apps), destination (cab), dish (food), or "" . */
    public final String target;
    /** CAB / FOOD: the app the user named ("uber", "swiggy"), or "". */
    public final String app;

    private PhoneCommand(Builder b) {
        kind = b.kind;
        toggle = b.toggle;
        on = b.on;
        page = b.page;
        stream = b.stream;
        value = b.value;
        percent = b.percent;
        period = b.period;
        wifi = b.wifi;
        target = b.target == null ? "" : b.target.trim();
        app = b.app == null ? "" : b.app.trim();
    }

    private static final class Builder {
        Kind kind;
        Toggle toggle;
        Boolean on;
        Page page;
        Stream stream = Stream.MEDIA;
        int value = -1;
        boolean percent;
        Period period = Period.MONTH;
        boolean wifi;
        String target;
        String app;

        Builder(Kind kind) {
            this.kind = kind;
        }

        PhoneCommand build() {
            return new PhoneCommand(this);
        }
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex);
    }

    // ------------------------------------------------------------------ shared pieces

    private static final String THE = "(?:the |my |this |your )?";
    private static final String TAIL = "(?: (?:for me|now|right now|please|quickly))?";
    private static final Pattern LEAD = p("^(?:(?:hey |ok |okay )?jarvis |please |can you |could you |will you |would you )+");

    /** Toggle subjects: the group captures what was named. */
    private static final String[][] TOGGLE_WORDS = {
            {"HOTSPOT", "(?:mobile |wifi |personal |portable )?(?:hotspot|hot spot)|(?:usb )?tethering"},
            {"NFC", "nfc"},
            {"AIRPLANE", "(?:airplane|aeroplane|flight|plane|aircraft) mode"},
            {"BATTERY_SAVER", "(?:battery|power) sav(?:er|ing)(?: mode)?|low power mode|power save mode"},
            {"DARK_MODE", "(?:dark|night) (?:mode|theme)"},
            {"LOCATION", "(?:location|gps)(?: services?| access)?"},
            {"CAST", "screen cast(?:ing)?|screen mirroring|smart view|casting|screen sharing to (?:the )?tv"},
            {"VPN", "vpn"},
    };

    private static final Pattern ON_VERB = p("^(?:turn on|switch on|put on|enable|activate|start)$");
    private static final Pattern OFF_VERB = p("^(?:turn off|switch off|put off|disable|deactivate|stop|close)$");

    // ------------------------------------------------------------------ parse

    /** Parses one command, or returns null when it isn't one of ours. */
    public static PhoneCommand parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim()
                .replace("wi-fi", "wifi").replace("wi fi", "wifi")
                .replaceAll("[?.!,]+$", "").replaceAll("\\s+", " ");
        c = LEAD.matcher(c).replaceFirst("").trim();
        if (c.isEmpty()) return null;
        PhoneCommand r;
        if ((r = toggle(c)) != null) return r;
        if ((r = settingsPage(c)) != null) return r;
        if ((r = rotate(c)) != null) return r;
        if ((r = timeout(c)) != null) return r;
        if ((r = volume(c)) != null) return r;
        if ((r = camera(c)) != null) return r;
        if ((r = split(c)) != null) return r;
        if ((r = apps(c)) != null) return r;
        if ((r = dataUsage(c)) != null) return r;
        if ((r = clipboard(c)) != null) return r;
        if ((r = cab(c)) != null) return r;
        if ((r = food(c)) != null) return r;
        if ((r = downloads(c)) != null) return r;
        return null;
    }

    // ------------------------------------------------------------------ toggles

    private static PhoneCommand toggle(String c) {
        for (String[] t : TOGGLE_WORDS) {
            String w = "(" + t[1] + ")";
            Toggle which = Toggle.valueOf(t[0]);
            // "turn on the hotspot", "enable nfc"
            Matcher m = p("^(turn on|switch on|put on|turn off|switch off|put off|enable|disable|activate|deactivate|start|stop|close) "
                    + THE + w + TAIL + "$").matcher(c);
            if (m.find()) return toggleCmd(which, ON_VERB.matcher(m.group(1)).matches() ? Boolean.TRUE : Boolean.FALSE);
            // "turn the hotspot on", "location off", "put the phone in airplane mode"
            m = p("^(?:(?:turn|switch|put|set) " + THE + ")?" + w + " (on|off)" + TAIL + "$").matcher(c);
            if (m.find()) return toggleCmd(which, "on".equals(m.group(2)));
            m = p("^(?:put|switch|set|keep) " + THE + "(?:phone|mobile) (?:in|on|to|into) " + w + "$").matcher(c);
            if (m.find()) return toggleCmd(which, Boolean.TRUE);
            m = p("^(?:take|get) " + THE + "(?:phone|mobile) out of " + w + "$|^(?:exit|leave|come out of) " + w + "$").matcher(c);
            if (m.find()) return toggleCmd(which, Boolean.FALSE);
            // "open hotspot settings", "hotspot settings"
            if (p("^(?:(?:open|show|go to|take me to|launch) " + THE + ")?" + w + " (?:settings?|panel|page|options)$").matcher(c).find()
                    || p("^(?:open|show) " + THE + w + "$").matcher(c).find()) {
                return toggleCmd(which, null);
            }
            // "is airplane mode on", "is my location off", "check vpn status"
            if (p("^(?:is|are) " + THE + w + " (?:on|off|enabled|disabled|active|turned on|turned off|switched on|switched off|working|connected)$").matcher(c).find()
                    || p("^(?:check |what is |what's |whats )?" + THE + w + " status$").matcher(c).find()
                    || p("^(?:am i|is (?:the |my )?phone) (?:in|on|using) " + THE + w + "$").matcher(c).find()) {
                PhoneCommand.Builder b = new Builder(Kind.TOGGLE_STATUS);
                b.toggle = which;
                return b.build();
            }
        }
        // Special phrasings.
        if (p("^(?:share|give) " + THE + "(?:internet|mobile data|data|net|connection)(?: with (?:my |the )?(?:laptop|computer|pc|friend|tablet|tv))?$").matcher(c).find()) {
            return toggleCmd(Toggle.HOTSPOT, Boolean.TRUE);
        }
        if (p("^(?:switch|change|go) (?:back )?to light (?:mode|theme)$|^light (?:mode|theme)(?: on)?$|^turn on light (?:mode|theme)$").matcher(c).find()) {
            return toggleCmd(Toggle.DARK_MODE, Boolean.FALSE);
        }
        if (p("^(?:switch|change|go) to (?:dark|night) (?:mode|theme)$").matcher(c).find()) {
            return toggleCmd(Toggle.DARK_MODE, Boolean.TRUE);
        }
        if (p("^save (?:my |the )?battery$").matcher(c).find()) return toggleCmd(Toggle.BATTERY_SAVER, Boolean.TRUE);
        if (p("^(?:cast|mirror|project) " + THE + "(?:screen|phone|mobile|display)(?: (?:to|on) " + THE + "(?:tv|television|laptop|projector|screen))?$").matcher(c).find()) {
            return toggleCmd(Toggle.CAST, Boolean.TRUE);
        }
        return null;
    }

    private static PhoneCommand toggleCmd(Toggle t, Boolean on) {
        Builder b = new Builder(Kind.TOGGLE);
        b.toggle = t;
        b.on = on;
        return b.build();
    }

    // ------------------------------------------------------------------ settings pages

    private static final String[][] PAGES = {
            {"DISPLAY", "display|screen|display and brightness"},
            {"SOUND", "sound|sounds|sound and vibration|volume|ringtone|ringtones|audio"},
            {"BATTERY", "battery|power|battery usage|device care"},
            {"STORAGE", "storage|memory"},
            {"APPS", "apps?|applications?|installed apps"},
            {"SECURITY", "security|lock screen|screen lock|fingerprint|biometrics?|security and privacy|biometrics and security"},
            {"PRIVACY", "privacy|permissions?|permission manager"},
            {"ACCESSIBILITY", "accessibility"},
            {"DEVELOPER", "developer|developer options?|developer mode"},
            {"DATE_TIME", "date and time|date|time|date & time|clock"},
            {"LANGUAGE", "language|languages|language and input"},
            {"KEYBOARD", "keyboard|keyboards|input method"},
            {"ACCOUNTS", "accounts?|accounts and backup|sync|backup"},
            {"ABOUT", "about phone|about device|about"},
            {"DATA_USAGE", "data usage|data use"},
            {"NETWORK", "mobile network|mobile networks|network|sim|sim card|sim cards|connections"},
            {"DEFAULT_APPS", "default apps?|default applications?"},
    };

    private static PhoneCommand settingsPage(String c) {
        if (p("^(?:change|set|update) " + THE + "(?:wallpaper|background|home screen wallpaper|lock screen wallpaper)$"
                + "|^(?:open|show) " + THE + "wallpapers?(?: settings)?$|^wallpaper settings$").matcher(c).find()) {
            return page(Page.WALLPAPER);
        }
        if (p("^(?:open|show|go to|take me to|launch|enable|turn on) " + THE + "developer (?:options?|mode)$|^developer options$").matcher(c).find()) {
            return page(Page.DEVELOPER);
        }
        for (String[] pg : PAGES) {
            String w = "(?:" + pg[1] + ")";
            if (p("^(?:(?:open|show|go to|take me to|launch|show me) " + THE + ")?(?:phone )?" + w + " settings?(?: page)?$").matcher(c).find()
                    || p("^(?:open|show|go to|take me to) " + THE + "settings? (?:for|of) " + THE + w + "$").matcher(c).find()) {
                return page(Page.valueOf(pg[0]));
            }
        }
        return null;
    }

    private static PhoneCommand page(Page pg) {
        Builder b = new Builder(Kind.SETTINGS_PAGE);
        b.page = pg;
        return b.build();
    }

    // ------------------------------------------------------------------ auto-rotate

    private static final String ROTATE = "(?:auto ?rotat(?:e|ion)|auto-rotat(?:e|ion)|automatic rotation|screen rotation|rotation|auto screen rotation)";

    private static PhoneCommand rotate(String c) {
        if (p("^(?:lock|freeze) " + THE + "(?:screen |phone )?(?:rotation|orientation)$|^(?:rotation|portrait) lock(?: on)?$"
                + "|^(?:turn on|enable) " + THE + "(?:rotation|portrait) lock$|^(?:keep|lock) " + THE + "(?:screen|phone) (?:in )?portrait(?: mode)?$").matcher(c).find()) {
            return new Builder(Kind.ROTATE_OFF).build();
        }
        if (p("^unlock " + THE + "(?:screen |phone )?(?:rotation|orientation)$|^(?:turn off|disable) " + THE + "(?:rotation|portrait) lock$"
                + "|^(?:let|make) " + THE + "(?:screen|phone) rotate$").matcher(c).find()) {
            return new Builder(Kind.ROTATE_ON).build();
        }
        Matcher m = p("^(turn on|switch on|turn off|switch off|enable|disable|start|stop) " + THE + ROTATE + TAIL + "$").matcher(c);
        if (m.find()) return new Builder(ON_VERB.matcher(m.group(1)).matches() ? Kind.ROTATE_ON : Kind.ROTATE_OFF).build();
        m = p("^(?:(?:turn|switch|set) " + THE + ")?" + ROTATE + " (on|off)$").matcher(c);
        if (m.find()) return new Builder("on".equals(m.group(1)) ? Kind.ROTATE_ON : Kind.ROTATE_OFF).build();
        if (p("^(?:is|are) " + THE + ROTATE + "(?: lock)? (?:on|off|enabled|disabled)$|^" + THE + ROTATE + " status$").matcher(c).find()) {
            return new Builder(Kind.ROTATE_STATUS).build();
        }
        return null;
    }

    // ------------------------------------------------------------------ screen timeout

    private static final String TIMEOUT = "(?:screen (?:timeout|time out|time-out|off time|sleep time|sleep timer)|display timeout|sleep timeout|screen sleep)";
    private static final Pattern DURATION = p("\\b(\\d{1,3}|a|an|one|two|three|five|ten|fifteen|thirty|half (?:a|an)) ?"
            + "(seconds?|secs?|minutes?|mins?|hours?|hrs?)\\b");

    private static PhoneCommand timeout(String c) {
        Matcher m = p("^(?:set|change|make|put|increase|decrease|reduce|extend|update) " + THE + TIMEOUT + "(?: to| as| at)? (.+)$").matcher(c);
        if (m.find()) {
            int s = seconds(m.group(1));
            if (s > 0) return timeoutCmd(s);
        }
        m = p("^" + THE + TIMEOUT + " (?:to )?(.+)$").matcher(c);
        if (m.find() && seconds(m.group(1)) > 0) return timeoutCmd(seconds(m.group(1)));
        m = p("^(?:keep|leave) " + THE + "(?:screen|display) (?:on|awake) (?:for )?(.+)$").matcher(c);
        if (m.find()) {
            String rest = m.group(1);
            int s = seconds(rest);
            if (s > 0) return timeoutCmd(s);
            if (p("^(?:longer|for longer|more|a bit longer|a little longer)$").matcher(rest).find()) return new Builder(Kind.TIMEOUT_ASK).build();
        }
        if (p("^(?:keep|leave) " + THE + "(?:screen|display) (?:on|awake)(?: longer)?$").matcher(c).find()) return new Builder(Kind.TIMEOUT_ASK).build();
        if (p("^(?:change|set|increase|decrease|reduce|extend|adjust) " + THE + TIMEOUT + "$|^(?:my )?screen (?:goes|turns) off too (?:fast|quickly|soon)$"
                + "|^(?:stop|don't let) " + THE + "screen (?:from )?(?:going|turning) off (?:so )?(?:fast|quickly|soon)$").matcher(c).find()) {
            return new Builder(Kind.TIMEOUT_ASK).build();
        }
        if (p("^(?:what(?:'s| is) |whats |check )?" + THE + TIMEOUT + "(?: set to| now| status)?$|^how long (?:does|will) " + THE + "screen stay on$").matcher(c).find()) {
            return new Builder(Kind.TIMEOUT_STATUS).build();
        }
        return null;
    }

    private static PhoneCommand timeoutCmd(int seconds) {
        Builder b = new Builder(Kind.TIMEOUT_SET);
        b.value = seconds;
        return b.build();
    }

    /** "2 minutes" -> 120, "30 seconds" -> 30, "half a minute" -> 30, "1 hour" -> 3600; 0 when none. */
    static int seconds(String text) {
        if (text == null) return 0;
        Matcher m = DURATION.matcher(text.toLowerCase(Locale.ROOT));
        if (!m.find()) return 0;
        String n = m.group(1);
        String unit = m.group(2);
        double count;
        switch (n) {
            case "a": case "an": case "one": count = 1; break;
            case "two": count = 2; break;
            case "three": count = 3; break;
            case "five": count = 5; break;
            case "ten": count = 10; break;
            case "fifteen": count = 15; break;
            case "thirty": count = 30; break;
            default:
                if (n.startsWith("half")) count = 0.5;
                else count = Integer.parseInt(n);
        }
        int mult = unit.startsWith("s") ? 1 : unit.startsWith("m") ? 60 : 3600;
        return (int) Math.round(count * mult);
    }

    // ------------------------------------------------------------------ volume

    private static final String STREAM = "(media|music|video|ring|ringer|ringtone|ringing|call|in call|calling|alarm|alarms|notification|notifications)";
    private static final String LEVEL = "(\\d{1,3}) ?(%|percent|per cent)?|(max|maximum|full|highest|loudest|100 percent)|(min|minimum|lowest|zero|quietest)|(half|medium|middle|50 50)";

    private static PhoneCommand volume(String c) {
        // "set the volume to 40 percent", "ring volume to 5", "alarm volume max"
        Matcher m = p("^(?:(?:set|change|put|make|turn|keep|bring) " + THE + ")?(?:" + STREAM + " )?(?:volume|sound)(?: level)? (?:to |at |on )?(?:" + LEVEL + ")$").matcher(c);
        if (m.find()) return volumeSet(m.group(1), m, 2);
        // "max volume", "full volume for ringtone", "maximum alarm volume"
        m = p("^(?:(?:set|put|turn|make) " + THE + ")?(?:(max|maximum|full|highest)|(min|minimum|lowest)|(half)) (?:" + STREAM + " )?volume(?: (?:for|of) " + THE + STREAM + ")?$").matcher(c);
        if (m.find()) {
            Builder b = new Builder(Kind.VOLUME_SET);
            String s = m.group(4) != null ? m.group(4) : m.group(5);
            b.stream = stream(s);
            b.percent = true;
            b.value = m.group(1) != null ? 100 : m.group(2) != null ? 0 : 50;
            return b.build();
        }
        // "ring volume up", "increase the alarm volume" (plain "volume up" stays built-in)
        m = p("^(?:turn |set )?" + THE + STREAM + " volume (up|down)$").matcher(c);
        if (m.find()) return volumeStep(m.group(1), "up".equals(m.group(2)));
        m = p("^(increase|raise|turn up|decrease|lower|reduce|turn down) " + THE + STREAM + " volume$").matcher(c);
        if (m.find()) return volumeStep(m.group(2), p("^(?:increase|raise|turn up)$").matcher(m.group(1)).find());
        // "what's the volume", "how loud is my ringtone"
        m = p("^(?:what(?:'s| is) |whats |check |tell me )" + THE + "(?:current )?(?:" + STREAM + " )?volume(?: level)?(?: now)?$"
                + "|^(?:current )?volume level$|^how loud is " + THE + STREAM + "(?: volume)?$").matcher(c);
        if (m.find()) {
            Builder b = new Builder(Kind.VOLUME_STATUS);
            String s = m.group(1) != null ? m.group(1) : m.group(2);
            b.stream = s == null ? null : stream(s);
            return b.build();
        }
        return null;
    }

    private static PhoneCommand volumeSet(String streamWord, Matcher m, int g) {
        Builder b = new Builder(Kind.VOLUME_SET);
        b.stream = stream(streamWord);
        if (m.group(g) != null) {
            int n = Integer.parseInt(m.group(g));
            boolean pct = m.group(g + 1) != null || n > 15;
            b.value = pct ? Math.min(100, n) : n;
            b.percent = pct;
        } else {
            b.percent = true;
            b.value = m.group(g + 2) != null ? 100 : m.group(g + 3) != null ? 0 : 50;
        }
        return b.build();
    }

    private static PhoneCommand volumeStep(String streamWord, boolean up) {
        Builder b = new Builder(Kind.VOLUME_STEP);
        b.stream = stream(streamWord);
        b.value = up ? 1 : -1;
        return b.build();
    }

    static Stream stream(String w) {
        if (w == null) return Stream.MEDIA;
        if (w.startsWith("ring")) return Stream.RING;
        if (w.startsWith("alarm")) return Stream.ALARM;
        if (w.contains("call")) return Stream.CALL;
        if (w.startsWith("notification")) return Stream.NOTIFICATION;
        return Stream.MEDIA;
    }

    // ------------------------------------------------------------------ camera

    private static PhoneCommand camera(String c) {
        if (p("^(?:take|click|capture|snap|shoot) " + "(?:a |an |my |me a |one )?selfie(?: of me)?" + TAIL + "$|^selfie(?: mode| camera)?$"
                + "|^(?:open|start|launch) " + THE + "(?:front|selfie) camera$|^(?:open|start) " + THE + "camera (?:in|for) selfie(?: mode)?$").matcher(c).find()) {
            return new Builder(Kind.SELFIE).build();
        }
        if (p("^(?:take|click|capture|snap|shoot) (?:a |an |one )?(?:photo|picture|pic|photograph|snap|snapshot|shot)" + TAIL + "$"
                + "|^(?:take|click) (?:a )?(?:photo|picture|pic) (?:with|using) " + THE + "camera$").matcher(c).find()) {
            return new Builder(Kind.PHOTO).build();
        }
        if (p("^(?:record|shoot|take|capture|start recording) (?:a |an |one )?video" + TAIL + "$|^(?:open|start) " + THE + "(?:video camera|camera (?:in|for) video(?: mode)?)$").matcher(c).find()) {
            return new Builder(Kind.VIDEO).build();
        }
        return null;
    }

    // ------------------------------------------------------------------ split screen

    private static PhoneCommand split(String c) {
        if (p("^(?:(?:open|start|turn on|enable|go to|use|toggle|enter|exit|close|turn off|stop|end|leave|disable) )?" + THE
                + "(?:split ?screen|split view|multi ?window)(?: mode| view)?$|^(?:show|open|use) two apps (?:at once|together|side by side)$").matcher(c).find()) {
            return new Builder(Kind.SPLIT_SCREEN).build();
        }
        return null;
    }

    // ------------------------------------------------------------------ apps

    private static final String APP_END = "(?: app| application)?(?: from (?:my |the |this )?(?:phone|mobile))?";

    private static PhoneCommand apps(String c) {
        Matcher m = p("^uninstall " + THE + "(.+?)" + APP_END + "$").matcher(c);
        if (m.find()) return app(Kind.UNINSTALL, m.group(1));
        m = p("^(?:remove|delete) " + THE + "(.+?) (?:app|application)(?: from (?:my |the |this )?(?:phone|mobile))?$").matcher(c);
        if (m.find()) return app(Kind.UNINSTALL, m.group(1));
        m = p("^(?:force stop|force close|force quit) " + THE + "(.+?)(?: app| application)?$").matcher(c);
        if (m.find()) return app(Kind.FORCE_STOP, m.group(1));
        m = p("^clear " + THE + "(?:cache|app cache|storage|app data|data) (?:of|for|in|from) " + THE + "(.+?)(?: app| application)?$").matcher(c);
        if (m.find()) return app(Kind.CLEAR_CACHE, m.group(1));
        m = p("^clear " + THE + "(.+?)(?:'s)? (?:app )?cache$").matcher(c);
        if (m.find()) return app(Kind.CLEAR_CACHE, m.group(1));
        m = p("^(?:(?:open|show|show me|go to) " + THE + ")?app (?:info|information|details|settings|permissions) (?:for|of) " + THE + "(.+?)(?: app)?$").matcher(c);
        if (m.find()) return app(Kind.APP_INFO, m.group(1));
        m = p("^(?:(?:open|show|show me|go to) " + THE + ")?(.+?) app (?:info|information|details|permissions)$").matcher(c);
        if (m.find()) return app(Kind.APP_INFO, m.group(1));
        return null;
    }

    private static PhoneCommand app(Kind kind, String name) {
        String n = name.trim().replaceAll("^(?:the|my|this) ", "");
        if (n.isEmpty() || n.split(" ").length > 4 || n.matches("(?:the|my|it|this|that|app|apps|an app|all apps|all|everything|phone|cache"
                + "|open|show|show me|go to|browser history|jarvis)")) return null;
        Builder b = new Builder(kind);
        b.target = n;
        return b.build();
    }

    // ------------------------------------------------------------------ data usage

    private static final Pattern DATA_Q = p("^(?:how much|what(?:'s| is)|whats|check|show|tell me|show me)? ?" + THE
            + "(?:(mobile|cellular|sim|wifi|internet) )?data (?:usage|use|used|consumption|have i used|did i use|i(?:'ve| have)? used)(?: so far)?"
            + "(?: (today|yesterday|this week|this month|in the last week|last 7 days|this billing cycle))?(?: so far)?$"
            + "|^how much (?:(mobile|cellular|sim|wifi|internet) )?data (?:have i|did i|i have|i've)(?: already)? (?:used|use|consumed|spent|burned)"
            + "(?: (today|yesterday|this week|this month|so far))?$"
            + "|^(?:(mobile|cellular|wifi|internet) )?data usage (?:for )?(today|yesterday|this week|this month)$");

    private static PhoneCommand dataUsage(String c) {
        Matcher m = DATA_Q.matcher(c);
        if (!m.find()) return null;
        String type = firstNonNull(m, 1, 3, 5);
        String when = firstNonNull(m, 2, 4, 6);
        Builder b = new Builder(Kind.DATA_USAGE);
        b.wifi = "wifi".equals(type);
        if (when == null) b.period = null;
        else if (when.contains("month") || when.contains("billing") || when.equals("so far")) b.period = Period.MONTH;
        else if (when.equals("today")) b.period = Period.TODAY;
        else if (when.equals("yesterday")) b.period = Period.YESTERDAY;
        else b.period = Period.WEEK;
        return b.build();
    }

    private static String firstNonNull(Matcher m, int... groups) {
        for (int g : groups) {
            if (g <= m.groupCount() && m.group(g) != null) return m.group(g);
        }
        return null;
    }

    // ------------------------------------------------------------------ clipboard

    private static PhoneCommand clipboard(String c) {
        if (p("^(?:what(?:'s| is) |whats )(?:on|in) " + THE + "clipboard$|^(?:read|say|tell me) (?:out )?(?:what(?:'s| is) (?:on|in) )?" + THE + "clipboard$"
                + "|^" + THE + "clipboard$|^what did i (?:just )?copy$|^(?:read|say) (?:out )?what i (?:just )?copied$|^(?:show|check) " + THE + "clipboard$").matcher(c).find()) {
            return new Builder(Kind.CLIP_READ).build();
        }
        if (p("^(?:clear|empty|wipe) " + THE + "clipboard$").matcher(c).find()) return new Builder(Kind.CLIP_CLEAR).build();
        if (p("^copy (?:that|this|it|what you (?:just )?said|your (?:last )?(?:answer|reply|message)|the (?:last )?(?:answer|reply))(?: to " + THE + "clipboard)?$").matcher(c).find()) {
            return new Builder(Kind.CLIP_COPY_REPLY).build();
        }
        if (p("^copy " + THE + "(?:current |live )?location(?: link)?(?: to " + THE + "clipboard)?$").matcher(c).find()) {
            return new Builder(Kind.CLIP_COPY_LOCATION).build();
        }
        if (p("^copy " + THE + "(?:own )?(?:phone |mobile )?number(?: to " + THE + "clipboard)?$").matcher(c).find()) {
            return new Builder(Kind.CLIP_COPY_NUMBER).build();
        }
        return null;
    }

    // ------------------------------------------------------------------ cab & food

    private static final String CAB_APPS = "(uber|ola|rapido|namma yatri|blu ?smart)";

    private static PhoneCommand cab(String c) {
        Matcher m = p("^(?:book|get|call|order) (?:me )?(?:a |an )?(?:" + CAB_APPS + " )?(?:cab|taxi|ride|auto|auto rickshaw|bike taxi|bike ride)"
                + "(?: (?:on|from|through|using|in) " + CAB_APPS + ")?(?: (?:to|for) (?:go(?:ing)? to )?(.+))?$").matcher(c);
        if (m.find()) return cabCmd(m.group(1) != null ? m.group(1) : m.group(2), m.group(3));
        m = p("^(?:book|get|order) (?:me )?(?:an? )?" + CAB_APPS + "(?: (?:to|for) (.+))?$").matcher(c);
        if (m.find()) return cabCmd(m.group(1), m.group(2));
        m = p("^i (?:need|want) (?:a |an )?(?:cab|taxi|ride|auto)(?: (?:to|for) (.+))?$").matcher(c);
        if (m.find()) return cabCmd(null, m.group(1));
        return null;
    }

    private static PhoneCommand cabCmd(String app, String dest) {
        Builder b = new Builder(Kind.CAB);
        b.app = app;
        b.target = dest == null ? "" : dest.replaceAll("^(?:the |my )", "");
        if (b.target.matches(".*\\b(?:tomorrow|tonight|at \\d|pm|am)\\b.*")) return null;
        return b.build();
    }

    private static final String FOOD_APPS = "(swiggy|zomato|eatsure|magicpin)";
    private static final String DISH = "(food|lunch|dinner|breakfast|snacks?|biryani|pizza|burger|dosa|idli|parotta|meals|ice cream|cake|chicken|shawarma|noodles|fried rice|something to eat)";

    private static PhoneCommand food(String c) {
        Matcher m = p("^(?:order|order me|i want to order|i'd like to order|get (?:me )?some) (?:some |a |an )?(?:" + DISH + ")(?: online)?(?: (?:on|from|through|using|in) " + FOOD_APPS + ")?$").matcher(c);
        if (m.find()) return foodCmd(m.group(2), m.group(1));
        m = p("^(?:order|get) (?:some |a |an )?(.{2,30}?) (?:on|from|through|using|in) " + FOOD_APPS + "$").matcher(c);
        if (m.find()) return foodCmd(m.group(2), m.group(1));
        m = p("^(?:open " + FOOD_APPS + " (?:and )?order (?:some )?(.+))$").matcher(c);
        if (m.find()) return foodCmd(m.group(1), m.group(2));
        return null;
    }

    private static PhoneCommand foodCmd(String app, String dish) {
        Builder b = new Builder(Kind.FOOD);
        b.app = app;
        b.target = dish == null || dish.equals("food") || dish.equals("something to eat") ? "" : dish;
        return b.build();
    }

    // ------------------------------------------------------------------ downloads

    private static PhoneCommand downloads(String c) {
        if (p("^(?:(?:open|show|show me|go to|take me to) " + THE + ")?(?:downloads?|downloaded files|download folder|downloads folder)$"
                + "|^what (?:have i|did i) (?:just )?download(?:ed)?$|^(?:open|show) (?:my |the )?(?:last|latest|recent) downloads?$").matcher(c).find()) {
            return new Builder(Kind.DOWNLOADS).build();
        }
        return null;
    }

    @Override
    public String toString() {
        StringBuilder s = new StringBuilder(kind.name());
        if (toggle != null) s.append(':').append(toggle).append(on == null ? "" : on ? "+" : "-");
        if (page != null) s.append(':').append(page);
        if (kind.name().startsWith("VOLUME")) s.append(':').append(stream);
        if (value >= 0 || kind == Kind.VOLUME_STEP) s.append('(').append(value).append(percent ? "%" : "").append(')');
        if (kind == Kind.DATA_USAGE) s.append(':').append(wifi ? "wifi" : "mobile").append(':').append(period);
        if (!target.isEmpty()) s.append(" \"").append(target).append('"');
        if (!app.isEmpty()) s.append(" @").append(app);
        return s.toString();
    }
}
