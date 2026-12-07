package com.example.voiceassistant.features.chatread;

/** Phone numbers in the international digits form WhatsApp links want ("919876543210"). */
final class ChatNumbers {
    private ChatNumbers() {}

    /** The phone's home country code; Jarvis is used in India. */
    static final String DEFAULT_COUNTRY = "91";

    /** "+91 98765 43210", "098765 43210", "9876543210" -> "919876543210"; null when it isn't a phone number. */
    static String international(String number, String defaultCountry) {
        if (number == null) return null;
        String trimmed = number.trim();
        String d = trimmed.replaceAll("[^0-9]", "");
        if (trimmed.startsWith("+")) return d.length() >= 8 ? d : null;
        if (d.startsWith("00")) d = d.substring(2);
        else if (d.length() == 11 && d.startsWith("0")) d = defaultCountry + d.substring(1);
        else if (d.length() == 10) d = defaultCountry + d;
        return d.length() >= 10 && d.length() <= 15 ? d : null;
    }
}
