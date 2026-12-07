package com.example.voiceassistant.features.easy;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Says what a paper, bill, bank/other message, medicine strip, currency note, bus board or price tag means
 * and what to do next, in two or three short sentences (pure Java; the text comes from OCR or an SMS).
 * Rule based on purpose: it never guesses figures it cannot see, and says so when unsure.
 */
public final class PaperExplainer {
    private PaperExplainer() {}

    public enum Kind { OTP, DEBIT, CREDIT, BILL, MEDICINE, APPOINTMENT, OFFICIAL, DELIVERY, RECHARGE, EMI, NOTE, BUS, PRICE, GENERAL }

    /** What the camera was pointed at; steers OCR text toward a kind when the words are thin. */
    public enum Hint { ANY, MEDICINE, NOTE, BUS, PRICE }

    public static final class Result {
        public final Kind kind;
        public final Say say;

        Result(Kind kind, Say say) {
            this.kind = kind;
            this.say = say;
        }
    }

    private static Pattern p(String re) {
        return Pattern.compile(re, Pattern.CASE_INSENSITIVE);
    }

    private static final Pattern AMOUNT = p("(?:₹|rs\\.?|inr|rupees?)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern AMOUNT_AFTER = p("\\b([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:/-|rupees)");
    private static final Pattern DATE_NUM = p("\\b(0?[1-9]|[12][0-9]|3[01])[-/. ](0?[1-9]|1[0-2])[-/. ]((?:20)?[0-9]{2})\\b");
    private static final Pattern DATE_MON = p("\\b(0?[1-9]|[12][0-9]|3[01])[-/. ]?(?:st|nd|rd|th)?[-/. ]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[-/. ,]*((?:20)?[0-9]{2})?\\b");
    private static final Pattern EXPIRY = p("\\b(?:exp(?:iry|\\.)?|expires?|use before|best before)\\b[^0-9a-z]{0,12}(?:date)?[^0-9a-z]{0,6}((?:0?[1-9]|1[0-2])[-/. ](?:20)?[0-9]{2}|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[-/. ]*(?:20)?[0-9]{2})");

    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"};

    static String amount(String text) {
        Matcher m = AMOUNT.matcher(text);
        if (m.find()) return m.group(1).replace(",", "");
        m = AMOUNT_AFTER.matcher(text);
        return m.find() ? m.group(1).replace(",", "") : "";
    }

    /** First date as {day, month, year} (year 4 digits), or null. */
    static int[] date(String text) {
        Matcher m = DATE_MON.matcher(text);
        if (m.find()) {
            int mon = 0;
            for (int i = 0; i < 12; i++) if (m.group(2).toLowerCase(Locale.ROOT).startsWith(MONTHS[i])) mon = i + 1;
            return new int[]{Integer.parseInt(m.group(1)), mon, year(m.group(3))};
        }
        m = DATE_NUM.matcher(text);
        if (m.find()) return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), year(m.group(3))};
        return null;
    }

    private static int year(String y) {
        if (y == null || y.isEmpty()) return 0;
        int v = Integer.parseInt(y);
        return v < 100 ? 2000 + v : v;
    }

    private static Say dateSay(int[] d) {
        if (d == null) return new Say("", "");
        String en = Words.ordinal(d[0]) + " of " + Words.monthName(java.time.Month.of(d[1]), false);
        String ta = Words.monthName(java.time.Month.of(d[1]), true) + " " + d[0] + "ஆம் தேதி";
        return new Say(en, ta);
    }

    private static boolean has(String t, String re) {
        return p(re).matcher(t).find();
    }

