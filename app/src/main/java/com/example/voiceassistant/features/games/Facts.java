package com.example.voiceassistant.features.games;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Fun facts that are well established (no disputed "facts" such as hot water freezing faster). */
public final class Facts {
    private Facts() {}

    private static Line f(String en, String ta) {
        return new Line(ta, en);
    }

    public static final List<Line> ALL = Collections.unmodifiableList(Arrays.asList(
            f("An octopus has three hearts and blue blood.", "ஆக்டோபஸுக்கு மூன்று இதயங்களும் நீல நிற இரத்தமும் உண்டு."),
            f("A day on Venus is longer than its year. Venus takes about 243 Earth days to spin once, but only 225 days to go around the Sun.",
                    "வெள்ளிக் கோளில் ஒரு நாள் அதன் ஒரு ஆண்டை விட நீளமானது. அது ஒரு முறை சுழல சுமார் 243 பூமி நாட்கள் ஆகும், ஆனால் சூரியனைச் சுற்ற 225 நாட்களே ஆகும்."),
            f("Botanically, a banana is a berry, but a strawberry is not.", "தாவரவியல்படி வாழைப்பழம் ஒரு பெர்ரி வகை, ஆனால் ஸ்ட்ராபெர்ரி பெர்ரி அல்ல."),
            f("Sharks have existed for longer than trees. Sharks appeared more than 400 million years ago, before the first trees.",
                    "மரங்கள் தோன்றுவதற்கு முன்பே சுறாக்கள் இருந்தன. சுறாக்கள் 40 கோடி ஆண்டுகளுக்கும் முன்பே தோன்றின."),
            f("Sunlight takes about eight minutes and twenty seconds to reach the Earth.", "சூரிய ஒளி பூமியை வந்தடைய சுமார் எட்டு நிமிடம் இருபது வினாடிகள் ஆகும்."),
            f("The Eiffel Tower can grow about 15 centimetres taller in summer, because iron expands in the heat.",
                    "கோடையில் ஈஃபிள் கோபுரம் சுமார் 15 சென்டிமீட்டர் உயரமாகும்; வெப்பத்தில் இரும்பு விரிவடைவதே காரணம்."),
            f("An ostrich's eye is bigger than its brain.", "நெருப்புக்கோழியின் கண், அதன் மூளையை விடப் பெரியது."),
            f("Butterflies taste with their feet.", "வண்ணத்துப்பூச்சிகள் தங்கள் கால்களால் சுவை அறிகின்றன."),
            f("The blue whale is the largest animal known to have ever lived, bigger than any dinosaur.",
                    "இதுவரை வாழ்ந்த விலங்குகளிலேயே மிகப் பெரியது நீலத் திமிங்கிலம்; எந்த டைனோசரை விடவும் பெரியது."),
            f("Jupiter spins faster than any other planet. A day there lasts less than ten hours.",
                    "வியாழன் மற்ற எல்லாக் கோள்களை விடவும் வேகமாகச் சுழல்கிறது. அங்கே ஒரு நாள் பத்து மணி நேரத்துக்கும் குறைவு."),
            f("A group of flamingos is called a flamboyance.", "பூநாரைகளின் கூட்டத்தை ஆங்கிலத்தில் ஃபிளாம்பாயன்ஸ் என்று அழைக்கிறார்கள்."),
            f("Ice floats because water expands when it freezes, so ice is lighter than the same amount of water.",
                    "நீர் உறையும்போது விரிவடைவதால், பனிக்கட்டி தண்ணீரை விட லேசாகி மிதக்கிறது."),
            f("Venus is the hottest planet, even though Mercury is closer to the Sun. Its thick clouds trap the heat.",
                    "புதன் சூரியனுக்கு அருகில் இருந்தாலும், மிகவும் வெப்பமான கோள் வெள்ளிதான். அதன் அடர்த்தியான மேகங்கள் வெப்பத்தைச் சிறைப்பிடிக்கின்றன."),
            f("Babies are born with about 300 bones. Many fuse together, so adults have 206.",
                    "குழந்தைகள் சுமார் 300 எலும்புகளுடன் பிறக்கின்றன. பல எலும்புகள் ஒன்றாக இணைவதால், பெரியவர்களுக்கு 206 எலும்புகள்தான்."),
            f("The Great Wall of China cannot be seen from the Moon with the naked eye.", "சீனப் பெருஞ்சுவரை நிலவிலிருந்து வெறும் கண்ணால் பார்க்க முடியாது."),
            f("A bolt of lightning is about five times hotter than the surface of the Sun.", "ஒரு மின்னல், சூரியனின் மேற்பரப்பை விட சுமார் ஐந்து மடங்கு வெப்பமானது."),
            f("Sound travels about four times faster in water than in air.", "காற்றை விட தண்ணீரில் ஒலி சுமார் நான்கு மடங்கு வேகமாகப் பயணிக்கிறது."),
            f("Koalas can sleep up to 20 hours a day.", "கோலா கரடிகள் ஒரு நாளில் 20 மணி நேரம் வரை தூங்கும்."),
            f("Mount Everest grows a few millimetres taller every year, as the Indian plate keeps pushing into Asia.",
                    "இந்தியத் தட்டு ஆசியாவை நோக்கித் தள்ளிக்கொண்டே இருப்பதால், எவரெஸ்ட் சிகரம் ஆண்டுதோறும் சில மில்லிமீட்டர் உயர்கிறது."),
            f("The Pacific Ocean is larger than all the land on Earth put together.", "பூமியின் எல்லா நிலப்பரப்பையும் சேர்த்தாலும், பசிபிக் பெருங்கடல் அதை விடப் பெரியது."),
            f("An adult human body holds about five litres of blood.", "ஒரு வளர்ந்த மனித உடலில் சுமார் ஐந்து லிட்டர் இரத்தம் உள்ளது."),
            f("Hummingbirds can fly backwards.", "ஹம்மிங் பறவைகளால் பின்னோக்கியும் பறக்க முடியும்."),
            f("The Brihadeeswarar Temple in Thanjavur was completed in 1010, more than a thousand years ago, by Raja Raja Chola the first.",
                    "தஞ்சை பெரிய கோயில் 1010 ஆம் ஆண்டில், ஆயிரம் ஆண்டுகளுக்கு முன்பே, முதலாம் ராஜராஜ சோழனால் கட்டி முடிக்கப்பட்டது."),
            f("Tamil is one of the oldest living languages in the world, with literature more than two thousand years old.",
                    "உலகின் மிகப் பழமையான வாழும் மொழிகளில் தமிழும் ஒன்று; இரண்டாயிரம் ஆண்டுகளுக்கும் மேலான இலக்கியம் தமிழில் உண்டு."),
            f("Owls cannot move their eyes, so they turn their heads, up to about 270 degrees.",
                    "ஆந்தைகளால் கண்களை அசைக்க முடியாது; அதனால் தலையையே சுமார் 270 டிகிரி வரை திருப்புகின்றன."),
            f("A starfish has no brain.", "நட்சத்திர மீனுக்கு மூளையே இல்லை."),
            f("Saturn is less dense than water. In a big enough bathtub, it would float!",
                    "சனிக் கோளின் அடர்த்தி தண்ணீரை விடக் குறைவு. போதுமான பெரிய தொட்டி இருந்தால் அது மிதக்கும்!"),
            f("India has the largest postal network in the world, with over one and a half lakh post offices.",
                    "உலகிலேயே மிகப் பெரிய அஞ்சல் வலையமைப்பு இந்தியாவில்தான்; ஒன்றரை லட்சத்துக்கும் மேற்பட்ட தபால் நிலையங்கள் உள்ளன."),
            f("Chess began in India, as a game called chaturanga, around 1,500 years ago.",
                    "சதுரங்கம் சுமார் 1,500 ஆண்டுகளுக்கு முன்பு இந்தியாவில் சதுரங்க என்ற பெயரில் தோன்றியது."),
            f("Zero as a number with its own rules was described by the Indian mathematician Brahmagupta in 628 CE.",
                    "பூஜ்ஜியத்தை ஒரு எண்ணாகக் கொண்டு, அதற்கான விதிகளை கி.பி. 628 இல் இந்தியக் கணிதவியலாளர் பிரம்மகுப்தர் விளக்கினார்."),
            f("A teaspoon of material from a neutron star would weigh about a billion tonnes.",
                    "ஒரு நியூட்ரான் நட்சத்திரத்தின் ஒரு தேக்கரண்டி பொருள் சுமார் நூறு கோடி டன் எடை இருக்கும்."),
            f("Adult elephants cannot jump. Their heavy bodies and leg bones aren't built for it.", "வளர்ந்த யானைகளால் குதிக்க முடியாது; அவற்றின் கனமான உடலும் கால் எலும்புகளும் அதற்கு ஏற்றவை அல்ல."),
            f("The Moon moves about 3.8 centimetres farther away from the Earth every year.",
                    "நிலவு ஒவ்வொரு ஆண்டும் பூமியிலிருந்து சுமார் 3.8 சென்டிமீட்டர் விலகிச் செல்கிறது."),
            f("Bees visit around two million flowers to make about half a kilo of honey.",
                    "சுமார் அரை கிலோ தேன் தயாரிக்க, தேனீக்கள் சுமார் இருபது லட்சம் பூக்களுக்குச் செல்கின்றன."),
            f("A polar bear's skin is black, and its fur is actually see-through, not white.",
                    "துருவக் கரடியின் தோல் கறுப்பு; அதன் முடி உண்மையில் வெள்ளை அல்ல, ஒளி ஊடுருவும் தன்மை கொண்டது."),
            f("The Sun holds about 99.8 percent of all the mass in our solar system.",
                    "நம் சூரியக் குடும்பத்தின் மொத்த நிறையில் சுமார் 99.8 சதவீதம் சூரியனிடமே உள்ளது."),
            f("A cheetah can sprint at over 100 kilometres an hour, but only for a few hundred metres.",
                    "சிறுத்தை மணிக்கு 100 கிலோமீட்டருக்கும் மேல் ஓடும், ஆனால் சில நூறு மீட்டர் தூரம் மட்டுமே."),
            f("The Indian Ocean is the only ocean named after a country.", "ஒரு நாட்டின் பெயரைக் கொண்ட ஒரே பெருங்கடல் இந்தியப் பெருங்கடல்தான்."),
            f("There are more possible games of chess than there are atoms in the observable universe.",
                    "கவனிக்கக்கூடிய பிரபஞ்சத்தில் உள்ள அணுக்களை விட, சதுரங்கத்தில் சாத்தியமான ஆட்டங்கள் அதிகம்."),
            f("At Kanyakumari you can watch the sun rise and set over the sea from the same place.",
                    "கன்னியாகுமரியில் ஒரே இடத்திலிருந்து கடலில் சூரிய உதயத்தையும் அஸ்தமனத்தையும் பார்க்கலாம்."),
            f("Honey can last for thousands of years without spoiling, if it is sealed well.",
                    "நன்றாக மூடி வைத்தால், தேன் ஆயிரக்கணக்கான ஆண்டுகள் கெடாமல் இருக்கும்."),
            f("Your stomach makes a fresh lining every few days, so its own acid doesn't digest it.",
                    "வயிற்றின் உட்சுவர் சில நாட்களுக்கு ஒருமுறை புதிதாக உருவாகிறது; அதனால் வயிற்று அமிலம் வயிற்றையே செரிப்பதில்லை."),
            f("Earth is the only planet in our solar system not named after a god.",
                    "நம் சூரியக் குடும்பத்தில், ஆங்கிலத்தில் கடவுளின் பெயர் சூட்டப்படாத ஒரே கோள் பூமிதான்."),
            f("The peacock is India's national bird, and the tiger is the national animal.",
                    "இந்தியாவின் தேசியப் பறவை மயில், தேசிய விலங்கு புலி.")
    ));

    public static String intro(boolean tamil, int variant) {
        String[] en = {"Here's a fun fact: ", "Did you know? ", "Fun fact: "};
        String[] ta = {"ஒரு சுவாரஸ்யமான தகவல்: ", "உங்களுக்குத் தெரியுமா? ", "சுவையான தகவல்: "};
        return tamil ? ta[variant % ta.length] : en[variant % en.length];
    }
}
