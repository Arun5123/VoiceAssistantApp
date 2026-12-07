package com.example.voiceassistant.features.games;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Short, well-known quotes with attributions we could source (no "internet Gandhi" misquotes). */
public final class Quotes {
    private Quotes() {}

    public static final class Quote {
        public final String en, whoEn, ta, whoTa;

        Quote(String en, String whoEn, String ta, String whoTa) {
            this.en = en;
            this.whoEn = whoEn;
            this.ta = ta;
            this.whoTa = whoTa;
        }

        public String spoken(boolean tamil) {
            return tamil ? ta + " என்றார் " + whoTa + "." : en + " That's " + whoEn + ".";
        }
    }

    public static final List<Quote> ALL = Collections.unmodifiableList(Arrays.asList(
            new Quote("The journey of a thousand miles begins with a single step.", "Lao Tzu",
                    "ஆயிரம் மைல் பயணமும் ஒரு அடியில்தான் தொடங்குகிறது,", "லாவோ சூ"),
            new Quote("The weak can never forgive. Forgiveness is the attribute of the strong.", "Mahatma Gandhi",
                    "பலவீனர்களால் ஒருபோதும் மன்னிக்க முடியாது; மன்னிப்பு பலசாலிகளின் குணம்,", "மகாத்மா காந்தி"),
            new Quote("Strength does not come from physical capacity. It comes from an indomitable will.", "Mahatma Gandhi",
                    "பலம் உடல் வலிமையிலிருந்து வருவதில்லை; அது தளராத மன உறுதியிலிருந்து வருகிறது,", "மகாத்மா காந்தி"),
            new Quote("Arise, awake, and stop not till the goal is reached.", "Swami Vivekananda",
                    "எழுமின், விழிமின், குறிக்கோளை அடையும் வரை நில்லாமல் செல்மின்,", "சுவாமி விவேகானந்தர்"),
            new Quote("If you want to shine like a sun, first burn like a sun.", "A. P. J. Abdul Kalam",
                    "சூரியனைப் போல் பிரகாசிக்க வேண்டுமென்றால், முதலில் சூரியனைப் போல் எரிய வேண்டும்,", "டாக்டர் அப்துல் கலாம்"),
            new Quote("Dream, dream, dream. Dreams transform into thoughts, and thoughts result in action.", "A. P. J. Abdul Kalam",
                    "கனவு காணுங்கள்; கனவுகள் எண்ணங்களாக மாறும், எண்ணங்கள் செயல்களாக மாறும்,", "டாக்டர் அப்துல் கலாம்"),
            new Quote("Imagination is more important than knowledge.", "Albert Einstein",
                    "அறிவை விடக் கற்பனை முக்கியமானது,", "ஆல்பர்ட் ஐன்ஸ்டீன்"),
            new Quote("Life is like riding a bicycle. To keep your balance, you must keep moving.", "Albert Einstein",
                    "வாழ்க்கை சைக்கிள் ஓட்டுவது போன்றது; சமநிலையில் இருக்க, தொடர்ந்து நகர்ந்துகொண்டே இருக்க வேண்டும்,", "ஆல்பர்ட் ஐன்ஸ்டீன்"),
            new Quote("Knowledge is power.", "Francis Bacon", "அறிவே ஆற்றல்,", "பிரான்சிஸ் பேகன்"),
            new Quote("The only thing we have to fear is fear itself.", "Franklin D. Roosevelt",
                    "நாம் அஞ்ச வேண்டியது அச்சத்தை மட்டுமே,", "ஃபிராங்க்ளின் ரூஸ்வெல்ட்"),
            new Quote("I think, therefore I am.", "René Descartes", "நான் சிந்திக்கிறேன், ஆகவே நான் இருக்கிறேன்,", "ரெனே டெகார்ட்"),
            new Quote("The unexamined life is not worth living.", "Socrates",
                    "ஆராய்ந்து பார்க்காத வாழ்க்கை வாழத் தகுதியற்றது,", "சாக்ரடீஸ்"),
            new Quote("Every place is my home, and everyone is my kin. Yaadhum oore, yaavarum kelir.", "Kaniyan Poongundranar",
                    "யாதும் ஊரே, யாவரும் கேளிர்,", "கணியன் பூங்குன்றனார்"),
            new Quote("Learning is the true wealth that never perishes; all other things are not real wealth.", "Thiruvalluvar",
                    "கேடில் விழுச்செல்வம் கல்வி ஒருவற்கு, மாடல்ல மற்றை யவை,", "திருவள்ளுவர்"),
            new Quote("Learn thoroughly what is worth learning, and then live by it.", "Thiruvalluvar",
                    "கற்க கசடறக் கற்பவை, கற்றபின் நிற்க அதற்குத் தக,", "திருவள்ளுவர்"),
            new Quote("What we have learned is a handful of sand; what we have not learned is the size of the world.", "Avvaiyar",
                    "கற்றது கைம்மண் அளவு, கல்லாதது உலகளவு,", "ஔவையார்"),
            new Quote("That's one small step for man, one giant leap for mankind.", "Neil Armstrong",
                    "இது மனிதனுக்கு ஒரு சிறிய அடி, மனித குலத்துக்கு ஒரு மாபெரும் பாய்ச்சல்,", "நீல் ஆம்ஸ்ட்ராங்"),
            new Quote("Ask not what your country can do for you; ask what you can do for your country.", "John F. Kennedy",
                    "நாடு உனக்கு என்ன செய்தது என்று கேட்காதே; நீ நாட்டுக்கு என்ன செய்தாய் என்று கேள்,", "ஜான் எஃப். கென்னடி"),
            new Quote("Darkness cannot drive out darkness; only light can do that. Hate cannot drive out hate; only love can do that.",
                    "Martin Luther King Junior",
                    "இருளை இருளால் விரட்ட முடியாது, ஒளியால்தான் முடியும்; வெறுப்பை வெறுப்பால் விரட்ட முடியாது, அன்பால்தான் முடியும்,",
                    "மார்ட்டின் லூதர் கிங்"),
            new Quote("Where the mind is without fear and the head is held high.", "Rabindranath Tagore",
                    "மனம் அச்சமின்றி இருக்கும் இடத்தில், தலை நிமிர்ந்து நிற்கும் இடத்தில்,", "ரவீந்திரநாத் தாகூர்"),
            new Quote("Be not afraid of greatness. Some are born great, some achieve greatness, and some have greatness thrust upon them.",
                    "William Shakespeare",
                    "மேன்மையைக் கண்டு அஞ்சாதே; சிலர் பிறவியிலேயே பெரியவர்கள், சிலர் உழைத்துப் பெருமை அடைகிறார்கள், சிலருக்குப் பெருமை தேடி வருகிறது,",
                    "வில்லியம் ஷேக்ஸ்பியர்"),
            new Quote("The best way to predict the future is to invent it.", "Alan Kay",
                    "எதிர்காலத்தைக் கணிக்கச் சிறந்த வழி, அதை நாமே உருவாக்குவதுதான்,", "ஆலன் கே"),
            new Quote("Stay hungry, stay foolish.", "Steve Jobs", "பசியோடு இரு, பேதையாக இரு,", "ஸ்டீவ் ஜாப்ஸ்"),
            new Quote("Education is the most powerful weapon which you can use to change the world.", "Nelson Mandela",
                    "உலகை மாற்றப் பயன்படுத்தக்கூடிய மிகச் சக்திவாய்ந்த ஆயுதம் கல்வியே,", "நெல்சன் மண்டேலா"),
            new Quote("You have a right to your actions, but never to the fruits of your actions.", "the Bhagavad Gita",
                    "கடமையைச் செய், பலனை எதிர்பாராதே,", "பகவத் கீதை"),
            new Quote("If I have seen further, it is by standing on the shoulders of giants.", "Isaac Newton",
                    "நான் மேலும் தொலைவு பார்த்திருந்தால், அது மாமனிதர்களின் தோள்களின் மேல் நின்றதால்தான்,", "ஐசக் நியூட்டன்"),
            new Quote("Hard work beats talent when talent doesn't work hard.", "Tim Notke",
                    "திறமை உழைக்காதபோது, உழைப்பு திறமையை வென்றுவிடும்,", "டிம் நோட்கே"),
            new Quote("Not everything that is faced can be changed, but nothing can be changed until it is faced.", "James Baldwin",
                    "எதிர்கொள்ளும் எல்லாவற்றையும் மாற்ற முடியாது; ஆனால் எதிர்கொள்ளாத எதையும் மாற்றவே முடியாது,", "ஜேம்ஸ் பால்ட்வின்"),
            new Quote("Well done is better than well said.", "Benjamin Franklin",
                    "நன்றாகச் சொல்வதை விட நன்றாகச் செய்வது மேல்,", "பெஞ்சமின் ஃபிராங்க்ளின்"),
            new Quote("Early to bed and early to rise makes a man healthy, wealthy and wise.", "Benjamin Franklin",
                    "சீக்கிரம் தூங்கி சீக்கிரம் எழுபவன் ஆரோக்கியமும் செல்வமும் அறிவும் பெறுவான்,", "பெஞ்சமின் ஃபிராங்க்ளின்"),
            new Quote("Do what you can, with what you have, where you are.", "Theodore Roosevelt",
                    "இருக்கும் இடத்தில், இருப்பதைக் கொண்டு, உங்களால் முடிந்ததைச் செய்யுங்கள்,", "தியோடர் ரூஸ்வெல்ட்"),
            new Quote("You must not lose faith in humanity. Humanity is an ocean; if a few drops of the ocean are dirty, the ocean does not become dirty.",
                    "Mahatma Gandhi",
                    "மனிதத்தின் மீது நம்பிக்கை இழக்காதீர்கள்; மனிதம் ஒரு பெருங்கடல், சில துளிகள் அழுக்காக இருந்தால் கடல் முழுதும் அழுக்காகிவிடாது,",
                    "மகாத்மா காந்தி"),
            new Quote("Whether you think you can, or you think you can't, you're right.", "Henry Ford",
                    "உங்களால் முடியும் என்று நினைத்தாலும், முடியாது என்று நினைத்தாலும், நீங்கள் நினைப்பதே சரி,", "ஹென்றி ஃபோர்டு")
    ));
}
