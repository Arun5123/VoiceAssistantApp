package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Talk to me", "I'm bored": the opener, the replies and the way out of a back-and-forth chat, built
 * from what Jarvis knows (name, what the user asked it to remember, what is coming up), plus the
 * prompt for the on-device model when it is installed. Pure.
 */
final class FriendChat {
    private FriendChat() {}

    /** What Jarvis knows about the user, for the chat. */
    static final class Know {
        String name = "";
        /** Memory facts as written ("my favourite food is dosa"). */
        List<String> facts = java.util.Collections.emptyList();
        /** What is coming up in the next few days, soonest first. */
        List<LifeEvent> upcoming = java.util.Collections.emptyList();
        int hour = 12;
        LocalDate today = JarvisClock.today();
    }

    private static final Pattern LIKES = Pattern.compile("^(?:i|my .+? ) ?(?:like|love|enjoy|play|am learning|am studying|am reading|am watching|am working on|follow|support|listen to|am into)s? (.{3,40})$");
    private static final Pattern FAVOURITE = Pattern.compile("^my fav(?:ou|o)rite ([a-z ]{3,20}) is (.{2,30})$");

    // ------------------------------------------------------------------ the first question

    static Line opener(Know k, boolean bored, Pick pick) {
        String n = k.name.isEmpty() ? "" : k.name + ", ";
        LifeEvent soon = k.upcoming.isEmpty() ? null : k.upcoming.get(0);
        if (soon != null && soon.kind != LifeEvent.Kind.SICK && !soon.date.isEmpty()) {
            String when = When.say(LocalDate.parse(soon.date), k.today, false), whenTa = When.say(LocalDate.parse(soon.date), k.today, true);
            if (pick.index("chat.soon", 2) == 0) {
                return Line.of(n + soon.ta + " " + whenTa + " இருக்கிறது அல்லவா? எப்படி உணர்கிறீர்கள்?",
                        n + soon.en + " is " + when + ", right? How are you feeling about it?");
            }
        }
        String interest = interest(k.facts, pick);
        if (interest != null && pick.index("chat.interest", 2) == 0) {
            return Line.of(n + "நீங்கள் " + interest + " பற்றி சொன்னீர்கள். அது இப்போது எப்படி போகிறது?", n + "you told me about " + interest + ". How's that going these days?");
        }
        if (bored) {
            return pick.of("chat.bored",
                    Line.of(n + "போர் அடிக்கிறதா? சரி, ஏதாவது பேசலாம். இன்று உங்களுக்கு நடந்த சுவாரஸ்யமான விஷயம் என்ன?", "Bored, huh? Let's fix that. What's the most interesting thing that happened to you today?"),
                    Line.of(n + "சரி, விளையாடலாமா? ஒரு கேள்வி: உங்களுக்கு இப்போது எங்காவது போக வாய்ப்பு கிடைத்தால், எங்கே போவீர்கள்?", "Okay, quick one: if you could be anywhere right now, where would it be?"),
                    Line.of(n + "நான் இருக்கிறேனே! சமீபத்தில் பார்த்த நல்ல படம் அல்லது பாடல் என்ன?", "I'm right here! What's the best thing you watched or listened to lately?"));
        }
        if (k.hour >= 5 && k.hour < 11) {
            return pick.of("chat.morning",
                    Line.of(n + "காலை வணக்கம்! இன்று என்ன திட்டம்?", "Morning! " + n + "what's the plan for today?"),
                    Line.of(n + "காலையில் முதலில் என்ன செய்யப் போகிறீர்கள்?", n + "what's the first thing on your list today?"));
        }
        if (k.hour >= 11 && k.hour < 15) {
            return pick.of("chat.noon",
                    Line.of(n + "சாப்பிட்டீர்களா? இன்று என்ன சாப்பாடு?", n + "have you eaten? What's for lunch?"),
                    Line.of(n + "நாள் எப்படி போகிறது இதுவரை?", n + "how's the day going so far?"));
        }
        if (k.hour >= 15 && k.hour < 21) {
            return pick.of("chat.evening",
                    Line.of(n + "இன்று நாள் எப்படி இருந்தது?", n + "how's your day been?"),
                    Line.of(n + "இன்று ஏதாவது நல்லது நடந்ததா?", n + "anything good happen today?"));
        }
        return pick.of("chat.night",
                Line.of(n + "இன்னும் தூங்கவில்லையா? மனதில் என்ன ஓடுகிறது?", n + "still up? What's on your mind?"),
                Line.of(n + "இரவு நேரம் அமைதியாக இருக்கிறது. உங்கள் மனதில் என்ன?", n + "quiet night. What's going around in your head?"));
    }

    /** An interest the user told Jarvis ("cricket", "learning guitar"), or null. */
    static String interest(List<String> facts, Pick pick) {
        java.util.List<String> found = new java.util.ArrayList<>();
        for (String f : facts) {
            String t = Feelings.norm(f).replaceAll("^remember that ", "");
            Matcher m = LIKES.matcher(t);
            if (m.matches()) found.add(m.group(1).replaceAll("^(?:to |the )", "").trim());
            m = FAVOURITE.matcher(t);
            if (m.matches()) found.add(m.group(2));
        }
        if (found.isEmpty()) return null;
        return found.get(pick.index("chat.interest.pick", found.size()));
    }

