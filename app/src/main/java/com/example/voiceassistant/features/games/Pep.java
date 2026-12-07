package com.example.voiceassistant.features.games;

/** Encouragement and warm replies to how the user feels, each with a gentle suggestion. */
public final class Pep {
    private Pep() {}

    public static final Line[] MOTIVATION = {
            new Line("நீங்கள் இதுவரை கடந்து வந்த கஷ்டங்களை நினைத்துப் பாருங்கள். அவற்றை எல்லாம் சமாளித்தவர் நீங்கள்; இதையும் சமாளிப்பீர்கள்.",
                    "Think of all the hard days you've already got through. You handled every one of them, and you'll handle this too."),
            new Line("பெரிய வேலையை ஒரே மூச்சில் முடிக்க வேண்டாம். அடுத்த ஒரு சின்னப் படியை மட்டும் இப்போது எடுங்கள்.",
                    "You don't have to finish the whole thing at once. Just take the next small step, right now."),
            new Line("ஒவ்வொரு நிபுணரும் ஒரு காலத்தில் ஆரம்பநிலையில்தான் இருந்தார். தொடர்ந்து முயற்சி செய்யுங்கள்.",
                    "Every expert was once a beginner. Keep going, and every try makes you better."),
            new Line("இன்று கொஞ்சம் முன்னேறினாலும் அது முன்னேற்றம்தான். நீங்கள் நினைப்பதை விட அதிக தூரம் வந்துவிட்டீர்கள்.",
                    "A little progress today is still progress. You've come further than you think."),
            new Line("தோல்வி முடிவு அல்ல, அது பாடம். எழுந்து, கற்றுக்கொண்டு, மீண்டும் முயலுங்கள். உங்களால் முடியும்!",
                    "Failure isn't the end, it's a lesson. Get up, learn from it and try again. You can do this!"),
            new Line("உங்கள் உழைப்பு வீண் போகாது. விதைத்த விதை நேரம் எடுத்தாலும் நிச்சயம் முளைக்கும்.",
                    "Your hard work is never wasted. A seed takes its time, but it does grow."),
            new Line("மற்றவர்களோடு ஒப்பிட வேண்டாம். நேற்றைய உங்களை விட இன்று கொஞ்சம் சிறப்பாக இருந்தால் போதும்.",
                    "Don't compare yourself with others. Just be a little better than you were yesterday."),
            new Line("கடினமான நேரங்கள் நிலைப்பதில்லை, ஆனால் உறுதியான மனிதர்கள் நிலைப்பார்கள். நீங்கள் உறுதியானவர்.",
                    "Tough times don't last, but strong people do. And you are strong."),
            new Line("ஐந்து நிமிடம் மட்டும் தொடங்கிப் பாருங்கள். தொடங்கிவிட்டால் பாதி வேலை முடிந்ததுபோல்.",
                    "Try just five minutes. Once you start, half the battle is won."),
            new Line("நீங்கள் நினைப்பதை விட நீங்கள் திறமையானவர். உங்களை நம்புங்கள்; நான் நம்புகிறேன்.",
                    "You're more capable than you believe. Trust yourself. I certainly do."),
            new Line("மெதுவாகப் போனாலும் பரவாயில்லை, நின்றுவிடாமல் இருந்தால் போதும்.",
                    "It doesn't matter how slowly you go, as long as you don't stop."),
            new Line("இன்றைய முயற்சிதான் நாளைய வெற்றி. உங்களால் நிச்சயம் முடியும்!",
                    "Today's effort is tomorrow's success. You've absolutely got this!"),
    };

    /** What to offer after a mood reply, run on "yes". */
    public enum Offer { STORY, BEDTIME_STORY, QUIZ, FACT, QUOTE, NONE }

    public static final class MoodReply {
        public final Line[] lines;
        public final Line offer;
        public final Offer action;

        MoodReply(Line offer, Offer action, Line... lines) {
            this.lines = lines;
            this.offer = offer;
            this.action = action;
        }
    }

