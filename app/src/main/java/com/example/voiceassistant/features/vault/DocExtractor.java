package com.example.voiceassistant.features.vault;

/**
 * Reads a scanned document's OCR text: tries the kind the user asked for first, otherwise works out
 * which document it is. Pure Java; nothing leaves the phone.
 */
public final class DocExtractor {
    private DocExtractor() {}

    /** The document read from the text, or null when nothing useful could be read. */
    public static VaultDoc extract(String ocrText, DocType hint) {
        if (ocrText == null || ocrText.trim().isEmpty()) return null;
        if (hint != null) {
            VaultDoc d = extractAs(ocrText, hint);
            if (d != null) return d;
        }
        DocType guess = detect(ocrText);
        if (guess == null || guess == hint) return null;
        return extractAs(ocrText, guess);
    }

    public static VaultDoc extractAs(String text, DocType type) {
        switch (type) {
            case AADHAAR: return AadhaarExtractor.extract(text);
            case PAN: return PanExtractor.extract(text);
            case DRIVING_LICENCE: return LicenceExtractor.extract(text);
            case PASSPORT: return PassportExtractor.extract(text);
            case VEHICLE_RC: return RcExtractor.extract(text);
            case INSURANCE: return InsuranceExtractor.extract(text);
            case WARRANTY: return WarrantyExtractor.extract(text);
            default: return null;
        }
    }

    /** Which document the text most looks like; null when it looks like none. */
    public static DocType detect(String raw) {
        String text = OcrFix.normalize(raw);
        int[] scores = {
                AadhaarExtractor.score(text), PanExtractor.score(text), LicenceExtractor.score(text),
                PassportExtractor.score(text), RcExtractor.score(text), InsuranceExtractor.score(text),
                WarrantyExtractor.score(text)};
        DocType[] types = {DocType.AADHAAR, DocType.PAN, DocType.DRIVING_LICENCE, DocType.PASSPORT,
                DocType.VEHICLE_RC, DocType.INSURANCE, DocType.WARRANTY};
        int best = -1;
        int bestScore = 2; // needs more than a stray number
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > bestScore) {
                bestScore = scores[i];
                best = i;
            }
        }
        return best < 0 ? null : types[best];
    }
}
