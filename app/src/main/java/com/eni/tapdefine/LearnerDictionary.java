package com.eni.tapdefine;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Iterator;

/**
 * ESL-friendly learner layer: the 5,000 most common English words with short,
 * plain-English definitions and example sentences.
 *
 * Data: Nonkid "5,000 common English words, simply defined" (CC BY 4.0).
 * Asset shape: { "word": { "w": headword, "p": pos, "d": short_definition,
 *                          "m": main_meaning, "e": example }, ... }
 *
 * Loaded once from assets/learner_dictionary.json (small, ~1.2 MB).
 */
public final class LearnerDictionary {

    private static LearnerDictionary instance;

    private final Context appContext;
    private volatile boolean loaded = false;
    private final HashMap<String, Entry> map = new HashMap<>(6000);

    private LearnerDictionary(Context ctx) {
        this.appContext = ctx.getApplicationContext();
    }

    public static synchronized LearnerDictionary get(Context ctx) {
        if (instance == null) instance = new LearnerDictionary(ctx);
        return instance;
    }

    public static class Entry {
        public String word;
        public String partOfSpeech;
        public String definition;
        public String mainMeaning;
        public String example;
    }

    public boolean isLoaded() {
        return loaded;
    }

    /** Load and parse the asset. Call off the main thread. Safe to call repeatedly. */
    public synchronized void ensureLoaded() {
        if (loaded) return;
        try (InputStream raw = appContext.getAssets().open("learner_dictionary.json");
             BufferedReader br = new BufferedReader(new InputStreamReader(raw, "UTF-8"))) {
            StringBuilder sb = new StringBuilder(2 * 1024 * 1024);
            char[] buf = new char[8192];
            int n;
            while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);

            JSONObject root = new JSONObject(sb.toString());
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject o = root.optJSONObject(key);
                if (o == null) continue;
                Entry e = new Entry();
                e.word = o.optString("w", key);
                e.partOfSpeech = o.optString("p", "");
                e.definition = o.optString("d", "");
                e.mainMeaning = o.optString("m", "");
                e.example = o.optString("e", "");
                if (!e.definition.isEmpty() || !e.mainMeaning.isEmpty()) {
                    map.put(key.toLowerCase(), e);
                }
            }
        } catch (Exception e) {
            // Leave map empty; lookup returns null and callers fall back.
        } finally {
            loaded = true;
        }
    }

    /** Returns the learner entry, or null if the word isn't in the 5k list. */
    public Entry lookup(String word) {
        if (!loaded || word == null) return null;
        return map.get(word.toLowerCase());
    }
}
