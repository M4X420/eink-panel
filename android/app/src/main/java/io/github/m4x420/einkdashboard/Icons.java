package io.github.m4x420.einkdashboard;

import android.content.Context;
import android.graphics.Typeface;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Material Design Icons als Schrift: assets/mdi.ttf, Namen und Codepoints in assets/mdi.txt. */
final class Icons {
    private static final String TAG = "eink-panel";

    private static Typeface typeface;
    /** Nur die benutzten Icons, nicht alle ueber 7000 (Heap!). Unbekannte Namen stehen als "" drin. */
    private static final Map<String, String> glyphs = new HashMap<>();

    /** null, wenn die Schrift auf diesem Geraet nicht geladen werden kann. */
    static Typeface typeface(Context context) {
        if (typeface == null) {
            try {
                typeface = Typeface.createFromAsset(context.getAssets(), "mdi.ttf");
            } catch (RuntimeException e) {
                Log.w(TAG, "Icon-Schrift nicht ladbar", e);
            }
        }
        return typeface;
    }

    /** Liest alle genannten Icons in einem Durchgang durch die Namensliste. */
    static void load(Context context, Set<String> names) {
        boolean missing = false;
        for (String name : names) {
            if (!glyphs.containsKey(name)) {
                glyphs.put(name, "");
                missing = true;
            }
        }
        if (!missing) return;
        try {
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(context.getAssets().open("mdi.txt"), "UTF-8"), 8192);
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    int space = line.indexOf(' ');
                    if (space < 0) continue;
                    String name = line.substring(0, space);
                    if (glyphs.containsKey(name)) {
                        glyphs.put(name, new String(Character.toChars(Integer.parseInt(line.substring(space + 1), 16))));
                    }
                }
            } finally {
                r.close();
            }
        } catch (IOException e) {
            Log.w(TAG, "Icon-Liste nicht lesbar", e);
        }
    }

    /** Zeichen des Icons oder "", wenn es den Namen nicht gibt. */
    static String glyph(String name) {
        String g = name == null ? null : glyphs.get(name);
        return g == null ? "" : g;
    }

    private Icons() {
    }
}
