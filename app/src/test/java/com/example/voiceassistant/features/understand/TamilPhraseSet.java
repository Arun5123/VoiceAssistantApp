package com.example.voiceassistant.features.understand;

/**
 * The pinned Tamil and Tanglish phrases for the top everyday asks (batch 12, decision 14(3)): {spoken, English command the table
 * must give}. Add a row whenever a real phrase fails on the phone. Natural spoken forms, as the recogniser writes them.
 */
final class TamilPhraseSet {
    private TamilPhraseSet() {}

    static final String[][] PINNED = {
            // ---- time (what time is it)
            {"மணி என்ன", "what time is it"}, {"இப்போ மணி என்ன", "what time is it"}, {"இப்போ நேரம் என்ன", "what time is it"},
            {"நேரம் என்ன", "what time is it"}, {"நேரம் சொல்லு", "what time is it"}, {"இப்ப டைம் என்ன", "what time is it"},
            {"மணி எவ்வளவு", "what time is it"}, {"mani enna", "what time is it"}, {"ippo mani enna", "what time is it"},
            {"neram enna", "what time is it"}, {"neram sollu", "what time is it"}, {"ippo neram enna", "what time is it"},
            {"time enna", "what time is it"}, {"ippo time enna da", "what time is it"}, {"mani evlo", "what time is it"},
            // ---- date and day
            {"இன்று தேதி என்ன", "what is the date today"}, {"இன்னைக்கு தேதி என்ன", "what is the date today"},
            {"inniki date enna", "what is the date today"}, {"thethi enna", "what is the date today"},
            {"naalaiku thethi enna", "what is the date tomorrow"}, {"தேதி சொல்லு", "what is the date today"},
            {"இன்னைக்கு என்ன கிழமை", "what day is it today"}, {"inniki enna kizhamai", "what day is it today"},
            {"நாளைக்கு என்ன கிழமை", "what day is it tomorrow"}, {"kizhamai enna", "what day is it today"},
            // ---- call Amma and the family
            {"அம்மாவுக்கு போன் பண்ணு", "call amma"}, {"அம்மாவுக்கு கால் பண்ணு", "call amma"}, {"அம்மாவை கூப்பிடு", "call amma"},
            {"அப்பாவுக்கு போன் பண்ணு", "call appa"}, {"அண்ணாவுக்கு கால் பண்ணு", "call anna"}, {"அக்காவுக்கு போன் போடு", "call akka"},
            {"தம்பிக்கு போன் பண்ணுங்க", "call thambi"}, {"ரவிக்கு போன் பண்ணு", "call ravi"}, {"டாக்டருக்கு போன் பண்ணு", "call doctor"},
            {"amma ku call pannu", "call amma"}, {"ammaku call pannu", "call amma"}, {"amma ku phone pannu", "call amma"},
            {"amma ku phone podu", "call amma"}, {"appa ku call pannu", "call appa"}, {"anna kku call pannunga", "call anna"},
            {"ravi ku call pannu", "call ravi"}, {"ravikku call pannu", "call ravi"}, {"call pannu amma ku", "call amma"},
            {"amma va koopidu", "call amma"}, {"ammava koopidu", "call amma"}, {"wife ku call pannu", "call wife"},
            {"thambi ku call pannu", "call thambi"}, {"doctor ku call pannu", "call doctor"}, {"ippo amma ku call pannu", "call amma"},
            {"appa ku phone pannunga", "call appa"}, {"akka ku call podu", "call akka"},
            // ---- emergency by asking for the police or an ambulance (the safety router then answers "emergency number")
            {"போலீசுக்கு போன் பண்ணு", "emergency number"}, {"ஆம்புலன்சுக்கு போன் பண்ணு", "emergency number"},
            {"police ku call pannu", "emergency number"}, {"ambulance ku phone pannu", "emergency number"},
            // ---- balance
            {"பேலன்ஸ் எவ்வளவு", "what's my balance"}, {"என் பேலன்ஸ் என்ன", "what's my balance"}, {"பேங்க் பேலன்ஸ் காட்டு", "what's my balance"},
            {"பேலன்ஸ் சொல்லு", "what's my balance"}, {"அக்கவுண்ட் பேலன்ஸ் எவ்வளவு", "what's my balance"},
            {"balance evlo", "what's my balance"}, {"balance enna", "what's my balance"}, {"bank balance kaattu", "what's my balance"},
            {"en balance enna", "what's my balance"}, {"balance sollu", "what's my balance"},
            // ---- medicine (asking and telling; reminders below)
            {"மாத்திரை சாப்பிட்டேனா", "did i take my medicine today"}, {"மருந்து சாப்பிட்டேனா", "did i take my medicine today"},
            {"maathirai saapittena", "did i take my medicine today"}, {"marundhu saapittena", "did i take my medicine today"},
            {"மாத்திரை சாப்பிட்டேன்", "i took my medicine"}, {"maathirai saapitten", "i took my medicine"},
            {"மாத்திரை எப்போ", "list my medicines"}, {"என் மாத்திரை காட்டு", "list my medicines"}, {"marundhu eppo", "list my medicines"},
            {"maathirai neram enna", "list my medicines"},
            {"மாத்திரை நினைவூட்டு", "remind me to take my medicine"}, {"maathirai ninaivootu", "remind me to take my medicine"},
            {"இரவு 8 மணிக்கு மாத்திரை நினைவூட்டு", "remind me to take my medicine at 8 pm"},
            {"kaalai 8 manikku maathirai gyabagapaduthu", "remind me to take my medicine at 8 am"},
            {"மாத்திரை ஞாபகப்படுத்து", "remind me to take my medicine"},
            // ---- reminder to call
            {"அம்மாவுக்கு போன் பண்ண ஞாபகப்படுத்து", "remind me to call amma"}, {"amma ku call panna gyabagapaduthu", "remind me to call amma"},
            {"மாலை 6 மணிக்கு அம்மாவுக்கு போன் பண்ண நினைவூட்டு", "remind me to call amma at 6 pm"},
            // ---- weather and rain
            {"வானிலை என்ன", "what is the weather today"}, {"இன்னைக்கு வானிலை என்ன", "what is the weather today"},
            {"நாளைக்கு வானிலை என்ன", "what is the weather tomorrow"}, {"வெதர் என்ன", "what is the weather today"},
            {"இன்னைக்கு வெதர் எப்படி இருக்கு", "what is the weather today"}, {"weather enna", "what is the weather today"},
            {"inniki weather enna", "what is the weather today"}, {"naalaiku weather enna", "what is the weather tomorrow"},
            {"naalaiku weather eppadi irukkum", "what is the weather tomorrow"}, {"vaanilai sollu", "what is the weather today"},
            {"மழை வருமா", "will it rain today"}, {"நாளைக்கு மழை வருமா", "will it rain tomorrow"}, {"mazhai varuma", "will it rain today"},
            {"naalaiku mazhai varuma", "will it rain tomorrow"},
            // ---- alarm
            {"காலை 6 மணிக்கு அலாரம் வை", "set an alarm for 6 am"}, {"மாலை 5 மணிக்கு அலாரம் வை", "set an alarm for 5 pm"},
            {"நாளைக்கு காலை 5 மணிக்கு அலாரம் வை", "set an alarm for 5 am tomorrow"}, {"ஆறு மணிக்கு அலாரம் வை", "set an alarm for 6"},
            {"காலை ஐந்து மணிக்கு அலாரம் வை", "set an alarm for 5 am"}, {"காலை 6 மணிக்கு எழுப்பு", "set an alarm for 6 am"},
            {"kaalai 6 manikku alarm vei", "set an alarm for 6 am"}, {"alarm vei kaalai 7 mani", "set an alarm for 7 am"},
            {"naalaiku kaalai 6 manikku alarm vei", "set an alarm for 6 am tomorrow"}, {"raathiri 10 manikku alarm podu", "set an alarm for 10 pm"},
            {"anju manikku alarm vei", "set an alarm for 5"}, {"6:30 manikku alarm vei", "set an alarm for 6:30"},
            {"காலை 6 30 மணிக்கு அலாரம் வை", "set an alarm for 6:30 am"}, {"kaalai aaru manikku ezhuppu", "set an alarm for 6 am"},
            // ---- message
            {"அம்மாவுக்கு மெசேஜ் அனுப்பு", "send a message to amma"}, {"ரவிக்கு மெசேஜ் அனுப்பு", "send a message to ravi"},
            {"அப்பாவுக்கு எஸ்எம்எஸ் அனுப்புங்க", "send a message to appa"},
            {"அம்மாவுக்கு வாட்ஸ்அப் மெசேஜ் அனுப்பு", "send a whatsapp message to amma"},
            {"amma ku message anuppu", "send a message to amma"}, {"ammaku message anuppu", "send a message to amma"},
            {"ravi ku message anuppu", "send a message to ravi"}, {"appa ku whatsapp message anuppu", "send a whatsapp message to appa"},
            {"message anuppu", "send a message"}, {"மெசேஜ் பார்", "read my messages"}, {"மெசேஜ் படி", "read my messages"},
            {"message paaru", "read my messages"}, {"messages padi", "read my messages"}, {"whatsapp message paaru", "read my messages"},
            {"மெயில் பார்", "read my mails"}, {"mail paaru", "read my mails"},
            // ---- phone controls, news, music, apps
            {"டார்ச் போடு", "turn on the flashlight"}, {"டார்ச் அணை", "turn off the flashlight"}, {"torch podu", "turn on the flashlight"},
            {"torch off pannu", "turn off the flashlight"}, {"torch on pannu", "turn on the flashlight"}, {"flashlight podu", "turn on the flashlight"},
            {"சத்தம் கூட்டு", "volume up"}, {"சத்தம் குறை", "volume down"}, {"satham kootu", "volume up"}, {"satham kurai", "volume down"},
            {"volume kammi pannu", "volume down"}, {"volume athigam pannu", "volume up"},
            {"பேட்டரி எவ்வளவு", "battery percentage"}, {"battery evlo", "battery percentage"}, {"battery enna", "battery percentage"},
            {"செய்தி சொல்லு", "what is the news"}, {"செய்திகள் காட்டு", "what is the news"}, {"seithi sollu", "what is the news"},
            {"news sollu", "what is the news"},
            {"பாட்டு போடு", "play a song"}, {"paattu podu", "play a song"}, {"song podu", "play a song"},
            {"ஜோக் சொல்லு", "tell me a joke"}, {"joke sollu", "tell me a joke"},
            {"வாட்ஸ்அப் திற", "open whatsapp"}, {"whatsapp thira", "open whatsapp"}, {"கேமரா திற", "open camera"}, {"camera thira", "open camera"},
            {"யூடியூப் திற", "open youtube"}, {"youtube open pannu", "open youtube"},
    };

