package org.qiya.qiya_xiangqi;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class SavedPositions {
    static final class Entry {
        final String name;
        final String fen;
        private final int index;
        private final String snapshot;

        Entry(String name, String fen, int index, String snapshot) {
            this.name = name;
            this.fen = fen;
            this.index = index;
            this.snapshot = snapshot;
        }
    }

    private final SharedPreferences preferences;

    SavedPositions(SharedPreferences preferences) { this.preferences = preferences; }

    List<Entry> all() {
        String snapshot = storedPositions();
        JSONArray stored = read(snapshot);
        List<Entry> entries = new ArrayList<>();
        for (int index = 0; index < stored.length(); index++) {
            JSONObject entry = stored.optJSONObject(index);
            if (entry == null) continue;
            String fen = entry.optString("fen");
            try {
                Xiangqi.Position.fromFen(fen);
                entries.add(new Entry(entry.optString("name"), fen, index, snapshot));
            } catch (IllegalArgumentException ignored) {
                // Skip an unreadable record and continue to show the others.
            }
        }
        return entries;
    }

    Entry matchingName(String name) {
        String snapshot = storedPositions();
        JSONArray records = read(snapshot);
        int index = findName(records, name, -1);
        return index < 0 ? null : new Entry(name, records.optJSONObject(index).optString("fen"), index, snapshot);
    }

    private int findName(JSONArray records, String name, int excludedIndex) {
        for (int index = 0; index < records.length(); index++) {
            JSONObject record = records.optJSONObject(index);
            if (index != excludedIndex && record != null && name.equals(record.optString("name").trim())) return index;
        }
        return -1;
    }

    synchronized boolean save(String name, String fen) {
        JSONArray previous = read(storedPositions());
        if (findName(previous, name, -1) >= 0) return false;
        JSONArray updated = new JSONArray();
        try {
            updated.put(new JSONObject().put("name", name).put("fen", fen));
        } catch (JSONException malformed) {
            return false;
        }
        for (int index = 0; index < previous.length(); index++) updated.put(previous.opt(index));
        return write(updated);
    }

    boolean nameTaken(String name, Entry except) {
        String snapshot = storedPositions();
        return findName(read(snapshot), name, snapshot.equals(except.snapshot) ? except.index : -1) >= 0;
    }

    synchronized boolean overwrite(Entry entry, String fen) {
        String current = storedPositions();
        if (!current.equals(entry.snapshot)) return false;
        JSONArray records = read(current);
        JSONObject record = records.optJSONObject(entry.index);
        return record != null && setField(records, record, "fen", fen);
    }

    boolean rename(Entry entry, String name) { return update(entry, name); }

    boolean delete(Entry entry) { return update(entry, null); }

    private synchronized boolean update(Entry entry, String name) {
        String current = storedPositions();
        // A row must still belong to the same list, even when several records share a name or FEN.
        if (!current.equals(entry.snapshot)) return false;
        JSONArray records = read(current);
        if (name == null) {
            if (records.remove(entry.index) == null) return false;
        } else {
            JSONObject record = records.optJSONObject(entry.index);
            if (record == null || findName(records, name, entry.index) >= 0) return false;
            return setField(records, record, "name", name);
        }
        return write(records);
    }

    private boolean setField(JSONArray records, JSONObject record, String key, String value) {
        try {
            record.put(key, value);
            return write(records);
        } catch (JSONException malformed) {
            return false;
        }
    }

    private boolean write(JSONArray records) {
        return preferences.edit().putString("positions", records.toString()).commit();
    }

    private String storedPositions() { return preferences.getString("positions", "[]"); }

    private JSONArray read(String stored) {
        try {
            return new JSONArray(stored);
        } catch (JSONException malformed) {
            return new JSONArray();
        }
    }
}
