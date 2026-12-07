package com.example.voiceassistant.features.games;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Short original moral stories (about 150 words), each in English and Tamil. */
public final class Stories {
    private Stories() {}

    public static final class Story {
        public final String titleEn, en, titleTa, ta;
        public final boolean bedtime;
        /** Topic words for "a story about friendship". */
        final String[] tags;

        Story(String titleEn, String titleTa, boolean bedtime, String tags, String en, String ta) {
            this.titleEn = titleEn;
            this.titleTa = titleTa;
            this.bedtime = bedtime;
            this.tags = tags.split("\\|");
            this.en = en;
            this.ta = ta;
        }

        public String text(boolean tamil) {
            return tamil ? "கதையின் பெயர்: " + titleTa + ". " + ta : "This story is called " + titleEn + ". " + en;
        }
    }

    public static final List<Story> ALL = Collections.unmodifiableList(Arrays.asList(
            new Story("The Mango Sapling", "மாங்கன்று", true, "patience|tree|trees|mango|grandmother|grandma|nature|hope",
                    "Little Kavin planted a mango sapling in his grandmother's yard and watered it every morning. After a week "
                            + "he complained, Paati, it hasn't grown at all! His grandmother smiled and said, Roots grow first, "
                            + "where nobody can see them. Kavin kept watering. The monsoon came and went. Some days he forgot, "
                            + "and the leaves drooped, so he set a little stone by the tap to remind himself. Years passed. Kavin "
                            + "went to college in the city, and when he came home one summer, the tree was taller than the house "
                            + "and heavy with golden mangoes. His grandmother handed him the first fruit and said, Every drop of "
                            + "water you gave is in this mango. Kavin understood that good things grow quietly, if we keep caring "
                            + "for them. The moral: patience and steady effort bring sweet results.",
                    "குட்டி கவின் பாட்டியின் வீட்டு முற்றத்தில் ஒரு மாங்கன்றை நட்டு, தினமும் காலையில் தண்ணீர் ஊற்றினான். ஒரு வாரம் "
                            + "கழித்து, பாட்டி, இது கொஞ்சம் கூட வளரவே இல்லையே என்று குறைப்பட்டான். பாட்டி சிரித்துக்கொண்டே, முதலில் வேர்கள்தான் "
                            + "வளரும், அவை யார் கண்ணுக்கும் தெரியாது என்றார். கவின் தொடர்ந்து தண்ணீர் ஊற்றினான். மழைக்காலம் வந்து போனது. சில நாள் "
                            + "அவன் மறந்துபோக, இலைகள் வாடின; அதனால் நினைவூட்ட குழாய் அருகே ஒரு சிறு கல்லை வைத்தான். ஆண்டுகள் ஓடின. கவின் "
                            + "நகரத்தில் கல்லூரிக்குச் சென்றான். ஒரு கோடை விடுமுறையில் வீடு திரும்பியபோது, அந்த மரம் வீட்டை விட உயரமாக, "
                            + "தங்க நிற மாம்பழங்களுடன் நின்றது. பாட்டி முதல் பழத்தை அவன் கையில் கொடுத்து, நீ ஊற்றிய ஒவ்வொரு துளி தண்ணீரும் இந்தப் "
                            + "பழத்தில் இருக்கிறது என்றார். நல்லவை அமைதியாகத்தான் வளரும் என்று கவின் புரிந்துகொண்டான். நீதி: பொறுமையும் "
                            + "விடாமுயற்சியும் இனிய பலனைத் தரும்."),
            new Story("Meena's Lamp", "மீனாவின் விளக்கு", false, "sharing|kindness|neighbour|neighbor|light|lamp|girl",
                    "One evening the power went off in Meena's street just before her exam. She lit an oil lamp and sat down "
                            + "to study. Through the window she saw her neighbour, old Mr. Rahim, fumbling in the dark for his "
                            + "medicine. Meena hesitated. If she gave him the lamp, how would she study? Then she picked up the lamp, "
                            + "went next door and helped him find his tablets. Mr. Rahim's face lit up brighter than the flame. Come, "
                            + "he said, study here, and I will listen. Meena read her lessons aloud, and he asked her questions like a "
                            + "teacher. By the time the power came back, she knew every answer by heart. Next day, her exam went "
                            + "better than ever. Meena learned that sharing a light never makes your own light smaller. The moral: "
                            + "kindness given freely often comes back to us.",
                    "ஒரு நாள் மாலை, மீனாவின் தேர்வுக்கு முந்தைய இரவில் அவள் தெருவில் மின்சாரம் போனது. அவள் ஒரு எண்ணெய் விளக்கை "
                            + "ஏற்றிப் படிக்க அமர்ந்தாள். ஜன்னல் வழியாக, பக்கத்து வீட்டு வயதான ரஹீம் தாத்தா இருட்டில் தன் மருந்தைத் தடவித் "
                            + "தேடுவதைப் பார்த்தாள். மீனா தயங்கினாள். விளக்கைக் கொடுத்துவிட்டால் நான் எப்படிப் படிப்பது? பிறகு விளக்கை எடுத்துக்கொண்டு "
                            + "பக்கத்து வீட்டுக்குச் சென்று, அவருடைய மாத்திரைகளைத் தேடிக் கொடுத்தாள். ரஹீம் தாத்தாவின் முகம் அந்தச் சுடரை விடப் "
                            + "பிரகாசமானது. வா கண்ணு, இங்கேயே படி, நான் கேட்கிறேன் என்றார். மீனா பாடங்களை உரக்கப் படிக்க, அவர் ஒரு ஆசிரியர் போலக் "
                            + "கேள்விகள் கேட்டார். மின்சாரம் திரும்ப வந்தபோது, எல்லா விடைகளும் அவளுக்கு மனப்பாடம் ஆகியிருந்தன. மறுநாள் தேர்வு "
                            + "எப்போதையும் விட நன்றாக நடந்தது. நம் விளக்கைப் பகிர்ந்தால் நம் வெளிச்சம் குறைவதில்லை என்று மீனா கற்றுக்கொண்டாள். "
                            + "நீதி: மனமார்ந்து செய்யும் உதவி நமக்கே திரும்பி வரும்."),
            new Story("The Honest Fisherman", "நேர்மையான மீனவர்", false, "honesty|fisherman|fish|sea|money|truth",
                    "Murugan sold fish at the Rameswaram market every morning. One busy day, a hurried customer paid him with "
                            + "two notes stuck together, five hundred rupees more than the price. By the time Murugan noticed, the man "
                            + "was gone. His friend laughed, Lucky day! Keep it. But Murugan folded the note and kept it aside. For "
                            + "three days he watched the crowd. On the fourth day, the same man came back, looking worried. Murugan "
                            + "called out and handed him the money. The man was stunned. That was my daughter's school fee, he said. "
                            + "I thought it was lost forever. From then on, he bought fish only from Murugan, and he told everyone in "
                            + "his office about the honest fisherman. Soon Murugan had more customers than he could serve. The moral: "
                            + "honesty builds trust, and trust is worth more than money.",
                    "முருகன் தினமும் காலையில் ராமேஸ்வரம் சந்தையில் மீன் விற்பார். ஒரு பரபரப்பான நாளில், அவசரமாக வந்த ஒருவர் ஒட்டிக்கொண்ட "
                            + "இரண்டு நோட்டுகளைக் கொடுத்தார்; விலையை விட ஐநூறு ரூபாய் அதிகம். முருகன் கவனிப்பதற்குள் அவர் போய்விட்டார். நண்பன் "
                            + "சிரித்தான், இன்று உனக்கு அதிர்ஷ்டம்! வைத்துக்கொள். ஆனால் முருகன் அந்த நோட்டை மடித்துத் தனியாக வைத்தார். மூன்று நாள் "
                            + "கூட்டத்தையே கவனித்தார். நான்காம் நாள், அதே மனிதர் கவலையுடன் வந்தார். முருகன் அவரை அழைத்து பணத்தைக் கொடுத்தார். "
                            + "அவர் திகைத்துப் போனார். அது என் மகளின் பள்ளிக் கட்டணம், தொலைந்துவிட்டது என்றே நினைத்தேன் என்றார். அன்றிலிருந்து அவர் "
                            + "முருகனிடம் மட்டுமே மீன் வாங்கினார்; தன் அலுவலகத்தில் எல்லோரிடமும் நேர்மையான மீனவரைப் பற்றிச் சொன்னார். விரைவில் "
                            + "முருகனுக்குச் சமாளிக்க முடியாத அளவுக்கு வாடிக்கையாளர்கள் வந்தார்கள். நீதி: நேர்மை நம்பிக்கையை உருவாக்கும்; நம்பிக்கை "
                            + "பணத்தை விட மதிப்பானது."),
            new Story("The Ant Who Planned Ahead", "முன்யோசனை உள்ள எறும்பு", false, "planning|ant|ants|rain|future|hard work|work",
                    "In a sunny field lived a cheerful ant named Chinnu. While the other ants rested in the afternoon, Chinnu "
                            + "carried grains of rice to a small dry hollow under a rock. A grasshopper laughed at her. The sky is blue, "
                            + "why work so hard? Chinnu said, Clouds come without asking. A week later, the monsoon arrived with "
                            + "thunder. The field flooded, and many ants lost their food. Chinnu's hollow stayed dry and full. Instead of "
                            + "keeping it all, she invited the hungry ants, and even the shivering grasshopper, to share. That night, "
                            + "the grasshopper said, I thought you were wasting a sunny day. Chinnu replied, I was saving a rainy one. "
                            + "Next summer, all the ants worked together, and the grasshopper helped too. The moral: prepare in good "
                            + "times, and share when hard times come.",
                    "வெயில் நிறைந்த ஒரு வயலில் சின்னு என்ற சுறுசுறுப்பான எறும்பு வாழ்ந்தது. மற்ற எறும்புகள் மதியம் ஓய்வெடுத்தபோது, சின்னு "
                            + "அரிசி மணிகளை ஒரு பாறையின் கீழ் இருந்த சிறிய உலர்ந்த பொந்துக்குச் சுமந்து சென்றது. ஒரு வெட்டுக்கிளி கேலி செய்தது: "
                            + "வானம் நீலமாக இருக்கிறதே, ஏன் இவ்வளவு உழைக்கிறாய்? சின்னு சொன்னது, மேகங்கள் சொல்லிவிட்டு வருவதில்லை. ஒரு வாரம் "
                            + "கழித்து இடியுடன் பருவமழை கொட்டியது. வயல் வெள்ளத்தில் மூழ்க, பல எறும்புகளின் உணவு போனது. சின்னுவின் பொந்து மட்டும் "
                            + "உலர்ந்து நிறைந்திருந்தது. எல்லாவற்றையும் தனக்கே வைத்துக்கொள்ளாமல், பசித்த எறும்புகளையும், குளிரில் நடுங்கிய "
                            + "வெட்டுக்கிளியையும் பகிர்ந்து உண்ண அழைத்தது. அன்றிரவு வெட்டுக்கிளி, நீ ஒரு வெயில் நாளை வீணாக்குகிறாய் என்று நினைத்தேன் "
                            + "என்றது. சின்னு சொன்னது, நான் ஒரு மழை நாளுக்காகச் சேமித்தேன். அடுத்த கோடையில் எல்லா எறும்புகளும் சேர்ந்து உழைத்தன; "
                            + "வெட்டுக்கிளியும் உதவியது. நீதி: நல்ல காலத்தில் தயாராகு, கஷ்ட காலத்தில் பகிர்ந்துகொள்."),
            new Story("The Two Potters", "இரண்டு குயவர்கள்", false, "quality|potter|pots|work|hard work|patience|craft",
                    "In a village by the Kaveri lived two potters, Selvam and Raju. Raju worked fast. He shaped twenty pots a day "
                            + "and sold them cheap, even when they were not fully baked. Selvam made only eight, but he kneaded the clay "
                            + "well, shaped each pot with care and fired it slowly. People laughed, Raju earns more than you! When "
                            + "summer came, families filled their pots with water. Raju's pots began to crack and leak. Selvam's pots "
                            + "stayed strong and kept the water cool. Soon everyone came to Selvam, happy to pay a little more. Raju "
                            + "visited him one evening and asked, What is your secret? Selvam smiled, No secret. I just don't hurry the "
                            + "fire. Raju began to work slowly too, and both their pots became famous. The moral: work done with care "
                            + "lasts longer than work done in a hurry.",
                    "காவிரிக் கரையில் உள்ள ஒரு கிராமத்தில் செல்வம், ராஜு என்ற இரண்டு குயவர்கள் வாழ்ந்தார்கள். ராஜு வேகமாக வேலை செய்வான். "
                            + "ஒரு நாளில் இருபது பானைகள் செய்து, சரியாகச் சுடாதபோதும் மலிவாக விற்றுவிடுவான். செல்வம் எட்டு பானைகள் மட்டுமே செய்வார்; "
                            + "ஆனால் களிமண்ணை நன்றாகப் பிசைந்து, ஒவ்வொரு பானையையும் கவனமாக வடிவமைத்து, மெதுவாகச் சுடுவார். மக்கள் சிரித்தார்கள், "
                            + "ராஜு உன்னை விட அதிகம் சம்பாதிக்கிறான்! கோடை வந்ததும் எல்லோரும் பானைகளில் தண்ணீர் நிரப்பினார்கள். ராஜுவின் பானைகள் "
                            + "விரிசல் விட்டு ஒழுகத் தொடங்கின. செல்வத்தின் பானைகள் உறுதியாக நின்று தண்ணீரைக் குளிர்ச்சியாக வைத்தன. விரைவில் "
                            + "எல்லோரும் சற்று அதிக விலை கொடுத்தாலும் மகிழ்ச்சியாக செல்வத்திடமே வந்தார்கள். ஒரு நாள் மாலை ராஜு அவரிடம் வந்து, உன் "
                            + "ரகசியம் என்ன என்று கேட்டான். செல்வம் சிரித்தார், ரகசியம் ஒன்றும் இல்லை, நான் நெருப்பை அவசரப்படுத்துவதில்லை. ராஜுவும் "
                            + "நிதானமாக வேலை செய்யத் தொடங்கினான்; இருவரின் பானைகளும் புகழ் பெற்றன. நீதி: கவனத்துடன் செய்த வேலை, அவசரமாகச் "
                            + "செய்த வேலையை விட நீண்ட காலம் நிலைக்கும்."),
            new Story("The Lost Goat", "காணாமல் போன ஆடு", false, "kindness|help|helping|goat|old man|village|boy",
                    "On his way to a cricket match, young Arjun saw an old shepherd calling out in the fields. My goat Lakshmi is "
                            + "missing, he said, and my legs are too tired to search. Arjun's friends shouted, Come on, we'll be late! "
                            + "Arjun looked at the worried old man and let them go. He searched behind the haystacks, along the canal "
                            + "and near the temple tank. At last he heard a faint bleat. Lakshmi was stuck in a thorny bush. Arjun "
                            + "freed her gently, scratching his arms, and carried her back. The shepherd hugged the goat and blessed "
                            + "Arjun again and again. Arjun missed the match, but walking home he felt happier than any win had made "
                            + "him feel. That evening the shepherd sent a pot of fresh milk to his house. The moral: helping someone in "
                            + "need is a victory that lasts longer than any game.",
                    "கிரிக்கெட் போட்டிக்குப் போகும் வழியில், சிறுவன் அர்ஜுன் வயலில் ஒரு வயதான ஆடு மேய்ப்பவர் கூப்பிட்டுக்கொண்டிருப்பதைப் "
                            + "பார்த்தான். என் லட்சுமி ஆட்டைக் காணவில்லை, தேட என் கால்களுக்குத் தெம்பில்லை என்றார். நண்பர்கள், வா டா, லேட் ஆகிறது "
                            + "என்று கத்தினார்கள். கவலையுடன் நின்ற பெரியவரைப் பார்த்த அர்ஜுன், நண்பர்களைப் போகச் சொன்னான். வைக்கோல் போர்களின் "
                            + "பின்னால், வாய்க்கால் ஓரம், கோயில் குளத்தின் அருகே என்று தேடினான். கடைசியில் ஒரு மெல்லிய கத்தல் கேட்டது. லட்சுமி ஒரு "
                            + "முள் புதரில் சிக்கியிருந்தது. கைகளில் கீறல் பட்டாலும், அர்ஜுன் அதை மெதுவாக விடுவித்துத் தூக்கி வந்தான். பெரியவர் ஆட்டைக் "
                            + "கட்டிப்பிடித்து, அர்ஜுனை மீண்டும் மீண்டும் வாழ்த்தினார். அர்ஜுன் போட்டியைத் தவறவிட்டான்; ஆனால் வீடு திரும்பும்போது "
                            + "எந்த வெற்றியும் தராத மகிழ்ச்சி அவன் மனதில் இருந்தது. அன்று மாலை பெரியவர் ஒரு குடம் புதிய பால் அவன் வீட்டுக்கு அனுப்பினார். "
                            + "நீதி: தேவைப்படுபவருக்கு உதவுவது, எந்த விளையாட்டு வெற்றியையும் விடப் பெரிய வெற்றி."),
            new Story("The Gentle Elephant", "கனிவான யானை", true, "elephant|animals|forest|river|helping|kindness|friendship|strength",
                    "Deep in the Mudumalai forest lived a big, gentle elephant named Komban. Every evening, the small animals "
                            + "gathered at the river, but the water was too deep and fast for them to cross. The rabbits, the "
                            + "squirrels and a little mouse deer would wait on the bank, hungry for the sweet grass on the other side. "
                            + "One evening Komban said softly, Climb on my back, friends. One by one they climbed up, holding his big "
                            + "ears, and he walked slowly through the cool water. On the far bank they ate the grass, and he carried "
                            + "them home again as the stars came out. A monkey asked, Why do you tire yourself for them? Komban smiled, "
                            + "My strength is not only for me. Soon the whole forest slept peacefully, and so did Komban, the happiest "
                            + "of all. The moral: true strength is using what we have to help others.",
                    "முதுமலைக் காட்டின் ஆழத்தில் கொம்பன் என்ற பெரிய, கனிவான யானை வாழ்ந்தது. ஒவ்வொரு மாலையும் சிறிய விலங்குகள் ஆற்றங்கரையில் "
                            + "கூடும்; ஆனால் தண்ணீர் ஆழமாகவும் வேகமாகவும் இருந்ததால் அவற்றால் கடக்க முடியவில்லை. முயல்கள், அணில்கள், ஒரு சின்ன "
                            + "சருகுமான் எல்லாம் அக்கரையில் இருக்கும் இனிய புல்லுக்காகப் பசியோடு காத்திருக்கும். ஒரு மாலை கொம்பன் மெதுவாகச் "
                            + "சொன்னது, நண்பர்களே, என் முதுகில் ஏறுங்கள். ஒவ்வொன்றாக அதன் பெரிய காதுகளைப் பிடித்துக்கொண்டு ஏறின. அது குளிர்ந்த "
                            + "நீரில் மெதுவாக நடந்தது. அக்கரையில் அவை புல் மேய்ந்தன; நட்சத்திரங்கள் தோன்றும் நேரத்தில் கொம்பன் அவற்றை மீண்டும் "
                            + "வீட்டுக்குச் சுமந்து வந்தது. ஒரு குரங்கு கேட்டது, ஏன் அவற்றுக்காக இப்படிக் களைப்படைகிறாய்? கொம்பன் சிரித்தது, என் பலம் "
                            + "எனக்கு மட்டும் அல்ல. விரைவில் காடு முழுவதும் அமைதியாகத் தூங்கியது; எல்லோரையும் விட மகிழ்ச்சியாகக் கொம்பனும் தூங்கியது. "
                            + "நீதி: நம்மிடம் உள்ளதைக் கொண்டு பிறருக்கு உதவுவதே உண்மையான பலம்."),
            new Story("Selvi's Kolam", "செல்வியின் கோலம்", false, "perseverance|kolam|rain|girl|art|never give up|trying again|failure",
                    "Every Margazhi morning, Selvi drew a big kolam in front of her house. This year she planned her most "
                            + "beautiful one yet, a peacock with a hundred dots. She woke before sunrise and worked for an hour. Just as "
                            + "she finished, a sudden shower washed it into a white puddle. Selvi's eyes filled with tears. Her "
                            + "grandfather sat beside her on the step. Do you remember the dots, he asked. Yes, she sniffed. Then the "
                            + "kolam is not lost, he said. It lives in your hands. When the rain stopped, Selvi began again. The second "
                            + "peacock was even better, because now she knew exactly where each line should go. Neighbours stopped to "
                            + "admire it, and a little girl asked Selvi to teach her. The moral: a failure is just practice for the "
                            + "next try, so never give up.",
                    "ஒவ்வொரு மார்கழி காலையிலும் செல்வி தன் வீட்டு வாசலில் பெரிய கோலம் போடுவாள். இந்த ஆண்டு நூறு புள்ளிகள் கொண்ட ஒரு மயில் "
                            + "கோலம் போடத் திட்டமிட்டாள். சூரிய உதயத்துக்கு முன்பே எழுந்து ஒரு மணி நேரம் உழைத்தாள். முடித்த அந்த நொடியே, திடீர் "
                            + "மழை அதை வெள்ளைக் குட்டையாகக் கரைத்துவிட்டது. செல்வியின் கண்களில் கண்ணீர். தாத்தா அவள் அருகில் படியில் அமர்ந்தார். "
                            + "புள்ளிகள் நினைவிருக்கிறதா என்று கேட்டார். ஆமாம் என்றாள் விசும்பிக்கொண்டே. அப்படியென்றால் கோலம் தொலையவில்லை, அது "
                            + "உன் கைகளில் இருக்கிறது என்றார். மழை நின்றதும் செல்வி மீண்டும் தொடங்கினாள். இரண்டாவது மயில் இன்னும் அழகாக "
                            + "வந்தது; ஏனென்றால் இப்போது ஒவ்வொரு கோடும் எங்கே போக வேண்டும் என்று அவளுக்குத் தெரிந்திருந்தது. அக்கம் பக்கத்தினர் "
                            + "நின்று ரசித்தார்கள்; ஒரு சிறுமி தனக்குக் கற்றுத்தரச் சொன்னாள். நீதி: தோல்வி என்பது அடுத்த முயற்சிக்கான பயிற்சி; ஒருபோதும் "
                            + "கைவிடாதே."),
            new Story("The Proud Peacock", "பெருமை பேசிய மயில்", false, "humility|pride|peacock|birds|crow|friendship|showing off",
                    "A peacock in a mango grove loved to show off. Every morning he spread his feathers and said, Look at me! "
                            + "Nobody is as beautiful as I am. He laughed at the crow for being black and at the sparrow for being "
                            + "small. One afternoon, the crow spotted a hunter's net hidden near the pond and cawed loudly to warn "
                            + "everyone. The sparrows flew away, but the peacock was busy admiring his reflection and walked right into "
                            + "the net. He struggled, but his long feathers only tangled more. The crow and the sparrows came back. "
                            + "Pecking and pulling together, they tore the net open just before the hunter arrived. The peacock flew to "
                            + "safety and lowered his head. I was wrong, he said. Beauty did not save me, my friends did. From that day "
                            + "he praised others more than himself. The moral: humility and friendship matter more than looks.",
                    "ஒரு மாந்தோப்பில் இருந்த மயிலுக்கு தன்னைப் பற்றிப் பெருமை பேசுவது மிகவும் பிடிக்கும். தினமும் காலையில் தோகையை விரித்து, "
                            + "என்னைப் பாருங்கள், என்னைப் போல அழகு யாருக்கும் இல்லை என்று சொல்லும். காகம் கறுப்பு என்றும், சிட்டுக்குருவி சின்னது "
                            + "என்றும் கேலி செய்யும். ஒரு மதியம், குளத்தின் அருகே வேடன் மறைத்து வைத்த வலையைக் காகம் பார்த்து, எல்லோரையும் எச்சரிக்க "
                            + "உரக்கக் கரைந்தது. சிட்டுக்குருவிகள் பறந்துவிட்டன; ஆனால் தண்ணீரில் தன் அழகை ரசித்துக்கொண்டிருந்த மயில் நேராக வலையில் "
                            + "மாட்டிக்கொண்டது. அது துடிக்கத் துடிக்க, நீண்ட தோகை இன்னும் சிக்கியது. காகமும் சிட்டுக்குருவிகளும் திரும்பி வந்தன. எல்லோரும் "
                            + "சேர்ந்து கொத்தி இழுத்து, வேடன் வருவதற்குள் வலையைக் கிழித்தன. மயில் பாதுகாப்பாகப் பறந்து, தலை குனிந்தது. நான் தவறு "
                            + "செய்துவிட்டேன், என் அழகு என்னைக் காப்பாற்றவில்லை, என் நண்பர்கள்தான் காப்பாற்றினார்கள் என்றது. அன்றிலிருந்து அது "
                            + "தன்னை விடப் பிறரை அதிகம் பாராட்டியது. நீதி: தோற்றத்தை விடப் பணிவும் நட்பும்தான் முக்கியம்."),
            new Story("The Banyan and the Bamboo", "ஆலமரமும் மூங்கிலும்", false, "flexibility|storm|tree|trees|bamboo|banyan|nature|adapt",
                    "At the edge of a village stood a mighty banyan tree, and beside it grew a slender bamboo. The banyan teased, "
                            + "You bend whenever the wind blows. Have you no strength? The bamboo only swayed and smiled. One night a "
                            + "cyclone roared in from the sea. The banyan stood stiff and proud, refusing to move. Its branches cracked "
                            + "one by one, and a huge limb crashed to the ground. The bamboo bent low, almost touching the earth, and let "
                            + "the wind rush over it. In the morning, the sun came out. The bamboo straightened up, not a leaf missing. "
                            + "The tired banyan said, I thought bending was weakness. The bamboo replied, Bending is how I stay "
                            + "standing. The villagers tied the fallen branch to rebuild a fence, and the two trees became good "
                            + "neighbours. The moral: being flexible in hard times is a kind of strength.",
                    "ஒரு கிராமத்தின் எல்லையில் ஒரு பெரிய ஆலமரம் நின்றது; அதன் அருகே ஒரு மெல்லிய மூங்கில் வளர்ந்தது. ஆலமரம் கேலி செய்தது, "
                            + "காற்று அடிக்கும்போதெல்லாம் வளைந்துவிடுகிறாயே, உனக்குப் பலமே இல்லையா? மூங்கில் அசைந்து சிரித்தது மட்டும்தான். ஒரு "
                            + "இரவு கடலிலிருந்து ஒரு புயல் சீறி வந்தது. ஆலமரம் அசையவே மாட்டேன் என்று பெருமையுடன் விறைப்பாக நின்றது. அதன் கிளைகள் "
                            + "ஒவ்வொன்றாக முறிந்தன; ஒரு பெரிய கிளை தரையில் விழுந்தது. மூங்கில் தரையைத் தொடும் அளவுக்குத் தாழ்ந்து வளைந்து, "
                            + "காற்றைத் தன் மேல் கடந்து போக விட்டது. காலையில் சூரியன் வந்தது. மூங்கில் நிமிர்ந்து நின்றது, ஒரு இலை கூடக் "
                            + "குறையவில்லை. களைத்துப்போன ஆலமரம், வளைவது பலவீனம் என்று நினைத்தேன் என்றது. மூங்கில் சொன்னது, வளைவதால்தான் நான் "
                            + "நிற்கிறேன். கிராம மக்கள் விழுந்த கிளையை வேலி கட்டப் பயன்படுத்தினார்கள்; இரண்டு மரங்களும் நல்ல அண்டை வீட்டார் ஆயின. "
                            + "நீதி: கஷ்ட காலத்தில் வளைந்து கொடுப்பதும் ஒரு வகை பலம்தான்."),
            new Story("The Broken Bicycle", "உடைந்த சைக்கிள்", false, "teamwork|asking for help|help|bicycle|cycle|friends|friendship|school",
                    "Arun was proud that he could do everything by himself. One morning, on the way to school, his bicycle chain "
                            + "snapped. He tried to fix it alone, and his hands turned black with grease. Ten minutes passed, then "
                            + "fifteen. His classmate Priya stopped and offered to help, but Arun said, I can manage. Then Karthik came "
                            + "along, and then Fathima. Without waiting to be asked, Priya held the bicycle steady, Karthik turned the "
                            + "pedal, and Fathima, whose father ran a cycle shop, showed Arun how to hook the chain back. In two minutes "
                            + "it was done. They all rode to school together and reached just as the bell rang. Arun laughed, Fifteen "
                            + "minutes alone, two minutes together! The moral: asking for help is not weakness; together we can do "
                            + "more than alone.",
                    "எல்லாவற்றையும் தானே செய்ய முடியும் என்பதில் அருணுக்கு ரொம்பப் பெருமை. ஒரு நாள் காலையில் பள்ளிக்குப் போகும் வழியில் "
                            + "அவன் சைக்கிள் செயின் அறுந்தது. தனியாகச் சரிசெய்ய முயன்றான்; கைகள் எல்லாம் கிரீஸ் கறுப்பு ஆனது. பத்து நிமிடம், "
                            + "பதினைந்து நிமிடம் ஓடியது. வகுப்புத் தோழி பிரியா நின்று உதவட்டுமா என்று கேட்டாள்; நானே பார்த்துக்கொள்கிறேன் என்றான் "
                            + "அருண். பிறகு கார்த்திக் வந்தான், அடுத்து பாத்திமா. கேட்கக் காத்திருக்காமல், பிரியா சைக்கிளைப் பிடித்துக்கொள்ள, கார்த்திக் "
                            + "பெடலைச் சுற்ற, சைக்கிள் கடை வைத்திருக்கும் அப்பாவின் மகளான பாத்திமா செயினை எப்படி மாட்டுவது என்று காட்டினாள். இரண்டு "
                            + "நிமிடத்தில் வேலை முடிந்தது. எல்லோரும் சேர்ந்து சைக்கிளில் பள்ளிக்குப் போய், மணி அடிக்கும் நேரத்தில் சேர்ந்தார்கள். அருண் "
                            + "சிரித்தான், தனியாகப் பதினைந்து நிமிடம், சேர்ந்து இரண்டு நிமிடம்! நீதி: உதவி கேட்பது பலவீனம் அல்ல; ஒன்றாகச் சேர்ந்தால் "
                            + "தனியாகச் செய்வதை விட அதிகம் சாதிக்கலாம்."),
            new Story("The Little Firefly", "குட்டி மின்மினி", true, "courage|firefly|light|night|small|confidence|lost|dark",
                    "On a dark, moonless night, a little firefly named Minnu sat on a jasmine bush, feeling small. The stars are "
                            + "so bright, she sighed, and my light is so tiny. What use is it? Just then she heard a soft crying. A baby "
                            + "rabbit had wandered too far from home and could not find the way back in the dark. Minnu hesitated, then "
                            + "flew down. Follow my light, she said. She blinked slowly, flying low over the grass, past the well, "
                            + "around the coconut trees, until they reached the rabbit's burrow. Mother rabbit hugged her baby and "
                            + "thanked Minnu again and again. As Minnu flew back to her jasmine bush, she glowed a little brighter than "
                            + "before. Even the smallest light, she thought, can show someone the way home. Good night. The moral: no "
                            + "one is too small to make a difference.",
                    "நிலவில்லாத ஒரு இருண்ட இரவில், மின்னு என்ற குட்டி மின்மினிப் பூச்சி ஒரு மல்லிகைச் செடியில் சோகமாக அமர்ந்திருந்தது. "
                            + "நட்சத்திரங்கள் எவ்வளவு பிரகாசம், என் வெளிச்சமோ ரொம்பச் சின்னது, அதனால் என்ன பயன் என்று பெருமூச்சு விட்டது. அப்போது "
                            + "ஒரு மெல்லிய அழுகுரல் கேட்டது. ஒரு குட்டி முயல் வீட்டிலிருந்து ரொம்பத் தூரம் வந்து, இருட்டில் திரும்பும் வழி தெரியாமல் "
                            + "தவித்தது. மின்னு ஒரு நொடி தயங்கியது, பிறகு கீழே பறந்து வந்தது. என் வெளிச்சத்தைப் பின்தொடர்ந்து வா என்றது. புல்லின் "
                            + "மேல் தாழ்வாக, கிணற்றைக் கடந்து, தென்னை மரங்களைச் சுற்றி, மெதுவாக மின்னி மின்னிப் பறந்து, முயலின் வளைக்குக் கூட்டிச் "
                            + "சென்றது. அம்மா முயல் குட்டியைக் கட்டியணைத்து, மின்னுவுக்கு மீண்டும் மீண்டும் நன்றி சொன்னது. மல்லிகைச் செடிக்குத் "
                            + "திரும்பும்போது மின்னு முன்பை விடக் கொஞ்சம் அதிகமாகவே ஒளிர்ந்தது. மிகச் சிறிய வெளிச்சம் கூட ஒருவருக்கு வீட்டுக்கு வழி "
                            + "காட்டும் என்று நினைத்தது. இனிய இரவு. நீதி: மாற்றம் ஏற்படுத்த யாரும் சிறியவர் இல்லை."),
            new Story("The Moon's Lullaby", "நிலாவின் தாலாட்டு", true, "gratitude|moon|night|sleep|thankful|bedtime|child",
                    "Little Nila could not sleep. She looked out of the window and said to the moon, You are lucky, you have the "
                            + "whole sky. I only have this small room. The moon seemed to smile and said, Shall I tell you what I see "
                            + "tonight? I see a farmer who is happy because rain filled his well. I see a grandmother who is thankful "
                            + "for a letter from her grandson. I see a puppy, warm and fed, curled up by a door. Each of them has "
                            + "something small, and each of them is thankful. Nila thought about her soft pillow, her mother's song, "
                            + "the idli waiting for breakfast and her best friend at school. Her little room suddenly felt full. Thank "
                            + "you, Moon, she whispered, and her eyes slowly closed. The moon kept watch till morning. The moral: a "
                            + "thankful heart finds riches everywhere. Sleep well.",
                    "குட்டி நிலாவுக்குத் தூக்கமே வரவில்லை. ஜன்னல் வழியாக நிலவைப் பார்த்து, உனக்கு அதிர்ஷ்டம், வானம் முழுவதும் உன்னுடையது, "
                            + "எனக்கோ இந்தச் சின்ன அறை மட்டும்தான் என்றாள். நிலவு சிரிப்பது போலத் தோன்றியது. இன்றிரவு நான் என்ன பார்க்கிறேன் "
                            + "தெரியுமா? மழையால் கிணறு நிறைந்ததால் மகிழ்ந்திருக்கும் ஒரு விவசாயியைப் பார்க்கிறேன். பேரனிடமிருந்து வந்த கடிதத்துக்காக "
                            + "நன்றியுடன் இருக்கும் ஒரு பாட்டியைப் பார்க்கிறேன். வயிறு நிறைந்து, ஒரு வாசலில் கதகதப்பாகச் சுருண்டு படுத்திருக்கும் ஒரு "
                            + "நாய்க்குட்டியைப் பார்க்கிறேன். ஒவ்வொருவரிடமும் இருப்பது சின்ன விஷயம்தான், ஆனால் ஒவ்வொருவரும் நன்றியுடன் இருக்கிறார்கள். "
                            + "நிலா தன் மென்மையான தலையணையையும், அம்மாவின் தாலாட்டையும், காலை உணவுக்குக் காத்திருக்கும் இட்லியையும், பள்ளியில் "
                            + "இருக்கும் தன் உயிர்த் தோழியையும் நினைத்தாள். அவள் சின்ன அறை திடீரென்று நிறைந்ததாகத் தோன்றியது. நன்றி நிலவே என்று "
                            + "முணுமுணுத்தாள்; அவள் கண்கள் மெதுவாக மூடின. விடியும் வரை நிலவு காவல் இருந்தது. நீதி: நன்றியுள்ள மனம் எங்கும் செல்வத்தைக் "
                            + "காணும். இனிமையாகத் தூங்குங்கள்.")
    ));

    /** Index of a story whose tags match {@code topic} ("friendship", "an elephant"), or -1. */
    public static int byTopic(String topic) {
        if (topic == null) return -1;
        String t = topic.toLowerCase(Locale.ROOT).replaceAll("^(?:a|an|the)\\s+", "").trim();
        if (t.isEmpty()) return -1;
        for (int i = 0; i < ALL.size(); i++) {
            for (String tag : ALL.get(i).tags) {
                if (t.equals(tag) || t.matches(".*\\b" + java.util.regex.Pattern.quote(tag) + "s?\\b.*")) return i;
            }
        }
        return -1;
    }

    /** Topics that mean "any story": "a story for kids", "a story about life". */
    public static boolean isGenericTopic(String topic) {
        if (topic == null) return true;
        String t = topic.toLowerCase(Locale.ROOT).trim();
        return t.isEmpty() || t.matches("(?:a |an |the )?(?:moral|morals|life|kids|children|kid|child|values|good values|"
                + "your choice|anything|something|any|lesson|a lesson|me|us|my son|my daughter|tamil|english)");
    }
}
