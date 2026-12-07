package com.example.voiceassistant.features.easy;

import java.util.regex.Pattern;

/**
 * Plain-language guide to common papers, schemes and helplines (pure Java data).
 * AS_OF: facts were checked on 14 November 2026 against official sources where marked "verified" in the
 * comment above each item; the rest is written in general terms on purpose (no figures that could be stale)
 * and always sends the person to the office or helpline to confirm. Rules and amounts change.
 */
public final class GovtGuide {
    private GovtGuide() {}

    public static final String AS_OF = "14 November 2026";
    public static final Say AS_OF_SAY = new Say("This is as on 14 November 2026. Rules can change, so ask at the office to be sure.",
            "இது 2026 நவம்பர் 14 நிலவரம். விதிகள் மாறலாம், அதனால் அலுவலகத்தில் ஒருமுறை கேட்டு உறுதி செய்யுங்கள்.");

    public enum Topic { RATION, AADHAAR, PAN, PENSION, PM_KISAN, AYUSHMAN, CMCHIS, TN_SCHEMES, HELPLINES, CYBER }

    private static Say s(String en, String ta) {
        return new Say(en, ta);
    }

    public static Say about(Topic t) {
        switch (t) {
            case RATION:
                // general; official helpline number not verified, so none is given
                return s("A ration card gets your family rice and other food from the ration shop at a low price. To get one or to add a name, go to the taluk supply office, or ask at an e-Sevai centre. "
                                + "Usually they ask for Aadhaar of everyone in the family, an address proof and a photo of the head of the family. Ask there for the exact list.",
                        "ரேஷன் கார்டு இருந்தால் குடும்பத்துக்கு அரிசி போன்ற உணவுப் பொருட்கள் ரேஷன் கடையில் குறைந்த விலையில் கிடைக்கும். புதிதாக வாங்க அல்லது பெயர் சேர்க்க வட்ட வழங்கல் அலுவலகத்துக்குப் போங்கள், அல்லது இ-சேவை மையத்தில் கேளுங்கள். "
                                + "பொதுவாக குடும்பத்தில் எல்லோருடைய ஆதார், முகவரிச் சான்று, குடும்பத் தலைவரின் போட்டோ கேட்பார்கள். சரியான பட்டியலை அங்கே கேளுங்கள்.");
            case AADHAAR:
                // verified 14 Nov 2026: UIDAI toll free 1947 (uidai.gov.in contact page, PIB)
                return s("Aadhaar is your identity number. To change your address or name, or to link a new mobile number, go to an Aadhaar centre and carry your original papers. "
                                + "For help, call the Aadhaar helpline, 1947. It is free.",
                        "ஆதார் உங்கள் அடையாள எண். முகவரி, பெயர் மாற்ற அல்லது புதிய மொபைல் எண்ணை இணைக்க ஆதார் மையத்துக்கு உங்கள் அசல் ஆவணங்களுடன் போங்கள். "
                                + "உதவிக்கு ஆதார் உதவி எண் 1947 க்கு அழையுங்கள். இது இலவசம்.");
            case PAN:
                return s("A PAN card is needed for tax and for some bank work. You can apply on the Income Tax website, or at a PAN centre. You need your Aadhaar and the phone number linked with it. "
                                + "Ask at the PAN centre what it costs. Never give your PAN details to a caller.",
                        "வரி மற்றும் சில வங்கி வேலைகளுக்கு PAN கார்டு தேவை. வருமான வரித் தளத்திலோ PAN மையத்திலோ விண்ணப்பிக்கலாம். ஆதாரும் அதனுடன் இணைந்த போன் எண்ணும் வேண்டும். "
                                + "எவ்வளவு ஆகும் என்று PAN மையத்தில் கேளுங்கள். போனில் அழைப்பவருக்கு PAN விவரம் கொடுக்காதீர்கள்.");
            case PENSION:
                // verified 14 Nov 2026: Elderline 14567 (PIB, Ministry of Social Justice); pension amount deliberately not stated
                return s("Elderly people with low income can get an old age pension from the government. Go to the taluk office, your village office, or an e-Sevai centre. "
                                + "Take your age proof, Aadhaar, ration card and a bank passbook. The amount and rules change, so ask there. "
                                + "The senior citizens helpline, 14567, is free and open from eight in the morning to eight at night.",
                        "குறைந்த வருமானம் உள்ள முதியவர்களுக்கு அரசு முதியோர் ஓய்வூதியம் தருகிறது. வட்ட அலுவலகம், கிராம நிர்வாக அலுவலகம் அல்லது இ-சேவை மையத்துக்குப் போங்கள். "
                                + "வயதுச் சான்று, ஆதார், ரேஷன் கார்டு, வங்கிப் புத்தகம் எடுத்துப் போங்கள். தொகை, விதிகள் மாறும், அங்கே கேளுங்கள். "
                                + "முதியோர் உதவி எண் 14567 இலவசம், காலை எட்டு முதல் இரவு எட்டு வரை.");
            case PM_KISAN:
                // verified 14 Nov 2026: Rs 6000 a year in three Rs 2000 instalments for farmer families (PIB); continued for 2026-27 to 2030-31 (PIB cabinet note);
                // helpline 155261 / 1800-115-526 from PIB (2020) and the PM-Kisan portal listing; the portal itself could not be opened today
                return s("PM-Kisan gives farmer families who have farm land six thousand rupees a year, in three payments of two thousand rupees, straight into the bank account. "
                                + "Some people are not eligible, for example those who pay income tax. You need Aadhaar, land papers and a bank account linked with Aadhaar, and the e-KYC done. "
                                + "Apply at the village office or a common service centre. Helpline: 155261 or 1800 115 526.",
                        "நிலம் உள்ள விவசாயக் குடும்பங்களுக்கு PM-Kisan வருடத்துக்கு ஆறாயிரம் ரூபாய், இரண்டாயிரம் வீதம் மூன்று முறை நேரடியாக வங்கிக் கணக்கில் தருகிறது. "
                                + "வருமான வரி கட்டுபவர் போன்ற சிலர் இதற்குத் தகுதி இல்லை. ஆதார், நில ஆவணம், ஆதார் இணைந்த வங்கிக் கணக்கு, e-KYC வேண்டும். "
                                + "கிராம நிர்வாக அலுவலகம் அல்லது பொது சேவை மையத்தில் விண்ணப்பிக்கலாம். உதவி எண்: 155261 அல்லது 1800 115 526.");
            case AYUSHMAN:
                // verified 14 Nov 2026: Rs 5 lakh per family per year (NHA, PIB); 70+ Vay Vandana card Rs 5 lakh regardless of income (PIB, 29 Oct 2024); helpline 14555 (PIB)
                return s("Ayushman Bharat pays up to five lakh rupees a year for hospital treatment of eligible families in listed hospitals. "
                                + "Everyone aged seventy or more can get the Vay Vandana card for five lakh rupees, whatever their income. "
                                + "Carry your Aadhaar. You can enrol at a listed hospital, a common service centre, or in the Ayushman app. Helpline: 14555.",
                        "தகுதியுள்ள குடும்பங்களுக்கு பட்டியலில் உள்ள மருத்துவமனைகளில் வருடத்துக்கு ஐந்து லட்சம் ரூபாய் வரை சிகிச்சைச் செலவை ஆயுஷ்மான் பாரத் ஏற்கிறது. "
                                + "எழுபது வயது அல்லது அதற்கு மேல் உள்ள எல்லோரும் வருமானம் எதுவாக இருந்தாலும் ஐந்து லட்சத்துக்கான வய வந்தனா கார்டு பெறலாம். "
                                + "ஆதாரை எடுத்துப் போங்கள். பட்டியலில் உள்ள மருத்துவமனை, பொது சேவை மையம் அல்லது ஆயுஷ்மான் ஆப்பில் சேரலாம். உதவி எண்: 14555.");
            case CMCHIS:
                // verified 14 Nov 2026: helpline 1800 425 3993, Mon-Sat 10 to 6 (cmchistn.com); income limit and cover amount NOT verified, so not stated
                return s("The Chief Minister's health insurance scheme of Tamil Nadu pays for treatment in listed hospitals for families who qualify. "
                                + "I do not have the exact income limit or amount, so please ask on the helpline, 1800 425 3993. It is free and open Monday to Saturday, ten in the morning to six in the evening. "
                                + "Usually your family card and Aadhaar are needed.",
                        "தமிழ்நாடு முதலமைச்சரின் மருத்துவக் காப்பீட்டுத் திட்டம், தகுதி உள்ள குடும்பங்களுக்குப் பட்டியலில் உள்ள மருத்துவமனைகளில் சிகிச்சைச் செலவை ஏற்கிறது. "
                                + "சரியான வருமான வரம்பு, தொகை என்னிடம் இல்லை, அதனால் உதவி எண் 1800 425 3993 இல் கேளுங்கள். இது இலவசம், திங்கள் முதல் சனி, காலை பத்து முதல் மாலை ஆறு வரை. "
                                + "பொதுவாக குடும்ப அட்டை, ஆதார் வேண்டும்.");
            case TN_SCHEMES:
                return s("There are many schemes for people in Tamil Nadu, for health, food, pension and farming. They change from time to time, so I do not want to tell you something old. "
                                + "Ask at the e-Sevai centre or the taluk office which ones you can get. Or tell me one name, like ration card, pension or health insurance, and I will tell you what I know.",
                        "தமிழ்நாட்டில் மருத்துவம், உணவு, ஓய்வூதியம், விவசாயம் என்று பல திட்டங்கள் இருக்கின்றன. அவை அவ்வப்போது மாறும், அதனால் பழைய தகவலைச் சொல்ல விரும்பவில்லை. "
                                + "எந்தத் திட்டம் உங்களுக்குக் கிடைக்கும் என்று இ-சேவை மையம் அல்லது வட்ட அலுவலகத்தில் கேளுங்கள். அல்லது ரேஷன் கார்டு, ஓய்வூதியம், மருத்துவக் காப்பீடு என்று ஒரு பெயரைச் சொல்லுங்கள், எனக்குத் தெரிந்ததைச் சொல்கிறேன்.");
            case CYBER:
                // verified 14 Nov 2026: 1930 national cyber crime financial fraud helpline (MHA / I4C / cybercrime.gov.in)
                return s("If you lost money to a cheat, call 1930 at once. It is the national cyber crime helpline. The sooner you call, the more chance to stop the money. Also tell your bank. You can also report on cybercrime dot gov dot in.",
                        "ஏமாற்றுக்காரரிடம் பணம் இழந்தால் உடனே 1930 க்கு அழையுங்கள். இது தேசிய சைபர் குற்ற உதவி எண். எவ்வளவு சீக்கிரம் அழைக்கிறீர்களோ அவ்வளவு பணத்தை நிறுத்த வாய்ப்பு. வங்கியிடமும் சொல்லுங்கள். cybercrime dot gov dot in இலும் புகார் செய்யலாம்.");
            default:
                // 112, 1930, 14567, 1947, 14555, CMCHIS verified 14 Nov 2026; 100, 101, 108, 181, 1098 are well known and were not rechecked today
                return s("Important numbers. Emergency, 112. Police, 100. Ambulance, 108. Fire, 101. Women's helpline, 181. Child helpline, 1098. "
                                + "Cheated online, 1930. Senior citizens helpline, 14567. Aadhaar, 1947. Ayushman health cover, 14555. Tamil Nadu health insurance, 1800 425 3993.",
                        "முக்கிய எண்கள். அவசரம், 112. போலீஸ், 100. ஆம்புலன்ஸ், 108. தீயணைப்பு, 101. பெண்கள் உதவி எண், 181. குழந்தைகள் உதவி எண், 1098. "
                                + "ஆன்லைனில் ஏமாந்தால், 1930. முதியோர் உதவி எண், 14567. ஆதார், 1947. ஆயுஷ்மான் மருத்துவக் காப்பீடு, 14555. தமிழ்நாடு மருத்துவக் காப்பீடு, 1800 425 3993.");
        }
    }

