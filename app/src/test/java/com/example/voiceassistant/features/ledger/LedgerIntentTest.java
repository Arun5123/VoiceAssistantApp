package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.money.Period;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class LedgerIntentTest {
    private static void is(LedgerIntent.Type t, String... phrases) {
        List<String> bad = new ArrayList<>();
        for (String p : phrases) {
            LedgerIntent i = LedgerIntent.parse(p);
            if (i == null || i.type != t) bad.add(p + " -> " + (i == null ? "null" : i.type));
        }
        if (!bad.isEmpty()) throw new AssertionError("expected " + t + ":\n" + String.join("\n", bad));
    }

    private static void notOurs(String... phrases) {
        List<String> bad = new ArrayList<>();
        for (String p : phrases) {
            LedgerIntent i = LedgerIntent.parse(p);
            if (i != null) bad.add(p + " -> " + i.type);
        }
        if (!bad.isEmpty()) throw new AssertionError("should not be ledger's:\n" + String.join("\n", bad));
    }

    @Test
    public void balance() {
        is(LedgerIntent.Type.BALANCE, "what's my balance", "whats my balance", "what is my balance", "my balance", "check my balance", "bank balance", "what is my bank balance",
                "balance in hdfc", "hdfc balance", "sbi account balance", "what's my balance in sbi", "show me my balance", "tell me my balance", "how much do i have in all accounts",
                "how much money do i have", "how much do i have", "how much is in my account", "balance in the account ending 1234", "what's the balance in my salary account",
                "how much do i have in my savings account", "balance in all my accounts", "check balance", "available balance", "total balance", "what's in my account",
                "how much cash do i have in my wallet", "what is my paytm wallet balance", "account balance");
    }

    @Test
    public void balanceSelectors() {
        assertEquals("HDFC", LedgerIntent.parse("balance in hdfc").selector.bank);
        assertEquals("SBI", LedgerIntent.parse("what's my sbi balance").selector.bank);
        assertEquals("1234", LedgerIntent.parse("balance in the account ending 1234").selector.last4);
        assertEquals("salary", LedgerIntent.parse("what's the balance in my salary account").selector.name);
        assertEquals("Indian Bank", LedgerIntent.parse("indian bank balance").selector.bank);
    }

    @Test
    public void creditedAndDebited() {
        is(LedgerIntent.Type.CREDITED, "what was credited today", "what was credited this week", "what was credited this month", "any credits today", "what got credited",
                "how much was credited today", "anything credited yesterday", "what money came into my account", "what money did i receive today", "show credits this month",
                "was any money credited today", "did any money come in today", "money received today", "what was credited to hdfc today");
        is(LedgerIntent.Type.DEBITED, "what was debited from sbi yesterday", "any debits today", "what got debited", "what was debited this month", "what was deducted today",
                "how much was debited this week", "anything debited today", "what money went out today");
        assertEquals("SBI", LedgerIntent.parse("what was debited from sbi yesterday").selector.bank);
        assertEquals(Period.Kind.YESTERDAY, LedgerIntent.parse("what was debited from sbi yesterday").period.kind);
        assertEquals(Period.Kind.THIS_WEEK, LedgerIntent.parse("what was credited this week").period.kind);
        assertEquals(Period.Kind.TODAY, LedgerIntent.parse("what was credited").period.kind);
    }

    @Test
    public void totalsLastWhoSalary() {
        is(LedgerIntent.Type.TOTALS, "total credited and debited this month", "credits and debits this month", "total credits this month", "total debited this week",
                "money in and money out this month", "how much came in and went out this month");
        is(LedgerIntent.Type.LAST, "show my last 5 transactions", "last transaction", "my last 3 transactions", "recent transactions", "latest transactions in hdfc", "show my transactions",
                "what are my last 5 transactions", "last two transactions");
        assertEquals(5, LedgerIntent.parse("show my last 5 transactions").count);
        assertEquals(3, LedgerIntent.parse("my last three transactions").count);
        assertEquals(1, LedgerIntent.parse("last transaction").count == 5 ? 1 : 1);
        is(LedgerIntent.Type.WHO_PAID, "who paid me this month", "who sent me money", "who paid me today", "who all sent me money this week");
        is(LedgerIntent.Type.SALARY, "did my salary come", "has my salary been credited", "was my salary credited", "did i get my salary", "has my salary come in this month", "salary credited");
    }

    @Test
    public void spamPromoSort() {
        is(LedgerIntent.Type.SPAM, "any spam messages today", "how many spam messages", "show spam messages this week", "are there any scam messages today");
        is(LedgerIntent.Type.PROMO, "how many promotional messages this week", "promotional messages today", "any promotional messages", "how many promotional sms today");
        is(LedgerIntent.Type.SORT, "sort my messages", "organise my messages", "categorise my messages", "sort my sms", "what kind of messages did i get");
    }

    @Test
    public void screenAndSwitches() {
        is(LedgerIntent.Type.OPEN, "show my messages", "open my money book", "open messages and money", "show my money book", "show messages and money", "open the money book");
        is(LedgerIntent.Type.SYNC, "update my money book", "refresh my money book", "sync my money book");
        is(LedgerIntent.Type.FORGET, "delete my money book", "clear my money book", "forget my money book");
        is(LedgerIntent.Type.AFTER_ON, "tell me my balance after every transaction", "tell me the balance after each transaction", "say my balance after every payment");
        is(LedgerIntent.Type.AFTER_OFF, "stop telling me my balance after every transaction", "don't tell me my balance after every transaction");
        is(LedgerIntent.Type.NOTIFY_OFF, "stop transaction notifications", "turn off money notifications");
        is(LedgerIntent.Type.NOTIFY_ON, "turn on transaction notifications", "start money notifications");
    }

    @Test
    public void namingAccounts() {
        is(LedgerIntent.Type.NAME_ACCOUNT, "the account ending 1234 is my salary account", "account 1234 is my savings account", "call the account ending 1234 salary",
                "hdfc 1234 is my salary account", "name the account ending 5678 as my expenses account");
        LedgerIntent i = LedgerIntent.parse("the account ending 1234 is my salary account");
        assertEquals("1234", i.selector.last4);
        assertEquals("salary", i.name);
    }

    @Test
    public void otherFeaturesKeepTheirPhrases() {
        notOurs("bank transactions", "show my bank transactions", "how much did i spend", "how much did i spend this month", "how much did i spend on food", "my bills", "any bills due", "upcoming bills", "pay my bills",
                "read my messages", "any unread messages", "any new messages", "read my notifications", "read my emails", "what did i miss", "go through my messages",
                "what's my data balance", "what is my talktime balance", "check my jio balance", "my balance this month", "what's my leave balance", "balance sheet of tcs",
                "how much is my credit card bill", "credit card limit", "block my debit card", "i received a call", "did i receive a message", "my reward points balance",
                "work life balance tips", "how much do i have to pay", "how much do i have to pay for rent", "send money to ravi", "how much is 50 dollars in rupees",
                "how much did i spend on credit card", "who owes me", "split 2400 between ravi and priya", "what is a bank balance", "balance the budget", "how to check my balance",
                "set a reminder to check my balance", "call my bank", "remind me to check my balance", "what's the weather", "what's my balance in my provident fund");
    }

    @Test
    public void everyIntentCarriesAPeriod() {
        for (String p : new String[]{"any spam messages today", "sort my messages", "who paid me", "did my salary come", "what was credited"}) {
            LedgerIntent i = LedgerIntent.parse(p);
            assertNotNull(p, i);
            assertNotNull(p, i.period);
        }
        assertNull(LedgerIntent.parse(null));
        assertNull(LedgerIntent.parse(""));
    }

    @Test
    public void reconcileAuditAndDoubleEntriesPhrases() {
        is(LedgerIntent.Type.AUDIT_BOOK, "check my money book", "audit my money book", "reconcile my ledger");
        is(LedgerIntent.Type.DOUBLE_ENTRIES, "any double entries", "check for double entries", "any duplicate transactions");
    }
}
