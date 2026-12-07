package com.example.voiceassistant.features.language;

import com.example.voiceassistant.answers.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Free keyless dictionary lookups. Blocking: call from a background thread.
 * - dictionaryapi.dev (Wiktionary): meanings, parts of speech, examples, some synonyms/antonyms.
 * - Datamuse: synonyms (rel_syn), antonyms (rel_ant), WordNet definitions and CMU pronunciations.
 */
final class DictionaryClient {
    /** Result of a lookup; {@code offline} means no service answered at all. */
    static final class Lookup {
        final List<DictionaryText.Sense> senses = new ArrayList<>();
        final List<String> synonyms = new ArrayList<>();
        final List<String> antonyms = new ArrayList<>();
        boolean offline;
    }

    private DictionaryClient() {}

    /** Meanings: Wiktionary first, WordNet (Datamuse) when Wiktionary has no entry (it answers 404/502). */
    static Lookup meanings(String word) {
        Lookup out = new Lookup();
        String wiki = Http.get("https://api.dictionaryapi.dev/api/v2/entries/en/" + Http.enc(word));
        if (wiki != null) parseWiktionary(wiki, out);
        if (!out.senses.isEmpty()) return out;
        String dm = Http.get("https://api.datamuse.com/words?sp=" + Http.enc(word) + "&md=d&max=1");
        if (dm == null) {
            out.offline = wiki == null;
            return out;
        }
        try {
            JSONArray arr = new JSONArray(dm);
            if (arr.length() > 0 && arr.getJSONObject(0).optString("word").equalsIgnoreCase(word)) {
                JSONArray defs = arr.getJSONObject(0).optJSONArray("defs");
                for (int i = 0; defs != null && i < defs.length(); i++) {
                    DictionaryText.Sense s = DictionaryText.fromDatamuseDef(defs.optString(i));
                    if (s != null) out.senses.add(s);
                }
            }
        } catch (Exception ignored) {
            // Malformed reply: treat as "not found".
        }
        return out;
    }

    /** Synonyms or antonyms: Wiktionary's lists (common words) then Datamuse's (more of them). */
    static Lookup related(String word, boolean antonyms) {
        Lookup out = new Lookup();
        String wiki = Http.get("https://api.dictionaryapi.dev/api/v2/entries/en/" + Http.enc(word));
        if (wiki != null) parseWiktionary(wiki, out);
        String dm = Http.get("https://api.datamuse.com/words?" + (antonyms ? "rel_ant=" : "rel_syn=") + Http.enc(word) + "&max=12");
        List<String> datamuse = new ArrayList<>();
        if (dm != null) {
            try {
                JSONArray arr = new JSONArray(dm);
                for (int i = 0; i < arr.length(); i++) datamuse.add(arr.getJSONObject(i).optString("word"));
            } catch (Exception ignored) {
                // Fall back to the Wiktionary list only.
            }
        }
        List<String> first = antonyms ? out.antonyms : out.synonyms;
        List<String> merged = DictionaryText.mergeWords(word, 6, new ArrayList<>(first), datamuse);
        first.clear();
        first.addAll(merged);
        out.offline = wiki == null && dm == null;
        return out;
    }

    /** CMU pronunciation in ARPAbet, "" when unknown, null when offline. */
    static String pronunciation(String word) {
        String dm = Http.get("https://api.datamuse.com/words?sp=" + Http.enc(word) + "&md=r&max=1");
        if (dm == null) return null;
        try {
            JSONArray arr = new JSONArray(dm);
            if (arr.length() == 0) return "";
            JSONObject o = arr.getJSONObject(0);
            if (!o.optString("word").equalsIgnoreCase(word)) return "";
            JSONArray tags = o.optJSONArray("tags");
            for (int i = 0; tags != null && i < tags.length(); i++) {
                String p = WordSounds.pronFromTag(tags.optString(i));
                if (p != null) return p;
            }
        } catch (Exception ignored) {
            // Unknown format: no pronunciation.
        }
        return "";
    }

    private static void parseWiktionary(String body, Lookup out) {
        try {
            if (!body.trim().startsWith("[")) return;
            JSONArray entries = new JSONArray(body);
            for (int e = 0; e < entries.length(); e++) {
                JSONArray meanings = entries.getJSONObject(e).optJSONArray("meanings");
                for (int m = 0; meanings != null && m < meanings.length(); m++) {
                    JSONObject meaning = meanings.getJSONObject(m);
                    String pos = meaning.optString("partOfSpeech");
                    addAll(meaning.optJSONArray("synonyms"), out.synonyms);
                    addAll(meaning.optJSONArray("antonyms"), out.antonyms);
                    JSONArray defs = meaning.optJSONArray("definitions");
                    for (int d = 0; defs != null && d < defs.length(); d++) {
                        JSONObject def = defs.getJSONObject(d);
                        out.senses.add(new DictionaryText.Sense(pos, def.optString("definition"), def.optString("example")));
                        addAll(def.optJSONArray("synonyms"), out.synonyms);
                        addAll(def.optJSONArray("antonyms"), out.antonyms);
                    }
                }
            }
        } catch (Exception ignored) {
            // Keep whatever was parsed.
        }
    }

    private static void addAll(JSONArray arr, List<String> into) {
        for (int i = 0; arr != null && i < arr.length(); i++) {
            String w = arr.optString(i);
            if (!w.isEmpty() && !into.contains(w)) into.add(w);
        }
    }
}
