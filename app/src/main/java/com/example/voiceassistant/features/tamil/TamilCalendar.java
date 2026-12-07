package com.example.voiceassistant.features.tamil;

import java.time.LocalDate;

/**
 * The Tamil solar calendar date. A month starts when the sun enters the next sidereal sign
 * (Chithirai = Mesha), and Tamil almanacs use the sunset rule: if the transit (sankranti) happens
 * before sunset, that day is day 1 of the new month, otherwise the next day is.
 *
 * The dates people see on Tamil Nadu calendars and Government Orders follow the traditional (Vakya)
 * almanac, whose sun runs several hours behind the modern (Drik, Lahiri) one by an amount that
 * changes through the year: with Lahiri positions Purattasi 2026 would start on 17 Sep, but the
 * official date is 18 Sep. So months are computed with the classical Surya Siddhanta sun (mean
 * motion over a 365.258756-day sidereal year, apogee 77.25 deg, 14 deg epicycle), which follows the
 * Vakya seasonal pattern, plus one constant calibrated to these official dates:
 * 22 Nov 2024 = Karthigai 7 (G.O. 792/2024 header), 11 Nov 2025 = Aippasi 25 (G.O. 708/2025),
 * 6 Oct 2026 = Purattasi 19 (G.O. 613/2026), and the G.O. 708/2025 holidays Pongal (Thai 1) on
 * 15 Jan 2026 and Tamil New Year (Chithirai 1) on 14 Apr 2026.
 *
 * This is an approximation of the Vakya almanac, so a transit within a few hours of sunset can put
 * the month start a day off; {@link TamilDate#approximate} flags those days.
 */
public final class TamilCalendar {
    private TamilCalendar() {}

    public static final String[] MONTHS_TA = {"சித்திரை", "வைகாசி", "ஆனி", "ஆடி", "ஆவணி", "புரட்டாசி",
            "ஐப்பசி", "கார்த்திகை", "மார்கழி", "தை", "மாசி", "பங்குனி"};
    public static final String[] MONTHS_EN = {"Chithirai", "Vaikasi", "Aani", "Aadi", "Aavani", "Purattasi",
            "Aippasi", "Karthigai", "Margazhi", "Thai", "Maasi", "Panguni"};

    /** The 60-year cycle; index 0 (Prabhava) began in April 1987. 2024 Krodhi, 2025 Visuvavasu, 2026 Parabhava. */
    static final String[] YEARS_TA = {"பிரபவ", "விபவ", "சுக்ல", "பிரமோதூத", "பிரசோற்பத்தி", "ஆங்கீரச",
            "ஸ்ரீமுக", "பவ", "யுவ", "தாது", "ஈஸ்வர", "வெகுதானிய", "பிரமாதி", "விக்கிரம", "விஷு", "சித்திரபானு",
            "சுபானு", "தாரண", "பார்த்திப", "விய", "சர்வசித்து", "சர்வதாரி", "விரோதி", "விக்ருதி", "கர", "நந்தன",
            "விஜய", "ஜய", "மன்மத", "துன்முகி", "ஹேவிளம்பி", "விளம்பி", "விகாரி", "சார்வரி", "பிலவ", "சுபகிருது",
            "சோபகிருது", "குரோதி", "விசுவாவசு", "பராபவ", "பிலவங்க", "கீலக", "சௌமிய", "சாதாரண", "விரோதகிருது",
            "பரிதாபி", "பிரமாதீச", "ஆனந்த", "ராட்சச", "நள", "பிங்கள", "காளயுக்தி", "சித்தார்த்தி", "ரௌத்திரி",
            "துன்மதி", "துந்துபி", "ருத்ரோத்காரி", "ரக்தாட்சி", "குரோதன", "அட்சய"};
    static final String[] YEARS_EN = {"Prabhava", "Vibhava", "Shukla", "Pramodhoota", "Prajorpathi", "Angirasa",
            "Srimukha", "Bhava", "Yuva", "Dhaathu", "Eeswara", "Vehudhanya", "Pramaathi", "Vikrama", "Vishu",
            "Chitrabhanu", "Subhanu", "Thaarana", "Paarthiba", "Viya", "Sarvajith", "Sarvadhari", "Virodhi",
            "Vikruthi", "Kara", "Nandhana", "Vijaya", "Jaya", "Manmatha", "Dhunmuki", "Hevilambi", "Vilambi",
            "Vikari", "Sarvari", "Plava", "Subakrith", "Sobakrith", "Krodhi", "Visuvavasu", "Parabhava",
            "Plavanga", "Keelaka", "Saumya", "Sadharana", "Virodhikruthu", "Paridhabi", "Pramadheesa", "Aanandha",
            "Rakshasa", "Nala", "Pingala", "Kalayukthi", "Siddharthi", "Raudhri", "Dhunmathi", "Dhundhubhi",
            "Rudhrodhgaari", "Rakthakshi", "Krodhana", "Akshaya"};

