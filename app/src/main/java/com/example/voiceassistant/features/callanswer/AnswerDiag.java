package com.example.voiceassistant.features.callanswer;

import java.util.LinkedHashMap;
import java.util.Map;

/** Step-by-step record of one answered call, so the first real test call shows what works on this phone. */
public final class AnswerDiag {
    public enum State { OK, FAIL, SKIP }

    private final Map<String, State> steps = new LinkedHashMap<>();
    private final Map<String, String> notes = new LinkedHashMap<>();
    private int textLen = -1;
    private String ttsPath = "";
    private boolean hungUp;
    private boolean timedOut;
    private boolean echoOnly;
    private long elapsedMs;

    public static final String[] ORDER = {"answered", "speakerOn", "volumeSet", "ttsStarted", "ttsDone", "micHeard", "ended"};

    public AnswerDiag() {
        for (String s : ORDER) steps.put(s, State.SKIP);
    }

    public void set(String step, boolean ok) {
        steps.put(step, ok ? State.OK : State.FAIL);
    }

    public void skip(String step) {
        steps.put(step, State.SKIP);
    }

    public State get(String step) {
        State s = steps.get(step);
        return s == null ? State.SKIP : s;
    }

    public void setTextLen(int n) {
        textLen = n;
    }

    public int textLen() {
        return textLen;
    }

    public void setTtsPath(String p) {
        ttsPath = p == null ? "" : p;
    }

    public void setHungUp(boolean b) {
        hungUp = b;
    }

    public boolean hungUp() {
        return hungUp;
    }

    public void setTimedOut(boolean b) {
        timedOut = b;
    }

    public void setEchoOnly(boolean b) {
        echoOnly = b;
    }

    public void setElapsedMs(long ms) {
        elapsedMs = ms;
    }

    public long elapsedSec() {
        return Math.max(1, elapsedMs / 1000);
    }

    public void note(String key, String value) {
        notes.put(key, value);
    }

    public String noteValue(String key) {
        String v = notes.get(key);
        return v == null ? "" : v;
    }

    /** Rebuilds a diagnostics record from its {@link #line()} text. */
    public static AnswerDiag parse(String line) {
        AnswerDiag d = new AnswerDiag();
        if (line == null) return d;
        for (String tok : line.trim().split("\\s+")) {
            int eq = tok.indexOf('=');
            if (eq < 0) {
                if (tok.equals("callerHungUp")) d.hungUp = true;
                else if (tok.equals("hardTimeout")) d.timedOut = true;
                else if (tok.equals("heardOnlyOwnVoice")) d.echoOnly = true;
                continue;
            }
            String k = tok.substring(0, eq);
            String v = tok.substring(eq + 1);
            if (d.steps.containsKey(k)) {
                d.steps.put(k, v.equals("ok") ? State.OK : v.equals("fail") ? State.FAIL : State.SKIP);
            } else if (k.equals("textLen")) {
                try {
                    d.textLen = Integer.parseInt(v);
                } catch (NumberFormatException ignored) {
                    d.textLen = -1;
                }
            } else if (k.equals("elapsed") && v.endsWith("s")) {
                try {
                    d.elapsedMs = Long.parseLong(v.substring(0, v.length() - 1)) * 1000L;
                } catch (NumberFormatException ignored) {
                    d.elapsedMs = 0;
                }
            } else if (k.equals("ttsPath")) {
                d.ttsPath = v;
            } else {
                d.notes.put(k, v);
            }
        }
        return d;
    }

    /** One greppable line: "answered=ok speakerOn=ok volumeSet=ok ttsStarted=ok ttsDone=ok micHeard=ok textLen=23 ended=ok". */
    public String line() {
        StringBuilder sb = new StringBuilder();
        for (String s : ORDER) {
            if (s.equals("ended") && sb.length() > 0) sb.append("textLen=").append(textLen).append(' ');
            sb.append(s).append('=').append(get(s).name().toLowerCase(java.util.Locale.ROOT)).append(' ');
        }
        if (!ttsPath.isEmpty()) sb.append("ttsPath=").append(ttsPath).append(' ');
        if (hungUp) sb.append("callerHungUp ");
        if (timedOut) sb.append("hardTimeout ");
        if (echoOnly) sb.append("heardOnlyOwnVoice ");
        sb.append("elapsed=").append(elapsedMs / 1000).append('s');
        for (Map.Entry<String, String> e : notes.entrySet()) sb.append(' ').append(e.getKey()).append('=').append(e.getValue());
        return sb.toString();
    }

