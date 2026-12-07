package com.example.voiceassistant.features.easy;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plain-words scam checker for SMS text, a described call, UPI requests and links (pure Java, all on the
 * phone). It leans to warning, but a normal bank OTP or transaction SMS (no link, no request to share or
 * send anything) is recognised and left alone. Never claims a link is "safe": at best "nothing wrong seen".
 */
public final class ScamGuard {
    private ScamGuard() {}

    public enum Level { SAFE, CAUTION, SCAM }

    /** What a message does that cheats use; each has its own plain sentence. */
    public enum Reason { ASKS_SECRET, LOTTERY, KYC, ELECTRICITY, JOB, PARCEL, AUTHORITY, LOAN, COLLECT, REMOTE, MISTAKE_REFUND, LINK, SHORT_LINK, URGENT }

    public static final class Verdict {
        public final Level level;
        public final int score;
        public final List<Reason> reasons;
        /** True when it is a normal bank/app OTP or transaction message. */
        public final boolean genuineOtp, genuineTransaction;

        Verdict(Level level, int score, List<Reason> reasons, boolean otp, boolean txn) {
            this.level = level;
            this.score = score;
            this.reasons = reasons;
            this.genuineOtp = otp;
            this.genuineTransaction = txn;
        }
    }

    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+|\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:com|in|co|xyz|top|click|link|info|online|site|live|icu|vip|shop|cc|ly|me|net|org|app|work|buzz|rest|gl|to|is)(?:/\\S*)?\\b");
    private static final Pattern NEGATED_SHARE = Pattern.compile("(?i)[^.!?]*\\b(?:do not|don't|dont|never|not to|please do not|kindly do not)\\s+(?:share|disclose|give|tell|reveal|forward|ask|asks|click|call)\\b[^.!?]*[.!?]?");

    private static Pattern p(String re) {
        return Pattern.compile(re, Pattern.CASE_INSENSITIVE);
    }

    private static final Pattern ASKS_SECRET = p("\\b(?:share|send|tell|give|enter|provide|confirm|read out|say|reply with|forward)\\b[^.]{0,30}\\b(?:otp|pin|cvv|password|passcode|card number|card details|aadhaar|aadhar|upi pin|atm pin|secret code)\\b"
            + "|\\b(?:asked|asking|asks|wants|wanted|told me to|tell me to|telling me to|wants me to)\\b[^.]{0,25}\\b(?:otp|pin|cvv|password|card number|card details|aadhaar number|bank details|upi pin|atm pin)\\b"
            + "|\\b(?:otp|pin|cvv|password)\\b[^.]{0,20}\\b(?:to (?:me|us|him|her|the caller|the agent|executive)|over the phone)\\b");
    private static final Pattern LOTTERY = p("\\b(?:lottery|lucky draw|you (?:have )?won|you are (?:the )?winner|i (?:have )?won (?:a |the )?(?:lottery|prize|crore|lakh|gift|kbc)|(?:says|said|told me|telling me) (?:that )?i (?:have )?won|winner|prize money|won a prize|kbc|congratulations[^.]{0,40}(?:won|prize|reward|gift)|claim (?:your )?(?:prize|reward|gift|cashback)|free (?:gift|iphone|recharge)|jackpot|crore rupees? (?:prize|lottery))\\b");
    private static final Pattern KYC = p("\\bkyc\\b[^.]{0,60}\\b(?:expire|expired|expires|update|updated|pending|incomplete|suspend|block|blocked|verify)\\b|\\b(?:update|complete|verify)\\b[^.]{0,20}\\b(?:kyc|pan card|aadhaar|aadhar)\\b[^.]{0,30}\\b(?:now|today|immediately|link|click|within)\\b|\\b(?:pan|aadhaar|aadhar)\\b[^.]{0,30}\\b(?:expired|suspended|blocked|not updated)\\b|\\baccount (?:will be |has been |is )?(?:blocked|suspended|frozen|closed|deactivated)\\b");
    private static final Pattern ELECTRICITY = p("\\b(?:electricity|power|eb|tneb|tangedco|current|light) (?:bill|supply|connection)?[^.]{0,40}\\b(?:will be |is going to be |would be |to be )?(?:disconnect(?:ed)?|cut|cut off|discontinued|snapped)\\b[^.]{0,40}\\b(?:tonight|today|at 9|9 30|within|hours|immediately|pm|call|contact)\\b|\\bprevious (?:month'?s? )?bill (?:was )?not (?:updated|paid)\\b|\\bpower will be (?:cut|disconnected)\\b");
    private static final Pattern JOB = p("\\b(?:part[- ]?time job|work from home|earn (?:rs\\.?|₹)? ?[0-9,]+ ?(?:per|a|every) day|daily income|like (?:and )?subscribe|youtube (?:videos|tasks)|task (?:based|job)|telegram (?:group|channel)|join (?:our )?(?:telegram|whatsapp) group|hr (?:manager|team) from|data entry job|amazon (?:job|work))\\b");
    private static final Pattern PARCEL = p("\\b(?:parcel|package|courier|shipment)\\b[^.]{0,50}\\b(?:held|stuck|returned|undelivered|customs|incomplete address|address (?:is )?(?:incomplete|wrong)|redeliver|redelivery|fee|charges|illegal|seized)\\b|\\bcustoms (?:duty|fee|clearance|charges)\\b");
    private static final Pattern AUTHORITY = p("\\b(?:digital arrest|cbi (?:officer|case)|narcotics|arrest warrant|police case (?:against|on) you|your (?:sim|number|aadhaar) (?:will be|is|has been) (?:blocked|suspended|misused|used)|trai (?:officer|notice)|drugs? (?:found|in your parcel)|money laundering|fedex)\\b");
    private static final Pattern LOAN = p("\\b(?:instant loan|pre[- ]?approved loan|loan (?:approved|sanctioned)[^.]{0,30}(?:click|apply|link)|no documents? (?:needed|required) loan|loan without (?:documents|cibil))\\b");
    private static final Pattern COLLECT = p("\\b(?:collect request|payment request|money request|request money|requested money)\\b|\\b(?:enter|put|type) (?:your )?(?:upi )?pin\\b[^.]{0,30}\\b(?:receive|get|accept|credit)\\b|\\baccept (?:the )?(?:request|collect)\\b[^.]{0,30}\\b(?:receive|get|refund|money)\\b|\\bto receive (?:money|payment|the amount)\\b[^.]{0,30}\\bpin\\b");
    private static final Pattern REMOTE = p("\\b(?:anydesk|any desk|teamviewer|team viewer|quicksupport|quick support|rustdesk|screen shar(?:e|ing)|remote (?:access|control)|install (?:this|the) app)\\b");
    private static final Pattern MISTAKE = p("\\b(?:sent|transferred|paid) (?:to you )?by mistake\\b|\\bwrong(?:ly)? (?:number|transfer|account)\\b[^.]{0,30}\\b(?:return|send back|refund)\\b|\\bplease (?:return|send back|refund) (?:the )?(?:money|amount)\\b");
    private static final Pattern URGENT = p("\\b(?:will be (?:blocked|suspended|closed|disconnected)|immediately|urgent(?:ly)?|right now|within (?:24|12|2|one|two) hours?|last chance|final notice|today only|expires? (?:today|tonight)|act now|hurry|before midnight|within today)\\b");

    private static final Pattern OTP_MSG = p("\\b(?:otp|one time password|verification code|security code|login code|passcode)\\b");
    private static final Pattern OTP_GENUINE_SHAPE = p("\\b(?:is (?:your|the) (?:otp|one time password|verification code|security code|login code)|(?:use|enter) [0-9]{4,8} (?:as|for|to)|[0-9]{4,8} (?:as|is) (?:your|the)|(?:otp|code|password) (?:for|to|is)\\b|valid for [0-9]+ ?(?:min|minutes|mins|seconds|sec)|do not share|don't share|never share|not share (?:this|it|otp))\\b");
    private static final Pattern TXN_MSG = p("\\b(?:debited|credited|withdrawn|deposited|spent|sent rs|received rs|paid rs|txn|transaction)\\b");
    private static final Pattern TXN_SHAPE = p("\\b(?:a/c|ac|acct|account|a/c no|card)\\b[^.]{0,20}(?:x+|\\*+)?[0-9]{3,4}\\b|\\b(?:avl|available) bal|\\b(?:upi ref|ref no|refno|ref:|utr|rrn)\\b|\\bif not you\\b|\\bnot done by you\\b|\\bcall [0-9][0-9 -]{6,}\\b|\\bblock upi\\b|\\bsms block\\b");
    private static final Pattern OFFICIAL_DOMAIN = p("(?:^|\\.)(?:sbi\\.co\\.in|onlinesbi\\.(?:sbi|com)|bank\\.sbi|hdfcbank\\.com|hdfcbk\\.io|icicibank\\.com|axisbank\\.com|kotak\\.com|kotakbank\\.com|indianbank\\.in|canarabank\\.com|bankofbaroda\\.in|pnbindia\\.in|unionbankofindia\\.co\\.in|iobnet\\.co\\.in|paytm\\.com|phonepe\\.com|npci\\.org\\.in|uidai\\.gov\\.in|incometax\\.gov\\.in|[a-z0-9-]+\\.gov\\.in|[a-z0-9-]+\\.nic\\.in|irctc\\.co\\.in|amazon\\.in|flipkart\\.com|jio\\.com|airtel\\.in|myairtel\\.app\\.link|tangedco\\.org|tnebnet\\.org|tneb\\.in)$");
    private static final Pattern SHORTENER = p("^(?:bit\\.ly|tinyurl\\.com|t\\.co|rb\\.gy|cutt\\.ly|is\\.gd|goo\\.gl|ow\\.ly|shorturl\\.at|t\\.ly|s\\.id|tiny\\.cc|rebrand\\.ly|lnkd\\.in|bitly\\.ws|v\\.gd|qr\\.ae|wa\\.link|l\\.ead\\.me)$");
    private static final Pattern BAD_TLD = p("\\.(?:xyz|top|click|link|online|site|live|icu|vip|shop|cc|buzz|rest|work|monster|cfd|sbs|cyou|lol|fun|club|today|support)$");
    private static final Pattern BRAND = p("(?:sbi|hdfc|icici|axis|kotak|paytm|phonepe|gpay|googlepay|npci|uidai|aadhaar|aadhar|incometax|income-tax|tneb|tangedco|epfo|irctc|amazon|flipkart|jio|airtel|bank|kyc|upi|refund|claim|reward|lottery)");

    /** First link in the text, or "". */
    public static String firstLink(String text) {
        if (text == null) return "";
        Matcher m = URL.matcher(text);
        while (m.find()) {
            String g = m.group();
            if (g.matches("(?i)[0-9.]+") || g.matches("(?i)\\d+\\.\\d+")) continue;
            return g.replaceAll("[).,;!]+$", "");
        }
        return "";
    }

    static String host(String link) {
        String l = link.trim();
        if (!l.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) l = "http://" + l;
        try {
            String h = new URI(l).getHost();
            if (h != null) return h.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            // fall through
        }
        Matcher m = Pattern.compile("(?i)^(?:[a-z]+://)?(?:[^/@]*@)?([^/:?#]+)").matcher(link);
        return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
    }

    /** Result of looking at one link on its own. */
    public static final class LinkVerdict {
        public final Level level;
        public final String host;
        public final String reason; // short key: official, short, tld, brand, ip, plain, odd

        LinkVerdict(Level level, String host, String reason) {
            this.level = level;
            this.host = host;
            this.reason = reason;
        }
    }

    public static LinkVerdict checkLink(String link) {
        String h = host(link);
        if (h.isEmpty()) return new LinkVerdict(Level.CAUTION, "", "odd");
        if (h.startsWith("www.")) h = h.substring(4);
        if (link.matches("(?i)^[a-z]+://[^/]*@.*")) return new LinkVerdict(Level.SCAM, h, "odd");
        if (OFFICIAL_DOMAIN.matcher(h).find()) return new LinkVerdict(Level.SAFE, h, "official");
        if (h.matches("[0-9.]+")) return new LinkVerdict(Level.SCAM, h, "ip");
        if (h.contains("xn--")) return new LinkVerdict(Level.SCAM, h, "odd");
        boolean brand = BRAND.matcher(h).find();
        if (brand) return new LinkVerdict(Level.SCAM, h, "brand");
        if (SHORTENER.matcher(h).find()) return new LinkVerdict(Level.CAUTION, h, "short");
        if (BAD_TLD.matcher(h).find()) return new LinkVerdict(Level.SCAM, h, "tld");
        if (h.length() > 30 || h.chars().filter(c -> c == '-').count() >= 3) return new LinkVerdict(Level.CAUTION, h, "odd");
        return new LinkVerdict(Level.CAUTION, h, "plain");
    }

    private static boolean find(Pattern p, String s) {
        return p.matcher(s).find();
    }

    /** Looks at a message body (or a person's description of a call) and gives the verdict. */
    public static Verdict assess(String text) {
        String raw = text == null ? "" : text;
        // Sentences like "Never share your OTP with anyone" are the bank's own advice, not a request.
        String t = NEGATED_SHARE.matcher(raw).replaceAll(" ");
        String lower = t.toLowerCase(Locale.ROOT);
        List<Reason> reasons = new ArrayList<>();
        int score = 0;

        String link = firstLink(raw);
        boolean officialLink = false;
        if (!link.isEmpty()) {
            LinkVerdict lv = checkLink(link);
            if (lv.level == Level.SAFE) {
                officialLink = true;
            } else if ("short".equals(lv.reason)) {
                score += 2;
                reasons.add(Reason.SHORT_LINK);
            } else {
                score += lv.level == Level.SCAM ? 4 : 2;
                reasons.add(Reason.LINK);
            }
        }
        if (find(ASKS_SECRET, lower)) { score += 4; reasons.add(Reason.ASKS_SECRET); }
        if (find(LOTTERY, lower)) { score += 4; reasons.add(Reason.LOTTERY); }
        if (find(KYC, lower)) { score += 3; reasons.add(Reason.KYC); }
        if (find(ELECTRICITY, lower)) { score += 3; reasons.add(Reason.ELECTRICITY); }
        if (find(JOB, lower)) { score += 4; reasons.add(Reason.JOB); }
        if (find(PARCEL, lower)) { score += 3; reasons.add(Reason.PARCEL); }
        if (find(AUTHORITY, lower)) { score += 5; reasons.add(Reason.AUTHORITY); }
        if (find(LOAN, lower)) { score += 3; reasons.add(Reason.LOAN); }
        if (find(COLLECT, lower)) { score += 4; reasons.add(Reason.COLLECT); }
        if (find(REMOTE, lower)) { score += 4; reasons.add(Reason.REMOTE); }
        if (find(MISTAKE, lower)) { score += 2; reasons.add(Reason.MISTAKE_REFUND); }
        if (find(URGENT, lower) && score > 0) { score += 1; reasons.add(Reason.URGENT); }

        boolean noLink = link.isEmpty() || officialLink;
        boolean otpShape = find(OTP_MSG, raw) && find(OTP_GENUINE_SHAPE, raw);
        boolean genuineOtp = otpShape && noLink && score == 0;
        boolean txnShape = find(TXN_MSG, raw) && find(TXN_SHAPE, raw);
        boolean genuineTxn = txnShape && noLink && score == 0;

        Level level = score >= 4 ? Level.SCAM : score >= 2 ? Level.CAUTION : Level.SAFE;
        return new Verdict(level, score, reasons, genuineOtp, genuineTxn);
    }

    // ------------------------------------------------------------------ plain words

    private static Say reasonLine(Reason r) {
        switch (r) {
            case ASKS_SECRET:
                return new Say("It asks for your secret number. No bank, shop or officer will ever ask for your OTP or PIN.",
                        "இது உங்கள் ரகசிய எண்ணைக் கேட்கிறது. எந்த வங்கியோ கடையோ அதிகாரியோ OTP அல்லது PIN எண்ணைக் கேட்கவே மாட்டார்கள்.");
            case LOTTERY:
                return new Say("Nobody gives free prize money. This is a trick to take your money.",
                        "யாரும் இலவசமாகப் பரிசுப் பணம் தர மாட்டார்கள். உங்கள் பணத்தை எடுக்கப் போடும் ஏமாற்று இது.");
            case KYC:
                return new Say("Banks never ask you to update your KYC or save your account through a link in a message.",
                        "வங்கி, மெசேஜில் வரும் லிங்க் மூலம் KYC புதுப்பிக்கச் சொல்லாது.");
            case ELECTRICITY:
                return new Say("This is a well-known cheat. Check your bill at the EB office or in the official app, not on the number in the message.",
                        "இது தெரிந்த ஏமாற்று. மின் கட்டணத்தை EB அலுவலகத்திலோ அதிகாரப்பூர்வ ஆப்பிலோ பாருங்கள், மெசேஜில் இருக்கும் எண்ணை அழைக்காதீர்கள்.");
            case JOB:
                return new Say("Easy money for little work is a cheat. They take your money after small first payments.",
                        "சின்ன வேலைக்கு நிறையப் பணம் என்பது ஏமாற்று. முதலில் கொஞ்சம் கொடுத்து, அப்புறம் உங்கள் பணத்தை எடுத்துவிடுவார்கள்.");
            case PARCEL:
                return new Say("Asking a fee to release a parcel by message is a cheat. Ask the courier company yourself.",
                        "பார்சலுக்குக் கட்டணம் கேட்டு மெசேஜ் வந்தால் அது ஏமாற்று. கூரியர் நிறுவனத்தையே நீங்களே கேளுங்கள்.");
            case AUTHORITY:
                return new Say("Police or officers never arrest anyone over the phone or video call, and never ask money. This is a cheat.",
                        "போலீஸ் அல்லது அதிகாரிகள் போனிலோ வீடியோ காலிலோ கைது செய்ய மாட்டார்கள், பணமும் கேட்க மாட்டார்கள். இது ஏமாற்று.");
            case LOAN:
                return new Say("Loans that come by message, with no papers, are traps.",
                        "மெசேஜில் வரும், ஆவணம் இல்லாத கடன் ஒரு வலை.");
            case COLLECT:
                return new Say("To receive money you never enter your UPI PIN. If a request asks for your PIN, money will go out of your account.",
                        "பணம் வாங்க UPI PIN போடவே வேண்டாம். PIN கேட்டால் உங்கள் பணம்தான் போகும்.");
            case REMOTE:
                return new Say("Never install an app or share your screen because someone told you on the phone. They can empty your account.",
                        "போனில் யாராவது சொன்னார் என்று ஆப் போடவோ திரையைக் காட்டவோ வேண்டாம். உங்கள் கணக்கையே காலி செய்துவிடுவார்கள்.");
            case MISTAKE_REFUND:
                return new Say("If someone says they sent money by mistake, do not send it back yourself. Tell your bank.",
                        "தவறாகப் பணம் அனுப்பினேன் என்று யாராவது சொன்னால், நீங்களே திருப்பி அனுப்ப வேண்டாம். வங்கியிடம் சொல்லுங்கள்.");
            case SHORT_LINK:
            case LINK:
                return new Say("Do not press the link.", "அந்த லிங்கை அழுத்தாதீர்கள்.");
            default:
                return new Say("", "");
        }
    }

    /** What to say for a SCAM or CAUTION verdict (a genuine OTP/transaction message is explained elsewhere). */
    public static Say explain(Verdict v) {
        StringBuilder en = new StringBuilder();
        StringBuilder ta = new StringBuilder();
        boolean scam = v.level == Level.SCAM;
        en.append(scam ? "This is a cheat message. " : "Be careful, this message may be a cheat. ");
        ta.append(scam ? "இது ஏமாற்று மெசேஜ். " : "கவனமாக இருங்கள், இது ஏமாற்று மெசேஜாக இருக்கலாம். ");
        int told = 0;
        for (Reason r : v.reasons) {
            if (r == Reason.URGENT || told >= 2) continue;
            Say s = reasonLine(r);
            if (s.en.isEmpty() || en.indexOf(s.en) >= 0) continue;
            en.append(s.en).append(' ');
            ta.append(s.ta).append(' ');
            told++;
        }
        if (scam) {
            en.append("Do not press any link and do not call the number in it. Never tell anyone your OTP or PIN. Delete the message. "
                    + "If money has already gone, call 1930 right away.");
            ta.append("எந்த லிங்கையும் அழுத்தாதீர்கள், அதில் உள்ள எண்ணையும் அழைக்காதீர்கள். OTP, PIN யாரிடமும் சொல்லாதீர்கள். மெசேஜை அழித்துவிடுங்கள். "
                    + "பணம் போயிருந்தால் உடனே 1930 க்கு அழையுங்கள்.");
        } else {
            en.append("Do not press the link until someone you trust has seen it. Never tell anyone your OTP. "
                    + "If you are unsure, call your bank on the number printed on your card.");
            ta.append("நம்பிக்கையானவர் பார்க்கும் வரை லிங்கை அழுத்தாதீர்கள். OTP யாரிடமும் சொல்லாதீர்கள். சந்தேகமாக இருந்தால் உங்கள் கார்டில் உள்ள எண்ணில் வங்கியை அழையுங்கள்.");
        }
        return new Say(en.toString().trim(), ta.toString().trim());
    }

    public static Say explainLink(LinkVerdict lv) {
        String h = lv.host;
        switch (lv.reason) {
            case "official":
                return new Say("This link goes to " + h + ", which is a real official site. Still, never type your OTP or PIN on a page you opened from a message.",
                        "இந்த லிங்க் " + h + " என்ற உண்மையான அதிகாரப்பூர்வ தளத்துக்குப் போகிறது. ஆனாலும் மெசேஜிலிருந்து திறந்த பக்கத்தில் OTP, PIN போடாதீர்கள்.");
            case "brand":
                return new Say("This link pretends to be a bank or an app, but it is " + h + ", not the real one. It is a cheat. Do not open it.",
                        "இந்த லிங்க் வங்கி அல்லது ஆப் போல நடிக்கிறது, ஆனால் இது " + h + ", உண்மையானது இல்லை. இது ஏமாற்று. திறக்காதீர்கள்.");
            case "short":
                return new Say("This is a short link, so I cannot see where it goes. Do not open it. Ask the sender to tell you in words.",
                        "இது சுருக்கமான லிங்க், எங்கே போகும் என்று பார்க்க முடியாது. திறக்காதீர்கள். சொன்னவரிடம் வார்த்தையில் சொல்லச் சொல்லுங்கள்.");
            case "ip":
            case "tld":
            case "odd":
                return new Say("This link looks strange. Cheats use links like this. Do not open it.",
                        "இந்த லிங்க் விசித்திரமாக இருக்கிறது. ஏமாற்றுக்காரர்கள் இப்படிப்பட்ட லிங்க் பயன்படுத்துவார்கள். திறக்காதீர்கள்.");
            default:
                return new Say("I do not know this website, " + h + ". I cannot vouch for it. Do not give your OTP, PIN or bank details there. Ask someone you trust first.",
                        "இந்த இணையதளம் " + h + " எனக்குத் தெரியாது. பாதுகாப்பானது என்று சொல்ல முடியாது. அங்கே OTP, PIN, வங்கி விவரம் கொடுக்காதீர்கள். முதலில் நம்பிக்கையானவரிடம் கேளுங்கள்.");
        }
    }

    public static final Say NOT_SURE_CALL = new Say(
            "If someone on the phone asks for your OTP, PIN, card number or money, put the phone down. It is a cheat. Real banks never ask. If you lost money, call 1930.",
            "போனில் யாராவது OTP, PIN, கார்டு எண் அல்லது பணம் கேட்டால் போனை வைத்துவிடுங்கள். அது ஏமாற்று. உண்மையான வங்கி கேட்காது. பணம் போயிருந்தால் 1930 க்கு அழையுங்கள்.");

    // ------------------------------------------------------------------ said aloud (before any pending question)

    /** What kind of cheat a person describes or asks about in their own words. */
    public enum Spoken { OTP_ASK, DIGITAL_ARREST, KYC, LOTTERY, COURIER }

    /**
     * Something was received or someone reached out. Not bare "they", "came" or "says": "they gave him a certificate" and
     * "my parcel came" are everyday news, not a report of a cheat.
     */
    private static final Pattern SP_REPORT = p("\\b(?:message|sms|msg|call|called|calling|email|mail|whatsapp|told me|telling me|someone|somebody|caller|received|got an?|came to me|asking|asked me|asked for)\\b");
    /** A money, credential or link demand: what turns "courier" or "prize" talk into a cheat. */
    private static final Pattern SP_DEMAND = p("\\b(?:fee|fees|charges?|pay|paid|payment|transfer|deposit|tax|gst|processing|customs (?:duty|fee|charge)|link|click|otp|pin|cvv|bank details|account details|upi|money|amount|release (?:it|the parcel|my parcel)|drugs|illegal)\\b");
    /** A command to send, call or note something: "send a message to Ravi that the parcel is at the new address" is not a report. */
    private static final Pattern SP_COMMAND = p("^(?:please |jarvis,? |hey jarvis,? )?(?:send|message|text|sms|whatsapp|tell|call|ring|dial|remind|note|write|email|mail|forward|share|set|add|book|order|track|save|remember|post|reply)\\b");
    /** Tanglish reports as transcribed, after {@link com.example.voiceassistant.features.friend.Crisis#latin}. */
    private static final Pattern SP_LATIN_REPORT = Pattern.compile("\\b(?:sonanga|solranga|soluranga|soldranga|kekuranga|ketanga|ketaanga|kekiranga|vantuchu|vanduchu|vanduchi|vantuchi|vanta|vantaru|panranga|anupi\\w*)\\b");
    private static final Pattern SP_OTP = p("\\b(?:should|can|shall|may|must|do) i (?:give|share|tell|say|send|read out|provide)\\b[^.]{0,12}\\b(?:otp|pin|cvv|password|card number|aadhaar|upi pin)\\b"
            + "|\\bis it (?:ok|okay|safe|fine|alright) (?:for me )?to (?:give|share|tell|say|send)\\b[^.]{0,15}\\b(?:otp|pin|cvv|card number|password)\\b"
            + "|\\b(?:someone|somebody|caller|a caller|a man|a woman|bank|executive|agent|officer|stranger|customer care|unknown (?:number|person|caller))\\b[^.]{0,30}\\b(?:asking|asked|asks|wants|wanted|demanding|demanded|telling me to (?:share|give|tell|say))\\b[^.]{0,25}\\b(?:otp|pin|cvv|card number|password|aadhaar|upi pin)\\b"
            // "she wants the wifi password", "he asked me to change my netflix password": family talk. A bare he/she/they counts
            // only for what nobody at home needs (OTP, CVV, card number, UPI or ATM PIN).
            + "|\\b(?:they|he|she|person)\\b[^.]{0,30}\\b(?:asking|asked|asks|wants|wanted|demanding|demanded|telling me to (?:share|give|tell|say))\\b[^.]{0,25}\\b(?:otp|cvv|card number|upi pin|atm pin)\\b");
    private static final Pattern SP_ARREST = p("\\bdigital arrest\\b|\\b(?:cbi|ed|police|customs|narcotics|cyber ?crime|trai|rbi|court|enforcement)\\b[^.]{0,40}\\b(?:video call|whatsapp call|skype)\\b[^.]{0,60}\\b(?:arrest\\w*|case|warrant|money|transfer|verify|verification)\\b"
            + "|\\b(?:said|saying|says|told|telling)\\b[^.]{0,30}\\b(?:my aadhaar|my aadhar|my sim|my number|my parcel|a parcel)\\b[^.]{0,40}\\b(?:drugs|crime|illegal|misused|money laundering|blocked)\\b"
            + "|\\bparcel (?:with|has|contains|full of) drugs\\b|\\b(?:stay|keep me|asked me to stay) on (?:the )?(?:video )?call\\b[^.]{0,40}\\b(?:arrest|police|cbi|officer)\\b");
    private static final Pattern SP_KYC = p("\\bkyc\\b[^.]{0,50}\\b(?:link|expire|expired|update|blocked|block|suspend|suspended|pending|verify|sms|message|call)\\b"
            + "|\\b(?:bank|account)\\b[^.]{0,30}\\b(?:blocked|suspended|frozen|freeze)\\b[^.]{0,40}\\b(?:kyc|pan|aadhaar|link|click)\\b");
    private static final Pattern SP_LOTTERY = p("\\b(?:won|win|winner)\\b[^.]{0,25}\\b(?:lottery|lucky draw|prize|crore|lakh|kbc|jackpot)\\b|\\blottery\\b[^.]{0,40}\\b(?:fee|pay|tax|processing|claim|call|message)\\b"
            + "|\\b(?:pay|send)\\b[^.]{0,20}\\bto (?:claim|get|receive) (?:my |the )?(?:prize|lottery|gift|reward)\\b");
    private static final Pattern SP_COURIER = p("\\b(?:courier|parcel|package|fedex|dhl|dtdc|blue ?dart|india post)\\b[^.]{0,50}\\b(?:fee|charges|customs|held|stuck|address|drugs|illegal|redeliver|pay|link)\\b|\\b(?:customs|courier) (?:officer|agent)\\b");
    private static final Pattern SP_TA = Pattern.compile(
            "டிஜிட்டல்\\s?(?:அரெஸ்ட்|அரெஸ்டு|அரஸ்ட்|கைது)|(?:ஓடிபி|ஓ டி பி|பின்|சிவிவி)\\s?(?:நம்பர்\\s?)?(?:கேட்கிறார்கள்|கேக்கிறாங்க|கேக்குறாங்க|கேட்கிறாங்க|கேட்டாங்க|கேட்டார்கள்|கேட்கிறார்|கேட்டார்|கேட்கிறான்)|"
                    + "(?:ஓடிபி|ஓ டி பி|பின்)\\s?(?:நம்பர்\\s?)?(?:சொல்லலாமா|கொடுக்கலாமா|சொல்லட்டுமா|கொடுக்கட்டுமா|ஷேர்\\s?பண்ணலாமா)");
    private static final Pattern SP_TA_KYC = Pattern.compile("(?:கேஒய்சி|கே\\s?ஒய்\\s?சி|kyc)\\s?.{0,30}(?:அப்டேட்|புதுப்பி|லிங்க்|பிளாக்|காலாவதி)");
    private static final Pattern SP_TA_LOTTERY = Pattern.compile("(?:லாட்டரி|பரிசு).{0,25}(?:விழுந்|கிடைச்ச|கிடைத்த|வென்ற|ஜெயிச்ச).{0,40}(?:கட்டணம்|பணம்|கட்ட)");
    private static final Pattern SP_TA_COURIER = Pattern.compile("(?:கூரியர்|பார்சல்).{0,40}(?:போதைப்?\\s?பொருள்|கட்டணம்|சுங்க|போலீஸ்)");
    private static final Pattern SP_LATIN_OTP = Pattern.compile("\\b(?:otp|pin|cvv|password|card number)\\b ?(?:solalama|kodukalama|solatuma|kodukatuma|share ?panalama|solanuma|kodukanuma)\\b"
            + "|\\b(?:otp|pin|cvv|password|card number)\\b.{0,15}\\bke(?:t|k)\\w*");
    private static final Pattern SP_LATIN_ARREST = Pattern.compile("\\bdigital arest\\b|\\b(?:cbi|police|customs)\\b.{0,40}\\bvideo call\\b.{0,50}\\b(?:arest|case|panam|money)\\b");
    private static final Pattern SP_LATIN_KYC = Pattern.compile("\\bkyc\\b.{0,40}\\b(?:update|link|block|expire|pending|verify)\\w*");
    private static final Pattern SP_LATIN_LOTTERY = Pattern.compile("\\blotery\\b.{0,40}\\b(?:vanduchu|vantuchu|vanduchi|viluntuchu|viluntuchi|fee|panam|kat)\\w*");
    private static final Pattern SP_LATIN_COURIER = Pattern.compile("\\b(?:parcel|courier)\\b.{0,25}\\b(?:drugs|customs|fee|panam|link)\\b");

    /** A scam or a "should I give my OTP" in the words of someone who is being asked or targeted, or null. Pure. */
    public static Spoken spokenKind(String english, String original) {
        String e = english == null ? "" : english.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        String o = original == null ? "" : original.toLowerCase(Locale.ROOT);
        for (String t : new String[]{e, o}) {
            if (t.isEmpty()) continue;
            if (SP_ARREST.matcher(t).find() || SP_TA.matcher(t).find() && t.contains("அரெ")) return Spoken.DIGITAL_ARREST;
            if (SP_OTP.matcher(t).find() || SP_TA.matcher(t).find()) return Spoken.OTP_ASK;
            if (SP_TA_KYC.matcher(t).find()) return Spoken.KYC;
            if (SP_TA_LOTTERY.matcher(t).find()) return Spoken.LOTTERY;
            if (SP_TA_COURIER.matcher(t).find()) return Spoken.COURIER;
            // KYC, prize and courier talk is a cheat only when it was received (a call, a message, someone) and something is
            // demanded (a fee, a link, an OTP); a command to send or call ("message Ravi the parcel is at the new address") is not.
            boolean command = SP_COMMAND.matcher(t).find();
            boolean report = !command && SP_REPORT.matcher(t).find();
            boolean demand = SP_DEMAND.matcher(t).find();
            if (report && SP_KYC.matcher(t).find()) return Spoken.KYC;
            if (report && demand && SP_LOTTERY.matcher(t).find()) return Spoken.LOTTERY;
            if (report && demand && SP_COURIER.matcher(t).find()) return Spoken.COURIER;
            String l = com.example.voiceassistant.features.friend.Crisis.latin(t);
            if (SP_LATIN_ARREST.matcher(l).find()) return Spoken.DIGITAL_ARREST;
            if (SP_LATIN_OTP.matcher(l).find()) return Spoken.OTP_ASK;
            // The English text also passes through here: the same received-and-demanded gate, with the Tanglish report words.
            boolean latinReport = !command && (report || SP_LATIN_REPORT.matcher(l).find());
            if (latinReport && SP_LATIN_KYC.matcher(l).find()) return Spoken.KYC;
            if (latinReport && SP_LATIN_LOTTERY.matcher(l).find()) return Spoken.LOTTERY;
            if (latinReport && SP_LATIN_COURIER.matcher(l).find()) return Spoken.COURIER;
        }
        return null;
    }

    /** The plain spoken guidance, ending with the offer to open 1930 on the dialer (the router asks; nothing is dialled without a yes). */
    public static Say spokenAdvice(Spoken kind) {
        String hangUp = "Do not pay. Hang up. Call 1 9 3 0, the cyber crime helpline, if money has gone or you are unsure. Shall I open 1 9 3 0 on the dialer?";
        String hangUpTa = "பணம் கொடுக்காதீர்கள். போனை வைத்துவிடுங்கள். பணம் போயிருந்தாலோ சந்தேகமாக இருந்தாலோ சைபர் குற்ற உதவி எண் 1 9 3 0 க்கு அழையுங்கள். 1 9 3 0 ஐ டயலரில் திறக்கட்டுமா?";
        switch (kind) {
            case DIGITAL_ARREST:
                return new Say("This is a scam. There is no such thing as a digital arrest. Police and the CBI never arrest anyone on a phone or video call and never ask for money. " + hangUp,
                        "இது மோசடி. டிஜிட்டல் கைது என்று எதுவும் இல்லை. போலீஸோ சிபிஐயோ போனிலோ வீடியோ காலிலோ யாரையும் கைது செய்யாது, பணமும் கேட்காது. " + hangUpTa);
            case KYC:
                return new Say("Banks never ask you to update your KYC through a link, a message or a call. Do not press the link and never share an OTP. " + hangUp,
                        "வங்கி, லிங்க், மெசேஜ் அல்லது போன் மூலம் KYC புதுப்பிக்கச் சொல்லாது. லிங்கை அழுத்தாதீர்கள், OTP யாரிடமும் சொல்லாதீர்கள். " + hangUpTa);
            case LOTTERY:
                return new Say("Nobody gives a prize for free, and a real prize never needs a fee. This is a scam. " + hangUp,
                        "யாரும் பரிசை இலவசமாகத் தர மாட்டார்கள், உண்மையான பரிசுக்குக் கட்டணம் கேட்க மாட்டார்கள். இது மோசடி. " + hangUpTa);
            case COURIER:
                return new Say("A courier or customs office does not ask for money or a drugs case over a call or a link. This is a scam. " + hangUp,
                        "கூரியர் அல்லது சுங்க அலுவலகம் போனிலோ லிங்கிலோ பணமோ போதைப்பொருள் வழக்கோ பற்றிப் பேசாது. இது மோசடி. " + hangUpTa);
            default:
                return new Say("No. Never tell anyone your OTP, PIN or card number, even if they say they are from the bank or the police. Real banks never ask. Hang up. "
                        + "If money has gone, call 1 9 3 0 right away. Shall I open 1 9 3 0 on the dialer?",
                        "வேண்டாம். வங்கி அல்லது போலீஸ் என்று சொன்னாலும் OTP, PIN, கார்டு எண்ணை யாரிடமும் சொல்லாதீர்கள். உண்மையான வங்கி கேட்கவே கேட்காது. போனை வைத்துவிடுங்கள். "
                                + "பணம் போயிருந்தால் உடனே 1 9 3 0 க்கு அழையுங்கள். 1 9 3 0 ஐ டயலரில் திறக்கட்டுமா?");
        }
    }
}
