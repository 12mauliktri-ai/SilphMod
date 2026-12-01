package dev.silphmod.nativecheck;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.Iterator;
import java.util.Map;

/** Exports and restores the settings as JSON. */
final class SettingsBackup {
    static final String FILE = "silphmod-settings.json";

    private SettingsBackup() {
    }

    private static File file(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) dir = context.getFilesDir();
        return new File(dir, FILE);
    }

    static File export(Context context, SharedPreferences prefs) throws Exception {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            Object value = entry.getValue();
            JSONObject item = new JSONObject();
            if (value instanceof Boolean) {
                item.put("t", "b").put("v", value);
            } else if (value instanceof Integer) {
                item.put("t", "i").put("v", value);
            } else if (value instanceof Long) {
                item.put("t", "l").put("v", value);
            } else if (value instanceof Float) {
                item.put("t", "f").put("v", ((Float) value).doubleValue());
            } else if (value instanceof String) {
                item.put("t", "s").put("v", value);
            } else {
                continue;
            }
            root.put(entry.getKey(), item);
        }
        File out = file(context);
        try (FileWriter writer = new FileWriter(out)) {
            writer.write(root.toString(2));
        }
        return out;
    }

    static int restore(Context context, SharedPreferences prefs) throws Exception {
        File source = file(context);
        if (!source.exists()) throw new Exception("No backup at " + source.getAbsolutePath());
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(source))) {
            String line;
            while ((line = reader.readLine()) != null) text.append(line);
        }
        JSONObject root = new JSONObject(text.toString());
        SharedPreferences.Editor editor = prefs.edit();
        int count = 0;
        Iterator<String> keys = root.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject item = root.optJSONObject(key);
            if (item == null) continue;
            String type = item.optString("t", "");
            switch (type) {
                case "b":
                    editor.putBoolean(key, item.optBoolean("v"));
                    break;
                case "i":
                    editor.putInt(key, item.optInt("v"));
                    break;
                case "l":
                    editor.putLong(key, item.optLong("v"));
                    break;
                case "f":
                    editor.putFloat(key, (float) item.optDouble("v"));
                    break;
                case "s":
                    editor.putString(key, item.optString("v", ""));
                    break;
                default:
                    continue;
            }
            count++;
        }
        editor.apply();
        return count;
    }
}
