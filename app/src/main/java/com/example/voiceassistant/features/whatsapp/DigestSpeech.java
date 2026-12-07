package com.example.voiceassistant.features.whatsapp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Jarvis says about the chats: "You have 14 unread WhatsApp messages in 6 chats. Ravi sent 3,
 * the latest: are you coming tonight? Amma: call me when you're free. In the Family group, Priya
 * and Appa sent 5 messages, mostly about Sunday's lunch. And 4 look promotional, from Zomato,
 * Myntra and two others; I'll skip those." Message text is made speakable: photos and voice notes
 * in words, links named, emoji dropped, long messages cut.
 */
final class DigestSpeech {
    private DigestSpeech() {}

    static final int MAX_WORDS = 25;
    static final int PROMO_WORDS = 15;
    private static final String[] NUMBER_WORDS = {"no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    private static final Pattern EMOJI = Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE00}-\\x{FE0F}"
            + "\\x{200D}\\x{20E3}\\x{E0020}-\\x{E007F}\\x{2300}-\\x{23FF}\\x{2190}-\\x{21FF}\\x{3030}\\x{303D}\\x{3297}\\x{3299}]");
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+|\\b(?:[a-z0-9-]+\\.)+(?:com|in|co|io|ly|me|be|gl|to|link|app)/\\S*");
    private static final Pattern MEDIA_LEAD = Pattern.compile("^([\\x{1F4F7}\\x{1F3A5}\\x{1F3A4}\\x{1F3B5}\\x{1F4C4}\\x{1F4CD}\\x{1F464}\\x{1F4CA}"
            + "\\x{1F47E}\\x{1F5BC}\\x{1F4F9}\\x{1F39E}\\x{1F4C3}\\x{1F4CE}])\\x{FE0F}?\\s*(.*)$", Pattern.DOTALL);
    private static final Pattern VOICE_LENGTH = Pattern.compile("\\s*\\(\\d{1,2}:\\d{2}\\)\\s*$");

    // ------------------------------------------------------------------ the summary

    /** The whole spoken summary (without the question that follows it). */
    static String summary(Digest d, boolean ta) {
        String app = d.business ? "WhatsApp Business" : "WhatsApp";
        int messages = d.messageCount();
        int chats = d.chatCount();
        StringBuilder sb = new StringBuilder();
        if (d.people.isEmpty() && d.groups.isEmpty()) {
            sb.append(ta ? "உங்களுக்கு " + messages + " படிக்காத " + app + " செய்தி" + (messages == 1 ? "" : "கள்") + " உள்ளன, எல்லாம் விளம்பரம் போல் தெரிகிறது: "
                            + names(promoNames(d.promos), 2, true) + "."
                    : "You have " + count(messages, "unread " + app + " message") + ", and "
                            + (messages == 1 ? "it looks" : "they all look") + " promotional: from " + names(promoNames(d.promos), 2, false) + ".");
            return sb.toString();
        }
        if (chats == 1 && d.people.size() == 1) return single(d.people.get(0), app, ta);
        int business = d.businessAppMessages();
        if (ta) {
            sb.append("உங்களுக்கு ").append(chats).append(" உரையாடல்களில் ").append(messages).append(" படிக்காத ").append(app)
                    .append(" செய்திகள் உள்ளன").append(business > 0 ? ", அவற்றில் " + business + " WhatsApp Business-இல்" : "").append(".");
        } else {
            sb.append("You have ").append(count(messages, "unread " + app + " message")).append(" in ").append(count(chats, "chat"))
                    .append(business > 0 ? ", " + business + " of them on WhatsApp Business" : "").append(".");
        }
        for (int i = 0; i < Math.min(Digest.PEOPLE_IN_SUMMARY, d.people.size()); i++) {
            sb.append(' ').append(personLine(d.people.get(i), ta));
        }
        if (d.people.size() > Digest.PEOPLE_IN_SUMMARY) {
            List<String> rest = new ArrayList<>();
            for (Chat c : d.people.subList(Digest.PEOPLE_IN_SUMMARY, d.people.size())) rest.add(who(c, ta));
            sb.append(' ').append(ta ? names(rest, 3, true) + " ஆகியோரும் செய்தி அனுப்பியுள்ளனர்."
                    : "You also have messages from " + names(rest, 3, false) + ".");
        }
        for (int i = 0; i < Math.min(Digest.GROUPS_IN_SUMMARY, d.groups.size()); i++) {
            Chat g = d.groups.get(i);
            sb.append(' ').append(groupLine(g, d.gist(g), ta));
        }
        if (d.groups.size() > Digest.GROUPS_IN_SUMMARY) {
            List<String> rest = new ArrayList<>();
            for (Chat c : d.groups.subList(Digest.GROUPS_IN_SUMMARY, d.groups.size())) rest.add(speakable(c.name));
            sb.append(' ').append(ta ? names(rest, 3, true) + " குழுக்களிலும் புதிய செய்திகள் உள்ளன."
                    : (rest.size() == 1 ? "There's also the " + rest.get(0) + " group." : "There are also the " + names(rest, 3, false) + " groups."));
        }
        if (!d.promos.isEmpty()) {
            int n = d.promos.size();
            sb.append(' ').append(ta
                    ? "மேலும் " + n + " விளம்பரச் செய்தி" + (n == 1 ? "" : "கள்") + ", " + names(promoNames(d.promos), 2, true)
                            + " அனுப்பியவை; அவற்றைத் தவிர்க்கிறேன்."
                    : "And " + n + (n == 1 ? " looks" : " look") + " promotional, from " + names(promoNames(d.promos), 2, false)
                            + (n == 1 ? "; I'll skip it." : "; I'll skip those."));
        }
        return sb.toString();
    }

