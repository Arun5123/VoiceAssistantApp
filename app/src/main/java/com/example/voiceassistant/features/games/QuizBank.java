package com.example.voiceassistant.features.games;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Offline quiz questions on timeless facts. Each answer was checked; nothing here depends on the
 * current year (no "current prime minister", no populations, no records that can change).
 */
public final class QuizBank {
    private QuizBank() {}

    private static QuizQuestion q(String topic, String question, int answer, String a, String b, String c, String d) {
        return new QuizQuestion(topic, question, answer, a, b, c, d);
    }

    public static final List<QuizQuestion> ENGLISH = Collections.unmodifiableList(Arrays.asList(
            // ---- science
            q("science", "Which gas do plants take in from the air to make their food?", 1,
                    "Oxygen", "Carbon dioxide", "Nitrogen", "Hydrogen"),
            q("science", "Which planet is known as the Red Planet?", 1, "Venus", "Mars", "Jupiter", "Saturn"),
            q("science", "What is the chemical symbol for gold?", 1, "Ag", "Au", "Gd", "Go"),
            q("science", "How many bones are there in an adult human body?", 1, "106", "206", "306", "186"),
            q("science", "At sea level, water boils at how many degrees Celsius?", 1, "90", "100", "110", "120"),
            q("science", "Which is the largest planet in our solar system?", 2, "Earth", "Saturn", "Jupiter", "Neptune"),
            q("science", "Which is the hardest natural substance?", 2, "Gold", "Iron", "Diamond", "Quartz"),
            q("science", "Which organ pumps blood around the body?", 2, "Lungs", "Liver", "Heart", "Kidney"),
            q("science", "Which planet is closest to the Sun?", 1, "Venus", "Mercury", "Mars", "Earth"),
            q("science", "Which force pulls objects towards the Earth?", 2, "Magnetism", "Friction", "Gravity", "Electricity"),
            q("science", "Which vitamin does our skin make in sunlight?", 3, "Vitamin A", "Vitamin B12", "Vitamin C", "Vitamin D"),
            q("science", "Which is the fastest land animal?", 2, "Lion", "Horse", "Cheetah", "Deer"),
            q("science", "How many legs does a spider have?", 1, "Six", "Eight", "Ten", "Twelve"),
            q("science", "Which part of a cell is called its powerhouse?", 1, "Nucleus", "Mitochondria", "Ribosome", "Cell wall"),
            q("science", "Which is the largest animal that has ever lived?", 1, "African elephant", "Blue whale", "Giraffe", "Whale shark"),
            q("science", "What is the common name of H 2 O?", 1, "Salt", "Water", "Sugar", "Oxygen"),
            // ---- India
            q("india", "What is the capital of India?", 2, "Mumbai", "Kolkata", "New Delhi", "Chennai"),
            q("india", "Who wrote India's national anthem, Jana Gana Mana?", 1,
                    "Bankim Chandra Chatterjee", "Rabindranath Tagore", "Sarojini Naidu", "Subramania Bharati"),
            q("india", "What is the national animal of India?", 2, "Lion", "Elephant", "Tiger", "Peacock"),
            q("india", "What is the national bird of India?", 1, "Parrot", "Peacock", "Eagle", "Swan"),
            q("india", "Who was the first Prime Minister of India?", 1,
                    "Mahatma Gandhi", "Jawaharlal Nehru", "Sardar Vallabhbhai Patel", "Rajendra Prasad"),
            q("india", "In which year did India become independent?", 1, "1942", "1947", "1950", "1952"),
            q("india", "Which is the longest river in India?", 1, "Godavari", "Ganga", "Yamuna", "Krishna"),
            q("india", "In which city is the Taj Mahal?", 2, "Delhi", "Jaipur", "Agra", "Lucknow"),
            q("india", "Who is known as the father of the Indian Constitution?", 1,
                    "Jawaharlal Nehru", "B. R. Ambedkar", "Mahatma Gandhi", "Sardar Patel"),
            q("india", "How many spokes does the Ashoka Chakra on the national flag have?", 2, "12", "16", "24", "32"),
            q("india", "On which date is Republic Day celebrated?", 1, "15 August", "26 January", "2 October", "14 November"),
            q("india", "What was the name of India's first satellite?", 1, "Rohini", "Aryabhata", "Bhaskara", "INSAT"),
            q("india", "Who was the first Indian to win a Nobel Prize?", 1,
                    "C. V. Raman", "Rabindranath Tagore", "Mother Teresa", "Amartya Sen"),
            q("india", "Which state is called the land of five rivers?", 1, "Haryana", "Punjab", "Gujarat", "Bihar"),
            // ---- Tamil Nadu
            q("tamilnadu", "What is the capital of Tamil Nadu?", 1, "Madurai", "Chennai", "Coimbatore", "Tiruchirappalli"),
            q("tamilnadu", "Who wrote the Thirukkural?", 1, "Kambar", "Thiruvalluvar", "Ilango Adigal", "Avvaiyar"),
            q("tamilnadu", "How many couplets are there in the Thirukkural?", 1, "1000", "1330", "1500", "1080"),
            q("tamilnadu", "Which Chola king built the Brihadeeswarar Temple in Thanjavur?", 1,
                    "Rajendra Chola", "Raja Raja Chola the first", "Karikala Chola", "Kulothunga Chola"),
            q("tamilnadu", "Who wrote the Tamil epic Silappatikaram?", 1,
                    "Seethalai Sathanar", "Ilango Adigal", "Kambar", "Thiruthakka Thevar"),
            q("tamilnadu", "Which kings built the shore temple and rock carvings at Mamallapuram?", 2,
                    "Cholas", "Pandyas", "Pallavas", "Cheras"),
            q("tamilnadu", "Which harvest festival does Tamil Nadu celebrate in the month of Thai?", 1,
                    "Onam", "Pongal", "Diwali", "Ugadi"),
            q("tamilnadu", "Which river feeds the Thanjavur delta, the rice bowl of Tamil Nadu?", 1,
                    "Vaigai", "Kaveri", "Thamirabarani", "Palar"),
            q("tamilnadu", "Which famous temple is at the heart of Madurai?", 1,
                    "Brihadeeswarar Temple", "Meenakshi Amman Temple", "Ramanathaswamy Temple", "Kapaleeshwarar Temple"),
            q("tamilnadu", "Which poet is called Mahakavi and wrote patriotic songs for India's freedom?", 1,
                    "Bharathidasan", "Subramania Bharati", "Kannadasan", "Vairamuthu"),
            q("tamilnadu", "Which town is at the southern tip of mainland India?", 2,
                    "Rameswaram", "Thoothukudi", "Kanyakumari", "Nagercoil"),
            q("tamilnadu", "What is the state animal of Tamil Nadu?", 1, "Elephant", "Nilgiri tahr", "Tiger", "Spotted deer"),
            q("tamilnadu", "Which hill station is called the Queen of Hill Stations?", 1, "Kodaikanal", "Ooty", "Yercaud", "Valparai"),
            q("tamilnadu", "Which classical dance comes from Tamil Nadu?", 2, "Kathakali", "Kuchipudi", "Bharatanatyam", "Odissi"),
            // ---- world
            q("world", "Which is the largest ocean on Earth?", 3, "Atlantic", "Indian", "Arctic", "Pacific"),
            q("world", "What is the capital of Japan?", 2, "Osaka", "Kyoto", "Tokyo", "Seoul"),
            q("world", "Which is the largest country by area?", 3, "Canada", "China", "United States", "Russia"),
            q("world", "On which continent is the Sahara Desert?", 0, "Africa", "Asia", "Australia", "South America"),
            q("world", "What is the capital of Australia?", 2, "Sydney", "Melbourne", "Canberra", "Perth"),
            q("world", "Which is the highest mountain above sea level?", 1, "K2", "Mount Everest", "Kangchenjunga", "Mount Kilimanjaro"),
            q("world", "In which city is the Statue of Liberty?", 1, "Washington", "New York", "Chicago", "Boston"),
            q("world", "How many continents are there?", 2, "Five", "Six", "Seven", "Eight"),
            q("world", "What is the currency of Japan?", 1, "Yuan", "Yen", "Won", "Ringgit"),
            q("world", "Kangaroos are found in the wild in which country?", 0, "Australia", "Brazil", "South Africa", "India"),
            q("world", "Which is the smallest country in the world?", 1, "Monaco", "Vatican City", "Maldives", "Singapore"),
            q("world", "What is the capital of France?", 0, "Paris", "Rome", "Madrid", "Berlin"),
            q("world", "The Great Wall is in which country?", 1, "Japan", "China", "Mongolia", "Korea"),
            // ---- general knowledge
            q("general", "How many days are there in a leap year?", 2, "364", "365", "366", "367"),
            q("general", "How many hours are there in a week?", 1, "148", "168", "172", "186"),
            q("general", "What is 12 times 12?", 2, "124", "132", "144", "156"),
            q("general", "How many sides does a hexagon have?", 1, "Five", "Six", "Seven", "Eight"),
            q("general", "Which colour do you get by mixing blue and yellow?", 0, "Green", "Orange", "Purple", "Brown"),
            q("general", "How many players does a cricket team have on the field?", 2, "Nine", "Ten", "Eleven", "Twelve"),
            q("general", "What is the square root of 81?", 1, "8", "9", "7", "11"),
            q("general", "Which is the smallest prime number?", 2, "0", "1", "2", "3"),
            q("general", "Who is credited with inventing the telephone?", 1,
                    "Thomas Edison", "Alexander Graham Bell", "Nikola Tesla", "Guglielmo Marconi"),
            q("general", "Who painted the Mona Lisa?", 0, "Leonardo da Vinci", "Pablo Picasso", "Vincent van Gogh", "Michelangelo"),
            q("general", "How many strings does a standard guitar have?", 1, "Four", "Six", "Eight", "Twelve"),
            q("general", "Which musical instrument usually has 88 keys?", 3, "Harmonium", "Veena", "Violin", "Piano")
    ));

