package com.example.voiceassistant.features.vault;

import java.util.regex.Pattern;

/** The kinds of document the vault keeps, with how Jarvis names them and how the user says them. */
public enum DocType {
    AADHAAR("Aadhaar", "ஆதார்", "Aadhaar number", true,
            "\\b(?:aadhaa?r|adhaa?r|aadha|aathaar|aadar|aadhaar card|uid number)\\b"),
    PAN("PAN card", "பான் கார்டு", "PAN", true,
            "\\bpan\\s*(?:card|number|no|details|id)\\b|\\bmy pan\\b|\\bpermanent account number\\b"),
    DRIVING_LICENCE("driving licence", "ஓட்டுநர் உரிமம்", "licence number", true,
            "\\bdriv(?:ing|er'?s?) licen[cs]e\\b|\\bdl (?:number|no|card|details)\\b|\\bmy dl\\b"
                    + "|\\blicen[cs]e (?:number|card|details)\\b|\\bmy licen[cs]e\\b"),
    PASSPORT("passport", "பாஸ்போர்ட்", "passport number", true, "\\bpassport\\b"),
    VEHICLE_RC("vehicle RC", "வாகன RC", "registration number", false,
            "\\b(?:my|the) rc\\b|\\brc (?:book|card|number|details|copy)\\b|\\bregistration certificate\\b"
                    + "|\\b(?:vehicle|car|bike|scooter|scooty) (?:registration|number plate|rc)\\b|\\bregistration number\\b"
                    + "|\\bvehicle number\\b"),
    INSURANCE("insurance policy", "காப்பீடு", "policy number", false,
            "\\binsurance\\b|\\bpolicy (?:number|details|document|papers?|copy)\\b|\\bmediclaim\\b|\\blic policy\\b|\\binsurer\\b"),
    WARRANTY("warranty card", "வாரண்டி", "serial number", false,
            "\\bwarrant(?:y|ee)\\b|\\bguarantee card\\b|\\bguarantee\\b");

    /** English name used in replies ("your PAN card"). */
    public final String english;
    public final String tamil;
    /** What its main number is called. */
    public final String numberName;
    /** Only one of these per person: saving again replaces it. */
    public final boolean single;
    private final Pattern spoken;

    DocType(String english, String tamil, String numberName, boolean single, String spoken) {
        this.english = english;
        this.tamil = tamil;
        this.numberName = numberName;
        this.single = single;
        this.spoken = Pattern.compile(spoken);
    }

    /** Whether the (lower-case, English) command mentions this document. */
    public boolean mentionedIn(String command) {
        return spoken.matcher(command).find();
    }

    /** The document a command talks about, most specific first; null when none. */
    public static DocType fromCommand(String command) {
        if (command == null) return null;
        // "my car insurance" names a vehicle but is insurance; "warranty on my car" is a warranty.
        DocType[] order = {WARRANTY, INSURANCE, AADHAAR, PAN, PASSPORT, DRIVING_LICENCE, VEHICLE_RC};
        for (DocType t : order) {
            if (t.mentionedIn(command)) return t;
        }
        return null;
    }

    /** Whether the document normally has an expiry or renewal date worth a reminder. */
    public boolean expires() {
        return this == DRIVING_LICENCE || this == PASSPORT || this == VEHICLE_RC || this == INSURANCE || this == WARRANTY;
    }
}