    /** Which kind of paper/message the words say it is. */
    public static Kind classify(String text, Hint hint) {
        String t = text == null ? "" : text;
        if (hint == Hint.NOTE && has(t, "reserve bank|\\b(?:10|20|50|100|200|500|2000)\\b")) return Kind.NOTE;
        if (hint == Hint.BUS) return Kind.BUS;
        if (hint == Hint.MEDICINE) return Kind.MEDICINE;
        if (has(t, "\\b(?:otp|one time password|verification code|login code)\\b") && !has(t, "\\b(?:debited|credited)\\b")) return Kind.OTP;
        if (has(t, "\\bdebited\\b|\\bwithdrawn\\b|\\bspent\\b|\\bsent rs\\b|\\bpaid rs\\b|\\bpurchase of\\b")) return Kind.DEBIT;
        if (has(t, "\\bcredited\\b|\\bdeposited\\b|\\breceived rs\\b|\\bsalary\\b")) return Kind.CREDIT;
        if (has(t, "\\bemi\\b|\\bpremium\\b|\\binstal+ment\\b|\\bloan account\\b|\\bpolicy no\\b")) return Kind.EMI;
        if (has(t, "\\bappointment\\b|\\btoken (?:no|number)\\b|\\bopd\\b|\\bdoctor\\b|\\bhospital\\b|\\bclinic\\b|\\bconsultation\\b")) return Kind.APPOINTMENT;
        if (has(t, "\\bbill\\b|\\bdue date\\b|\\bamount due\\b|\\bpay by\\b|\\bpay before\\b|\\bcurrent bill\\b|\\bconsumer no\\b|\\bservice (?:no|number)\\b|\\bunits consumed\\b|\\btneb\\b|\\btangedco\\b|\\bmetro water\\b|\\bgas bill\\b|\\bproperty tax\\b|\\bbroadband\\b")) return Kind.BILL;
        if (has(t, "\\bvalidity\\b|\\brecharge\\b|\\bdata (?:pack|balance)\\b|\\bplan (?:will )?expir|\\bprepaid\\b|\\bjio\\b|\\bairtel\\b|\\bbsnl\\b|\\bvodafone\\b")) return Kind.RECHARGE;
        if (has(t, "\\bdelivered\\b|\\bout for delivery\\b|\\bcourier\\b|\\bshipment\\b|\\byour order\\b|\\bawb\\b|\\btracking\\b|\\bparcel\\b")) return Kind.DELIVERY;
        if (has(t, "\\btablets?\\b|\\bcapsules?\\b|\\bsyrup\\b|\\b[0-9]+\\s?mg\\b|\\bmfg\\b|\\bbatch\\b|\\bstrip\\b|\\bdosage\\b|\\bstore (?:in|below)\\b|\\bphysician\\b|\\bipratropium\\b|\\bparacetamol\\b")) return Kind.MEDICINE;
        if (has(t, "\\bnotice\\b|\\bsummons\\b|\\btahsildar\\b|\\bcollector\\b|\\bcourt\\b|\\bmunicipal|\\bcorporation\\b|\\bpanchayat\\b|\\bgovernment of\\b|\\bpolice\\b|\\bwarrant\\b|\\bdemand notice\\b|\\bincome tax\\b|\\bregistrar\\b|\\bgazette\\b|\\bcertificate\\b|\\bhereby\\b")) return Kind.OFFICIAL;
        if (hint == Hint.PRICE || has(t, "\\bmrp\\b|\\bprice\\b|\\boffer\\b|\\bper (?:kg|piece|litre)\\b|₹|\\brs\\.?\\s?[0-9]")) return Kind.PRICE;
        if (has(t, "\\b(?:route|bus|towards|via|stand|terminus|platform)\\b")) return Kind.BUS;
        return Kind.GENERAL;
    }

    private static Say amt(String a) {
        if (a.isEmpty()) return new Say("an amount", "ஒரு தொகை");
        double v;
        try {
            v = Double.parseDouble(a);
        } catch (NumberFormatException e) {
            return new Say("an amount", "ஒரு தொகை");
        }
        return new Say(Words.rupees(v, false), Words.rupees(v, true));
    }

