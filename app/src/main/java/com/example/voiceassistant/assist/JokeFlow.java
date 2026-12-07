package com.example.voiceassistant.assist;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Jokes told as a conversation: the setup as a question, the user's guess, the punchline, then
 * an explanation if they didn't get it, and an offer of another one.
 */
public final class JokeFlow {
    private JokeFlow() {}

    private static final String PREFS = "Jokes";
    private static final Pattern STOP = TextMatcher.keywords("stop", "enough", "cancel", "no more", "not now",
            "that's all", "போதும்", "நிறுத்து", "வேண்டாம்");
    private static final Pattern DONT_KNOW = TextMatcher.keywords("don't know", "dont know", "no idea", "not sure",
            "tell me", "you tell", "give up", "i give up", "answer", "no clue", "pass",
            "தெரியல", "தெரியவில்லை", "தெரியாது", "நீங்களே சொல்லுங்க", "சொல்லு", "சொல்லுங்க");
    private static final Pattern GOT_IT = TextMatcher.keywords("got it", "i get it", "understood", "funny", "haha",
            "ha ha", "lol", "nice one", "good one", "புரிந்தது", "புரிஞ்சுது");
    private static final Pattern EXPLAIN = TextMatcher.keywords("explain", "didn't get", "don't get", "not get",
            "what does it mean", "meaning", "why", "புரியல", "புரியவில்லை", "விளக்கு", "அர்த்தம்");
    private static final Pattern ANOTHER = TextMatcher.keywords("another", "one more", "more", "next", "again",
            "இன்னொன்று", "இன்னும் ஒன்று", "இன்னொரு", "அடுத்து");

    /** A two-part joke: the setup asked as a question, the punchline, and why it's funny. */
    static final class Joke {
        final String setup;
        final String punchline;
        final String explanation;
        final String[] answerWords;

        Joke(String setup, String punchline, String explanation, String... answerWords) {
            this.setup = setup;
            this.punchline = punchline;
            this.explanation = explanation;
            this.answerWords = answerWords;
        }

        /** The guess names the key word of the punchline ("contacts", "bugs"). */
        boolean guessed(String reply, String original) {
            String r = (reply + " " + (original == null ? "" : original)).toLowerCase(Locale.ROOT);
            for (String w : answerWords) {
                // An English word starts a word ("bugs", "contacts"), so "whole" isn't "hole" and
                // "argument" isn't "gum"; Tamil takes suffixes and is matched anywhere.
                if (TextMatcher.isAscii(w) ? Pattern.compile("\\b" + Pattern.quote(w)).matcher(r).find() : r.contains(w)) {
                    return true;
                }
            }
            return false;
        }
    }

