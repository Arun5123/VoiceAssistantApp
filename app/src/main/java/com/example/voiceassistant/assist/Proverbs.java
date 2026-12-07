package com.example.voiceassistant.assist;

import java.util.Calendar;

/** A Thirukkural couplet or proverb for greetings; the same one all day, a new one each day. */
public final class Proverbs {
    private Proverbs() {}

    private static final String[] TAMIL = {
            "அகர முதல எழுத்தெல்லாம் ஆதி பகவன் முதற்றே உலகு. — திருக்குறள் 1",
            "கற்க கசடறக் கற்பவை கற்றபின் நிற்க அதற்குத் தக. — திருக்குறள் 391",
            "உள்ளுவ தெல்லாம் உயர்வுள்ளல் மற்றது தள்ளினுந் தள்ளாமை நீர்த்து. — திருக்குறள் 596",
            "முயற்சி திருவினை ஆக்கும் முயற்றின்மை இன்மை புகுத்தி விடும். — திருக்குறள் 616",
            "இனிய உளவாக இன்னாத கூறல் கனியிருப்பக் காய்கவர்ந் தற்று. — திருக்குறள் 100",
            "தெய்வத்தான் ஆகா தெனினும் முயற்சிதன் மெய்வருத்தக் கூலி தரும். — திருக்குறள் 619",
            "எண்ணித் துணிக கருமம் துணிந்தபின் எண்ணுவம் என்பது இழுக்கு. — திருக்குறள் 467",
            "ஒழுக்கம் விழுப்பந் தரலான் ஒழுக்கம் உயிரினும் ஓம்பப் படும். — திருக்குறள் 131",
            "காலத்தி னாற்செய்த நன்றி சிறிதெனினும் ஞாலத்தின் மாணப் பெரிது. — திருக்குறள் 102",
            "யாதும் ஊரே யாவரும் கேளிர். — கணியன் பூங்குன்றனார்",
            "முயற்சி உடையார் இகழ்ச்சி அடையார்.",
            "சிறு துளி பெரு வெள்ளம்.",
    };

    private static final String[] ENGLISH = {
            "Thiruvalluvar said: effort brings prosperity, while idleness brings poverty.",
            "Thiruvalluvar said: learn thoroughly, and then live by what you have learned.",
            "Thiruvalluvar said: think before you act; thinking after acting is a mistake.",
            "Thiruvalluvar said: a timely help, however small, is greater than the world.",
            "Every expert was once a beginner.",
            "Small daily improvements lead to stunning results.",
            "The secret of getting ahead is getting started.",
            "Well begun is half done.",
            "Discipline is choosing between what you want now and what you want most.",
            "Do something today that your future self will thank you for.",
            "Little drops of water make the mighty ocean.",
            "Every place is home, and everyone is kin. That's ancient Tamil wisdom.",
    };

    public static String ofTheDay(boolean tamil) {
        int day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        String[] list = tamil ? TAMIL : ENGLISH;
        return list[day % list.length];
    }
}
