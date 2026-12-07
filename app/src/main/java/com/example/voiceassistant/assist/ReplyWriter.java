package com.example.voiceassistant.assist;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Suggested replies a person would actually type back: two or three full, different sentences
 * (usually accept / decline / ask) that answer the message, use the sender's first name now and
 * then, and match the tone (casual for friends and family, polite for work). "Are you coming
 * tonight?" from Ravi -> "Yes, Ravi, I'm coming tonight. See you there!", "Sorry, I can't make it
 * tonight. Let's catch up soon.", "Not sure yet. I'll confirm in a little while."
 *
 * <p>With the on-device AI installed the model writes them (checked and cleaned, about 8 s at most);
 * otherwise, or when its answer is unusable, the rules below do. Tamil messages get Tamil replies.
 */
public final class ReplyWriter {
    private static final String TAG = "ReplyWriter";
    private static final long AI_TIMEOUT_MS = 8_000;
    private static final long SMART_REPLY_TIMEOUT_MS = 3_000;
    private static final ExecutorService WORKER = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "reply-writer");
        t.setDaemon(true);
        return t;
    });

    private ReplyWriter() {}

    /** Replies ready to offer, best first (called on the main thread). */
    public interface Ready {
        void onReplies(List<String> replies);
    }

    /** True when replies come from the on-device AI (worth saying "let me think" first). */
    public static boolean usesAi(Context context) {
        return context != null && LocalAi.isReady(context);
    }

    /**
     * The API features use: two or three full, human replies to {@code message} from {@code sender}
     * (a name, or a group line like "Family: Ravi"). The reply's language follows the message: Tamil
     * messages get Tamil replies, English ones English; {@code tamil} (the user's language) decides
     * only when the message has no words (an emoji or a sticker). {@code ready} runs on the main thread.
     */
    public static void suggest(Context context, String message, String sender, boolean tamil, Ready ready) {
        if (repliesInTamil(message, tamil)) {
            List<String> ta = ReplySuggester.tamil(message);
            MainThread.get().post(() -> ready.onReplies(ta));
            return;
        }
        WORKER.execute(() -> {
            List<String> ai = new ArrayList<>();
            try {
                if (usesAi(context) && message != null && !message.trim().isEmpty()) ai = askAi(context, message, sender);
            } catch (Throwable t) {
                Log.w(TAG, "AI replies failed: " + t);
            }
            List<String> fromAi = ai;
            if (fromAi.size() >= 2) {
                List<String> out = topUp(fromAi, safeWrite(message, sender, new ArrayList<>()));
                MainThread.get().post(() -> ready.onReplies(out));
                return;
            }
            // Exactly one answer reaches the caller: Smart Reply's, or the rules alone if it fails or is slow.
            AtomicBoolean answered = new AtomicBoolean();
            Runnable rulesOnly = () -> {
                if (answered.compareAndSet(false, true)) ready.onReplies(topUp(fromAi, safeWrite(message, sender, new ArrayList<>())));
            };
            MainThread.get().postDelayed(rulesOnly, SMART_REPLY_TIMEOUT_MS);
            try {
                if (message == null || message.trim().isEmpty()) throw new IllegalArgumentException("empty message");
                LanguageTools.suggestReplies(message, quick -> {
                    List<String> out = topUp(fromAi, safeWrite(message, sender, quick));
                    MainThread.get().post(() -> {
                        if (answered.compareAndSet(false, true)) ready.onReplies(out);
                    });
                });
            } catch (Throwable t) {
                Log.w(TAG, "Smart Reply unavailable: " + t);
                MainThread.get().post(rulesOnly);
            }
        });
    }

    /** {@link #write}, but never throws: a crash in the rules must not leave the conversation waiting. */
    private static List<String> safeWrite(String message, String sender, List<String> quick) {
        try {
            return write(message, sender, quick);
        } catch (RuntimeException e) {
            Log.w(TAG, "Reply rules failed", e);
            List<String> out = new ArrayList<>();
            out.add("Got it, thanks for letting me know!");
            out.add("Let me check and get back to you.");
            return out;
        }
    }

    /** Tamil replies for a Tamil message, or for a message without letters when the user speaks Tamil. */
    static boolean repliesInTamil(String message, boolean tamil) {
        if (TextMatcher.isMostlyTamil(message)) return true;
        return tamil && (message == null || !message.matches("(?s).*\\p{L}.*"));
    }

    /** {@code first} then {@code more}, without repeats, three at most. */
    static List<String> topUp(List<String> first, List<String> more) {
        List<String> out = new ArrayList<>();
        for (String s : first) add(out, s);
        for (String s : more) if (out.size() < 3) add(out, s);
        return out.size() > 3 ? new ArrayList<>(out.subList(0, 3)) : out;
    }

    // ------------------------------------------------------------------ on-device AI

    static final String AI_SYSTEM = "You write WhatsApp replies for the owner of this phone. You are the owner, replying in the first person. "
            + "Write exactly three different replies, one per line, and nothing else: no numbering, no quotes, no emojis, no explanations. "
            + "Each reply is one or two short, natural sentences (6 to 20 words) that directly answer the message. "
            + "Line 1 says yes or answers warmly, line 2 politely says no or not now, line 3 asks a short, useful question. "
            + "Never invent times, dates, places, amounts of money or other facts that are not in the message.";

    /** The model's replies, cleaned; empty when it isn't ready, is too slow or wrote nothing usable. */
    private static List<String> askAi(Context context, String message, String sender) {
        String name = firstName(sender);
        String who = (name.isEmpty() ? "someone" : name) + (isFormal(message, sender) ? " (work contact, be polite)" : " (friend or family, be casual and warm)");
        String prompt = "Example\nMessage from Priya (friend): Are you coming to the party tonight?\n"
                + "Yes Priya, I'll be there tonight. Can't wait!\nSorry, I can't make it tonight. Have fun!\nSounds fun! What time does it start?\n\n"
                + "Now reply to this one.\nMessage from " + who + ": " + message.trim() + "\n";
        Future<String> f = WORKER.submit(() -> Jarvis.ai(context, AI_SYSTEM, prompt));
        try {
            return cleanAi(f.get(AI_TIMEOUT_MS, TimeUnit.MILLISECONDS), message, sender);
        } catch (Exception e) {
            Log.w(TAG, "AI replies unavailable: " + e);
            f.cancel(true);
            return new ArrayList<>();
        }
    }

    private static final Pattern AI_LABEL = Pattern.compile("(?i)^\\s*(?:[-*•>]+|\\d+\\s*[.):-]|\\(?[a-c]\\)|(?:reply|option|line)\\s*\\d*\\s*[:.-])\\s*");
    private static final Pattern AI_BANNED = Pattern.compile("(?i)as an ai|language model|assistant|jarvis|message from|example|https?:|www\\.|[<>@#{}\\[\\]|]|\\bi cannot\\b|\\bi'm sorry, but\\b");
    /** Facts the model must not invent: they may only appear when the message has them. */
    private static final Pattern AI_FACTS = Pattern.compile("(?i)\\b(o'?clock|rupees?|rs|inr|dollars?|lakhs?|crores?|thousand|hundred|today|tonight|tomorrow|yesterday|"
            + "monday|tuesday|wednesday|thursday|friday|saturday|sunday|weekend|morning|evening|afternoon|noon|midnight|"
            + "january|february|march|april|june|july|august|september|october|november|december)\\b|[₹$€£%]|\\d+");
    /** The prompt's example replies: a model that copies them hasn't answered the real message. */
    private static final Set<String> EXAMPLE_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "yespriyaillbetheretonightcantwait", "sorryicantmakeittonighthavefun", "soundsfunwhattimedoesitstart"));

    /**
     * Turns the model's raw answer into clean replies: one per line, labels, quotes, markdown and
     * emojis removed, 3–30 words, English only, nothing echoed or repeated, and no times, days,
     * amounts or numbers that the message itself doesn't contain.
     */
    static List<String> cleanAi(String raw, String message, String sender) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        String msg = message == null ? "" : message.toLowerCase(Locale.ROOT);
        String name = firstName(sender);
        Set<String> seen = new LinkedHashSet<>();
        boolean borrow = BORROW.matcher(msg).find() || MONEY.matcher(msg).find();
        for (String line : raw.split("\\r?\\n")) {
            String s = line.replaceAll("[\\x{1F000}-\\x{1FFFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]", "")
                    .replaceAll("[*_`~]+", "").trim();
            s = AI_LABEL.matcher(s).replaceFirst("");
            s = s.replaceAll("^[\"'“”‘’]+|[\"'“”‘’]+$", "").trim();
            s = s.replace('’', '\'').replaceAll("\\s+", " ");
            if (s.isEmpty() || !s.matches("[A-Za-z0-9 ,.!?'()&:;-]+")) continue;
            if (AI_BANNED.matcher(s).find() || s.endsWith(":") || s.matches("(?i)^(here (are|is)|sure, here|replies?)\\b.*")) continue;
            if (s.contains("Priya") && !"Priya".equalsIgnoreCase(name)) continue;
            int words = TextMatcher.wordCount(s);
            if (words < 3 || words > 30 || s.length() > 180) continue;
            if (inventsFacts(s, msg) || PROMISES_AMOUNT.matcher(s).find() || (borrow && AI_AGREES_TO_PAY.matcher(s).find())) continue;
            s = tidy(s);
            String key = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (key.equals(msg.replaceAll("[^a-z0-9]", "")) || EXAMPLE_KEYS.contains(key) || !seen.add(key)) continue;
            out.add(s);
            if (out.size() == 3) break;
        }
        return out;
    }

    /** Agreeing to lend or pay: the user decides that, a suggested reply never does. */
    private static final Pattern AI_AGREES_TO_PAY = Pattern.compile("(?i)^(sure|yes|yeah|of course|okay|ok|no problem|definitely|absolutely|done)\\b"
            + "|\\bI(?:'ll| will| can|'m| am)\\b.*\\b(lend|give|send|transfer|pay|gpay|giving|sending|transferring|paying|lending)\\b");

    private static boolean inventsFacts(String reply, String messageLower) {
        Matcher m = AI_FACTS.matcher(reply);
        while (m.find()) {
            String fact = m.group().toLowerCase(Locale.ROOT);
            // "7" is in "7pm", "₹" stands alone; words must match as whole words.
            String q = Pattern.quote(fact);
            String find = fact.matches("\\d+") ? "(?<!\\d)" + q + "(?!\\d)"
                    : fact.matches("\\p{L}+") ? "(?<![\\p{L}\\p{N}])" + q + "(?![\\p{L}\\p{N}])" : q;
            if (!Pattern.compile(find).matcher(messageLower).find()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ rules (English)

    private static final String DAY = "monday|tuesday|wednesday|thursday|friday|saturday|sunday";
    private static final Pattern WHEN_WORDS = Pattern.compile("(?i)\\b(tonight|today|tomorrow(?: (?:morning|evening|night|afternoon))?|"
            + "this (?:morning|evening|afternoon|weekend|week)|next (?:week|weekend)|on (?:" + DAY + ")|" + DAY + ")\\b");
    private static final Pattern HAS_TIME = Pattern.compile("(?i)\\b(\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?|\\d{1,2} ?o'?clock|noon|morning|evening|afternoon|night)\\b");
    private static final Pattern RELATIVE = Pattern.compile("(?i)\\bmy (mother|mom|mum|amma|father|dad|appa|wife|husband|son|daughter|brother|sister|"
            + "grandma|grandmother|grandpa|grandfather|paati|thatha|friend|uncle|aunt|aunty|kid|baby|boss|colleague|cousin|dog|cat)\\b");

    private static final Pattern CONDOLENCE = Pattern.compile("(?i)\\b(passed away|passed on|died|demise|funeral|rip|rest in peace|lost (?:my|our) (?!job|phone|wallet|keys?|bag|money|purse|match|game|bet|way|ticket|charger|password|card)\\w)"
            + "|\\b(?:he|she|mother|mom|mum|amma|father|dad|appa|grandma|grandmother|grandpa|grandfather|paati|thatha|uncle|aunt|aunty|brother|sister|cousin|friend) (?:has |had |just )?(?:expired|is no more)\\b");
    private static final Pattern SICK = Pattern.compile("(?i)\\b(not feeling well|not well|unwell|sick|fever|cold and cough|headache|hospital|admitted|accident|injured|surgery|(?:am|is|was|feeling|fell|been|very|seriously) ill|hurt (?:my|his|her|badly)|got hurt)\\b");
    private static final Pattern GOOD_NEWS = Pattern.compile("(?i)\\b(i|we) (?:got|have got|just got) (?:the |a |my )?(job|offer|promotion|promoted|selected|admission|visa|engaged|married)\\b"
            + "|\\b(i|we) (?:passed|cleared|won|topped|qualified)\\b|\\bgot (?:promoted|selected|engaged|married|placed)\\b|\\b(?:it's|its) a (?:boy|girl)\\b|\\bwe(?:'re| are) (?:expecting|engaged)\\b");
    private static final Pattern BIRTHDAY = Pattern.compile("(?i)\\bhappy (birthday|bday|b'day|anniversary)\\b|\\bmany (?:more )?happy returns\\b|\\bhbd\\b");
    private static final Pattern FESTIVAL = Pattern.compile("(?i)\\bhappy (diwali|deepavali|pongal|new year|christmas|holi|onam|ramzan|ramadan|eid|bakrid|navratri|dussehra|ganesh chaturthi|tamil new year|independence day|republic day|weekend|friendship day|teachers'? day|mother'?s day|father'?s day|women'?s day|sankranti|vishu)\\b|\\b(merry christmas|eid mubarak)\\b");
    private static final Pattern CONGRATS = Pattern.compile("(?i)\\b(congrats|congratulations|congratz|well done|proud of you|all the best|best of luck|good luck)\\b");
    private static final Pattern THANKS = Pattern.compile("(?i)\\b(thanks|thank you|thank u|thx|tq|ty|much appreciated|grateful)\\b");
    private static final Pattern SORRY = Pattern.compile("(?i)\\b(sorry|apologies|apologize|apologise|my bad|forgive me)\\b");
    private static final Pattern WHERE_ARE_YOU = Pattern.compile("(?i)\\bwhere (?:are|r) (?:you|u)\\b|\\b(?:where|wer) (?:you|u) at\\b|\\benga irukk?(?:a|e|inga)\\b");
    private static final Pattern ETA = Pattern.compile("(?i)\\b(?:when|what time) (?:will|are|r|would) (?:you|u) (?:come|coming|reach|reaching|be here|be there|be back|arrive|get here|leave|leaving|start)\\b"
            + "|\\bhow (?:long|much (?:more )?time)\\b|\\beta\\b|\\bwhen (?:you|u) (?:will|would|are|'ll) (?:come|coming|reach|be back|be home|arrive|return)\\b|\\bstarted\\??$|\\bleft (?:home|office) yet\\b");
    private static final Pattern CALL = Pattern.compile("(?i)\\b(call me|give me a (?:call|ring)|ring me|call back|call when|call once|(?:can|could) (?:you|u) (?:call|talk|speak)|free to talk|can we talk|pick up (?:the|my) (?:phone|call)|missed (?:your|my) call)\\b");
    private static final Pattern MONEY = Pattern.compile("(?i)\\b(pay me|pay (?:it )?back|paid back|send (?:the |me )?money|transfer|owe|rupees|rs\\.?\\s*\\d|inr|gpay|g pay|phonepe|paytm|upi|money|loan|borrow|lend|due amount|balance amount|settle)\\b|₹");
    private static final Pattern SEND = Pattern.compile("(?i)\\b(?:can you |could you |pls |please |kindly )?(?:send|share|forward|mail|email|whatsapp) (?:me |us )?(.{2,60}?)(?:\\s+(?:asap|now|please|pls|when you can|today|tonight|soon))*[.?!]*$");
    private static final Pattern HOW_ARE_YOU = Pattern.compile("(?i)\\bhow (?:are|r) (?:you|u)\\b|\\bhow(?:'s| is) (?:it going|life|everything|things)\\b|\\bhow have you been\\b|\\bhow do you do\\b|\\bwhat'?s new\\b");
    private static final Pattern WHAT_DOING = Pattern.compile("(?i)\\bwhat (?:are|r) (?:you|u) (?:doing|up to)\\b|\\bwyd\\b|\\bwhat'?s up\\b|\\bwassup\\b|\\bsup\\b|\\bwhat'?s going on\\b");
    private static final Pattern INVITE = Pattern.compile("(?i)\\b(let'?s|shall we|wanna|want to (?:come|go|join|meet|have|grab|watch|hang)|would you like to|do you want to (?:come|go|join|meet|have|grab|watch)|"
            + "join (?:us|me)|come over|come for|are you (?:up for|in)\\b|you in\\??$|party|treat|get together|catch up)\\b");
    private static final Pattern GOOD_MORNING = Pattern.compile("(?i)\\b(good ?morning|gm)\\b|^morning\\b");
    private static final Pattern GOOD_NIGHT = Pattern.compile("(?i)\\b(good ?night|gn|sweet dreams)\\b|^nighty?\\b");
    /** A real question ("Good morning, are you coming?") beats the greeting; "Morning! Slept well?" doesn't. */
    private static final Pattern QUESTION_START = Pattern.compile("(?i)^(are|is|can|could|will|would|did|do|does|have|has|when|where|what|why|how|who|which|shall|should)\\b");
    private static final Pattern GOOD_AFTERNOON = Pattern.compile("(?i)\\bgood (afternoon|evening)\\b");
    private static final Pattern HELLO = Pattern.compile("(?i)^(hi+|hey+|hello+|hii+|yo|vanakkam|namaste|hai)\\b[\\s,!.a-z]{0,12}$");
    private static final Pattern REACHED = Pattern.compile("(?i)\\b(reached|landed|got home|got back|back home|home safe|reached safely|arrived)\\b");
    private static final Pattern ON_WAY = Pattern.compile("(?i)\\b(on my way|on the way|omw|leaving now|left now|just left|starting now|started from|heading (?:out|there|home)|will be there in)\\b");
    private static final Pattern LATE = Pattern.compile("(?i)\\b(running late|be late|getting late|will be late|little late|bit late|stuck in traffic|traffic|delayed)\\b");
    private static final Pattern DONE = Pattern.compile("(?i)^(?:(?:i|we) (?:have |'ve )?)?(?:done|sent|paid|transferred|finished|completed|submitted|booked|ordered|shared|uploaded|fixed|delivered)\\b.*|\\b(?:it'?s|its|all) done\\b|\\bi (?:have |'ve )?(?:sent|paid|transferred|finished|completed|submitted|booked|shared|uploaded|fixed)\\b");
    private static final Pattern FORMAL = Pattern.compile("(?i)\\b(meeting|report|deadline|client|invoice|sir|madam|ma'am|kindly|regards|team|project|review|office|manager|presentation|document|"
            + "schedule|appointment|interview|salary|approval|approve|please find|dear|hr|boss|proposal|quotation|attached|attachment|eod|asap|reminder|update on)\\b");
    private static final Pattern CASUAL = Pattern.compile("(?i)\\b(bro|da|di|dei|machan|machi|dude|buddy|lol|haha+|hehe|lmao|yaar|anna|akka|amma|appa|mom|mum|dad|thambi|chellam|kanna|love|babe|bestie|wanna|gonna)\\b|[😂🤣😁😄😜❤️😘]");
    private static final Pattern FORMAL_SENDER = Pattern.compile("(?i)\\b(office|team|work|corp|ltd|pvt|inc|hr|manager|sir|madam|client|official)\\b");

    /** Offers, OTPs and other automated texts: nothing to accept, decline or echo. */
    private static final Pattern PROMO = Pattern.compile("(?i)\\b(otp|one[- ]time password|verification code|\\d+ ?% (?:off|cashback|discount)|flat \\d+|"
            + "offer (?:ends|valid)|limited (?:time )?offer|mega sale|big sale|sale is (?:live|on)|use code|coupon|cashback|unsubscribe|click here|"
            + "shop now|order now|buy now|t&c|tnc|hurry)\\b|https?://|www\\.");
    /** Asking to borrow ("can you lend me 5000?", "give me 500 for petrol"): never promise money. */
    private static final Pattern BORROW = Pattern.compile("(?i)\\b(lend|borrow|loan|spare (?:some )?(?:money|cash)|need (?:some )?(?:money|cash)|"
            + "(?:give|send|lend|transfer|gpay) (?:me|us) (?:some )?(?:money|cash|rs\\.?\\s*\\d|₹|\\d{2,})|need (?:rs\\.?\\s*|₹\\s*)?\\d{3,})|"
            + "(?:give|send) (?:me|us) ₹");
    /** A reply that commits to paying or giving an amount: the rules never offer one. */
    private static final Pattern PROMISES_AMOUNT = Pattern.compile("(?i)\\bI(?:'ll| will|'m| am)\\b.*\\b(give|pay|send|transfer|lend|giving|paying|sending|"
            + "transferring|lending)\\b.*(\\d|₹|rupees|\\brs\\b|money|cash)");
    private static final Pattern REMIND = Pattern.compile("(?i)\\b(don'?t forget|do not forget|remember to|just a reminder|gentle reminder)\\b");
    private static final Pattern WAITING = Pattern.compile("(?i)\\b(?:i'?m|i am|we'?re|we are) (?:waiting|outside|downstairs|at the gate|here at|already here)\\b|\\bwaiting for (?:you|u)\\b");
    private static final Pattern WILL_CALL = Pattern.compile("(?i)\\b(?:i'?ll|i will|will) (?:call|ring|text|message) (?:you|u)\\b");
    private static final Pattern MISSED_ME = Pattern.compile("(?i)\\bwhy (?:didn'?t|did not|dint|didnt) (?:you|u) (?:pick|answer|take|call|attend)\\b");

    /** Texting shorthand read as words, so the rules (and echoed phrases) understand it. */
    private static final String[][] SHORTHAND = {{"u", "you"}, {"r", "are"}, {"ur", "your"}, {"pls", "please"}, {"plz", "please"},
            {"wat", "what"}, {"wen", "when"}, {"tmrw", "tomorrow"}, {"tmr", "tomorrow"}, {"tom", "tomorrow"}, {"2day", "today"},
            {"2nite", "tonight"}, {"tonite", "tonight"}, {"pic", "picture"}, {"pics", "pictures"}, {"msg", "message"}, {"abt", "about"},
            {"coz", "because"}, {"cuz", "because"}, {"bcoz", "because"}, {"im", "I'm"}, {"dont", "don't"}, {"cant", "can't"}, {"didnt", "didn't"},
            {"wont", "won't"}, {"thx", "thanks"}, {"ya", "yes"}, {"yea", "yes"}, {"n", "and"}, {"y", "why"}, {"k", "okay"}, {"ok", "okay"}};

    /**
     * Two or three full replies (English messages), best first. {@code quick} are short suggestions
     * from Smart Reply (may be empty); {@code sender} may be a group line like "Family: Ravi".
     */
    public static List<String> write(String message, String sender, List<String> quick) {
        String name = firstName(sender);
        String n = name.isEmpty() ? "" : ", " + name;
        String m = shorthand(message == null ? "" : message.replaceAll("[\\x{1F000}-\\x{1FFFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]", " ")
                .trim().replaceAll("\\s+", " "));
        boolean formal = isFormal(message, sender);
        String q = questionSentence(m);
        boolean asks = m.contains("?") || q.matches("(?i)^(are|is|can|could|will|would|did|do|does|have|has|when|where|what|why|how|who|which|shall|should)\\b.*");
        List<String> out = new ArrayList<>();
        Matcher x;
        if (PROMO.matcher(m).find()) {
            add(out, "Thanks for letting me know.");
            add(out, "Not interested right now, thank you.");
            add(out, "Please remove me from this list.");
        } else if (CONDOLENCE.matcher(m).find()) {
            String rel = relative(m);
            add(out, rel != null ? "I'm so sorry about " + rel + n + ". My thoughts are with you and your family."
                    : "I'm so sorry for your loss" + n + ". My thoughts are with you and your family.");
            add(out, "Really sad to hear this. Please let me know if you need anything at all.");
            add(out, "Take care of yourself. I'm here if you want to talk.");
        } else if (SICK.matcher(m).find() && !asks) {
            String rel = relative(m);
            add(out, rel != null ? "Oh no" + n + ", I hope " + rel + " gets well soon. Take care."
                    : "Oh no, take care" + n + ". Get some rest and feel better soon.");
            add(out, "Sorry to hear that. Do you need anything? I can help.");
            add(out, rel != null ? "Hope it's nothing serious. How is " + (rel.startsWith("your ") ? "they" : rel) + " doing now?"
                    : "Hope it's nothing serious. Did you see a doctor?");
            fixThey(out);
        } else if (GOOD_NEWS.matcher(m).find()) {
            add(out, "Congratulations" + n + "! That's wonderful news, so happy for you.");
            add(out, formal ? "Very well deserved. Wishing you all the best." : "Wow, well deserved! We have to celebrate soon.");
            add(out, "That's great news! How are you feeling about it?");
        } else if (BIRTHDAY.matcher(m).find()) {
            add(out, "Thank you so much" + n + "! That really made my day.");
            add(out, "Thanks a lot for remembering, it means a lot.");
            add(out, formal ? "Thank you for the kind wishes." : "Thank you! We should catch up soon.");
        } else if ((x = FESTIVAL.matcher(m)).find()) {
            String fest = titleCase(x.group(1) != null ? x.group(1) : x.group(2).replaceFirst("(?i)^(merry|eid) ?", "").replaceFirst("(?i)mubarak", "Eid"));
            String wish = x.group(2) != null ? titleCase(x.group(2)) : "Happy " + fest;
            add(out, "Thank you" + n + "! Wishing you and your family a very " + wish.replaceFirst("^Happy", "happy") + " too.");
            add(out, "Thanks a lot! " + wish + " to you too, have a great time.");
            add(out, "Thank you! Hope you have a wonderful " + fest + ".");
        } else if (CONGRATS.matcher(m).find() && !asks) {
            boolean luck = m.matches("(?i).*\\b(all the best|best of luck|good luck)\\b.*");
            add(out, luck ? "Thank you so much" + n + "! I really needed that." : "Thank you so much" + n + "! Really appreciate it.");
            add(out, luck ? "Thanks a lot, I'll do my best." : "Thanks a lot, it means a lot to me.");
            add(out, formal ? "Thank you for the kind words." : "Thank you! We should celebrate soon.");
        } else if (THANKS.matcher(m).find() && !asks) {
            add(out, "You're welcome" + n + "! Happy to help anytime.");
            add(out, "No problem at all, glad it worked out.");
            add(out, "Anytime! Let me know if you need anything else.");
        } else if (SORRY.matcher(m).find() && !asks) {
            add(out, "No worries at all" + n + ", it happens.");
            add(out, "That's okay, don't worry about it.");
            add(out, "It's fine, thanks for letting me know.");
        } else if (WHERE_ARE_YOU.matcher(m).find()) {
            add(out, "I'm on my way" + n + ". I'll be there soon.");
            add(out, "I'm at home right now. Do you need something?");
            add(out, "A bit busy at the moment, I'll call you in a while.");
        } else if (ETA.matcher(m).find()) {
            add(out, "On my way" + n + ", I'll be there soon.");
            add(out, "Running a little late, sorry! I'll update you once I'm close.");
            add(out, "Just leaving now. I'll message you when I reach.");
        } else if (MISSED_ME.matcher(m).find()) {
            add(out, "Sorry" + n + ", I couldn't take it then. I'll call you back now.");
            add(out, "Sorry, I didn't see it in time. Is everything okay?");
            add(out, "My bad! I was caught up with something. Calling you shortly.");
        } else if (BORROW.matcher(m).find() && !DONE.matcher(m).find()) {
            add(out, "Let me check and get back to you" + n + ".");
            add(out, "Sorry" + n + ", things are a bit tight right now. I can't manage it this time.");
            add(out, "I'll see what I can do. When do you need it by?");
        } else if (MONEY.matcher(m).find() && q.matches("(?i)^(did|have|has) (you|u) .*")) {
            add(out, "Yes" + n + ", I've done it. Please check once.");
            add(out, "Not yet, sorry! I'll do it soon and let you know.");
            add(out, "Let me check and confirm shortly.");
        } else if (CALL.matcher(m).find()) {
            add(out, "Sure" + n + ", I'll call you shortly.");
            add(out, "I'm a bit busy right now, I'll call you back soon.");
            add(out, "Is everything okay? Tell me here if it's urgent.");
        } else if (MONEY.matcher(m).find() && !DONE.matcher(m).find()) {
            add(out, "I haven't forgotten" + n + ", I'll sort it out soon.");
            add(out, "Sorry for the delay! I'll take care of it shortly.");
            add(out, "Can you send me the details once more?");
        } else if (HOW_ARE_YOU.matcher(m).find()) {
            add(out, formal ? "I'm doing well" + n + ", thank you. How are you?" : "I'm doing well" + n + ", thanks! How about you?");
            add(out, "All good here. How have you been?");
            add(out, "A bit busy these days, but doing fine. What's new with you?");
        } else if (WHAT_DOING.matcher(m).find()) {
            add(out, "Nothing much" + n + ", just relaxing. What's up?");
            add(out, "A bit busy right now. Can I call you in a while?");
            add(out, "Just finishing some work. Tell me, what's the plan?");
        } else if (INVITE.matcher(m).find() && !q.matches("(?i)^(what|when|where|who|which|how|can i|could i|may i)\\b.*")
                && !(m.matches("(?i).*\\b(party|treat|get together|catch up)\\b.*") && m.matches("(?i).*\\b(was|were|had|last|yesterday|enjoyed)\\b.*"))) {
            invite(out, m, n, formal);
        } else if ((x = SEND.matcher(q)).find() && !q.matches("(?i)^(did|have|has) .*")) {
            String what = swap(x.group(1)).replaceAll("(?i)^(to me|over)\\s*", "");
            if (what.isEmpty() || what.matches("(?i)(it|that|this|them|those|these)")) what = "it";
            boolean due = what.matches("(?i).*\\b(by|before|today|tonight|tomorrow|now|asap|eod)\\b.*");
            add(out, "Sure" + n + ", I'll send " + what + (due ? "." : " shortly."));
            add(out, "I don't have it with me right now. I'll send it as soon as I can.");
            add(out, what.equals("it") ? "Sure, which one do you need exactly?" : "Sure, do you need it right away?");
        } else if (GOOD_MORNING.matcher(m).find() && (!asks || !QUESTION_START.matcher(q).find())) {
            add(out, "Good morning" + n + "! Have a great day ahead.");
            add(out, "Morning! How are you doing today?");
            add(out, formal ? "Good morning! Hope you have a productive day." : "Good morning! Hope you slept well.");
        } else if (GOOD_NIGHT.matcher(m).find() && (!asks || !QUESTION_START.matcher(q).find())) {
            add(out, "Good night" + n + "! Sleep well.");
            add(out, "Good night, take care. Talk to you tomorrow!");
            add(out, formal ? "Good night, have a restful evening." : "Night! Sweet dreams.");
        } else if ((x = GOOD_AFTERNOON.matcher(m)).find() && !asks) {
            String part = x.group(1).toLowerCase(Locale.ROOT);
            add(out, "Good " + part + n + "! Hope your day is going well.");
            add(out, "Good " + part + "! How are things with you?");
            add(out, "Hello! Tell me, what's up?");
        } else if (HELLO.matcher(m).matches()) {
            add(out, "Hi" + n + "! How are you doing?");
            add(out, formal ? "Hello! Good to hear from you. How can I help?" : "Hey, good to hear from you! What's up?");
            add(out, "Hello! All good? Tell me.");
        } else if (asks) {
            question(out, q, m, n, formal);
        } else if (REMIND.matcher(m).find()) {
            add(out, "Sure" + n + ", I won't forget. Thanks for reminding me!");
            add(out, "Yes, it's on my list. I'll take care of it.");
            add(out, "Thanks! I'll do it as soon as I can.");
        } else if (WAITING.matcher(m).find()) {
            add(out, "Coming" + n + ", be right there!");
            add(out, "Sorry for the wait, almost ready.");
            add(out, "Okay, where exactly are you?");
        } else if (WILL_CALL.matcher(m).find()) {
            add(out, "Sure" + n + ", talk to you then.");
            add(out, "Okay, call me whenever you're free.");
            add(out, "Sure. Is everything okay?");
        } else if (m.matches("(?i)^(lol|lo+l|ha(ha)+|he(he)+|lmao|rofl|haha+)[!. ]*$")) {
            add(out, "Haha, glad you liked it" + n + "!");
            add(out, "Haha, that was a good one!");
            add(out, "I knew you'd find that funny!");
        } else if (m.matches("(?i)^h+m+[.!?]*$")) {
            add(out, "Is something on your mind" + n + "?");
            add(out, "What happened? Tell me.");
            add(out, "Okay, let me know what you think.");
        } else if (m.matches("(?i)^(please |pls |kindly )?(bring|buy|get|pick|book|check|tell|remind|keep|take|come|drop|order|finish|submit|reply|text|message|inform|update|fill|sign|charge|switch|turn|clean|cook|wait)\\b.*")) {
            String act = swap(m.replaceAll("(?i)^(please |pls |kindly )", "").replaceAll("[.!]+$", "").replaceAll("(?i)\\s*,?\\s*(please|pls|da|bro|di)$", ""));
            add(out, TextMatcher.wordCount(act) <= 10 ? "Sure" + n + ", I'll " + act + "." : "Sure" + n + ", I'll take care of it.");
            add(out, "Okay, I'll do it as soon as I can.");
            add(out, "Can it wait a bit? I'm a little busy right now.");
        } else if (REACHED.matcher(m).find()) {
            add(out, "Great, glad you reached safely" + n + "!");
            add(out, "Good to know. Take some rest now.");
            add(out, "Thanks for letting me know. How was the journey?");
        } else if (LATE.matcher(m).find()) {
            add(out, "No problem" + n + ", take your time.");
            add(out, "That's okay, I'll wait. Drive safe!");
            add(out, "Okay, about how long will you be?");
        } else if (ON_WAY.matcher(m).find()) {
            add(out, "Okay" + n + ", drive safe. See you soon!");
            add(out, "Great, I'll be waiting.");
            add(out, "Okay! Let me know once you're close.");
        } else if (DONE.matcher(m).find()) {
            add(out, formal ? "Thank you" + n + ". I'll check and confirm." : "Great, thanks" + n + "! I'll check it.");
            add(out, "Perfect, thanks for the update.");
            add(out, formal ? "Noted, thanks for the quick turnaround." : "Awesome, that was quick!");
        } else {
            statement(out, m, n, formal, quick == null ? new ArrayList<>() : quick);
        }
        List<String> tidied = new ArrayList<>();
        for (String s : out) if (!PROMISES_AMOUNT.matcher(s).find()) add(tidied, tidy(s));
        if (tidied.size() < 2) add(tidied, "Let me check and get back to you" + n + ".");
        if (tidied.size() < 2) add(tidied, "Okay, I'll let you know soon.");
        return tidied.size() > 3 ? new ArrayList<>(tidied.subList(0, 3)) : tidied;
    }

    /** "Let's have dinner tomorrow" -> accept, decline, and a question about what's missing. */
    private static void invite(List<String> out, String m, String n, boolean formal) {
        Matcher w = WHEN_WORDS.matcher(m);
        String when = w.find() ? w.group(1).toLowerCase(Locale.ROOT) : "this time";
        add(out, formal ? "Sounds good" + n + ", I'll be there." : "Sounds great" + n + "! Count me in.");
        add(out, formal ? "Thank you for asking, but I won't be able to make it " + when + "."
                : "I'd love to, but I can't make it " + when + ". Next time for sure!");
        boolean hasTime = HAS_TIME.matcher(m).find();
        boolean hasPlace = m.matches("(?i).*\\b(at|in) (the |my |your |our )?[A-Za-z]+.*") && !m.matches("(?i).*\\bat \\d.*");
        if (!hasTime) add(out, "Sounds good! What time are you thinking?");
        else if (!hasPlace) add(out, "Sounds good! Where are we meeting?");
        else add(out, "Who else is coming?");
    }

    /** Questions: are/can/will/would/did/have/do/is/when/where/what/how. */
    private static void question(List<String> out, String q, String m, String n, boolean formal) {
        String s = q.replaceAll("[?!.]+$", "").trim();
        String low = s.toLowerCase(Locale.ROOT);
        Matcher w = WHEN_WORDS.matcher(m);
        String when = w.find() ? w.group(1).toLowerCase(Locale.ROOT) : "";
        Matcher x;
        if ((x = Pattern.compile("(?i)^(?:are|r) (?:you|u) (.+)$").matcher(s)).matches()) {
            String rest = swap(x.group(1));
            String r = rest.toLowerCase(Locale.ROOT);
            if (r.matches("(free|available)\\b.*")) {
                add(out, "Yes" + n + ", I'm free. What's the plan?");
                add(out, "Not right now, I'm a bit busy. Can we talk later?");
                add(out, "Depends on the time. What do you have in mind?");
            } else if (r.matches("busy\\b.*")) {
                add(out, "Not really" + n + ". Tell me, what's up?");
                add(out, "Yes, a bit busy right now. Can I call you back later?");
                add(out, "A little, but go ahead. Is it urgent?");
            } else if (r.matches("(ok|okay|fine|alright|all right|good|well)\\b.*")) {
                add(out, "Yes" + n + ", I'm fine. Thanks for asking!");
                add(out, "Not really, just a bit tired. I'll tell you later.");
                add(out, "I'm okay. Why, is something wrong?");
            } else if (r.matches("(there|here|around|online|awake|up|home)")) {
                add(out, "Yes" + n + ", I'm here. Tell me, what's up?");
                add(out, "Just saw this, sorry! What happened?");
                add(out, "Yes, but a little busy right now. Is it urgent?");
            } else if (r.matches("(angry|upset|mad|annoyed|sad|hurt|cross)\\b.*")) {
                add(out, "No" + n + ", not at all! Why do you think so?");
                add(out, "A little, but it's okay. Let's talk about it.");
                add(out, "No, I'm fine. Is everything okay with you?");
            } else if (r.matches("(sure|serious|joking|kidding|certain)\\b.*")) {
                add(out, "Yes" + n + ", I'm " + rest + ".");
                add(out, "Pretty much, but let me double-check once.");
                add(out, "Why, do you think otherwise?");
            } else if (r.matches("(coming|joining|going|attending|leaving|there|in)\\b.*")) {
                String verb = r.startsWith("there") ? "I'll be there" : "I'm " + rest;
                add(out, "Yes" + n + ", " + verb + ". See you there!");
                add(out, "Sorry, I can't make it " + (when.isEmpty() ? "this time" : when) + ". Let's catch up soon.");
                add(out, "Not sure yet. I'll confirm in a little while.");
            } else {
                add(out, "Yes" + n + ", I'm " + rest + ".");
                add(out, "No, I'm not " + rest + " right now.");
                add(out, "Why do you ask? Is something up?");
            }
        } else if ((x = Pattern.compile("(?i)^(?:can|could|would) (?:you|u) (?:please |pls |kindly )?(.+?)(?:,? (?:please|pls))?$").matcher(s)).matches()) {
            String rest = swap(x.group(1));
            String r = rest.toLowerCase(Locale.ROOT);
            if (r.matches("(do (me |you )?a favou?r|help( me| you)?)")) {
                add(out, "Of course" + n + ", tell me what you need.");
                add(out, "I'm a bit busy right now. Can it wait a little?");
                add(out, "Sure, what is it?");
                return;
            }
            boolean go = r.matches("(come|pick|drop|meet|join|bring|be there|reach)\\b.*");
            add(out, "Sure" + n + ", I'll " + rest + ".");
            boolean timed = HAS_TIME.matcher(rest).find() || WHEN_WORDS.matcher(rest).find();
            String later = timed ? ". Would another time work?" : " right now. Can it wait a little?";
            add(out, TextMatcher.wordCount(rest) <= 7 ? "Sorry, I can't " + rest + later : "Sorry, I can't do it" + later);
            add(out, go ? (timed ? "Sure, where exactly should I come?" : "Sure, what time should I be there?")
                    : (timed ? "Okay, is it urgent?" : "Sure, by when do you need it?"));
        } else if ((x = Pattern.compile("(?i)^(?:can|could|may|shall) i (.+)$").matcher(s)).matches()) {
            boolean call = x.group(1).toLowerCase(Locale.ROOT).matches("(call|ring|phone|talk|speak)\\b.*");
            add(out, call ? "Sure" + n + ", call me now." : "Sure" + n + ", go ahead.");
            add(out, call ? "I'm in the middle of something, I'll call you back soon." : "Give me a little while, I'm a bit busy right now.");
            add(out, call ? "Sure, give me a few minutes and I'll be free." : "Of course! Tell me more.");
        } else if ((x = Pattern.compile("(?i)^will (?:you|u) (.+)$").matcher(s)).matches()) {
            String rest = swap(x.group(1));
            add(out, "Yes" + n + ", I'll " + rest + ".");
            if (rest.matches("(?i)(come|join|attend|be (there|at|in|coming)|make it|go)\\b.*")) {
                add(out, "I'll really try, but I'm not sure yet. I'll confirm soon.");
                add(out, "Sorry, I don't think I can make it this time.");
            } else {
                add(out, "Probably not, but I'll let you know if that changes.");
                add(out, "Not sure yet. I'll confirm in a little while.");
            }
        } else if ((x = Pattern.compile("(?i)^(did|have|has) (?:you|u) (.+)$").matcher(s)).matches()) {
            boolean did = x.group(1).equalsIgnoreCase("did");
            String rest = swap(x.group(2));
            String verb = rest.split(" ")[0].toLowerCase(Locale.ROOT);
            String base = did ? verb : baseForm(verb);
            String done = did ? pastTense(rest) : rest;
            if (base.matches("reach|arrive|land") && TextMatcher.wordCount(rest) == 1) done += " safely";
            add(out, "Yes" + n + ", I" + (did ? " " : "'ve ") + done + ".");
            String[] words = rest.split(" ");
            String it = words.length == 1 ? "it" : words[1].toLowerCase(Locale.ROOT).matches("him|her|them|it") ? words[1].toLowerCase(Locale.ROOT) : "it";
            if (base.matches("like|love|enjoy")) {
                out.clear();
                add(out, "Yes, I loved it" + n + "! Thank you so much.");
                add(out, "It was really nice, thanks for asking.");
                add(out, "Absolutely! What did you think of it?");
            } else if (base.equals("watch")) {
                add(out, "No, I missed it! How was it?");
                add(out, "Only the highlights. What did you think?");
            } else if (base.matches("eat|have|sleep|drink")) {
                add(out, "Not yet, I'll " + (base.equals("have") ? "have it" : base) + " soon. What about you?");
                add(out, base.equals("sleep") ? "Just going to, it's been a long day." : "Just about to. Did you have yours?");
            } else if (base.matches("reach|arrive|get|come|land")) {
                add(out, "Not yet, I'm on the way. I'll message you once I reach.");
                add(out, "Almost there, just a little more time.");
            } else if (base.matches("see|read|check|hear|watch|open|receive")) {
                add(out, "Not yet, sorry! I'll check " + it + " right away.");
                add(out, "Not yet. Is it urgent? Tell me here.");
            } else if (words.length > 1 && base.matches("[a-z]+") && !base.matches("do|be|get|make|have")) {
                add(out, "Not yet, I'll " + base + " " + it + " soon and let you know.");
                add(out, "I'm on it, just give me a little more time.");
            } else {
                add(out, "Not yet, I'll do it soon and let you know.");
                add(out, "I'm on it, just give me a little more time.");
            }
        } else if ((x = Pattern.compile("(?i)^(?:do|does) (?:you|u) (.+)$").matcher(s)).matches()) {
            String rest = swap(x.group(1));
            String r = rest.toLowerCase(Locale.ROOT);
            if (r.startsWith("know")) {
                add(out, "I'm not sure" + n + ". Let me check and tell you.");
                add(out, "No idea, sorry. Let me find out and get back to you.");
                add(out, "Why, what happened?");
            } else if (r.matches("(love|miss|trust|remember|like) (me|you|us|him|her|it)\\b.*")) {
                add(out, "Of course I " + rest + n + "!");
                add(out, r.startsWith("miss") ? "Every day! Let's meet soon." : "Always! Why do you ask?");
                add(out, "Yes, of course. Is everything okay?");
            } else if (r.matches("(want|need) .*")) {
                add(out, "Yes please" + n + ", that would be great.");
                add(out, "No thanks, I'm good for now.");
                add(out, "Let me think and tell you in a bit.");
            } else if (r.startsWith("have ")) {
                add(out, "Yes" + n + ", I " + rest + ".");
                add(out, "No, I don't " + rest + " right now, sorry.");
                add(out, "Let me check and tell you shortly.");
            } else {
                add(out, "Yes" + n + ", I " + rest + ".");
                add(out, "No, not really.");
                add(out, "Why do you ask?");
            }
        } else if (low.matches("(when|what time)\\b.*")) {
            if (low.matches(".*\\b(free|available)\\b.*")) {
                add(out, "Let me check my schedule and tell you" + n + ".");
                add(out, "Whatever time works for you, I'll try to adjust.");
                add(out, "What time suits you best?");
            } else if (low.matches(".*\\b(we|shall|should|can|could|do you want)\\b.*")) {
                add(out, "Whatever time works for you is fine with me" + n + ".");
                add(out, "Let me check my plans and tell you shortly.");
                add(out, "What time suits you best?");
            } else {
                add(out, "Let me check and tell you the exact time" + n + ".");
                add(out, "I'm not sure yet. I'll confirm and let you know.");
                add(out, "Good question! I'll find out and get back to you.");
            }
        } else if (low.matches("where\\b.*")) {
            if (low.matches(".*\\b(we|should|shall)\\b.*")) {
                add(out, "Anywhere works for me" + n + ", you choose!");
                add(out, "How about the usual place?");
                add(out, "Let me think and tell you shortly.");
            } else {
                add(out, "I'm not sure" + n + ". Let me check and tell you.");
                add(out, "No idea, I'll find out and let you know.");
                add(out, "Did you check where it usually is?");
            }
        } else if (low.matches("(is|are) (it|everything|all|things)\\b.*")) {
            boolean fine = low.matches(".*\\b(ok|okay|fine|alright|good|well)\\b.*");
            add(out, fine ? "Yes" + n + ", everything is fine. Thanks for asking!" : "Yes" + n + ", I think so.");
            add(out, fine ? "Mostly, just a few small things. I'll tell you later." : "I don't think so, but let me check.");
            add(out, "Let me check and tell you shortly.");
        } else if (low.matches("(shall|should) (i|we)\\b.*")) {
            add(out, "Yes" + n + ", let's do that.");
            add(out, "Let's wait a bit and decide.");
            add(out, "What do you think?");
        } else if (low.matches(".*\\b(feeling|better|recovering|recovered|health)\\b.*")) {
            add(out, "Much better now" + n + ", thanks for asking!");
            add(out, "A little better, still recovering.");
            add(out, "Not much change yet, but we're hoping for the best.");
        } else if (low.matches("how (was|did)\\b.*")) {
            add(out, "It was really good" + n + "! I'll tell you all about it.");
            add(out, "It was okay, nothing special.");
            add(out, "Loved it! I'll tell you more when we meet.");
        } else if (low.matches("how(?:'s| is| are)\\b.*")) {
            add(out, "It's going well" + n + ", thanks for asking!");
            add(out, "Pretty good so far. I'll tell you more later.");
            add(out, "Not bad, could be better.");
        } else if (low.matches("what(?:'s| is) (?:your|ur) (address|location|number|email|mail id|email id)\\b.*")) {
            String what = low.replaceFirst("what(?:'s| is) (?:your|ur) ", "").replaceAll("\\s.*", "");
            add(out, "I'll send you my " + what + " shortly" + n + ".");
            add(out, "Sure, I'll share it here in a minute.");
            add(out, "Why, are you planning to come over?");
        } else if (low.matches("what (are|r) (you|u) (having|eating|cooking|making|planning|doing for|wearing)\\b.*")) {
            add(out, "Haven't decided yet" + n + ". Any suggestions?");
            add(out, "Something simple. What about you?");
            add(out, "Not sure yet, I'll tell you in a bit.");
        } else if (low.matches("which\\b.*")) {
            add(out, "Both are good" + n + ", go with the one you like more.");
            add(out, "Send me pictures, I'll help you decide.");
            add(out, "Hmm, let me think and tell you.");
        } else if (low.matches("who\\b.*")) {
            add(out, "I'm not sure yet" + n + ". Let me find out and tell you.");
            add(out, "I'll check and let you know shortly.");
            add(out, "Why do you ask?");
        } else if (low.matches("why\\b.*")) {
            add(out, "Sorry" + n + ", I got caught up with something.");
            add(out, "It's a long story, I'll explain when we talk.");
            add(out, "Can I call you and explain?");
        } else {
            add(out, "Let me check and get back to you" + n + ".");
            add(out, formal ? "Let me look into it and reply properly." : "Hmm, let me think about it and tell you.");
            add(out, "Can I call you and explain?");
        }
    }

    /** Plain statements: Smart Reply's best idea, written out, between friendly acknowledgements. */
    private static void statement(List<String> out, String m, String n, boolean formal, List<String> quick) {
        add(out, formal ? "Noted" + n + ", thank you for letting me know." : "Got it" + n + ", thanks for letting me know!");
        for (String q : quick) {
            if (out.size() >= 2) break;
            String e = expand(q, "");
            if (e != null && TextMatcher.wordCount(e) >= 4 && !e.startsWith("Okay, sounds good") && !e.startsWith("Thank you so much")) add(out, e);
        }
        add(out, formal ? "Okay, that works for me." : "Okay, sounds good to me.");
        add(out, formal ? "Thanks for the update, I'll plan accordingly." : "Alright, I'll keep that in mind.");
    }

    /** "Okay" -> "Okay, sounds good. Thanks for letting me know!"; null for nothing usable. */
    static String expand(String quick, String n) {
        if (quick == null) return null;
        String q = quick.trim().replaceAll("[.!]+$", "").trim();
        if (q.isEmpty()) return null;
        String lower = q.toLowerCase(Locale.ROOT);
        if (q.split("\\s+").length >= 5) return tidy(q);
        switch (lower) {
            case "ok": case "okay": case "k": case "👍": case "sure": case "alright": case "fine": case "cool": case "great":
                return "Okay" + n + ", sounds good. Thanks for letting me know!";
            case "yes": case "yeah": case "yep": case "yes i am": case "yes i will":
                return "Yes" + n + ", definitely.";
            case "no": case "nope": case "not yet":
                return "Not yet" + n + ". I'll let you know.";
            case "thanks": case "thank you": case "thank you so much":
                return "Thank you so much" + n + "! Really appreciate it.";
            case "you're welcome": case "welcome": case "no problem":
                return "You're welcome" + n + ", happy to help anytime!";
            case "lol": case "haha": case "😂": case "😄":
                return "Haha, that's a good one" + n + "!";
            case "good morning": return "Good morning" + n + "! Have a great day ahead.";
            case "good night": return "Good night" + n + ", sleep well!";
            case "on my way": case "coming": return "On my way" + n + ", I'll be there soon.";
            case "call me": return "Call me when you're free" + n + ".";
            case "nice": case "awesome": case "wow": return "That's great" + n + "! Nice to hear.";
            default:
                return lower.matches("[\\p{L}' ,?]+") ? tidy(q + n) : null;
        }
    }

    // ------------------------------------------------------------------ language helpers

    /** "Family: Ravi Kumar" -> "Ravi"; phone numbers, app names and non-Latin names -> "". */
    static String firstName(String sender) {
        if (sender == null) return "";
        String s = sender.contains(": ") ? sender.substring(sender.lastIndexOf(": ") + 2) : sender;
        s = s.replaceAll("\\(.*?\\)", "").replaceAll("^[^\\p{L}]+", "").trim();
        if (s.isEmpty() || s.matches(".*\\d{4,}.*")) return "";
        String first = s.split("[\\s,]+")[0].replaceAll("[^\\p{L}'.-]+$", "");
        String[] all = s.split("\\s+");
        if (first.matches("(?i)(mr|mrs|ms|dr|prof)\\.?") && all.length > 1 && all[1].matches("[A-Za-z][A-Za-z'.-]+")) {
            String title = Character.toUpperCase(first.charAt(0)) + first.substring(1).toLowerCase(Locale.ROOT).replace(".", "") + ".";
            return title + " " + Character.toUpperCase(all[1].charAt(0)) + all[1].substring(1);
        }
        if (first.length() < 2 || !first.matches("[A-Za-z][A-Za-z'.-]*") || first.matches("[A-Z]{2}-.*")) return "";
        if (first.matches("(?i)(whatsapp|messages|gmail|instagram|telegram|unknown|you|me|group|wife|husband|hubby|boss|manager|client|"
                + "customer|accounts?|team|office|admin|support|home|work|hr|bank|service|delivery|notification|reminder|alert|info|official|"
                + "landlord|owner|tenant|courier|driver|maid|cook|watchman|security|plumber|electrician|doctor|clinic|hospital|school|college|"
                + "teacher|sender|contact|new)")) return "";
        return first.equals(first.toLowerCase(Locale.ROOT)) ? Character.toUpperCase(first.charAt(0)) + first.substring(1) : first;
    }

    /** Polite tone for work-like messages and senders; casual markers (bro, haha, amma) win. */
    static boolean isFormal(String message, String sender) {
        String m = message == null ? "" : message;
        if (CASUAL.matcher(m).find() || (sender != null && CASUAL.matcher(sender).find())) return false;
        return FORMAL.matcher(m).find() || (sender != null && FORMAL_SENDER.matcher(sender).find());
    }

    private static String shorthand(String m) {
        String out = m;
        for (String[] s : SHORTHAND) out = out.replaceAll("(?i)(?<![\\p{L}'])" + Pattern.quote(s[0]) + "(?![\\p{L}'])", Matcher.quoteReplacement(s[1]));
        return out;
    }

    /** The sentence that asks something (the last question), without a leading "hey Ravi,". */
    static String questionSentence(String m) {
        String[] parts = m.split("(?<=[.!?])\\s+");
        String pick = parts.length == 0 ? m : parts[parts.length - 1];
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].endsWith("?")) { pick = parts[i]; break; }
        }
        String p = pick.trim();
        for (int i = 0; i < 3; i++) {
            p = p.replaceFirst("(?i)^(hey|hi|hello|so|ok|okay|and|also|btw|by the way|bro|da|dei|machan|dude|listen|oh|well|yes|no)\\b[,!.]?\\s+", "");
        }
        p = p.replaceFirst("(?i),?\\s+(bro|da|di|dei|machan|dude|buddy|yaar)(?=[?.!]*$)", "");
        return p.trim();
    }

    private static final Map<String, String> PAST = new HashMap<>();
    private static final Map<String, String> BASE_OF = new HashMap<>();
    static {
        String[][] irregular = {{"eat", "ate", "eaten"}, {"see", "saw", "seen"}, {"get", "got", "got"}, {"send", "sent", "sent"},
                {"pay", "paid", "paid"}, {"buy", "bought", "bought"}, {"take", "took", "taken"}, {"go", "went", "gone"},
                {"do", "did", "done"}, {"make", "made", "made"}, {"read", "read", "read"}, {"hear", "heard", "heard"},
                {"find", "found", "found"}, {"tell", "told", "told"}, {"sleep", "slept", "slept"}, {"have", "had", "had"},
                {"leave", "left", "left"}, {"come", "came", "come"}, {"give", "gave", "given"}, {"forget", "forgot", "forgotten"},
                {"meet", "met", "met"}, {"speak", "spoke", "spoken"}, {"write", "wrote", "written"}, {"bring", "brought", "brought"},
                {"think", "thought", "thought"}, {"drink", "drank", "drunk"}, {"put", "put", "put"}, {"say", "said", "said"},
                {"keep", "kept", "kept"}, {"sell", "sold", "sold"}, {"win", "won", "won"}, {"lose", "lost", "lost"},
                {"wake", "woke", "woken"}, {"feel", "felt", "felt"}, {"catch", "caught", "caught"}, {"teach", "taught", "taught"},
                {"set", "set", "set"}, {"cut", "cut", "cut"}, {"understand", "understood", "understood"}, {"drive", "drove", "driven"},
                {"ring", "rang", "rung"}, {"begin", "began", "begun"}, {"choose", "chose", "chosen"}, {"fly", "flew", "flown"}};
        for (String[] v : irregular) {
            PAST.put(v[0], v[1]);
            BASE_OF.put(v[2], v[0]);
            BASE_OF.put(v[1], v[0]);
        }
    }

    /** Verbs whose base ends in "e" ("completed" -> "complete", not "complet"). */
    private static final Set<String> E_STEMS = new java.util.HashSet<>(java.util.Arrays.asList("complet", "shar", "arriv", "clos", "sav", "us",
            "decid", "prepar", "receiv", "chang", "schedul", "updat", "creat", "not", "solv", "typ", "mov", "issu", "continu", "declin",
            "reserv", "purchas", "lik", "lov", "invit", "manag", "plac", "replac", "charg", "serv", "rais", "releas", "revis", "tak",
            "bak", "danc", "driv", "fac", "fil", "finaliz", "organiz", "realiz", "recharg", "pleas", "practic", "promis",
            "confus", "excus", "glu", "argu", "valu", "translat", "calculat", "generat", "dictat", "delet", "upgrad", "pric", "examin"));

    /** "finished" -> "finish", "sent" -> "send", "completed" -> "complete", "submitted" -> "submit". */
    static String baseForm(String participle) {
        String v = participle.toLowerCase(Locale.ROOT);
        if (BASE_OF.containsKey(v)) return BASE_OF.get(v);
        if (!v.endsWith("ed") || v.length() < 4) return v;
        if (v.endsWith("eed")) return v.substring(0, v.length() - 1);
        String stem = v.substring(0, v.length() - 2);
        if (stem.endsWith("i")) return stem.substring(0, stem.length() - 1) + "y";
        if (stem.matches(".*([bgmnprt])\\1")) return stem.substring(0, stem.length() - 1);
        return E_STEMS.contains(stem) ? stem + "e" : stem;
    }

    /** "see your message" -> "saw your message"; "reach home" -> "reached home". */
    static String pastTense(String phrase) {
        String[] w = phrase.split(" ", 2);
        String v = w[0].toLowerCase(Locale.ROOT);
        String past = PAST.get(v);
        if (past == null) {
            if (v.endsWith("e")) past = v + "d";
            else if (v.matches(".*[^aeiou]y")) past = v.substring(0, v.length() - 1) + "ied";
            else if (v.matches("(stop|plan|drop|chat|shop|ship|grab|hug|tag|admit|submit|prefer)")) past = v + v.charAt(v.length() - 1) + "ed";
            else past = v + "ed";
        }
        return w.length > 1 ? past + " " + w[1] : past;
    }

    /**
     * Swaps the sender's point of view for an echo: "send me your photos" -> "send you my photos",
     * "tell me what I should do" -> "tell you what you should do".
     */
    static String swap(String s) {
        String[] t = s.trim().replaceAll("[?.!]+$", "").split("\\s+");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < t.length; i++) {
            String w = t[i];
            String lw = w.toLowerCase(Locale.ROOT);
            String prev = i == 0 ? "" : t[i - 1].toLowerCase(Locale.ROOT);
            String r;
            switch (lw) {
                case "my": r = "your"; break;
                case "me": r = "you"; break;
                case "mine": r = "yours"; break;
                case "myself": r = "yourself"; break;
                case "i": r = "you"; break;
                case "i'm": r = "you're"; break;
                case "i'll": r = "you'll"; break;
                case "i've": r = "you've"; break;
                case "am": r = prev.equals("i") ? "are" : w; break;
                case "your": r = "my"; break;
                case "yours": r = "mine"; break;
                case "yourself": r = "myself"; break;
                case "you're": r = "I'm"; break;
                case "you": case "u":
                    r = i == 0 || prev.matches("to|with|for|at|call|tell|send|give|help|meet|see|ask|show|about|from|text|message|pick|drop|join|remind|visit|like|love|miss|need|want|"
                            + "trust|thank|let|bring|take|get|teach|wake|keep|leave|without|by|than|on") ? "me" : "I";
                    break;
                default: r = lw.equals(w.toLowerCase(Locale.ROOT)) && i == 0 && !w.matches("[A-Z][a-z]+.*") ? lw : w;
            }
            if (i == 0 && !r.equals("I") && !r.startsWith("I'") && !w.matches("[A-Z]{2,}.*")) r = r.toLowerCase(Locale.ROOT);
            out.append(i == 0 ? "" : " ").append(r);
        }
        return out.toString().replaceAll("\\bI are\\b", "I am").trim();
    }

    /** "My grandfather passed away" -> "your grandfather"; null when it's about the sender. */
    private static String relative(String m) {
        Matcher r = RELATIVE.matcher(m);
        return r.find() ? "your " + r.group(1).toLowerCase(Locale.ROOT) : null;
    }

    /** "How is your mom doing" reads better than "How is they doing". */
    private static void fixThey(List<String> out) {
        for (int i = 0; i < out.size(); i++) out.set(i, out.get(i).replace("How is they doing", "How are they doing"));
    }

    private static String titleCase(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return b.toString();
    }

    /** One clean sentence: single punctuation, no space before it, capital start, final mark. */
    static String tidy(String s) {
        String t = s.trim().replaceAll("\\s+", " ")
                .replaceAll("\\s+([,.!?;:])", "$1")
                .replaceAll(",\\s*([.!?])", "$1")
                .replaceAll("([!?])[.!?]+", "$1")
                .replaceAll("\\.{2,}", ".")
                .replaceAll(",{2,}", ",")
                .replaceAll("([,.!?])(?=[A-Za-z])", "$1 ")
                .replaceAll("\\bi\\b", "I");
        Matcher day = Pattern.compile("\\b(" + DAY + ")\\b").matcher(t);
        StringBuffer sb = new StringBuffer();
        while (day.find()) day.appendReplacement(sb, Character.toUpperCase(day.group(1).charAt(0)) + day.group(1).substring(1));
        t = day.appendTail(sb).toString();
        if (t.isEmpty()) return t;
        t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
        return t.matches(".*[.!?]$") ? t : t + ".";
    }

    private static void add(List<String> out, String s) {
        if (s == null || s.trim().isEmpty()) return;
        String key = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\u0B80-\\u0BFF]", "");
        for (String o : out) if (o.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\u0B80-\\u0BFF]", "").equals(key)) return;
        out.add(s);
    }
}
