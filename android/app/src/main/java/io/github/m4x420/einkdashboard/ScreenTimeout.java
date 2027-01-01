package io.github.m4x420.einkdashboard;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.Log;

/**
 * Die Tolino-Firmware schlaeft nach dem normalen Bildschirm-Timeout ein, auch wenn
 * FLAG_KEEP_SCREEN_ON gesetzt ist. Solange das Panel sichtbar ist, wird der Timeout deshalb
 * abgeschaltet und danach auf den alten Wert zurueckgestellt. Der gemerkte Wert zeigt zugleich an,
 * dass die Abschaltung von uns stammt: "nie" vom Nutzer selbst bleibt unangetastet.
 */
final class ScreenTimeout {
    private static final String TAG = "eink-panel";
    private static final String KEY = "original_ms";
    private static final int NEVER = Integer.MAX_VALUE;
    private static final int DEFAULT_MS = 5 * 60 * 1000;

    private final ContentResolver resolver;
    private final SharedPreferences prefs;

    ScreenTimeout(Context context) {
        resolver = context.getContentResolver();
        prefs = context.getSharedPreferences("screen_timeout", Context.MODE_PRIVATE);
    }

    void disable() {
        if (!Eink.available()) return;
        int current = Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, DEFAULT_MS);
        // Vom Nutzer so gewollt, oder nach einem Absturz noch von uns: dann steht der Originalwert schon fest.
        if (current == NEVER) return;
        prefs.edit().putInt(KEY, current).commit();
        put(NEVER);
    }

    void restore() {
        if (!Eink.available() || !prefs.contains(KEY)) return;
        put(prefs.getInt(KEY, DEFAULT_MS));
        prefs.edit().remove(KEY).commit();
    }

    private void put(int ms) {
        try {
            Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, ms);
        } catch (RuntimeException e) {
            Log.w(TAG, "Bildschirm-Timeout nicht aenderbar", e);
        }
    }
}
