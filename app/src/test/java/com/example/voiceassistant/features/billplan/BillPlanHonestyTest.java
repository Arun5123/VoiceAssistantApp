package com.example.voiceassistant.features.billplan;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.billplan.BillPlanner.Money;
import com.example.voiceassistant.features.billplan.BillPlanner.Plan;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;

/** Batch 12, decision 15: no "you can afford" verdict from bills that came from SMS alone. */
public class BillPlanHonestyTest {
    private static final LocalDate T = LocalDate.of(2026, 11, 13);

    private static Plan plan() {
        return BillPlanner.build(Arrays.asList(new DueBill("electricity", "electricity", 1240, LocalDate.of(2026, 11, 14), 0, "sender", false)),
                new ArrayList<>(), new ArrayList<>(), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), T);
    }

    private static void noVerdict(String s) {
        String low = s.toLowerCase().replace("whether you can afford them", "");
        assertFalse(s, low.contains("you can afford") || low.contains("you can pay") || low.contains("yes, you") || low.contains("you have enough")
                || low.contains("you don't have enough") || low.contains("sir"));
    }

    @Test
    public void withNoSalaryTheAnswerStatesWhatItCannotKnowAndGivesNoVerdict() {
        String s = BillPlanText.afford(plan(), new Money(0, 0, 0, 0, 0), T, false);
        noVerdict(s);
        assertTrue(s, s.contains("come from your messages only") && s.contains("won't say whether you can afford them"));
        String none = BillPlanText.afford(plan(), null, T, false);
        noVerdict(none);
        assertTrue(none, none.contains("messages only"));
    }

    @Test
    public void withAToldSalaryTheFiguresAreTheUsersOwnButTheSmsCaveatStays() {
        String s = BillPlanText.afford(plan(), new Money(60000, 1, 0, 0, 0), T, false);
        noVerdict(s);
        assertTrue(s, s.contains("that leaves about") && s.contains("messages only"));
    }

    @Test
    public void tamilSaysTheSameAndNoSir() {
        String s = BillPlanText.afford(plan(), new Money(0, 0, 0, 0, 0), T, true);
        assertTrue(s, s.contains("மெசேஜ்களிலிருந்து மட்டும்"));
        assertFalse(s.contains("சார்"));
        noVerdict(s);
    }

    @Test
    public void thePlanAndPayOrderAnswersGiveNoAffordabilityVerdictEither() {
        noVerdict(BillPlanText.plan(plan(), BillPlanIntent.Period.MONTH, new Money(0, 0, 0, 0, 0), T, false));
        noVerdict(BillPlanText.payOrder(plan(), T, false));
    }
}
