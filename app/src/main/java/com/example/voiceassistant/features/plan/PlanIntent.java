package com.example.voiceassistant.features.plan;

import java.util.regex.Pattern;

/** BUG-26: "what's my data balance", "how much data is left", "my talktime", "main balance". Whole sentences only; plain "my balance" stays the bank's. */
final class PlanIntent {
    private PlanIntent() {}

    enum Kind { DATA, TALKTIME, VALIDITY }

    private static final int F = Pattern.CASE_INSENSITIVE;
    private static final String LEAD = "^(?:please |can you |could you |tell me |show me |check |check my |check the )*";
    private static final Pattern DATA = Pattern.compile(LEAD + "(?:"
            + "(?:what(?:'s| is)|whats) (?:my |the )?(?:mobile |internet |sim |phone |pack |plan )?data (?:balance|left|remaining|pack balance)"
            + "|(?:my |the )?(?:mobile |internet |sim |phone )?data (?:balance|left|remaining|pack balance)"
            + "|how much (?:mobile |internet |sim |phone )?data (?:is |do i have |have i got |do i still have )?(?:left|remaining)(?: today| for today| in my plan| on my sim)?"
            + "|how much (?:mobile |internet )?data do i have(?: left| remaining)?(?: today)?"
            + "|how much (?:mobile |internet )?data (?:is )?(?:left|remaining) (?:in|on) my (?:plan|sim|phone|pack)"
            + "|(?:my )?remaining (?:mobile )?data"
            + "|how much internet (?:is |do i have )?(?:left|remaining)"
            + ")(?: please| now| today)?$", F);
    private static final Pattern TALKTIME = Pattern.compile(LEAD + "(?:"
            + "(?:what(?:'s| is)|whats) (?:my |the )?(?:talk ?time|main|sim|prepaid|recharge|mobile) balance"
            + "|(?:what(?:'s| is)|whats) (?:my |the )?talk ?time(?: left| balance)?"
            + "|(?:my |the )?(?:talk ?time|main|sim|prepaid|recharge|mobile) balance"
            + "|(?:my )?talk ?time(?: left| remaining)?"
            + "|how much (?:talk ?time|balance) (?:is |do i have |have i got )?(?:left|remaining)(?: on my (?:sim|phone|number))?"
            + "|how much talk ?time do i have(?: left)?"
            + ")(?: please| now| today)?$", F);
    private static final Pattern VALIDITY = Pattern.compile(LEAD + "(?:"
            + "(?:what(?:'s| is)|whats) (?:my |the )?(?:plan|recharge|sim) validity"
            + "|(?:my |the )?(?:plan|recharge|sim) validity(?: left)?"
            + "|when (?:does|will) my (?:plan|recharge|sim|prepaid plan|data pack) (?:expire|end|run out)"
            + "|how many days (?:are )?left (?:in|on) my (?:plan|recharge|pack)"
            + ")(?: please)?$", F);

    static Kind classify(String command) {
        if (command == null) return null;
        String c = command.trim();
        if (DATA.matcher(c).matches()) return Kind.DATA;
        if (TALKTIME.matcher(c).matches()) return Kind.TALKTIME;
        if (VALIDITY.matcher(c).matches()) return Kind.VALIDITY;
        return null;
    }
}
