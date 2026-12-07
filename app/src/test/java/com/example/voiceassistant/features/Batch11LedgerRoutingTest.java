package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The messages-and-money phrases reach LedgerFeature, and everything next to them keeps the owner it had before the
 * ledger existed (checked by asking the registry with LedgerFeature left out).
 */
public class Batch11LedgerRoutingTest {
    private static final List<String> OURS = Arrays.asList(
            "what's my balance", "what is my balance", "my balance", "check my balance", "bank balance", "balance in HDFC", "HDFC balance", "what's my SBI balance",
            "how much do I have in all accounts", "how much money do I have", "how much is in my account", "balance in the account ending 1234", "what's the balance in my salary account",
            "what was credited today", "what was credited this week", "what was credited this month", "any credits today", "what money came into my account",
            "what was debited from SBI yesterday", "any debits today", "what was deducted today", "how much was debited this week",
            "who paid me this month", "who sent me money", "show my last 5 transactions", "last transaction", "show my transactions", "recent transactions", "latest transactions in HDFC",
            "total credited and debited this month", "credits and debits this month", "total credits this month", "money in and money out this month",
            "did my salary come", "has my salary been credited", "was my salary credited this month",
            "any spam messages today", "how many spam messages", "how many promotional messages this week", "promotional messages today", "sort my messages", "organise my messages",
            "the account ending 1234 is my salary account", "tell me my balance after every transaction", "stop telling me my balance after every transaction",
            "stop transaction notifications", "turn on transaction notifications",
            "show my messages", "open my money book", "open messages and money", "update my money book", "delete my money book");

    /** Neighbours: whoever owned them before must still own them. */
    private static final List<String> NEIGHBOURS = Arrays.asList(
            "how much did I spend", "how much did I spend this month", "how much did I spend on food", "where did my money go", "my biggest expenses this month", "any unusual spending",
            "my bills", "any bills due", "upcoming bills", "pay my bills", "plan my bills this month", "can I afford my bills", "when is my electricity bill due",
            "read my messages", "any unread messages", "any new messages", "read my notifications", "read my emails", "what did I miss", "go through my messages", "go through my Telegram messages",
            "read my last WhatsApp message from Ravi", "analyse my WhatsApp messages", "is this message a scam", "someone asked for my OTP", "that was spam",
            "what's my data balance", "what is my talktime balance", "check my jio balance", "how much data do I have left", "my balance this month", "what's my leave balance",
            "how much is my credit card bill", "when is my HDFC card bill due", "minimum due on my card", "I paid my HDFC card bill", "block my debit card",
            "what subscriptions do I have", "how much do I spend on subscriptions", "did I pay the electricity bill", "did I pay my credit card",
            "I spent 250 rupees on lunch", "got 5000 salary", "set my monthly budget to 20000", "how much did I earn this month", "add my bank payments to expenses", "bank messages", "bank transactions",
            "scan my messages for expenses", "who owes me", "split 2400 between Ravi, Priya and me", "send money to Ravi", "pay Ravi 200", "how do I check my balance", "how do I send money",
            "how is TCS doing", "TCS share price", "how is my portfolio", "market cap of ITC", "how much is 50 dollars in rupees", "what is the capital of France", "what's the weather",
            "remind me to check my balance", "call my bank", "what's the balance sheet of TCS", "work life balance tips", "is my salary good", "when is salary day", "my salary comes on the 1st",
            "which of my stocks is most expensive", "what is a savings account", "interest on my savings account", "best interest scheme", "where should I keep 1 lakh for 1 year",
            "show my photos", "show my notes", "show my reminders", "show my messages from Ravi", "show me the news", "open WhatsApp", "open settings", "open my notes",
            "turn on notifications", "turn off notifications", "stop notifications", "read my last message", "where is my order", "any deliveries today", "remember my account number",
            "what's my UPI id", "save my PAN card", "what is my phone number", "delete my notes", "clear my reminders", "forget my notes", "update my profile", "sort my photos", "organise my notes");

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    /** The first match with LedgerFeature skipped. */
    private static String ownerWithoutLedger(String spoken) {
        String command = Batch9CollisionTest.prepare(spoken);
        for (boolean early : new boolean[] {true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early || f.getClass().getSimpleName().equals("LedgerFeature")) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return "-";
    }

    @Test
    public void ledgerPhrasesReachTheLedger() {
        List<String> problems = new ArrayList<>();
        for (String s : OURS) {
            String got = owner(s);
            if (!got.equals("LedgerFeature")) problems.add("'" + s + "': expected LedgerFeature but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighbouringPhrasesKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (String s : NEIGHBOURS) {
            String got = owner(s), before = ownerWithoutLedger(s);
            if (!got.equals(before)) problems.add("'" + s + "': was " + before + " but now " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }

    @Test
    public void everydayCommandsAreNotStolen() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            // Deliberate: "what's my balance" is now the bank balance (it falls back to the expense tracker's balance when no bank account is known yet).
            if (s.equals("what's my balance")) continue;
            String got = owner(s), before = ownerWithoutLedger(s);
            if (!got.equals(before)) problems.add("'" + s + "': was " + before + " but now " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }

    /** The phrases the user's existing tests pin: expense questions and bills keep their owners by name. */
    @Test
    public void namedOwnersStay() {
        Map<String, String> pinned = new LinkedHashMap<>();
        pinned.put("how much did I spend this month", "ExpensesFeature");
        pinned.put("how much did I spend on food", "ExpensesFeature");
        pinned.put("my bills", "BillCardsFeature"); // P16a bills merge
        pinned.put("any bills due", "BillCardsFeature");
        pinned.put("read my messages", "-");
        pinned.put("any unread messages", "-");
        pinned.put("my balance this month", "MoneyFeature");
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : pinned.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }
}