    static final Joke[] ENGLISH = {
            new Joke("Why did the smartphone need glasses?", "Because it lost all its contacts!",
                    "Contacts are the phone numbers saved in a phone, and contacts are also contact lenses for your eyes.",
                    "contact"),
            new Joke("Why was the maths book sad?", "Because it had too many problems!",
                    "A maths book is full of problems to solve, and problems also means troubles.", "problem"),
            new Joke("Why don't programmers like nature?", "Because it has too many bugs!",
                    "Bugs are insects, and bugs are also mistakes in computer programs.", "bug"),
            new Joke("What do you call a fake noodle?", "An impasta!",
                    "Impasta sounds like impostor, a fake person, with pasta inside it.", "impasta", "impostor", "imposter"),
            new Joke("Why did the scarecrow win an award?", "Because he was outstanding in his field!",
                    "A scarecrow literally stands out in a farm field, and outstanding in your field also means excellent at your job.",
                    "outstanding", "field"),
            new Joke("Why can't a bicycle stand up by itself?", "Because it's two tyred!",
                    "A bicycle has two tyres, and two tyred sounds just like too tired.", "tired", "tyre", "tire"),
            new Joke("What did the ocean say to the beach?", "Nothing. It just waved!",
                    "The sea makes waves on the beach, and waving is also how we say hello.", "wave"),
            new Joke("Why did the computer go to the doctor?", "Because it had a virus!",
                    "People catch viruses, and computers get a different kind of virus: harmful software.", "virus"),
            new Joke("What do you call a bear with no teeth?", "A gummy bear!",
                    "Without teeth it only has gums, and gummy bears are also a soft sweet.", "gummy", "gum"),
            new Joke("Why did the student eat his homework?", "Because the teacher said it was a piece of cake!",
                    "A piece of cake means something very easy, but he took it literally.", "cake"),
            new Joke("Why are fish so clever?", "Because they live in schools!",
                    "A group of fish is called a school.", "school"),
            new Joke("Why did the golfer bring two pairs of trousers?", "In case he got a hole in one!",
                    "A hole in one is a perfect golf shot, and also a hole in your trousers.", "hole"),
            new Joke("What do you call a sleeping dinosaur?", "A dino-snore!",
                    "Dinosaur plus snore. Sleeping dinosaurs snore.", "snore"),
            new Joke("Why did the tomato turn red?", "Because it saw the salad dressing!",
                    "Salad dressing is a sauce, and dressing also means putting on clothes, so the tomato blushed.",
                    "dressing", "salad"),
            new Joke("How does the moon cut his hair?", "Eclipse it!",
                    "An eclipse is when the moon hides the sun, and it sounds like he clips it.", "eclipse", "clip"),
            new Joke("Why did the cell phone go to school?", "Because it wanted to be a smartphone!",
                    "Going to school makes you smart, and a smartphone is a clever phone.", "smart"),
    };

    static final Joke[] TAMIL = {
            new Joke("ஆசிரியர் மாணவனிடம், ஏன் லேட்டா வந்த என்று கேட்டார். மாணவன் என்ன சொல்லியிருப்பான்?",
                    "போர்டுல 'பள்ளி அருகில், மெதுவாக செல்லவும்'னு போட்டிருந்தது சார்!",
                    "அந்தப் பலகை வண்டிகளுக்கானது, ஆனால் மாணவன் அது தனக்குச் சொன்னது என்று எடுத்துக்கொண்டான்.",
                    "மெதுவா", "பலகை", "போர்டு", "board", "slow"),
            new Joke("டாக்டர், தினமும் ஒரு ஆப்பிள் சாப்பிடுங்க என்றார். நோயாளி என்ன கேட்டிருப்பார்?",
                    "போன் ஆப்பிளா, பழ ஆப்பிளா டாக்டர்?",
                    "ஆப்பிள் என்பது ஒரு பழம், அதே பெயரில் ஒரு போன் நிறுவனமும் இருக்கிறது.",
                    "போன்", "phone", "iphone", "ஐபோன்"),
            new Joke("கணக்குப் புத்தகம் ஏன் எப்போதும் சோகமாக இருக்கிறது?",
                    "ஏனென்றால் அதில் நிறைய பிரச்சனைகள் இருக்கின்றன!",
                    "கணக்குப் புத்தகத்தில் தீர்க்க வேண்டிய கணக்குகள் நிறைய, பிரச்சனை என்றால் கவலையும் கூட.",
                    "பிரச்சனை", "கணக்கு", "problem"),
            new Joke("என் போனும் நானும் ஒரே மாதிரி. ஏன் தெரியுமா?",
                    "இரண்டுக்கும் காலையில எழுந்திருக்க சார்ஜ் வேணும்!",
                    "போனுக்கு மின்சார சார்ஜ், எனக்கு காபி என்னும் சார்ஜ்.",
                    "சார்ஜ்", "charge", "காபி", "coffee"),
            new Joke("கம்ப்யூட்டர் ஏன் டாக்டரிடம் போனது?",
                    "ஏனென்றால் அதுக்கு வைரஸ் வந்துவிட்டது!",
                    "மனிதர்களுக்கு வைரஸ் காய்ச்சல் வரும், கம்ப்யூட்டருக்கு வைரஸ் என்னும் கெட்ட மென்பொருள் வரும்.",
                    "வைரஸ்", "virus"),
    };