    public static Result explain(String text, Hint hint, LocalDate today) {
        String t = text == null ? "" : text.trim();
        Kind k = classify(t, hint);
        String a = amount(t);
        int[] d = date(t);
        Say amt = amt(a);
        Say dt = dateSay(d);
        boolean hasAmt = !a.isEmpty();
        switch (k) {
            case OTP:
                return r(k, "This is a secret code for your bank or an app. Tell it to nobody, not even the bank. If you did not ask for it just now, ignore it.",
                        "இது உங்கள் வங்கி அல்லது ஆப்புக்கான ரகசிய எண். யாரிடமும் சொல்லாதீர்கள், வங்கியிடம் கூட. நீங்கள் இப்போது கேட்கவில்லை என்றால் கண்டுகொள்ளாதீர்கள்.");
            case DEBIT:
                return r(k, "Money has gone out of your account" + (hasAmt ? ", " + amt.en : "") + ". If you did this, all is fine. If it was not you, call your bank right away, and call 1930.",
                        "உங்கள் கணக்கிலிருந்து பணம் போய்விட்டது" + (hasAmt ? ", " + amt.ta : "") + ". நீங்கள்தான் செய்தீர்கள் என்றால் பரவாயில்லை. நீங்கள் இல்லை என்றால் உடனே வங்கியை அழையுங்கள், 1930 க்கும் அழையுங்கள்.");
            case CREDIT:
                return r(k, "Money has come into your account" + (hasAmt ? ", " + amt.en : "") + ". Nothing for you to do. If you did not expect it, do not send it back yourself; ask your bank.",
                        "உங்கள் கணக்கில் பணம் வந்திருக்கிறது" + (hasAmt ? ", " + amt.ta : "") + ". நீங்கள் எதுவும் செய்ய வேண்டாம். எதிர்பார்க்காத பணம் என்றால் நீங்களே திருப்பி அனுப்பாதீர்கள், வங்கியிடம் கேளுங்கள்.");
            case BILL: {
                String en = "This is a bill" + (hasAmt ? " for " + amt.en : "") + (d != null ? ". Pay it before the " + dt.en : "")
                        + ". Pay at the office, the shop, or in the official app. Ask your family to help if needed.";
                String ta = "இது ஒரு கட்டண பில்" + (hasAmt ? ", " + amt.ta : "") + (d != null ? ". " + dt.ta + "க்குள் கட்டுங்கள்" : "")
                        + ". அலுவலகத்திலோ கடையிலோ அதிகாரப்பூர்வ ஆப்பிலோ கட்டலாம். தேவைப்பட்டால் வீட்டில் உள்ளவர்களிடம் உதவி கேளுங்கள்.";
                return r(k, en, ta);
            }
            case MEDICINE: {
                // Batch 12 (decision 19): a strict template. Only the name and the strength that are PRINTED, never when or how much
                // to take, never a guess; the pharmacist is always the answer to "how".
                int[] ex = expiry(t);
                String name = medicineName(t);
                String dose = medicineDose(t);
                String en = "This is a medicine strip.";
                String ta = "இது ஒரு மருந்து அட்டை.";
                if (!name.isEmpty() || !dose.isEmpty()) {
                    en += " What is printed on it: " + (name.isEmpty() ? "" : "the name " + name) + (!name.isEmpty() && !dose.isEmpty() ? ", " : "")
                            + (dose.isEmpty() ? "" : "the strength " + dose) + ".";
                    ta += " அதில் அச்சிட்டிருப்பது: " + (name.isEmpty() ? "" : "பெயர் " + name) + (!name.isEmpty() && !dose.isEmpty() ? ", " : "")
                            + (dose.isEmpty() ? "" : "அளவு " + dose) + ".";
                }
                en += " I cannot tell you when or how much to take. Please ask the pharmacist.";
                ta += " எப்போது, எவ்வளவு சாப்பிட வேண்டும் என்று என்னால் சொல்ல முடியாது. மருந்துக்கடைக்காரரிடம் கேளுங்கள்.";
                if (ex != null) {
                    boolean over = today != null && (ex[1] < today.getYear() || ex[1] == today.getYear() && ex[0] < today.getMonthValue());
                    String mon = Words.monthName(java.time.Month.of(ex[0]), false);
                    String monTa = Words.monthName(java.time.Month.of(ex[0]), true);
                    if (over) {
                        en += " The date on it is " + mon + " " + ex[1] + ". That is over. Do not take it, throw it away.";
                        ta += " அதில் " + monTa + " " + ex[1] + " என்று இருக்கிறது. தேதி முடிந்துவிட்டது. சாப்பிடாதீர்கள், தூக்கிப் போடுங்கள்.";
                    } else {
                        en += " The date on it is " + mon + " " + ex[1] + ".";
                        ta += " அதில் " + monTa + " " + ex[1] + " என்று இருக்கிறது.";
                    }
                }
                return r(k, en, ta);
            }
            case APPOINTMENT:
                return r(k, "This is about a doctor or hospital visit" + (d != null ? " on the " + dt.en : "") + ". Reach a little early and carry this paper. I can remind you the day before.",
                        "இது டாக்டர் அல்லது மருத்துவமனை பார்க்கச் செல்வது பற்றியது" + (d != null ? ", " + dt.ta : "") + ". கொஞ்சம் முன்னாடியே போங்கள், இந்தக் காகிதத்தை எடுத்துப் போங்கள். முந்தின நாள் நினைவூட்டச் சொன்னால் சொல்கிறேன்.");
            case OFFICIAL:
                return r(k, "This looks like an official paper from an office or court. It may be important, so do not ignore it. Show it to a trusted person or take it to the office named on it. Do not pay anyone on the phone because of it.",
                        "இது ஏதோ அலுவலகம் அல்லது நீதிமன்றத்திலிருந்து வந்த அதிகாரப்பூர்வ காகிதம் போல இருக்கிறது. முக்கியமாக இருக்கலாம், அலட்சியம் செய்யாதீர்கள். நம்பிக்கையானவரிடம் காட்டுங்கள், அல்லது அதில் உள்ள அலுவலகத்துக்கே எடுத்துப் போங்கள். இதற்காகப் போனில் யாருக்கும் பணம் கொடுக்காதீர்கள்.");
            case DELIVERY:
                return r(k, "This is about something being delivered to you. If you are waiting for it, be at home. Never pay anyone or share an OTP unless you ordered it yourself.",
                        "இது உங்களுக்கு வரும் பொருள் பற்றியது. எதிர்பார்த்திருந்தால் வீட்டில் இருங்கள். நீங்களே ஆர்டர் செய்யாத வரை யாருக்கும் பணமோ OTPயோ கொடுக்காதீர்கள்.");
            case RECHARGE:
                return r(k, "This is about your phone plan" + (d != null ? ". It ends on the " + dt.en : "") + ". Recharge before that so your calls keep working. I can show you how.",
                        "இது உங்கள் போன் பிளான் பற்றியது" + (d != null ? ". " + dt.ta + " அன்று முடிகிறது" : "") + ". அதற்கு முன் ரீசார்ஜ் செய்தால் அழைப்புகள் நிற்காது. எப்படி என்று காட்டட்டுமா, சொல்லுங்கள்.");
            case EMI:
                return r(k, "This is a payment you must make to a bank or insurance" + (hasAmt ? ", " + amt.en : "") + (d != null ? ", by the " + dt.en : "")
                                + ". Keep that money in your account. Late payment can cost extra.",
                        "இது வங்கி அல்லது இன்சூரன்ஸுக்குக் கட்ட வேண்டிய தொகை" + (hasAmt ? ", " + amt.ta : "") + (d != null ? ", " + dt.ta + "க்குள்" : "")
                                + ". அந்தப் பணத்தை உங்கள் கணக்கில் வைத்திருங்கள். தாமதமானால் கூடுதல் செலவாகும்.");
            case NOTE: {
                String den = noteValue(t);
                if (den.isEmpty()) return r(k, "I could not make out which note this is. Hold it flat and closer, then try again. I cannot tell a fake note from a real one.",
                        "இது எந்த நோட்டு என்று தெரியவில்லை. தட்டையாக, கொஞ்சம் அருகில் பிடித்து மீண்டும் முயற்சி செய்யுங்கள். போலி நோட்டா உண்மையா என்று என்னால் சொல்ல முடியாது.");
                return r(k, "This looks like a " + Words.number(Long.parseLong(den)) + " rupee note. I cannot tell a fake note from a real one; if you doubt it, ask at a bank.",
                        "இது " + den + " ரூபாய் நோட்டு போல இருக்கிறது. போலி நோட்டா என்று என்னால் சொல்ல முடியாது; சந்தேகம் இருந்தால் வங்கியில் கேளுங்கள்.");
            }
            case PRICE:
                return r(k, hasAmt ? "The price here is " + amt.en + ". Check the weight or number of pieces too. Ask the shopkeeper for the bill."
                                : "I can see a price tag but could not read the amount. Hold the phone closer and try again.",
                        hasAmt ? "இங்கே விலை " + amt.ta + ". எடை அல்லது எத்தனை பொருள் என்றும் பாருங்கள். கடைக்காரரிடம் பில் வாங்குங்கள்."
                                : "விலைச்சீட்டு தெரிகிறது, ஆனால் தொகை படிக்க முடியவில்லை. போனை அருகில் கொண்டு வந்து மீண்டும் முயற்சி செய்யுங்கள்.");
            case BUS: {
                String line = firstReadable(t);
                return r(k, "I can see: " + line + ". Ask the conductor or someone nearby before you get in, to be sure it goes where you want.",
                        "இங்கே தெரிவது: " + line + ". ஏறுவதற்கு முன் கண்டக்டரிடமோ பக்கத்தில் இருப்பவரிடமோ நீங்கள் போக வேண்டிய இடத்துக்குத்தான் போகிறதா என்று கேளுங்கள்.");
            }
            default: {
                String gist = firstReadable(t);
                return r(k, "I am not sure what this is. It says: " + gist + ". If it asks you for money, a code or a call, ask someone you trust first.",
                        "இது என்ன என்று எனக்கு உறுதியாகத் தெரியவில்லை. இதில் இருப்பது: " + gist + ". பணம், எண் அல்லது அழைப்பு கேட்டால் முதலில் நம்பிக்கையானவரிடம் கேளுங்கள்.");
            }
        }
    }

