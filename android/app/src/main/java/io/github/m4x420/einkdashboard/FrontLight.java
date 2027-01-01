package io.github.m4x420.einkdashboard;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Beleuchtung nur bei Beruehrung: Ist sie aus, schaltet die erste Beruehrung nur das Licht ein
 * und loest sonst nichts aus. Nach der eingestellten Zeit ohne Beruehrung geht es wieder aus.
 * Abgeschaltet (Geraetemenue oder Lichtknopf) bleibt es immer dunkel, und jede Beruehrung wirkt sofort.
 * Laeuft ueber die Fensterhelligkeit, braucht also weder Root noch eine Berechtigung.
 */
final class FrontLight {
    private static final String TAG = "eink-panel";
    /**
     * Den Lichtknopf am Geraet faengt die Firmware ab: Er schaltet diese Systemeinstellung um, und bei 0
     * sperrt sie das Licht. Deshalb ist sie zugleich unser An/Aus, falls es sie gibt.
     */
    private static final String MODE = "front_light_mode";

    /** Auswahl im Geraetemenue: Helligkeit in Prozent, Sekunden bis zum Ausschalten (0 = nie). */
    static final int[] PERCENT = {5, 10, 20, 30, 40, 50, 75, 100};
    static final int[] SECONDS = {5, 15, 30, 60, 300, 0};

    private final Window window;
    private final SharedPreferences prefs;
    private final ContentResolver resolver;
    private final Handler ui = new Handler();
    private final boolean available;
    private boolean on;
    private boolean enabled;
    /** Die laufende Geste hat das Licht eingeschaltet und wird bis zum Loslassen verschluckt. */
    private boolean swallowing;
    private final Runnable off = () -> set(false);
    private final ContentObserver modeObserver = new ContentObserver(ui) {
        @Override
        public void onChange(boolean selfChange) {
            if (isEnabled() != enabled) update();
        }
    };

    FrontLight(Activity activity) {
        window = activity.getWindow();
        prefs = activity.getSharedPreferences("front_light", Context.MODE_PRIVATE);
        resolver = activity.getContentResolver();
        // Ohne Beleuchtung (z.B. tolino shine 1) duerfte der erste Tipp nicht verloren gehen.
        available = "yes".equals(systemProperty("ro.hw.frontlight"));
    }

    /** false: Geraet ohne (bekannte) Beleuchtung, dann gibt es auch nichts einzustellen. */
    boolean isAvailable() {
        return available;
    }

    boolean isEnabled() {
        int mode = Settings.System.getInt(resolver, MODE, -1);
        return mode >= 0 ? mode != 0 : prefs.getBoolean("enabled", true);
    }

    int percent() {
        return prefs.getInt("percent", 30);
    }

    int seconds() {
        return prefs.getInt("seconds", 15);
    }

    void setEnabled(boolean enabled) {
        prefs.edit().putBoolean("enabled", enabled).commit();
        if (Settings.System.getInt(resolver, MODE, -1) >= 0) {
            try {
                Settings.System.putInt(resolver, MODE, enabled ? 1 : 0);
            } catch (RuntimeException e) {
                Log.w(TAG, "Lichtschalter nicht aenderbar", e);
            }
        }
        update();
    }

    void setPercent(int percent) {
        prefs.edit().putInt("percent", percent).commit();
        update();
    }

    void setSeconds(int seconds) {
        prefs.edit().putInt("seconds", seconds).commit();
        update();
    }

    void resume() {
        if (!available) return;
        resolver.registerContentObserver(Settings.System.getUriFor(MODE), false, modeObserver);
        update();
    }

    /** Licht gemaess den Einstellungen an, auch als Vorschau nach einer Aenderung. */
    private void update() {
        enabled = isEnabled();
        swallowing = false;
        set(enabled);
        restartTimer();
    }

    void pause() {
        if (!available) return;
        resolver.unregisterContentObserver(modeObserver);
        ui.removeCallbacks(off);
        on = false;
        apply(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
    }

    /** @return true, wenn die Beruehrung nur das Licht einschaltet und nicht weitergereicht wird. */
    boolean onTouch(MotionEvent e) {
        if (!available || !enabled) return false;
        int action = e.getAction() & MotionEvent.ACTION_MASK;
        if (action == MotionEvent.ACTION_DOWN) {
            swallowing = !on;
            if (!on) set(true);
            ui.removeCallbacks(off); // solange der Finger aufliegt, bleibt es an
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            restartTimer();
        }
        return swallowing;
    }

    /**
     * Dialoge haben ein eigenes Fenster, ihre Beruehrungen kommen nicht bei der Activity an. Ohne das
     * hier ginge das Licht bei offenem Menue aus, und Tippen traefe unsichtbare Eintraege.
     */
    void watch(Dialog dialog) {
        if (!available) return;
        Window w = dialog.getWindow();
        Window.Callback original = w.getCallback();
        w.setCallback((Window.Callback) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                    if ("dispatchTouchEvent".equals(method.getName()) && onTouch((MotionEvent) args[0])) return true;
                    try {
                        return method.invoke(original, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                }));
    }

    private void restartTimer() {
        ui.removeCallbacks(off);
        if (on && seconds() > 0) ui.postDelayed(off, seconds() * 1000L);
    }

    private void set(boolean on) {
        this.on = on;
        apply(on ? brightness(percent()) : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF);
    }

    /** Android rundet auf 0..255 ab, daher das halbe mehr: 77 ergibt am tolino vision 4 HD genau 30 %. */
    private static float brightness(int percent) {
        return Math.min(1f, (Math.round(percent * 2.55f) + 0.5f) / 255);
    }

    private void apply(float brightness) {
        WindowManager.LayoutParams lp = window.getAttributes();
        if (lp.screenBrightness == brightness) return;
        lp.screenBrightness = brightness;
        window.setAttributes(lp);
    }

    private static String systemProperty(String name) {
        try {
            return (String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class).invoke(null, name);
        } catch (Exception e) {
            return "";
        }
    }
}