    public static final class TamilDate {
        /** 0 = Chithirai ... 11 = Panguni. */
        public final int month;
        public final int day;
        /** Index into the 60-year cycle. */
        public final int yearIndex;
        /** Thiruvalluvar year (starts on Thai 1; Gregorian year + 31 from Thai to December). */
        public final int thiruvalluvarYear;
        /** True when the month start is within the method's error, so the day may be off by one. */
        public final boolean approximate;

        TamilDate(int month, int day, int yearIndex, int thiruvalluvarYear, boolean approximate) {
            this.month = month;
            this.day = day;
            this.yearIndex = yearIndex;
            this.thiruvalluvarYear = thiruvalluvarYear;
            this.approximate = approximate;
        }

        public String monthTamil() {
            return MONTHS_TA[month];
        }

        public String monthEnglish() {
            return MONTHS_EN[month];
        }

        public String yearTamil() {
            return YEARS_TA[yearIndex];
        }

        public String yearEnglish() {
            return YEARS_EN[yearIndex];
        }
    }

    /** Sunset lookup, so the pure logic can be tested with any sunset model. */
    public interface Sunset {
        long at(LocalDate date);
    }

    /** Lahiri (Chitrapaksha) ayanamsa in degrees: 23 deg 51' 11" at J2000, precessing ~50.29"/year. */
    public static double lahiri(long epochMillis) {
        double years = (SolarCalc.julianDay(epochMillis) - 2451545.0) / 365.25;
        return 23.85306 + years * 50.29 / 3600.0;
    }

    /** Sidereal longitude of the sun (Lahiri, modern positions), 0..360. For reference and tests. */
    public static double siderealSun(long epochMillis) {
        return SolarCalc.mod360(SolarCalc.sunLongitude(epochMillis) - lahiri(epochMillis));
    }

    // Surya Siddhanta: Kali Yuga epoch (midnight at Ujjain, 18 Feb 3102 BCE) as a Julian day.
    private static final double KALI_EPOCH_JD = 588465.5 - 75.77 / 360.0;
    private static final double SIDEREAL_YEAR = 365.258756484;
    private static final double APOGEE = 77.25;
    private static final double EPICYCLE = 14.0;
    /** Shift of the deciding moment past sunset, calibrated on the official dates above (hours). */
    static final double CALIBRATION_HOURS = 2.55;
    /** Within this many degrees (about 3 hours of the sun's motion) the day may be off by one. */
    private static final double MARGIN = 0.12;

    /** Traditional (Surya Siddhanta) sidereal longitude of the sun, 0..360. */
    static double traditionalSun(long epochMillis) {
        double days = SolarCalc.julianDay(epochMillis) - KALI_EPOCH_JD;
        double mean = SolarCalc.mod360(days * 360.0 / SIDEREAL_YEAR);
        double anomaly = Math.toRadians(mean - APOGEE);
        double eq = Math.toDegrees(Math.asin(EPICYCLE / 360.0 * Math.sin(anomaly)));
        return SolarCalc.mod360(mean - eq);
    }

    /** The moment that decides which month a civil day belongs to. */
    private static long deciding(Sunset sunset, LocalDate date) {
        return sunset.at(date) + Math.round(CALIBRATION_HOURS * 3_600_000);
    }

    static int signAt(long epochMillis) {
        return (int) Math.floor(traditionalSun(epochMillis) / 30.0) % 12;
    }

    /** Degrees past the start of the current sign. */
    private static double intoSign(long epochMillis) {
        return traditionalSun(epochMillis) % 30.0;
    }

    public static TamilDate of(LocalDate date, Sunset sunset) {
        long s = deciding(sunset, date);
        int month = signAt(s);
        LocalDate first = date;
        // Walk back to the first day whose sunset already falls in this sign (at most ~32 days).
        for (int i = 0; i < 40; i++) {
            LocalDate prev = first.minusDays(1);
            if (signAt(deciding(sunset, prev)) != month) break;
            first = prev;
        }
        int day = (int) (date.toEpochDay() - first.toEpochDay()) + 1;
        // Near a month boundary (first or last day, transit close to the deciding moment) the
        // real almanac may differ by a day.
        boolean approx = intoSign(deciding(sunset, first)) < MARGIN
                || 30.0 - intoSign(deciding(sunset, first.minusDays(1))) < MARGIN;
        LocalDate next = date.plusDays(1);
        if (signAt(deciding(sunset, next)) != month) {
            approx |= intoSign(deciding(sunset, next)) < MARGIN || 30.0 - intoSign(s) < MARGIN;
        }
        // The 60-year name changes on Chithirai 1 (mid-April); the Thiruvalluvar year on Thai 1 (mid-January).
        // Months up to Margazhi run April..mid-January; Thai..Panguni run mid-January..mid-April.
        boolean beforeThai = month <= 8;
        boolean januaryMargazhi = beforeThai && date.getMonthValue() < 4;
        int startYear = beforeThai && !januaryMargazhi ? date.getYear() : date.getYear() - 1;
        int yearIndex = Math.floorMod(startYear - 1987, 60);
        int tvYear = januaryMargazhi ? date.getYear() + 30 : date.getYear() + 31;
        return new TamilDate(month, day, yearIndex, tvYear, approx);
    }
}
