package com.example.voiceassistant.features.timetools;


import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "What time is it in London", "time difference between India and USA", "what time zone is Dubai
 * in", "9 pm India time in New York". Runs before the built-in time command, which would otherwise
 * give the local time. Places missing from the offline table are looked up with Open-Meteo's
 * keyless geocoding API, which returns each place's IANA time zone.
 */
public class WorldClockFeature implements Feature {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final MainThread MAIN = MainThread.get();
    private static final String GEOCODE = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name=";

    @Override
    public String id() {
        return "worldclock";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return WorldClock.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        WorldClock.Request r = WorldClock.parse(command);
        if (r == null) {
            c.reply(c.t("மன்னிக்கவும், எந்த இடம் என்று புரியவில்லை.", "Sorry, which place did you mean?"));
            return;
        }
        boolean lookupA = r.a != null && r.a.needsLookup();
        boolean lookupB = r.b != null && r.b.needsLookup();
        if (!lookupA && !lookupB) {
            speak(c, r);
            return;
        }
        IO.execute(() -> {
            WorldClock.Target a = lookupA ? geocode(r.a) : r.a;
            WorldClock.Target b = lookupB ? geocode(r.b) : r.b;
            MAIN.post(() -> {
                WorldClock.Target missing = a == null ? r.a : b == null ? r.b : null;
                if (missing != null) {
                    c.reply(c.t("மன்னிக்கவும், \"" + missing.label + "\" என்ற இடத்தைக் கண்டுபிடிக்க முடியவில்லை. "
                                    + "இணைய இணைப்பைச் சரிபார்த்து, இடத்தின் பெயரை மீண்டும் சொல்லுங்கள்.",
                            "Sorry, I couldn't find a place called " + missing.label
                                    + ". Please check the internet connection or say the city's name again."));
                    return;
                }
                speak(c, r.with(a, b));
            });
        });
    }

    private void speak(Conversation c, WorldClock.Request r) {
        try {
            Phrase p = WorldClock.answer(r, Instant.now(), ZoneId.systemDefault());
            c.reply(c.t(p.tamil, p.english));
        } catch (RuntimeException e) {
            // A bad zone id from the geocoder.
            c.reply(c.t("மன்னிக்கவும், அந்த இடத்தின் நேர மண்டலம் கிடைக்கவில்லை.",
                    "Sorry, I couldn't work out that place's time zone."));
        }
    }

    /** Blocking; background thread only. Returns null when not found or offline. */
    private static WorldClock.Target geocode(WorldClock.Target t) {
        try {
            String body = Http.get(GEOCODE + Http.enc(t.query));
            if (body == null) return null;
            JSONArray results = new JSONObject(body).optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            JSONObject first = results.getJSONObject(0);
            String zone = first.optString("timezone", "");
            if (zone.isEmpty()) return null;
            ZoneId.of(zone);
            String name = first.optString("name", t.label);
            String country = first.optString("country", "");
            // The geocoder matches loosely ("heaven" -> "Heavener"); accept only the place that was said.
            if (!WorldClock.sameName(t.query, name) && !WorldClock.sameName(t.query, first.optString("admin1", ""))
                    && !WorldClock.sameName(t.query, country)) {
                return null;
            }
            String label = country.isEmpty() || country.equalsIgnoreCase(name) ? name : name + ", " + country;
            return t.resolved(label, zone);
        } catch (Exception e) {
            return null;
        }
    }
}