    /** Questions spoken in Tamil: Tamil language and literature, Tamil Nadu, and general knowledge. */
    public static final List<QuizQuestion> TAMIL = Collections.unmodifiableList(Arrays.asList(
            q("tamilnadu", "தமிழ்நாட்டின் தலைநகரம் எது?", 1, "மதுரை", "சென்னை", "கோயம்புத்தூர்", "திருச்சி"),
            q("tamil", "திருக்குறளை எழுதியவர் யார்?", 1, "கம்பர்", "திருவள்ளுவர்", "இளங்கோவடிகள்", "ஔவையார்"),
            q("tamil", "திருக்குறளில் எத்தனை குறள்கள் உள்ளன?", 1, "1000", "1330", "1500", "1080"),
            q("tamil", "திருக்குறளில் எத்தனை அதிகாரங்கள் உள்ளன?", 1, "100", "133", "150", "108"),
            q("tamil", "சிலப்பதிகாரத்தை எழுதியவர் யார்?", 1, "சீத்தலைச் சாத்தனார்", "இளங்கோவடிகள்", "கம்பர்", "திருத்தக்கதேவர்"),
            q("tamil", "மணிமேகலையை எழுதியவர் யார்?", 1, "இளங்கோவடிகள்", "சீத்தலைச் சாத்தனார்", "கம்பர்", "பாரதியார்"),
            q("tamil", "கம்ப ராமாயணத்தை எழுதியவர் யார்?", 2, "வால்மீகி", "ஒட்டக்கூத்தர்", "கம்பர்", "புகழேந்தி"),
            q("tamilnadu", "தஞ்சை பெரிய கோயிலைக் கட்டிய மன்னர் யார்?", 0,
                    "முதலாம் ராஜராஜ சோழன்", "கரிகால சோழன்", "நரசிம்மவர்மன்", "நெடுஞ்செழியன்"),
            q("tamil", "\"யாதும் ஊரே யாவரும் கேளிர்\" என்று பாடியவர் யார்?", 1, "ஔவையார்", "கணியன் பூங்குன்றனார்", "கபிலர்", "பரணர்"),
            q("tamil", "தமிழில் உயிர் எழுத்துகள் எத்தனை?", 1, "10", "12", "18", "30"),
            q("tamil", "தமிழில் மெய் எழுத்துகள் எத்தனை?", 2, "12", "16", "18", "216"),
            q("tamil", "தமிழ் எழுத்துகள் மொத்தம் எத்தனை?", 1, "216", "247", "256", "230"),
            q("tamil", "ஆத்திசூடியை எழுதியவர் யார்?", 3, "திருவள்ளுவர்", "பாரதிதாசன்", "கம்பர்", "ஔவையார்"),
            q("tamil", "மகாகவி என்று போற்றப்படுபவர் யார்?", 1, "பாரதிதாசன்", "சுப்பிரமணிய பாரதியார்", "கண்ணதாசன்", "வைரமுத்து"),
            q("tamil", "புரட்சிக் கவிஞர் என்று அழைக்கப்படுபவர் யார்?", 0, "பாரதிதாசன்", "பாரதியார்", "கண்ணதாசன்", "நாமக்கல் கவிஞர்"),
            q("tamilnadu", "பொங்கல் எந்தத் தமிழ் மாதத்தின் முதல் நாளில் கொண்டாடப்படுகிறது?", 2, "சித்திரை", "ஆடி", "தை", "மார்கழி"),
            q("tamilnadu", "தமிழ்ப் புத்தாண்டு எந்த மாதத்தில் தொடங்குகிறது?", 0, "சித்திரை", "தை", "ஐப்பசி", "ஆவணி"),
            q("tamilnadu", "மீனாட்சி அம்மன் கோயில் எந்த நகரில் உள்ளது?", 2, "தஞ்சாவூர்", "திருச்சி", "மதுரை", "காஞ்சிபுரம்"),
            q("tamilnadu", "தமிழ்நாட்டின் மாநில விலங்கு எது?", 1, "யானை", "நீலகிரி வரையாடு", "புலி", "புள்ளிமான்"),
            q("tamilnadu", "தமிழ்நாட்டின் மாநிலப் பறவை எது?", 1, "மயில்", "மரகதப் புறா", "கிளி", "குயில்"),
            q("tamilnadu", "தமிழ்நாட்டின் மாநில மரம் எது?", 1, "தென்னை", "பனை", "வேம்பு", "ஆலமரம்"),
            q("tamilnadu", "தமிழ்நாட்டின் மாநில மலர் எது?", 2, "தாமரை", "மல்லிகை", "செங்காந்தள்", "ரோஜா"),
            q("tamilnadu", "காவிரி ஆறு எந்தக் கடலில் கலக்கிறது?", 1, "அரபிக் கடல்", "வங்காள விரிகுடா", "செங்கடல்", "மன்னார் வளைகுடா"),
            q("tamilnadu", "இந்திய நிலப்பரப்பின் தென்கோடி முனையில் உள்ள ஊர் எது?", 2, "ராமேஸ்வரம்", "தூத்துக்குடி", "கன்னியாகுமரி", "நாகர்கோவில்"),
            q("tamilnadu", "மலைகளின் அரசி என்று அழைக்கப்படும் மலைவாசஸ்தலம் எது?", 1, "கொடைக்கானல்", "ஊட்டி", "ஏற்காடு", "வால்பாறை"),
            q("tamilnadu", "மாமல்லபுரம் சிற்பங்களை உருவாக்கியவர்கள் யார்?", 2, "சோழர்கள்", "பாண்டியர்கள்", "பல்லவர்கள்", "சேரர்கள்"),
            q("tamilnadu", "சிலம்பம் என்பது என்ன?", 1, "ஒரு நடனம்", "கம்பு சுழற்றும் தற்காப்புக் கலை", "ஒரு இசைக்கருவி", "ஒரு உணவு"),
            q("tamilnadu", "ஜல்லிக்கட்டு எந்தப் பண்டிகையோடு தொடர்புடையது?", 0, "பொங்கல்", "தீபாவளி", "கார்த்திகை தீபம்", "ஆடிப்பெருக்கு"),
            q("science", "சூரியனுக்கு மிக அருகில் உள்ள கோள் எது?", 1, "வெள்ளி", "புதன்", "செவ்வாய்", "பூமி"),
            q("science", "சிவப்புக் கோள் என்று அழைக்கப்படுவது எது?", 2, "வியாழன்", "சனி", "செவ்வாய்", "வெள்ளி"),
            q("science", "தாவரங்கள் உணவு தயாரிக்க காற்றிலிருந்து எடுத்துக்கொள்ளும் வாயு எது?", 1,
                    "ஆக்சிஜன்", "கார்பன் டை ஆக்சைடு", "நைட்ரஜன்", "ஹைட்ரஜன்"),
            q("science", "சிலந்திக்கு எத்தனை கால்கள்?", 1, "ஆறு", "எட்டு", "பத்து", "பன்னிரண்டு"),
            q("india", "இந்தியாவின் முதல் பிரதமர் யார்?", 1, "மகாத்மா காந்தி", "ஜவஹர்லால் நேரு", "வல்லபாய் படேல்", "ராஜேந்திர பிரசாத்"),
            q("india", "இந்தியா சுதந்திரம் பெற்ற ஆண்டு எது?", 1, "1942", "1947", "1950", "1952"),
            q("india", "இந்தியாவின் தேசியப் பறவை எது?", 1, "கிளி", "மயில்", "கழுகு", "அன்னம்"),
            q("general", "ஒரு வாரத்தில் எத்தனை மணி நேரம்?", 1, "148", "168", "172", "186")
    ));
}