    /** The plain-spoken verdict: what worked and the first thing that did not, with the likely cause. */
    public String spoken(boolean ta) {
        if ("text".equals(notes.get("route"))) {
            String why = notes.get("reason");
            String w = AnswerText.reasonWords(why, ta);
            boolean sent = !"fail".equals(notes.get("sms"));
            if (ta) return "கடைசி அழைப்பை நான் குரலில் எடுக்கவில்லை, ஏனென்றால் " + w + ". " + (sent ? "அழைத்தவருக்கு SMS அனுப்பினேன்." : "SMS அனுப்ப முடியவில்லை.");
            return "I didn't answer the last call by voice because " + w + ". " + (sent ? "I texted the caller instead." : "I couldn't send the text.");
        }
        if (get("answered") == State.FAIL) {
            return ta ? "அழைப்பை என்னால் எடுக்க முடியவில்லை. \"தொலைபேசி அழைப்புகளுக்கு பதிலளி\" அனுமதி இருக்கிறதா என்று பாருங்கள்."
                    : "I couldn't answer the call. Check that Jarvis has the \"Answer phone calls\" permission.";
        }
        StringBuilder sb = new StringBuilder(ta ? "கடைசி அழைப்பை எடுத்தேன். " : "I answered the last call. ");
        if (get("speakerOn") == State.FAIL) {
            sb.append(ta ? "ஆனால் ஸ்பீக்கர் ஆகவில்லை, அதனால் அழைப்பாளருக்கு என் குரல் கேட்டிருக்காது. " : "But the speaker would not turn on, so the caller probably could not hear me. ");
        }
        if (get("ttsStarted") == State.FAIL) {
            sb.append(ta ? "என் குரல் தொடங்கவில்லை. " : "My voice did not start. ");
        } else if (get("ttsDone") == State.FAIL) {
            sb.append(ta ? "வாழ்த்து முழுதாக முடியவில்லை. " : "The greeting did not finish. ");
        }
        if (get("volumeSet") == State.FAIL) {
            sb.append(ta ? "அழைப்பு ஒலியளவை உயர்த்த முடியவில்லை. " : "I could not raise the call volume. ");
        }
        if (echoOnly) {
            sb.append(ta ? "மைக் என் சொந்தக் குரலை மட்டுமே கேட்டது. " : "The mic only picked up my own voice coming back. ");
        } else if (get("micHeard") == State.FAIL) {
            sb.append(ta ? "அழைப்பாளரிடமிருந்து எதுவும் கேட்கவில்லை; அழைப்பின்போது போன் மைக்கை அமைதியாக்குகிறதோ என்னவோ. "
                    : "I heard nothing from the caller. The phone may silence the mic during calls, or the room was too quiet. ");
        } else if (get("micHeard") == State.OK && textLen == 0) {
            sb.append(ta ? "அழைப்பாளர் பேசினார், ஆனால் வார்த்தைகள் புரியவில்லை. " : "The caller spoke but I could not make out the words. ");
        } else if (get("micHeard") == State.OK) {
            sb.append(ta ? "அழைப்பாளர் பேசியது " + textLen + " எழுத்துகள் புரிந்தன. " : "I understood " + textLen + " characters of what the caller said. ");
        }
        if ("fail".equals(notes.get("muted"))) {
            sb.append(ta ? "அழைப்பாளர் உங்களைக் கேட்காமல் இருக்க மைக்கை அடக்க முடியவில்லை. " : "I couldn't mute the call, so the caller may have heard the room. ");
        }
        if ("false".equals(notes.get("micHeardWhileMuted")) && "true".equals(notes.get("smsFallback"))) {
            sb.append(ta ? "அழைப்பு அடக்கப்பட்டபோது மைக் எதையும் கேட்கவில்லை, அதனால் SMS அனுப்பச் சொன்னேன். " : "The mic heard nothing while the call was muted, so I asked them to send an SMS. ");
        }
        if (hungUp) sb.append(ta ? "அழைப்பாளர் இடையில் துண்டித்தார். " : "The caller hung up on their own. ");
        if (timedOut) sb.append(ta ? "60 வினாடி வரம்பில் முடித்தேன். " : "I stopped at the 60 second limit. ");
        if (get("ended") == State.FAIL) sb.append(ta ? "அழைப்பை என்னால் துண்டிக்க முடியவில்லை. " : "I could not end the call. ");
        boolean allOk = get("speakerOn") == State.OK && get("ttsStarted") == State.OK && get("ttsDone") == State.OK && get("micHeard") == State.OK;
        if (allOk && !hungUp && !timedOut && get("ended") == State.OK) sb.append(ta ? "எல்லாம் வேலை செய்தது." : "Everything worked.");
        return sb.toString().trim();
    }
}
