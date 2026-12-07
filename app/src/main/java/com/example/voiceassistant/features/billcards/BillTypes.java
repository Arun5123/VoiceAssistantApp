package com.example.voiceassistant.features.billcards;

import com.example.voiceassistant.features.billdue.Billers;

/** The bill types shown on the cards: their names (English and Tamil) and a small icon. Pure. */
public final class BillTypes {
    private BillTypes() {}

    public static final String ELECTRICITY = Billers.ELECTRICITY;
    public static final String MOBILE = "mobile";
    public static final String CARD = Billers.CARD;
    public static final String GAS = "gas";
    public static final String WATER = "water";
    public static final String BROADBAND = "broadband";
    public static final String DTH = "dth";
    public static final String INSURANCE = "insurance";
    public static final String LOAN = "loan";
    public static final String OTHER = "other";

    public static final String[] ALL = {ELECTRICITY, MOBILE, CARD, GAS, WATER, BROADBAND, DTH, INSURANCE, LOAN, OTHER};

    /** Maps a billdue kind (or anything else) to one of {@link #ALL}; unknown becomes "other". */
    public static String normalize(String kind) {
        if (kind == null) return OTHER;
        for (String t : ALL) if (t.equals(kind)) return t;
        return OTHER;
    }

    public static String label(String type, boolean ta) {
        switch (type) {
            case ELECTRICITY: return ta ? "மின்சாரம்" : "Electricity";
            case MOBILE: return ta ? "மொபைல்" : "Mobile";
            case CARD: return ta ? "கிரெடிட் கார்டு" : "Credit card";
            case GAS: return ta ? "கேஸ்" : "Gas";
            case WATER: return ta ? "தண்ணீர்" : "Water";
            case BROADBAND: return ta ? "இன்டர்நெட்" : "Broadband";
            case DTH: return ta ? "DTH" : "DTH";
            case INSURANCE: return ta ? "காப்பீடு" : "Insurance";
            case LOAN: return ta ? "கடன் EMI" : "Loan EMI";
            default: return ta ? "மற்றவை" : "Other";
        }
    }

    /** The label for a card: a mobile or DTH recharge says "recharge". */
    public static String label(String type, boolean recharge, boolean ta) {
        if (recharge && (MOBILE.equals(type) || DTH.equals(type))) {
            return (MOBILE.equals(type) ? (ta ? "மொபைல்" : "Mobile") : "DTH") + (ta ? " ரீசார்ஜ்" : " recharge");
        }
        return label(type, ta);
    }

    public static String icon(String type) {
        switch (type) {
            case ELECTRICITY: return "⚡";
            case MOBILE: return "📱";
            case CARD: return "💳";
            case GAS: return "🔥";
            case WATER: return "💧";
            case BROADBAND: return "🌐";
            case DTH: return "📺";
            case INSURANCE: return "🛡";
            case LOAN: return "🏦";
            default: return "🧾";
        }
    }
}
