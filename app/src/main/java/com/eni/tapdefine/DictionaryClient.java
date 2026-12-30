package com.eni.tapdefine;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.List;

/**
 * Dictionary lookup, tuned for English learners.
 *   1. Learner layer (Simple English Wiktionary, ~50k words in simple English).
 *   2. Bundled offline dictionary (wordset, ~45k words).
 *   3. Online fallback (dictionaryapi.dev).
 * Callback fires on the main thread.
 */
public class DictionaryClient {

    public interface Callback {
        void onResult(Definition result, String error);
    }

    public static class Definition {
        public String word;
        public boolean offline;
        /** Human-readable source label shown on the card. */
        public String source;
        /** Each entry is already joined for display. */
        public String body;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final OfflineDictionary offline;
    private final LearnerDictionary learner;

    public DictionaryClient(Context ctx) {
        this.offline = OfflineDictionary.get(ctx);
        this.learner = LearnerDictionary.get(ctx);
    }

    public void define(final String rawWord, final Callback cb) {
        final String word = clean(rawWord);
        if (word.isEmpty()) {
            cb.onResult(null, "Nothing selected");
            return;
        }

        new Thread(() -> {
            // --- 1. Learner layer (simplest definitions first) ---
            if (!learner.isLoaded()) learner.ensureLoaded();
            LearnerDictionary.Entry le = learner.lookup(word);
            if (le != null) {
                Definition def = new Definition();
                def.word = le.word;
                def.offline = true;
                def.source = "learner dictionary";
                def.body = formatLearner(le);
                main.post(() -> cb.onResult(def, null));
                return;
            }

            // --- 2. Offline wordset ---
            if (!offline.isLoaded()) offline.ensureLoaded();
            List<OfflineDictionary.Entry> hits = offline.lookup(word);
            if (hits != null && !hits.isEmpty()) {
                Definition def = new Definition();
                def.word = word;
                def.offline = true;
                def.source = "offline dictionary";
                def.body = formatOffline(hits);
                main.post(() -> cb.onResult(def, null));
                return;
            }

            // --- 2. Online fallback ---
            Definition def = null;
            String err = null;
            try {
                String urlStr = "https://api.dictionaryapi.dev/api/v2/entries/en/"
                        + URLEncoder.encode(word, "UTF-8");
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/json");

                int code = conn.getResponseCode();
                if (code == 200) {
                    StringBuilder sb = new StringBuilder();
                    BufferedReader br = new BufferedReader(
                            new InputStreamReader(conn.getInputStream()));
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    def = parseOnline(sb.toString(), word);
                } else if (code == 404) {
                    err = "No definition found for \u201c" + word + "\u201d";
                } else {
                    err = "Not in offline dictionary, and online lookup failed (" + code + ")";
                }
                conn.disconnect();
            } catch (Exception e) {
                err = "Not in offline dictionary, and you're offline";
            }

            final Definition rDef = def;
            final String rErr = err;
            main.post(() -> cb.onResult(rDef, rErr));
        }).start();
    }

    private String formatLearner(LearnerDictionary.Entry e) {
        StringBuilder sb = new StringBuilder();
        if (e.definition != null && !e.definition.isEmpty()) {
            sb.append(e.definition);
        } else if (e.mainMeaning != null && !e.mainMeaning.isEmpty()) {
            sb.append(e.mainMeaning);
        }
        if (e.example != null && !e.example.isEmpty()) {
            sb.append("\n\u201c").append(e.example).append("\u201d");
        }
        return sb.toString();
    }

    private String formatOffline(List<OfflineDictionary.Entry> hits) {
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (OfflineDictionary.Entry e : hits) {
            if (shown > 0) sb.append("\n\n");
            if (!e.partOfSpeech.isEmpty()) sb.append(e.partOfSpeech).append(" \u00b7 ");
            sb.append(e.meaning);
            if (e.example != null && !e.example.isEmpty()) {
                sb.append("\n\u201c").append(e.example).append("\u201d");
            }
            shown++;
        }
        return sb.toString();
    }

    private String clean(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceAll("^[^\\p{L}]+|[^\\p{L}\\-]+$", "");
        int space = s.indexOf(' ');
        if (space > 0) s = s.substring(0, space);
        return s.toLowerCase();
    }

    private Definition parseOnline(String json, String fallbackWord) throws Exception {
        JSONArray arr = new JSONArray(json);
        JSONObject entry = arr.getJSONObject(0);
        Definition def = new Definition();
        def.word = entry.optString("word", fallbackWord);
        def.offline = false;
        def.source = "online";

        JSONArray meanings = entry.optJSONArray("meanings");
        if (meanings == null || meanings.length() == 0) return null;

        StringBuilder body = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < meanings.length() && shown < 3; i++) {
            JSONObject meaning = meanings.getJSONObject(i);
            String pos = meaning.optString("partOfSpeech", "");
            JSONArray defs = meaning.optJSONArray("definitions");
            if (defs == null || defs.length() == 0) continue;
            JSONObject first = defs.getJSONObject(0);
            String meaningText = first.optString("definition", "");
            if (meaningText.isEmpty()) continue;
            if (shown > 0) body.append("\n\n");
            if (!pos.isEmpty()) body.append(pos).append(" \u00b7 ");
            body.append(meaningText);
            String ex = first.optString("example", "");
            if (!ex.isEmpty()) body.append("\n\u201c").append(ex).append("\u201d");
            shown++;
        }
        if (shown == 0) return null;
        def.body = body.toString();
        return def;
    }
}