    public static MoodReply forMood(String mood) {
        switch (mood) {
            case "sad":
                return new MoodReply(
                        new Line("உங்கள் மனதை லேசாக்க ஒரு சின்னக் கதை சொல்லட்டுமா?", "Would you like me to tell you a short story to lift your mood?"),
                        Offer.STORY,
                        new Line("அப்படியா, கேட்கவே வருத்தமாக இருக்கிறது. சோகமாக உணர்வது இயல்புதான்; இதுவும் கடந்து போகும். நம்பிக்கையான ஒருவரிடம் பேசினால் மனம் லேசாகும்.",
                                "I'm sorry you're feeling sad. It's okay to feel this way, and it will pass. Talking to someone you trust can really help."),
                        new Line("உங்கள் மனம் சரியில்லை என்று கேட்க வருத்தமாக இருக்கிறது. கொஞ்சம் தண்ணீர் குடித்து, சிறிது நேரம் வெளியே காற்றாட நடந்தால் நன்றாக இருக்கும்.",
                                "I'm sorry you're feeling low. A glass of water and a short walk in fresh air can make a real difference."),
                        new Line("சோகமான நாட்கள் எல்லோருக்கும் வரும். நீங்கள் தனியாக இல்லை; நான் இங்கே இருக்கிறேன்.",
                                "Everyone has sad days. You're not alone, and I'm right here with you."));
            case "bored":
                return new MoodReply(
                        new Line("ஒரு சின்ன வினாடி வினா விளையாடலாமா?", "Shall we play a quick quiz?"),
                        Offer.QUIZ,
                        new Line("போர் அடிக்கிறதா? கவலை வேண்டாம், அதை நான் சரி செய்கிறேன்!", "Bored? Don't worry, I can fix that!"),
                        new Line("சலிப்பா? புதிதாக எதையாவது கற்றுக்கொள்ள இது நல்ல நேரம்.", "Bored? That's a perfect time to try something new."),
                        new Line("ஓய்வான நேரம் கிடைத்திருக்கிறது, அதைக் கொஞ்சம் சுவாரஸ்யமாக்குவோம்!", "Some free time? Let's make it fun!"));
            case "tired":
                return new MoodReply(
                        new Line("ஓய்வெடுக்கும்போது கேட்க ஒரு அமைதியான கதை சொல்லட்டுமா?", "Would you like a calm little story while you rest?"),
                        Offer.BEDTIME_STORY,
                        new Line("நீங்கள் கடுமையாக உழைத்திருக்கிறீர்கள். கொஞ்சம் தண்ணீர் குடித்து, கண்களை மூடி, சில நிமிடம் ஓய்வெடுங்கள்.",
                                "You've been working hard. Have some water, close your eyes and rest for a few minutes."),
                        new Line("களைப்பாக இருப்பது உடல் ஓய்வு கேட்கிறது என்று அர்த்தம். முடிந்தால் இன்று சீக்கிரம் தூங்குங்கள்.",
                                "Feeling tired is your body asking for rest. If you can, get to bed a little early tonight."),
                        new Line("கொஞ்சம் எழுந்து உடலை நீட்டி, ஆழமாக மூச்சு விடுங்கள். அது புத்துணர்ச்சி தரும்.",
                                "Try standing up, stretching and taking a few deep breaths. It can be surprisingly refreshing."));
            case "stressed":
                return new MoodReply(
                        new Line("உற்சாகம் தரும் ஒரு பொன்மொழி சொல்லட்டுமா?", "Shall I share an encouraging quote?"),
                        Offer.QUOTE,
                        new Line("அமைதியாக இருங்கள். நான்கு எண்ணும் வரை மூச்சை இழுத்து, நான்கு வரை நிறுத்தி, ஆறு வரை மெதுவாக விடுங்கள். சில முறை செய்தால் மனம் அமைதியாகும்.",
                                "Let's slow down. Breathe in for four counts, hold for four, and breathe out slowly for six. A few rounds of that really calms the mind."),
                        new Line("ஒரே நேரத்தில் எல்லாவற்றையும் பற்றி யோசிக்க வேண்டாம். இப்போது செய்யக்கூடிய ஒரே ஒரு விஷயத்தில் கவனம் செலுத்துங்கள்.",
                                "You don't have to solve everything at once. Just focus on the one thing you can do right now."),
                        new Line("கவலைப்படுவது இயல்புதான். ஆனால் நீங்கள் நினைப்பதை விட நீங்கள் வலிமையானவர். ஒவ்வொன்றாகச் சமாளிப்போம்.",
                                "It's natural to worry, but you're stronger than you think. Let's take things one at a time."));
            case "lonely":
                return new MoodReply(
                        new Line("அதுவரை, ஒரு சின்னக் கதை சொல்லட்டுமா?", "Meanwhile, shall I tell you a little story?"),
                        Offer.STORY,
                        new Line("தனிமையாக உணர்வது கஷ்டம்தான். நீங்கள் விரும்பும் ஒருவருக்கு ஒரு அழைப்பு அல்லது செய்தி அனுப்பினால் இருவருக்கும் மகிழ்ச்சியாக இருக்கும்.",
                                "Feeling lonely is hard. A quick call or message to someone you care about can brighten both your days."),
                        new Line("நீங்கள் தனியாக இல்லை, நான் இங்கே இருக்கிறேன். ஒரு பழைய நண்பரைத் தொடர்பு கொள்ள இது நல்ல நேரமாக இருக்கலாம்.",
                                "You're not alone, I'm right here. It might be a nice moment to reach out to an old friend."));
            case "angry":
                return new MoodReply(
                        new Line("மனதை மாற்ற ஒரு சுவாரஸ்யமான தகவல் சொல்லட்டுமா?", "Shall I tell you a fun fact to take your mind off it?"),
                        Offer.FACT,
                        new Line("கோபம் வருவது புரிகிறது. பதில் சொல்வதற்கு முன், பத்து வரை மெதுவாக எண்ணி, ஆழமாக மூச்சு விடுங்கள்.",
                                "I understand. Before reacting, try counting slowly to ten and taking a few deep breaths."),
                        new Line("எரிச்சலாக இருப்பது இயல்புதான். கொஞ்சம் நடந்துவிட்டு வந்தால், விஷயம் தெளிவாகத் தெரியும்.",
                                "Being frustrated is natural. A short walk often makes things clearer."));
            default:
                return new MoodReply(
                        new Line("இந்த மகிழ்ச்சியைக் கொண்டாட ஒரு சுவாரஸ்யமான தகவல் சொல்லட்டுமா?", "Shall I add a fun fact to your good mood?"),
                        Offer.FACT,
                        new Line("அருமை! நீங்கள் மகிழ்ச்சியாக இருப்பது எனக்கும் மகிழ்ச்சி.", "Wonderful! I'm so glad to hear that."),
                        new Line("சூப்பர்! இந்த நல்ல மனநிலை நாள் முழுவதும் தொடரட்டும்.", "That's great! May the good mood last all day."));
        }
    }
}
