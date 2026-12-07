package com.example.voiceassistant.features.ledger;

/** One classified SMS: what it is and, for money messages, the facts. Plain data. Pure Java. */
public final class Parsed {
    public enum Kind { TRANSACTION, BALANCE, OTP, BILL, DELIVERY, PROMOTION, SPAM, PERSONAL, OTHER }

    public enum Dir { NONE, CREDIT, DEBIT }

    public enum Sub { NONE, UPI, ATM, CARD_SPEND, REFUND, EMI, SALARY, INTEREST, TRANSFER, CARD_PAYMENT, DEPOSIT, FEE, BILL_PAY, WALLET }

    /** DONE: money moved. The rest never count as money: FAILED, REVERSED (no money back stated), FUTURE (will be debited), REQUEST. */
    public enum Status { DONE, FAILED, REVERSED, FUTURE, REQUEST }

    public Kind kind = Kind.OTHER;
    public Dir dir = Dir.NONE;
    public Sub sub = Sub.NONE;
    public Status status = Status.DONE;
    /** Rupees moved (TRANSACTION), or the amount due (BILL); 0 when not stated. */
    public double amount;
    /** The message gave an amount only in a foreign currency (or none): the rupee figure is unknown. */
    public boolean unknownAmount;
    public Account account;
    /** Stated balance after the message; NaN when none. Never a card's limit. */
    public double balance = Double.NaN;
    /** Stated available credit limit of a card; NaN when none. */
    public double limit = Double.NaN;
    /** Merchant or person ("Swiggy", "Ravi Kumar", "ATM", "ACME Technologies"), "" when not stated. */
    public String party = "";
    /** Short note: why it is not counted ("failed"), or a bill's biller. */
    public String note = "";
    /** A hash of the bank's reference number (UPI ref, RRN), "" when none: two SMS with one ref are one payment. */
    public String refHash = "";
    /** Spending category from the expenses package ("food", "fuel"...), "" for credits and non-money messages. */
    public String category = "";
    public long at;
    /** "HDFCBK", "VM-HDFCBK" reduced to the header; "" for phone numbers (never stored: people's numbers stay out). */
    public String sender = "";
    /** Short text for the Promotions / Spam / Other tabs, digits masked. Empty for OTP and money messages. */
    public String snippet = "";
    /** Hash of the sender and the text, to skip a message seen twice. */
    public String id = "";
    /** Loan EMI principal/interest breakdown when stated in the SMS (0 when not stated). */
    public double emiPrincipal, emiInterest;

    public boolean isMoney() {
        return kind == Kind.TRANSACTION && status == Status.DONE && dir != Dir.NONE;
    }

    public boolean hasBalance() {
        return !Double.isNaN(balance);
    }

    public boolean isCredit() {
        return isMoney() && dir == Dir.CREDIT;
    }

    public boolean isDebit() {
        return isMoney() && dir == Dir.DEBIT;
    }

    @Override
    public String toString() {
        return kind + (kind == Kind.TRANSACTION ? " " + dir + "/" + sub + "/" + status + " " + amount : "")
                + (account == null ? "" : " " + account.label()) + (hasBalance() ? " bal " + balance : "")
                + (party.isEmpty() ? "" : " [" + party + "]");
    }
}
