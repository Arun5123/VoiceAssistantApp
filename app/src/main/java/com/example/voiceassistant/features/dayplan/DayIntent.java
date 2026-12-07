package com.example.voiceassistant.features.dayplan;

import java.util.regex.Pattern;

/**
 * Day-planning phrases (pure Java, normalized English in). "Brief me" belongs to the briefing; "plan my day" is the day plan
 * feature and are not matched here; "what's next" alone stays the media button, so "next" needs a day word.
 */
public final class DayIntent {
    private DayIntent() {}

    public enum Type { PLAN_REST, PLAN_TOMORROW, NEXT, NOW, RECAP, FORGOT }


    private static final Pattern PLAN_REST = Pattern.compile("^(?:ok |please |jarvis )*(?:"
            + "(?:plan|organi[sz]e|sort out|map out|lay out) (?:out )?(?:the )?rest of (?:my |the )?(?:day|today)"
            + "|(?:plan|organi[sz]e) my (?:afternoon|evening)"
            + "|(?:make|give|build|create|prepare) (?:me )?a plan for (?:my |the |the rest of my |the rest of the )?(?:day|today|afternoon|evening)"
            + "|help me plan (?:the rest of )?my day"
            + "|(?:plan|organi[sz]e) my day(?: today)?"
            + "|what(?:'s| is| else is)? (?:left|remaining) (?:for |on |in )?(?:my )?(?:today|the day|my day|my schedule|my list)"
            + "|what (?:else )?(?:do i have|have i got) left(?: for)?(?: today| in the day)?"
            + "|how(?:'s| is) the rest of my day(?: looking| going to be| look| like)?"
            + ")(?: today)?$");

    private static final Pattern PLAN_TOMORROW = Pattern.compile("^(?:ok |please |jarvis )*(?:"
            + "(?:plan|organi[sz]e|sort out) (?:my )?tomorrow(?:'s day)?"
            + "|(?:plan|prepare) for tomorrow"
            + "|(?:what(?:'s| is)|show|give me) (?:my )?plan for tomorrow"
            + "|(?:what does|how does) tomorrow(?:'s day)? look(?: like)?(?: for me)?"
            + "|(?:make|give) (?:me )?a plan for tomorrow"
            + ")$");

    private static final Pattern NEXT = Pattern.compile("^(?:ok |please |jarvis )*(?:"
            + "what(?:'s| is) (?:next|coming up|up next) (?:for me|on my (?:schedule|agenda|calendar|list|plan|day|to do list)|today|in my day|this (?:morning|afternoon|evening))"
            + "|what do i have (?:coming up|next)(?: today)?"
            + "|what(?:'s| is) my next (?:thing|task|item|commitment|to do)"
            + "|what(?:'s| is) on my plate next"
            + ")$");

    private static final Pattern NOW = Pattern.compile("^(?:ok |please |jarvis |so )*(?:"
            + "what should i do (?:now|next|first|right now)"
            + "|what do i do next"
            + "|what(?:'s| is) the best use of my (?:time|next hour)"
            + "|what can i do right now"
            + ")$");

    private static final Pattern RECAP = Pattern.compile("^(?:ok |please |jarvis )*(?:"
            + "(?:recap|sum up|review|wrap up|summari[sz]e) (?:my |the )?(?:day|today)"
            + "|(?:day|evening|end of day|end of the day|today'?s?) recap"
            + "|recap of (?:my |the |today'?s )?(?:day|today)"
            + "|(?:give me )?(?:a )?(?:day |evening )?recap(?: of today| of the day)?"
            + "|how did (?:my|the) day go"
            + ")$");

    private static final Pattern FORGOT = Pattern.compile("^(?:ok |please |jarvis )*(?:"
            + "(?:did i|have i) forg[eo]t(?:ten)? anything(?: today)?"
            + "|(?:is there )?anything (?:else )?(?:that )?i (?:forgot|forgotten|might have forgotten|may have forgotten|should not forget|shouldn't forget)(?: today)?"
            + "|what (?:did|have) i forg[eo]t(?:ten)?(?: today)?"
            + "|am i forgetting anything(?: today)?"
            + "|is there anything i(?:'m| am) forgetting"
            + "|anything pending(?: for today| today)?"
            + "|anything i(?:'ve| have) missed (?:to do )?today"
            + ")$");

    public static Type parse(String command) {
        if (command == null) return null;
        String c = command.trim();
        if (c.isEmpty() || c.length() > 90) return null;
        if (PLAN_TOMORROW.matcher(c).matches()) return Type.PLAN_TOMORROW;
        if (PLAN_REST.matcher(c).matches()) return Type.PLAN_REST;
        if (NOW.matcher(c).matches()) return Type.NOW;
        if (NEXT.matcher(c).matches()) return Type.NEXT;
        if (c.contains("work") && c.contains("day")) return null;
        if (RECAP.matcher(c).matches()) return Type.RECAP;
        if (FORGOT.matcher(c).matches()) return Type.FORGOT;
        return null;
    }
}