    /** Batch 12 (decision 5): the joke's turns are one claim of owner "joke"; a command for anyone else leaves it. */
    static final String OWNER = "joke";

    static com.example.voiceassistant.utils.ConversationState.Spec claim(String stopTamil, String stopEnglish) {
        return com.example.voiceassistant.utils.ConversationState.Spec
                .freeText(OWNER, com.example.voiceassistant.utils.ConversationState.GAME_MS)
                .leaves(JokeFlow::leavesJoke).onStop(stopTamil, stopEnglish);
    }

    public static void start(Conversation c) {
        Joke j = next(c.context(), c.tamil());
        c.ask(c.t("இதோ ஒரு ஜோக்: ", "Here's one for you. ") + j.setup
                        + c.t(" கண்டுபிடிக்க முடியுமா?", " Can you guess?"),
                reply -> onGuess(c, j, reply), claim("சரி, பிறகு பார்க்கலாம்!", "Okay, another time then!"));
    }

    private static boolean onGuess(Conversation c, Joke j, String reply) {
        if (has(c, reply, STOP)) {
            c.reply(c.t("சரி, பிறகு பார்க்கலாம்!", "Okay, another time then!"));
            return true;
        }
        boolean guessed = j.guessed(reply, c.original());
        // BUG-25: a clear command or question ("who are you", "what's the weather") leaves the joke; the reveal phrases ("give up",
        // "tell me", "I don't know") stay with it. Same test the friend chat uses.
        if (!guessed && leavesJoke(reply)) return false;
        // A long sentence that isn't a guess is a new command.
        if (TextMatcher.wordCount(reply) > 8 && !guessed) return false;
        String lead;
        if (guessed) {
            lead = c.t("சரியாகச் சொன்னீர்கள்! ", "Ha, you got it! ");
        } else if (has(c, reply, DONT_KNOW) || asksForReveal(reply) || c.isNo(reply)) {
            lead = c.t("விடை: ", "Here's the answer: ");
        } else {
            lead = c.t("நல்ல முயற்சி! ஆனால் விடை: ", "Nice try! But the answer is: ");
        }
        c.ask(lead + j.punchline + c.t(" புரிந்ததா?", " Did you get it?"), r -> onGotIt(c, j, r),
                claim("சரி, சிரிக்க வைத்ததில் மகிழ்ச்சி!", "Alright! Happy to make you smile.")
                        .ttl(com.example.voiceassistant.utils.ConversationState.OFFER_MS));
        return true;
    }

    /** BUG-32: the reveal by a bare question: exactly "what", "why", "how", "what is it", "what's the answer" ... never a longer sentence ("what's the news"). */
    private static final Pattern BARE_REVEAL = Pattern.compile("^(?:what|why|how|what is it|what's it|whats it|why is that|what is the answer|what's the answer|whats the answer|"
            + "what is the punchline|what's the punchline|whats the punchline|what happened|so what)$");
    /** Questions that are a new request: they start like a question and are not one of the bare reveal phrases. */
    private static final Pattern NEW_QUESTION = Pattern.compile("^(?:what|whats|who|whom|whose|when|where|which|how|is|are|do|does|did|can|could|will|would|should|why)\\b.+");

    static boolean asksForReveal(String reply) {
        String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("[.!?,]", "").trim();
        return BARE_REVEAL.matcher(r).matches();
    }

