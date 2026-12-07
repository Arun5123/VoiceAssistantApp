package com.example.voiceassistant.features.tamil;

import java.time.LocalDate;

/**
 * Sunrise, sunset and the sun's longitude, computed offline with NOAA's solar position equations
 * (the "General Solar Position" spreadsheet by the NOAA Global Monitoring Laboratory, based on
 * Meeus, Astronomical Algorithms). Accurate to about a minute for latitudes below 60 degrees.
 */
public final class SolarCalc {
    private SolarCalc() {}

    /** Sunrise and sunset as epoch milliseconds (UTC); either is null when the sun doesn't rise/set. */
    public static final class SunTimes {
        public final Long sunrise;
        public final Long sunset;
        public final long solarNoon;

        SunTimes(Long sunrise, Long sunset, long solarNoon) {
            this.sunrise = sunrise;
            this.sunset = sunset;
            this.solarNoon = solarNoon;
        }
    }

    /** Standard altitude of the sun's upper limb at rise/set, including refraction (degrees). */
    private static final double ZENITH = 90.833;

    /**
     * Sun times for the given date at the given place. {@code date} is the local calendar date; the
     * events are the ones around the local solar noon of that date. Longitude is east-positive.
     */
    public static SunTimes sunTimes(LocalDate date, double lat, double lon) {
        double utcMidnightJd = date.toEpochDay() + 2440587.5;
        // First pass at local noon, then refine each event at its own time (the sun moves a bit).
        double noonMin = solarNoonMinutes(utcMidnightJd + (720 - 4 * lon) / 1440.0, lon);
        noonMin = solarNoonMinutes(utcMidnightJd + noonMin / 1440.0, lon);
        Long rise = event(utcMidnightJd, lat, lon, noonMin, true);
        Long set = event(utcMidnightJd, lat, lon, noonMin, false);
        return new SunTimes(rise, set, toMillis(utcMidnightJd, noonMin));
    }

    private static Long event(double midnightJd, double lat, double lon, double noonMin, boolean rise) {
        double t = noonMin;
        for (int i = 0; i < 3; i++) {
            double jc = julianCentury(midnightJd + t / 1440.0);
            double ha = hourAngle(lat, declination(jc));
            if (Double.isNaN(ha)) return null;
            double eq = equationOfTime(jc);
            double noon = 720 - 4 * lon - eq;
            t = rise ? noon - 4 * ha : noon + 4 * ha;
        }
        return toMillis(midnightJd, t);
    }

    private static double solarNoonMinutes(double jd, double lon) {
        return 720 - 4 * lon - equationOfTime(julianCentury(jd));
    }

    private static long toMillis(double midnightJd, double minutesUtc) {
        double epochDays = midnightJd - 2440587.5;
        return Math.round((epochDays * 1440 + minutesUtc) * 60_000);
    }

    static double julianDay(long epochMillis) {
        return epochMillis / 86_400_000.0 + 2440587.5;
    }

    private static double julianCentury(double jd) {
        return (jd - 2451545.0) / 36525.0;
    }

    private static double geomMeanLongSun(double jc) {
        double l = 280.46646 + jc * (36000.76983 + jc * 0.0003032);
        return mod360(l);
    }

    private static double geomMeanAnomalySun(double jc) {
        return 357.52911 + jc * (35999.05029 - 0.0001537 * jc);
    }

    private static double eccentricity(double jc) {
        return 0.016708634 - jc * (0.000042037 + 0.0000001267 * jc);
    }

    private static double equationOfCenter(double jc) {
        double m = Math.toRadians(geomMeanAnomalySun(jc));
        return Math.sin(m) * (1.914602 - jc * (0.004817 + 0.000014 * jc))
                + Math.sin(2 * m) * (0.019993 - 0.000101 * jc)
                + Math.sin(3 * m) * 0.000289;
    }

    /** Apparent (tropical) ecliptic longitude of the sun in degrees, 0..360. */
    static double apparentLongitude(double jc) {
        double trueLong = geomMeanLongSun(jc) + equationOfCenter(jc);
        double omega = Math.toRadians(125.04 - 1934.136 * jc);
        return mod360(trueLong - 0.00569 - 0.00478 * Math.sin(omega));
    }

    /** Apparent tropical longitude of the sun at an instant. */
    public static double sunLongitude(long epochMillis) {
        return apparentLongitude(julianCentury(julianDay(epochMillis)));
    }

    private static double obliquityCorrected(double jc) {
        double seconds = 21.448 - jc * (46.815 + jc * (0.00059 - jc * 0.001813));
        double mean = 23 + (26 + seconds / 60) / 60;
        return mean + 0.00256 * Math.cos(Math.toRadians(125.04 - 1934.136 * jc));
    }

    private static double declination(double jc) {
        double e = Math.toRadians(obliquityCorrected(jc));
        double lambda = Math.toRadians(apparentLongitude(jc));
        return Math.toDegrees(Math.asin(Math.sin(e) * Math.sin(lambda)));
    }

    /** Equation of time in minutes. */
    private static double equationOfTime(double jc) {
        double eps = Math.toRadians(obliquityCorrected(jc));
        double l0 = Math.toRadians(geomMeanLongSun(jc));
        double e = eccentricity(jc);
        double m = Math.toRadians(geomMeanAnomalySun(jc));
        double y = Math.tan(eps / 2) * Math.tan(eps / 2);
        double v = y * Math.sin(2 * l0) - 2 * e * Math.sin(m) + 4 * e * y * Math.sin(m) * Math.cos(2 * l0)
                - 0.5 * y * y * Math.sin(4 * l0) - 1.25 * e * e * Math.sin(2 * m);
        return 4 * Math.toDegrees(v);
    }

    /** Hour angle of sunrise in degrees, NaN when the sun stays above or below the horizon. */
    private static double hourAngle(double lat, double decl) {
        double phi = Math.toRadians(lat);
        double d = Math.toRadians(decl);
        double cos = Math.cos(Math.toRadians(ZENITH)) / (Math.cos(phi) * Math.cos(d)) - Math.tan(phi) * Math.tan(d);
        if (cos > 1 || cos < -1) return Double.NaN;
        return Math.toDegrees(Math.acos(cos));
    }

    static double mod360(double x) {
        double r = x % 360;
        return r < 0 ? r + 360 : r;
    }
}