    private static Pattern p(String re) {
        return Pattern.compile(re);
    }

    public static Topic topicOf(String t) {
        if (p("\\bcyber ?crime\\b|\\b1930\\b|\\bcheated (?:online|on the phone)\\b|\\blost money (?:to|in) (?:a )?(?:scam|cheat|fraud)").matcher(t).find()) return Topic.CYBER;
        if (p("\\bration card|\\bfamily card|\\bsmart card\\b.*\\bration").matcher(t).find()) return Topic.RATION;
        if (p("\\baadhaar|\\baadhar|\\bpm kisan|\\bpm-kisan|\\bpmkisan|\\bkisan samman").matcher(t).find()) {
            return p("kisan").matcher(t).find() ? Topic.PM_KISAN : Topic.AADHAAR;
        }
        if (p("\\bpan card\\b|\\bpan number\\b.*\\b(?:apply|get)\\b|\\b(?:apply|get|make) (?:a |my )?pan\\b").matcher(t).find()) return Topic.PAN;
        if (p("\\bold age pension|\\bpension (?:scheme|for|form|apply)|\\bvridha|\\bmudiyor|\\bwidow pension|\\bapply for (?:a )?pension|\\bget (?:a )?pension").matcher(t).find()) return Topic.PENSION;
        if (p("\\bayushman|\\bvay vandana|\\bpmjay|\\bpm jay\\b").matcher(t).find()) return Topic.AYUSHMAN;
        if (p("\\bcmchis\\b|\\bcm health insurance|\\bchief minister'?s? (?:health|comprehensive)|\\bhealth insurance (?:card|scheme) (?:in|of) tamil nadu|\\btamil nadu health insurance").matcher(t).find()) return Topic.CMCHIS;
        if (p("\\b(?:tamil nadu|tn) (?:government )?schemes?\\b|\\bgovernment schemes? (?:for|in)\\b|\\bwhich (?:government )?schemes? (?:can|do|am)|\\bschemes for (?:old|senior|elderly|poor|farmers|women)").matcher(t).find()) return Topic.TN_SCHEMES;
        if (p("\\b(?:important|emergency|helpline|help line) (?:phone )?numbers?\\b|\\bpolice number\\b|\\bambulance number\\b|\\bfire (?:service )?number\\b|\\bsenior citizens? (?:help ?line|number)\\b|\\bwhat number (?:do i call|should i call)\\b").matcher(t).find()) return Topic.HELPLINES;
        return null;
    }
}