    // ------------------------------------------------------------------ back and forth

    /** True when the words are a new command, not an answer: the chat steps aside. (The registry is asked too, see FriendFeature.leavesChat.) */
    static boolean looksLikeCommand(String said) {
        String s = said == null ? "" : said.toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "").trim();
        if (endsChat(s)) return false;
        return s.matches("^(?:call|open|play|set|remind|send|text|message|navigate|turn|switch|add|search|google|what time|what's the time|whats the time|what is the time|"
                + "weather|read|take|show|stop|cancel|volume|brightness|alarm|timer|wake me|go to|launch|find|create|delete|start|"
                + "what's the date|whats the date|what is the date|what date|what day|today's date|date today|battery|how much battery|what's my battery|whats my battery|"
                + "what is my battery|calculate|convert|translate|who are you|who made you|who created you|where am i|how is the weather|how's the weather|"
                + "tell me the time|tell me the date|any new|any missed|check my|check the|how many|how much|what are my|what is my|what's my|whats my|"
                + "be |speak |talk normally|talk formally|talk casually|call me|forget|what's going on in my|whats going on in my)\\b.*");
    }

    /** The user wants out: "that's enough", "bye", "thanks, that's all". Whole sentences only, so "stop the music" is not one. */
    static boolean endsChat(String said) {
        String s = said == null ? "" : said.toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "").replace("\u2019", "'").replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^(?:okay|ok|alright|all right|fine|right|so|well|hey|jarvis|please|ok ok)\\s+(?=\\S)", "");
        s = s.replaceAll("\\s+(?:jarvis|please|da|buddy|for now|now|then|thanks|thank you)$", "");
        if (s.matches("^(?:that's enough|thats enough|that is enough|enough|enough now|enough for now|that's all|thats all|that is all|that's it|thats it|that is it|"
                + "bye|bye bye|goodbye|good bye|see you|see you later|see ya|later|talk later|talk to you later|catch you later|"
                + "i have to go|i need to go|i gotta go|gotta go|i've got to go|let's stop|lets stop|let's stop here|stop|stop it|stop talking|stop chatting|stop the chat|"
                + "no more|not now|leave it|never mind|nevermind|forget it|i'm done|im done|i am done|done|we're done|i'm good|im good|i'm fine thanks|"
                + "thanks|thank you|thanks a lot|thank you so much|thanks buddy|good night|goodnight|gn|that will do|that'll do|that would be all|that's all for now|"
                + "thanks that's it|thanks that's all|thanks that's enough|thank you that's all|thank you that's it|thank you that's enough|thanks bye|thank you bye|"
                + "i don't want to talk|i don't want to talk anymore|i don't want to chat|i want to stop|can we stop|can we stop now|let's end this|end chat|end the chat|end conversation|exit)$")) return true;
        return s.matches("^(?:no|nope|nah|no thanks)$");
    }

    static Line goodbye(String said, String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        String s = said == null ? "" : said.toLowerCase(Locale.ROOT);
        if (s.contains("night")) return Line.of("இனிய இரவு" + n + "! நன்றாக தூங்குங்கள்.", "Good night" + n + "! Sleep well.");
        return pick.of("chat.bye",
                Line.of("சரி" + n + ", பேசியது நன்றாக இருந்தது. எப்போது வேண்டுமானாலும் கூப்பிடுங்கள்.", "Alright" + n + ", I enjoyed that. Call me whenever you feel like talking."),
                Line.of("சரி, பிறகு பேசலாம்!", "Okay, talk later!"),
                Line.of("நல்லது. நான் இங்கேதான் இருக்கிறேன்.", "Sure thing. I'm around."));
    }

    /**
     * The reply to what the user said in the chat, without the model: understands a feeling, a win,
     * or just the mood, and asks one question to keep going. {@code turn} counts from 1.
     */
    static Line respond(String said, String name, int turn, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        Feelings.Feeling f = Feelings.find(said);
        if (f != null) {
            Line l = Comfort.support(f, name, 12, pick).line;
            return l;
        }
        Cheers.Win w = Cheers.win(said);
        if (w != null) return Cheers.cheer(w, name, pick);
        int score = Feelings.polarity(said);
        String s = said == null ? "" : said.trim();
        if (s.split("\\s+").length <= 2 && !s.isEmpty() && score == 0) {
            return pick.of("chat.short",
                    Line.of("ஹ்ம்ம்... இன்னும் கொஞ்சம் சொல்லுங்கள்?", "Hmm, tell me a bit more?"),
                    Line.of("அப்படியா? ஏன்?", "Really? How come?"),
                    Line.of("சுவாரஸ்யம். அப்புறம்?", "Interesting. And then?"));
        }
        if (score > 0) {
            return pick.of("chat.pos",
                    Line.of("ஆஹா, நன்றாக இருக்கிறது! அதில் உங்களுக்கு மிகவும் பிடித்தது எது?", "Oh nice! What was the best part?"),
                    Line.of("கேட்க நன்றாக இருக்கிறது" + n + ". அப்புறம் என்ன நடந்தது?", "That sounds good" + n + ". What happened next?"),
                    Line.of("சூப்பர்! இதைப் பற்றி இன்னும் சொல்லுங்கள்.", "Love that. Tell me more."));
        }
        if (score < 0) {
            return pick.of("chat.neg",
                    Line.of("அடடா. அப்புறம் என்ன ஆனது?", "Ugh, that's annoying. What happened then?"),
                    Line.of("கஷ்டம்தான்" + n + ". இப்போது எப்படி சமாளிக்கிறீர்கள்?", "That's tough" + n + ". How are you handling it?"),
                    Line.of("புரிகிறது. அதைப் பற்றி இன்னும் சொல்லுங்கள், கேட்கிறேன்.", "I hear you. Tell me more, I'm listening."));
        }
        return pick.of(turn >= 3 ? "chat.late" : "chat.neutral",
                Line.of("சுவாரஸ்யமாக இருக்கிறது. நீங்கள் என்ன நினைக்கிறீர்கள்?", "That's interesting. What do you make of it?"),
                Line.of("ஓ, அப்படியா! அதற்கு பிறகு?", "Oh, I see! And after that?"),
                Line.of("சரி, புரிகிறது" + n + ". அது உங்களுக்கு எப்படி இருக்கிறது?", "Got it" + n + ". How do you feel about that?"));
    }

    /** After a few turns Jarvis offers something else rather than interrogating. */
    static Line wrapUp(String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        return pick.of("chat.wrap",
                Line.of("பேசியது நன்றாக இருந்தது" + n + ". ஒரு ஜோக் சொல்லட்டுமா, அல்லது போதுமா?", "I like talking with you" + n + ". Want a joke to finish, or are we good?"),
                Line.of("நல்ல உரையாடல்! ஒரு சின்ன கேள்வி விளையாட்டு வேண்டுமா?", "Good chat! Want a quick quiz, or shall we leave it here?"));
    }

    // ------------------------------------------------------------------ the on-device model

    /** The system prompt for the model, which makes it a friend rather than an assistant. */
    static String aiSystem(Know k, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Jarvis, ").append(k.name.isEmpty() ? "the user's" : k.name + "'s").append(" close friend, talking aloud on a phone. ")
                .append("Reply in one or two short spoken sentences. Be warm, specific to what they said, a little playful. ")
                .append("Never give lists, never lecture, never offer therapy, never say 'sir'. Never invent facts, numbers, plans, places or things about their life: only use what is written below or what they just said. End with one short question to keep talking, unless they are wrapping up. ")
                .append(tamil ? "Reply in simple spoken Tamil. " : "Reply in simple English. ");
        if (!k.upcoming.isEmpty()) {
            sb.append("Coming up for them: ");
            for (int i = 0; i < Math.min(2, k.upcoming.size()); i++) sb.append(k.upcoming.get(i).en).append(i == 0 ? "; " : ".");
            sb.append(' ');
        }
        for (int i = 0; i < Math.min(3, k.facts.size()); i++) sb.append("Known: ").append(k.facts.get(i)).append(". ");
        return sb.toString().trim();
    }

    /**
     * Same, and null too when the model made up facts: a number the user never said, or a claim about their things and plans
     * (the model has been seen to invent "your locker number is 4521").
     */
    static String cleanAi(String text, String said) {
        String t = cleanAi(text);
        if (t == null) return null;
        String heard = said == null ? "" : said.toLowerCase(Locale.ROOT);
        Matcher m = Pattern.compile("\\d+").matcher(t);
        while (m.find()) if (!heard.contains(m.group())) return null;
        if (t.toLowerCase(Locale.ROOT).matches(".*\\b(?:your (?:locker|account|password|pin|otp|card|balance|appointment|meeting|flight|order|booking|number|schedule)|you (?:have|had) an? (?:appointment|meeting|flight|booking))\\b.*")) return null;
        return t;
    }

    /** The model's text made safe to speak: one to three sentences, no "sir", no markdown; null when unusable. */
    static String cleanAi(String text) {
        if (text == null) return null;
        String t = text.replaceAll("[*_#`>]+", "").replaceAll("\\s+", " ").trim();
        t = t.replaceAll("(?i),? sir\\b", "").replaceAll("(?i)\\bsir,? ", "");
        if (t.length() < 4) return null;
        if (t.length() > 260) {
            int cut = Math.max(t.lastIndexOf(". ", 240), Math.max(t.lastIndexOf("? ", 240), t.lastIndexOf("! ", 240)));
            t = cut > 40 ? t.substring(0, cut + 1) : t.substring(0, 240).replaceAll("\\s+\\S*$", "") + ".";
        }
        return t;
    }
}
