package com.example.voiceassistant.features.tamil;

import java.util.Random;

/**
 * Well-known traditional Tamil proverbs (pazhamozhi) and sayings from Avvaiyar's Aathichoodi and
 * Kondrai Vendhan, with a literal English rendering and the meaning in English and Tamil.
 */
public final class TamilProverbs {
    private TamilProverbs() {}

    public static final class Proverb {
        public final String tamil;
        public final String literal;
        public final String meaning;
        public final String meaningTamil;

        Proverb(String tamil, String literal, String meaning, String meaningTamil) {
            this.tamil = tamil;
            this.literal = literal;
            this.meaning = meaning;
            this.meaningTamil = meaningTamil;
        }
    }

    static final Proverb[] ALL = {
            p("ஆழம் தெரியாமல் காலை விடாதே.", "Don't put your foot in without knowing the depth.",
                    "Don't get into something before you understand it.", "ஒரு செயலை நன்கு புரிந்துகொள்ளாமல் இறங்கக் கூடாது."),
            p("ஆற்றில் போட்டாலும் அளந்து போடு.", "Even if you throw it into the river, measure it first.",
                    "Spend carefully, even when you are giving something away.", "எதைச் செலவு செய்தாலும் கணக்குப் பார்த்துச் செய்ய வேண்டும்."),
            p("இளங்கன்று பயமறியாது.", "A young calf knows no fear.",
                    "The young rush in boldly because they don't yet know the dangers.", "அனுபவம் இல்லாத இளமை ஆபத்தை அறியாமல் துணிந்துவிடும்."),
            p("கற்றது கைம்மண் அளவு, கல்லாதது உலகளவு.", "What we have learned is a handful of sand; what we haven't is the size of the world.",
                    "However much you know, stay humble; there is always far more to learn.", "எவ்வளவு கற்றாலும் கற்க வேண்டியது இன்னும் அதிகம், அதனால் அடக்கம் வேண்டும்."),
            p("சிறு துளி பெரு வெள்ளம்.", "Small drops make a great flood.",
                    "Small savings and small efforts add up to something big.", "சிறிய சேமிப்பும் சிறிய முயற்சியும் சேர்ந்து பெரிதாகும்."),
            p("அடி மேல் அடி வைத்தால் அம்மியும் நகரும்.", "Strike after strike, even the grinding stone moves.",
                    "Keep trying and even the hardest task will give way.", "விடாமுயற்சியால் கடினமான காரியமும் நடக்கும்."),
            p("எறும்பு ஊரக் கல்லும் தேயும்.", "Even a stone wears away when ants keep crawling over it.",
                    "Steady, persistent effort achieves what seems impossible.", "தொடர்ந்த சிறு முயற்சி பெரிய மாற்றத்தைக் கொண்டு வரும்."),
            p("ஆடத் தெரியாதவள் மேடை கோணல் என்றாளாம்.", "The woman who couldn't dance said the stage was crooked.",
                    "People who lack skill blame their tools or circumstances.", "திறமை இல்லாதவர்கள் மற்றவற்றின் மேல் பழி போடுவார்கள்."),
            p("கடுகு சிறுத்தாலும் காரம் குறையாது.", "The mustard seed may be small, but its heat is not.",
                    "Don't judge someone's strength or talent by their size.", "உருவத்தைப் பார்த்து ஒருவரின் திறமையை எடை போடக் கூடாது."),
            p("குரைக்கிற நாய் கடிக்காது.", "A barking dog doesn't bite.",
                    "People who make loud threats rarely act on them.", "அதிகம் மிரட்டுபவர்கள் பெரும்பாலும் எதுவும் செய்ய மாட்டார்கள்."),
            p("தன் கையே தனக்கு உதவி.", "Your own hand is your help.",
                    "Rely on yourself rather than waiting for others.", "மற்றவர்களை எதிர்பார்க்காமல் நம்மையே நம்ப வேண்டும்."),
            p("பேராசை பெரு நஷ்டம்.", "Great greed, great loss.",
                    "Greed ends in loss.", "அளவுக்கு மீறிய ஆசை பெரிய இழப்பில் முடியும்."),
            p("ஒற்றுமையே பலம்.", "Unity is strength.",
                    "Together we are strong.", "ஒன்றுபட்டு இருந்தால்தான் வலிமை."),
            p("பசி வந்தால் பத்தும் பறந்து போகும்.", "When hunger comes, all ten virtues fly away.",
                    "Hunger makes people forget their manners and principles.", "பசியில் மனிதன் தன் நற்பண்புகளையும் மறந்துவிடுவான்."),
            p("யானைக்கும் அடி சறுக்கும்.", "Even an elephant can slip.",
                    "Even the strongest or most skilled person can make a mistake.", "எவ்வளவு திறமைசாலியும் சில நேரம் தவறலாம்."),
            p("வீட்டைக் கட்டிப் பார், கல்யாணத்தைப் பண்ணிப் பார்.", "Try building a house; try arranging a wedding.",
                    "Both are far harder and costlier than they look.", "இவை இரண்டும் வெளியில் தெரிவதை விடப் பல மடங்கு கடினம்."),
            p("காற்றுள்ள போதே தூற்றிக்கொள்.", "Winnow the grain while the wind blows.",
                    "Make use of an opportunity while it lasts; make hay while the sun shines.", "வாய்ப்பு இருக்கும்போதே பயன்படுத்திக்கொள்ள வேண்டும்."),
            p("அகத்தின் அழகு முகத்தில் தெரியும்.", "The beauty of the heart shows on the face.",
                    "What you feel inside shows on your face.", "மனதில் இருப்பது முகத்தில் வெளிப்படும்."),
            p("இக்கரைக்கு அக்கரை பச்சை.", "From this bank, the other bank looks green.",
                    "The grass always looks greener on the other side.", "நம்மிடம் இல்லாதது எப்போதும் சிறந்ததாகத் தோன்றும்."),
            p("உப்பிட்டவரை உள்ளளவும் நினை.", "Remember the one who gave you salt as long as you live.",
                    "Never forget those who helped or fed you; be grateful.", "நமக்கு உதவியவரை வாழ்நாள் முழுதும் நன்றியுடன் நினைக்க வேண்டும்."),
            p("கெடுவான் கேடு நினைப்பான்.", "He who is heading for ruin plots harm to others.",
                    "Wishing harm on others brings ruin on yourself.", "பிறருக்குத் தீங்கு நினைப்பவனே கெட்டுப் போவான்."),
            p("தானத்தில் சிறந்தது நிதானம்.", "Better than any gift is composure.",
                    "Staying calm and measured is the greatest virtue.", "எல்லாவற்றிலும் நிதானமே சிறந்தது."),
            p("நிறைகுடம் தளும்பாது.", "A full pot doesn't splash.",
                    "Truly learned people are calm and don't show off; empty vessels make the most noise.", "உண்மையில் அறிவுள்ளவர்கள் ஆரவாரம் செய்ய மாட்டார்கள்."),
            p("பதறாத காரியம் சிதறாது.", "A task done without panic won't fall apart.",
                    "Work done calmly comes out right.", "பதற்றம் இல்லாமல் செய்யும் வேலை சரியாக முடியும்."),
            p("மின்னுவதெல்லாம் பொன்னல்ல.", "Not everything that glitters is gold.",
                    "Don't be fooled by appearances.", "வெளித்தோற்றத்தைப் பார்த்து ஏமாறக் கூடாது."),
            p("வருமுன் காப்போம்.", "Let us guard before it comes.",
                    "Prevention is better than cure.", "பிரச்சினை வருவதற்கு முன்பே தடுத்துக்கொள்ள வேண்டும்."),
            p("வெள்ளம் வருமுன் அணை போடு.", "Build the dam before the flood comes.",
                    "Plan ahead and prepare before trouble arrives.", "ஆபத்து வருவதற்கு முன்பே முன்னெச்சரிக்கை வேண்டும்."),
            p("அளவுக்கு மிஞ்சினால் அமிர்தமும் நஞ்சு.", "Even nectar becomes poison in excess.",
                    "Too much of anything, even a good thing, is harmful.", "எதுவும் அளவுக்கு மீறினால் தீங்குதான்."),
            p("கூழானாலும் குளித்துக் குடி, கந்தையானாலும் கசக்கிக் கட்டு.",
                    "Even if it's only porridge, bathe before you drink it; even if it's rags, wash them before you wear them.",
                    "Keep your cleanliness and dignity even when you are poor.", "ஏழ்மையிலும் சுத்தமும் சுயமரியாதையும் வேண்டும்."),
            p("சுவரை வைத்துத்தான் சித்திரம் வரைய முடியும்.", "You can only paint a picture if you have a wall.",
                    "Look after the foundation, like your health, first; everything else depends on it.", "உடல்நலம் போன்ற அடிப்படை இருந்தால்தான் மற்றவை சாத்தியம்."),
            p("பொறுத்தார் பூமி ஆள்வார்.", "The patient shall rule the earth.",
                    "Patience wins in the end.", "பொறுமை உள்ளவர்களே இறுதியில் வெற்றி பெறுவார்கள்."),
            p("மௌனம் கலக நாசம்.", "Silence destroys quarrels.",
                    "Staying quiet stops a fight from growing.", "அமைதியாக இருந்தால் சண்டை வளராது."),
            p("யாதும் ஊரே, யாவரும் கேளிர்.", "Every town is my town; everyone is my kin.",
                    "The whole world is one family. These are the words of the Sangam poet Kaniyan Poongundranar.", "உலகமே ஒரு குடும்பம் என்பது கணியன் பூங்குன்றனாரின் வாக்கு."),
            p("ஒரு பானை சோற்றுக்கு ஒரு சோறு பதம்.", "One grain tells you if the whole pot of rice is cooked.",
                    "A small sample shows the quality of the whole.", "ஒரு சிறு பகுதியே முழுமையின் தரத்தைக் காட்டும்."),
            p("கையில் வெண்ணெய் இருக்க நெய்க்கு அலைவானேன்?", "Why wander looking for ghee with butter in your hand?",
                    "Don't search far for what you already have.", "நம்மிடமே இருப்பதை வெளியே தேடி அலையக் கூடாது."),
            p("அன்னையும் பிதாவும் முன்னறி தெய்வம்.", "Mother and father are the first gods we know.",
                    "Honour your parents. A line from Avvaiyar's Kondrai Vendhan.", "பெற்றோரே நாம் முதலில் அறியும் தெய்வம் என்கிறார் ஔவையார்."),
            p("ஆலும் வேலும் பல்லுக்குறுதி, நாலும் இரண்டும் சொல்லுக்குறுதி.",
                    "Banyan and neem twigs make teeth strong; the four and the two make words strong.",
                    "Just as banyan and neem twigs keep teeth healthy, Naladiyar's quatrains and Thirukkural's couplets make your speech wise.",
                    "ஆல், வேல் குச்சிகள் பல்லுக்கு உறுதி; நாலடியாரும் திருக்குறளும் சொல்லுக்கு உறுதி."),
            p("எலி வளையானாலும் தனி வளை வேண்டும்.", "Even if it's a rat hole, it should be your own.",
                    "A small home of your own is better than a big shared one.", "சிறியதாக இருந்தாலும் சொந்த வீடே சிறந்தது."),
            p("ஓதாமல் ஒரு நாளும் இருக்க வேண்டாம்.", "Don't let a day pass without learning.",
                    "Learn something every day. From Avvaiyar's Kondrai Vendhan.", "தினமும் ஏதாவது கற்றுக்கொள்ள வேண்டும் என்கிறார் ஔவையார்."),
            p("கற்றோர்க்குச் சென்ற இடமெல்லாம் சிறப்பு.", "The learned are honoured wherever they go.",
                    "Education earns respect everywhere.", "கல்வி கற்றவருக்கு எங்கும் மதிப்பு உண்டு."),
            p("அறம் செய விரும்பு.", "Desire to do good.",
                    "Always want to do what is right. It is the very first line of Avvaiyar's Aathichoodi.", "நல்லதைச் செய்ய ஆசைப்படு என்பது ஆத்திசூடியின் முதல் வரி."),
            p("சேரிடம் அறிந்து சேர்.", "Know the place before you join it.",
                    "Choose your company carefully. From Avvaiyar's Aathichoodi.", "யாருடன் சேர்கிறோம் என்று அறிந்து சேர வேண்டும்."),
            p("முயற்சி உடையார் இகழ்ச்சி அடையார்.", "Those who strive never meet disgrace.",
                    "Hard workers are never put to shame.", "முயற்சி செய்பவர்கள் ஒருபோதும் அவமானப்பட மாட்டார்கள்."),
            p("ஊரோடு ஒத்து வாழ்.", "Live in harmony with your town.",
                    "Get along with the people around you. From Avvaiyar's Aathichoodi.", "சுற்றியுள்ளவர்களுடன் இணக்கமாக வாழ வேண்டும்."),
            p("பணம் பத்தும் செய்யும்.", "Money does all ten things.",
                    "Money can make almost anything happen, for good or bad.", "பணம் எதையும் செய்ய வைக்கும்."),
            p("தூங்குபவனை எழுப்பலாம், தூங்குவது போல் நடிப்பவனை எழுப்ப முடியாது.",
                    "You can wake a sleeping man, but not one who is pretending to sleep.",
                    "You can't convince someone who has decided not to listen.", "புரிந்தும் புரியாதது போல் நடிப்பவரைத் திருத்த முடியாது."),
            p("எண் சாண் உடம்புக்குச் சிரசே பிரதானம்.", "Of the eight-span body, the head is the most important.",
                    "The mind, or the leader, matters most.", "உடலில் தலை போல, எதிலும் முதன்மையானது ஒன்று உண்டு."),
            p("ஆபத்தில் உதவுபவனே உண்மையான நண்பன்.", "The one who helps in danger is the true friend.",
                    "A friend in need is a friend indeed.", "துன்பத்தில் உதவுபவனே உண்மையான நண்பன்."),
            p("நாய் வாலை நிமிர்த்த முடியாது.", "You can't straighten a dog's tail.",
                    "Some people never change their nature.", "சிலரின் இயல்பை மாற்றவே முடியாது."),
            p("ஆறிலும் சாவு, நூறிலும் சாவு.", "Death at six, death at a hundred.",
                    "Death comes to everyone sooner or later, so don't be afraid to act.", "சாவு எப்போதும் வரும், அதற்குப் பயந்து செயல்படாமல் இருக்கக் கூடாது."),
    };

    private static Proverb p(String tamil, String literal, String meaning, String meaningTamil) {
        return new Proverb(tamil, literal, meaning, meaningTamil);
    }

    private static int last = -1;

    /** A random proverb, never the same one twice in a row. */
    public static synchronized Proverb random(Random random) {
        int i;
        do {
            i = random.nextInt(ALL.length);
        } while (i == last && ALL.length > 1);
        last = i;
        return ALL[i];
    }

    public static int count() {
        return ALL.length;
    }
}
