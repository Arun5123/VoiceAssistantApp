package com.example.voiceassistant.features.learning;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Everyday Tamil words for "teach me a Tamil word": the Tamil script, how to say it in English
 * letters (so the English voice can pronounce it), the meaning and a one-line hint on using it.
 * The English words come from the dictionary's curated list instead. Pure Java.
 */
final class TamilWords {
    private TamilWords() {}

    static final class Word {
        final String script;
        final String roman;
        final String meaning;
        final String hint;

        Word(String script, String roman, String meaning, String hint) {
            this.script = script;
            this.roman = roman;
            this.meaning = meaning;
            this.hint = hint;
        }
    }

    private static final List<Word> WORDS = new ArrayList<>();

    private static void w(String script, String roman, String meaning, String hint) {
        WORDS.add(new Word(script, roman, meaning, hint));
    }

    static {
        w("நன்றி", "nandri", "thank you", "'Ungal udhavikku nandri' means thank you for your help.");
        w("வணக்கம்", "vanakkam", "hello, a respectful greeting", "Say it with folded hands when you meet someone.");
        w("மகிழ்ச்சி", "magizhchi", "happiness", "'Romba magizhchi' means I'm very happy.");
        w("அன்பு", "anbu", "love, affection", "'Anbu' is the love in a family or between friends.");
        w("நண்பன்", "nanban", "friend", "'En nanban' means my friend.");
        w("குடும்பம்", "kudumbam", "family", "'En kudumbam' means my family.");
        w("வீடு", "veedu", "house, home", "'Veettukku po' means go home.");
        w("தண்ணீர்", "thanneer", "water", "'Thanneer kudi' means drink water.");
        w("சாப்பாடு", "saappaadu", "meal, food", "'Saappaadu aachaa?' asks have you eaten?");
        w("நேரம்", "neram", "time", "'Neram aachu' means it's time, or it's getting late.");
        w("இன்று", "indru", "today", "'Indru' is today; 'naalai' is tomorrow.");
        w("நாளை", "naalai", "tomorrow", "'Naalai paarkalaam' means see you tomorrow.");
        w("நேற்று", "netru", "yesterday", "'Netru' is yesterday; 'indru' is today.");
        w("அழகு", "azhagu", "beauty", "'Romba azhagu' means very beautiful.");
        w("பொறுமை", "porumai", "patience", "'Porumaiyaa iru' means be patient.");
        w("உழைப்பு", "uzhaippu", "hard work", "'Uzhaippe uyarvu' means hard work lifts you up.");
        w("அறிவு", "arivu", "knowledge, wisdom", "'Arivu' is what you learn and understand.");
        w("கல்வி", "kalvi", "education", "'Kalvi' is learning; the Thirukkural has a whole chapter on it.");
        w("நம்பிக்கை", "nambikkai", "hope, trust, confidence", "'Nambikkai vai' means have faith.");
        w("மழை", "mazhai", "rain", "'Mazhai varudhu' means it's raining.");
        w("வெயில்", "veyil", "sunshine, the sun's heat", "'Romba veyil' means it's very hot and sunny.");
        w("காற்று", "kaatru", "wind, air", "'Kaatru adikkudhu' means the wind is blowing.");
        w("கடல்", "kadal", "sea", "'Kadal karai' means the seashore.");
        w("மலை", "malai", "mountain, hill", "'Malai' is a hill; 'maalai', with a long 'aa', means evening or a garland.");
        w("பசி", "pasi", "hunger", "'Pasikkudhu' means I'm hungry.");
        w("தூக்கம்", "thookkam", "sleep", "'Thookkam varudhu' means I'm feeling sleepy.");
        w("கனவு", "kanavu", "dream", "'Nalla kanavu' means a good dream.");
        w("வேலை", "velai", "work, job", "'Velaikku po' means go to work.");
        w("பணம்", "panam", "money", "'Panam' is money; 'kaasu' is the everyday word for cash.");
        w("உதவி", "udhavi", "help", "'Udhavi seyyungal' means please help.");
        w("மன்னிப்பு", "mannippu", "forgiveness, apology", "'Mannikkavum' means sorry, or excuse me.");
        w("சந்தோஷம்", "santhosham", "joy", "'Santhosham' is everyday joy, like magizhchi.");
        w("கோபம்", "kobam", "anger", "'Kobam vendaam' means don't be angry.");
        w("பயம்", "bayam", "fear", "'Bayappadaadhe' means don't be afraid.");
        w("வெற்றி", "vetri", "victory, success", "'Vetri nichayam' means success is certain.");
        w("முயற்சி", "muyarchi", "effort, attempt", "'Muyarchi thiruvinaiyaakkum': effort brings success, a Thirukkural line.");
        w("அமைதி", "amaidhi", "peace, calm", "'Amaidhiyaa iru' means stay calm.");
        w("உண்மை", "unmai", "truth", "'Unmai sollu' means tell the truth.");
        w("நினைவு", "ninaivu", "memory", "'Nalla ninaivugal' means good memories.");
        w("பயணம்", "payanam", "journey", "'Iniya payanam' means have a pleasant journey.");
        w("விரைவில்", "viraivil", "soon", "'Viraivil varugiren' means I'll come soon.");
        w("ஆரோக்கியம்", "aarokkiyam", "health", "'Aarokkiyamaa irunga' means stay healthy.");
    }

    static int size() {
        return WORDS.size();
    }

    static Word get(int index) {
        return WORDS.get(Math.floorMod(index, WORDS.size()));
    }

    static List<Word> all() {
        return Collections.unmodifiableList(WORDS);
    }
}
