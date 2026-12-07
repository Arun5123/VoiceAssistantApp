package com.example.voiceassistant.answers;

final class TextScript {
    private TextScript() {}

    static boolean isTamil(String text) {
        if (text == null) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '஀' && c <= '௿') return true;
        }
        return false;
    }
}
