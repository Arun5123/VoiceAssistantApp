package com.example.voiceassistant.features.vault;

/** Repairs the usual OCR mix-ups (O for 0, I for 1, S for 5...) where a digit or a letter must be. */
public final class OcrFix {
    private OcrFix() {}

    /** Characters OCR returns for a digit. */
    static final String DIGITISH = "0-9OoQDIlL|!iSsBZzGb";

    /** Turns look-alike letters into the digits they almost certainly are. */
    public static String toDigits(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) b.append(digit(ch));
        return b.toString();
    }

    static char digit(char ch) {
        switch (ch) {
            case 'O': case 'o': case 'Q': case 'D': return '0';
            case 'I': case 'l': case 'L': case '|': case '!': case 'i': return '1';
            case 'S': case 's': return '5';
            case 'B': return '8';
            case 'Z': case 'z': return '2';
            case 'G': case 'b': return '6';
            default: return ch;
        }
    }

    /** Turns look-alike digits into the letters they almost certainly are. */
    public static String toLetters(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) b.append(letter(ch));
        return b.toString();
    }

    static char letter(char ch) {
        switch (ch) {
            case '0': return 'O';
            case '1': return 'I';
            case '5': return 'S';
            case '8': return 'B';
            case '2': return 'Z';
            case '6': return 'G';
            case '4': return 'A';
            case '7': return 'T';
            default: return Character.toUpperCase(ch);
        }
    }

    /** How many real digits a string has. */
    static int digitCount(String s) {
        int n = 0;
        for (char ch : s.toCharArray()) if (ch >= '0' && ch <= '9') n++;
        return n;
    }

    /** Tidies OCR text: one kind of dash and colon, single spaces, lines kept. */
    public static String normalize(String text) {
        if (text == null) return "";
        String t = text.replace('–', '-').replace('—', '-').replace('‒', '-').replace('−', '-')
                .replace('：', ':').replace(' ', ' ').replace('«', '<').replace('‹', '<')
                .replace('\r', '\n');
        StringBuilder b = new StringBuilder();
        for (String line : t.split("\n")) {
            String l = line.replaceAll("[ \\t]+", " ").trim();
            if (!l.isEmpty()) b.append(l).append('\n');
        }
        return b.toString();
    }
}
