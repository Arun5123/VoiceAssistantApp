package com.example.voiceassistant.features.vault;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** One saved document: its kind, main number, holder, expiry and the other details read from it. */
public final class VaultDoc {
    public static final String DOB = "dob";
    public static final String GENDER = "gender";
    public static final String FATHER = "father";
    public static final String ISSUED = "issued";
    public static final String INSURER = "insurer";
    public static final String PREMIUM = "premium";
    public static final String SUM = "sum";
    /** Insurance kind: car, bike, health, life, travel, home. */
    public static final String KIND = "kind";
    public static final String VEHICLE = "vehicle";
    /** Warranty item in plain words ("fridge", "TV"). */
    public static final String ITEM = "item";
    public static final String BRAND = "brand";
    public static final String MODEL = "model";
    public static final String PURCHASE = "purchase";
    public static final String MONTHS = "months";
    public static final String SERIAL = "serial";
    public static final String MATURITY = "maturity";

    public String id = UUID.randomUUID().toString();
    public DocType type;
    /** How Jarvis calls it: "PAN card", "car insurance", "Samsung TV warranty". */
    public String label;
    public String number;
    public String name;
    public LocalDate expiry;
    public long savedAt;
    /** The number failed its checksum or was hard to read: Jarvis says so when confirming. */
    public boolean uncertain;
    /** Only the last digits are known (a masked e-Aadhaar). */
    public boolean masked;
    public final Map<String, String> fields = new LinkedHashMap<>();
    /** The scanned text, kept (encrypted) so later questions can be answered. */
    public String rawText;

    public VaultDoc(DocType type) {
        this.type = type;
        this.label = type.english;
    }

    public String field(String key) {
        return fields.get(key);
    }

    public void put(String key, String value) {
        if (value != null && !value.trim().isEmpty()) fields.put(key, value.trim());
    }

    /** Whether "car", "health", "fridge", "Samsung" etc. describe this document. */
    public boolean describedBy(String qualifier) {
        if (qualifier == null || qualifier.isEmpty()) return true;
        String q = Items.canonical(qualifier.toLowerCase(Locale.ROOT).trim());
        String hay = (label + " " + String.join(" ", fields.values())).toLowerCase(Locale.ROOT);
        if (hay.contains(q)) return true;
        String item = field(ITEM);
        if (item != null && Items.canonical(item.toLowerCase(Locale.ROOT)).equals(q)) return true;
        String kind = field(KIND);
        return kind != null && Items.sameKind(kind, q);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("type", type.name());
        o.put("label", label);
        if (number != null) o.put("number", number);
        if (name != null) o.put("name", name);
        if (expiry != null) o.put("expiry", expiry.toString());
        o.put("savedAt", savedAt);
        o.put("uncertain", uncertain);
        o.put("masked", masked);
        JSONObject f = new JSONObject();
        for (Map.Entry<String, String> e : fields.entrySet()) f.put(e.getKey(), e.getValue());
        o.put("fields", f);
        if (rawText != null) o.put("raw", rawText);
        return o;
    }

    public static VaultDoc fromJson(JSONObject o) {
        DocType type;
        try {
            type = DocType.valueOf(o.optString("type", ""));
        } catch (IllegalArgumentException e) {
            return null;
        }
        VaultDoc d = new VaultDoc(type);
        d.id = o.optString("id", d.id);
        d.label = o.optString("label", type.english);
        d.number = o.has("number") ? o.optString("number") : null;
        d.name = o.has("name") ? o.optString("name") : null;
        try {
            d.expiry = o.has("expiry") ? LocalDate.parse(o.optString("expiry")) : null;
        } catch (RuntimeException e) {
            d.expiry = null;
        }
        d.savedAt = o.optLong("savedAt", 0);
        d.uncertain = o.optBoolean("uncertain", false);
        d.masked = o.optBoolean("masked", false);
        JSONObject f = o.optJSONObject("fields");
        if (f != null) {
            Iterator<String> keys = f.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                d.fields.put(k, f.optString(k));
            }
        }
        d.rawText = o.has("raw") ? o.optString("raw") : null;
        return d;
    }
}
