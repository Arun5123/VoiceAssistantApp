package com.example.voiceassistant.features.delivery;

import com.example.voiceassistant.features.delivery.DeliveryRules.Bucket;
import com.example.voiceassistant.features.delivery.DeliveryRules.Summary;

import java.util.List;
import java.util.TimeZone;

/**
 * What Jarvis says and shows about deliveries. Pure: every line has its Tamil variant, chosen by {@code tamil}. On a locked
 * phone item names, codes and links are never spoken: only counts and statuses.
 */
public final class DeliveryText {
    private DeliveryText() {}

    private static final int NAMES_SPOKEN = 4;

    /** "a", "a and b", "a, b and c" (at most {@link #NAMES_SPOKEN}, then "and N more"). */
    static String names(List<DeliveryItem> items, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        int n = Math.min(items.size(), NAMES_SPOKEN);
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                if (i == n - 1 && items.size() <= NAMES_SPOKEN) sb.append(tamil ? " மற்றும் " : " and ");
                else sb.append(", ");
            }
            sb.append(items.get(i).name());
        }
        if (items.size() > NAMES_SPOKEN) {
            int more = items.size() - NAMES_SPOKEN;
            sb.append(tamil ? " மற்றும் இன்னும் " + more : " and " + more + " more");
        }
        return sb.toString();
    }

    /** The answer to "any deliveries today": arriving, delivered and failed attempts. */
    public static String today(Summary s, long now, TimeZone tz, boolean tamil, boolean locked) {
        int today = DeliveryDates.ymd(now, tz);
        List<DeliveryItem> arriving = s.get(Bucket.ARRIVING_TODAY);
        List<DeliveryItem> delivered = s.get(Bucket.DELIVERED_TODAY);
        List<DeliveryItem> failed = s.get(Bucket.NEEDS_ACTION);
        StringBuilder sb = new StringBuilder();
        int n = arriving.size();
        if (n == 0) {
            sb.append(tamil ? "இன்று எதிர்பார்க்கப்படும் டெலிவரி இல்லை." : "No deliveries expected today.");
        } else if (locked) {
            sb.append(tamil ? n + " டெலிவரி இன்று வரும். பொருட்களின் பெயர்களைக் கேட்க போனை அன்லாக் செய்யுங்கள."
                    : n + (n == 1 ? " delivery" : " deliveries") + " expected today. Unlock the phone to hear what they are.");
        } else {
            sb.append(tamil ? n + " டெலிவரி இன்று வரவிருக்கிறது: " + names(arriving, true) + "."
                    : n + (n == 1 ? " delivery" : " deliveries") + " expected today: " + names(arriving, false) + ".");
        }
        if (!delivered.isEmpty()) {
            sb.append(' ');
            if (locked) {
                sb.append(tamil ? delivered.size() + " டெலிவரி இன்று ஆகிவிட்டது." : delivered.size() + " delivered today.");
            } else {
                sb.append(tamil ? "இன்று ஆகிவிட்டது: " + names(delivered, true) + "." : "Delivered today: " + names(delivered, false) + ".");
            }
        }
        if (!failed.isEmpty()) {
            sb.append(' ');
            sb.append(tamil ? "டெலிவரி முயற்சி தோல்வி. ஆப்பில் பாருங்கள்." : "A delivery attempt failed, so check the app.");
        }
        return sb.toString().trim();
    }

    /** The answer to "where is my order" / "track my Flipkart order": one short line per order, the first three. */
    public static String track(List<DeliveryItem> items, long now, TimeZone tz, boolean tamil, boolean locked, String appAsked) {
        if (items.isEmpty()) {
            if (appAsked == null || appAsked.isEmpty()) {
                return tamil ? "கடந்த 10 நாட்களில் ஆர்டர் மெசேஜ் எதுவும் இல்லை." : "I don't see any order messages from the last 10 days.";
            }
            return tamil ? appAsked + " ஆர்டர் எதுவும் கடந்த 10 நாட்களில் இல்லை." : "I don't see a " + appAsked + " order from the last 10 days.";
        }
        int today = DeliveryDates.ymd(now, tz);
        StringBuilder sb = new StringBuilder();
        if (locked) {
            sb.append(tamil ? items.size() + " ஆர்டர்கள். விவரங்களைக் கேட்க போனை அன்லாக் செய்யுங்கள்."
                    : items.size() + (items.size() == 1 ? " order" : " orders") + ". Unlock the phone to hear the details.");
            return sb.toString();
        }
        int spoken = 0;
        for (DeliveryItem d : items) {
            if (spoken++ == 3) break;
            if (sb.length() > 0) sb.append(' ');
            sb.append(line(d, today, tz, tamil)).append('.');
        }
        if (items.size() > 3) {
            sb.append(' ').append(tamil ? "இன்னும் " + (items.size() - 3) + " ஆர்டர்கள் திரையில் உள்ளன."
                    : (items.size() - 3) + " more are on the screen.");
        }
        return sb.toString();
    }

    /** "Flipkart earbuds is out for delivery, expected today" (no final stop). */
    static String line(DeliveryItem d, int today, TimeZone tz, boolean tamil) {
        String label = d.expectedDay > 0 ? DeliveryDates.label(d.expectedDay, today, tz, tamil) : "";
        if (tamil) {
            return d.name() + " " + statusTa(d.status) + (label.isEmpty() ? "" : ", " + label + " வரும்");
        }
        return d.name() + " " + statusEn(d.status) + (label.isEmpty() ? "" : ", expected " + label);
    }

    static String statusEn(DeliveryItem.Status s) {
        switch (s) {
            case SHIPPED: return "has been shipped";
            case OUT_FOR_DELIVERY: return "is out for delivery";
            case DELIVERED: return "was delivered";
            case FAILED: return "couldn't be delivered";
            case CANCELLED: return "was cancelled";
            case RETURNED: return "is being returned";
            default: return "has been placed";
        }
    }

    static String statusTa(DeliveryItem.Status s) {
        switch (s) {
            case SHIPPED: return "அனுப்பப்பட்டுள்ளது";
            case OUT_FOR_DELIVERY: return "டெலிவரிக்கு வெளியே வந்துள்ளது";
            case DELIVERED: return "டெலிவரி ஆகிவிட்டது";
            case FAILED: return "டெலிவரி ஆகவில்லை";
            case CANCELLED: return "ரத்து செய்யப்பட்டது";
            case RETURNED: return "திரும்ப அனுப்பப்படுகிறது";
            default: return "ஆர்டர் செய்யப்பட்டுள்ளது";
        }
    }

    /** The morning heads-up: "2 deliveries expected today: Flipkart earbuds, Amazon charger." Empty when nothing is due today. */
    public static String headsUp(List<DeliveryItem> arriving, boolean tamil, boolean locked) {
        int n = arriving.size();
        if (n == 0) return "";
        if (locked) {
            return tamil ? n + " டெலிவரி இன்று வரும். பொருட்களின் பெயர்களைக் கேட்க போனை அன்லாக் செய்யுங்கள்."
                    : n + (n == 1 ? " delivery" : " deliveries") + " expected today. Unlock the phone to hear what they are.";
        }
        return tamil ? "இன்று " + n + " டெலிவரி வரவிருக்கிறது: " + names(arriving, true) + "."
                : n + (n == 1 ? " delivery" : " deliveries") + " expected today: " + names(arriving, false) + ".";
    }

    /** "The delivery code for Flipkart earbuds is 4 8 2 1." Only said on an unlocked phone. */
    public static String code(DeliveryItem d, boolean tamil) {
        return tamil ? d.name() + " டெலிவரி குறியீடு " + spokenDigits(d.otp) + "."
                : "The delivery code for " + d.name() + " is " + spokenDigits(d.otp) + ".";
    }

    /** The codes of the orders arriving today (two at most). Said only on an unlocked phone: the caller checks that. */
    public static String codes(List<DeliveryItem> arriving, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        int said = 0;
        for (DeliveryItem d : arriving) {
            if (d.otp.isEmpty() || said == 2) continue;
            said++;
            if (sb.length() > 0) sb.append(' ');
            sb.append(code(d, tamil));
        }
        return sb.toString();
    }

    /** "4821" -> "4 8 2 1", so the voice reads each digit. */
    public static String spokenDigits(String digits) {
        StringBuilder sb = new StringBuilder();
        for (char c : digits.toCharArray()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(c);
        }
        return sb.toString();
    }

    /** A code for the screen: all of it when unlocked, else only the last two digits. */
    public static String maskCode(String code, boolean unlocked) {
        if (code == null || code.isEmpty()) return "";
        if (unlocked || code.length() <= 2) return unlocked ? code : "••••";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < code.length() - 2; i++) sb.append('•');
        return sb.append(code.substring(code.length() - 2)).toString();
    }
}