    /** "You have 3 unread WhatsApp messages from Ravi; the latest: are you coming tonight?" */
    private static String single(Chat c, String app, boolean ta) {
        Line latest = c.latest();
        String text = latest == null ? "" : say(latest.text, ta);
        if (c.unread == 1) {
            return ta ? who(c, ta) + " ஒரு " + app + " செய்தி அனுப்பியுள்ளார்" + (text.isEmpty() ? "." : ": " + text)
                    : "You have one unread " + app + " message, from " + who(c, ta) + (text.isEmpty() ? "." : ": " + text);
        }
        return ta ? who(c, ta) + " " + c.unread + " " + app + " செய்திகள் அனுப்பியுள்ளார்" + (text.isEmpty() ? "." : "; கடைசியாக: " + text)
                : "You have " + c.unread + " unread " + app + " messages from " + who(c, ta) + (text.isEmpty() ? "." : "; the latest: " + text);
    }

    /** "Ravi sent 3, the latest: are you coming tonight?", "Amma: call me when you're free.", "Priya sent a photo." */
    static String personLine(Chat c, boolean ta) {
        String name = who(c, ta);
        Line latest = c.latest();
        String raw = latest == null ? "" : latest.text;
        String text = say(raw, ta);
        if (c.unread <= 1) {
            if (text.isEmpty()) return ta ? name + " ஒரு செய்தி அனுப்பியுள்ளார்." : capital(name) + " sent you a message.";
            String media = media(raw, ta);
            if (media != null && !ta) return capital(name) + " sent " + stripStop(media) + ".";
            return capital(name) + ": " + text;
        }
        if (text.isEmpty()) return ta ? name + " " + c.unread + " செய்திகள் அனுப்பியுள்ளார்." : capital(name) + " sent " + c.unread + " messages.";
        return ta ? name + " " + c.unread + " செய்திகள் அனுப்பியுள்ளார், கடைசியாக: " + text
                : capital(name) + " sent " + c.unread + ", the latest: " + text;
    }

    /**
     * "In the Family group, Priya and Appa sent 5 messages, mostly about Sunday's lunch." or, without
     * a topic, "...; the latest, from Priya: see you at 1."
     */
    static String groupLine(Chat g, String gist, boolean ta) {
        String in = inGroup(g.name, ta);
        List<String> senders = g.senders();
        Line latest = g.latest();
        String text = latest == null ? "" : say(latest.text, ta);
        if (g.unread <= 1 && latest != null) {
            String from = latest.sender.isEmpty() ? "" : speakable(latest.sender) + ": ";
            return in + ", " + from + (text.isEmpty() ? (ta ? "ஒரு செய்தி." : "a new message.") : text);
        }
        String who = senders.isEmpty() ? "" : names(speakableAll(senders), 2, ta);
        if (ta) {
            String lead = in + ", " + (who.isEmpty() ? "" : who + " ") + g.unread + " செய்திகள் அனுப்பியுள்ளனர்";
            if (gist != null && !gist.isEmpty()) return lead + ", பெரும்பாலும் " + gist + " பற்றி.";
            if (text.isEmpty()) return lead + ".";
            return lead + "; கடைசியாக" + (latest.sender.isEmpty() ? "" : " " + speakable(latest.sender)) + ": " + text;
        }
        String lead = in + ", " + (who.isEmpty() ? g.unread + " new messages" : who + " sent " + g.unread + " messages");
        if (gist != null && !gist.isEmpty()) return lead + ", mostly about " + gist + ".";
        if (text.isEmpty()) return lead + ".";
        String from = latest.sender.isEmpty() ? "" : ", from " + speakable(latest.sender);
        return lead + "; the latest" + from + ": " + text;
    }

