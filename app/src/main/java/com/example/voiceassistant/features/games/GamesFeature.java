package com.example.voiceassistant.features.games;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Offline games and pastimes: quiz, riddles, guess the number, coin, dice, random numbers, picking
 * between choices, rock-paper-scissors, moral stories, fun facts, quotes, motivation and replies to
 * how the user feels. Multi-turn games run through Conversation.ask, so the next answer comes
 * straight back here; anything that isn't an answer is returned to the router as a new command.
 */
public class GamesFeature implements Feature {
    private static final Random RANDOM = new Random();
    private static final String PREFS = "Games";
    private static final long OPEN_GAME_MS = 10 * 60 * 1000L;

    // The riddle or number game still waiting for an answer, so a bare "give up" said after an
    // unrelated command still reveals it.
    private static Riddles.Riddle openRiddle;
    private static boolean openRiddleTamil;
    private static NumberGame openNumber;
    private static boolean openNumberTamil;
    private static long openSince;

    @Override
    public String id() {
        return "games";
    }

    @Override
    public boolean matches(String command) {
        GameIntent g = GameIntent.parse(command, gameOpen());
        if (g == null) return false;
        if (g.kind == GameIntent.Kind.STORY && !g.topic.isEmpty()) {
            // "the story of the Ramayana" is a web question; we only tell our own stories.
            return Stories.byTopic(g.topic) >= 0 || Stories.isGenericTopic(g.topic);
        }
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        GameIntent g = GameIntent.parse(command, gameOpen());
        if (g == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (g.kind) {
            case QUIZ: startQuiz(c, g); break;
            case RIDDLE: startRiddle(c, g.tamilContent || c.tamil()); break;
            case GUESS: startNumberGame(c); break;
            case GIVE_UP: giveUp(c); break;
            case COIN: coin(c); break;
            case DICE: dice(c, g); break;
            case RANDOM: randomNumber(c, g); break;
            case PICK: pick(c, g.choices); break;
            case RPS:
                if (g.move >= 0) playRps(c, g.move, new int[2]);
                else askRpsMove(c, new int[2], false);
                break;
            case MENU: menu(c); break;
            case STORY: story(c, g); break;
            case FACT: fact(c); break;
            case QUOTE: quote(c, g.daily); break;
            case MOTIVATE: motivate(c); break;
            case MOOD: mood(c, g.mood); break;
            default: c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
        }
    }

    private static String tx(boolean tamil, String ta, String en) {
        return tamil ? ta : en;
    }

    private static boolean gameOpen() {
        return (openRiddle != null || openNumber != null) && System.currentTimeMillis() - openSince < OPEN_GAME_MS;
    }

    private static void closeGames() {
        openRiddle = null;
        openNumber = null;
    }

    private static SharedPreferences prefs(Conversation c) {
        return c.context().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** A fresh index for this kind of content, remembering the last {@code keep} picks. */
    private static int freshIndex(Conversation c, String key, int size, int keep) {
        SharedPreferences p = prefs(c);
        String recent = p.getString(key, "");
        int i = Picker.fresh(size, recent, RANDOM);
        p.edit().putString(key, Picker.remember(recent, i, keep)).apply();
        return i;
    }

    // ------------------------------------------------------------------ quiz

    private void startQuiz(Conversation c, GameIntent g) {
        boolean tamil = g.tamilContent || c.tamil();
        List<QuizQuestion> bank = tamil ? QuizBank.TAMIL : QuizBank.ENGLISH;
        String topic = g.unknownTopic ? "" : g.topic;
        SharedPreferences p = prefs(c);
        List<String> recent = new ArrayList<>(Arrays.asList(p.getString("quiz_recent", "").split("\n")));
        QuizSession s = QuizSession.create(bank, topic, tamil, recent, RANDOM);
        recent.addAll(s.questionTexts());
        while (recent.size() > 40) recent.remove(0);
        p.edit().putString("quiz_recent", String.join("\n", recent)).apply();

        String lead = "";
        if (g.unknownTopic) {
            lead = tx(tamil, g.topic + " பற்றிய கேள்விகள் என்னிடம் இல்லை, அதனால் கலவையான கேள்விகள். ",
                    "I don't have questions on " + g.topic + ", so here's a mixed quiz. ");
        }
        lead += s.intro(QuizSession.topicName(topic, tamil));
        askQuestion(c, s, lead);
    }

    private void askQuestion(Conversation c, QuizSession s, String lead) {
        c.ask(lead + s.questionText(), reply -> onQuizAnswer(c, s, reply), quizClaim(s));
    }

    /** Batch 12 (decision 5): the quiz owns the next answer for 2 minutes; a command for anyone else (or stop) leaves it. */
    static com.example.voiceassistant.utils.ConversationState.Spec quizClaim(QuizSession s) {
        String stopped = s.stoppedText();
        return com.example.voiceassistant.utils.ConversationState.Spec.choice("games.quiz", com.example.voiceassistant.utils.ConversationState.GAME_MS)
                .leaves(w -> quizLeaves(s, w)).onStop(stopped, stopped);
    }

    /**
     * Batch 12 (decision 5) + P27: only an answer-shaped reply stays with the quiz (a letter or position, the option itself
     * with decorations like "I think it's Mars", "hint", "give up", "stop"). Everything else is a request and goes back to
     * the router, so an open quiz never swallows a real command ("what's the gold rate today" must not be graded against
     * the option "Gold").
     */
    static boolean quizLeaves(QuizSession s, String reply) {
        if (AnswerMatcher.isRepeat(reply) || AnswerMatcher.isSkip(reply) || AnswerMatcher.isStop(reply)) return false;
        QuizQuestion q = s.current();
        return q == null || !AnswerMatcher.isAnswerShaped(reply, q.options);
    }

    private boolean onQuizAnswer(Conversation c, QuizSession s, String reply) {
        QuizQuestion q = s.current();
        if (AnswerMatcher.isStop(reply)) {
            c.reply(s.stoppedText());
            return true;
        }
        if (AnswerMatcher.isRepeat(reply)) {
            askQuestion(c, s, "");
            return true;
        }
        if (AnswerMatcher.isSkip(reply)) {
            s.answer(-1);
            nextQuestion(c, s, s.skipped(q) + " ");
            return true;
        }
        int choice = AnswerMatcher.match(reply, c.original(), q.options);
        if (choice < 0) {
            // A long sentence is probably a new command; leave the quiz to it.
            if (TextMatcher.wordCount(reply) > 6 || AnswerMatcher.looksLikeCommand(reply)) return false;
            if (s.retries < 1) {
                s.retries++;
                c.ask(s.notUnderstood(), r -> onQuizAnswer(c, s, r), quizClaim(s));
                return true;
            }
            s.answer(-1);
            nextQuestion(c, s, s.skipped(q) + " ");
            return true;
        }
        boolean right = s.answer(choice);
        nextQuestion(c, s, s.feedback(right, q, RANDOM.nextInt(4)) + " ");
        return true;
    }

    private void nextQuestion(Conversation c, QuizSession s, String lead) {
        if (s.finished()) c.reply(lead + s.finalText());
        else askQuestion(c, s, lead);
    }

    // ------------------------------------------------------------------ riddles

    private void startRiddle(Conversation c, boolean tamil) {
        Riddles.Riddle r = Riddles.ALL.get(freshIndex(c, "riddle_recent", Riddles.ALL.size(), 15));
        openRiddle = r;
        openRiddleTamil = tamil;
        openSince = System.currentTimeMillis();
        String text = tx(tamil, "இதோ ஒரு விடுகதை: ", "Here's a riddle: ") + r.question(tamil)
                + tx(tamil, " விடை என்னவாக இருக்கும்?", " What do you think the answer is?");
        c.ask(text, reply -> onRiddleReply(c, r, tamil, reply, new int[1]), riddleClaim(r, tamil));
    }

    /** Batch 12 (decision 5): the riddle owns the next guess for 2 minutes; "stop" reveals the answer; a request leaves it. */
    static com.example.voiceassistant.utils.ConversationState.Spec riddleClaim(Riddles.Riddle r, boolean tamil) {
        String answer = r.answer(tamil);
        return com.example.voiceassistant.utils.ConversationState.Spec.freeText("games.riddle", com.example.voiceassistant.utils.ConversationState.GAME_MS)
                .leaves(w -> riddleLeaves(r, w)).onStop("விடை: " + r.answer(true), "The answer is: " + r.answer(false));
    }

    /** The same test onRiddleReply makes before it counts a try: these words are a new request, not a guess. */
    static boolean riddleLeaves(Riddles.Riddle r, String reply) {
        if (reply == null || AnswerMatcher.isStop(reply) || Riddles.isGiveUp(reply) || Riddles.isHint(reply)) return false;
        // Before isCorrect: a question can contain an accepted answer word ("tomorrow" is the future riddle's answer),
        // and "what's on my calendar tomorrow" must leave, not count as a lucky guess.
        if (opensAsQuestion(reply) && !isQuestionShapedGuess(reply)) return true;
        if (r.isCorrect(reply, null)) return false;
        if (isQuestionShapedRequest(reply)) return true;
        return !isQuestionShapedGuess(reply) && (TextMatcher.wordCount(reply) > 6 || AnswerMatcher.looksLikeCommand(reply)
                || com.example.voiceassistant.features.friend.FriendFeature.leavesChat(reply)
                || com.example.voiceassistant.assist.JokeFlow.leavesJoke(reply));
    }

    boolean onRiddleReply(Conversation c, Riddles.Riddle r, boolean tamil, String reply, int[] tries) {
        String answer = r.answer(tamil);
        if (AnswerMatcher.isStop(reply)) {
            closeGames();
            c.reply(tx(tamil, "விடை: ", "The answer is: ") + answer);
            return true;
        }
        if (Riddles.isGiveUp(reply)) {
            closeGames();
            offerAnotherRiddle(c, tamil, tx(tamil, "விடை: ", "The answer is: ") + answer + ".");
            return true;
        }
        // A question that happens to hold an accepted answer word is a request, not a guess (see riddleLeaves).
        if (opensAsQuestion(reply) && !isQuestionShapedGuess(reply)) return false;
        if (r.isCorrect(reply, c.original())) {
            closeGames();
            offerAnotherRiddle(c, tamil, tx(tamil, "சரியான விடை! ", "That's right! ") + answer + ".");
            return true;
        }
        if (Riddles.isHint(reply)) {
            String letter = Riddles.firstLetter(answer, tamil);
            c.ask(tx(tamil, "குறிப்பு: விடை '" + letter + "' என்ற எழுத்தில் தொடங்குகிறது.",
                            "Here's a hint: it starts with the letter " + letter + "."),
                    next -> onRiddleReply(c, r, tamil, next, tries), riddleClaim(r, tamil));
            return true;
        }
        // Not a guess: let the router run it; the riddle stays open for a later "give up".
        // A guess phrased as a question ("what about a towel", "would it be an echo", "does it have legs") stays a try (BUG-32 review).
        // BUG-25: also what the friend chat treats as a command or question ("who are you", "what's the weather").
        // "is it going to rain today" / "does it rain tomorrow": a guess opening around a request word is a new request (QA 2026-11-16).
        if (isQuestionShapedRequest(reply)) return false;
        if (!isQuestionShapedGuess(reply) && (TextMatcher.wordCount(reply) > 6 || AnswerMatcher.looksLikeCommand(reply)
                || com.example.voiceassistant.features.friend.FriendFeature.leavesChat(reply)
                // BUG-32: "what's the news" is a new question, not a guess; the joke riddle already knew that.
                || com.example.voiceassistant.assist.JokeFlow.leavesJoke(reply))) return false;
        tries[0]++;
        if (tries[0] >= 3) {
            closeGames();
            offerAnotherRiddle(c, tamil, tx(tamil, "நல்ல முயற்சி! விடை: ", "Good try! The answer is: ") + answer + ".");
            return true;
        }
        c.ask(tx(tamil, "இல்லை, மீண்டும் முயலுங்கள். 'குறிப்பு' அல்லது 'விடை சொல்' என்றும் கேட்கலாம்.",
                        "Not quite. Try again, or say hint, or give up."),
                next -> onRiddleReply(c, r, tamil, next, tries), riddleClaim(r, tamil));
        return true;
    }

    /**
     * Riddle guesses that start like a question: "how about a shadow", "would it be an echo", "does it have legs", "maybe a tree".
     * Only the opening is matched here; the rest (group 1) must be a short guess object, see {@link #isGuessObject}.
     */
    private static final java.util.regex.Pattern QUESTION_GUESS = java.util.regex.Pattern.compile(
            "^(?:(?:what|how) about|(?:is|was|are) (?:it|that|this|they)|(?:could|can|would|will|might|may|should) it(?: be)?|"
                    + "(?:does|do|did) it have|has it got|has it|is the answer|could the answer be|maybe|perhaps|i think it'?s|i guess(?: it'?s)?) (.+)$");

    /** An article (optional) and one or two plain words: "a shadow", "the wind", "legs", "my name". */
    private static final java.util.regex.Pattern GUESS_OBJECT = java.util.regex.Pattern.compile(
            "^(?:(?:a|an|the|some|my|your|his|her|their|our|its|any) )?([a-z]+)(?: ([a-z]+))?$");

    /**
     * Words that make "how about the weather" / "is it raining" / "maybe later" / "what about tomorrow" a new request,
     * not a riddle guess (BUG-32 review, QA probe 2026-11-16). A right answer that uses one of them ("tomorrow" for the
     * future riddle, "cold") is already accepted by Riddle.isCorrect before this check.
     */
    private static final java.util.Set<String> NOT_A_GUESS = new java.util.HashSet<>(java.util.Arrays.asList(
            "news", "headline", "headlines", "weather", "forecast", "temperature", "rain", "rains", "raining", "rainy", "snow", "snowing",
            "sunny", "cloudy", "windy", "humid", "hot", "cold", "warm", "outside", "inside", "time", "date", "day", "today", "tonight",
            "tomorrow", "yesterday", "now", "later", "soon", "morning", "evening", "afternoon", "week", "weekend", "holiday", "holidays",
            "joke", "jokes", "song", "songs", "music", "story", "stories", "game", "games", "riddle", "riddles", "quiz", "match", "score",
            "cricket", "traffic", "price", "prices", "rate", "rates", "stock", "stocks", "market", "markets", "gold", "dollar", "rupee",
            "alarm", "alarms", "reminder", "reminders", "timer", "call", "message", "messages", "email", "emails", "mail", "whatsapp",
            "battery", "plan", "plans", "schedule", "meeting", "meetings", "lunch", "dinner", "breakfast", "going", "coming", "open",
            "closed", "free", "busy", "ok", "okay", "fine", "you", "me", "us", "in", "on", "at", "for", "to", "from", "with", "about",
            "of", "next", "last", "this", "that", "here", "there"));

    static boolean isQuestionShapedGuess(String reply) {
        if (reply == null) return false;
        String r = reply.toLowerCase(java.util.Locale.ROOT).replace('\u2019', '\'').replaceAll("[.!?,]", "").replaceAll("\\s+", " ").trim();
        if (TextMatcher.wordCount(r) > 6 || AnswerMatcher.looksLikeCommand(r)) return false;
        java.util.regex.Matcher m = QUESTION_GUESS.matcher(r);
        return m.matches() && isGuessObject(m.group(1));
    }

    /** A reply that opens as a question: "what's on my calendar tomorrow", "where is my meeting", "is it raining". */
    private static final java.util.regex.Pattern OPENS_AS_QUESTION = java.util.regex.Pattern.compile(
            "^(?:what|where|when|who|whose|why|how|which|is|are|was|were|do|does|did|can|could|would|will|should|"
                    + "have|has|tell me|show me|let me know|remind me)\\b");

    /** Whether {@code reply} opens like a question at all (a guess-shaped question is handled by {@link #isQuestionShapedGuess}). */
    static boolean opensAsQuestion(String reply) {
        if (reply == null) return false;
        String r = reply.toLowerCase(java.util.Locale.ROOT).replace('\u2019', '\'').replaceAll("[.!?,]", "").replaceAll("\\s+", " ").trim();
        return OPENS_AS_QUESTION.matcher(r).find();
    }

    /** A guess opening whose rest names a request word: "is it going to rain today", "how about the weather", "maybe later". */
    static boolean isQuestionShapedRequest(String reply) {
        if (reply == null) return false;
        String r = reply.toLowerCase(java.util.Locale.ROOT).replace('\u2019', '\'').replaceAll("[.!?,]", "").replaceAll("\\s+", " ").trim();
        java.util.regex.Matcher m = QUESTION_GUESS.matcher(r);
        if (!m.matches()) return false;
        for (String w : m.group(1).replace("'s", "").split(" ")) if (NOT_A_GUESS.contains(w) && !PLAIN_WORDS.contains(w)) return true;
        return false;
    }

    /** Small words in NOT_A_GUESS that alone do not make a request ("is it in the kitchen" stays a guess-question). */
    private static final java.util.Set<String> PLAIN_WORDS = new java.util.HashSet<>(java.util.Arrays.asList(
            "you", "me", "us", "in", "on", "at", "for", "to", "from", "with", "about", "of", "next", "last", "this", "that", "here", "there",
            "ok", "okay", "fine", "free", "open", "closed"));

    /** "a shadow" / "legs" / "the wind": yes. "the weather", "going to rain today", "tomorrow's weather", "later": no. */
    static boolean isGuessObject(String object) {
        String o = object == null ? "" : object.trim();
        java.util.regex.Matcher m = GUESS_OBJECT.matcher(o);
        if (!m.matches()) return false;
        for (int i = 1; i <= 2; i++) {
            String w = m.group(i);
            if (w != null && NOT_A_GUESS.contains(w)) return false;
        }
        // Nothing a feature claims on its own ("a joke" is already out above; this catches the rest of the command words).
        return !AnswerMatcher.looksLikeCommand(o) && !com.example.voiceassistant.features.friend.FriendFeature.leavesChat(o);
    }

    /** After the answer: "Want another riddle?" */
    private void offerAnotherRiddle(Conversation c, boolean tamil, String said) {
        c.ask(said.replaceAll("([.!?])\\.$", "$1") + tx(tamil, " இன்னொரு விடுகதை வேண்டுமா?", " Want another riddle?"), reply -> {
            // Whole reply only: "play another song" / "one more alarm at 6" are new commands.
            if (c.isYes(reply) || reply.trim().toLowerCase(java.util.Locale.ROOT).matches("(?:yes |ok |okay |sure )?(?:another|another one|one more|give me another|next)(?: one| riddle| please)*[.!]?")) {
                startRiddle(c, tamil);
                return true;
            }
            if (c.isNo(reply) || AnswerMatcher.isStop(reply)) {
                c.reply(tx(tamil, "சரி!", "Alright!"));
                return true;
            }
            return false;
        }, com.example.voiceassistant.utils.ConversationState.Spec.freeText("games.riddle", com.example.voiceassistant.utils.ConversationState.OFFER_MS)
                .leaves(w -> !ANOTHER_RIDDLE.matcher(w.trim()).matches()).onStop("சரி!", "Alright!"));
    }

    /** Answers to "Want another riddle?" (an offer: any other words are a new request and end it, decision 5). */
    private static final java.util.regex.Pattern ANOTHER_RIDDLE = java.util.regex.Pattern.compile("(?i)^(?:(?:yes|yeah|yep|ok|okay|sure|no|nope|nah|"
            + "ஆம்|ஆமா|சரி|வேண்டாம்|இல்லை|aama|sari|venam|illa)\\b.*|(?:yes |ok |okay |sure )?(?:another|another one|one more|give me another|next)(?: one| riddle| please)*[.!]?|"
            + "இன்னொன்று|இன்னொரு விடுகதை)$");

    private void giveUp(Conversation c) {
        if (openRiddle != null) {
            String answer = openRiddle.answer(openRiddleTamil);
            boolean tamil = openRiddleTamil;
            closeGames();
            c.reply(tx(tamil, "விடை: ", "The answer is: ") + answer);
        } else if (openNumber != null) {
            String text = openNumber.reveal(openNumberTamil);
            closeGames();
            c.reply(text);
        } else {
            c.reply(c.t("இப்போது எந்த விளையாட்டும் நடக்கவில்லை.", "There's no game going on right now."));
        }
    }

    // ------------------------------------------------------------------ guess the number

    private void startNumberGame(Conversation c) {
        boolean tamil = c.tamil();
        NumberGame game = new NumberGame(1, 100, RANDOM);
        openNumber = game;
        openNumberTamil = tamil;
        openSince = System.currentTimeMillis();
        c.ask(game.start(tamil), reply -> onGuess(c, game, tamil, reply));
    }

    private boolean onGuess(Conversation c, NumberGame game, boolean tamil, String reply) {
        if (AnswerMatcher.isStop(reply) || Riddles.isGiveUp(reply)) {
            closeGames();
            c.reply(game.reveal(tamil));
            return true;
        }
        Integer n = SpokenNumbers.first(reply);
        if (n == null) n = SpokenNumbers.first(c.original());
        if (n == null) {
            if (TextMatcher.wordCount(reply) > 6 || AnswerMatcher.looksLikeCommand(reply)) return false;
            c.ask(tx(tamil, "ஒரு எண்ணைச் சொல்லுங்கள்.", "Please say a number."), r -> onGuess(c, game, tamil, r));
            return true;
        }
        openSince = System.currentTimeMillis();
        NumberGame.Result result = game.guess(n);
        if (result == NumberGame.Result.CORRECT) {
            closeGames();
            c.reply(game.say(result, n, tamil));
        } else {
            c.ask(game.say(result, n, tamil), r -> onGuess(c, game, tamil, r));
        }
        return true;
    }

    // ------------------------------------------------------------------ chance

    private void coin(Conversation c) {
        boolean heads = Chance.coinIsHeads(RANDOM);
        c.reply(heads ? c.t("நாணயத்தைச் சுண்டினேன்... தலை விழுந்தது!", "I flipped the coin... it's heads!")
                : c.t("நாணயத்தைச் சுண்டினேன்... பூ விழுந்தது!", "I flipped the coin... it's tails!"));
    }

    private void dice(Conversation c, GameIntent g) {
        int[] rolls = Chance.dice(g.count, g.sides, RANDOM);
        StringBuilder list = new StringBuilder();
        int total = 0;
        for (int i = 0; i < rolls.length; i++) {
            total += rolls[i];
            if (i > 0) list.append(i == rolls.length - 1 ? c.t(" மற்றும் ", " and ") : ", ");
            list.append(rolls[i]);
        }
        String die = g.sides == 6 ? c.t("", "You rolled") : c.t(g.sides + " பக்க பகடையில் ", "On a " + g.sides + "-sided die, you rolled");
        if (rolls.length == 1) {
            c.reply(die + c.t(rolls[0] + " விழுந்தது!", (String.valueOf(rolls[0]).startsWith("8") || rolls[0] == 11 || rolls[0] == 18 ? " an " : " a ") + rolls[0] + "!"));
        } else {
            c.reply(die + c.t(list + " விழுந்தன. மொத்தம் " + total + "!",
                    " " + list + ". That's " + total + " in total!"));
        }
    }

    private void randomNumber(Conversation c, GameIntent g) {
        long n = Chance.between(g.lo, g.hi, RANDOM);
        c.reply(c.t(g.lo + " முதல் " + g.hi + " வரை, நான் தேர்ந்தெடுத்த எண் " + n + ".",
                "Between " + g.lo + " and " + g.hi + ", I picked " + n + "."));
    }

    private void pick(Conversation c, List<String> choices) {
        String choice = choices.get(RANDOM.nextInt(choices.size()));
        String[] en = {"I'd go with " + choice + "!", "My pick is " + choice + ".", "Let's say " + choice + "!"};
        String[] ta = {"நான் " + choice + " தேர்ந்தெடுக்கிறேன்!", "என் தேர்வு: " + choice + ".", choice + " தான்!"};
        int v = RANDOM.nextInt(3);
        c.reply(c.t(ta[v], en[v]));
    }

    // ------------------------------------------------------------------ rock paper scissors

    /** score[0] = user's wins, score[1] = Jarvis's wins across rounds. */
    private void askRpsMove(Conversation c, int[] score, boolean again) {
        String q = again ? c.t("கல், காகிதம், கத்தரிக்கோல்?", "Rock, paper or scissors?")
                : c.t("கல், காகிதம், கத்தரிக்கோல்! நீங்கள் எதைத் தேர்ந்தெடுக்கிறீர்கள்?",
                        "Rock, paper, scissors! What's your move?");
        c.ask(q, reply -> {
            if (AnswerMatcher.isStop(reply) || c.isNo(reply)) {
                c.reply(c.t("சரி, நல்ல ஆட்டம்!", "Okay, good game!"));
                return true;
            }
            int move = Chance.parseMove(reply);
            if (move < 0) move = Chance.parseMove(c.original());
            if (move < 0) {
                if (TextMatcher.wordCount(reply) > 5 || again) return false;
                askRpsMove(c, score, true);
                return true;
            }
            playRps(c, move, score);
            return true;
        });
    }

    private void playRps(Conversation c, int move, int[] score) {
        boolean tamil = c.tamil();
        int mine = Chance.move(RANDOM);
        int result = Chance.judge(move, mine);
        StringBuilder sb = new StringBuilder();
        sb.append(tx(tamil, "நான் " + Chance.moveName(mine, true) + " தேர்ந்தெடுத்தேன். ",
                "I chose " + Chance.moveName(mine, false) + ". "));
        if (result == 0) {
            sb.append(tx(tamil, "சமநிலை! ", "It's a draw! "));
        } else {
            int winner = result > 0 ? move : mine;
            sb.append(beats(winner, tamil)).append(' ');
            if (result > 0) score[0]++;
            else score[1]++;
            sb.append(result > 0 ? tx(tamil, "நீங்கள் வென்றீர்கள்! ", "You win! ")
                    : tx(tamil, "இந்த முறை நான் வென்றேன்! ", "I win this round! "));
        }
        if (score[0] + score[1] > 1 || (score[0] + score[1] == 1 && result == 0)) {
            sb.append(tx(tamil, "புள்ளிகள்: நீங்கள் " + score[0] + ", நான் " + score[1] + ". ",
                    "Score: you " + score[0] + ", me " + score[1] + ". "));
        }
        sb.append(tx(tamil, "மீண்டும் விளையாடலாமா?", "Play again?"));
        c.ask(sb.toString(), reply -> {
            int next = Chance.parseMove(reply);
            if (next < 0) next = Chance.parseMove(c.original());
            if (next >= 0) {
                playRps(c, next, score);
                return true;
            }
            if (c.isYes(reply)) {
                askRpsMove(c, score, true);
                return true;
            }
            if (c.isNo(reply) || AnswerMatcher.isStop(reply)) {
                c.reply(c.t("சரி, நல்ல ஆட்டம்!", "Okay, good game!"));
                return true;
            }
            return false;
        });
    }

    private static String beats(int winner, boolean tamil) {
        switch (winner) {
            case Chance.ROCK: return tx(tamil, "கல் கத்தரிக்கோலை உடைக்கும்.", "Rock blunts scissors.");
            case Chance.PAPER: return tx(tamil, "காகிதம் கல்லை மூடிவிடும்.", "Paper covers rock.");
            default: return tx(tamil, "கத்தரிக்கோல் காகிதத்தை வெட்டும்.", "Scissors cut paper.");
        }
    }

    // ------------------------------------------------------------------ menu

    private void menu(Conversation c) {
        c.ask(c.t("வினாடி வினா, விடுகதை, எண் ஊகிக்கும் விளையாட்டு, அல்லது கல் காகிதம் கத்தரிக்கோல். எதை விளையாடலாம்?",
                "I can play a quiz, riddles, guess the number, or rock paper scissors. Which one?"), reply -> {
            GameIntent.Kind kind = GameIntent.menuChoice(reply);
            if (kind == null && c.isYes(reply)) kind = GameIntent.Kind.MENU;
            if (kind == null) {
                if (c.isNo(reply) || AnswerMatcher.isStop(reply)) {
                    c.reply(c.t("சரி, வேறு எப்போதாவது விளையாடலாம்.", "Okay, maybe later."));
                    return true;
                }
                return false;
            }
            if (kind == GameIntent.Kind.MENU) {
                GameIntent.Kind[] all = {GameIntent.Kind.QUIZ, GameIntent.Kind.RIDDLE, GameIntent.Kind.GUESS, GameIntent.Kind.RPS};
                kind = all[RANDOM.nextInt(all.length)];
            }
            switch (kind) {
                case QUIZ: startQuiz(c, GameIntent.parse("quiz", false)); break;
                case RIDDLE: startRiddle(c, c.tamil()); break;
                case GUESS: startNumberGame(c); break;
                default: askRpsMove(c, new int[2], false);
            }
            return true;
        });
    }

    // ------------------------------------------------------------------ stories, facts, quotes

    private void story(Conversation c, GameIntent g) {
        boolean tamil = g.tamilContent || c.tamil();
        int idx = Stories.byTopic(g.topic);
        if (idx < 0) idx = pickStory(c, g.bedtime);
        tellStory(c, idx, tamil, g.bedtime);
    }

    private int pickStory(Conversation c, boolean bedtime) {
        if (!bedtime) return freshIndex(c, "story_recent", Stories.ALL.size(), 8);
        List<Integer> calm = new ArrayList<>();
        for (int i = 0; i < Stories.ALL.size(); i++) if (Stories.ALL.get(i).bedtime) calm.add(i);
        return calm.get(freshIndex(c, "bedtime_recent", calm.size(), calm.size() - 1));
    }

    private void tellStory(Conversation c, int idx, boolean tamil, boolean bedtime) {
        Stories.Story s = Stories.ALL.get(idx);
        String lead = bedtime ? tx(tamil, "ஒரு இனிய தூக்கக் கதை. ", "Here's a bedtime story. ")
                : tx(tamil, "சரி, ஒரு கதை. ", "Sure, here's a story. ");
        if (bedtime) {
            // A bedtime story ends the conversation instead of asking "anything else?".
            c.say(lead + s.text(tamil) + tx(tamil, " இனிய இரவு.", " Good night."), false, null);
        } else {
            c.reply(lead + s.text(tamil));
        }
    }

    private void fact(Conversation c) {
        Line f = Facts.ALL.get(freshIndex(c, "fact_recent", Facts.ALL.size(), 30));
        c.reply(Facts.intro(c.tamil(), RANDOM.nextInt(3)) + f.in(c.tamil()));
    }

    private void quote(Conversation c, boolean daily) {
        int idx;
        String lead;
        if (daily) {
            // Local day number, so the quote changes at local midnight (not 5:30 am in India).
            long now = System.currentTimeMillis();
            idx = Picker.daily(Quotes.ALL.size(), Math.floorDiv(now + java.util.TimeZone.getDefault().getOffset(now), 86_400_000L));
            lead = c.t("இன்றைய பொன்மொழி: ", "Here's the quote of the day: ");
        } else {
            idx = freshIndex(c, "quote_recent", Quotes.ALL.size(), 20);
            lead = c.t("ஒரு பொன்மொழி: ", "Here's one: ");
        }
        c.reply(lead + Quotes.ALL.get(idx).spoken(c.tamil()));
    }

    private void motivate(Conversation c) {
        Line l = Pep.MOTIVATION[freshIndex(c, "pep_recent", Pep.MOTIVATION.length, 6)];
        c.reply(l.in(c.tamil()));
    }

    private void mood(Conversation c, String mood) {
        Pep.MoodReply m = Pep.forMood(mood);
        Line l = m.lines[RANDOM.nextInt(m.lines.length)];
        c.ask(l.in(c.tamil()) + " " + m.offer.in(c.tamil()), reply -> {
            if (c.isYes(reply)) {
                switch (m.action) {
                    case STORY: tellStory(c, pickStory(c, false), c.tamil(), false); break;
                    case BEDTIME_STORY: tellStory(c, pickStory(c, true), c.tamil(), true); break;
                    case QUIZ: startQuiz(c, GameIntent.parse("quiz", false)); break;
                    case QUOTE: quote(c, false); break;
                    default: fact(c);
                }
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. எப்போது வேண்டுமானாலும் நான் இங்கே இருக்கிறேன்.", "Okay. I'm here whenever you need me."));
                return true;
            }
            return false;
        });
    }
}
