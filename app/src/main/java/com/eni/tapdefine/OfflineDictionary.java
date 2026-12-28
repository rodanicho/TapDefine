package com.eni.tapdefine;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Bundled offline dictionary, loaded once from assets/dictionary.json.gz.
 *
 * The source data (wordset-dictionary, MIT) is a single JSON object:
 *   { "word": { "word": "...", "meanings": [ { "def": "...",
 *                "example": "...", "speech_part": "..." }, ... ] }, ... }
 * We parse it lazily on a background thread the first time it's needed and
 * keep a lowercased key -> raw-entry map in memory.
 */
public final class OfflineDictionary {

    private static OfflineDictionary instance;

    private final Context appContext;
    private volatile boolean loaded = false;
    private final HashMap<String, List<Entry>> map = new HashMap<>(60000);

    private OfflineDictionary(Context ctx) {
        this.appContext = ctx.getApplicationContext();
    }

    public static synchronized OfflineDictionary get(Context ctx) {
        if (instance == null) instance = new OfflineDictionary(ctx);
        return instance;
    }

    public static class Entry {
        public String meaning;
        public String example;
        public String partOfSpeech;
    }

    public boolean isLoaded() {
        return loaded;
    }

    /** Load and parse the asset. Call off the main thread. Safe to call repeatedly. */
    public synchronized void ensureLoaded() {
        if (loaded) return;
        try {
            String json = readAsset("dictionary.json");
            if (json == null) json = readGzAsset("dictionary.json.gz"); // fallback
            if (json == null) return;

            JSONObject root = new JSONObject(json);
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject wordObj = root.optJSONObject(key);
                if (wordObj == null) continue;
                List<Entry> entries = parseEntries(wordObj);
                if (entries.isEmpty()) continue;
                map.put(key.toLowerCase(), entries);
                // Also index by the canonical "word" field if it differs.
                String canon = wordObj.optString("word", "");
                if (!canon.isEmpty()) map.putIfAbsent(canon.toLowerCase(), entries);
            }
        } catch (Exception e) {
            // Leave map as-is; caller can fall back online.
        } finally {
            loaded = true;
        }
    }

    private String readAsset(String name) {
        try (InputStream raw = appContext.getAssets().open(name);
             BufferedReader br = new BufferedReader(new InputStreamReader(raw, "UTF-8"))) {
            return slurp(br);
        } catch (Exception e) {
            return null;
        }
    }

    private String readGzAsset(String name) {
        try (InputStream raw = appContext.getAssets().open(name);
             GZIPInputStream gz = new GZIPInputStream(raw);
             BufferedReader br = new BufferedReader(new InputStreamReader(gz, "UTF-8"))) {
            return slurp(br);
        } catch (Exception e) {
            return null;
        }
    }

    private String slurp(BufferedReader br) throws Exception {
        StringBuilder sb = new StringBuilder(32 * 1024 * 1024);
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);
        return sb.toString();
    }

    private List<Entry> parseEntries(JSONObject wordObj) {
        List<Entry> out = new ArrayList<>(2);
        org.json.JSONArray meanings = wordObj.optJSONArray("meanings");
        if (meanings == null) return out;
        for (int i = 0; i < meanings.length() && out.size() < 3; i++) {
            JSONObject m = meanings.optJSONObject(i);
            if (m == null) continue;
            String def = m.optString("def", "");
            if (def.isEmpty()) continue;
            Entry e = new Entry();
            e.meaning = def;
            e.example = m.optString("example", "");
            e.partOfSpeech = m.optString("speech_part", "");
            out.add(e);
        }
        return out;
    }

    /** Returns matching entries or null if the word isn't in the offline set. */
    public List<Entry> lookup(String word) {
        if (!loaded || word == null) return null;
        return map.get(word.toLowerCase());
    }
}
