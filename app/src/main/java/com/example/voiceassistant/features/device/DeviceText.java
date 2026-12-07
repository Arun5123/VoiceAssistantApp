package com.example.voiceassistant.features.device;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formatting for spoken phone-status answers (pure Java, unit-tested). */
public final class DeviceText {
    private DeviceText() {}

    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    /** 23_412_000_000 -> "23.4 GB"; below 1 GB -> "812 MB". Decimal units, like Android's Settings. */
    public static String size(long bytes, boolean tamil) {
        double gb = bytes / 1e9;
        if (gb >= 1) {
            String n = gb >= 10 ? String.valueOf(Math.round(gb)) : trim1(gb);
            return n + (tamil ? " ஜிபி" : " GB");
        }
        long mb = Math.round(bytes / 1e6);
        return mb + (tamil ? " எம்பி" : " MB");
    }

    /** One decimal, without a trailing ".0". */
    static String trim1(double v) {
        String s = String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    public static int percentUsed(long total, long free) {
        if (total <= 0) return 0;
        return (int) Math.round((total - free) * 100.0 / total);
    }

    /** BatteryManager.BATTERY_HEALTH_* -> words. */
    public static String health(int code, boolean tamil) {
        switch (code) {
            case 2: return tamil ? "நன்றாக உள்ளது" : "good";
            case 3: return tamil ? "அதிக சூடாக உள்ளது" : "overheating";
            case 4: return tamil ? "செயலிழந்துவிட்டது" : "dead";
            case 5: return tamil ? "அதிக மின்னழுத்தத்தில் உள்ளது" : "over voltage";
            case 6: return tamil ? "ஏதோ கோளாறு உள்ளது" : "reporting a failure";
            case 7: return tamil ? "மிகக் குளிராக உள்ளது" : "too cold";
            default: return null;
        }
    }

    /** Tenths of a degree -> "32.5". */
    public static String celsius(int tenths) {
        return trim1(tenths / 10.0);
    }

    public enum Heat { COLD, NORMAL, WARM, HOT }

    public static Heat heat(int tenths) {
        if (tenths < 100) return Heat.COLD;
        if (tenths < 400) return Heat.NORMAL;
        if (tenths < 450) return Heat.WARM;
        return Heat.HOT;
    }

    /** Millivolts -> "4.12". */
    public static String volts(int millivolts) {
        String s = String.format(Locale.ROOT, "%.2f", millivolts / 1000.0);
        return s.endsWith("0") ? s.substring(0, s.length() - 1) : s;
    }

    /** "2026-10-01" -> "1 October 2026" (Tamil: "2026 அக்டோபர் 1"); null if unparsable. */
    public static String patchDate(String iso, boolean tamil) {
        if (iso == null) return null;
        Matcher m = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})").matcher(iso.trim());
        if (!m.find()) return null;
        int month = Integer.parseInt(m.group(2));
        int day = Integer.parseInt(m.group(3));
        if (month < 1 || month > 12) return null;
        return tamil ? m.group(1) + " " + MONTHS_TA[month - 1] + " " + day
                : day + " " + MONTHS_EN[month - 1] + " " + m.group(1);
    }

    /** "16" / "16.0" -> "16"; keeps "8.1". */
    public static String release(String release) {
        if (release == null || release.isEmpty()) return "";
        return release.endsWith(".0") ? release.substring(0, release.length() - 2) : release;
    }

    /** TelephonyManager.NETWORK_TYPE_* -> "5G", "4G", "3G", "2G", or null. */
    public static String generation(int networkType) {
        switch (networkType) {
            case 20: return "5G";                       // NR
            case 13: case 19: return "4G";              // LTE, LTE_CA
            case 3: case 5: case 6: case 8: case 9: case 10: case 12: case 14: case 15: case 17:
                return "3G";                            // UMTS, EVDO, HSPA family, eHRPD, TD-SCDMA
            case 1: case 2: case 4: case 7: case 11: case 16:
                return "2G";                            // GPRS, EDGE, CDMA, 1xRTT, iDEN, GSM
            default: return null;
        }
    }

    /** Signal bars 0-4 -> words. */
    public static String signal(int level, boolean tamil) {
        switch (Math.max(0, Math.min(4, level))) {
            case 4: return tamil ? "மிக நன்றாக" : "excellent";
            case 3: return tamil ? "நன்றாக" : "good";
            case 2: return tamil ? "பரவாயில்லை" : "fair";
            case 1: return tamil ? "குறைவாக" : "weak";
            default: return tamil ? "மிகக் குறைவாக" : "very weak";
        }
    }

    /** Wi-Fi RSSI (dBm) -> 0-4 bars, close to what the status bar shows. */
    public static int wifiBars(int rssi) {
        if (rssi <= -100 || rssi == Integer.MIN_VALUE) return 0;
        if (rssi >= -55) return 4;
        if (rssi >= -67) return 3;
        if (rssi >= -75) return 2;
        if (rssi >= -85) return 1;
        return 0;
    }

    /** "\"HomeNet\"" -> "HomeNet"; null for the redacted "<unknown ssid>". */
    public static String ssid(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        if (s.isEmpty() || s.equalsIgnoreCase("<unknown ssid>") || s.equals("0x")) return null;
        return s;
    }

    private static final Pattern IPIFY = Pattern.compile("\"ip\"\\s*:\\s*\"([0-9a-fA-F:.]{3,45})\"");

    /** {"ip":"110.226.113.214"} -> "110.226.113.214"; null otherwise. */
    public static String ipFromJson(String json) {
        if (json == null) return null;
        Matcher m = IPIFY.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    /** "192.168.1.5" -> "192 dot 168 dot 1 dot 5" so TTS doesn't read it as a decimal number. */
    public static String speakIp(String ip, boolean tamil) {
        if (ip == null) return "";
        if (ip.contains(":")) return ip; // IPv6: too long to speak nicely, shown as is
        return ip.replace(".", tamil ? " புள்ளி " : " dot ");
    }

    /** Whether an IPv4 address is private (LAN). */
    public static boolean isPrivateIpv4(String ip) {
        if (ip == null) return false;
        return ip.startsWith("10.") || ip.startsWith("192.168.") || ip.matches("^172\\.(1[6-9]|2\\d|3[01])\\..*")
                || ip.startsWith("100.") && ip.matches("^100\\.(6[4-9]|[7-9]\\d|1[01]\\d|12[0-7])\\..*");
    }
}
