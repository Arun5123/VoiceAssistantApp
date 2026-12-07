package com.example.voiceassistant.features.friend;

/** What a friend says on their own: past midnight, a long stretch on the phone. Pure. */
final class NudgeText {
    private NudgeText() {}

    static Line lateNight(String name, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        return pick.of("nudge.night",
                Line.of("நடுராத்திரி ஆகிவிட்டது" + n + ". நாளை சிரமமாக இருக்கும், தூங்கலாமே?", "It's past midnight" + n + ". Tomorrow-you will thank you if you sleep now."),
                Line.of("இன்னும் முழித்திருக்கிறீர்களா" + n + "? எல்லாம் காலையில் சிறியதாகத் தெரியும். போய் தூங்குங்கள்.", "Still up" + n + "? Most things look smaller after sleep. Go rest."),
                Line.of("நேரம் நடுராத்திரி தாண்டிவிட்டது. தூக்கம்தான் இப்போது உங்களுக்குத் தேவை.", "It's late late. Sleep is the best thing you can do for yourself right now."));
    }

    static Line stretch(String name, int hours, Pick pick) {
        String n = name == null || name.isEmpty() ? "" : ", " + name;
        String h = hours + (hours == 1 ? " hour" : " hours");
        return pick.of("nudge.stretch",
                Line.of("சுமார் " + hours + " மணி நேரமாக போனிலேயே இருக்கிறீர்கள்" + n + ". எழுந்து தண்ணீர் குடித்து கொஞ்சம் நீட்டி நிமிருங்கள்.", "You've been on your phone for about " + h + n + ". Stand up, drink some water, stretch for a minute."),
                Line.of(hours + " மணி நேரம் ஆகிறது" + n + ". கண்களுக்கும் கழுத்துக்கும் ஓய்வு கொடுங்கள்.", "That's about " + h + " straight" + n + ". Give your eyes and neck a break."),
                Line.of("நீண்ட நேரம் ஆகிவிட்டது" + n + ". இரண்டு நிமிடம் நடந்துவிட்டு வாருங்கள்.", "Long stretch" + n + ". Walk around for two minutes, I'll be here."));
    }
}