    /** "In the Family group", "In the College Group", "In The Boys group". */
    static String inGroup(String name, boolean ta) {
        String n = speakable(name);
        if (ta) return n + " குழுவில்";
        String lower = n.toLowerCase(Locale.ROOT);
        boolean saysGroup = lower.matches(".*\\bgroup$");
        boolean hasThe = lower.startsWith("the ");
        return "In " + (hasThe ? "" : "the ") + n + (saysGroup ? "" : " group");
    }

    // ------------------------------------------------------------------ the walk

    /** "Shall I suggest a reply to Ravi?" (with the chat's line first when the summary skipped it). */
    static String offer(Chat c, boolean described, boolean ta) {
        String line = described ? "" : (c.group ? groupLine(c, null, ta) : personLine(c, ta)) + " ";
        return line + (ta ? to(c, ta) + " பதில் பரிந்துரைக்கட்டுமா?" : "Shall I suggest a reply to " + to(c, ta) + "?");
    }

    /** "One: Yes Ravi, I'll be there. Two: ... Say a number, or say your own reply." */
    static String options(List<String> replies, boolean ta) {
        String[] en = {"One", "Two", "Three"};
        String[] tm = {"ஒன்று", "இரண்டு", "மூன்று"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, replies.size()); i++) {
            sb.append(ta ? tm[i] : en[i]).append(": ").append(ending(replies.get(i).trim())).append(' ');
        }
        return sb.append(ta ? "எண்ணைச் சொல்லுங்கள், அல்லது உங்கள் பதிலைச் சொல்லுங்கள்." : "Say a number, or say your own reply.").toString();
    }

    /** "Your reply to Ravi: See you at 8. Shall I send it?" (the exact text that will be sent). */
    static String readBack(Chat c, String text, boolean ta) {
        return ta ? to(c, ta) + " பதில்: " + ending(text) + " அனுப்பட்டுமா?"
                : "Your reply to " + to(c, ta) + ": " + ending(text) + " Shall I send it?";
    }

    /** The whole chat (its last eight messages), when the user asks "what did he say". */
    static String fullChat(Chat c, boolean ta) {
        StringBuilder sb = new StringBuilder(c.group ? inGroup(c.name, ta) + ": " : (ta ? who(c, ta) + " எழுதியது: " : capital(who(c, ta)) + " wrote: "));
        String previous = null;
        for (Line l : c.last(8)) {
            String text = say(l.text, ta);
            if (text.isEmpty()) continue;
            if (c.group && !l.sender.isEmpty() && !l.sender.equals(previous)) sb.append(speakable(l.sender)).append(": ");
            previous = l.sender;
            sb.append(text).append(' ');
        }
        return sb.toString().trim();
    }

    /** "Zomato: Flat 50% off on your next order. Myntra: End of season sale, up to 70% off." */
    static String promoList(List<Chat> promos, boolean ta) {
        StringBuilder sb = new StringBuilder();
        for (Chat c : promos) {
            Line l = c.latest();
            String line = l == null ? "" : firstSentence(withoutLinks(l.text), PROMO_WORDS, ta);
            sb.append(promoName(c, ta)).append(": ").append(line.isEmpty() ? (ta ? "ஒரு செய்தி." : "a message.") : line).append(' ');
        }
        return sb.toString().trim();
    }

    // ------------------------------------------------------------------ names

    /** The chat as said in a sentence: "Ravi", "a number ending in 3 2 1 0", "the Family group". */
    static String who(Chat c, boolean ta) {
        if (c.group) return ta ? speakable(c.name) + " குழு" : "the " + speakable(c.name) + " group";
        if (ChatBuilder.looksLikeNumber(c.name)) {
            String digits = c.name.replaceAll("[^0-9]", "");
            String last = String.join(" ", digits.substring(digits.length() - 4).split(""));
            return ta ? last + " என முடியும் ஒரு எண்" : "a number ending in " + last;
        }
        return speakable(c.name);
    }

    /** Who a reply goes to: "Ravi", "the Family group". */
    private static String to(Chat c, boolean ta) {
        if (!c.group) return ta ? who(c, ta) + " அவர்களுக்கு" : who(c, ta);
        return ta ? speakable(c.name) + " குழுவுக்கு" : inGroup(c.name, false).substring(3);
    }

    private static String promoName(Chat c, boolean ta) {
        return ChatBuilder.looksLikeNumber(c.name) ? (ta ? "தெரியாத எண்" : "An unknown number") : capital(speakable(c.name));
    }

    private static List<String> promoNames(List<Chat> promos) {
        List<String> out = new ArrayList<>();
        for (Chat c : promos) out.add(ChatBuilder.looksLikeNumber(c.name) ? "an unknown number" : speakable(c.name));
        return out;
    }

    /** "Zomato", "Zomato and Myntra", "Zomato, Myntra and two others". */
    static String names(List<String> names, int max, boolean ta) {
        List<String> shown = new ArrayList<>(names.subList(0, Math.min(names.size(), names.size() > max + 1 ? max : max + 1)));
        int others = names.size() - shown.size();
        if (others > 0) shown.add(ta ? "மேலும் " + others + " பேர்" : others(others));
        if (shown.size() == 1) return shown.get(0);
        String and = ta ? " மற்றும் " : " and ";
        return String.join(", ", shown.subList(0, shown.size() - 1)) + and + shown.get(shown.size() - 1);
    }

    static String others(int n) {
        return (n < NUMBER_WORDS.length ? NUMBER_WORDS[n] : String.valueOf(n)) + (n == 1 ? " other" : " others");
    }

    /** A name without emoji or WhatsApp's "~" ("Amma ❤️" -> "Amma"). */
    static String speakable(String name) {
        String n = EMOJI.matcher(ChatBuilder.clean(name)).replaceAll("").replace("~", "").replaceAll("\\s+", " ").trim();
        return n.isEmpty() ? ChatBuilder.clean(name) : n;
    }

    private static List<String> speakableAll(List<String> names) {
        List<String> out = new ArrayList<>();
        for (String n : names) out.add(speakable(n));
        return out;
    }

    // ------------------------------------------------------------------ message text

    /**
     * A message ready to be spoken: "📷 Photo" -> "a photo.", "🎤 Voice message (0:12)" -> "a voice
     * message.", a link -> "a YouTube link", emoji dropped, long text cut, ending in a stop.
     */
    static String say(String raw, boolean ta) {
        if (raw == null) return "";
        String media = media(raw, ta);
        if (media != null) return media;
        String t = raw.trim();
        String link = null;
        Matcher u = URL.matcher(t);
        if (u.find()) {
            link = linkName(u.group(), ta);
            t = URL.matcher(t).replaceAll(" ");
        }
        String bare = EMOJI.matcher(t).replaceAll(" ").replaceAll("\\s+", " ").trim();
        if (bare.replaceAll("[\\p{P}\\s]", "").isEmpty()) {
            if (link != null) return ending(link);
            return t.isEmpty() ? "" : ending(emojiWords(raw, ta));
        }
        bare = cut(bare, MAX_WORDS);
        if (link != null) bare = bare.replaceAll("[,:;\\s]+$", "") + (ta ? ", ஒரு இணைப்புடன்" : ", with " + link);
        return ending(bare);
    }

    /** Photos, videos, voice notes and the like in words, or null for an ordinary message. */
    static String media(String raw, boolean ta) {
        String t = ChatBuilder.clean(raw);
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.equals("this message was deleted") || lower.equals("message deleted")) return ta ? "ஒரு நீக்கப்பட்ட செய்தி." : "a deleted message.";
        if (lower.startsWith("missed voice call")) return ta ? "ஒரு தவறிய குரல் அழைப்பு." : "a missed voice call.";
        if (lower.startsWith("missed video call")) return ta ? "ஒரு தவறிய வீடியோ அழைப்பு." : "a missed video call.";
        Matcher m = MEDIA_LEAD.matcher(t);
        String kind;
        String rest;
        if (m.matches()) {
            kind = kindOf(m.group(1).codePointAt(0));
            rest = m.group(2).trim();
        } else {
            String plain = lower.replaceAll("[.!]+$", "").trim();
            if (!plain.matches("photo|image|video|gif|sticker|audio|voice message|document|location|live location|contact|contact card"
                    + "|view once photo|view once video")) {
                return null;
            }
            kind = plain.startsWith("view once") ? plain.substring(10) : plain;
            rest = "";
        }
        String caption = rest.replaceAll("(?i)^(?:photo|video|gif|sticker|audio|voice message|document|location|live location"
                + "|contact(?: card)?|poll)\\b[:]?\\s*", "");
        caption = VOICE_LENGTH.matcher(caption).replaceAll("").trim();
        if (kind.equals("a voice message") || kind.equals("a document") || kind.equals("a contact")) caption = "";
        String words = mediaWords(kind, ta);
        if (caption.isEmpty()) return words + ".";
        return words + ": " + ending(cut(EMOJI.matcher(caption).replaceAll("").trim(), MAX_WORDS));
    }

    private static String kindOf(int emoji) {
        switch (emoji) {
            case 0x1F4F7: case 0x1F5BC: return "photo";
            case 0x1F3A5: case 0x1F4F9: case 0x1F39E: return "video";
            case 0x1F3A4: return "a voice message";
            case 0x1F3B5: return "audio";
            case 0x1F4C4: case 0x1F4C3: case 0x1F4CE: return "a document";
            case 0x1F4CD: return "location";
            case 0x1F464: return "a contact";
            case 0x1F4CA: return "poll";
            case 0x1F47E: return "gif";
            default: return "photo";
        }
    }

    private static String mediaWords(String kind, boolean ta) {
        switch (kind) {
            case "photo": case "image": return ta ? "ஒரு படம்" : "a photo";
            case "video": return ta ? "ஒரு வீடியோ" : "a video";
            case "gif": return ta ? "ஒரு GIF" : "a GIF";
            case "sticker": return ta ? "ஒரு ஸ்டிக்கர்" : "a sticker";
            case "audio": return ta ? "ஒரு ஆடியோ" : "an audio file";
            case "voice message": case "a voice message": return ta ? "ஒரு குரல் செய்தி" : "a voice message";
            case "document": case "a document": return ta ? "ஒரு ஆவணம்" : "a document";
            case "location": case "live location": return ta ? "ஒரு இருப்பிடம்" : "a location";
            case "contact": case "contact card": case "a contact": return ta ? "ஒரு தொடர்பு" : "a contact";
            case "poll": return ta ? "ஒரு வாக்கெடுப்பு" : "a poll";
            default: return ta ? "ஒரு கோப்பு" : "a file";
        }
    }

    private static String linkName(String url, boolean ta) {
        String u = url.toLowerCase(Locale.ROOT);
        String site = u.contains("youtu") ? "YouTube" : u.contains("instagram") ? "Instagram" : u.contains("amazon") || u.contains("amzn")
                ? "Amazon" : u.contains("maps.") || u.contains("goo.gl/maps") || u.contains("maps.app") ? "map"
                : u.contains("flipkart") ? "Flipkart" : u.contains("facebook") || u.contains("fb.") ? "Facebook" : null;
        if (ta) return "ஒரு இணைப்பு";
        if (site == null) return "a link";
        return (site.equals("Instagram") || site.equals("Amazon") ? "an " : "a ") + site + " link";
    }

    private static String emojiWords(String raw, boolean ta) {
        String t = raw.trim();
        if (t.contains("👍")) return ta ? "ஒரு தம்ப்ஸ் அப்" : "a thumbs up";
        if (t.contains("❤") || t.contains("♥") || t.contains("😍") || t.contains("🥰")) return ta ? "ஒரு இதயம்" : "a heart";
        if (t.contains("😂") || t.contains("🤣") || t.contains("😆")) return ta ? "ஒரு சிரிப்பு" : "a laughing emoji";
        if (t.contains("🙏")) return ta ? "ஒரு வணக்கம்" : "a folded-hands emoji";
        return ta ? "ஒரு எமோஜி" : "an emoji";
    }

    private static String withoutLinks(String text) {
        return URL.matcher(text == null ? "" : text).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }

    private static String firstSentence(String text, int maxWords, boolean ta) {
        String t = EMOJI.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
        for (String part : t.split("(?<=[.!?])\\s+|\\n+")) {
            String p = part.trim();
            if (p.replaceAll("[\\p{P}\\s]", "").length() >= 3) return ending(cut(p, maxWords));
        }
        return t.isEmpty() ? "" : ending(cut(t, maxWords));
    }

    static String cut(String text, int maxWords) {
        String[] w = text.trim().split("\\s+");
        if (w.length <= maxWords) return text.trim();
        return String.join(" ", java.util.Arrays.copyOfRange(w, 0, maxWords)).replaceAll("[,;:.\\s]+$", "") + "…";
    }

    /** Ends with a stop so the voice pauses: "see you" -> "see you." */
    static String ending(String text) {
        String t = text.trim();
        if (t.isEmpty()) return t;
        return t.matches("(?s).*[.!?…।]$") ? t : t + ".";
    }

    private static String stripStop(String s) {
        return s.replaceAll("[.]$", "");
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "one unread message", "14 unread messages". */
    private static String count(int n, String noun) {
        return (n == 1 ? "one" : String.valueOf(n)) + " " + noun + (n == 1 ? "" : "s");
    }
}