    /** True when the reply is a command or question for the router, not a guess or a request for the answer. */
    public static boolean leavesJoke(String reply) {
        String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "").trim();
        if (r.isEmpty() || REVEAL.matcher(r).find() || asksForReveal(r)) return false;
        // BUG-32: "what's the news" / "who won the match" is a new question; the riddle's own questions are the bare phrases above.
        if (NEW_QUESTION.matcher(r.replace('\u2019', '\'')).matches() && TextMatcher.wordCount(r) >= 3 && !GUESS_LIKE.matcher(r).find()) return true;
        return com.example.voiceassistant.features.friend.FriendFeature.leavesChat(r)
                || com.example.voiceassistant.features.games.AnswerMatcher.looksLikeCommand(r);
    }

    /** "is it a ghost" / "was it the wind": a guess phrased as a question stays with the riddle. */
    private static final Pattern GUESS_LIKE = Pattern.compile("^(?:is|was|are) (?:it|that|this|he|she|they)\\b|^(?:could|can) it be\\b|^(?:what|who) (?:is|are|was) (?:it|that)\\b");
    private static final Pattern REVEAL = Pattern.compile("\\b(?:give up|gave up|tell me|you tell|don't know|dont know|no idea|no clue|not sure|"
            + "the answer|answer please|reveal|pass|skip)\\b|தெரியல|தெரியவில்லை|தெரியாது|சொல்லு");

    private static boolean onGotIt(Conversation c, Joke j, String reply) {
        if (has(c, reply, STOP)) {
            // "No more jokes" says "more" too: stopping wins.
            c.reply(c.t("சரி, சிரிக்க வைத்ததில் மகிழ்ச்சி!", "Alright! Happy to make you smile."));
            return true;
        }
        if (has(c, reply, ANOTHER)) {
            start(c);
            return true;
        }
        if (has(c, reply, EXPLAIN) || c.isNo(reply)) {
            c.ask(c.t("விளக்கம்: ", "Here's the joke: ") + j.explanation + c.t(" இன்னொரு ஜோக் சொல்லட்டுமா?", " Want another one?"),
                    r -> onAnother(c, r), anotherClaim());
            return true;
        }
        if (c.isYes(reply) || has(c, reply, GOT_IT)) {
            c.ask(c.t("சூப்பர்! இன்னொரு ஜோக் சொல்லட்டுமா?", "Glad you liked it! Want another one?"), r -> onAnother(c, r), anotherClaim());
            return true;
        }
        return false;
    }

    /** "Want another one?": an offer, but "one more" / "another" are answers too. */
    private static com.example.voiceassistant.utils.ConversationState.Spec anotherClaim() {
        return claim("சரி, சிரிக்க வைத்ததில் மகிழ்ச்சி!", "Alright! Happy to make you smile.")
                .ttl(com.example.voiceassistant.utils.ConversationState.OFFER_MS);
    }

    private static boolean onAnother(Conversation c, String reply) {
        boolean stop = has(c, reply, STOP);
        if (!stop && (c.isYes(reply) || has(c, reply, ANOTHER))) {
            start(c);
            return true;
        }
        if (stop || c.isNo(reply) || has(c, reply, GOT_IT)) {
            c.reply(c.t("சரி, சிரிக்க வைத்ததில் மகிழ்ச்சி!", "Alright! Happy to make you smile."));
            return true;
        }
        return false;
    }

    /** Checks the English the reply was translated to and the words as spoken (Tamil). */
    private static boolean has(Conversation c, String reply, Pattern words) {
        return TextMatcher.contains(reply, words) || (c.original() != null && TextMatcher.contains(c.original(), words));
    }

    /** Takes turns through the list from where it stopped, so the same joke doesn't come back soon. */
    private static Joke next(Context context, boolean tamil) {
        Joke[] list = tamil ? TAMIL : ENGLISH;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String key = tamil ? "next_ta" : "next_en";
        int i = prefs.getInt(key, (int) (System.currentTimeMillis() / 1000 % list.length));
        prefs.edit().putInt(key, (i + 1) % list.length).apply();
        return list[i % list.length];
    }
}
