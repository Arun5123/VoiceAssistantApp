package com.example.voiceassistant.features.language;

import java.util.ArrayList;
import java.util.List;

/** A curated list of useful English words with simple meanings, Tamil meanings and examples. Pure Java. */
public final class WordOfTheDay {
    public static final class Word {
        public final String word;
        public final String partOfSpeech;
        public final String meaning;
        public final String tamil;
        public final String example;

        Word(String word, String partOfSpeech, String meaning, String tamil, String example) {
            this.word = word;
            this.partOfSpeech = partOfSpeech;
            this.meaning = meaning;
            this.tamil = tamil;
            this.example = example;
        }
    }

    static final List<Word> WORDS = new ArrayList<>();

    private static void w(String word, String pos, String meaning, String tamil, String example) {
        WORDS.add(new Word(word, pos, meaning, tamil, example));
    }

    static {
        w("diligent", "adjective", "hard-working and careful", "விடாமுயற்சியுடன் கவனமாக உழைக்கும்", "She is a diligent student who never misses a class.");
        w("punctual", "adjective", "arriving or doing things exactly on time", "சரியான நேரத்தைக் கடைப்பிடிக்கும்", "Please be punctual for the meeting at ten.");
        w("grateful", "adjective", "feeling thankful", "நன்றியுள்ள", "I am grateful for your help.");
        w("generous", "adjective", "happy to give more than is expected", "தாராள மனமுள்ள", "My grandfather is very generous with his time.");
        w("humble", "adjective", "not proud; modest about yourself", "அடக்கமான", "Despite his success, he stayed humble.");
        w("resilient", "adjective", "able to recover quickly from difficulties", "சிரமங்களிலிருந்து விரைவாக மீண்டு வரும்", "Farmers here are resilient and bounce back after every drought.");
        w("curious", "adjective", "eager to know or learn something", "அறிய ஆர்வமுள்ள", "Children are naturally curious about everything.");
        w("eloquent", "adjective", "able to speak or write clearly and powerfully", "சொல்வன்மை மிக்க", "The leader gave an eloquent speech.");
        w("candid", "adjective", "honest and direct", "வெளிப்படையான", "Thank you for your candid feedback.");
        w("meticulous", "adjective", "very careful about every small detail", "நுணுக்கமாகக் கவனிக்கும்", "He keeps meticulous records of his expenses.");
        w("frugal", "adjective", "careful not to waste money", "சிக்கனமான", "A frugal family saves a little every month.");
        w("optimistic", "adjective", "hopeful that things will turn out well", "நம்பிக்கையுள்ள", "We are optimistic about the results.");
        w("versatile", "adjective", "able to do many different things well", "பல்துறைத் திறமையுள்ள", "Rice is a versatile food used in many dishes.");
        w("vivid", "adjective", "very bright, clear and detailed", "தெளிவான, உயிரோட்டமான", "I have vivid memories of my village.");
        w("tedious", "adjective", "long, slow and boring", "சலிப்பூட்டும்", "Filling the form by hand was tedious.");
        w("obvious", "adjective", "easy to see or understand", "வெளிப்படையாகத் தெரியும்", "The answer was obvious once he explained it.");
        w("reluctant", "adjective", "not willing to do something", "தயக்கமுள்ள", "He was reluctant to leave his hometown.");
        w("feasible", "adjective", "possible and practical to do", "செய்யக்கூடிய", "Is it feasible to finish the work by Friday?");
        w("essential", "adjective", "absolutely necessary", "அத்தியாவசியமான", "Water is essential for life.");
        w("adequate", "adjective", "enough for a purpose", "போதுமான", "Make sure you get adequate sleep.");
        w("abundant", "adjective", "existing in large amounts", "ஏராளமான", "Kerala has abundant rainfall.");
        w("authentic", "adjective", "real and genuine, not a copy", "உண்மையான, அசலான", "This restaurant serves authentic Chettinad food.");
        w("ambitious", "adjective", "having a strong wish to succeed", "லட்சியம் கொண்ட", "She is ambitious and wants to start her own company.");
        w("cautious", "adjective", "careful to avoid danger or mistakes", "எச்சரிக்கையான", "Be cautious while driving in the rain.");
        w("courteous", "adjective", "polite and respectful", "மரியாதையான", "The hotel staff were very courteous.");
        w("efficient", "adjective", "working well without wasting time or energy", "திறமையாகச் செயல்படும்", "LED bulbs are more efficient than old bulbs.");
        w("inevitable", "adjective", "certain to happen; cannot be avoided", "தவிர்க்க முடியாத", "Change is inevitable.");
        w("profound", "adjective", "very deep or great", "ஆழமான", "Thiruvalluvar's words have a profound meaning.");
        w("spontaneous", "adjective", "done suddenly without planning", "திட்டமிடாமல் உடனே நிகழும்", "We took a spontaneous trip to Pondicherry.");
        w("transparent", "adjective", "clear and easy to see through or understand", "வெளிப்படையான", "The company is transparent about its prices.");
        w("persevere", "verb", "to keep trying even when it is difficult", "விடாமுயற்சியுடன் தொடர்வது", "If you persevere, you will pass the exam.");
        w("procrastinate", "verb", "to keep delaying something you should do", "செய்ய வேண்டியதைத் தள்ளிப்போடுவது", "Don't procrastinate; pay the bill today.");
        w("appreciate", "verb", "to value something or be thankful for it", "பாராட்டுவது, மதிப்பது", "I really appreciate your patience.");
        w("encourage", "verb", "to give someone support and confidence", "ஊக்கப்படுத்துவது", "Teachers should encourage students to ask questions.");
        w("anticipate", "verb", "to expect something and prepare for it", "முன்கூட்டியே எதிர்பார்ப்பது", "We anticipate heavy traffic during the festival.");
        w("clarify", "verb", "to make something clearer", "தெளிவுபடுத்துவது", "Could you clarify what you mean?");
        w("collaborate", "verb", "to work together with others", "இணைந்து பணியாற்றுவது", "The two teams collaborated on the project.");
        w("contemplate", "verb", "to think about something carefully", "ஆழ்ந்து சிந்திப்பது", "He sat by the sea to contemplate his future.");
        w("emphasize", "verb", "to show that something is very important", "வலியுறுத்துவது", "The doctor emphasized the need for exercise.");
        w("enhance", "verb", "to improve the quality of something", "மேம்படுத்துவது", "Spices enhance the taste of food.");
        w("hesitate", "verb", "to pause before doing something because you are unsure", "தயங்குவது", "Don't hesitate to call me if you need help.");
        w("improvise", "verb", "to make or do something without preparation, using what you have", "கையில் உள்ளதை வைத்துச் சமாளிப்பது", "We forgot the stand, so we improvised with books.");
        w("negotiate", "verb", "to discuss something to reach an agreement", "பேச்சுவார்த்தை நடத்துவது", "He negotiated a better price for the car.");
        w("prioritize", "verb", "to decide what is most important and do it first", "முன்னுரிமை அளிப்பது", "Prioritize your health over work.");
        w("reconcile", "verb", "to become friends again after a disagreement", "சமரசம் செய்வது", "The brothers reconciled after many years.");
        w("thrive", "verb", "to grow and do very well", "செழித்து வளர்வது", "Jasmine plants thrive in warm weather.");
        w("acknowledge", "verb", "to accept or admit that something is true", "ஒப்புக்கொள்வது", "She acknowledged her mistake.");
        w("empathy", "noun", "the ability to understand and share another person's feelings", "பிறர் உணர்வைப் புரிந்துகொள்ளும் தன்மை", "A good doctor shows empathy for patients.");
        w("integrity", "noun", "the quality of being honest and having strong morals", "நேர்மை", "He is a man of integrity.");
        w("patience", "noun", "the ability to wait calmly without getting upset", "பொறுமை", "Learning a new language needs patience.");
        w("gratitude", "noun", "the feeling of being thankful", "நன்றியுணர்வு", "She expressed her gratitude to the nurses.");
        w("opportunity", "noun", "a good chance to do something", "வாய்ப்பு", "This job is a great opportunity.");
        w("perspective", "noun", "a way of thinking about something", "கண்ணோட்டம்", "Travel gives you a new perspective.");
        w("milestone", "noun", "an important event or stage in progress", "முக்கிய மைல்கல்", "Buying a house is a big milestone.");
        w("dilemma", "noun", "a situation where you must choose between two difficult options", "இக்கட்டான நிலை", "I'm in a dilemma about which job to accept.");
        w("nostalgia", "noun", "a happy and sad feeling when thinking about the past", "பழைய நினைவுகளின் ஏக்கம்", "Old Ilaiyaraaja songs fill me with nostalgia.");
        w("serendipity", "noun", "finding something good by chance", "எதிர்பாராமல் கிடைக்கும் நல்ல அதிர்ஷ்டம்", "Meeting my old friend at the station was pure serendipity.");
        w("consensus", "noun", "an agreement among everyone in a group", "ஒருமித்த கருத்து", "The family reached a consensus on the wedding date.");
        w("hospitality", "noun", "friendly and generous treatment of guests", "விருந்தோம்பல்", "Tamil Nadu is known for its hospitality.");
        w("initiative", "noun", "the ability to act on your own without being told", "சுயமாகச் செயல்படும் முனைப்பு", "She took the initiative to clean the street.");
        w("legacy", "noun", "something handed down from the past", "பாரம்பரியம், மரபு", "The temple is a legacy of the Chola kings.");
        w("routine", "noun", "the usual way you do things every day", "வழக்கமான நடைமுறை", "A morning walk is part of my routine.");
        w("solitude", "noun", "the state of being alone, often peacefully", "தனிமை", "He enjoys the solitude of early mornings.");
        w("benefit", "noun", "a helpful or good effect", "நன்மை", "Yoga has many health benefits.");
        w("deadline", "noun", "the latest time by which something must be done", "இறுதிக் காலக்கெடு", "The deadline for the tax return is next week.");
        w("gradually", "adverb", "slowly, little by little", "படிப்படியாக", "The pain gradually went away.");
        w("eventually", "adverb", "in the end, after a long time", "இறுதியில்", "Eventually, the bus arrived.");
        w("precisely", "adverb", "exactly", "துல்லியமாக", "The train left at precisely six o'clock.");
        w("genuinely", "adverb", "truly and sincerely", "உண்மையாகவே", "I am genuinely happy for you.");
    }

    private WordOfTheDay() {}

    /** Same word all day; {@code epochDay} is LocalDate.toEpochDay(). Steps by a prime so neighbours differ. */
    public static Word forDay(long epochDay) {
        int n = WORDS.size();
        int i = (int) Math.floorMod(epochDay * 7L, (long) n);
        return WORDS.get(i);
    }

    /** Another word for "teach me a new word" (seeded so tests are deterministic). */
    public static Word random(long seed) {
        return WORDS.get((int) Math.floorMod(seed, (long) WORDS.size()));
    }

    public static int size() {
        return WORDS.size();
    }

    /** English reply; {@code intro} is "Today's word is" or "Here's a new word". */
    public static String english(Word w, String intro) {
        return intro + " '" + w.word + "', " + DictionaryText.withArticle(w.partOfSpeech) + " meaning " + w.meaning
                + ". For example: " + w.example;
    }

    /** Tamil reply keeps the English word and example (it's an English lesson) and adds the Tamil meaning. */
    public static String tamil(Word w, String intro) {
        return intro + " '" + w.word + "'. தமிழில் பொருள்: " + w.tamil + ". ஆங்கிலத்தில்: " + w.meaning
                + ". உதாரணம்: " + w.example;
    }
}