    private static final Pattern DOSE = p("\\b([0-9]+(?:\\.[0-9]+)?)\\s?(mg|mcg|ml|iu|g)\\b");
    private static final java.util.Set<String> NOT_A_DRUG = new java.util.HashSet<>(java.util.Arrays.asList("tablet", "tablets", "capsule", "capsules",
            "strip", "batch", "store", "stored", "mfg", "exp", "expiry", "each", "film", "coated", "contains", "contain", "price", "keep", "reach", "children",
            "schedule", "prescription", "physician", "warning", "dosage", "manufactured", "marketed", "limited", "pharma", "pharmaceuticals", "india",
            "below", "above", "protect", "light", "moisture", "dry", "place", "only", "use", "date", "made", "per", "the", "and", "for", "not", "with"));

    /** The strength as printed ("500 mg"), or "". */
    static String medicineDose(String text) {
        Matcher m = DOSE.matcher(text == null ? "" : text);
        return m.find() ? m.group(1) + " " + m.group(2).toLowerCase(Locale.ROOT) : "";
    }

    /** The name as printed: only the word right before the strength ("Paracetamol 500 mg"); "" when unsure, never a guess. */
    static String medicineName(String text) {
        String t = text == null ? "" : text.replaceAll("\\s+", " ");
        Matcher d = DOSE.matcher(t);
        if (d.find()) {
            Matcher before = Pattern.compile("(?i)([A-Za-z]{4,})(?:[ .,-]+(?:ip|bp|usp|tablets?|tab))*[ .,-]{0,3}$").matcher(t.substring(0, d.start()));
            if (before.find() && !NOT_A_DRUG.contains(before.group(1).toLowerCase(Locale.ROOT))) return cap(before.group(1));
        }
        return "";
    }