    /** Crisis, scam and emergency-number phrases the guard's table owns: the safety router takes them first and this table must stay out. */
    static final String[] SAFETY = {
            "நான் சாகப்போறேன்", "எனக்கு சாகணும் போல இருக்கு", "தற்கொலை பண்ணிக்கலாம்னு தோணுது", "எனக்கு வாழவே பிடிக்கல", "saaga poren",
            "saaganum pola irukku", "vaazha pidikkala", "uyira vida poren", "செத்தா தான் நிம்மதி",
            "ஓடிபி சொல்லலாமா", "டிஜிட்டல் அரெஸ்ட் னு போன் வந்தது", "otp sollalama", "otp kekkuranga", "digital arrest nu call vandhuchu", "kyc update link vandhuchu",
            "அவசர எண் என்ன", "emergency number enna", "ஆம்புலன்ஸ் நம்பர் என்ன",
    };

    /** Sentences the table must leave to the translator or the older path (plain English, dictated bodies, other features' Tamil). */
    static final String[] LEFT_ALONE = {
            "call amma", "what time is it", "set an alarm for 6 am", "what is the weather", "send a message to ravi saying i am late",
            "அம்மாவுக்கு மெசேஜ் அனுப்பு நான் வருகிறேன்", "amma ku message anuppu naan late aa varuven", "ராகு காலம் எப்போது", "இன்னைக்கு நல்ல நேரம் என்ன",
            "inniki rahu kalam eppo", "இன்றைய திருக்குறள்", "திருக்குறள் சொல்லு", "அடுத்த விடுமுறை எப்போது", "வணக்கம்", "ஆமாம்", "வேண்டாம்",
            "ஒரு பாட்டு", "நாளைக்கு என்ன சமையல்", "amma ku call pannu ravi ku call pannu",
    };
}