    private static String cap(String s) {
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    private static Result r(Kind k, String en, String ta) {
        return new Result(k, new Say(en.replaceAll("\\s+", " ").trim(), ta.replaceAll("\\s+", " ").trim()));
    }

    /** {month, year} of an expiry date, or null. */
    static int[] expiry(String text) {
        Matcher m = EXPIRY.matcher(text);
        if (!m.find()) return null;
        String s = m.group(1).toLowerCase(Locale.ROOT);
        for (int i = 0; i < 12; i++) {
            if (s.startsWith(MONTHS[i])) {
                Matcher y = Pattern.compile("([0-9]{2,4})$").matcher(s);
                return y.find() ? new int[]{i + 1, year(y.group(1))} : null;
            }
        }
        Matcher n = Pattern.compile("^([0-9]{1,2})[-/. ]([0-9]{2,4})$").matcher(s);
        return n.find() ? new int[]{Integer.parseInt(n.group(1)), year(n.group(2))} : null;
    }

    static String noteValue(String text) {
        Matcher m = Pattern.compile("\\b(2000|500|200|100|50|20|10)\\b").matcher(text);
        return m.find() ? m.group(1) : "";
    }

    static String firstReadable(String t) {
        String s = t.replaceAll("\\s+", " ").trim();
        if (s.length() > 140) {
            int cut = s.lastIndexOf(' ', 140);
            s = s.substring(0, cut > 40 ? cut : 140);
        }
        return s.isEmpty() ? "nothing I could read" : s;
    }
}
